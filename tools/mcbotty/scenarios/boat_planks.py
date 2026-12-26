"""Boats in the pack's painted planks (#504): a row of boats and a row of chest boats, one of each wood, on stone.

The pack composes boats from its painted planks (scripts/art/boat_planks.py). This scene shows every wood as a boat
and as a chest boat, from the side, close and from above to see inside the hulls.

    python tools/mcbotty/scenarios/boat_planks.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-x]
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
X0, Z0 = 376, -90  # boats at x X0, X0 + 3, ...; the chest boats 4 blocks south
EYE = 1.62
WOODS = ["oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "bamboo"]
SPACING = 3


def build():
    x1 = X0 + SPACING * len(WOODS)
    commands = [f"kill @e[type=minecraft:boat,x={X0 - 4},y={GROUND},z={Z0 - 10},dx={x1 - X0 + 8},dy=6,dz=20]",
                f"kill @e[type=minecraft:chest_boat,x={X0 - 4},y={GROUND},z={Z0 - 10},dx={x1 - X0 + 8},dy=6,dz=20]",
                f"fill {X0 - 4} {GROUND + 1} {Z0 - 10} {x1 + 4} {GROUND + 6} {Z0 + 10} minecraft:air",
                f"fill {X0 - 4} {GROUND} {Z0 - 10} {x1 + 4} {GROUND} {Z0 + 10} minecraft:stone"]
    for index, wood in enumerate(WOODS):
        x = X0 + SPACING * index + 0.5
        commands.append(f'summon minecraft:boat {x} {GROUND + 1} {Z0 + 0.5} {{Type:"{wood}",Rotation:[90f,0f]}}')
        commands.append(f'summon minecraft:chest_boat {x} {GROUND + 1} {Z0 + 4.5} {{Type:"{wood}",Rotation:[90f,0f]}}')
    return commands


def facing(camera, target):
    dx, dy, dz = (t - c for t, c in zip(target, camera))
    return round(-math.degrees(math.atan2(dx, dz)), 2), round(-math.degrees(math.atan2(dy, math.hypot(dx, dz))), 2)


def shots():
    middle = (X0 + SPACING * (len(WOODS) - 1) / 2 + 0.5, GROUND + 1.2, Z0 + 2.5)
    near = (X0 + 3.5, GROUND + 1.2, Z0 + 0.5)
    views = [("row", (middle[0], GROUND + 4.5, Z0 + 15), middle),
             ("close", (near[0] - 0.5, GROUND + 2.6, Z0 - 3.2), near),
             ("above", (X0 + 6.5, GROUND + 6.0, Z0 + 2.5), (X0 + 6.5, GROUND + 1, Z0 + 2.4)),
             ("chests", (X0 + 20.5, GROUND + 2.6, Z0 + 8.4), (X0 + 18.5, GROUND + 1.2, Z0 + 4.5))]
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
    session.act("setup", "command", f"forceload add {X0 - 4} {Z0 - 10} {X0 + SPACING * len(WOODS) + 4} {Z0 + 10}")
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
