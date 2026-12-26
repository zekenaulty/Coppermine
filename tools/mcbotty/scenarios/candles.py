"""Lit and unlit candles in the pack (#504): the wick is dark either way, as the game draws it.

A row of colours, each with a lit and an unlit group of three candles, close up at dusk so the wick reads against
the flame. The lit wicks are the unlit paintings' (art/sheet_patches.py wicks).

    python tools/mcbotty/scenarios/candles.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-x]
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
X0, Z0 = 376, -270
EYE = 1.62
SPACING = 2
COLOURS = ["", "white_", "red_", "black_", "brown_"]


def build():
    x1 = X0 + SPACING * len(COLOURS)
    commands = [f"fill {X0 - 4} {GROUND + 1} {Z0 - 6} {x1 + 4} {GROUND + 6} {Z0 + 10} minecraft:air",
                f"fill {X0 - 4} {GROUND} {Z0 - 6} {x1 + 4} {GROUND} {Z0 + 10} minecraft:smooth_stone"]
    for index, colour in enumerate(COLOURS):
        x = X0 + SPACING * index
        commands.append(f"setblock {x} {GROUND + 1} {Z0} minecraft:{colour}candle[candles=3,lit=true]")
        commands.append(f"setblock {x} {GROUND + 1} {Z0 + 2} minecraft:{colour}candle[candles=3,lit=false]")
    return commands


def facing(camera, target):
    dx, dy, dz = (t - c for t, c in zip(target, camera))
    return round(-math.degrees(math.atan2(dx, dz)), 2), round(-math.degrees(math.atan2(dy, math.hypot(dx, dz))), 2)


def shots():
    middle = (X0 + SPACING * (len(COLOURS) - 1) / 2 + 0.5, GROUND + 1.3, Z0 + 1.5)
    views = [("candles", (middle[0], GROUND + 3.2, Z0 + 6.5), middle),
             ("candle-close", (X0 + 0.5, GROUND + 1.9, Z0 - 0.9), (X0 + 0.5, GROUND + 1.4, Z0 + 0.5)),
             ("candle-close-red", (X0 + 4.5, GROUND + 1.9, Z0 - 0.9), (X0 + 4.5, GROUND + 1.4, Z0 + 0.5))]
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
    session.act("camera", "command", "time set 13000")
    session.act("camera", "command", "gamerule doDaylightCycle false")
    session.act("setup", "command", f"forceload add {X0 - 4} {Z0 - 6} {X0 + SPACING * len(COLOURS) + 4} {Z0 + 10}")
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
