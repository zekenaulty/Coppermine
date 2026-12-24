"""#535: the crafting grid gestures use the keys chosen in Controls (Coppermine Equipment).

python scenarios/grid_keys.py bind --game-dir runs/qa-client-NAME [--grid KEY] [--store KEY] [--harness KEY]
    Run while that client is stopped. An omitted key goes back to its default.
python scenarios/grid_keys.py run --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--grid KEY] [--store KEY]
    Start it in belt_reach.py's world with the same keys. On the belt's workbench:
  fill   hold the grid key and click an oak log stack: the first grid square fills
  one    the same with right-click on cobblestone: one goes in
  other  hold the storage key and Shift, click the first square: it goes to supplies, not the bag
  alt    only when neither key is Alt: Alt-click no longer fills the grid
Each step also checks that no log is lost. Frames: K1 the ingredient hint, K2 the grid square hint, K3 the filled grid.
KEY is a raw name such as key.keyboard.y. The defaults are left.alt and left.control.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from belt_reach import BASE, click, command, fit, inventory_key, slot_at, station, wear  # noqa: E402
from project_find_memory import close  # noqa: E402

LOG, STONE = "minecraft:oak_log", "minecraft:cobblestone"
ALT, CTRL, SHIFT = "key.keyboard.left.alt", "key.keyboard.left.control", "key.keyboard.left.shift"
OPTIONS = {"grid": "key_key.coppermine.grid_fill", "store": "key_key.coppermine.belt_store",
           "harness": "key_key.coppermine.harness_engage"}


def bind(args):
    path = Path(args.game_dir) / "options.txt"
    lines = [line for line in path.read_text(encoding="utf-8").splitlines()
             if not line.startswith(tuple(f"{o}:" for o in OPTIONS.values()))]
    lines += [f"{option}:{getattr(args, name)}" for name, option in OPTIONS.items() if getattr(args, name)]
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def held(session, keys, at, button=0):
    for key in keys:
        session.act("held", "raw-key", key, "down")
    time.sleep(0.05)
    click(session, *at, button)
    for key in reversed(keys):
        session.act("held", "raw-key", key, "up")
    time.sleep(0.5)


def look(session):
    """What the grid (1-9), the shown supplies page (10-36) and the bag (37-72) hold, and where."""
    slots = {s["menu_index"]: s["item"] for s in session.screen()["slots"] if s.get("active") and not s["item"]["empty"]}
    return {"grid": {i: [s["id"], s["count"]] for i, s in slots.items() if 1 <= i <= 9},
            "bag": {i: [s["id"], s["count"]] for i, s in slots.items() if 37 <= i <= 72},
            "supplies": {i: [s["id"], s["count"]] for i, s in slots.items() if 9 < i < 37 or i > 72 and s["id"] in (LOG, STONE)}}


def total(state, item):
    return sum(count for part in state.values() for kind, count in part.values() if kind == item)


def find(state, item):
    return next(i for i, (kind, _) in state["bag"].items() if kind == item)


def hint(session, index, name):
    x, y = slot_at(session, index)
    session.act("hint", "mouse", "move", "--x", x, "--y", y)
    session.act("hint", "raw-key", SHIFT, "down")
    session.act("hint", "frame", name, "--settle", 6)
    session.act("hint", "raw-key", SHIFT, "up")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("mode", choices=("bind", "run"))
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence")
    for name in OPTIONS:
        parser.add_argument(f"--{name}")
    args = parser.parse_args()
    if args.mode == "bind":
        return bind(args)
    session = ui.Session(args.game_dir, args.evidence)
    grid, store = args.grid or ALT, args.store or CTRL
    report, steps = {"grid": grid, "store": store}, {}
    station(session, "project_table")
    fit(session, report, BASE)
    wear(session)
    command(session, "clear @s", f"item replace entity @s inventory.0 with {LOG} 16",
            f"item replace entity @s inventory.1 with {STONE} 16")
    inventory_key(session)
    before = look(session)
    hint(session, find(before, LOG), "K1-ingredient")
    held(session, (grid,), slot_at(session, find(before, LOG)))
    filled = look(session)
    steps["fill"] = filled["grid"].get(1, [""])[0] == LOG and total(filled, LOG) == 16
    held(session, (grid,), slot_at(session, find(filled, STONE)), 1)
    one = look(session)
    steps["one"] = [STONE, 1] in one["grid"].values() and total(one, STONE) == 16
    hint(session, 1, "K2-square")
    session.act("grid", "frame", "K3-filled", "--settle", 4)
    held(session, (store, SHIFT), slot_at(session, 1))
    other = look(session)
    steps["other"] = 1 not in other["grid"] and total({"s": other["supplies"]}, LOG) == filled["grid"].get(1, ["", 0])[1] \
        and total(other, LOG) == 16
    report.update(before=before, filled=filled, one=one, other=other)
    if ALT not in (grid, store):
        held(session, (ALT,), slot_at(session, find(other, STONE)))
        alt = look(session)
        steps["alt"] = alt["grid"] == other["grid"]
        report["alt"] = alt
    close(session)
    report["steps"] = steps
    (Path(args.evidence) / "report.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    print("RESULT", "PASS" if all(steps.values()) else "FAIL", json.dumps(steps), flush=True)


if __name__ == "__main__":
    main()
