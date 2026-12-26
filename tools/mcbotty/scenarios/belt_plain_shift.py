"""#571: on a worn Work Belt with no workbench, Shift-click keeps to the player's inventory and Ctrl+Shift-click stores.

python scenarios/belt_plain_shift.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it at the title screen, or in any world (it saves and quits first). It makes a Creative Superflat world (seed
571), fits only a Barrel Drawer to a Work Belt, wears it, and presses E in survival. Then:
  hint          hover an oak log stack holding Shift: the tooltip lists Shift-click, the storage click and double-click
  shift_main    Shift-click an oak log stack in the main inventory: it joins the hotbar's logs and nothing is stored
  shift_hotbar  Shift-click the hotbar's oak logs: they go to the main inventory and nothing is stored
  store         Ctrl+Shift-click an oak log stack: only that stack is stored
  store_all     Ctrl+Shift+double-click birch logs: every birch log is stored and the stone stays
  take          Shift-click the stored birch logs: they come back to the player's inventory
Each step checks its own result and the run fails on the first wrong one. Frames: P*-*.png, report.json.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import mcbotty  # noqa: E402
import ui  # noqa: E402
from belt_store_all import STOCK, totals  # noqa: E402
from belt_store_cases import wear_fitted  # noqa: E402
from origin_waypoint import quit_to_title  # noqa: E402
from project_find_memory import AIM, T, close  # noqa: E402

SUPPLIES, MAIN, HOTBAR = range(0, 27), range(27, 54), range(54, 63)  # BeltMenu.GROUPS, then the player's slots
CTRL, SHIFT = "key.keyboard.left.control", "key.keyboard.left.shift"


def slots(session, indices):
    return {s["menu_index"]: (s["item"]["id"].split(":")[1], s["item"].get("count", 1))
            for s in session.screen().get("slots", [])
            if s["menu_index"] in indices and s.get("active", True) and not s["item"]["empty"]}


def point(session, index):
    """The panel isn't centred, so measure from the previous-page button, which sits at (8, 18) in it."""
    screen = session.screen()
    button = min((w for _, w in mcbotty.walk(screen) if mcbotty.label_of(w) == "‹" and w.get("visible")),
                 key=lambda w: w["y"])  # the lower Belt tab has a hidden one of its own
    left, top = button["x"] - 8, button["y"] - 18
    slot = next(s for s in screen["slots"] if s["menu_index"] == index)
    return left + slot["x"] + 8, top + slot["y"] + 8


def click(session, index, keys, clicks=1):
    x, y = point(session, index)
    session.act("click", "mouse", "move", "--x", x, "--y", y)
    for key in keys:
        session.act("click", "raw-key", key, "down")
    for _ in range(clicks):
        session.act("click", "mouse", "click", "--x", x, "--y", y)
    for key in reversed(keys):
        session.act("click", "raw-key", key, "up")
    time.sleep(0.8)


def first(session, indices, item):
    return min(i for i, (name, _) in slots(session, indices).items() if name == item)


def record(session, report, step):
    seen = {"main": totals(slots(session, MAIN)), "hotbar": totals(slots(session, HOTBAR)),
            "supplies": sorted({name for name, _ in slots(session, SUPPLIES).values()})}
    report[step] = seen
    return seen


def expect(step, seen, **wanted):
    for part, value in wanted.items():
        if seen[part] != value:
            raise SystemExit(f"{step}: {part} is {seen[part]}, expected {value}")


def fit_drawer(session, report):
    for command in ("gamemode survival", "clear @s", "item replace entity @s weapon.offhand with coppermine:work_belt",
                    "item replace entity @s hotbar.0 with coppermine:barrel_drawer", AIM):
        session.act("fit", "command", command)
        time.sleep(0.3)
    session.act("fit", "key", "key.hotbar.1", "click")
    session.act("fit", "key", "key.sneak", "down")
    time.sleep(0.3)
    mark = session.chat_mark()
    session.act("fit", "key", "key.use", "click")
    time.sleep(1)
    session.act("fit", "key", "key.sneak", "up")
    report["fitting"] = session.chat_since(mark)
    session.act("fit", "key", "key.hotbar.9", "click")
    time.sleep(0.3)
    session.act("fit", "key", "key.swapOffhand", "click")
    time.sleep(0.8)


def run(session, report):
    fit_drawer(session, report)
    wear_fitted(session, report)
    for slot, item, count in STOCK:
        session.act("stock", "command", f"item replace entity @s {slot} with minecraft:{item} {count}")
        time.sleep(0.2)
    session.act("open", "key", "key.inventory", "click")
    time.sleep(1.5)
    report["screen"] = (session.screen_class() or "").split(".")[-1]
    if report["screen"] != "BeltScreen":
        raise SystemExit(f"E did not open the plain belt: {report['screen']}")
    start = {"main": {"oak_log": 20, "birch_log": 14}, "hotbar": {"oak_log": 6, "stone": 20, "birch_log": 2}}
    expect("before", record(session, report, "before"), supplies=[], **start)

    x, y = point(session, first(session, MAIN, "oak_log"))
    session.act("hint", "mouse", "move", "--x", x, "--y", y)
    session.act("hint", "raw-key", SHIFT, "down")
    session.frame("P1-hint", 4)
    session.act("hint", "raw-key", SHIFT, "up")

    click(session, first(session, MAIN, "oak_log"), [SHIFT])
    expect("shift_main", record(session, report, "shift_main"), supplies=[], main={"oak_log": 10, "birch_log": 14},
           hotbar={"oak_log": 16, "stone": 20, "birch_log": 2})
    session.frame("P2-shift-main", 3)
    click(session, first(session, HOTBAR, "oak_log"), [SHIFT])
    expect("shift_hotbar", record(session, report, "shift_hotbar"), supplies=[], main={"oak_log": 26, "birch_log": 14},
           hotbar={"stone": 20, "birch_log": 2})

    index = first(session, MAIN, "oak_log")
    kept = 26 - slots(session, MAIN)[index][1]
    click(session, index, [CTRL, SHIFT])
    expect("store", record(session, report, "store"), supplies=["oak_log"],
           main={**({"oak_log": kept} if kept else {}), "birch_log": 14}, hotbar={"stone": 20, "birch_log": 2})
    click(session, first(session, MAIN, "birch_log"), [CTRL, SHIFT], 2)
    expect("store_all", record(session, report, "store_all"), supplies=["birch_log", "oak_log"],
           main={"oak_log": kept} if kept else {}, hotbar={"stone": 20})
    session.frame("P3-store-all", 3)
    click(session, first(session, SUPPLIES, "birch_log"), [SHIFT])
    seen = record(session, report, "take")
    expect("take", seen, supplies=["oak_log"])
    if seen["main"].get("birch_log", 0) + seen["hotbar"].get("birch_log", 0) != 16:
        raise SystemExit(f"take: the birch logs did not all come back: {seen}")
    close(session)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {}
    if session.status().get("in_world"):
        close(session)
        quit_to_title(session)
    session.create_world("571")
    for command in ("gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 6000",
                    "weather clear", "clear @s", f"setblock {T} coppermine:project_table"):
        session.act("setup", "command", command)
        time.sleep(0.3)
    try:
        run(session, report)
        report["passed"] = True
    finally:
        out = Path(args.evidence) / "report.json"
        out.write_text(json.dumps(report, indent=1), encoding="utf-8")
        print("RESULT", json.dumps(report))


if __name__ == "__main__":
    main()
