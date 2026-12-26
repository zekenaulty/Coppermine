"""#553: real mouse drags on the Work Belt's Workbench. Needs a bridge built with bridge/screen-hold.patch.

python scenarios/belt_drag.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--world] [cells] [cancel] [bar]
Start it at the title screen with --world (Superflat, seed 553), or in that world without it. Every drag is ui.py's
Session.drag: one press, movement with the button held over several ticks, one release.
  cells   ten dirt are carried and dragged with the left and then the right button over four crafting cells, four bag
          cells, three empty supply cells, and two crafting cells with two supply cells. Each round starts clean. It
          checks every cell, the carried rest, and that all ten are still there after closing and reopening the screen
  cancel  a press and release without movement: no drag event, and Session.drag must refuse it. A drag stopped half way,
          then ordinary clicks on the same screen. A press nobody releases, which the bridge ends after 30 seconds, then
          ordinary clicks. A drag whose screen closes under it
  bar     a belt with its own blocks on each of four pages: the thumb goes down in steps, past the end, back up past
          the top, and is let go. The page must follow at each step and must ignore movement after the release
Frames: D-*.png, taken while the button is held. drag-PARTS.json holds every row.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from belt_notices import keys, kinds  # noqa: E402
from belt_reach import BASE, click, command, fit, inventory_key, origin, press, slot_at, station, wear  # noqa: E402
from project_find_memory import close  # noqa: E402

DIRT, COUNT = "minecraft:dirt", 10
GRID, SUPPLY = range(1, 10), range(10, 37)
ROUNDS = {"grid": (1, 2, 3, 6), "bag": ("bag", (0, 1, 2, 3)), "supplies": (10, 11, 12), "mixed": (7, 8, 10, 11)}
PAGES = 4


def cells(session, item=DIRT):
    """Menu index to count for every active cell on the Workbench that holds the item."""
    return {s["menu_index"]: s["item"]["count"] for s in session.screen().get("slots", [])
            if s.get("active") and not s["item"]["empty"] and s["item"]["id"] == item}


def bag_cells(session):
    """Menu indices of the bag's first row, left to right."""
    slots = [s for s in session.screen()["slots"] if s["menu_index"] >= 37 and s.get("active")]
    top = min(s["y"] for s in slots)
    return [s["menu_index"] for s in sorted((s for s in slots if s["y"] == top), key=lambda s: s["x"])]


def clean(session):
    """Empty the crafting grid, the supplies and the bag, then open the Workbench with ten dirt in the bag."""
    close(session)
    inventory_key(session)
    if any(i in GRID for i in cells(session)):
        press(session, "Empty grid")
        time.sleep(0.4)
    for _ in range(4):
        stock = [i for i in cells(session) if i in SUPPLY]
        if not stock:
            break
        session.act("clean", "raw-key", "key.keyboard.left.shift", "down")
        click(session, *slot_at(session, stock[0]))
        session.act("clean", "raw-key", "key.keyboard.left.shift", "up")
    close(session)
    command(session, "clear @s minecraft:dirt", "kill @e[type=item]", f"item replace entity @s inventory.26 with {DIRT} {COUNT}")
    time.sleep(0.3)
    inventory_key(session)
    held = cells(session)
    if list(held.values()) != [COUNT]:
        raise SystemExit(f"bad start: {held}")
    click(session, *slot_at(session, next(iter(held))))
    if cells(session):
        raise SystemExit("the stack was not picked up")


def put_down(session, spare):
    """The bridge can't read the cursor, so set what is carried down in an empty bag cell and count it there."""
    before = cells(session).get(spare, 0)
    click(session, *slot_at(session, spare))
    return cells(session).get(spare, 0) - before


def expected(button, over, got):
    """What each cell and the cursor should hold. One item is one stock in the supplies, so a single supply cell takes the
    share of all those crossed, and a left drag over nothing else puts the whole stack there. Which one is left open:
    Minecraft's client reports the crossed cells in no fixed order, and the first it reports is used."""
    each = COUNT // len(over) if button == 0 else 1
    want = {i: each for i in over if i not in SUPPLY}
    supply = [i for i in over if i in SUPPLY]
    if supply:
        cell = next((i for i in supply if i in got), supply[0])
        want[cell] = COUNT if button == 0 and not want else each * len(supply)
    return want, COUNT - sum(want.values())


