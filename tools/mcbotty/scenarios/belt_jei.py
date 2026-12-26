"""#555: JEI's + button on the Work Belt's Workbench. Needs a bridge built with both patches in bridge/.

python scenarios/belt_jei.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--world | --server HOST:PORT]
Start it at the title screen with --world (Superflat, seed 555) or --server, or in a world without either. The layout has
to be 640x360: a 1280x720 window at GUI scale 2, or 1920x1080 at scale 3.
  belt    20 planks in the belt only, supplies on page 2. R over a stick lists several stick recipes; + on the one made of
          planks, then again with Shift
  split   4 planks in the belt and 8 in the bag, so neither is enough alone. U over the planks lists several recipes; + on
          oak stairs, then again with Shift
  The belt's planks are used before the bag's. Each checks every grid cell, what is left in belt and bag, that nothing is on the cursor, that the Workbench comes back on
  the same page, and that all of it is the same after reopening (and after rejoining, on a server)
  short   5 planks, one too few for stairs: + is disabled, and clicking it anyway changes nothing
  pinned  with the grid pinned, every + is disabled, and clicking one changes nothing
  vague   asking for a + without saying which recipe is refused and changes nothing
  engines whether + is there when JEI is opened from Engines
Frames: J-CASE-before, -hover and -after.png. jei.json holds every row, with the button's bounds as found.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import jei  # noqa: E402
import ui  # noqa: E402
from belt_reach import BASE, click, command, fit, inventory_key, named, origin, press, slot_at, station, wear  # noqa: E402
from project_find_memory import close  # noqa: E402

PLANKS, STICK = "minecraft:oak_planks", "minecraft:stick"
STAIRS = "minecraft:oak_stairs"
STAIR_CELLS, STICK_CELLS = (1, 4, 5, 7, 8, 9), (2, 5)


def view(session):
    """Planks by place, and the supply page shown. The bridge can't read the cursor, so what is missing would be on it."""
    slots = session.screen().get("slots", [])
    held = {s["menu_index"]: s["item"]["count"] for s in slots if not s["item"]["empty"] and s["item"]["id"] == PLANKS}
    drawers = [s for s in slots if (10 <= s["menu_index"] < 37 or s["menu_index"] >= 82)]
    first = min((s["menu_index"] for s in drawers if s["active"]), default=None)
    return {"screen": session.screen_class().rsplit(".", 1)[-1], "page": None if first is None else 1 if first < 37 else 2,
            "grid": {i: n for i, n in sorted(held.items()) if 1 <= i <= 9},
            "belt": sum(n for i, n in held.items() if 10 <= i < 37 or i >= 82),
            "bag": sum(n for i, n in held.items() if 37 <= i < 73)}


def total(seen):
    return sum(seen["grid"].values()) + seen["belt"] + seen["bag"]


def page(session, wanted):
    if view(session)["page"] != wanted:
        left, top = origin(session)
        click(session, left + 174, top + (91 if wanted == 1 else 141))  # the scrollbar's track
        time.sleep(0.4)
    if view(session)["page"] != wanted:
        raise SystemExit(f"supplies would not turn to page {wanted}")


