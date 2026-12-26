"""#579: a moiré sweep. Regular materials (brickwork, tiles) captured across camera distance, angle and a floor seen at
a grazing angle, so sampling artifacts can be told apart from repeated artwork.

python scenarios/moire_sweep.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-NAME]

Run it in the pack scene's world (pack_scene.py --build made it). --build places a wall of eight panels, each six
blocks wide and sixteen high, along z -40 from x 300 to 347, and paves the ground in front of it with the same
panels for 32 blocks. That is far east of everything the other scenarios build (the pack scene, the brick wall at
x 40 to 63 and the galleries' stands east of it), with room for the 64-block shot. Without
--build it captures the wall as it stands, so the same wall can be photographed under other packs or mipmap
settings: set them, relaunch the client, and give each round its own --suffix.

Shots (HUD hidden, spectator camera, noon, daylight cycle stopped):
- d4 to d64: square on to the wall's middle at 4, 8, 16, 32 and 64 blocks;
- angle30 to angle80: 16 blocks from the middle, turned 30, 60 and 80 degrees from square;
- floor-graze and floor-graze-far: eye height above the floor, looking along it from 4 and 20 blocks past its edge;
- dolly0 to dolly5: square on, stepping back from 24 to 25.25 blocks a quarter block at a time. Moiré moves a lot
  for a small step, while repeated artwork just shrinks.

Writes NAME.png per shot and contact.png, and with --score, panels.json: per panel and shot, the spread of
lightness left once detail finer than a block is blurred away. A flat wall of one material should have almost none;
beats and bands that survive the blur are what this looks for.
"""
import argparse
import json
import math
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402

GROUND = -61
WALL_Z, X0, WIDTH, HEIGHT, FLOOR = -40, 300, 6, 16, 32
MATERIALS = ["stone_bricks", "bricks", "deepslate_tiles", "deepslate_bricks", "nether_bricks", "mud_bricks",
             "polished_blackstone_bricks", "end_stone_bricks"]
X1 = X0 + WIDTH * len(MATERIALS) - 1
MIDDLE = ((X0 + X1 + 1) / 2, GROUND + 1 + HEIGHT / 2, WALL_Z + 1)
FOV = 77  # options.txt fov:0.0 is 70; a spectator is always flying, which widens it by a tenth (measured: 14.1 px a
          # block at 32 blocks, 1280 by 720)
VIEW = (1280, 720)
EYE = 1.62  # tp places the feet; the camera is this far above them


def clear(x0, x1, z0, z1, top):
    """Air above the ground and grass on it, in slices under the game's 32768-block limit for one fill."""
    commands = []
    for z in range(z0, z1 + 1, 8):
        commands += [f"fill {x0} {GROUND + 1} {z} {x1} {top} {min(z + 7, z1)} minecraft:air",
                     f"fill {x0} {GROUND} {z} {x1} {GROUND} {min(z + 7, z1)} minecraft:grass_block"]
    return commands


def build():
    top = GROUND + HEIGHT
    commands = clear(X0 - 2, X1 + 2, WALL_Z - 1, WALL_Z + FLOOR + 2, top + 2)
    for n, material in enumerate(MATERIALS):
        x = X0 + n * WIDTH
        commands += [f"fill {x} {GROUND + 1} {WALL_Z} {x + WIDTH - 1} {top} {WALL_Z} minecraft:{material}",
                     f"fill {x} {GROUND} {WALL_Z + 1} {x + WIDTH - 1} {GROUND} {WALL_Z + FLOOR} minecraft:{material}"]
    return commands


def facing(camera, target):
    """Minecraft yaw and pitch from the camera (the eye) to target."""
    dx, dy, dz = (t - c for t, c in zip(target, camera))
    yaw = -math.degrees(math.atan2(dx, dz))
    pitch = -math.degrees(math.atan2(dy, math.hypot(dx, dz)))
    return round(yaw, 2), round(pitch, 2)


def shots():
    mx, my, mz = MIDDLE
    views = [(f"d{d}", (mx, my, mz + d), MIDDLE) for d in (4, 8, 16, 32, 64)]
    for angle in (30, 60, 80):
        a = math.radians(angle)
        views.append((f"angle{angle}", (mx + 16 * math.sin(a), my, mz + 16 * math.cos(a)), MIDDLE))
    eye = GROUND + 1 + 1.62
    for name, back in (("floor-graze", 4), ("floor-graze-far", 20)):  # standing on the ground past the floor
        z = WALL_Z + FLOOR + back
        views.append((name, (mx, eye, z), (mx, GROUND + 1, WALL_Z + 8)))
    for step in range(6):
        views.append((f"dolly{step}", (mx, my, mz + 24 + step / 4), MIDDLE))
    return [(name, camera + facing(camera, target)) for name, camera, target in views]


def capture(session, suffix=""):
    for name, (x, y, z, yaw, pitch) in shots():
        session.act("camera", "command", f"tp @s {x:.3f} {y - EYE:.3f} {z:.3f} {yaw} {pitch}")
        session.frame(name + suffix, 60)


def project(point, camera, yaw, pitch, view=VIEW, fov=FOV):
    """Screen pixel of a world point for the game's camera (vertical FOV), or None behind it."""
    import numpy as np
    w, h = view
    d = np.subtract(point, camera)
    ry, rp = math.radians(yaw), math.radians(pitch)
    forward = np.array([-math.sin(ry) * math.cos(rp), -math.sin(rp), math.cos(ry) * math.cos(rp)])
    right = np.array([-math.cos(ry), 0.0, -math.sin(ry)])
    up = np.cross(right, forward)
    depth = d @ forward
    if depth <= 0.05:
        return None
    f = (h / 2) / math.tan(math.radians(fov / 2))
    return w / 2 + f * (d @ right) / depth, h / 2 - f * (d @ up) / depth, depth


