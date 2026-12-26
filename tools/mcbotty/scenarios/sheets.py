"""Block sheets mended from their own painting (#504): turtle eggs, sea pickles and bamboo.

Turtle eggs, one to four, at each crack stage; sea pickles, one to four, dry and in water; bamboo at each leaf
state; a double chest and a trapped double chest facing the camera. Each of these blocks samples small cells of its
texture, which art/sheet_patches.py refills from the painting's best-matching patches (the chests' latch halves:
art/chest_interior.py).

    python tools/mcbotty/scenarios/sheets.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-x]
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
X0, Z0 = 376, -180
EYE = 1.62
SPAN = 12
CHEST_Z = Z0 + 8


def build():
    commands = [f"fill {X0 - 4} {GROUND + 1} {Z0 - 6} {X0 + SPAN + 4} {GROUND + 8} {Z0 + 10} minecraft:air",
                f"fill {X0 - 4} {GROUND} {Z0 - 6} {X0 + SPAN + 4} {GROUND} {Z0 + 10} minecraft:stone"]
    for hatch in range(3):  # turtle eggs: a row per crack stage, one to four eggs
        for eggs in range(1, 5):
            commands.append(f"setblock {X0 + eggs - 1} {GROUND + 1} {Z0 + hatch} minecraft:turtle_egg[eggs={eggs},hatch={hatch}]")
    # sea pickles: dry on the front row, in a glass-walled pool behind
    commands += [f"fill {X0 + 5} {GROUND} {Z0 - 1} {X0 + 10} {GROUND + 2} {Z0 + 3} minecraft:glass",
                 f"fill {X0 + 6} {GROUND + 1} {Z0} {X0 + 9} {GROUND + 2} {Z0 + 1} minecraft:water",
                 f"fill {X0 + 6} {GROUND} {Z0} {X0 + 9} {GROUND} {Z0 + 1} minecraft:sand"]
    for n in range(1, 5):
        commands.append(f"setblock {X0 + 5 + n} {GROUND + 1} {Z0} minecraft:sea_pickle[pickles={n},waterlogged=true]")
        commands.append(f"setblock {X0 + 5 + n} {GROUND + 1} {Z0 + 4} minecraft:sea_pickle[pickles={n},waterlogged=false]")
    # bamboo: on dirt, three stalks at each leaf state and age
    commands.append(f"fill {X0 + SPAN - 1} {GROUND} {Z0} {X0 + SPAN + 2} {GROUND} {Z0 + 2} minecraft:dirt")
    for i, (leaves, age) in enumerate((("none", 0), ("small", 0), ("large", 1))):
        x = X0 + SPAN - 1 + i
        commands.append(f"fill {x} {GROUND + 1} {Z0 + 1} {x} {GROUND + 3} {Z0 + 1} minecraft:bamboo[leaves=none,age={age}]")
        commands.append(f"setblock {x} {GROUND + 4} {Z0 + 1} minecraft:bamboo[leaves={leaves},age={age}]")
    # double chests, normal and trapped, facing the camera: each half draws half the latch
    for x, kind in ((X0, "chest"), (X0 + 3, "trapped_chest")):
        commands += [f"setblock {x} {GROUND + 1} {CHEST_Z} minecraft:{kind}[facing=south,type=right]",
                     f"setblock {x + 1} {GROUND + 1} {CHEST_Z} minecraft:{kind}[facing=south,type=left]"]
    return commands


def facing(camera, target):
    dx, dy, dz = (t - c for t, c in zip(target, camera))
    return round(-math.degrees(math.atan2(dx, dz)), 2), round(-math.degrees(math.atan2(dy, math.hypot(dx, dz))), 2)


def shots():
    eggs = (X0 + 2.0, GROUND + 1.1, Z0 + 1.5)
    pickles = (X0 + 8.0, GROUND + 1.2, Z0 + 2.0)
    bamboo = (X0 + SPAN + 0.5, GROUND + 2.6, Z0 + 1.5)
    views = [("row", (X0 + 8.0, GROUND + 4.0, Z0 + 12.0), (X0 + 8.0, GROUND + 1.5, Z0 + 1.0)),
             ("eggs", (eggs[0], GROUND + 2.3, Z0 + 4.6), eggs),
             ("pickles", (pickles[0], GROUND + 2.0, Z0 + 6.2), pickles),
             ("bamboo", (bamboo[0], GROUND + 2.4, Z0 + 5.5), bamboo),
             ("chests", (X0 + 2.5, GROUND + 1.7, CHEST_Z + 3.4), (X0 + 2.5, GROUND + 1.5, CHEST_Z + 0.5))]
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
    session.act("setup", "command", f"forceload add {X0 - 4} {Z0 - 6} {X0 + SPAN + 4} {Z0 + 10}")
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
