"""Create's potion fluid in the pack (#504): tanks of tinted potions beside water and milk.

Single Create fluid tanks, each filled through its block entity data: three potions (the game tints the grey potion
fluid by the potion's colour), water and milk. The potion fluid is the pack's painted water re-levelled to the
potion's greys (art/potion_fluid.py).

    python tools/mcbotty/scenarios/potion_tanks.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-x]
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
X0, Z0 = 376, -210
EYE = 1.62
SPACING = 2
TANKS = [("create:potion", "swiftness"), ("create:potion", "harming"), ("create:potion", "water_breathing"),
         ("minecraft:water", None), ("create:milk", None)]


def fluid(name, potion):
    components = f',components:{{"minecraft:potion_contents":{{potion:"minecraft:{potion}"}}}}' if potion else ""
    return f'{{id:"{name}",amount:8000{components}}}'


def build():
    x1 = X0 + SPACING * len(TANKS)
    commands = [f"fill {X0 - 4} {GROUND + 1} {Z0 - 6} {x1 + 4} {GROUND + 6} {Z0 + 10} minecraft:air",
                f"fill {X0 - 4} {GROUND} {Z0 - 6} {x1 + 4} {GROUND} {Z0 + 10} minecraft:stone"]
    for index, (name, potion) in enumerate(TANKS):
        x = X0 + SPACING * index
        commands.append(f"setblock {x} {GROUND + 1} {Z0} create:fluid_tank"
                        f"{{Size:1,Height:1,Window:1b,TankContent:{{Fluid:{fluid(name, potion)}}}}}")
    return commands


def facing(camera, target):
    dx, dy, dz = (t - c for t, c in zip(target, camera))
    return round(-math.degrees(math.atan2(dx, dz)), 2), round(-math.degrees(math.atan2(dy, math.hypot(dx, dz))), 2)


def shots():
    middle = (X0 + SPACING * (len(TANKS) - 1) / 2 + 0.5, GROUND + 1.5, Z0 + 0.5)
    views = [("row", (middle[0], GROUND + 2.4, Z0 + 7.5), middle),
             ("close", (X0 + 2.5, GROUND + 1.8, Z0 + 3.0), (X0 + 2.5, GROUND + 1.5, Z0 + 0.5))]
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
    session.act("setup", "command", f"forceload add {X0 - 4} {Z0 - 6} {X0 + SPACING * len(TANKS) + 4} {Z0 + 10}")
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
