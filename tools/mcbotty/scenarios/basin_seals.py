"""#399: Ceramic Seals and diamonds in a basin under a hand-cranked Mechanical Press, the way the original report made them.

python scenarios/basin_seals.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it in a Creative world with commands. A basin sits two blocks under a Mechanical Press, with a Hand Crank on the
press's shaft. Each case starts from a fresh, empty basin. Items are dropped onto the basin one stack at a time, in the
case's order, as a player would throw them. The player then holds use on the crank (32 RPM) until the basin stops
changing. The basin's saved contents are read with `/data get` before and after, so counts don't depend on a frame.

Cases follow #414's workshop checks:
  seals-8-4, seals-4-8       8 chips and 4 dust, then dust first: 4 seals each
  seals-5-2, seals-4-3       2 seals, plus one chip or one dust
  uneven-4-1, uneven-2-4     no filter: quartz or a clay ball instead of a seal (accepted behaviour)
  filtered-4-1, -2-4         a Ceramic Seal filter: 1 seal and the rest left over
  running-chips-first        4 chips into a turning press, then 2 dust: the chips go to quartz first
  running-dust-first         2 dust, then 4 chips, into a turning press: 2 seals
  diamond                    a kindled Blaze Burner, a Diamond filter, 16 fired carbon pellets and 2 quartz: 2 diamonds
  diamond-unfiltered         the same with no filter: 2 diamonds
  diamond-unfiltered-9       no filter, 72 pellets and 9 quartz: the press compacts the nine diamonds into a Diamond Block
  diamond-spare-quartz       no filter, 16 pellets and 6 quartz: 2 diamonds, and the 4 spare quartz become a Quartz Block
  diamond-filtered-9, -spare the same two with a Diamond filter: 9 diamonds; 2 diamonds and 4 quartz
Frames: <case>-loaded before cranking (not for the running cases) and <case>-done after, looking into the basin from a
glass post with the HUD hidden.
"""
import argparse
import json
import math
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402

BASIN = (20, -60, 20)
PRESS = (20, -58, 20)
CRANK = (21, -58, 20)
STAND = (22.8, -60.0, 20.5)        # east of the crank, in reach
CAMERA = (18.5, -58.0, 18.5)       # on a glass post north-west of the basin, looking down into it under the press
CHIPS, DUST, SEAL = "coppermine:quartz_chips", "coppermine:clay_dust", "coppermine:ceramic_seal"
PELLET, QUARTZ = "coppermine:fired_carbon_pellet", "minecraft:quartz"

# name, loads in order, filter, running (crank while loading), heated, expected final contents (inputs and outputs)
CASES = [
    ("seals-8-4", [(CHIPS, 8), (DUST, 4)], None, False, False, {SEAL: 4}),
    ("seals-4-8", [(DUST, 4), (CHIPS, 8)], None, False, False, {SEAL: 4}),
    ("seals-5-2", [(CHIPS, 5), (DUST, 2)], None, False, False, {SEAL: 2, CHIPS: 1}),
    ("seals-4-3", [(CHIPS, 4), (DUST, 3)], None, False, False, {SEAL: 2, DUST: 1}),
    ("uneven-4-1", [(CHIPS, 4), (DUST, 1)], None, False, False, {QUARTZ: 1, DUST: 1}),
    ("uneven-2-4", [(CHIPS, 2), (DUST, 4)], None, False, False, {"minecraft:clay_ball": 1, CHIPS: 2}),
    ("filtered-4-1", [(CHIPS, 4), (DUST, 1)], SEAL, False, False, {SEAL: 1, CHIPS: 2}),
    ("filtered-2-4", [(CHIPS, 2), (DUST, 4)], SEAL, False, False, {SEAL: 1, DUST: 3}),
    ("running-chips-first", [(CHIPS, 4), (DUST, 2)], None, True, False, {QUARTZ: 1, DUST: 2}),
    ("running-dust-first", [(DUST, 2), (CHIPS, 4)], None, True, False, {SEAL: 2}),
    ("diamond", [(PELLET, 16), (QUARTZ, 2)], "minecraft:diamond", False, True, {"minecraft:diamond": 2}),
    # #414: without a filter, look for re-pressed outputs, quartz blocks and diamond blocks. The press compacts nine
    # diamonds, or four spare quartz, into a block (recorded on #399, awaiting the owner); a Diamond filter prevents it.
    ("diamond-unfiltered", [(PELLET, 16), (QUARTZ, 2)], None, False, True, {"minecraft:diamond": 2}),
    ("diamond-unfiltered-9", [(PELLET, 64), (PELLET, 8), (QUARTZ, 9)], None, False, True, {"minecraft:diamond_block": 1}),
    ("diamond-spare-quartz", [(PELLET, 16), (QUARTZ, 6)], None, False, True,
     {"minecraft:diamond": 2, "minecraft:quartz_block": 1}),
    ("diamond-filtered-9", [(PELLET, 64), (PELLET, 8), (QUARTZ, 9)], "minecraft:diamond", False, True,
     {"minecraft:diamond": 9}),
    ("diamond-filtered-spare", [(PELLET, 16), (QUARTZ, 6)], "minecraft:diamond", False, True,
     {"minecraft:diamond": 2, QUARTZ: 4}),
]