def eroded(mask, k):
    """MASK (0/1 array) shrunk by K pixels on every side: a pixel stays only if the whole square around it is set,
    tested with an integral image."""
    import numpy as np
    if k <= 0:
        return mask > 0
    s = np.pad(mask, ((1, 0), (1, 0))).cumsum(0).cumsum(1)
    h, w = mask.shape
    out = np.zeros((h, w), bool)
    if h <= 2 * k or w <= 2 * k:
        return out
    total = s[2 * k + 1:, 2 * k + 1:] - s[:-2 * k - 1, 2 * k + 1:] - s[2 * k + 1:, :-2 * k - 1] + s[:-2 * k - 1, :-2 * k - 1]
    out[k:h - k, k:w - k] = total == (2 * k + 1) ** 2
    return out


def panel_scores(evidence, suffix=""):
    """{shot: {material: spread}}: the standard deviation of lightness, after a Gaussian blur as wide as one block on
    screen, inside each panel's projected outline (inset half a block at the sides and top, and two blocks above the
    floor, whose ambient occlusion darkens the wall's foot), shrunk by twice the blur so no neighbour or sky bleeds
    in. Only the wall shots (d*, angle*, dolly*)."""
    import numpy as np
    from PIL import Image, ImageDraw, ImageFilter
    evidence = Path(evidence)
    found = {}
    for name, (x, y, z, yaw, pitch) in shots():
        path = evidence / f"{name}{suffix}.png"
        if name.startswith("floor") or not path.is_file():
            continue
        frame = Image.open(path).convert("L")
        scale = frame.width / VIEW[0]
        row = {}
        for n, material in enumerate(MATERIALS):
            x0, x1 = X0 + n * WIDTH + 0.5, X0 + (n + 1) * WIDTH - 0.5
            y0, y1 = GROUND + 1 + 2, GROUND + 1 + HEIGHT - 0.5
            corners = [project((cx, cy, WALL_Z + 1), (x, y, z), yaw, pitch) for cx, cy in
                       ((x0, y0), (x1, y0), (x1, y1), (x0, y1))]
            middle = project(((x0 + x1) / 2, (y0 + y1) / 2, WALL_Z + 1), (x, y, z), yaw, pitch)
            if any(c is None for c in corners) or middle is None:
                continue
            block = float(frame.height / 2 / math.tan(math.radians(FOV / 2)) / middle[2])  # pixels per block
            sigma = max(1.0, block)
            shrink = 2 * round(sigma)
            us, vs = [c[0] * scale for c in corners], [c[1] * scale for c in corners]
            margin = round(3 * sigma)
            box = (max(0, int(min(us)) - margin), max(0, int(min(vs)) - margin),
                   min(frame.width, int(max(us)) + margin + 1), min(frame.height, int(max(vs)) + margin + 1))
            if box[2] - box[0] < 8 or box[3] - box[1] < 8:
                continue
            mask = Image.new("L", (box[2] - box[0], box[3] - box[1]), 0)
            ImageDraw.Draw(mask).polygon([(u - box[0], v - box[1]) for u, v in zip(us, vs)], fill=1)
            inside = eroded(np.asarray(mask, dtype=np.int32), shrink)
            if inside.sum() < 200:
                continue
            blurred = np.asarray(frame.crop(box).filter(ImageFilter.GaussianBlur(sigma)), dtype=np.float64)
            row[material] = round(float(blurred[inside].std()), 2)
        found[name] = row
    return found


def contact(evidence, suffix="", width=420):
    from PIL import Image, ImageDraw
    evidence = Path(evidence)
    frames = [(n + suffix, Image.open(evidence / f"{n}{suffix}.png").convert("RGB")) for n, _ in shots()
              if (evidence / f"{n}{suffix}.png").is_file()]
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
    sheet.save(evidence / f"contact{suffix}.png")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir")
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--build", action="store_true")
    parser.add_argument("--suffix", default="", help="added to each shot's name, e.g. -mip0")
    parser.add_argument("--score", action="store_true", help="only score shots already taken (no game needed)")
    args = parser.parse_args()
    if not args.score:
        session = ui.Session(args.game_dir, args.evidence)
        join_latest(session)
        time.sleep(3)
        session.act("camera", "command", "gamemode spectator")
        session.act("camera", "command", "time set 6000")
        session.act("camera", "command", "gamerule doDaylightCycle false")
        if args.build:
            session.act("setup", "command", f"forceload add {X0 - 2} {WALL_Z - 1} {X1 + 2} {WALL_Z + FLOOR + 2}")
            for command in build():
                session.act("setup", "command", command)
                time.sleep(0.3)
        mx, my, mz = MIDDLE
        session.act("camera", "command", f"tp @s {mx} {my} {mz + 16} 180 0")
        time.sleep(8)
        session.act("camera", "raw-key", "key.keyboard.f1", "click")
        capture(session, args.suffix)
        session.act("camera", "raw-key", "key.keyboard.f1", "click")
        session.act("done", "release-all")
        contact(args.evidence, args.suffix)
    scores = panel_scores(args.evidence, args.suffix)
    target = Path(args.evidence) / f"panels{args.suffix}.json"
    target.write_text(json.dumps(scores, indent=2), encoding="utf-8")
    print(f"wrote {target}")
    print("scenario complete")


if __name__ == "__main__":
    main()
