"""Offline trace of canvas_guides.despill. Never overwrites a master or modifies a pack.

    python scripts/canvas_spill_audit.py --fixture --out review
    python scripts/canvas_spill_audit.py master.png --mask pink --rounds 16 --out review-pink

Each wrap mode writes a compressed NumPy file with two [y,x] arrays. Depth 0 means
unselected, -1 means unresolved, and a positive number is the first successful round.
In crossings, bits 1 and 2 indicate direct donors across the X or Y seam respectively.
A local donor previously affected by wrapping does not count as a direct crossing.
These measurements describe the supplied pixels, never an earlier processing stage.
"""
import argparse
from dataclasses import dataclass
from hashlib import sha256
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

from art import canvas_guides as guides

MODES = {"none": (False, False), "x": (True, False), "y": (False, True), "both": (True, True)}
MASKS = {"spill": guides.spill_mask, "pink": guides.guide_pink}


@dataclass
class Trace:
    finished: Image.Image
    depth: np.ndarray
    crossings: np.ndarray

    def summary(self):
        depth, flags = self.depth, self.crossings
        levels, counts = np.unique(depth[depth > 0], return_counts=True)
        return dict(area=depth.size, affected=int((depth != 0).sum()), untouched=int((depth == 0).sum()),
                    unresolved=int((depth < 0).sum()), filled=int((depth > 0).sum()),
                    max_depth=int(depth.max(initial=0)),
                    first_fill={str(k): int(v) for k, v in zip(levels, counts)},
                    direct_x=int((flags & 1 != 0).sum()), direct_y=int((flags & 2 != 0).sum()),
                    direct_both=int((flags == 3).sum()), direct_any=int((flags != 0).sum()))


def trace(image, *, rounds=128, wrap="both", mask=guides.spill_mask):
    """Evaluate only targeted pixels. Preserve the production accumulation order and float precision."""
    if rounds < 0:
        raise ValueError("Expected non-negative rounds")
    xwrap, ywrap = MODES[wrap]
    rgba = np.array(image.convert("RGBA"))
    target = mask(rgba.astype(np.float64))
    h, w = target.shape
    depth = np.zeros((h, w), dtype=np.int32)
    flags = np.zeros((h, w), dtype=np.uint8)
    if not target.any():
        return Trace(image, depth, flags)
    depth[target] = -1
    good = (rgba[:, :, 3] > 0) & ~target
    rgb = rgba[:, :, :3].astype(np.float64)
    # Production starts unresolved RGB at zero, even when rounds=0. Detect it via depth, not colour.
    rgb[target] = 0
    for step in range(1, rounds + 1):
        y, x = np.nonzero(depth < 0)
        if not len(y):
            break
        total = np.zeros((len(y), 3))
        count = np.zeros(len(y), dtype=np.uint8)
        crosses = np.zeros(len(y), dtype=np.uint8)
        for dy in (-1, 0, 1):
            sy = y - dy
            edge_y = (sy < 0) | (sy >= h)
            for dx in (-1, 0, 1):
                sx = x - dx
                edge_x = (sx < 0) | (sx >= w)
                donors = good[sy % h, sx % w]
                if not xwrap:
                    donors &= ~edge_x
                if not ywrap:
                    donors &= ~edge_y
                total[donors] += rgb[sy[donors] % h, sx[donors] % w]
                count += donors
                crosses[donors & edge_x] |= 1
                crosses[donors & edge_y] |= 2
        fill = count > 0
        if not fill.any():
            break
        indices = y[fill], x[fill]
        rgb[indices] = total[fill] / count[fill, None]
        good[indices] = True
        depth[indices] = step
        flags[indices] = crosses[fill]
    rgba[target, :3] = np.clip(rgb[target] + .5, 0, 255).astype(np.uint8)
    return Trace(Image.fromarray(rgba), depth, flags)


def fixture():
    """Different edge colours distinguish local, lateral, vertical and diagonal contributions."""
    image = Image.new("RGBA", (17, 13))
    pen = ImageDraw.Draw(image)
    pen.rectangle((0, 0, 6, 4), fill="#ff00ff")
    pen.rectangle((7, 0, 7, 4), fill="#efad3c")
    pen.rectangle((16, 0, 16, 4), fill="#d54d2a")
    pen.rectangle((0, 12, 6, 12), fill="#1cd5a5")
    pen.point((16, 12), fill="#2865f0")
    pen.point((11, 8), fill="#ff00ff")
    return image


