"""#299: a pasted water-wheel rig starts its own Create network, and the original keeps its own.

python scenarios/kinetic_paste.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--preview]
Start at the title screen or in any world (it saves and quits first). Steps:
  hub      a "Coppermine Hub (multiplayer)" world (seed 299), Creative, daytime held
  wilds    use the Hub's Wilds gate with an empty hand and wait for the Wilds home. The base origin is read from the
           preview command's own refusal 40 blocks away ("Stand within 32 blocks of your base at X, Y, Z")
  rig      /clone the Hub gallery's water-wheel rig (four wheels, flume, gear train, stressometer) into the base, 2 east
           and 4 south of the origin, and pour its flume again. Vanilla's cross-dimension /clone checks loaded chunks in
           the runner's own dimension, so the same chunk columns are force-loaded in both dimensions
  original goggles on the original wheel and stressometer; their network id, capacity, stress and source read with /data
  preview  only with --preview: /coppermine rtp home preview, which pastes the base 3,000-10,000 blocks away through the
           same WorldEdit EditSession. On seed 299 the search timed out twice (300 s), so it is optional
  paste    WorldEdit copy of the rig (wand held, pivot at the selection minimum) and paste 20 blocks south. This is the
           EditSession paste the #299 fix (#302) changed, which the preview and a Wilds move also use
  compare  the copy's network id, capacity and sources; items on the ground around both rigs; goggles on the copy
  stop     the original's water removed: the original should stop and lose its network, the copy should keep running
Every reading is in report.json; frames are named after the step.
"""
import argparse
import json
import math
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import mcbotty  # noqa: E402
import ui  # noqa: E402
from field_manual import say  # noqa: E402
from hub_no_progress import aim, chat, log_mark  # noqa: E402
from origin_waypoint import quit_to_title  # noqa: E402

GATE, GATE_STAND = (-7, 63, 15), (-6.5, 64, 17.5)  # the Hub's Wilds gate is a floor block
RIG_LOW, RIG_HIGH = (-28, 63, -24), (-8, 73, -14)  # the Hub gallery's water-wheel rig (as hub_no_progress.py)
RIG_SHIFT = (2, -1, 4)  # rig minimum, from the Wilds base origin; the Hub floor layer lands on the ground layer
PASTE_SHIFT = 20  # blocks south for the WorldEdit copy
# Inside the rig, from its minimum corner: a wheel, the stressometer, where a player stands for each, and the flume.
WHEEL, GAUGE = (6, 2, 4), (13, 7, 5)
WHEEL_STAND, GAUGE_STAND = (6.5, 1, 8.5), (13.5, 7, 2.5)
FLUME_LOW, FLUME_HIGH = (4, 1, 1), (10, 1, 4)  # the source row is the flume's north edge


def add(a, b):
    return tuple(x + y for x, y in zip(a, b))


def centre(pos):
    """A block's centre for /tp: "%d.5" would put -932.5 in block -933 for a negative coordinate."""
    return "%s %d %s" % (pos[0] + 0.5, pos[1], pos[2] + 0.5)


def block(session, pos):
    return say(session, "data", "data get block %d %d %d" % tuple(pos))[-1]


def network(text):
    """The kinetic readings /data get prints: speed, network id, capacity, stress and rotation source."""
    found = {}
    for key, pattern in (("speed", r"Speed: (-?[\d.]+)f"), ("id", r"Id: (-?\d+)L"), ("capacity", r"Capacity: ([\d.]+)f"),
                         ("stress", r"Stress: ([\d.]+)f"), ("source", r"Source: \[I; (-?\d+), (-?\d+), (-?\d+)\]")):
        match = re.search(r"(?<![A-Za-z])" + pattern, text)  # Capacity, not AddedCapacity
        if match:
            found[key] = list(map(int, match.groups())) if key == "source" else match.group(1)
    return found


