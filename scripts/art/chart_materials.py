"""Register a new surveying rule to both of the hand renderer's map states."""
from io import BytesIO
import json
import re

from PIL import Image, ImageChops, ImageOps

from .texture_sheets import digest, png

# The player's hand draws both papers from -7 to +135 around 128 live pixels.
# A checker cell is half a plain paper texel. Both have the same torn silhouette.
PLAIN = "assets/minecraft/textures/map/map_background.png"
CHECKED = "assets/minecraft/textures/map/map_background_checkerboard.png"
SOURCES = {
    PLAIN: (64, "4dfa50d4be9d1c18e9d6ca2fac0949473f4ced4a73acb23485d2a62863c7e04f"),
    CHECKED: (128, "abc1d613ae727c6cd2d6c523129784df03d03aae83e6a1c372ac244d6374cfb7"),
}
METHOD = "fitted map paper"


def _unique(pairs):
    if len(dict(pairs)) != len(pairs):
        raise ValueError("Repeated map selection field")
    return dict(pairs)


def load(folder):
    if folder is None:
        return {}
    art = (folder / "sheet.png").read_bytes()
    selection = (folder / "selection.json").read_bytes()
    note = json.loads(selection, object_pairs_hook=_unique)
    if (not isinstance(note, dict) or note.get("sha256") != digest(art)
            or not isinstance(note.get("prompt"), str) or not note["prompt"].strip()):
        raise ValueError("Changed or undocumented survey paper")
    with Image.open(BytesIO(art), formats=["PNG"]) as im:
        if (im.is_animated or im.width != im.height or im.width < 512
                or im.convert("RGBA").getchannel("A").getextrema() != (255, 255)):
            raise ValueError("Expected opaque square map paper with at least 512px of detail")
        master = im.convert("RGB")
    return dict.fromkeys(SOURCES, (master, dict(sheet=digest(art), selection=digest(selection))))


def render(work, key, row, data, meta, tiers=(16, 32, 64)):
    master, receipt = work
    width, sha = SOURCES[key]
    if (row["SHA-256"] != sha or digest(data) != sha or row["Animated"] != "False"
            or meta is not None or (int(row["Width"]), int(row["Height"])) != (width, width)):
        raise ValueError(f"Changed map registration for {key}")
    with Image.open(BytesIO(data), formats=["PNG"]) as im:
        source = im.convert("RGBA")
    # The locked art uses 214 for unprinted stock. Carry only its edge wear
    # and the renderer's checker values into the printed master.
    shading = source.getchannel("R").point([min(255, round(i * 255 / 214)) for i in range(256)])
    outputs = {}
    # Both sheets cover the same physical map. The checker sheet has
    # twice the pixel pitch and therefore needs twice as much source art.
    pixels = master.width * 16 // width
    sizes = {tier: tier if tier <= pixels else 64 for tier in tiers}
    for size in set(sizes.values()):
        side = width * size // 16
        dims = (side, side)
        ink = shading.resize(dims, Image.Resampling.NEAREST).convert("RGB")
        # Allow one original texel for the torn outer edge. With no inset,
        # much of the narrow rule is clipped off by the alpha silhouette.
        inset = side // 64
        face = (side - 2*inset,)*2
        paper = master.resize(face, Image.Resampling.LANCZOS)
        lined = ImageOps.expand(paper, border=inset, fill=master.getpixel((0, 0)))
        page = ImageChops.multiply(lined, ink)
        page.putalpha(source.getchannel("A").resize(dims, Image.Resampling.NEAREST))
        outputs[size] = png(page)
    return {tier: outputs[n] for tier, n in sizes.items()}, dict(receipt, master=master.width, pixels=pixels)


def verify(entries):
    pages = {k: rec for k, rec in entries.items() if rec["method"] == METHOD}
    if not pages:
        return
    if (pages.keys() != SOURCES.keys() or len({(p["sheet"], p["selection"]) for p in pages.values()}) != 1
            or any(rec["source"] != SOURCES[k][1] or "metadata" in rec
                   or not all(re.fullmatch("[a-f0-9]{64}", rec[f]) for f in ("sheet", "selection"))
                   for k, rec in pages.items())):
        raise ValueError("Incomplete or inconsistent survey paper")
    if any("pixels" in rec or "master" in rec for rec in pages.values()):
        master = pages[PLAIN].get("master")
        if (type(master) is not int or master < 512
                or any(type(rec.get("master")) is not int or rec["master"] != master
                       or type(rec.get("pixels")) is not int or rec["pixels"] != master * 16 // SOURCES[k][0]
                       for k, rec in pages.items())):
            raise ValueError("Invalid survey paper resolution")