def stock(session, belt, bag):
    """Exactly this many planks in the belt and the bag, an empty grid, one stick on the hotbar, the Workbench open."""
    close(session)
    inventory_key(session)
    if any(s["menu_index"] in range(1, 10) and not s["item"]["empty"] for s in session.screen()["slots"]):
        press(session, "Empty grid")
        time.sleep(0.4)
    page(session, 1)
    for _ in range(4):
        cells = [s["menu_index"] for s in session.screen()["slots"] if 10 <= s["menu_index"] < 37 and not s["item"]["empty"]]
        if not cells:
            break
        session.act("clean", "raw-key", "key.keyboard.left.shift", "down")
        click(session, *slot_at(session, cells[0]))
        session.act("clean", "raw-key", "key.keyboard.left.shift", "up")
    close(session)
    command(session, "clear @s", "kill @e[type=item]", f"item replace entity @s hotbar.8 with {STICK}")
    if belt:
        command(session, f"item replace entity @s inventory.0 with {PLANKS} {belt}")
        inventory_key(session)
        cell = next(s["menu_index"] for s in session.screen()["slots"] if s["item"].get("id") == PLANKS)
        for key in ("control", "shift"):
            session.act("store", "raw-key", f"key.keyboard.left.{key}", "down")
        click(session, *slot_at(session, cell))
        for key in ("shift", "control"):
            session.act("store", "raw-key", f"key.keyboard.left.{key}", "up")
        close(session)
    if bag:
        command(session, f"item replace entity @s inventory.0 with {PLANKS} {bag}")
    inventory_key(session)
    seen = view(session)
    if (seen["belt"], seen["bag"], seen["grid"]) != (belt, bag, {}):
        raise SystemExit(f"bad start: {seen}")


def look_up(session, item, key):
    """JEI's recipes (r) or uses (u) for an item the player has, asked for with the mouse on its slot."""
    cell = next(s["menu_index"] for s in session.screen()["slots"]
                if s["menu_index"] >= 37 and s["active"] and s["item"].get("id") == item)
    x, y = slot_at(session, cell)
    session.act("look up", "mouse", "move", "--x", x, "--y", y)
    session.act("look up", "settle", 4)
    session.act("look up", "raw-key", f"key.keyboard.{key}", "click")
    time.sleep(1)
    if jei.report(session) is None:
        raise SystemExit(f"JEI did not open over {item}: {session.screen_class()}")


def reopened(session, wanted_page, server):
    """The same Workbench read again after closing it, and on a server after leaving and joining too."""
    close(session)
    if server:
        session.disconnect()
        session.join_server(server)
        time.sleep(1)
    inventory_key(session)
    page(session, wanted_page)
    return view(session)


def transfer(session, rows, name, belt, bag, item, key, recipe, cells, each, shift, start_page, server):
    stock(session, belt, bag)
    page(session, start_page)
    session.frame(f"J-{name}-before")
    look_up(session, item, key)
    shown = [c["context"]["recipe"] for c in jei.report(session)["controls"] if c["role"] == "transfer" and c["visible"]]
    button = jei.press(session, name, "transfer", recipe=recipe, shift=shift, hover=f"J-{name}-hover")
    time.sleep(1)
    after = view(session)
    session.act(name, "mouse", "move", "--x", 4, "--y", 340)
    session.act(name, "settle", 2)
    session.frame(f"J-{name}-after")
    again = reopened(session, start_page, server)
    want, used = {i: each for i in cells}, each * len(cells)
    left = {"belt": max(0, belt - used), "bag": bag - max(0, used - belt)}  # the belt's planks go first
    rows[name] = {"button": {k: button[k] for k in ("x", "y", "width", "height")}, "recipes_with_a_button": shown,
                  "after": after, "reopened": again, "want_grid": want, "want_left": left,
                  "pass": after["screen"] == "ProjectTableScreen" and after["page"] == start_page and after["grid"] == want
                  and (after["belt"], after["bag"]) == (left["belt"], left["bag"]) and total(after) == belt + bag
                  and again == after and len(shown) > 1}


def refused(session, rows, name, found, before):
    """Click a disabled + anyway: JEI must stay open and nothing may move."""
    control = found["matches"][0] if found["matches"] else None
    row = {"state": found["state"], "why": control and control.get("error_text"), "pass": False}
    if control:
        x, y = jei.centre(control)
        session.act(name, "mouse", "move", "--x", x, "--y", y)
        session.act(name, "settle", 4)
        session.frame(f"J-{name}-hover")
        session.press(name, x, y)
        time.sleep(0.6)
        row["still_in_jei"] = jei.report(session) is not None
        close_jei(session)
        row["after"] = view(session)
        row["pass"] = found["state"] == "disabled" and row["still_in_jei"] and row["after"] == before
    rows[name] = row


