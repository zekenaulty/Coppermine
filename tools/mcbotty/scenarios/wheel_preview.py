"""#299: water wheels through the real /coppermine rtp home preview.

python scenarios/wheel_preview.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start at the title screen, or in a world made for this run. Uses kinetic_paste.py's Hub world (seed 299), Wilds home and
Hub water-wheel rig. Steps:
  base     clones the Hub rig (four small wheels, gear train, stressometer) into the base, and builds four large water
           wheels side by side over one flume at the base's other side
  preview  /coppermine rtp home preview, which searches, pastes and moves the player to the copy. Up to three tries
  compare  every wheel of both rigs on both sites, loose items, and goggles on the copy
  stop     drains the original's water: the copy has to keep running
  freeze   makes the copy a snowy biome with fast random ticks: water may freeze, but no wheel may drop
report.json holds every reading. Frames are named after the step.
"""
import argparse
import json
import math
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
import kinetic_paste as rigs  # noqa: E402
from field_manual import say  # noqa: E402
from hub_no_progress import aim, chat, log_mark  # noqa: E402
from kinetic_paste import GAUGE, GAUGE_STAND, add, block, centre, items_near, network  # noqa: E402

LARGE = (-20, 3, -12)  # the first large wheel's hub, from the base origin; the row runs east
LARGE_LOW, LARGE_HIGH = (-22, -1, -17), (-15, 8, -6)  # the box cleared for that row
ENDS = ("test clone created", "Clone pasted", "stopped", "timed out", "cancelled", "No safe")


def run_all(session, step, *commands):
    return [say(session, step, command)[-1] for command in commands]


def spot(pos):
    return "%d %d %d" % tuple(pos)


def large_wheels(session, report, origin):
    low, high, hub = add(origin, LARGE_LOW), add(origin, LARGE_HIGH), add(origin, LARGE)
    bed = add(hub, (0, -3, -3))  # the flume's floor under its source row
    report["large_build"] = run_all(
        session, "large", f"fill {spot(low)} {spot(high)} minecraft:air",
        f"fill {spot(low)} {spot((high[0], low[1], high[2]))} minecraft:stone",
        f"fill {spot(add(bed, (-1, 0, -1)))} {spot(add(bed, (4, 1, 7)))} minecraft:stone_bricks",
        f"fill {spot(add(bed, (0, 1, 0)))} {spot(add(bed, (3, 1, 6)))} minecraft:air",
        *(f"setblock {spot(add(hub, (i, 0, 0)))} create:large_water_wheel[axis=x]" for i in range(4)))
    time.sleep(2)
    report["large_build"] += run_all(session, "large", f"fill {spot(add(bed, (0, 1, 0)))} {spot(add(bed, (3, 1, 0)))} minecraft:water")
    time.sleep(6)
    return [add(hub, (i, 0, 0)) for i in range(4)]


def small_wheels(session, low, high):
    """Every water wheel in the cloned rig: /execute if block over its box, one column of the train at a time."""
    found = []
    for x in range(low[0] + 3, low[0] + 12):
        for y in range(low[1] + 1, low[1] + 5):
            for z in range(low[2] + 2, low[2] + 7):
                line = say(session, "find", f"execute if block {x} {y} {z} create:water_wheel")[-1]
                if "passed" in line:
                    found.append((x, y, z))
    return found


def readings(session, wheels):
    return {spot(pos): network(block(session, pos)) for pos in wheels}


def judge(site):
    """Wheels that answered with a speed, and the places where nothing did: a wheel that dropped has no block data."""
    found = [v for v in site.values() if "speed" in v]
    return {"wheels": len(found), "missing": [where for where, v in site.items() if "speed" not in v],
            "turning": sum(float(v["speed"]) != 0 for v in found),
            "networks": sorted({v["id"] for v in found if "id" in v})}


def view(session, name, wheels):
    """The large wheels from above their hedge of grass; spectator, so nothing falls or stands in the way."""
    say(session, "view", "gamemode spectator")
    aim(session, add(wheels[0], (9, 4, 7)), wheels[2])
    time.sleep(4)
    session.frame(name, 4)
    say(session, "view", "gamemode creative")


def position(session):
    found = re.search(r"\[([-\d.]+)d, ([-\d.]+)d, ([-\d.]+)d\]", say(session, "pos", "data get entity @s Pos")[-1])
    return tuple(float(v) for v in found.groups())


