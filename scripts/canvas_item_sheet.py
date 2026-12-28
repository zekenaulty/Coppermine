"""Extract reviewed transparent item art into a fresh canvas_patch selection, offline.

Supply a verified Copper & Canvas ZIP and one static RGBA PNG. List each flat
item once in reading order, with no empty cells. The JSON audit goes to stdout.
A size different from the baseline is for a local overlay resolution trial.
"""
import argparse
from io import BytesIO
import json
from pathlib import Path
import re
from zipfile import BadZipFile, ZipFile

import numpy as np
from PIL import Image

from art.canvas_guides import _components, sprite_edition
from art.texture_sheets import cell_boxes, digest, grid_cells, png
from canvas_patch import HEADER, entries

ASSETS = Path(__file__).resolve().parents[1] / "coppermine/src/main/resources/assets"
SIZES = (16, 32, 64, 128)


def checked_item(pack, names, item):
    """Accept only a project's direct single-layer handheld or generated item."""
    if not re.fullmatch(r"[a-z0-9_][a-z0-9_.-]*:item/[a-z0-9_][a-z0-9_-]*", item):
        raise ValueError(f"Expected a flat namespace:item/name ID, got {item!r}")
    namespace, resource = item.split(":")
    model = f"{namespace}/models/{resource}.json"
    texture = f"{namespace}/textures/{resource}.png"
    name = "assets/" + texture
    source = ASSETS / texture
    if not (ASSETS / model).is_file() or not source.is_file() or name not in names:
        raise ValueError(f"Missing project model, source or baseline sprite for {item}")
    if "assets/" + model in names:
        raise ValueError(f"Unexpected model override for {item}")
    model_bytes = (ASSETS / model).read_bytes()
    data = json.loads(model_bytes)
    if (not isinstance(data, dict) or set(data) != {"parent", "textures"}
            or data["parent"] not in ("minecraft:item/generated", "minecraft:item/handheld")
            or data["textures"] != {"layer0": item}):
        raise ValueError(f"Unsupported item model for {item}")
    if source.with_suffix(".png.mcmeta").exists() or name + ".mcmeta" in names:
        raise ValueError(f"Unexpected sprite metadata for {item}")
    old = pack.read(name)
    for raw, sizes in ((source.read_bytes(), (16,)), (old, SIZES)):
        with Image.open(BytesIO(raw), formats=["PNG"]) as image:
            if (image.is_animated or image.width != image.height or image.width not in sizes
                    or set(np.unique(np.asarray(image.convert("RGBA").getchannel("A")))) != {0, 255}):
                raise ValueError(f"Expected a static square cutout for {item}")
            baseline_size = image.width
    return name, dict(baseline_size=baseline_size, baseline_sha256=digest(old), model_sha256=digest(model_bytes))


def check_references(pack, names, items):
    """A matching layer0 can also supply another tool, a child model or an override."""
    owners = {item: "assets/" + item.replace(":", "/models/") + ".json" for item in items}

    def check(data, name):
        if isinstance(data, str):
            ref = data if ":" in data else "minecraft:" + data
            if ref in owners and owners[ref] != name:
                raise ValueError(f"Shared resource {ref} also referenced by {name}")
        elif isinstance(data, (list, dict)):
            for value in data.values() if isinstance(data, dict) else data:
                check(value, name)

    for path in ASSETS.glob("*/models/**/*.json"):
        check(json.loads(path.read_bytes()), "assets/" + path.relative_to(ASSETS).as_posix())
    for name in names:
        if re.fullmatch(r"assets/[^/]+/models/.+\.json", name):
            check(json.loads(pack.read(name)), name)


def silhouette(image, item):
    """Measure the same half-alpha contour that sprite_edition retains."""
    alpha = np.asarray(image.getchannel("A"))
    # Transparent image-tool sheets can carry a one-level rounding residual.
    if alpha[[0, -1], :].max() > 1 or alpha[:, [0, -1]].max() > 1:
        raise ValueError(f"Missing transparent margin for {item}")
    mask = alpha >= 128
    bounds = Image.fromarray(mask).getbbox()
    if not bounds:
        raise ValueError(f"Empty sprite for {item}")
    left, top, right, bottom = bounds
    if min(right - left, bottom - top) < image.width * 0.375 or mask.mean() < 0.05:
        raise ValueError(f"Undersized sprite for {item}")
    if _components(mask)[1] != 1:
        raise ValueError(f"Detached pixels or multiple objects for {item}")
    return bounds, mask


