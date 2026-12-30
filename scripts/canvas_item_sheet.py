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
from PIL import Image, ImageOps

from art import approved_items
from art.canvas_guides import _components, check_painted_alpha, sprite_edition
from art.texture_sheets import cell_boxes, digest, grid_cells, png
from canvas_build import SIZES
from canvas_patch import HEADER, entries

ASSETS = Path(__file__).resolve().parents[1] / "coppermine/src/main/resources/assets"


PAINTED = "painted-cutout"
PROJECT_CUTOUTS = {name for name in approved_items.RESOURCES if "/armor/" not in name}


# Only reviewed independent consumers. A direct JSON model alone cannot rule out a
# custom renderer. Pin the source, model and pre-policy master pair separately.
BELT = "create:item/belt_connector"
OAK_DOOR = "minecraft:item/oak_door"
REVIEWED = {
    OAK_DOOR: (
        "3baca249439024753bd70565524698068425ef6d11b860beae58e44b15d5e4a4",
        "bd9eb83ab91cb4415585a03aab1666a01df0057c26d26db559f533f5ad2ed87d",
        "eee70a169fdbaef421a911311238ed03042dc9c2c8d318cd7734e143fc27b4e8",
        "e89b01cde93da833f379b937b5b4e463d64da9a2b7da1ffc67d64ae7af015d32"),
    BELT: (
        "f81c762f897a86cccc88a533806b76c31aa1b88bfc1d878b099b297b3bc1972a",
        "c6ee941707f0da0602568821fc9aa3f53ffd751a56c655a50ee2772069680488",
        "a93a1a338f4ec4551d82397a48ea844c7a3a551e3c2881ee5e4ecef178d54b25",
        "a86de341ec92a2567267735f46a0b32ceef2ae533b15601d03b3d699946fc52b"),
    "minecraft:item/iron_sword": (
        "16a6c0e3cc569db43956801f5062ffaaa86f04c9be8166af46b9a60c1ffc49dd",
        "ed1fa2f83955583e70a19791455d13989e8bd93b1d7240e775a57141022bed6b",
        "3d6f39fd0de679ff3e0d57aa834f47e9bebdb48aa9554cb48bd54b0cefa53b30",
        "d8e83b7873bd139b0af9fe79e1ae38188d7795e794ce40dacc4b97bcbcdf4895"),
}


def verified_policy(item, model, sprite, metadata):
    if item not in REVIEWED or (digest(model), digest(sprite)) != REVIEWED[item][:2]:
        raise ValueError(f"Unresolved or stale item renderer, model or source for {item}")
    return flat_policy(item, model, sprite, metadata=metadata)


