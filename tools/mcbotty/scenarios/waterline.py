"""#579: does a cobblestone face see the water at its foot? The Fusion waterline pilot's fixture.

python scenarios/waterline.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-NAME]

Run it in the pack scene's world with a pack that reacts to water next to cobblestone (Copper & Canvas's
fusion-waterline probe, which lights coloured markers, or a moss accent). --build places a cobblestone bank facing
north: 23 blocks long (x 376 to 398) and four high, on a stone floor at z -20. A pool 15 blocks long (x 380 to 394) and
four deep lies in front of it, so the bank's two ends (x 376 to 378 and 396 to 398) stay dry as controls. A cobblestone
wall as high as the bank closes the pool's west side, making an inner corner with the bank, and its west face stays
dry. A cobblestone pillar stands in the pool with water on all four sides. Glass two blocks high closes the other two
sides. East of everything the other scenarios build.

The pool then goes through these states, each shot from above the pool looking at the bank (bank), close to the
waterline (close), into the inner corner (corner) and grazing along the bank from its east end (long), after a pause
for the chunk to redraw. Filling replaces only air and draining only water, so the walls and the pillar stay.
- dry: no water;
- level1: still water one block deep;
- level2: two blocks deep;
- drained: dry again, to see the accent leave without a resource reload;
- flowing: one source in the pool's far corner, spreading as flowing water along the bank's foot;
- slabs: dry, with waterlogged stone slabs at the bank's foot instead of water. Their water spills into the pool as
  flowing water.

Writes STATE-SHOT.png and contact.png.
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
BANK_Z, BANK_X0, BANK_X1, BANK_HEIGHT = -20, 376, 398, 4
POOL_X0, POOL_X1, POOL_Z0 = 380, 394, -24  # the pool runs from POOL_Z0 to BANK_Z - 1
PILLAR = (387, -22)
WALL = 2  # glass height above the floor
EYE = 1.62


def clear():
    """Air over the fixture's area and a stone floor under it, each fill under the game's 32768-block limit."""
    x0, x1, z0, z1 = BANK_X0 - 3, BANK_X1 + 3, POOL_Z0 - 14, BANK_Z + 3
    return [f"fill {x0} {GROUND + 1} {z0} {x1} {GROUND + 8} {z1} minecraft:air",
            f"fill {x0} {GROUND} {z0} {x1} {GROUND} {z1} minecraft:stone"]


def build():
    top = GROUND + BANK_HEIGHT
    commands = clear()
    commands += [f"fill {BANK_X0} {GROUND + 1} {BANK_Z} {BANK_X1} {top} {BANK_Z} minecraft:cobblestone",
                 f"fill {BANK_X0} {GROUND + 1} {BANK_Z + 1} {BANK_X1} {top} {BANK_Z + 2} minecraft:stone",
                 f"fill {POOL_X0 - 1} {GROUND + 1} {POOL_Z0 - 1} {POOL_X1 + 1} {GROUND + WALL} {POOL_Z0 - 1} minecraft:glass",
                 f"fill {POOL_X0 - 1} {GROUND + 1} {POOL_Z0} {POOL_X0 - 1} {top} {BANK_Z - 1} minecraft:cobblestone",
                 f"fill {POOL_X1 + 1} {GROUND + 1} {POOL_Z0} {POOL_X1 + 1} {GROUND + WALL} {BANK_Z - 1} minecraft:glass",
                 f"fill {PILLAR[0]} {GROUND + 1} {PILLAR[1]} {PILLAR[0]} {top} {PILLAR[1]} minecraft:cobblestone"]
    return commands


def pool(fill, top=GROUND + WALL):
    """Water into the pool's air up to TOP, or air into its water: the walls and the pillar stay."""
    replace = "minecraft:water" if fill == "minecraft:air" else "minecraft:air"
    return f"fill {POOL_X0} {GROUND + 1} {POOL_Z0} {POOL_X1} {top} {BANK_Z - 1} {fill} replace {replace}"


