"""#379's clarity lines: a compressed fuel tooltip and a furnace's reserve in Jade's crosshair panel.

python scenarios/fuel_reserve_jade.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start at the title screen or in any world. The scenario makes a Creative Superflat world (seed 379) and frames:
  tooltip-charcoal   a 1× Compressed Charcoal (9 charcoal) in the creative hotbar: its last line says how it burns
  tooltip-iron       a 1× Compressed Block of Iron: no fuel line
  jade-reserve       a lit furnace that took the charcoal block: Jade shows "Fuel reserve: 8 × Charcoal" and that
                     breaking the furnace returns the unused fuel
  jade-plain         a furnace lit by ordinary charcoal: no reserve lines
report.json holds each furnace's saved reserve from /data get. The bridge cannot read Jade or tooltip text, so the
frames are the record.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from field_manual import say  # noqa: E402
from origin_waypoint import quit_to_title  # noqa: E402
from seal_hint import close, hotbar_slot  # noqa: E402

RESERVE, PLAIN = "0 -60 3", "3 -60 3"


def tooltip(session, item, name):
    session.act(name, "command", "clear @s")
    session.act(name, "command", f"item replace entity @s hotbar.0 with {item}")
    time.sleep(0.5)
    session.act(name, "key", "key.inventory", "click")
    time.sleep(1)
    x, y = hotbar_slot(session)
    session.act(name, "mouse", "move", "--x", x, "--y", y)
    time.sleep(0.6)
    session.frame(name, 2)
    close(session)


def look_at(session, name, x):
    """Stand two blocks south of the furnace at (x, -60, 3) and look at its face."""
    session.act(name, "command", f"tp @s {x + 0.5} -60 5.5 180 20")
    time.sleep(1.5)
    session.frame(name, 3)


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
    session.create_world("379")
    time.sleep(3)
    for command in ("gamerule sendCommandFeedback false", "time set 6000", "gamerule doDaylightCycle false",
                    "weather clear"):
        session.act("setup", "command", command)
    tooltip(session, "coppermine:compressed_charcoal_1", "tooltip-charcoal")
    tooltip(session, "coppermine:compressed_iron_block_1", "tooltip-iron")
    session.act("setup", "command", "clear @s")
    for pos, fuel in ((RESERVE, "coppermine:compressed_charcoal_1"), (PLAIN, "minecraft:charcoal 4")):
        session.act("setup", "command", f"setblock {pos} minecraft:furnace[facing=south]")
        session.act("setup", "command", f"item replace block {pos} container.0 with minecraft:raw_iron 16")
        session.act("setup", "command", f"item replace block {pos} container.1 with {fuel}")
    time.sleep(2)
    for name, pos in (("reserve", RESERVE), ("plain", PLAIN)):
        line = " ".join(say(session, name, f"data get block {pos}"))
        found = re.search(r'fuel_reserve": \{([^}]*)\}', line)
        report[name] = found.group(1) if found else None
    look_at(session, "jade-reserve", 0)
    look_at(session, "jade-plain", 3)
    out = Path(args.evidence) / "report.json"
    out.write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    print("RESULT", json.dumps(report))


if __name__ == "__main__":
    main()
