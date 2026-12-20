"""Prepare a wrap-aware ImageGen guide and recut accepted material cells offline."""
import argparse
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops

from art.texture_sheets import cell_boxes, digest, grid_cells, layout, png
from block_textures import encode, save_import


def grid(path, count, cuts=None):
    with Image.open(path, formats=["PNG"]) as sheet:
        if sheet.is_animated or sheet.convert("RGBA").getchannel("A").getextrema() != (255, 255):
            raise ValueError("A wall pass requires static opaque materials")
        return list(grid_cells(sheet.convert("RGB"), layout(count)[:2], cuts))[:count]


def assemble(cells, count):
    side = min(cell.width for cell in cells)
    columns, rows, _ = layout(count)
    sheet = Image.new("RGB", (side * columns, side * rows))
    for i, cell in enumerate(cells):
        if cell.width != side:
            cell = cell.resize((side, side), Image.Resampling.LANCZOS)
        sheet.paste(cell, ((i % columns)*side, (i // columns)*side))
    return sheet


def wrap(cell, vertical=False):
    # Move the actual join to the middle. The outside edges are now neighbors in the original.
    return ImageChops.offset(cell, 0 if vertical else cell.width//2, cell.height//2)


def prepare(sheet, plan, names, out, mode="join"):
    recipe = json.loads(plan.read_bytes())
    textures = recipe["textures"]
    if (len(names) not in (1, 4, 9, 16) or len(set(names)) != len(names)
            or len(set(textures)) != len(textures) or not set(names).issubset(textures)):
        raise ValueError("Select 1, 4, 9 or 16 distinct existing painted materials")
    cells = grid(sheet, len(textures), recipe.get("cuts"))
    chosen = [cells[textures.index(name)] for name in names]
    if mode != "replace":
        chosen = [wrap(c, mode == "grain") for c in chosen]
    guide = png(assemble(chosen, len(names)))
    record = dict(source=digest(sheet.read_bytes()), recipe=digest(plan.read_bytes()),
                  names=names, guide=digest(guide), mode=mode)
    save_import({out / "guide.png": guide, out / "request.json": encode(record)})
    return record, recipe, cells


def interior(cell, edit, grain=False):
    """Keep same-phase context outside the selected area, including the original neighboring pixels."""
    size = cell.width
    coords = np.minimum(np.arange(size), np.arange(size)[::-1]) / size
    # Only admit paint inside the selection. Preserve a narrow, byte-exact outer guard.
    dist = np.minimum.outer(coords, coords)
    mask = np.clip((dist - .025) / .135, 0, 1)
    if grain:
        # A second pass moves only the stacked join. Let the model bridge the gap the
        # first pass deliberately left at the middle of each side, preserving its corners.
        along = np.clip((coords - .26) / .15, 0, 1)
        across = np.clip((coords - .23) / .16, 0, 1)
        mask = np.minimum.outer(along, across)
    mask = Image.fromarray(np.rint(255 * mask * mask * (3 - 2 * mask)).astype(np.uint8))
    chosen = Image.composite(edit, wrap(cell, grain), mask)
    return ImageChops.offset(chosen, 0 if grain else -(size // 2), -(size // 2))


def review(sheet, plan, names, out, mode, response, cuts=None):
    """Cut a saved response once. Do not run global seam repair or change other cells."""
    record, recipe, cells = prepare(sheet, plan, names, out, mode)
    replacements = grid(response, len(names), cuts)
    original = [c.copy() for c in cells]
    for name, art in zip(names, replacements, strict=True):
        i = recipe["textures"].index(name)
        if min(art.size) < 256:
            raise ValueError("Edit needs at least 256 native pixels per cell")
        side = min(art.width, cells[i].width)
        art = art.resize((side, side), Image.Resampling.LANCZOS)
        if mode != "replace":
            if art.size != cells[i].size:
                raise ValueError("Use an edit at least as large as the source for a registered join")
            art = interior(cells[i], art, mode == "grain")
        cells[i] = art
    # Preserve the exact original cells in a regular packed sheet. Uneven grids are handled
    # by updating only the named rectangles inside the existing source image.
    with Image.open(sheet) as raw:
        result = raw.convert("RGB")
    boxes = cell_boxes(result.size, layout(len(cells))[:2], recipe.get("cuts"))
    for name in names:
        i = recipe["textures"].index(name)
        box = boxes[i]
        dims = (box[2]-box[0], box[3]-box[1])
        if min(dims) > cells[i].width:
            raise ValueError("A replacement must not increase the recorded native resolution")
        result.paste(cells[i].resize(dims, Image.Resampling.LANCZOS), box)
    data = png(result)
    cells = list(grid_cells(result, layout(len(cells))[:2], recipe.get("cuts")))
    # Split corresponding originals/edits at 64x before previewing to match the primary renderer.
    proof = Image.new("RGB", (2*3*64+8, (3*64+6)*len(names)-6), "#182226")
    for row, name in enumerate(names):
        i = recipe["textures"].index(name)
        for column, group in enumerate((original, cells)):
            asset = group[i].resize((64, 64), Image.Resampling.LANCZOS)
            for y in range(3):
                for x in range(3):
                    proof.paste(asset, (column*200 + x*64, row*198 + y*64))
    record.update(response=digest(response.read_bytes()), cuts=cuts, result=digest(data),
                  extraction="wall-v1", filter="lanczos", destination=boxes)
    save_import({out / "candidate.png": data, out / "review.png": png(proof),
                 out / "candidate.json": encode(recipe), out / "selection.json": encode(record)})


def main():
    p = argparse.ArgumentParser(description=__doc__)
    for name in ("sheet", "plan", "out"):
        p.add_argument("--" + name, type=Path, required=True)
    p.add_argument("--names", nargs="+", required=True)
    p.add_argument("--mode", choices=("join", "grain", "replace"), default="join")
    p.add_argument("--response", type=Path, help="Saved image edit. Omit to prepare the guide only.")
    p.add_argument("--cuts", type=json.loads, help="Measured cuts in the returned atlas, including inset")
    args = p.parse_args()
    if args.response:
        review(args.sheet, args.plan, args.names, args.out, args.mode, args.response, args.cuts)
    else:
        prepare(args.sheet, args.plan, args.names, args.out, args.mode)


if __name__ == "__main__":
    main()
