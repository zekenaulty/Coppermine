"""Fire and soul fire in the pack (#504): the painted fire beside soul fire, which is recoloured from it.

Three beds, each burning: netherrack with fire, then soul sand and soul soil with soul fire, a netherrack wall
behind, and a lit campfire and soul campfire in front. A floor fire draws both of its strips (fire_0 and fire_1,
soul_fire_0 and soul_fire_1). Shot at night, so the flames read against the sky.

    python tools/mcbotty/scenarios/fires.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-x]
"""
import argparse
import math
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402

GROUND = -61
X0, Z0 = 376, -150
EYE = 1.62
WIDTH = 5
ROWS = [("minecraft:netherrack", "minecraft:fire"), ("minecraft:soul_sand", "minecraft:soul_fire"),
        ("minecraft:soul_soil", "minecraft:soul_fire")]
CAMP_Z = Z0 + 6
CAMPFIRES = [(X0 + 7, "minecraft:campfire"), (X0 + 10, "minecraft:soul_campfire")]


def build():
    x1 = X0 + WIDTH * len(ROWS) + 2
    commands = ["gamerule doFireTick false",
                f"fill {X0 - 4} {GROUND + 1} {Z0 - 6} {x1 + 4} {GROUND + 6} {Z0 + 10} minecraft:air",
                f"fill {X0 - 4} {GROUND} {Z0 - 6} {x1 + 4} {GROUND} {Z0 + 10} minecraft:stone"]
    for index, (block, fire) in enumerate(ROWS):
        x = X0 + index * (WIDTH + 1)
        commands += [f"fill {x} {GROUND} {Z0} {x + WIDTH - 1} {GROUND} {Z0 + 2} {block}",
                     f"fill {x} {GROUND + 1} {Z0} {x + WIDTH - 1} {GROUND + 1} {Z0 + 2} {fire}",
                     f"fill {x} {GROUND + 1} {Z0 - 1} {x + WIDTH - 1} {GROUND + 3} {Z0 - 1} minecraft:netherrack"]
    for x, block in CAMPFIRES:
        commands.append(f"setblock {x} {GROUND + 1} {CAMP_Z} {block}[lit=true]")
    return commands


def facing(camera, target):
    dx, dy, dz = (t - c for t, c in zip(target, camera))
    return round(-math.degrees(math.atan2(dx, dz)), 2), round(-math.degrees(math.atan2(dy, math.hypot(dx, dz))), 2)


def shots():
    span = WIDTH * len(ROWS) + len(ROWS) - 1
    middle = (X0 + span / 2, GROUND + 1.0, Z0 + 1.5)
    soul = (X0 + WIDTH + 1 + WIDTH / 2, GROUND + 1.2, Z0 + 1.0)
    fire = (X0 + WIDTH / 2, GROUND + 1.2, Z0 + 1.0)
    views = [("row", (middle[0], GROUND + 3.2, Z0 + 11.5), middle),
             ("fire", (fire[0], GROUND + 2.0, Z0 + 5.0), fire),
             ("soul", (soul[0], GROUND + 2.0, Z0 + 5.0), soul),
             ("camp", (X0 + 9.0, GROUND + 1.9, CAMP_Z + 3.6), (X0 + 9.0, GROUND + 1.2, CAMP_Z + 0.5)),
             ("ends", (X0 + 7.5, GROUND + 1.45, CAMP_Z + 2.1), (X0 + 7.5, GROUND + 1.15, CAMP_Z + 0.5))]
    return [(name, camera + facing(camera, target)) for name, camera, target in views]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--build", action="store_true")
    parser.add_argument("--suffix", default="", help="added to each shot's name")
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    session.act("camera", "command", "gamemode spectator")
    session.act("camera", "command", "time set 18000")
    session.act("camera", "command", "gamerule doDaylightCycle false")
    session.act("setup", "command", f"forceload add {X0 - 4} {Z0 - 6} {X0 + (WIDTH + 1) * len(ROWS) + 4} {Z0 + 10}")
    name, (x, y, z, yaw, pitch) = shots()[0]
    session.act("camera", "command", f"tp @s {x} {y - EYE} {z} {yaw} {pitch}")
    time.sleep(6)
    if args.build:
        for command in build():
            session.act("setup", "command", command)
            time.sleep(0.3)
    time.sleep(3)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    for shot, (x, y, z, yaw, pitch) in shots():
        session.act("camera", "command", f"tp @s {x:.3f} {y - EYE:.3f} {z:.3f} {yaw} {pitch}")
        session.frame(f"{shot}{args.suffix}", 40)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    session.act("done", "release-all")
    print("scenario complete")


if __name__ == "__main__":
    main()