def check_passage(image, item, holes):
    if item == BELT:
        # This U opens to the exterior. A solid block also has zero enclosed holes.
        n = image.width
        gap = image.getchannel("A").crop((7*n//16, 0, 9*n//16, 17*n//32))
        if holes or gap.getbbox() or not image.getpixel((n//2, 11*n//16))[3]:
            raise ValueError("Expected clear passage between tips and solid lower strap")


OPEN_BEND = "a37743b87a74bf5a1dcc151b1089266834175336bf534db134adfec857d16504"
OPEN_PIXELS = "8c0bb49953377610721a9212ccd3df60aba08f0af6ed121a2f8742cc629b66a6"
OPEN_RECEIPT = "ff1fadfb11a83a7815e0e56e2675de513e002b25406fed1d4b873aad71785aa2"


def inherit_belt(item, record, size):
    """The open bend has a technical four-size receipt but only three reviewed editions."""
    if item != BELT:
        return False
    receipt = record.get("painted_item", {})
    if receipt.get("original") != OPEN_BEND and receipt.get("pixels") != OPEN_PIXELS:
        return False
    if digest(json.dumps(receipt, sort_keys=True).encode()) != OPEN_RECEIPT:
        raise ValueError("Stale reviewed belt receipt")
    return size not in (16, 32, 64)


def painted_cell(raw, policy, padding=0):
    """One immutable input for offline and requested drawings. Do not fit to the old mask."""
    if type(padding) is not int or padding < 0:
        raise ValueError("Invalid transparent padding")
    with Image.open(BytesIO(raw), formats=["PNG"]) as image:
        if (image.mode != "RGBA" or image.is_animated or image.width != image.height
                or image.width < 64 or padding > image.width // 2):
            raise ValueError("Expected a static square transparent RGBA illustration")
        cell = ImageOps.expand(image, padding, fill=(0, 0, 0, 0))
    item = policy["layer0"]
    if policy["alpha_policy"] != PAINTED:
        raise ValueError(f"Wrong alpha policy for {item}")
    # Retain per-edition checks independently of the saved master's own checksum.
    editions = {}
    tiles = {}
    for n in SIZES:
        data, _ = render(cell, n, item, alpha_policy=PAINTED)
        tiles[n] = data
        editions[str(n)] = digest(data)
    return cell, dict(policy=policy, original=digest(raw), padding=padding,
                      pixels=digest(cell.tobytes()), editions=editions), tiles


def flat_policy(item, model_bytes, source_bytes, *, metadata):
    """Only a static, binary, direct layer0 can enter the free illustration route."""
    data = json.loads(model_bytes)
    if (not isinstance(data, dict) or set(data) != {"parent", "textures"}
            or data["parent"] not in ("minecraft:item/generated", "minecraft:item/handheld")
            or data["textures"] != {"layer0": item}):
        raise ValueError(f"Unsupported item model for {item}")
    if metadata:
        raise ValueError(f"Unexpected sprite metadata for {item}")
    check_sprite(source_bytes, (16,), item)
    return dict(parent=data["parent"], layer0=item, alpha_policy=PAINTED)


def check_sprite(raw, sizes, item):
    with Image.open(BytesIO(raw), formats=["PNG"]) as image:
        if (image.is_animated or image.width != image.height or image.width not in sizes
                or set(np.unique(np.asarray(image.convert("RGBA").getchannel("A")))) != {0, 255}):
            raise ValueError(f"Expected a static square cutout for {item}")
        return image.width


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
    if item not in PROJECT_CUTOUTS:
        raise ValueError(f"Unresolved project item renderer for {item}")
    model_bytes = (ASSETS / model).read_bytes()
    policy = flat_policy(item, model_bytes, source.read_bytes(),
                         metadata=source.with_suffix(".png.mcmeta").exists() or name + ".mcmeta" in names)
    old = pack.read(name)
    baseline_size = check_sprite(old, SIZES, item)
    return name, dict(**policy, baseline_size=baseline_size, baseline_sha256=digest(old),
                      model_sha256=digest(model_bytes))


def check_references(read, names, items):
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
            check(json.loads(read(name)), name)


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


def check_oak_panes(clear, bounds):
    # Require four distinct openings above the solid panels, two on each side.
    left, top, right, bottom = bounds
    mid = (left + right) / 2
    sides = [[], []]
    if clear.max() != 5:  # exterior plus four enclosed components
        raise ValueError("Expected four transparent oak door panes")
    for label in range(2, 6):
        y, x = np.nonzero(clear == label)
        if x.min() < mid <= x.max() or y.max() >= top + (bottom - top) * 0.6:
            raise ValueError("Expected separate upper oak door panes")
        sides[int(x.min() >= mid)].append((y.min(), y.max()))
    left_rows, right_rows = map(sorted, sides)
    if (len(left_rows) != 2 or len(right_rows) != 2
            or max(left_rows[0][1], right_rows[0][1]) >= min(left_rows[1][0], right_rows[1][0])):
        raise ValueError("Expected two rows of oak door panes")


def render(cell, size, item, *, alpha_policy):
    if alpha_policy != PAINTED or cell.mode != "RGBA":
        raise ValueError(f"Expected independent painted RGBA for {item}")
    # Keep each square cell intact, including its padding and alignment.
    original, source = silhouette(cell, item)
    sprite = sprite_edition(cell.copy(), size)
    bounds, solid = silhouette(sprite, item)
    if (max(abs(x * size / cell.width - y) for x, y in zip(original, bounds)) > 1.5
            or not 0.8 <= solid.mean() / source.mean() <= 1.2):
        raise ValueError(f"Silhouette changed too much at {size}px for {item}")
    rgba = np.asarray(sprite).copy()
    rgba[~solid] = 0
    # The clear border belongs to region 1. Other transparent regions are holes.
    clear, _ = _components(~solid)
    if item == OAK_DOOR:
        check_oak_panes(_components(~source)[0], original)
        check_oak_panes(clear, bounds)
    holes = np.bincount(clear.ravel())[2:].tolist()
    stats = dict(source_bounds=original, bounds=bounds, pixels=int(solid.sum()), holes=holes)
    content = png(Image.fromarray(rgba))
    with Image.open(BytesIO(content)) as decoded:
        check_painted_alpha(cell, decoded, size, item)
        check_passage(decoded, item, holes)
    return content, stats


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
        check_references(pack.read, names, items)

    files = {HEADER: header}
    with Image.open(BytesIO(raw), formats=["PNG"]) as image:
        if image.mode != "RGBA" or image.is_animated:
            raise ValueError("Use a single static RGBA PNG sheet")
        boxes = cell_boxes(image.size, grid)
        if boxes[0][2] < size:
            raise ValueError("The source cell is smaller than the requested edition")
        cells = zip(items, targets, boxes, grid_cells(image, grid), strict=True)
        for index, (item, (name, baseline_info), box, cell) in enumerate(cells):
            content, stats = render(cell, size, item, alpha_policy=baseline_info["alpha_policy"])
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
