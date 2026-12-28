"""Gate motion for Copper & Canvas editions and standalone trials of the original strip (#721)."""

import argparse
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
from zipfile import ZipFile, ZipInfo

import numpy as np
from PIL import Image

TOP = "assets/minecraft/textures/block/respawn_anchor_top.png"
# The phase alignment below belongs to these paintings. Pin decoded RGBA so
# re-encoding a PNG is harmless but a repaint requires a fresh motion review.
STRIPS = {
    16: "78ba89fdefa27e2fb38d3392365fe75de27101d7a52ebd0dd8480e96458ab23b",
    32: "2088712dcce48153e51b3aa5a46f80facb25c0093e2ec78d3e77e3de4bf07a74",
    64: "20592c87d48800f81b7f86c0d16cc7c9fe26d960a14d82dec09e87a8e3ddb37f",
    128: "29cd8d9b7a2d3ff34fca4cf8795353746df471d499f995c6b1281017b059238c",
}


def continuous(rgb):
    """One clockwise lap from the first sheet's 12 poses, about 8 ticks per quarter turn."""
    # Poses 8..11 overlap the *next* quadrant's 0..3. Bring them back a
    # quarter turn and fade to 0..3 over four ticks. No resampling or
    # duplicated frames, including where quadrant four meets quadrant one.
    quarter = rgb[:8].copy()
    overlap = np.rot90(rgb[8:12], axes=(1, 2)).astype(np.uint16)
    weight = np.arange(1, 5, dtype=np.uint16)[:, None, None, None]
    quarter[:4] = ((5 - weight) * overlap + weight * rgb[:4] + 2) // 5
    return np.concatenate([np.rot90(quarter, -turn, axes=(1, 2)) for turn in range(4)])


def compose(frames, mode):
    """Lock the opaque stone and crystals after edition sharpening. Keep each tick's alpha."""
    size = frames.shape[1]
    edge = size // 8  # Two original texels on each side of the 12×12 opening.
    inside = np.s_[:, edge:-edge, edge:-edge]
    result = np.repeat(frames[:1], len(frames), axis=0)
    result[inside] = frames[inside]
    if mode == "continuous":
        result[inside][..., :3] = continuous(frames[inside][..., :3])
        order = list(range(len(frames)))
    elif mode == "reverse":
        order = list(range(len(frames))) + list(range(len(frames) - 2, 0, -1))
    else:
        raise ValueError(f"Unknown motion {mode}")
    return result, order


class UnreviewedStrip(ValueError):
    """The approved phase alignment does not apply to this painting or timeline."""


def render(strip, meta, mode):
    """Share the exact reviewed animation between the full pack and the trial add-on."""
    if meta.get("animation") != {}:
        raise UnreviewedStrip("Expected Test 28's default one-tick animation")
    size = strip.width
    if size not in STRIPS or strip.height != 32 * size or strip.mode != "RGBA":
        raise UnreviewedStrip("Expected 32 square RGBA frames at 16, 32, 64 or 128 px")
    if sha256(strip.tobytes()).hexdigest() != STRIPS[size]:
        raise UnreviewedStrip("Unrecognized gate painting. Check the Test 28 edition and frame alignment.")
    frames = np.asarray(strip).reshape(32, size, size, 4)
    result, order = compose(frames, mode)
    return Image.fromarray(result.reshape(32 * size, size, 4)), {**meta, "animation": {"frames": order}}


def build(pack, output, mode):
    """Read one reviewed strip. Write a new three-entry ZIP, leaving the input alone."""
    meta = json.loads((pack / (TOP + ".mcmeta")).read_text(encoding="utf-8-sig"))
    with Image.open(pack / TOP) as strip:
        result, meta = render(strip, meta, mode)
    png = BytesIO()
    result.save(png, "PNG")
    description = f"Copper & Canvas | Gate tops {result.width}x | {mode}"
    header = {"pack": {"pack_format": 34, "description": description}}
    with ZipFile(output, "x") as addon:
        addon.writestr(ZipInfo("pack.mcmeta"), json.dumps(header))
        addon.writestr(ZipInfo(TOP), png.getvalue())
        addon.writestr(ZipInfo(TOP + ".mcmeta"), json.dumps(meta))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("pack", type=Path, help="Test 28 pack directory containing assets/")
    parser.add_argument("output", type=Path, help="new resource pack ZIP")
    parser.add_argument("--mode", choices=("continuous", "reverse"), default="continuous")
    args = parser.parse_args()
    build(args.pack, args.output, args.mode)