def items_near(session, low, high):
    """Identify and clear the item entities in a box of the Wilds."""
    box = "x=%d,y=%d,z=%d,dx=%d,dy=%d,dz=%d" % (*low, *(h - l for h, l in zip(high, low)))
    found = []
    for _ in range(12):
        line = " ".join(say(session, "items", f"execute in coppermine:wilds run data get entity @e[type=item,{box},limit=1]"))
        item = re.search(r'Item: \{count: (\d+), id: "([^"]+)"', line)
        pos = re.search(r"Pos: \[([-\d.]+)d, ([-\d.]+)d, ([-\d.]+)d\]", line)
        if not item:
            break
        found.append(f"{item.group(1)} {item.group(2)} at {tuple(int(float(v)) for v in pos.groups())}")
        say(session, "items", f"execute in coppermine:wilds run kill @e[type=item,{box},limit=1]")
    return found


def hub(session, report):
    if session.status().get("in_world"):
        for _ in range(3):
            if not session.screen().get("present"):
                break
            session.act("close", "raw-key", "key.keyboard.escape", "click")
            time.sleep(0.5)
        quit_to_title(session)
    session.create_world("299", "Coppermine Hub (multiplayer)")
    time.sleep(5)
    settle(session, report)


def settle(session, report):
    """Hold the time, weather and mobs still, and check the gate is there."""
    for command in ("gamerule sendCommandFeedback true", "time set 6000", "weather clear", "gamerule doDaylightCycle false",
                    "gamerule doWeatherCycle false", "gamerule doMobSpawning false"):
        say(session, "hub", command)
    report["gate"] = say(session, "hub", "execute if block %d %d %d coppermine:wilds_home_gate" % GATE)[-1]


def wilds(session, report):
    say(session, "wilds", "item replace entity @s weapon.mainhand with minecraft:air")
    aim(session, GATE_STAND, GATE)
    mark = log_mark(session)
    session.act("gate", "key", "key.use", "click")
    for _ in range(60):
        time.sleep(6)
        if "wilds" in say(session, "dim", "data get entity @s Dimension")[-1]:
            break
    else:
        raise SystemExit("no Wilds home after six minutes")
    report["gate_chat"] = chat(session, mark)[0]
    time.sleep(4)
    session.frame("wilds-home", 4)
    feet = re.search(r"\[([-\d.]+)d, ([-\d.]+)d, ([-\d.]+)d\]", say(session, "pos", "data get entity @s Pos")[-1])
    arrival = (math.floor(float(feet.group(1))), round(float(feet.group(2))), math.floor(float(feet.group(3))))
    say(session, "far", "tp @s %d 120 %d" % (arrival[0], arrival[2] - 40))
    time.sleep(1)
    refusal = " ".join(say(session, "far", "coppermine rtp home preview"))
    origin = tuple(map(int, re.search(r"base at (-?\d+), (-?\d+), (-?\d+)", refusal).groups()))
    say(session, "back", f"tp @s {centre(arrival)} 180 0")
    report["arrival"], report["origin"] = arrival, origin
    return arrival, origin


def rig(session, report, origin):
    low = add(origin, RIG_SHIFT)
    high = add(low, tuple(h - l for h, l in zip(RIG_HIGH, RIG_LOW)))
    paste = add(low, (0, 0, PASTE_SHIFT))
    paste_high = add(high, (0, 0, PASTE_SHIFT))
    # Vanilla checks a cross-dimension clone's corners in the runner's dimension, so load both columns in both.
    for where in ("", "execute in minecraft:overworld run "):
        for a, b in ((RIG_LOW, RIG_HIGH), (low, high), (paste, paste_high)):
            say(session, "load", f"{where}forceload add {a[0]} {a[2]} {b[0]} {b[2]}")
    time.sleep(4)
    report["clone"] = say(session, "rig", "clone from minecraft:overworld %d %d %d %d %d %d to coppermine:wilds %d %d %d"
                          % (*RIG_LOW, *RIG_HIGH, *low))[-1]
    flume_low, flume_high = add(low, FLUME_LOW), add(low, FLUME_HIGH)
    # A cloned flume has its water but no current; pour it again from the source row as a builder would.
    say(session, "rig", "fill %d %d %d %d %d %d minecraft:air replace minecraft:water" % (*flume_low, *flume_high))
    report["pour"] = say(session, "rig", "fill %d %d %d %d %d %d minecraft:water" % (*flume_low, *flume_high[:2], flume_low[2]))[-1]
    say(session, "rig", "kill @e[type=item]")
    time.sleep(10)
    return low, high, paste


