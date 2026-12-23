"""#379, the rest of #414's client lines: nuggets, a same-metal quote comparison, a high-tier batch and queued fuel.

python scenarios/compressed_extras.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start at the title screen or in any world (it saves and quits first). A Creative Superflat world (seed 3792), played
in survival at a Project Table with a Toolmaking Module (as equipment_change.py) beside a furnace. Repairs are priced
in ninths of an ingot. At the bench one copper ingot mends half a copper tool's durability (copperBenchRepairPerUnit),
so one nugget mends about ten points, and the bench charges the fewest ninths that cover the damage. Cases:
  nugget-repair    a Copper Omni-Tool with 3 damage and 9 copper nuggets: mended for one nugget, 8 come back
  nugget-intact    an undamaged tool and 9 nuggets: no quote and no "Invest instead"; nuggets never invest (#425)
  nugget-invest    3 damage, 9 nuggets, and "Invest instead" pressed if the bench shows it: still a repair, nothing
                   invested
  same-metal       100 damage mended with 3 loose ingots, then with one Compressed Copper Block (81 ingots): both
                   spend the same ninths, and the rest comes back as change
  high-tier        150 damage and one tier-2 Compressed Copper Block (729 ingots, 6,561 ninths), shift-clicked for a
                   batch: fully mended, and the change is the rest in the fewest pieces, so spent + change = 6,561
  queued-fuel      a furnace lit by one Compressed Charcoal (8 in reserve) gets a plain coal in its fuel slot: across
                   two burn boundaries the reserve is drawn first and the coal stays
Every reading is in report.json, with the bench's visible labels for each quote.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import mcbotty  # noqa: E402
import ui  # noqa: E402
import compressed_fuel as F  # noqa: E402
import equipment_change as E  # noqa: E402
from field_manual import say  # noqa: E402
from origin_waypoint import quit_to_title  # noqa: E402

FURNACE = (18, -60, 3)
NINTHS = {"minecraft:copper_ingot": 9, "create:copper_nugget": 1, "minecraft:copper_block": 81,
          "coppermine:compressed_copper_block_1": 729, "coppermine:compressed_copper_block_2": 6561}
COUNTED = list(NINTHS) + ["coppermine:omni_tool"]


def labels(session):
    return [mcbotty.label_of(w) for _, w in mcbotty.walk(session.screen())
            if w.get("visible") and mcbotty.label_of(w)]


def counts(session):
    found = {}
    for item in COUNTED:
        line = say(session, "count", f"clear @s {item} 0")[-1]
        found[item.split(":")[1]] = int(line.split("Found ")[1].split()[0]) if "Found " in line else 0
    return found


def ninths(stock):
    return sum(NINTHS[item] * stock.get(item.split(":")[1], 0) for item in NINTHS)


def quote(session, name, damage, material, count):
    """Load the tool and material, and record the bench's slots and labels."""
    E.fresh(session, damage, material, count)
    E.open_bench(session)
    left_top = E.origin(session)
    E.load(session, left_top, "coppermine:omni_tool", material)
    time.sleep(0.8)
    session.frame(f"{name}-quote", 3)
    return left_top, {"bench": E.bench(session), "labels": labels(session)}


def nuggets(session, report):
    left_top, case = quote(session, "nugget-repair", 3, "create:copper_nugget", 9)
    E.take(session, left_top)
    case["after"] = E.bench(session)
    E.close(session)
    case["counts"], case["tool"] = counts(session), E.tool(session)
    report["nugget-repair"] = case

    left_top, case = quote(session, "nugget-intact", 0, "create:copper_nugget", 9)
    E.close(session)
    case["counts"], case["tool"] = counts(session), E.tool(session)
    report["nugget-intact"] = case

    left_top, case = quote(session, "nugget-invest", 3, "create:copper_nugget", 9)
    if "Invest instead" in case["labels"]:
        session.click("invest", "Invest instead")
        time.sleep(0.8)
        case["after_invest_button"] = {"bench": E.bench(session), "labels": labels(session)}
        session.frame("nugget-invest-pressed", 3)
    E.take(session, left_top)
    E.close(session)
    case["counts"], case["tool"] = counts(session), E.tool(session)
    report["nugget-invest"] = case


def same_metal(session, report):
    case = {}
    for name, material, count in (("ingots", "minecraft:copper_ingot", 3),
                                  ("compressed", "coppermine:compressed_copper_block_1", 1)):
        left_top, quoted = quote(session, f"same-metal-{name}", 100, material, count)
        E.take(session, left_top)
        E.close(session)
        quoted["counts"], quoted["tool"] = counts(session), E.tool(session)
        quoted["ninths_spent"] = NINTHS[material] * count - ninths(quoted["counts"])
        case[name] = quoted
    report["same-metal"] = case


def high_tier(session, report):
    left_top, case = quote(session, "high-tier", 150, "coppermine:compressed_copper_block_2", 1)
    case["before"] = counts(session)
    E.click(session, 2, left_top, shift=True)
    time.sleep(1)
    case["after"] = E.bench(session)
    session.frame("high-tier-taken", 3)
    E.close(session)
    case["counts"], case["tool"] = counts(session), E.tool(session)
    # The tool and block went onto the bench, so the starting stock is the block alone.
    case["ninths_back"] = ninths(case["counts"])
    case["ninths_spent"] = NINTHS["coppermine:compressed_copper_block_2"] - case["ninths_back"]
    report["high-tier"] = case


def queued_fuel(session, report):
    E.close(session)
    say(session, "fuel", "setblock %d %d %d minecraft:furnace[facing=north]" % FURNACE)
    say(session, "fuel", "item replace block %d %d %d container.0 with minecraft:cobblestone 64" % FURNACE)
    say(session, "fuel", "item replace block %d %d %d container.1 with coppermine:compressed_charcoal_1" % FURNACE)
    say(session, "fuel", "tick rate 100")
    time.sleep(3)
    case = {"lit": F.read(session, FURNACE)}
    say(session, "fuel", "item replace block %d %d %d container.1 with minecraft:coal" % FURNACE)
    case["queued"] = F.read(session, FURNACE)
    time.sleep(36)  # over two 1,600-tick charcoal burns at five times speed
    case["after_two_boundaries"] = F.read(session, FURNACE)
    say(session, "fuel", "tick rate 20")
    F.open_block(session, FURNACE)
    session.frame("queued-fuel", 3)
    F.close(session)
    for reading in case.values():
        reading.pop("raw", None)
    report["queued-fuel"] = case


def run(session, report):
    if session.status().get("in_world"):
        for _ in range(3):
            if not session.screen().get("present"):
                break
            session.act("close", "raw-key", "key.keyboard.escape", "click")
            time.sleep(0.5)
        quit_to_title(session)
    session.create_world("3792")
    E.command(session, "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "time set 6000",
              'setblock 0 -60 6 coppermine:project_table{StationModules:[{id:"coppermine:toolmaking_module",count:1}]}',
              "gamemode survival", "effect give @s minecraft:saturation infinite 0 true")
    nuggets(session, report)
    same_metal(session, report)
    high_tier(session, report)
    queued_fuel(session, report)
    E.close(session)
    quit_to_title(session)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    evidence = Path(args.evidence)
    evidence.mkdir(parents=True, exist_ok=True)
    session = ui.Session(args.game_dir, evidence)
    report = {}
    try:
        run(session, report)
    finally:
        (evidence / "report.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=1))


if __name__ == "__main__":
    main()