def run(session, report, save):
    if not session.status().get("in_world"):
        rigs.hub(session, report)
    else:
        rigs.settle(session, report)  # making the world outlasted the bridge's timeout, so the run starts in it
    # Flywheel's indirect backend can leave wheels undrawn after a long teleport on a software renderer.
    report["backend"] = say(session, "backend", "flywheel backend flywheel:instancing")[-1]
    arrival, origin = rigs.wilds(session, report)
    say(session, "safe", "effect give @s minecraft:resistance infinite 4 true")
    low, high, _ = rigs.rig(session, report, origin)
    large = large_wheels(session, report, origin)
    small = small_wheels(session, low, high)
    say(session, "goggles", "item replace entity @s armor.head with create:goggles")
    report["original"] = {"small": readings(session, small), "large": readings(session, large)}
    view(session, "original-large", large)
    say(session, "clear", "kill @e[type=item]")
    save()

    report["previews"] = []
    for _ in range(3):
        say(session, "preview", f"tp @s {centre(arrival)} 180 0")
        before = position(session)
        time.sleep(10)
        mark, started, lines = log_mark(session), time.monotonic(), []
        session.act("preview", "command", "coppermine rtp home preview")
        while time.monotonic() - started < 420:
            time.sleep(3)
            lines = chat(session, mark)[0]
            if any(end in line for line in lines for end in ENDS):
                break
        report["previews"].append({"seconds": round(time.monotonic() - started), "chat": lines})
        save()
        if any("test clone created" in line for line in lines):
            break
    else:
        raise SystemExit("no preview found a clearing")
    # Read at once: anything that pops does so in the first ticks, and items last five minutes.
    after = position(session)
    shift = tuple(round(b - a) for a, b in zip(before, after))
    report["shift"], report["distance"] = shift, round(math.hypot(shift[0], shift[2]))
    time.sleep(10)
    session.frame("copy-arrival", 4)
    box = (add(add(origin, (-24, -24, -24)), shift), add(add(origin, (23, 24, 23)), shift))
    report["copy_biome"] = {name: "passed" in say(session, "biome", f"execute if biome ~ ~ ~ {name}")[-1]
                            for name in ("minecraft:snowy_plains", "minecraft:plains", "minecraft:snowy_taiga")}
    report["items_after_preview"] = items_near(session, *box)
    copies = {"small": [add(p, shift) for p in small], "large": [add(p, shift) for p in large]}
    report["copy"] = {name: readings(session, wheels) for name, wheels in copies.items()}
    report["copy_gauge"] = network(block(session, add(add(low, GAUGE), shift)))
    copy_low = add(low, shift)
    aim(session, add(copy_low, GAUGE_STAND), add(copy_low, GAUGE))
    session.frame("copy-gauge", 4)
    view(session, "copy-large", copies["large"])
    save()

    # The original is out of loaded range now, so keep its chunks loaded while its water goes.
    a, b = add(origin, (-24, 0, -24)), add(origin, (23, 0, 23))
    say(session, "stop", f"forceload add {a[0]} {a[2]} {b[0]} {b[2]}")
    time.sleep(5)
    report["original_with_copy"] = {"small": readings(session, small), "large": readings(session, large)}
    report["stop"] = run_all(session, "stop", f"fill {spot(low)} {spot(high)} minecraft:air replace minecraft:water",
                             f"fill {spot(add(origin, LARGE_LOW))} {spot(add(origin, LARGE_HIGH))} minecraft:air replace minecraft:water")
    time.sleep(8)
    report["original_stopped"] = {"small": readings(session, small), "large": readings(session, large)}
    report["copy_after_stop"] = {name: readings(session, wheels) for name, wheels in copies.items()}
    save()

    say(session, "freeze", f"tp @s {centre(add(copies['large'][0], (6, 6, 9)))}")
    cold = [f"fillbiome {spot(add(copy, (-8, -6, -8)))} {spot(add(copy, (16, 14, 16)))} minecraft:snowy_plains"
            for copy in (copy_low, copies["large"][0])]
    report["freeze"] = run_all(session, "freeze", *cold, "gamerule randomTickSpeed 300", "time set 18000")
    time.sleep(60)
    run_all(session, "freeze", "gamerule randomTickSpeed 3", "time set 6000")
    time.sleep(4)
    report["copy_frozen"] = {name: readings(session, wheels) for name, wheels in copies.items()}
    report["items_after_freeze"] = items_near(session, *box)
    view(session, "copy-large-frozen", copies["large"])
    # Counting ice swaps it for packed ice, so this comes last.
    report["ice"] = {name: run_all(session, "ice", f"fill {spot(add(c, a))} {spot(add(c, b))} minecraft:packed_ice replace minecraft:ice")[-1]
                     for name, c, a, b in (("large", copies["large"][0], (-1, -3, -4), (4, 1, 4)),
                                           ("small", copy_low, (3, 0, 0), (12, 5, 9)))}
    say(session, "end", "forceload remove all")
    report["summary"] = {f"{stage} {name}": judge(report[stage][name]) for stage in
                         ("original", "copy", "original_with_copy", "original_stopped", "copy_after_stop", "copy_frozen")
                         for name in ("small", "large")}


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    evidence = Path(args.evidence)
    evidence.mkdir(parents=True, exist_ok=True)
    session = ui.Session(args.game_dir, evidence)
    report = {}

    def save():
        (evidence / "report.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")

    try:
        run(session, report, save)
    finally:
        save()
    print(json.dumps(report.get("summary"), indent=1))


if __name__ == "__main__":
    main()