def close_jei(session):
    if jei.report(session) is not None:
        session.act("back", "raw-key", "key.keyboard.escape", "click")
        time.sleep(0.6)


def refusals(session, rows):
    stock(session, 2, 3)
    before = view(session)
    look_up(session, PLANKS, "u")
    refused(session, rows, "short", jei.turn_to(session, "short", "transfer", recipe=STAIRS), before)

    stock(session, 4, 8)
    before = view(session)
    look_up(session, PLANKS, "u")
    try:
        jei.press(session, "J-vague", "transfer")
        said = ""
    except jei.NoControl as error:
        said = str(error)
    absent = jei.find(session, "transfer", recipe="minecraft:no_such_recipe")["state"]
    close_jei(session)
    after = view(session)
    rows["vague"] = {"refused": said, "unknown_recipe": absent, "after": after,
                     "pass": "ambiguous" in said and absent == "absent" and after == before}

    look_up(session, PLANKS, "u")
    jei.press(session, "fill to pin", "transfer", recipe=STAIRS)
    time.sleep(0.8)
    if not press(session, "Pin grid"):
        raise SystemExit("no Pin grid")
    time.sleep(0.5)
    before = view(session)
    look_up(session, PLANKS, "u")
    states = [c["active"] for c in jei.report(session)["controls"] if c["role"] == "transfer" and c["visible"]]
    refused(session, rows, "pinned", jei.turn_to(session, "pinned", "transfer", recipe=STAIRS), before)
    rows["pinned"]["any_enabled"] = any(states)
    rows["pinned"]["pass"] &= not any(states)
    session.frame("J-pinned-after")
    pin = next((w for w in session.widgets() if "pin" in (w.get("label") or w.get("message") or "").lower()), None)
    if pin:
        click(session, pin["x"] + pin["width"] / 2, pin["y"] + pin["height"] / 2)


def engines(session, rows):
    stock(session, 4, 8)
    press(session, "Engines")
    time.sleep(0.5)
    session.frame("J-engines-before")
    seen = {"slots": [s["menu_index"] for s in session.screen().get("slots", []) if s["active"]][:3], "screen": session.screen_class()}
    tab = named(session, "Inventory")
    if tab:
        session.act("engines", "mouse", "move", "--x", tab["x"] + 10, "--y", tab["y"] + 22)
        session.act("engines", "settle", 4)
        session.act("engines", "raw-key", "key.keyboard.u", "click")
        time.sleep(1)
    session.frame("J-engines-jei")
    found = jei.report(session)
    rows["engines"] = {**seen, "jei_open": found is not None, "parent": found and found["parent_screen"],
                       "transfers": found and [[c["context"]["recipe"], c["visible"], c["active"], c["error"], c["error_text"]]
                                               for c in found["controls"] if c["role"] == "transfer"]}
    rows["engines"]["pass"] = found is not None and not any(t[1] and t[2] for t in rows["engines"]["transfers"])
    close(session)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    where = parser.add_mutually_exclusive_group()
    where.add_argument("--world", action="store_true")
    where.add_argument("--server", help="HOST:PORT of a QA server where this player is an operator")
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    if args.world:
        session.create_world("555")
    elif args.server:
        session.join_server(args.server)
    rows = {}

    def save():
        (Path(args.evidence) / "jei.json").write_text(json.dumps(rows, indent=1) + "\n", encoding="utf-8")

    station(session, "project_table")
    fit(session, {}, [p for p in BASE if p != "belt_magnet"])
    wear(session)
    for shift in (False, True):
        many = "-shift" if shift else ""
        transfer(session, rows, f"belt{many}", 20, 0, STICK, "r", STICK, STICK_CELLS, 10 if shift else 1, shift, 2, args.server)
        save()
        transfer(session, rows, f"split{many}", 4, 8, PLANKS, "u", STAIRS, STAIR_CELLS, 2 if shift else 1, shift, 1, args.server)
        save()
    refusals(session, rows)
    save()
    engines(session, rows)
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
