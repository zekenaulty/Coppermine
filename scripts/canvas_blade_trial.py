"""Code-only review overlay for the two Create saw models and the shared stonecutter.

Run from scripts with a verified 0031 or 0032 ZIP for each size. No master, production
packer or provider changes. The caller supplies a fresh review directory.
"""
import argparse
import hashlib
from io import BytesIO
import json
from pathlib import Path
import tempfile
from zipfile import ZipFile

import numpy as np
from PIL import Image

import canvas_patch

MOVING = "assets/minecraft/textures/block/stonecutter_saw.png"
STATIC = "assets/create/textures/block/static_saw.png"
LEGACY = "assets/create/textures/block/saw_reversed.png"


def blade(size, tick):
    """A fixed mandrel, a brushed steel rotor and twelve beveled teeth.

    The models sample the lower half. A one-texel inset protects the horizontal
    crop. At three ticks the rotor has moved one full pitch. Highlights stay in
    world space. Rendering coverage separately avoids gray edge pixels.
    """
    if size not in (16, 32, 64):
        raise ValueError("Use a reviewed size")
    scale = 8
    y, x = np.indices((size * scale, size * scale), dtype=float)
    x = (x + .5) * 16 / (size * scale) - 8
    y = 16 - (y + .5) * 16 / (size * scale)
    radius = np.hypot(x, y)
    angle = np.arctan2(x, y)
    phase = (angle * 6 / np.pi - (tick % 3) / 3 + .21) % 1
    tip = np.interp(phase, [0, .09, .17, .93, 1], [5.70, 5.63, 6.99, 5.90, 5.70])
    edge = tip - radius
    light = np.cos(2 * angle + .73)
    shine = np.maximum(0, np.cos(4 * angle + 1.2)) ** 4
    grain = 6 * np.sin(radius * 20 + 1.8 * np.sin(angle * 2)) + 3 * np.sin(31 * (x - y))
    tone = 39 * light + 50 * shine + grain
    rgb = np.array([117, 135, 146]) + tone[..., None]

    def paint(mask, color, shade=0):
        value = shade[mask, None] if np.ndim(shade) else shade
        rgb[mask] = np.asarray(color) + value

    paint(radius > 5.25, [175, 183, 180], tone - 14 * phase)
    paint((phase < .20) & (radius > 5.48), [59, 69, 83], tone * .6)
    paint((edge < .34) & (phase >= .18), [228, 223, 197], light * 26)
    paint(edge < .105, [55, 57, 68], 17 * light)
    # The turning inner ring carries recessed slots. The center cap stays still.
    paint((radius >= 4.76) & (radius < 5.08), [72, 82, 90], tone * .8)
    paint((radius >= 4.61) & (radius < 4.76), [215, 215, 202], tone * .5)
    paint((radius < 4.45) & (radius > 3.25) &
          (np.abs(phase - .49 + (radius - 4) * .24) < .066), [43, 49, 57], light * 12)
    paint(radius < 2.89, [46, 47, 56], light * 8)
    paint(radius < 2.56, [168, 89, 46], tone * .92)
    paint((radius < 2.51) & (radius > 2.22), [234, 174, 98], 29 * light)
    paint(radius < 1.75, [81, 48, 39], 22 * light)
    paint(radius < 1.42, [230, 158, 82], 27 * light)
    paint(radius < 1.10, [80, 80, 86], tone * .7)
    paint(radius < .70, [37, 38, 43])
    coverage = edge >= 0
    data = np.concatenate((rgb * coverage[..., None], coverage[..., None]), axis=2)
    box = data.reshape(size, scale, size, scale, 4).mean(axis=(1, 3))
    alpha = box[:, :, 3:]
    color = box[:, :, :3] / np.maximum(alpha, 1e-6)
    visible = alpha >= (.36 if size == 16 else .47)
    rgba = np.concatenate((color * visible, visible * 255), axis=2)
    return np.clip(np.rint(rgba), 0, 255).astype(np.uint8)


def trial(stock, dest):
    with ZipFile(stock) as base, tempfile.TemporaryDirectory() as work:
        root = Path(work)
        (root / "pack.mcmeta").write_bytes(base.read("pack.mcmeta"))
        size, height = Image.open(BytesIO(base.read(STATIC))).size
        if size != height or size not in (16, 32, 64):
            raise ValueError("Unrecognized static blade")
        for name in (MOVING, LEGACY):
            meta = json.loads(base.read(name + ".mcmeta"))
            if meta != {"animation": {"interpolate": False, "frametime": 1}} or (
                    Image.open(BytesIO(base.read(name))).size != (size, 3 * size)):
                raise ValueError("Unrecognized timeline")
        views = [blade(size, tick) for tick in range(3)]
        targets = {STATIC: views[0], MOVING: np.vstack(views), LEGACY: np.vstack(views)[:, ::-1]}
        for name, art in targets.items():
            path = root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            Image.fromarray(art).save(path)
            if name != STATIC:
                (root / (name + ".mcmeta")).write_bytes(base.read(name + ".mcmeta"))
        out = dest / f"CC-Blades-Review-{size}x.zip"
        if out.exists():
            raise FileExistsError(out)
        canvas_patch.build(stock, root, out, sorted(targets), overlay=True)
        with ZipFile(out) as result:
            fixed = {"pack.mcmeta", MOVING + ".mcmeta", LEGACY + ".mcmeta"}
            if canvas_patch.entries(result) != fixed.union(targets) or result.testzip():
                raise ValueError("Unexpected overlay contents")
            if any(result.read(path) != base.read(path) for path in fixed):
                raise ValueError("Changed timing or edition metadata")
            for name, art in targets.items():
                np.testing.assert_array_equal(np.array(Image.open(BytesIO(result.read(name)))), art)
        print(hashlib.sha256(out.read_bytes()).hexdigest(), out.name)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("packs", type=Path, nargs="+")
    args = parser.parse_args()
    args.out.mkdir(parents=True)
    for pack in args.packs:
        trial(pack, args.out)
