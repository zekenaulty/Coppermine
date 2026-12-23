"""#386: every copy of the Millwright's Field Manual opens on THE MILLWRIGHT and pages through to FIND THE NEXT PAGE.

python scenarios/field_manual.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it at the title screen, or in any world (it saves and quits first). It makes a "Coppermine Hub (multiplayer)" world
(seed 386), switches to survival as a visiting player would be, and checks, in order:
  starter   the copy the Hub's welcome hands out on the first visit, used from the hotbar
  lectern   the entrance lectern's book, at (0, 64, 27)
  guide     a copy from /coppermine guide, after clearing the starter copy
  crafted   a copy crafted at a crafting table from a book and a copper ingot (the craft itself in Creative)
  rejoined  the crafted copy again after Save and Quit and rejoining
For each it records the screen class and saves <case>-first.png and, after paging to the end with Page Down,
<case>-last.png. report.json also holds the held item's id read back with /data get.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import quit_to_title  # noqa: E402
from storage_kit_repaint import rejoin  # noqa: E402

MANUAL = "coppermine:workshop_manual"
PAGES = 90  # more Page Downs than the manual has pages; the forward button stops at the end


def say(session, step, command):
    """Run a command with feedback on and return the chat lines it added to the client log."""
    log = Path(session.game_dir) / "logs" / "latest.log"
    mark = len(log.read_text(encoding="utf-8", errors="replace"))
    session.act(step, "command", "gamerule sendCommandFeedback true")
    session.act(step, "command", command)
    time.sleep(1.2)
    session.act(step, "command", "gamerule sendCommandFeedback false")
    text = log.read_text(encoding="utf-8", errors="replace")[mark:]
    return [line.split("[CHAT] ", 1)[1] for line in text.splitlines() if "[CHAT] " in line]


def held(session, step):
    lines = say(session, step, "data get entity @s SelectedItem.id")
    found = [m.group(1) for line in lines for m in [re.search(r'"([a-z0-9_:]+)"', line)] if m]
    return found[-1] if found else None


def close(session):
    for _ in range(3):
        if not session.screen_class():
            return
        session.act("close", "raw-key", "key.keyboard.escape", "click")
        time.sleep(0.6)


def read_book(session, case):
    """Frame the open book's first page, Page Down to the end, frame the last page, and close it."""
    # A book pauses a singleplayer game, so its frames cannot wait for ticks.
    opened = session.screen_class()
    time.sleep(0.5)
    result = {"screen": opened, "first": session.frame(f"{case}-first").name}
    for _ in range(PAGES):
        session.act(case, "raw-key", "key.keyboard.page.down", "click")
    time.sleep(0.5)
    result["last"] = session.frame(f"{case}-last").name
    close(session)
    return result


def use_held(session, case):
    """Select the hotbar slot holding a manual (a shift-clicked craft lands in the last free one) and use it."""
    item = None
    for slot in range(1, 10):
        session.act(case, "key", f"key.hotbar.{slot}", "click")
        time.sleep(0.3)
        item = held(session, case)
        if item == MANUAL:
            break
    session.act(case, "key", "key.use", "click")
    time.sleep(1.5)
    result = read_book(session, case)
    result["held"] = item
    return result


def click_slot(session, step, screen, x, y, width=176, height=166):
    """Click a container slot's centre: x and y are the slot's position inside the 176 x 166 container image."""
    left = (screen["gui_width"] - width) // 2
    top = (screen["gui_height"] - height) // 2
    session.act(step, "mouse", "click", "--x", left + x + 8, "--y", top + y + 8)
    time.sleep(0.35)


def craft(session, report):
    """Book and copper ingot in a crafting table's grid, then shift-click the result.

    In the Hub a survival player wearing the starter Work Belt cannot open an inventory (see report.json's note), so
    this one step runs in Creative at a crafting table placed for it, then returns to survival.
    """
    for command in ("gamemode creative", f"clear @s {MANUAL}", "setblock 0 64 30 minecraft:crafting_table",
                    "item replace entity @s hotbar.0 with minecraft:book",
                    "item replace entity @s hotbar.1 with minecraft:copper_ingot",
                    "item replace entity @s hotbar.8 with minecraft:air", "tp @s 0.5 64 28.6 0 30.5"):
        session.act("crafted", "command", command)
        time.sleep(0.3)
    session.act("crafted", "key", "key.hotbar.9", "click")
    time.sleep(0.8)
    session.act("crafted", "key", "key.use", "click")
    time.sleep(1.2)
    screen = session.screen()
    report["craft_screen"] = screen.get("class")
    if not (screen.get("class") or "").endswith("CraftingScreen"):
        close(session)
        raise SystemExit(f"crafted: expected a crafting table, got {screen.get('class')}")
    click_slot(session, "crafted", screen, 8, 142)       # pick up the book
    click_slot(session, "crafted", screen, 30, 17)       # grid, top left
    click_slot(session, "crafted", screen, 8 + 18, 142)  # pick up the copper ingot
    click_slot(session, "crafted", screen, 48, 17)       # grid, top middle
    session.frame("crafted-grid", 3)
    session.act("crafted", "raw-key", "key.keyboard.left.shift", "down")
    click_slot(session, "crafted", screen, 124, 35)      # result
    session.act("crafted", "raw-key", "key.keyboard.left.shift", "up")
    close(session)
    for command in ("setblock 0 64 30 minecraft:air", "gamemode survival"):
        session.act("crafted", "command", command)
    report["after_craft"] = say(session, "crafted", f"clear @s {MANUAL} 0")


def sky(session):
    """Use books looking up: a survival player's item use on a Hub block is refused by design."""
    session.act("aim", "command", "tp @s ~ ~ ~ ~ -60")
    time.sleep(0.6)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {}
    if session.status().get("in_world"):
        quit_to_title(session)
    session.create_world("386", "Coppermine Hub (multiplayer)")
    for command in ("gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 6000",
                    "weather clear", "gamemode survival"):
        session.act("setup", "command", command)
    time.sleep(4)  # the welcome hands the manual out on a 40-tick check
    report["starter_count"] = say(session, "starter", f"clear @s {MANUAL} 0")
    sky(session)
    report["starter"] = use_held(session, "starter")

    # A player may also use the manual looking at the plaza floor.
    session.act("floor", "command", "tp @s ~ ~ ~ ~ 60")
    time.sleep(0.6)
    session.act("floor", "key", "key.use", "click")
    time.sleep(1.5)
    report["starter_at_floor"] = {"screen": session.screen_class(), "frame": session.frame("starter-floor").name}
    close(session)

    session.act("lectern", "key", "key.hotbar.9", "click")
    session.act("lectern", "command", "tp @s 0.5 64 28.9 180 38")
    time.sleep(1)
    report["lectern_target"] = session.state().get("crosshair")
    session.act("lectern", "key", "key.use", "click")
    time.sleep(1.5)
    report["lectern"] = read_book(session, "lectern")

    report["guide_reply"] = say(session, "guide", f"clear @s {MANUAL}") + say(session, "guide", "coppermine guide")
    sky(session)
    report["guide"] = use_held(session, "guide")

    craft(session, report)
    sky(session)
    report["crafted"] = use_held(session, "crafted")

    rejoin(session)
    sky(session)
    report["rejoined"] = use_held(session, "rejoined")

    out = Path(args.evidence) / "report.json"
    out.write_text(json.dumps(report, indent=1), encoding="utf-8")
    print(json.dumps(report, indent=1))


if __name__ == "__main__":
    main()
