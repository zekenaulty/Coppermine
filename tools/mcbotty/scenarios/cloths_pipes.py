"""Create's table cloths and an open fluid pipe end in the pack (#504).

A row of table cloths on posts, seen from the side and from below the hem, and lone fluid pipes whose open ends show
the pipe's dark inside. Their thin cells are mended in art/sheet_patches.py (fixed_cells).

    python tools/mcbotty/scenarios/cloths_pipes.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-x]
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
X0, Z0 = 376, -300
EYE = 1.62
SPACING = 2
CLOTHS = ["white", "red", "blue", "gray", "brass"]
PIPE_Z = Z0 + 5


def build():
    x1 = X0 + SPACING * len(CLOTHS)
    commands = [f"fill {X0 - 4} {GROUND + 1} {Z0 - 6} {x1 + 4} {GROUND + 6} {Z0 + 12} minecraft:air",
                f"fill {X0 - 4} {GROUND} {Z0 - 6} {x1 + 4} {GROUND} {Z0 + 12} minecraft:stone"]
    for index, colour in enumerate(CLOTHS):
        x = X0 + SPACING * index
        commands.append(f"setblock {x} {GROUND + 1} {Z0} minecraft:oak_fence")
        commands.append(f"setblock {x} {GROUND + 2} {Z0} create:{colour}_table_cloth")
    commands.append(f"setblock {X0} {GROUND + 2} {PIPE_Z} create:fluid_pipe[north=true,south=true]")
    commands.append(f"setblock {X0 + 3} {GROUND + 2} {PIPE_Z} create:fluid_pipe[east=true,west=true]")
    return commands


def facing(camera, target):
    dx, dy, dz = (t - c for t, c in zip(target, camera))
    return round(-math.degrees(math.atan2(dx, dz)), 2), round(-math.degrees(math.atan2(dy, math.hypot(dx, dz))), 2)


def shots():
    middle = (X0 + SPACING * (len(CLOTHS) - 1) / 2 + 0.5, GROUND + 2.2, Z0 + 0.5)
    views = [("cloths", (middle[0], GROUND + 3.0, Z0 + 4.5), middle),
             ("cloth-under", (X0 + 0.5, GROUND + 1.2, Z0 + 1.9), (X0 + 0.5, GROUND + 2.4, Z0 + 0.5)),
             ("pipe-end", (X0 + 0.5, GROUND + 2.5, PIPE_Z + 2.2), (X0 + 0.5, GROUND + 2.5, PIPE_Z + 0.5)),
             ("pipes", (X0 + 2.0, GROUND + 3.6, PIPE_Z + 3.5), (X0 + 2.0, GROUND + 2.5, PIPE_Z + 0.5))]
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
    session.act("setup", "command", f"forceload add {X0 - 4} {Z0 - 6} {X0 + SPACING * len(CLOTHS) + 4} {Z0 + 10}")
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