def look(stand, target):
    eye = (stand[0], stand[1] + 1.62, stand[2])
    dx, dy, dz = (target[i] - eye[i] for i in range(3))
    return math.degrees(math.atan2(-dx, dz)), -math.degrees(math.atan2(dy, math.hypot(dx, dz)))


class Rig:
    def __init__(self, session):
        self.session = session
        self.log = Path(session.game_dir) / "logs" / "latest.log"
        self.cranking = False

    def cmd(self, command, wait=0.25):
        self.session.act("cmd", "command", command)
        time.sleep(wait)

    def chat_after(self, command):
        """Chat lines a command prints, read from the client log."""
        start = self.log.stat().st_size
        self.cmd("gamerule sendCommandFeedback true", 0.1)
        self.cmd(command, 0.8)
        self.cmd("gamerule sendCommandFeedback false", 0.1)
        with self.log.open("rb") as stream:
            stream.seek(start)
            text = stream.read().decode("utf-8", errors="replace")
        return [line.split("[CHAT] ", 1)[1] for line in text.splitlines() if "[CHAT] " in line]

    def basin(self):
        """Everything the basin holds, inputs, outputs and overflow together, plus its filter."""
        x, y, z = BASIN
        line = next((line for line in self.chat_after(f"data get block {x} {y} {z}") if "create:basin" in line), "")
        held = {}
        for section in ("InputItems", "OutputItems"):
            match = re.search(section + r": \{Size: \d+, Items: \[(.*?)\]\}", line)
            for entry in re.findall(r"\{([^{}]*)\}", match.group(1) if match else ""):
                item = re.search(r'id: "([^"]+)"', entry)
                count = re.search(r"count: (\d+)", entry)
                if item:
                    held[item.group(1)] = held.get(item.group(1), 0) + int(count.group(1) if count else 1)
        overflow = re.search(r"Overflow: \[(.*?)\]", line)
        for entry in re.findall(r"\{([^{}]*)\}", overflow.group(1) if overflow else ""):
            item = re.search(r'id: "([^"]+)"', entry)
            if item:
                count = re.search(r"count: (\d+)", entry)
                held[item.group(1)] = held.get(item.group(1), 0) + int(count.group(1) if count else 1)
        flt = re.search(r'Filter: \{[^{}]*id: "([^"]+)"', line)
        return held, (flt.group(1) if flt else None)

    def press_speed(self):
        x, y, z = PRESS
        lines = self.chat_after(f"data get block {x} {y} {z} Speed")
        match = re.search(r"data: (-?[\d.]+)f", " ".join(lines))
        return float(match.group(1)) if match else None

    def build(self, heated):
        x, y, z = BASIN
        for command in (f"fill {x - 4} {y} {z - 4} {x + 4} {y + 5} {z + 4} minecraft:air",
                        f"fill {x - 4} {y - 1} {z - 4} {x + 4} {y - 1} {z + 4} minecraft:smooth_stone",
                        f"kill @e[type=item,x={x},y={y},z={z},distance=..6]",
                        (f"setblock {x} {y - 1} {z} create:blaze_burner[blaze=kindled]{{isCreative:1b}}" if heated else
                         f"setblock {x} {y - 1} {z} minecraft:smooth_stone"),
                        f"setblock {x} {y} {z} create:basin",
                        f"setblock {PRESS[0]} {PRESS[1]} {PRESS[2]} create:mechanical_press[facing=east]",
                        f"setblock {CRANK[0]} {CRANK[1]} {CRANK[2]} create:hand_crank[facing=east]",
                        f"fill {int(CAMERA[0])} {y} {int(CAMERA[2])} {int(CAMERA[0])} {y + 1} {int(CAMERA[2])} minecraft:glass"):
            self.cmd(command)

    def drop(self, item, count):
        x, y, z = BASIN
        self.cmd(f'summon item {x + 0.5} {y + 0.8} {z + 0.5} {{Item:{{id:"{item}",count:{count}}},PickupDelay:32767}}', 1.2)

    def aim_at_crank(self):
        yaw, pitch = look(STAND, (CRANK[0] + 0.5, CRANK[1] + 0.5, CRANK[2] + 0.5))
        self.cmd(f"tp @s {STAND[0]} {STAND[1]} {STAND[2]} {yaw:.3f} {pitch:.3f}", 0.5)

    def crank(self, down):
        if down != self.cranking:
            self.session.act("crank", "key", "key.use", "down" if down else "up")
            self.cranking = down

    def view(self, name):
        target = (BASIN[0] + 0.5, BASIN[1] + 0.4, BASIN[2] + 0.5)
        yaw, pitch = look(CAMERA, target)
        self.cmd(f"tp @s {CAMERA[0]} {CAMERA[1]} {CAMERA[2]} {yaw:.3f} {pitch:.3f}", 0.6)
        self.session.act("hud", "raw-key", "key.keyboard.f1", "click")
        self.session.frame(name, 2)
        self.session.act("hud", "raw-key", "key.keyboard.f1", "click")