def spread(session, rows, name, button, over):
    clean(session)
    bag = bag_cells(session)
    over = [bag[i] for i in over[1]] if over[0] == "bag" else over
    points = [slot_at(session, i) for i in over]
    word = ("left", "right")[button]
    while_held = []

    def look(index, _):
        while_held.append(sum(cells(session).values()))
        if index == len(points) - 1:
            session.act(name, "frame", f"D-{name}-{word}", "--settle", 0)

    seen = session.drag(f"{name} {word}", points, button=button, at=look)
    time.sleep(0.6)
    got = cells(session)
    want, rest = expected(button, over, got)
    carried = put_down(session, bag[8])
    close(session)
    time.sleep(0.4)
    inventory_key(session)
    reopened = cells(session)
    after = {**want, **({bag[8]: rest} if rest else {})}
    rows[f"{name} {word}"] = {"drag_events": seen["drag_events"], "in_cells_while_held": while_held,
                              "cells": got, "carried": carried, "reopened": reopened, "want": want, "want_carried": rest,
                              "pass": got == want and carried == rest and reopened == after and sum(reopened.values()) == COUNT}


def control(session, rows):
    clean(session)
    cell = slot_at(session, 1)
    refused = False
    try:
        session.drag("control", [cell])
    except ui.NoDrag:
        refused = True
    time.sleep(0.5)
    held = session.held()
    # An ordinary press and release still sets the whole stack down, as a click does.
    rows["control: press and release only"] = {"drag_events": held["drag_events"], "refused": refused, "cells": cells(session),
                                               "pass": refused and held["drag_events"] == 0 and cells(session) == {1: COUNT}}


def cancel(session, rows):
    class Stop(Exception):
        pass

    def stop(index, _):
        if index == 1:
            raise Stop

    clean(session)
    spare = bag_cells(session)[8]
    try:
        # Letting go is still a release, so the two cells passed keep their one each and eight stay carried.
        session.drag("cancel", [slot_at(session, i) for i in (1, 2, 3)], button=1, at=stop)
    except Stop:
        pass
    time.sleep(0.5)
    hold = session.held()
    before = cells(session)
    rest = put_down(session, spare)  # the next ordinary click
    click(session, *slot_at(session, spare))
    click(session, *slot_at(session, 9), 1)
    one = cells(session).get(9)
    put_down(session, spare)
    total = sum(cells(session).values())
    rows["cancel: next click works"] = {"held": hold["held_button"], "ended": hold["ended"], "cells": before, "put_down": rest,
                                        "one_by_right_click": one, "total": total,
                                        "pass": hold["held_button"] == -1 and before == {1: 1, 2: 1} and rest == 8 and one == 1 and total == COUNT}
    clean(session)
    x, y = slot_at(session, 1)
    session.act("timeout", "mouse", "hold", "--x", x, "--y", y)
    deadline = time.monotonic() + 45
    while session.held()["held_button"] != -1 and time.monotonic() < deadline:
        time.sleep(1)
    hold = session.held()
    landed = cells(session)
    click(session, x, y)
    moved = put_down(session, spare)
    rows["cancel: nobody lets go"] = {"ended": hold["ended"], "cells": landed, "moved_by_clicks": moved,
                                      "pass": hold["ended"] == "timeout" and landed == {1: COUNT} and moved == COUNT}
    clean(session)
    lost = ""
    try:
        session.drag("closing", [slot_at(session, i) for i in (1, 2, 3)],
                     at=lambda index, _: close(session) if index == 1 else None)
    except ui.NoDrag as error:
        lost = str(error)
    time.sleep(0.5)
    hold = session.held()
    inventory_key(session)
    total = sum(cells(session).values())
    first = next(iter(cells(session)))
    click(session, *slot_at(session, first))
    click(session, *slot_at(session, 5))
    rows["cancel: screen closed"] = {"error": lost, "ended": hold["ended"], "total": total, "clicked_into_grid": cells(session).get(5),
                                     "pass": bool(lost) and hold["ended"] == "screen_changed" and total == COUNT
                                     and bool(cells(session).get(5))}


def supplies(session):
    """The supply page on screen: item id to count. Every page has its own slots in the same 27 places."""
    slots = session.screen().get("slots", [])
    places = {(s["x"], s["y"]) for s in slots if s["menu_index"] in SUPPLY}
    return {s["item"]["id"]: s["item"]["count"] for s in slots
            if (s["x"], s["y"]) in places and s.get("active") and not s["item"]["empty"]}


