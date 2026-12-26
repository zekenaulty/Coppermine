"""#482: Ctrl+Shift+double-click in the belt's workbench stores every matching stack from the player's inventory.

python scenarios/belt_store_all.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it at the title screen, or in any world (it saves and quits first). It makes a Creative Superflat world (seed
482), fits a workshop socket, Project Table and Barrel Drawer to an off-hand Work Belt at a placed table, swaps the belt to the main
hand and uses it, which opens the belt's workbench. Then, in survival:
  single        Ctrl+Shift-click one oak log stack: only that stack is stored (#132's shortcut, unchanged)
  double        Ctrl+Shift+double-click another oak log stack: every oak log stack is stored, the stone stays
  carried       pick up the stone stack, then Ctrl+Shift+double-click a birch log stack: every birch log stack is
                stored and the stone stays on the cursor (it is back in the inventory once the screen closes)
Frames: S*-*.png. report.json holds the player's slot contents after every step.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import quit_to_title  # noqa: E402
from project_find_memory import AIM, TABLE, T, close, find_box, use_belt  # noqa: E402

PLAYER = range(37, 73)  # ProjectTableMenu.PLAYER .. END_PLAYER
STOCK = (("hotbar.2", "oak_log", 6), ("inventory.0", "oak_log", 10), ("inventory.4", "oak_log", 3),
         ("inventory.8", "oak_log", 7), ("hotbar.4", "stone", 20), ("inventory.12", "birch_log", 5),
         ("inventory.20", "birch_log", 9), ("hotbar.6", "birch_log", 2))


def player_slots(session):
    """Every player slot of the open workbench that holds something: menu index -> (item, count)."""
    return {s["menu_index"]: (s["item"]["id"].split(":")[1], s["item"].get("count", 1))
            for s in session.screen().get("slots", [])
            if s["menu_index"] in PLAYER and s.get("active") and not s["item"]["empty"]}


def totals(slots):
    out = {}
    for item, count in slots.values():
        out[item] = out.get(item, 0) + count
    return out


def record(session, report, step):
    slots = player_slots(session)
    report[step] = {"slots": {str(k): v for k, v in sorted(slots.items())}, "totals": totals(slots),
                    "screen": session.screen_class().split(".")[-1]}


def point(session, menu_index):
    box = find_box(session)
    left, top = box["x"] - 7, box["y"] - 2
    slot = next(s for s in session.screen()["slots"] if s["menu_index"] == menu_index)
    return left + slot["x"] + 8, top + slot["y"] + 8


def first(session, item):
    return min(i for i, (name, _) in player_slots(session).items() if name == item)


def store_click(session, menu_index, clicks):
    """Hold Ctrl+Shift and click the slot once or twice in quick succession."""
    x, y = point(session, menu_index)
    session.act("store", "mouse", "move", "--x", x, "--y", y)
    session.act("store", "raw-key", "key.keyboard.left.control", "down")
    session.act("store", "raw-key", "key.keyboard.left.shift", "down")
    for _ in range(clicks):
        session.act("store", "mouse", "click", "--x", x, "--y", y)
    session.act("store", "raw-key", "key.keyboard.left.shift", "up")
    session.act("store", "raw-key", "key.keyboard.left.control", "up")
    time.sleep(0.8)


def fit_belt(session, report):
    for command in ("gamemode survival", "clear @s", "item replace entity @s weapon.offhand with coppermine:work_belt",
                    "item replace entity @s hotbar.0 with coppermine:foldstone_fitting",
                    "item replace entity @s hotbar.1 with coppermine:project_table",
                    "item replace entity @s hotbar.2 with coppermine:barrel_drawer", AIM):
        session.act("fit", "command", command)
        time.sleep(0.3)
    mark = session.chat_mark()
    for slot in (1, 2, 3):
        session.act("fit", "key", f"key.hotbar.{slot}", "click")
        time.sleep(0.3)
        session.act("fit", "key", "key.sneak", "down")
        time.sleep(0.3)
        session.act("fit", "key", "key.use", "click")
        time.sleep(1)
        session.act("fit", "key", "key.sneak", "up")
    report["fitting"] = session.chat_since(mark)
    for slot, item, count in STOCK:
        session.act("fit", "command", f"item replace entity @s {slot} with minecraft:{item} {count}")
        time.sleep(0.2)
    session.act("fit", "key", "key.hotbar.9", "click")
    time.sleep(0.3)
    session.act("fit", "key", "key.swapOffhand", "click")
    time.sleep(0.8)


def run(session, report):
    fit_belt(session, report)
    use_belt(session)
    report["screen"] = session.screen_class().split(".")[-1]
    if not report["screen"].endswith(TABLE):
        raise SystemExit(f"the belt's workbench did not open: {report['screen']}")
    record(session, report, "before")
    session.frame("S1-before", 3)

    store_click(session, first(session, "oak_log"), 1)
    record(session, report, "single")
    session.frame("S2-single", 3)

    store_click(session, first(session, "oak_log"), 2)
    record(session, report, "double")
    session.frame("S3-double", 3)

    stone = first(session, "stone")
    x, y = point(session, stone)
    session.act("carry", "mouse", "click", "--x", x, "--y", y)
    time.sleep(0.6)
    record(session, report, "picked_up")
    store_click(session, first(session, "birch_log"), 2)
    record(session, report, "carried")
    session.act("carry", "mouse", "move", "--x", x + 30, "--y", y - 30)
    session.frame("S4-carried", 3)
    close(session)
    time.sleep(0.5)
    inventory = session.state().get("player", {}).get("inventory", [])
    report["closed_inventory"] = {}
    for item in inventory:
        if not item.get("empty"):
            name = item["id"].split(":")[1]
            report["closed_inventory"][name] = report["closed_inventory"].get(name, 0) + item.get("count", 1)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {}
    if session.status().get("in_world"):
        quit_to_title(session)
    session.create_world("482")
    for command in ("gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 6000",
                    "weather clear", "clear @s", f"setblock {T} coppermine:project_table"):
        session.act("setup", "command", command)
        time.sleep(0.3)
    try:
        run(session, report)
    finally:
        out = Path(args.evidence) / "report.json"
        out.write_text(json.dumps(report, indent=1), encoding="utf-8")
    print("RESULT", json.dumps(report))


if __name__ == "__main__":
    main()
