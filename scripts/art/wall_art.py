"""Fit selected original paintings to the game's wall sizes. No generator or network access."""
from io import BytesIO
import json
import re

from PIL import Image

from .texture_sheets import digest, png

PREFIX = "assets/minecraft/textures/painting/"


def _unique(pairs):
    result = dict(pairs)
    if len(result) != len(pairs):
        raise ValueError("Duplicate field or painting in selection")
    return result


def measured_box(box):
    if not isinstance(box, list) or len(box) != 4 or any(type(i) is not int for i in box):
        raise ValueError("Supply four integer crop coordinates per painting")
    l, t, r, b = box
    if not (0 <= l < r and 0 <= t < b):
        raise ValueError("Invalid wall painting bounds")
    return l, t, r, b


def detail_limit(width, height, cols, rows):
    pixels = min(width//cols, height//rows)
    if pixels < 64 or not .93 <= width*rows/(height*cols) <= 1.07:
        raise ValueError("Insufficient detail or wrong aspect for wall painting")
    return pixels


def load(folder):
    if folder is None:
        return {}
    works = {}
    seen = set()
    for path in sorted(folder.glob("*/selection.json")):
        recipe = path.read_bytes()
        selection = json.loads(recipe, object_pairs_hook=_unique)
        raw = path.with_name("sheet.png").read_bytes()
        fingerprint = digest(raw)
        if fingerprint != selection["sha256"] or fingerprint in seen:
            raise ValueError(f"Changed or repeated gallery sheet in {path.parent.name}")
        seen.add(fingerprint)
        if not selection.get("prompt") or not selection["images"]:
            raise ValueError("Retain the painting brief and at least one measured rectangle")
        with Image.open(BytesIO(raw), formats=["PNG"]) as sheet:
            if sheet.is_animated:
                raise ValueError("Wall paintings require a static sheet")
            boxes = []
            for name, box in selection["images"].items():
                key = PREFIX + name + ".png"
                if key in works or not re.fullmatch("[a-z0-9_]+", name):
                    raise ValueError(f"Invalid or repeated painting name {name}")
                l, t, r, b = measured_box(box)
                if (r > sheet.width or b > sheet.height or
                        any(l < x2 and r > x1 and t < y2 and b > y1 for x1, y1, x2, y2 in boxes)):
                    raise ValueError(f"Overlapping or invalid artwork cut for {name}")
                boxes.append(box)
                painting = sheet.crop(box).convert("RGBA")
                if painting.getchannel("A").getextrema() != (255, 255):
                    raise ValueError(f"Unexpected transparent canvas in {name}")
                works[key] = painting, dict(sheet=fingerprint, selection=digest(recipe), box=box)
    if not works:
        raise ValueError("No gallery selections found")
    return works


def render(work, row, meta, tiers):
    painting, receipt = work
    w, h = int(row["Width"]), int(row["Height"])
    if (row["Namespace"] != "minecraft" or row["Category"] != "painting"
            or meta is not None or row["Animated"] != "False"
            or w not in (16, 32, 48, 64) or h not in (16, 32, 48, 64)):
        raise ValueError("Unsupported wall dimensions or metadata")
    cols, rows = w//16, h//16
    detail = detail_limit(painting.width, painting.height, cols, rows)
    sizes = {s: s if detail >= s else 64 for s in tiers}
    sprites = {s: png(painting.resize((cols*s, rows*s), Image.Resampling.LANCZOS))
               for s in set(sizes.values())}
    return {s: sprites[n] for s, n in sizes.items()}, dict(receipt, pixels=detail, blocks=[cols, rows])
