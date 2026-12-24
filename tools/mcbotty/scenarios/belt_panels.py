"""#484: scrollbars, the filter panel and resizing the window on the Work Belt.

python scenarios/belt_panels.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it in belt_reach.py's world, on an X display bigger than 1280x720 with no window manager (Xvfb), DISPLAY set.
A worn belt holds 27 colours of wool and concrete on its first page and seven other items on its second.
  scroll  on the Workbench: click the track and turn the wheel over the bar. The page follows each time. The bridge can't
          drag inside a screen, so the thumb is never dragged.
          With an item on the cursor nothing turns. P-lower frames show the same bar on Engines' lower Belt tab, whose
          cells the bridge can't read
  filter  open Filters, choose Building: only, then hide, then any. Done keeps the choice, closing and reopening the
          screen keeps it, Escape closes only the panel, and Reset shows everything again
  resize  carry a stack from the belt while the window grows to 1600x900 and shrinks back: it stays on the cursor, and
          closing returns it to the belt
Frames: P-*.png.
"""
import argparse
import ctypes
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import mcbotty  # noqa: E402
import ui  # noqa: E402
from belt_notices import kinds, store  # noqa: E402
from belt_reach import BASE, click, command, fit, holding, inventory_key, named, origin, press, shown, slot_at, station, wear  # noqa: E402
from project_find_memory import close  # noqa: E402

SECOND = ["minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:wheat_seeds", "minecraft:apple", "minecraft:redstone",
          "minecraft:string", "minecraft:paper"]


def drawer(session):
    """What the workbench drawer shows: item id to count. Every page has its own slots in the same 27 places."""
    slots = session.screen().get("slots", [])
    places = {(s["x"], s["y"]) for s in slots if 10 <= s["menu_index"] < 37}
    return {s["item"]["id"]: s["item"]["count"] for s in slots
            if (s["x"], s["y"]) in places and s.get("active") and not s["item"]["empty"]}


def bag(session):
    return sorted((i["id"], i["count"]) for i in session.state()["player"]["inventory"] if not i["empty"])


def frame(session, name):
    session.act("away", "mouse", "move", "--x", 4, "--y", 340)
    time.sleep(0.2)
    session.act(name, "frame", f"P-{name}", "--settle", 0)


def resize(width, height):
    """Resize the game's window as a player dragging its corner would; there is no window manager to ask."""
    x11 = ctypes.CDLL("libX11.so.6")
    x11.XOpenDisplay.restype = ctypes.c_void_p
    x11.XDefaultRootWindow.restype = ctypes.c_ulong
    display = ctypes.c_void_p(x11.XOpenDisplay(None))
    root = x11.XDefaultRootWindow(display)
    a, b, n = ctypes.c_ulong(), ctypes.c_ulong(), ctypes.c_uint()
    children = ctypes.POINTER(ctypes.c_ulong)()
    x11.XQueryTree(display, ctypes.c_ulong(root), ctypes.byref(a), ctypes.byref(b), ctypes.byref(children), ctypes.byref(n))
    done = 0
    for i in range(n.value):
        name = ctypes.c_char_p()
        if x11.XFetchName(display, ctypes.c_ulong(children[i]), ctypes.byref(name)) and b"Minecraft" in (name.value or b""):
            x11.XResizeWindow(display, ctypes.c_ulong(children[i]), width, height)
            done += 1
    x11.XSync(display, 0)
    x11.XCloseDisplay(display)
    if done != 1:
        raise SystemExit(f"{done} Minecraft windows")
    time.sleep(1.5)


def scroll(session, rows):
    left, top = origin(session)
    x, y0, y1 = left + 174, top + 91, top + 141

    def step(name, act, want):
        act()
        time.sleep(0.6)
        seen = "second" if set(drawer(session)) == set(SECOND) else "first" if len(drawer(session)) == 27 else "other"
        rows[f"scroll {name}"] = {"page": seen, "pass": seen == want}

    def wheel(amount):
        session.act("aim", "mouse", "move", "--x", x, "--y", y0)
        session.act("wheel", "mouse", "scroll", "--x", x, "--y", y0, "--scroll", amount)

    step("start", lambda: None, "first")
    frame(session, "first")
    step("track down", lambda: click(session, x, y1), "second")
    frame(session, "second")
    step("track up", lambda: click(session, x, y0), "first")
    step("wheel down", lambda: wheel(-1), "second")
    step("wheel up", lambda: wheel(1), "first")
    cell = slot_at(session, 10)
    click(session, *cell)
    held = {k: v for k, v in drawer(session).items()}
    click(session, x, y1)
    time.sleep(0.6)
    after = drawer(session)
    rows["scroll while carrying"] = {"shown": len(after), "pass": after == held and len(after) >= 26}
    click(session, *cell)
    press(session, "Engines")
    time.sleep(0.4)
    press(session, "Belt", 30)
    time.sleep(0.4)
    tab = named(session, "Inventory")
    bx, by = tab["x"] + 2 + 166, tab["y"] + 14
    frame(session, "lower-first")
    click(session, bx, by + 48)
    time.sleep(0.6)
    frame(session, "lower-second")
    click(session, bx, by + 2)
    time.sleep(0.6)
    press(session, "Inventory")
    press(session, "Station")
    time.sleep(0.4)


