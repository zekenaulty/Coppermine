"""Register the spyglass bezel without painting over the player's field of view."""
from io import BytesIO
import json
import re

from PIL import Image

from .square_sheets import _unique
from .texture_sheets import digest, png
from .wall_art import measured_box

SCOPE = "assets/minecraft/textures/misc/spyglass_scope.png"
SOURCE = "736552955005a663aeab6142825e7a57be8c135687bf57a170f6c44911610192"
METHOD = "fitted spyglass"


def _bounds(info):
    side = info["master"]
    l, t, r, b = measured_box(info["aperture"])
    # Fit four corners and four strips independently. At 64x the inner
    # span is 224*4 and each opaque rim is 16*4 pixels wide.
    if type(side) is not int or min(l, t, side-r, side-b) < 64 or min(r-l, b-t) < 896:
        raise ValueError("Insufficient spyglass detail or invalid aperture")
    return (0, l, r, side), (0, t, b, side)


def load(folder):
    if folder is None:
        return {}
    data = (folder / "sheet.png").read_bytes()
    selection = (folder / "selection.json").read_bytes()
    recipe = json.loads(selection, object_pairs_hook=_unique)
    if (not isinstance(recipe, dict) or recipe.get("sha256") != digest(data)
            or not isinstance(recipe.get("prompt"), str) or not recipe["prompt"].strip()):
        raise ValueError("Changed or undocumented spyglass painting")
    with Image.open(BytesIO(data), formats=["PNG"]) as im:
        if im.is_animated or im.width != im.height or im.convert("RGBA").getchannel("A").getextrema() != (255, 255):
            raise ValueError("Expected opaque square spyglass painting")
        info = dict(sheet=digest(data), selection=digest(selection), master=im.width, aperture=recipe.get("aperture"))
        _bounds(info)
        return {SCOPE: (im.convert("RGB"), info)}


def _frame(master, info, source, size):
    xs, ys = _bounds(info)
    # The original center includes a reflection and a graduated tint.
    # Even the nearly opaque blue innermost edge belongs to that lens.
    edges = (0, size, 15*size, 16*size)
    result = source.resize((edges[-1],)*2, Image.Resampling.NEAREST)
    for j in range(3):
        for i in range(3):
            if i == j == 1:
                continue
            plate = master.crop((xs[i], ys[j], xs[i+1], ys[j+1]))
            shape = edges[i+1]-edges[i], edges[j+1]-edges[j]
            result.paste(plate.resize(shape, Image.Resampling.LANCZOS), (edges[i], edges[j]))
    return result


def render(work, row, data, meta):
    if (row["SHA-256"] != SOURCE or digest(data) != SOURCE or row["Animated"] != "False"
            or meta is not None or (int(row["Width"]), int(row["Height"])) != (256, 256)):
        raise ValueError("Changed spyglass aperture or source")
    master, info = work
    with Image.open(BytesIO(data), formats=["PNG"]) as im:
        source = im.convert("RGBA")
    return {s: png(_frame(master, info, source, s)) for s in (16, 32, 64)}, info


def verify(entries):
    for key, rec in entries.items():
        if rec["method"] != METHOD:
            continue
        if (key != SCOPE or rec["source"] != SOURCE or "metadata" in rec
                or not all(re.fullmatch("[a-f0-9]{64}", rec[f]) for f in ("sheet", "selection"))):
            raise ValueError("Invalid spyglass receipt")
        _bounds(rec)