def render(cell, size, item):
    # Keep each square cell intact, including its padding and alignment.
    original, source = silhouette(cell, item)
    sprite = sprite_edition(cell, size)
    bounds, solid = silhouette(sprite, item)
    if (max(abs(x * size / cell.width - y) for x, y in zip(original, bounds)) > 1.5
            or not 0.8 <= solid.mean() / source.mean() <= 1.2):
        raise ValueError(f"Silhouette changed too much at {size}px for {item}")
    rgba = np.asarray(sprite).copy()
    rgba[~solid] = 0
    # The clear border belongs to region 1. Other transparent regions are holes.
    clear, _ = _components(~solid)
    holes = np.bincount(clear.ravel())[2:].tolist()
    stats = dict(source_bounds=original, bounds=bounds, pixels=int(solid.sum()), holes=holes)
    return png(Image.fromarray(rgba)), stats


def build(baseline, sheet, output, *, size, columns, items, holes=None):
    if output.exists() or output.is_symlink():
        raise FileExistsError(f"Use a new directory for the selection: {output}")
    if size not in SIZES or columns < 1 or not items or len(items) % columns or len(set(items)) != len(items):
        raise ValueError("Use a supported edition and one unique item per cell in a complete grid")
    grid = columns, len(items) // columns
    if holes is not None and (len(holes) != len(items) or any(n < 0 for n in holes)):
        raise ValueError("Specify one nonnegative hole count per cell")
    raw = sheet.read_bytes()
    audit = dict(sheet_sha256=digest(raw), grid=grid, size=size, items={})
    with ZipFile(baseline) as pack:
        names = entries(pack)
        if HEADER not in names:
            raise ValueError("Missing pack.mcmeta")
        header = pack.read(HEADER)
        metadata = json.loads(header)
        if (not isinstance(metadata, dict) or set(metadata) != {"pack"} or not isinstance(metadata["pack"], dict)
                or metadata["pack"].get("pack_format") != 34 or "description" not in metadata["pack"]):
            raise ValueError("Expected a simple 1.21.1 resource pack")
        audit["header_sha256"] = digest(header)
        targets = [checked_item(pack, names, item) for item in items]
        check_references(pack, names, items)

    files = {HEADER: header}
    with Image.open(BytesIO(raw), formats=["PNG"]) as image:
        if image.mode != "RGBA" or image.is_animated:
            raise ValueError("Use a single static RGBA PNG sheet")
        boxes = cell_boxes(image.size, grid)
        if boxes[0][2] < size:
            raise ValueError("The source cell is smaller than the requested edition")
        cells = zip(items, targets, boxes, grid_cells(image, grid), strict=True)
        for index, (item, (name, baseline_info), box, cell) in enumerate(cells):
            content, stats = render(cell, size, item)
            if holes is not None and len(stats["holes"]) != holes[index]:
                raise ValueError(f"Expected {holes[index]} holes in {item} at {size}px, got {len(stats['holes'])}")
            files[name] = content
            audit["items"][item] = dict(cell=box, path=name, sha256=digest(content), **baseline_info, **stats)

    output.mkdir()
    for name, content in files.items():
        path = output / name
        path.parent.mkdir(parents=True, exist_ok=True)
        with path.open("xb") as stream:
            stream.write(content)
    return audit


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path, help="verified pack ZIP")
    parser.add_argument("sheet", type=Path, help="reviewed PNG with square cells")
    parser.add_argument("output", type=Path, help="new folder for canvas_patch")
    parser.add_argument("--size", type=int, required=True, choices=SIZES)
    parser.add_argument("--columns", type=int, required=True)
    parser.add_argument("--items", nargs="+", required=True, help="ordered namespace:item/name IDs")
    parser.add_argument("--holes", nargs="+", type=int, help="expected enclosed clear regions per item in the output")
    try:
        print(json.dumps(build(**vars(parser.parse_args())), indent=2))
    except (ValueError, OSError, SyntaxError, BadZipFile) as error:
        parser.error(str(error))