def panel(image, result, mode):
    """Three compact views. Use the saved arrays for coordinates, especially below thumbnail size."""
    d = result.depth
    hot = np.full((*d.shape, 3), (25, 33, 46), dtype=np.uint8)
    hot[d < 0] = (255, 40, 162)
    if (d > 0).any():
        ramp = (d[d > 0, None] - 1) / max(1, int(d.max()) - 1)
        hot[d > 0] = [75, 215, 232] + ramp * [174, -79, -179]
    # Keep even isolated hits visible when reducing large images.
    scale = 296 / max(image.size)
    size = tuple(max(1, round(n * scale)) for n in image.size)
    if scale < 1:
        y, x = np.nonzero(d)
        small = np.full((size[1], size[0], 3), (25, 33, 46), dtype=np.uint8)
        order = np.argsort(np.where(d[y, x] < 0, np.inf, d[y, x]), kind="stable")
        y, x = y[order], x[order]
        small[y * size[1] // image.height, x * size[0] // image.width] = hot[y, x]
        hot = small
    tile = Image.new("RGB", (936, size[1] + 104), "#111925")
    pen = ImageDraw.Draw(tile)
    for i, (item, title) in enumerate([(image, "Input"), (Image.fromarray(hot), "First fill"),
                                       (result.finished, "Output")]):
        x = i * 308 + 14
        pen.text((x, 8), f"{title}   /   wrap {mode}", fill="white")
        thumb = item.convert("RGBA").resize(size, Image.Resampling.NEAREST if scale >= 1 or i == 1
                                            else Image.Resampling.LANCZOS)
        pen.rectangle((x, 28, x + size[0] - 1, 27 + size[1]), fill="#4b5666")
        tile.paste(thumb, (x, 28), thumb)
    # Fold flags into thumbnail space without losing isolated edge hits.
    marks = np.zeros((size[1], size[0]), dtype=np.uint8)
    y, x = np.nonzero(result.crossings)
    np.bitwise_or.at(marks, ((y * 2 + 1) * size[1] // (2 * image.height),
                             (x * 2 + 1) * size[0] // (2 * image.width)), result.crossings[y, x])
    for y, x in zip(*np.nonzero(marks)):
        px, py = 322 + int(x), 28 + int(y)
        pen.rectangle((px - 2, py - 2, px + 2, py + 2),
                      outline={1: "#fff8e5", 2: "#99f580", 3: "#be93fc"}[marks[y, x]])
    pen.text((14, size[1] + 38), "Slate = untouched    Cyan to amber = early to late    Pink = unresolved",
             fill="#dce6f5")
    pen.text((14, size[1] + 57), "Direct seam donors    Ivory = X    Lime = Y    Violet = both axes in thumbnail cell",
             fill="#dce6f5")
    info = result.summary()
    pen.text((14, size[1] + 76), f"Affected {info['affected']} / {d.size}    Max depth {info['max_depth']}"
             f"    Unresolved {info['unresolved']}    X {info['direct_x']}    Y {info['direct_y']}"
             f"    Both {info['direct_both']}", fill="#dce6f5")
    return tile


def audit(image, out, *, mask_name="spill", rounds=128):
    mask = MASKS[mask_name]
    expected = guides.despill(image, rounds=rounds, mask=mask)
    out.mkdir(parents=True, exist_ok=False)
    report = dict(size=image.size, mask=mask_name, rounds=rounds,
                  input_rgba_sha256=sha256(image.convert("RGBA").tobytes()).hexdigest(), modes={})
    panels = []
    for mode in MODES:
        item = trace(image, rounds=rounds, wrap=mode, mask=mask)
        actual = item.finished.convert("RGBA")
        diff = np.any(np.asarray(actual) != np.asarray(expected.convert("RGBA")), axis=2)
        if mode == "both" and diff.any():
            raise ValueError("Trace differs from production despill")
        report["modes"][mode] = dict(**item.summary(), different_from_production=int(diff.sum()))
        np.savez_compressed(out / (mode + ".npz"), depth=item.depth, crossings=item.crossings)
        panels.append(panel(image, item, mode))
    frame = Image.new("RGB", (panels[0].width, sum(p.height for p in panels)))
    for i, item in enumerate(panels):
        frame.paste(item, (0, i * item.height))
    frame.save(out / "comparison.png", optimize=True)
    (out / "summary.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("image", nargs="?", type=Path)
    parser.add_argument("--fixture", action="store_true")
    parser.add_argument("--mask", choices=MASKS, default="spill")
    parser.add_argument("--rounds", type=int, default=128)
    parser.add_argument("--out", type=Path, required=True)
    cli = parser.parse_args()
    if cli.fixture == bool(cli.image):
        parser.error("Provide either a PNG or --fixture")
    source = fixture() if cli.fixture else Image.open(cli.image, formats=["PNG"])
    print(json.dumps(audit(source, cli.out, mask_name=cli.mask, rounds=cli.rounds)))
