"""Offline #504 replay. Only the three published 0032 packs and Snapshot 5 cane are accepted."""
import argparse
from hashlib import sha256
from io import BytesIO
from itertools import groupby
import json
from pathlib import Path
from zipfile import ZipFile

import numpy as np
from PIL import Image

from art.canvas_guides import _components, sprite_edition
import canvas_patch


PACKS = {
    16: "de57a59f949fa4c4fd5e9257c1930c5db540eeda856684796e2e8ed0d40bad33",
    32: "2ce2192f47218cf76e654999cb51ec522842dbf51331d1e472a4e9638dc8efb5",
    64: "eb67708c427fa6fc799be6efa7ff5efa8ab8b71689c8786248eb7112bcf369c8",
}
MASTER_SHA = "563029aa4548af9a269154b1af7ff80a381ca6c7a6dcb499f06ad04f78b8090c"
BLOCK = "assets/minecraft/textures/block/"
CANE = BLOCK + "sugar_cane.png"
SIDE = BLOCK + "grass_block_side.png"
TINT = BLOCK + "grass_block_side_overlay.png"


def digest(path):
    h = sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def runs(row):
    groups = groupby(enumerate(np.flatnonzero(row)), key=lambda t: t[1] - t[0])
    return [tuple(int(x) for _, x in g) for _, g in groups]


