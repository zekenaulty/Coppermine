"""Reviewed coverage of existing item paintings. No provider-wide mask changes."""
from functools import cache
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path

import numpy as np
from PIL import Image

from . import canvas_guides as guides

ROOT = Path(__file__).resolve().parents[2] / "art-and-assets/copper-canvas/plans/item-contours"
SIZES = (16, 32, 64)


@cache
def plan():
    return json.loads((ROOT / "items.json").read_text(encoding="utf-8"))


def selected(resource, record, size):
    return (size in SIZES and ":item/" in resource and record.get("alpha") and not record.get("sprite")
            and resource in plan()["items"])


def edition(resource, image, source, size):
    """Return None for another master, provider, geometry or edition, including independent sprites."""
    if not resource or ":item/" not in resource or size not in SIZES or source is None:
        return None
    entry = plan()["items"].get(resource)
    if not entry or source.size != (16, 16):
        return None
    if (sha256(source.convert("RGBA").tobytes()).hexdigest() != entry["source"]
            or sha256(image.convert("RGB").tobytes()).hexdigest() != entry["paint"]):
        return None
    outline = entry["outline"]
    with Image.open(ROOT / (outline.split("/")[-1] + ".png")) as coverage:
        if coverage.mode != "1" or coverage.size != image.size:
            raise ValueError(f"Invalid contour for {resource}")
        sprite = render(image, np.asarray(coverage), size, plan()["outlines"][outline])
    # Pin decoded pixels. Different platforms can legitimately compress identical PNGs differently.
    if sha256(sprite.tobytes()).hexdigest() != entry["rgba"][str(size)]:
        raise ValueError(f"Reviewed {resource} changed at {size}px")
    out = BytesIO()
    sprite.save(out, format="PNG")
    return out.getvalue()


def render(image, mask, size, rules):
    """Filter foreground only, then keep the reviewed thin joins and openings at this resolution."""
    sprite = guides.cutout_edition(image, mask, size, sharpen=False)
    pixels = np.asarray(sprite).copy()
    for x, y, *sample in rules.get("joins", {}).get(str(size), []):
        if sample:
            # A wire thinner than a texel can leave no filtered colour. Borrow the specified neighbour.
            sx, sy = sample
            pixels[y, x, :3] = pixels[sy, sx, :3]
        if not pixels[y, x, :3].any():
            raise ValueError(f"Colour missing at {x},{y} in {size}px join")
        pixels[y, x, 3] = 255
    for x, y in rules.get("open_edges", {}).get(str(size), []):
        pixels[y, x, 3] = 0
    solid = pixels[:, :, 3] > 0
    # The padded exterior counts as one clear region even for an icon touching an edge.
    _, parts = guides._components(solid)
    _, clear = guides._components(np.pad(~solid, 1, constant_values=True))
    if parts != 1 or clear - 1 != rules["open"][SIZES.index(size)]:
        raise ValueError(f"Contour changed at {size}px: {parts} parts and {clear - 1} holes")
    pixels[~solid] = 0
    return Image.fromarray(pixels)