def look(session, name, low, spot, stand):
    aim(session, add(low, stand), add(low, spot))
    session.frame(name, 4)


def run(session, report, preview=False):
    hub(session, report)
    arrival, origin = wilds(session, report)
    low, high, paste = rig(session, report, origin)
    say(session, "goggles", "item replace entity @s armor.head with create:goggles")
    report["original_wheel"] = network(block(session, add(low, WHEEL)))
    report["original_gauge"] = network(block(session, add(low, GAUGE)))
    look(session, "original-wheel", low, WHEEL, WHEEL_STAND)
    look(session, "original-gauge", low, GAUGE, GAUGE_STAND)

    if preview:
        say(session, "preview", f"tp @s {centre(arrival)} 180 0")
        mark = log_mark(session)
        say(session, "preview", "coppermine rtp home preview 19 12")
        for _ in range(70):
            time.sleep(5)
            lines = chat(session, mark)[0]
            if any(word in line for line in lines for word in ("test clone created", "Clone pasted", "stopped", "timed out")):
                break
        report["preview_chat"] = chat(session, mark)[0]
        say(session, "preview", f"execute in coppermine:wilds run tp @s {centre(arrival)}")
        time.sleep(3)

    say(session, "wand", "item replace entity @s hotbar.0 with coppermine:worldedit_wand")
    session.act("wand", "key", "key.hotbar.1", "click")
    time.sleep(2)
    say(session, "paste", "kill @e[type=item]")
    report["paste"] = {}
    for command in ("worldedit pivot set selection_min", "worldedit sel mode cuboid",
                    "worldedit sel pos1 %d %d %d" % low, "worldedit sel pos2 %d %d %d" % high, "worldedit copy",
                    "worldedit paste --at %d %d %d" % paste):
        report["paste"][command] = say(session, "paste", command)[-1]
    time.sleep(10)
    around = (add(low, (-6, -4, -6)), add(high, (6, 8, PASTE_SHIFT + 6)))
    report["items_after_paste"] = items_near(session, *around)
    report["copy_wheel"] = network(block(session, add(paste, WHEEL)))
    report["copy_gauge"] = network(block(session, add(paste, GAUGE)))
    look(session, "copy-wheel", paste, WHEEL, WHEEL_STAND)
    look(session, "copy-gauge", paste, GAUGE, GAUGE_STAND)

    report["stop_original"] = say(session, "stop", "fill %d %d %d %d %d %d minecraft:air replace minecraft:water" % (*low, *high))[-1]
    time.sleep(8)
    report["stopped_original_wheel"] = network(block(session, add(low, WHEEL)))
    report["stopped_original_gauge"] = network(block(session, add(low, GAUGE)))
    report["running_copy_wheel"] = network(block(session, add(paste, WHEEL)))
    report["running_copy_gauge"] = network(block(session, add(paste, GAUGE)))
    report["items_after_stop"] = items_near(session, *around)
    look(session, "original-gauge-stopped", low, GAUGE, GAUGE_STAND)
    look(session, "copy-gauge-running", paste, GAUGE, GAUGE_STAND)
    perch = add(high, (11, 22, 6))  # well above the rig and any hill beside it
    say(session, "view", "setblock %d %d %d minecraft:barrier" % add(perch, (0, -1, 0)))
    say(session, "view", f"tp @s {centre(perch)} 108 45")
    time.sleep(2)
    session.frame("both-rigs", 4)
    say(session, "view", "forceload remove all")
    say(session, "view", "execute in minecraft:overworld run forceload remove all")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--preview", action="store_true", help="also try /coppermine rtp home preview (can time out)")
    args = parser.parse_args()
    evidence = Path(args.evidence)
    evidence.mkdir(parents=True, exist_ok=True)
    session = ui.Session(args.game_dir, evidence)
    report = {}
    try:
        run(session, report, args.preview)
    finally:
        (evidence / "report.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=1))


if __name__ == "__main__":
    main()
