"""Banner cloth (#504): a row of standing banners in several dyes and patterns, to see the painted cloth under them.

The game draws a banner's flag as the base pattern in the banner's dye, then each pattern in its own dye, so the
pack's painted banner_base shows only if the masks carry its folds (scripts/art/banner_cloth.py). Run it once with the
banner add-on above the main pack and once without, with --suffix to tell the shots apart.

    python tools/mcbotty/scenarios/banner_cloth.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix -off]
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
ROW_X0, ROW_Z = 376, -50  # banners stand at x ROW_X0, ROW_X0 + 2, ... facing south (rotation 0)
EYE = 1.62
BANNERS = [
    ("white", []),
    ("blue", []),
    ("white", [("red", "cross")]),
    ("white", [("green", "creeper")]),
    ("light_gray", [("orange", "gradient")]),
    ("red", [("white", "flower"), ("black", "border")]),
    ("black", [("yellow", "bricks")]),
    ("cyan", [("white", "stripe_center"), ("blue", "half_horizontal")]),
]


def build():
    x1 = ROW_X0 + 2 * len(BANNERS)
    commands = [f"fill {ROW_X0 - 3} {GROUND + 1} {ROW_Z - 12} {x1 + 3} {GROUND + 6} {ROW_Z + 3} minecraft:air",
                f"fill {ROW_X0 - 3} {GROUND} {ROW_Z - 12} {x1 + 3} {GROUND} {ROW_Z + 3} minecraft:stone"]
    for index, (base, patterns) in enumerate(BANNERS):
        listed = ",".join(f'{{color:"{colour}",pattern:"minecraft:{name}"}}' for colour, name in patterns)
        commands.append(f"setblock {ROW_X0 + 2 * index} {GROUND + 1} {ROW_Z} "
                        f"minecraft:{base}_banner[rotation=0]{{patterns:[{listed}]}}")
    return commands


def facing(camera, target):
    dx, dy, dz = (t - c for t, c in zip(target, camera))
    return round(-math.degrees(math.atan2(dx, dz)), 2), round(-math.degrees(math.atan2(dy, math.hypot(dx, dz))), 2)


def shots():
    middle = (ROW_X0 + len(BANNERS) - 0.5, GROUND + 2.0, ROW_Z + 0.5)
    near = (ROW_X0 + 4.5, GROUND + 2.0, ROW_Z + 0.5)
    views = [("row", (middle[0], GROUND + 2.2, ROW_Z + 9.5), middle),
             ("close", (near[0], GROUND + 2.0, ROW_Z + 3.4), near),
             ("angle", (ROW_X0 - 2.5, GROUND + 2.4, ROW_Z + 4.0), (ROW_X0 + 5, GROUND + 1.8, ROW_Z + 0.5))]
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
    session.act("camera", "command", "time set 6000")
    session.act("camera", "command", "gamerule doDaylightCycle false")
    session.act("setup", "command", f"forceload add {ROW_X0 - 3} {ROW_Z - 12} {ROW_X0 + 2 * len(BANNERS) + 3} {ROW_Z + 3}")
    if args.build:
        for command in build():
            session.act("setup", "command", command)
            time.sleep(0.3)
    name, (x, y, z, yaw, pitch) = shots()[0]
    session.act("camera", "command", f"tp @s {x} {y - EYE} {z} {yaw} {pitch}")
    time.sleep(8)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    for shot, (x, y, z, yaw, pitch) in shots():
        session.act("camera", "command", f"tp @s {x:.3f} {y - EYE:.3f} {z:.3f} {yaw} {pitch}")
        session.frame(f"{shot}{args.suffix}", 40)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    session.act("done", "release-all")
    print("scenario complete")


if __name__ == "__main__":
    main()