def fill(session, names):
    """Store five of each block, in order, so that every 27 of them make one page."""
    for start in range(0, len(names), 27):
        for i, name in enumerate(names[start:start + 27]):
            session.act("fill", "command", f"item replace entity @s inventory.{i} with {name} 5")
        time.sleep(0.6)
        inventory_key(session)
        left, top = origin(session)
        bag = {s["item"]["id"]: s for s in session.screen()["slots"] if s["menu_index"] >= 37 and s.get("active")
               and not s["item"]["empty"]}
        keys(session, "down", "control", "shift")
        for name in names[start:start + 27]:
            session.act("fill", "mouse", "click", "--x", left + bag[name]["x"] + 8, "--y", top + bag[name]["y"] + 8)
        keys(session, "up", "shift", "control")
        time.sleep(0.6)
        close(session)
    left_over = [i["id"] for i in session.state()["player"]["inventory"] if not i["empty"]]
    if left_over:
        raise SystemExit(f"not stored: {left_over}")


def bar(session, rows):
    """Put different blocks on every page, then drag the thumb. PageScrollbar has one stop per page."""
    clean(session)
    put_down(session, bag_cells(session)[8])
    close(session)
    command(session, f"clear @s {DIRT}")
    names = kinds(session, 27 * PAGES)
    fill(session, names)
    pages = [set(names[i:i + 27]) for i in range(0, len(names), 27)]
    inventory_key(session)
    left, top = origin(session)
    x, y0, height = left + 174, top + 89, 54
    thumb = max(10, round(height / PAGES))
    grab = thumb // 2

    def stop(page):
        return x, y0 + round((height - thumb) * page / (PAGES - 1)) + grab + 0.5

    def page():
        """The page on screen, or None when it is not one of the pages, whole and unchanged."""
        seen = supplies(session)
        return pages.index(set(seen)) if set(seen) in pages and set(seen.values()) == {5} else None

    down, up = list(range(PAGES)), list(range(PAGES - 2, -1, -1))
    points = [stop(p) for p in down] + [(x, y0 + height + 40)] + [stop(p) for p in up] + [(x, y0 - 30)]
    want = down + [PAGES - 1] + up + [0]
    seen = []

    def look(index, _):
        time.sleep(0.4)  # the server turns the page
        seen.append(page())
        if index in (0, PAGES // 2, PAGES):
            session.act("bar", "frame", f"D-bar-{index}", "--settle", 0)

    start = page()
    hold = session.drag("bar", points, at=look)
    rows["bar down, past the end and back"] = {"drag_events": hold["drag_events"], "start": start, "pages": seen, "want": want,
                                               "pass": start == 0 and seen == want}
    # Let go on the third page, then move away along the bar.
    session.drag("bar", [stop(0), stop(1), stop(2)])
    time.sleep(0.5)
    released = page()
    events = session.held()["drag_events"]
    for p in (PAGES - 1, 0):
        session.act("bar", "mouse", "move", "--x", x, "--y", stop(p)[1])
        session.act("bar", "settle", 3)
    time.sleep(0.5)
    rows["bar stops following after release"] = {"released_on": released, "later": page(), "drag_events_after": session.held()["drag_events"] - events,
                                                 "pass": released == 2 and page() == 2 and session.held()["drag_events"] == events}
    close(session)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--world", action="store_true")
    parser.add_argument("parts", nargs="*", default=["cells", "cancel", "bar"])
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    if args.world:
        session.create_world("553")
    rows = {}

    def save():
        name = f"drag-{'-'.join(args.parts)}.json"
        (Path(args.evidence) / name).write_text(json.dumps(rows, indent=1) + "\n", encoding="utf-8")

    station(session, "project_table")
    # A magnet would pull in what a failed check drops. Three more drawers give the bar pages to stop on.
    fit(session, {}, [p for p in BASE if p != "belt_magnet"] + ["barrel_drawer"] * (PAGES - 2))
    wear(session)
    if "cells" in args.parts:
        for button in (0, 1):
            for name, over in ROUNDS.items():
                spread(session, rows, name, button, over)
                save()
    if "cancel" in args.parts:
        control(session, rows)
        cancel(session, rows)
        save()
    if "bar" in args.parts:
        bar(session, rows)
        save()
    for name, row in rows.items():
        print("PASS" if row["pass"] else "FAIL", name, json.dumps(row))
    good = [row["pass"] for row in rows.values()]
    passed = all(good)
    print(f"RESULT {'PASS' if passed else 'FAIL'} {sum(good)}/{len(good)}")
    if not passed:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
