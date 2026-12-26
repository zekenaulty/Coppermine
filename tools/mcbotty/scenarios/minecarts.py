"""The minecart in the pack (#504): every kind of minecart on rails, in daylight.

All five carts draw entity/minecart.png, which the pack builds from the painted iron in relief
(art/material_entities.py RELIEF).

    python tools/mcbotty/scenarios/minecarts.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-x]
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
X0, Z0 = 376, -240
EYE = 1.62
SPACING = 2
CARTS = ["minecart", "chest_minecart", "furnace_minecart", "hopper_minecart", "tnt_minecart"]


def build():
    x1 = X0 + SPACING * len(CARTS)
    commands = [f"fill {X0 - 4} {GROUND + 1} {Z0 - 6} {x1 + 4} {GROUND + 6} {Z0 + 10} minecraft:air",
                f"fill {X0 - 4} {GROUND} {Z0 - 6} {x1 + 4} {GROUND} {Z0 + 10} minecraft:stone",
                f"kill @e[type=#minecraft:minecart,x={X0 - 4},y={GROUND},z={Z0 - 6},dx={x1 - X0 + 8},dy=6,dz=16]"]
    for index, cart in enumerate(CARTS):
        x = X0 + SPACING * index
        commands.append(f"setblock {x} {GROUND + 1} {Z0} minecraft:rail[shape=north_south]")
        commands.append(f"summon minecraft:{cart} {x + 0.5} {GROUND + 1.0} {Z0 + 0.5} {{Rotation:[90f,0f]}}")
    return commands


def facing(camera, target):
    dx, dy, dz = (t - c for t, c in zip(target, camera))
    return round(-math.degrees(math.atan2(dx, dz)), 2), round(-math.degrees(math.atan2(dy, math.hypot(dx, dz))), 2)


def shots():
    middle = (X0 + SPACING * (len(CARTS) - 1) / 2 + 0.5, GROUND + 1.4, Z0 + 0.5)
    views = [("carts", (middle[0], GROUND + 3.6, Z0 + 6.5), middle),
             ("cart-close", (X0 + 0.5, GROUND + 2.6, Z0 + 2.4), (X0 + 0.5, GROUND + 1.3, Z0 + 0.5)),
             ("cart-inside", (X0 + 0.5, GROUND + 3.4, Z0 + 0.9), (X0 + 0.5, GROUND + 1.2, Z0 + 0.5))]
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
    session.act("setup", "command", f"forceload add {X0 - 4} {Z0 - 6} {X0 + SPACING * len(CARTS) + 4} {Z0 + 10}")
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
