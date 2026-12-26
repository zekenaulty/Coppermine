"""Moss at the waterline: an add-on pack that lays a sparse moss band on cobblestone where it meets water (#579).

PYTHONPATH=. python -m art.waterline OUT --edition PACK [--zip ZIP]

PACK is a built Copper & Canvas edition, a folder or a zip. The moss is its own: the pixels of its mossy cobblestone
that are green (greenness above MOSS_GREEN, where cobblestone never passes 3). Nothing is painted.

The pack needs Fusion (1.3 or later), which the game already ships. Its block model modifier adds one-face cutout
models to cobblestone, 0.1 texel in front of a face, and Fusion checks each face's neighbours as the chunk is drawn.
In the McBotty probe (Dec 26), a face saw water placed or drained in front of the block below without a resource
reload. Two bands meet across the waterline:
- above: the bottom edge of a face with water in front of the block below it, and none in front of the face itself;
- at: the top edge of a face with water in front of it, and none in front of the block above it. A water block's
  surface sits about an eighth of a block below its top, so this band's moss shows above the surface and runs under it.

Both are cut from the same rows of a face that tiles, so the moss runs on from block to block along a bank and from
the bottom of one course into the top of the next. The cut line wanders by whole cycles across a face, so it repeats
once per block and never jumps at a joint.

With --blocks N (2 to 9) the bands span N blocks instead, as Fusion continuous textures: a block shows the slice its
position picks, so a bank repeats every N blocks, not every block. The strip's moss comes from the same face, its rows
drifting down by DRIFT face heights across the strip (about half a pixel a column at N = 7). Upper and lower bands
of one block column come from one drifted face, so they still meet across the waterline, and the drift wraps where
the strip does. The cut line's waves run over the whole strip.

Only water counts. A waterlogged block is not water to Fusion's match_block; the probe matched a waterlogged stone slab
only by naming it (match_state), so covering them would mean listing every block that can be waterlogged.
"""
import argparse
import io
import json
import math
import shutil
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image

PACK_FORMAT = 34
FUSION = "1.3.0"
NAMESPACE = "copper_canvas"
TARGETS = ["minecraft:cobblestone"]
MOSS_GREEN = 8
DRIFT = 2  # face heights the strip's source rows drift across N blocks
# The bands' depth in texels of a 16-texel face: a mean plus waves of whole cycles per face, so the edge meets itself.
ABOVE = (3.5, ((1.0, 2, 0.7), (0.75, 5, 2.1), (0.4, 9, 4.0)))
AT = (2.0, ((0.6, 3, 1.3), (0.4, 7, 5.2)))
# (face, x, z) of each side's neighbour, and the element that lies 0.1 texel in front of it.
SIDES = {
    "north": ((0, -1), {"from": [0, 0, -0.1], "to": [16, 16, -0.1]}),
    "south": ((0, 1), {"from": [0, 0, 16.1], "to": [16, 16, 16.1]}),
    "west": ((-1, 0), {"from": [-0.1, 0, 0], "to": [-0.1, 16, 16]}),
    "east": ((1, 0), {"from": [16.1, 0, 0], "to": [16.1, 16, 16]}),
}


def read_face(edition, name):
    """RGB array of minecraft:block/NAME from a built edition, a folder or a zip."""
    member = f"assets/minecraft/textures/block/{name}.png"
    edition = Path(edition)
    if edition.is_dir():
        image = Image.open(edition / member)
    else:
        with zipfile.ZipFile(edition) as pack:
            image = Image.open(io.BytesIO(pack.read(member)))
    return np.asarray(image.convert("RGB"))


def moss_mask(face):
    face = face.astype(int)
    return face[..., 1] - (face[..., 0] + face[..., 2]) / 2 > MOSS_GREEN


def depth(spec, size, columns=None, blocks=1):
    """Band depth in pixels at COLUMNS (default every column) of a strip BLOCKS faces of SIZE wide. Column
    BLOCKS * SIZE is column 0 again. Over several blocks each wave runs one cycle more than BLOCKS times its own,
    so no block's cut line matches another's."""
    mean, waves = spec
    width = size * blocks
    x = np.arange(width) if columns is None else np.asarray(columns)
    texels = mean + sum(a * np.sin(2 * math.pi * (cycles * blocks + (blocks > 1)) * x / width + phase)
                        for a, cycles, phase in waves)
    return np.clip(texels, 0.5, 16) * size / 16


def drift(size, blocks):
    """Rows each column of the strip's source is moved down by: DRIFT face heights over the strip, 0 for one block."""
    if blocks == 1:
        return np.zeros(size, int)
    width = size * blocks
    return DRIFT * size * np.arange(width) // width