def joins(a):
    """Check four separate lanes on this cane. Reject shortcuts through neighboring leaves."""
    roots = runs(a[-1])
    if len(roots) != 4:
        raise ValueError("Expected four cane roots")
    overlap = [sum(bool(a[0, x]) for x in row) for row in roots]
    lanes = [0] + [(roots[i][-1] + roots[i+1][0] + 1) // 2 for i in range(3)] + [len(a)]
    paths = []
    for left, right in zip(lanes, lanes[1:]):
        labels, _ = _components(np.tile(a[:, left:right], (2, 1)))
        paths.append(bool((set(labels[-1]) & set(labels[0])) - {0}))
    return dict(overlap=overlap, connected=paths)


def leaf_start(x):
    # Upper edge of retained leaves in 64x texel coordinates, from the approved pack's cane.
    regions = (
        (7, 3), (15, 4 + abs(x - 13) * .30), (17, 10),
        (23, 5 + abs(x - 18) * .60), (28, 3 + abs(x - 26) * .40), (30, 11),
        (37, 5 + abs(x - 32) * .30), (43, 7), (45, 11),
        (50, 5 + abs(x - 45) * .45), (55, 8), (64, 1.5 + abs(x - 59) * .65),
    )
    return next(y for edge, y in regions if x < edge)


def cane(base):
    n = len(base)
    before = joins(base[:, :, 3])
    out = base.copy()
    height = n * 3 // 16
    out[:height] = 0
    # Carry each actual root into the top of the tile behind the retained leaf tips.
    for xs, drift in zip(runs(base[-1, :, 3]), (-.018, .016, 0, .046)):
        for y in range(height):
            x = xs[0] + round(drift * n * (y / height))
            out[y, x:x + len(xs)] = base[n - 1 - min(y, n // 12), list(xs)]
    for y in range(1, height):
        for x in range(n):
            if base[y, x, 3] and (y + .5) * 64 / n >= leaf_start((x + .5) * 64 / n):
                out[y, x] = base[y, x]
    if n == 16:
        out[1, 7] = 0  # Separate shoots two and three at their tips.
        out[5, 9] = base[6, 9]  # Bridge the diagonal break in shoot three.
    labels, count = _components(out[:, :, 3] != 0)
    for i in range(1, count + 1):
        if np.count_nonzero(labels == i) < n // 4:
            out[labels == i] = 0
    after = joins(out[:, :, 3])
    labels, count = _components(out[:, :, 3] != 0)
    if (not all(after["connected"]) or not np.array_equal(out[0], base[-1])
            or not np.array_equal(base[-n//4:], out[-n//4:])
            or set(labels[-1]) != set(range(count + 1))):
        raise ValueError("Disconnected cane, unrooted fleck, or changed base")
    return out, dict(before=before, after=after, changed=int(np.any(base != out, axis=2).sum()))


def grass(base, original):
    n = len(base)
    r, g, b = base[:, :, :3].astype(int).transpose(2, 0, 1)
    # Only on these checksum-pinned side textures does the soil have this red bias.
    keep = (g - r >= -3) & (g - b > 6)
    depths = (keep * np.arange(1, n + 1)[:, None]).max(axis=0)
    if (keep.sum() != {16: 64, 32: 257, 64: 1016}[n] or not keep[0].all()
            or keep[n//3:].any() or _components(keep)[1] != 1 or depths[0] != depths[-1]):
        raise ValueError("Unexpected side coverage or unmatched ends")
    # Preserve blade contrast before biome multiplication. Leave the underlying dirt alone.
    contrast = {16: 2.1, 32: 1.63, 64: 1.37}[n]
    lum = np.clip(np.rint(197 + (g - 163) * contrast), 50, 255).astype("uint8")
    out = np.zeros_like(original)
    out[keep, :3] = lum[keep, None]
    out[keep, 3] = 255
    was = original[:, :, 3] > 0
    return out, dict(was=int(was.sum()), now=int(keep.sum()), uncovered_before=int((keep & ~was).sum()),
                     over_soil_before=int((~keep & was).sum()), left=int(depths[0]), right=int(depths[-1]),
                     min_depth=int(depths.min()), max_depth=int(depths.max()))


def replay(packs, master, out):
    if digest(master) != MASTER_SHA:
        raise ValueError("Expected Snapshot 5 sugar_cane.png")
    painting = Image.open(master).convert("RGBA")
    alpha = np.asarray(painting)[:, :, 3] >= 128
    report = {"master_runs": {edge: [[xs[0], xs[-1]] for xs in runs(row)]
                              for edge, row in (("top", alpha[0]), ("bottom", alpha[-1]))}}
    out.mkdir(parents=True, exist_ok=False)
    for n, pin in PACKS.items():
        path = packs / f"Copper-and-Canvas-{n}x-0032.zip"
        if digest(path) != pin:
            raise ValueError(f"Unexpected Test 0032 input {path.name}")
        stage = out / str(n)
        (stage / BLOCK).mkdir(parents=True)
        with ZipFile(path) as z:
            stock, side, tint = [Image.open(BytesIO(z.read(name))).convert("RGBA") for name in (CANE, SIDE, TINT)]
            header = z.read("pack.mcmeta")
        (stage / "pack.mcmeta").write_bytes(header)
        if stock.convert("RGBa").tobytes() != sprite_edition(painting, n).convert("RGBa").tobytes():
            raise ValueError("Unexpected cane edition")
        stalks, cane_stats = cane(np.asarray(stock))
        cap, grass_stats = grass(np.asarray(side), np.asarray(tint))
        for key, pixels in ((CANE, stalks), (TINT, cap)):
            if set(np.unique(pixels[:, :, 3])) != {0, 255} or pixels[pixels[:, :, 3] == 0].any():
                raise ValueError(f"Unexpected alpha or hidden color on {key}")
            Image.fromarray(pixels).save(stage / key)
        dest = out / f"CC-Botanical-Review-{n}x.zip"
        canvas_patch.build(path, stage, dest, [TINT, CANE], overlay=True)
        with ZipFile(dest) as z:
            if (z.testzip() or len(z.namelist()) != 3 or z.read("pack.mcmeta") != header
                    or any(z.read(k) != (stage / k).read_bytes() for k in (CANE, TINT))):
                raise ValueError("Unexpected overlay contents")
        report[str(n)] = dict(cane=cane_stats, grass=grass_stats, zip_sha256=digest(dest),
                              png_sha256={k: digest(stage / k) for k in (CANE, TINT)})
    (out / "measurements.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--packs", type=Path, required=True)
    parser.add_argument("--master", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    replay(args.packs, args.master, args.out)
