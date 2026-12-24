"""#484: what each inventory gesture does on the belt's Workbench and on the lower Belt tab of Engines.

python scenarios/belt_gestures.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it in belt_reach.py's world. It fits the refinery belt without a magnet, which would take back what a gesture drops.
Every row starts with an empty bag and exactly 64 dirt in the belt, makes one gesture over that cell, closes the screen,
waits for anything dropped to be picked up, and passes when the bag and the belt again hold 64 between them.
A row records:
  bag_at_once           dirt in the bag, hotbar or offhand before the screen closes
  cursor_or_ground      dirt neither there nor in the belt before the screen closes (Workbench only: the bridge reads
                        neither the cursor nor the lower Belt tab's cells)
  bag_after, belt_after the split after closing
Rows on the Workbench (belt above, bag below) and on Engines with the lower Belt tab open:
  left, right, shift, double, number key, offhand key, drop key
Frames: G-*.png, taken before closing. gestures-SURFACE.json holds every row. About a minute per surface.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from belt_reach import BASE, click, command, fit, holding, inventory_key, named, origin, press, slot_at, station, wear  # noqa: E402
from project_find_memory import close  # noqa: E402

DIRT = "minecraft:dirt"
GESTURES = ("left", "right", "shift", "double", "number", "offhand", "drop")


def bag(session):
    """Dirt in the 36 slots and the offhand, from the player's own state."""
    player = session.state()["player"]
    inside = sum(i["count"] for i in player["inventory"] if not i["empty"] and i["id"] == DIRT)
    off = player.get("offhand") or {}
    return inside + (off.get("count", 0) if off.get("id") == DIRT and not any(
        i["slot"] == 40 for i in player["inventory"]) else 0)


def raw(session, key, action="click"):
    session.act("key", "raw-key", f"key.keyboard.{key}", action)
    time.sleep(0.1)


def make(session, gesture, x, y):
    session.act("aim", "mouse", "move", "--x", x, "--y", y)
    time.sleep(0.15)
    if gesture == "left":
        click(session, x, y)
    elif gesture == "right":
        click(session, x, y, 1)
    elif gesture == "shift":
        raw(session, "left.shift", "down")
        click(session, x, y)
        raw(session, "left.shift", "up")
    elif gesture == "double":
        for _ in range(2):
            session.act("click", "mouse", "click", "--x", x, "--y", y)
    else:
        raw(session, {"number": "9", "offhand": "f", "drop": "q"}[gesture])
    time.sleep(0.6)


def surface(session, name):
    """Open the surface and return the middle of the cell holding the belt's dirt (its first cell)."""
    inventory_key(session)
    left, top = origin(session)
    if name == "Workbench":
        slot = next(s for s in session.screen()["slots"] if s["menu_index"] == 10)
        return left + slot["x"] + 8, top + slot["y"] + 8
    press(session, "Engines")
    time.sleep(0.4)
    press(session, "Belt", 30)
    time.sleep(0.4)
    tab = named(session, "Inventory")
    return tab["x"] + 10, tab["y"] + 22


def drawer(session):
    """Dirt in the workbench's drawer. The bridge reports at most one stack per cell, so keep it at 64 or less."""
    return sum(s["item"]["count"] for s in session.screen()["slots"]
               if 10 <= s["menu_index"] < 37 and not s["item"]["empty"] and s["item"]["id"] == DIRT)


def stock(session):
    """Leave exactly 64 dirt in the belt and none in the bag."""
    close(session)
    inventory_key(session)
    for _ in range(6):
        if not drawer(session):
            break
        cell = next(i for i in holding(session, DIRT) if 10 <= i < 37)
        raw(session, "left.shift", "down")
        click(session, *slot_at(session, cell))
        raw(session, "left.shift", "up")
        time.sleep(0.3)
    command(session, "kill @e[type=item]", "clear @s minecraft:dirt", "item replace entity @s inventory.0 with minecraft:dirt 64")
    time.sleep(0.3)
    cell = next(i for i in holding(session, DIRT) if i >= 37)
    raw(session, "left.control", "down")
    raw(session, "left.shift", "down")
    click(session, *slot_at(session, cell))
    raw(session, "left.shift", "up")
    raw(session, "left.control", "up")
    time.sleep(0.4)
    if (bag(session), drawer(session)) != (0, 64):
        raise SystemExit(f"bad start: bag {bag(session)}, belt {drawer(session)}")
    close(session)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("surfaces", nargs="*", default=["Workbench", "Engines"])
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    station(session, "project_table")
    report = {}
    fit(session, report, [p for p in BASE if p != "belt_magnet"])  # a magnet would take back what a gesture drops
    wear(session)
    out = Path(args.evidence) / f"gestures-{'-'.join(args.surfaces)}.json"
    for name in args.surfaces:
        for gesture in GESTURES:
            stock(session)
            x, y = surface(session, name)
            make(session, gesture, x, y)
            row = {"bag_at_once": bag(session)}
            if name == "Workbench":
                row["cursor_or_ground"] = 64 - row["bag_at_once"] - drawer(session)
            session.act(gesture, "frame", f"G-{name.lower()}-{gesture}", "--settle", 0)
            close(session)
            time.sleep(2.5 if gesture == "drop" else 0.4)
            row["bag_after"] = bag(session)
            inventory_key(session)
            row["belt_after"] = drawer(session)
            row["pass"] = row["bag_after"] + row["belt_after"] == 64
            report[f"{name} {gesture}"] = row
            print(name, gesture, json.dumps(row), flush=True)
            out.write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    close(session)
    rows = [row["pass"] for key, row in report.items() if key != "fitting"]
    print("RESULT", "PASS" if all(rows) else "FAIL", f"{sum(rows)}/{len(rows)}")


if __name__ == "__main__":
    main()