def strip(mossy, blocks):
    """MOSSY spread over BLOCKS faces, each column's rows drifted down (see drift). It tiles both ways."""
    size = mossy.shape[0]
    x = np.arange(size * blocks)
    rows = (np.arange(size)[:, None] + drift(size, blocks)[None, :]) % size
    return mossy[rows, (x % size)[None, :]]


def bands(mossy, blocks=1):
    """(above, at) RGBA images BLOCKS faces wide: the moss of MOSSY within each band, clear elsewhere."""
    size = mossy.shape[0]
    mossy = strip(mossy, blocks)
    mask = moss_mask(mossy)
    rows = np.arange(size)[:, None]
    above = mask & (size - 1 - rows < depth(ABOVE, size, blocks=blocks)[None, :])
    at = mask & (rows < depth(AT, size, blocks=blocks)[None, :])

    def rgba(keep):
        alpha = np.where(keep, 255, 0).astype(np.uint8)
        return Image.fromarray(np.dstack([np.where(keep[..., None], mossy, 0).astype(np.uint8), alpha]), "RGBA")
    return rgba(above), rgba(at)


def water(dx, dy, dz):
    return {"type": "match_block", "block": "minecraft:water", "offset": [dx, dy, dz]}


def conditions(band, dx, dz):
    """Fusion predicates for BAND on the face whose neighbour is (dx, 0, dz)."""
    if band == "above":
        return {"type": "and", "predicates": [water(dx, -1, dz), {"type": "not", "predicate": water(dx, 0, dz)}]}
    return {"type": "and", "predicates": [water(dx, 0, dz), {"type": "not", "predicate": water(dx, 1, dz)}]}


def model(band, side):
    element = dict(SIDES[side][1])
    element["faces"] = {side: {"texture": "#moss", "uv": [0, 0, 16, 16], "cullface": side}}
    return {"render_type": "minecraft:cutout", "ambientocclusion": True,
            "textures": {"moss": f"{NAMESPACE}:block/waterline/moss_{band}", "particle": "minecraft:block/cobblestone"},
            "elements": [element]}


def modifier():
    appends = []
    for band in ("above", "at"):
        for side, ((dx, dz), _) in SIDES.items():
            appends.append({"model": f"{NAMESPACE}:block/waterline/{band}_{side}",
                            "conditions": conditions(band, dx, dz), "show_breaking_overlay": False})
    return {"targets": TARGETS, "append_models": appends}


def write(out, edition, blocks=1):
    out = Path(out)
    if out.exists():
        shutil.rmtree(out)
    root = out / "assets" / NAMESPACE
    (root / "textures/block/waterline").mkdir(parents=True)
    (root / "models/block/waterline").mkdir(parents=True)
    (root / "fusion/model_modifiers/blocks").mkdir(parents=True)
    if not 1 <= blocks <= 9:
        raise ValueError("Fusion's continuous textures take 1 to 9 columns")
    above, at = bands(read_face(edition, "mossy_cobblestone"), blocks)
    for band, image in (("above", above), ("at", at)):
        image.save(root / f"textures/block/waterline/moss_{band}.png")
        if blocks > 1:
            dump(root / f"textures/block/waterline/moss_{band}.png.mcmeta",
                 {"fusion": {"type": "continuous", "columns": blocks, "rows": 1}})
    for band in ("above", "at"):
        for side in SIDES:
            dump(root / f"models/block/waterline/{band}_{side}.json", model(band, side))
    dump(root / "fusion/model_modifiers/blocks/waterline.json", modifier())
    dump(out / "pack.mcmeta", {"pack": {"pack_format": PACK_FORMAT,
                                        "description": "Copper & Canvas: moss at the waterline (pilot, needs Fusion)"},
                               "fusion": {"minimum_version": FUSION}})
    return out


def dump(path, data):
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def zip_folder(folder, target):
    folder, target = Path(folder), Path(target)
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as pack:
        for path in sorted(folder.rglob("*")):
            if path.is_file():
                pack.write(path, path.relative_to(folder).as_posix())
    return target


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("out")
    parser.add_argument("--edition", required=True, help="a built Copper & Canvas edition, folder or zip")
    parser.add_argument("--zip")
    parser.add_argument("--blocks", type=int, default=1, help="span the bands over this many blocks (2 to 9)")
    args = parser.parse_args()
    out = write(args.out, args.edition, args.blocks)
    if args.zip:
        zip_folder(out, args.zip)
    print(f"wrote {out}")


if __name__ == "__main__":
    main()