def states():
    """(name, commands) in order; each starts from whatever the previous one left."""
    foot = GROUND + 1
    return [("dry", [pool("minecraft:air")]),
            ("level1", [pool("minecraft:water", foot)]),
            ("level2", [pool("minecraft:water", foot + 1)]),
            ("drained", [pool("minecraft:air")]),
            ("flowing", [f"setblock {POOL_X1} {foot} {POOL_Z0} minecraft:water"]),
            ("slabs", [pool("minecraft:air"),
                       f"fill {POOL_X0} {foot} {BANK_Z - 1} {POOL_X1} {foot} {BANK_Z - 1} "
                       "minecraft:stone_slab[type=bottom,waterlogged=true] replace minecraft:air"])]


def facing(camera, target):
    dx, dy, dz = (t - c for t, c in zip(target, camera))
    return round(-math.degrees(math.atan2(dx, dz)), 2), round(-math.degrees(math.atan2(dy, math.hypot(dx, dz))), 2)


def shots():
    middle = ((BANK_X0 + BANK_X1 + 1) / 2, GROUND + 2.5, BANK_Z)
    foot = ((POOL_X0 + POOL_X1 + 1) / 2 + 3, GROUND + 2, BANK_Z)
    corner = (POOL_X0 + 0.2, GROUND + 2.2, BANK_Z - 0.2)
    views = [("bank", (middle[0], GROUND + 5.5, BANK_Z - 15), middle),
             ("close", (foot[0] - 1.5, GROUND + 3.2, BANK_Z - 4.5), foot),
             ("corner", (POOL_X0 + 3.0, GROUND + 3.4, BANK_Z - 3.0), corner),
             ("long", (POOL_X1 - 0.5, GROUND + 3.4, BANK_Z - 2.5), (POOL_X0, GROUND + 2, BANK_Z - 0.3))]
    return [(name, camera + facing(camera, target)) for name, camera, target in views]


def contact(evidence, width=420):
    from PIL import Image, ImageDraw
    evidence = Path(evidence)
    names = [f"{state}-{shot}" for state, _ in states() for shot, _ in shots()]
    frames = [(n, Image.open(evidence / f"{n}.png").convert("RGB")) for n in names if (evidence / f"{n}.png").is_file()]
    if not frames:
        return
    height = round(frames[0][1].height * width / frames[0][1].width)
    columns = 4
    rows = (len(frames) + columns - 1) // columns
    sheet = Image.new("RGB", (columns * (width + 6) + 6, rows * (height + 22) + 6), (24, 24, 26))
    draw = ImageDraw.Draw(sheet)
    for index, (name, frame) in enumerate(frames):
        x, y = 6 + (index % columns) * (width + 6), 6 + (index // columns) * (height + 22)
        sheet.paste(frame.resize((width, height)), (x, y))
        draw.text((x + 2, y + height + 4), name, fill=(235, 235, 235))
    sheet.save(evidence / "contact.png")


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
    session.act("setup", "command", f"forceload add {BANK_X0 - 3} {POOL_Z0 - 14} {BANK_X1 + 3} {BANK_Z + 3}")
    if args.build:
        for command in build():
            session.act("setup", "command", command)
            time.sleep(0.3)
    name, (x, y, z, yaw, pitch) = shots()[0]
    session.act("camera", "command", f"tp @s {x} {y - EYE} {z} {yaw} {pitch}")
    time.sleep(8)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    for state, commands in states():
        for command in commands:
            session.act(state, "command", command)
            time.sleep(0.3)
        time.sleep(6 if state == "flowing" else 3)  # flowing water spreads a block every five ticks
        for shot, (x, y, z, yaw, pitch) in shots():
            session.act("camera", "command", f"tp @s {x:.3f} {y - EYE:.3f} {z:.3f} {yaw} {pitch}")
            session.frame(f"{state}-{shot}{args.suffix}", 40)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    session.act("done", "release-all")
    contact(args.evidence)
    print("scenario complete")


if __name__ == "__main__":
    main()
