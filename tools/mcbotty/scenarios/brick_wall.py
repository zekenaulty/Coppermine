"""#504: one large stone-brick wall and corner, captured close up and at play distance, for judging repeats.

python scenarios/brick_wall.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--block ID] [--floor] [--reload]

Run it in the pack scene's world (pack_scene.py --build made it). --build places the wall: 24 blocks long and ten
high along z -30 from x 40 to 63, with a return wall from the corner at x 40 to z -19, west of the scene and east of
nothing else. Without --build it opens the latest world and captures the wall as it stands, so the same wall can
be photographed under different packs (set the packs with coppermine_client.py packs, then relaunch). --reload
presses F3+T after the first round and captures again, to check the wall looks the same after a resource reload;
a 64x pack needs more than a 4 GB heap for that (the reload holds two block atlases and ran out of memory at 4 GB
on Dec 23). --suffix names a round (near-restart.png) so a run after a client restart can be compared with the
first one.

Shots (HUD hidden, spectator camera, noon): near (3 blocks from the wall), play (8 blocks, eye height), far (16
blocks), corner (the inside corner from 9 blocks). --floor also paves the ground in front of the wall with the
block (23 by 29) and adds two shots looking down at it: floor (from 3 blocks up) and floor-far (from eye height,
24 blocks out), for materials laid as paths and floors, such as gravel (#579). Writes NAME.png per shot
(NAME-reload.png for the second round) and contact.png; with --compare DIR, says per shot whether its frame matches
DIR's pixel for pixel.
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
WALL_Z, X0, X1, HEIGHT, RETURN_Z = -30, 40, 63, 10, -19


def build(block, floor=False):
    top = GROUND + HEIGHT
    commands = [f"fill {X0 - 2} {GROUND + 1} {WALL_Z - 1} {X1 + 2} {top + 2} {RETURN_Z + 18} minecraft:air",
                f"fill {X0} {GROUND + 1} {WALL_Z} {X1} {top} {WALL_Z} {block}",
                f"fill {X0} {GROUND + 1} {WALL_Z} {X0} {top} {RETURN_Z} {block}"]
    if floor:
        commands.append(f"fill {X0 + 1} {GROUND} {WALL_Z + 1} {X1} {GROUND} {RETURN_Z + 18} {block}")
    return commands


def facing(camera, target):
    """Minecraft yaw and pitch from camera to target."""
    dx, dy, dz = (t - c for t, c in zip(target, camera))
    yaw = -math.degrees(math.atan2(dx, dz))
    pitch = -math.degrees(math.atan2(dy, math.hypot(dx, dz)))
    return round(yaw, 1), round(pitch, 1)


def shots(floor=False):
    middle = ((X0 + X1) / 2 + 0.5, GROUND + 5.5, WALL_Z + 0.5)
    corner = (X0 + 0.5, GROUND + 5, WALL_Z + 0.5)
    found = []
    views = [("near", (51.5, GROUND + 5.5, WALL_Z + 4), middle),
             ("play", (51.5, GROUND + 2.6, WALL_Z + 9), middle),
             ("far", (51.5, GROUND + 4, WALL_Z + 17), middle),
             ("corner", (X0 + 7, GROUND + 3.6, WALL_Z + 6), corner)]
    if floor:
        views += [("floor", (51.5, GROUND + 4, WALL_Z + 14), (51.5, GROUND + 1, WALL_Z + 10)),
                  ("floor-far", (51.5, GROUND + 2.6, WALL_Z + 28), (51.5, GROUND + 1, WALL_Z + 12))]
    for name, (x, y, z), target in views:
        found.append((name, (x, y, z) + facing((x, y, z), target)))
    return found


def capture(session, suffix="", floor=False):
    for name, (x, y, z, yaw, pitch) in shots(floor):
        session.act("camera", "command", f"tp @s {x} {y} {z} {yaw} {pitch}")
        session.frame(name + suffix, 60)


def compare(evidence, earlier, suffix=""):
    """Per shot, the share of pixels that differ from the earlier folder's shot of the same name."""
    from PIL import Image, ImageChops
    for name, _ in shots(floor=True):
        a = Path(evidence) / f"{name}{suffix}.png"
        b = Path(earlier) / f"{name}.png"
        if not (a.is_file() and b.is_file()):
            continue
        diff = ImageChops.difference(Image.open(a).convert("RGB"), Image.open(b).convert("RGB")).convert("L")
        changed = sum(diff.point(lambda v: 255 if v > 24 else 0).histogram()[255:])
        print(f"{name}{suffix} vs {b.parent.name}/{name}: {100 * changed / (diff.width * diff.height):.2f}% of pixels differ")


def contact(evidence, width=480):
    from PIL import Image, ImageDraw
    evidence = Path(evidence)
    order = [n for n, _ in shots(floor=True)]

    def key(path):  # (round suffix, shot): floor-far is matched before far and floor
        for name in sorted(order, key=len, reverse=True):
            if path.stem == name or path.stem.startswith(name + "-"):
                return path.stem[len(name):], order.index(name)
        return None

    found = sorted((key(p), p) for p in evidence.glob("*.png") if key(p) is not None)
    frames = [(p.stem, Image.open(p).convert("RGB")) for _, p in found]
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
    parser.add_argument("--block", default="minecraft:stone_bricks")
    parser.add_argument("--floor", action="store_true", help="pave the ground in front of the wall too")
    parser.add_argument("--reload", action="store_true")
    parser.add_argument("--suffix", default="", help="added to each shot's name, e.g. -restart")
    parser.add_argument("--compare", help="an earlier evidence folder whose unsuffixed shots these should match")
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    session.act("camera", "command", "gamemode spectator")
    session.act("camera", "command", "time set 6000")
    if args.build:
        session.act("setup", "command", f"forceload add {X0 - 2} {WALL_Z - 1} {X1 + 2} {RETURN_Z + 18}")
        for command in build(args.block, args.floor):
            session.act("setup", "command", command)
            time.sleep(0.3)
    session.act("camera", "command", f"tp @s 51.5 {GROUND + 5} {WALL_Z + 9} 180 0")
    time.sleep(8)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    capture(session, args.suffix, args.floor)
    if args.reload:
        session.act("reload", "raw-key", "key.keyboard.f3", "down")
        session.act("reload", "raw-key", "key.keyboard.t", "click")
        session.act("reload", "raw-key", "key.keyboard.f3", "up")
        time.sleep(40)
        capture(session, "-reload", args.floor)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    session.act("done", "release-all")
    contact(args.evidence)
    if args.compare:
        compare(args.evidence, args.compare, args.suffix)
    print("scenario complete")


if __name__ == "__main__":
    main()
