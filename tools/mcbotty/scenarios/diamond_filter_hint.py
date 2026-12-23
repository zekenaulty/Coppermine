"""#399's Diamond filter hint: the Fired Carbon Pellet's tooltip, its JEI pages and the diamond quest card.

python scenarios/diamond_filter_hint.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start at the title screen or in any world. The scenario makes a Creative Superflat world (seed 399), hovers Fired
Carbon Pellets in the creative hotbar (pellet-tooltip), presses R over them and frames JEI's first three categories
(pellet-jei-1..3, Information among them), then opens the quest book on "A stone the quarry never found" with its
prerequisite complete (card-open, card-end after scrolling). The tooltip's last line, the Information page and the
card's last paragraph should all say: "Set the basin's output filter to Diamond. Otherwise, a running press can
compact nine diamonds into a Diamond Block." The bridge cannot read tooltip or card text, so the frames are the record.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import quit_to_title  # noqa: E402
from quest_glance_cards import close as close_book, open_card, scroll_to_end  # noqa: E402
from seal_hint import close, hotbar_slot  # noqa: E402

CARD = "06C55C232E71B4FD"  # quarryworks.carbon_sample
NEEDS = "55E912DCCE879893"


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {}
    if session.status().get("in_world"):
        for _ in range(3):
            if session.screen_class():
                close(session)
        quit_to_title(session)
    session.create_world("399")
    time.sleep(3)
    for command in ("gamerule sendCommandFeedback false", "time set 6000", "gamerule doDaylightCycle false",
                    "weather clear", "clear @s", "item replace entity @s hotbar.0 with coppermine:fired_carbon_pellet 8"):
        session.act("setup", "command", command)
    time.sleep(0.5)
    session.act("tooltip", "key", "key.inventory", "click")
    time.sleep(1)
    report["inventory_screen"] = session.screen_class().split(".")[-1]
    x, y = hotbar_slot(session)
    session.act("tooltip", "mouse", "move", "--x", x, "--y", y)
    time.sleep(0.6)
    session.frame("pellet-tooltip", 2)
    session.act("jei", "raw-key", "key.keyboard.r", "click")
    time.sleep(1.2)
    report["jei_screen"] = session.screen_class().split(".")[-1]
    session.act("jei", "mouse", "move", "--x", 4, "--y", 4)
    for page in range(3):  # Shift+Page Down moves to the next category
        if page:
            session.act("jei", "raw-key", "key.keyboard.left.shift", "down")
            session.act("jei", "raw-key", "key.keyboard.page.down", "click")
            session.act("jei", "raw-key", "key.keyboard.left.shift", "up")
            time.sleep(0.8)
        session.frame(f"pellet-jei-{page + 1}", 2)
    for _ in range(3):
        if session.screen_class():
            close(session)
    session.act("card", "command", f"ftbquests change_progress @s complete {NEEDS}")
    session.act("card", "command", f"ftbquests change_progress @s reset {CARD}")
    time.sleep(1)
    open_card(session, CARD)
    report["card_screen"] = session.screen_class().split(".")[-1]
    session.frame("card-open", 5)
    scroll_to_end(session, "card-end")
    close_book(session)
    out = Path(args.evidence) / "report.json"
    out.write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    print("RESULT", json.dumps(report))


if __name__ == "__main__":
    main()