def filters(session, rows, everything):
    def look(name, check):
        time.sleep(0.6)
        seen = drawer(session)
        rows[f"filter {name}"] = {"shown": len(seen), "pass": bool(check(set(seen)))}

    def building():
        w = next(w for w in shown(session) if mcbotty.label_of(w).endswith("Building"))
        click(session, w["x"] + 20, w["y"] + 6)

    blocks = set(everything) - set(SECOND)
    press(session, "Filters")
    time.sleep(0.3)
    frame(session, "panel")
    rows["filter opens"] = {"pass": named(session, "Done") is not None}
    building()
    frame(session, "panel-only")
    press(session, "Done")
    look("only building", lambda s: s and s <= blocks)
    frame(session, "only")
    close(session)
    inventory_key(session)
    look("only, after reopening", lambda s: s and s <= blocks)
    press(session, "Filters")
    building()
    press(session, "Done")
    look("hide building", lambda s: s and s & blocks == set() and s <= set(SECOND))
    frame(session, "hide")
    press(session, "Filters")
    session.act("escape", "raw-key", "key.keyboard.escape", "click")
    time.sleep(0.5)
    rows["filter Escape closes only the panel"] = {"screen": session.screen_class().rsplit(".", 1)[-1],
                                                   "pass": session.screen_class().endswith("ProjectTableScreen")
                                                   and named(session, "Done") is None}
    press(session, "Filters")
    press(session, "Reset")
    press(session, "Done")
    look("reset", lambda s: len(s) == 27)


def carry(session, rows):
    first = drawer(session)
    cell = slot_at(session, 10)
    held = next(s["item"]["id"] for s in session.screen()["slots"] if s["menu_index"] == 10)
    click(session, *cell)
    for size in ((1600, 900), (1280, 720)):
        resize(*size)
        window = session.status()["window"]
        name = f"resize {size[0]}x{size[1]}"
        rows[name] = {"window": [window["width"], window["height"]], "screen": session.screen_class().rsplit(".", 1)[-1],
                      "left the belt": held not in drawer(session)}
        rows[name]["pass"] = (rows[name]["window"] == list(size) and rows[name]["left the belt"]
                              and rows[name]["screen"] == "ProjectTableScreen" and bag(session) == [])
        session.act("hold", "mouse", "move", "--x", 200, "--y", 200)
        time.sleep(0.2)
        session.act(name, "frame", f"P-carry-{size[0]}", "--settle", 0)
    close(session)
    time.sleep(0.4)
    inventory_key(session)
    rows["resize, then close"] = {"bag": bag(session), "pass": drawer(session) == first and bag(session) == []}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    rows = {}
    station(session, "project_table")
    fit(session, {}, [p for p in BASE if p != "belt_magnet"])
    wear(session)
    close(session)
    names = kinds(session, 27) + SECOND
    for start in range(0, len(names), 27):
        part = names[start:start + 27]
        for i, name in enumerate(part):
            session.act("fill", "command", f"item replace entity @s inventory.{i} with {name} 5")
        time.sleep(0.6)
        inventory_key(session)
        for name in part:
            store(session, [i for i in holding(session, name) if i >= 37][0])
        close(session)
    inventory_key(session)
    if bag(session):
        raise SystemExit(f"not stored: {bag(session)}")
    scroll(session, rows)
    filters(session, rows, names)
    carry(session, rows)
    close(session)
    (Path(args.evidence) / "panels.json").write_text(json.dumps(rows, indent=1) + "\n", encoding="utf-8")
    for name, row in rows.items():
        print("PASS" if row["pass"] else "FAIL", name, json.dumps(row))
    good = [r["pass"] for r in rows.values()]
    print(f"RESULT {'PASS' if all(good) else 'FAIL'} {sum(good)}/{len(good)}")


if __name__ == "__main__":
    main()