def run_case(rig, name, loads, filter_item, running, heated, expected):
    rig.build(heated)
    x, y, z = BASIN
    if filter_item:
        rig.cmd(f'data merge block {x} {y} {z} {{Filter:{{id:"{filter_item}",count:1}}}}', 0.4)
    rig.aim_at_crank()
    speed_running = None
    if running:
        rig.crank(True)
        time.sleep(1.5)
        speed_running = rig.press_speed()
        for item, count in loads:
            rig.drop(item, count)
            time.sleep(5.0)     # the turning press works on what has arrived before the next stack lands
    else:
        for item, count in loads:
            rig.drop(item, count)
    if not running:
        loaded, filter_set = rig.basin()
        rig.view(f"{name}-loaded")
        rig.aim_at_crank()
        rig.crank(True)
        time.sleep(1.5)
        speed_running = rig.press_speed()
    else:
        loaded, filter_set = None, rig.basin()[1]
    # Keep cranking until the basin stops changing.
    previous, held = None, None
    for _ in range(8):
        time.sleep(6.0)
        held, _ = rig.basin()
        if held == previous:
            break
        previous = held
    rig.crank(False)
    time.sleep(1.0)
    held, _ = rig.basin()
    rig.view(f"{name}-done")
    result = {
        "case": name, "loads": [[item, count] for item, count in loads], "filter": filter_item, "filter_set": filter_set,
        "running_while_loading": running, "heated": heated, "press_rpm": speed_running, "loaded": loaded,
        "final": held, "expected": expected, "pass": held == expected,
    }
    print(json.dumps(result))
    return result


def run(session, only=None):
    rig = Rig(session)
    for command in ("gamemode creative", "gamerule sendCommandFeedback false", "clear @s",
                    "time set 6000", "weather clear"):
        rig.cmd(command)
    results = []
    try:
        for case in CASES:
            if only and case[0] not in only:
                continue
            results.append(run_case(rig, *case))
    finally:
        rig.crank(False)
        session.act("done", "release-all")
    summary = {"cases": len(results), "passed": sum(1 for r in results if r["pass"]),
               "failed": [r["case"] for r in results if not r["pass"]]}
    return {"summary": summary, "results": results}


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--only", nargs="*", help="run only these cases")
    args = parser.parse_args()
    result = run(ui.Session(args.game_dir, args.evidence), args.only)
    (Path(args.evidence) / "report.json").write_text(json.dumps(result, indent=1), encoding="utf-8")
    print(json.dumps(result["summary"], indent=1))
    print("scenario complete")
