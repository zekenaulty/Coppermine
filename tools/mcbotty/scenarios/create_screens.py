"""#504: Create's screens the pack builds like the Phase 4 pilot (Dec 26), one frame each.

python scenarios/create_screens.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Joins the most recently played world in survival, at X 250, Y -60, Z -200 (on a superflat floor). It uses Create's clipboard, schedule, package filter and linked
controller from the hand, then places each Create block that opens a screen two blocks ahead and uses it with an
empty hand. A frame is taken whenever a screen opens, named create-ITEM or create-BLOCK. report.json records each
one's screen class, or "" where nothing opened (a block that needs a network, a target or a seated keeper first).
Each block is set back to air, and the hotbar is cleared; nothing else in the world is changed.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402
from seal_hint import close  # noqa: E402

HELD = ["clipboard", "schedule", "package_filter", "linked_controller"]
BLOCKS = ["schematic_table", "schematicannon", "sequenced_gearshift", "stockpile_switch", "redstone_requester",
          "package_frogport", "white_postbox", "stock_ticker", "factory_gauge", "display_link", "elevator_contact"]


def command(session, *texts):
    for text in texts:
        session.act("cmd", "command", text)
        time.sleep(0.35)


def shoot(session, step, name):
    """Frame NAME with the cursor in the corner, if a screen opened (a mouse move with none open turns the camera).
    Returns the screen's class name, or "" when none opened."""
    screen = session.screen_class()
    if screen:
        session.act(step, "mouse", "move", "--x", 4, "--y", 4)
        time.sleep(0.4)
        session.frame(name, 2)
    return screen.split(".")[-1] if screen else ""


def shut(session):
    for _ in range(3):
        if session.screen_class():
            close(session)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    shut(session)
    report = {}
    # Away from the other scenarios' sites (X 376, Z -90 to -360): a brass table cloth one left there crashed
    # Create's cloth model under Sodium when its chunk was meshed again (Dec 26).
    command(session, "gamemode survival", "time set noon", "weather clear", "clear @s", "tp @s 250 -60 -200 0 0")
    time.sleep(2.0)
    for item in HELD:
        command(session, f"item replace entity @s hotbar.0 with create:{item}", "tp @s ~ ~ ~ 0 -60")
        session.act(item, "key", "key.hotbar.1", "click")
        time.sleep(0.6)
        session.act(item, "key", "key.use", "click")
        time.sleep(1.5)
        if not session.screen_class():  # the linked controller opens its screen on a sneaking use
            session.act(item, "raw-key", "key.keyboard.left.shift", "down")
            session.act(item, "key", "key.use", "click")
            session.act(item, "raw-key", "key.keyboard.left.shift", "up")
            time.sleep(1.5)
        report[item] = shoot(session, item, f"create-{item}")
        shut(session)
    command(session, "clear @s")
    for block in BLOCKS:
        command(session, "tp @s ~ ~ ~ 0 35", f"setblock ~ ~ ~2 create:{block} replace")
        time.sleep(1.0)
        session.act(block, "key", "key.use", "click")
        time.sleep(1.5)
        report[block] = shoot(session, block, f"create-{block}")
        shut(session)
        command(session, "setblock ~ ~ ~2 minecraft:air replace")
    command(session, "clear @s", "gamemode creative")
    session.act("done", "release-all")
    Path(args.evidence, "report.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    print("RESULT", json.dumps(report))


if __name__ == "__main__":
    main()
