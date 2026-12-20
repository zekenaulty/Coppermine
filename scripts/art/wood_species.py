"""Register wood-family variants from two verified sets of original painted grain."""
from io import BytesIO
import json
from pathlib import Path
import re
import warnings

import numpy as np
from PIL import Image, ImageDraw

from .texture_sheets import digest, png


# 1.21.1 median sRGB colors of plank faces, stripped sides, bark, and cut interiors.
# The source palette is numeric evidence only. All grain comes from Copperline sheets.
# Last field offsets repeats while keeping the plank courses and bark grain upright.
WOODS = {
    "birch":    ("oak",    "c8b77a", "c7b076", "eeeeea", "c8b77a", 13),
    "dark_oak": ("spruce", "492f17", "483924", "3f311d", "492f17", 35),
    "cherry":   ("oak",    "e7bab4", "d99499", "301d29", "e6b5ad", 26),
    "acacia":   ("spruce", "ad5d32", "b25d3b", "696259", "ad5d32", 18),
    "jungle":   ("oak",    "aa7954", "ae8454", "59461a", "aa7954", 47),
    "mangrove": ("spruce", "773934", "7a3731", "4e3f27", "6f2a2d", 56),
    "crimson":  ("spruce", "6a344b", "89395b", "521810", "7e3a56", 41),
    "warped":   ("oak",    "2e7067", "3b9997", "452d5b", "398382", 60),
}
ANIMATED = ("crimson_stem", "warped_stem")


def _master(original, name):
    path = original / "mods/minecraft/textures" / (name + ".png")
    if path.with_suffix(".png.mcmeta").exists():
        raise ValueError("unexpected metadata on a static master")
    data = path.read_bytes()
    record = json.loads(path.with_suffix(".json").read_bytes())
    key = "minecraft:" + name
    job = record["sheet"]
    if not re.fullmatch("[0-9a-f]{64}", job) or digest(data) != record["output"]:
        raise ValueError("changed painting or invalid sheet ID")
    folder = original / "sheets" / job
    spec = (folder / "recipe.json").read_bytes()
    info = json.loads(spec)
    if (digest(spec) != job or digest((folder / "raw.png").read_bytes()) != info["raw"]
            or key not in info["recipe"]["textures"] or info["sources"][key] != record["source"]):
        raise ValueError("changed or unrelated sheet")
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if (image.size != (64, 64) or image.is_animated
                or image.convert("RGBA").getchannel("A").getextrema() != (255, 255)):
            raise ValueError("expected a static opaque 64x64 master")
        return np.asarray(image.convert("RGB"), dtype=float)


def _grade(grain, color, strength=1, mask=None):
    """Map the painted midtone to the species, with warm glints and ink in deep seams."""
    center = np.frombuffer(bytes.fromhex(color), dtype=np.uint8).astype(float)
    light = grain @ [.299, .587, .114]
    pivot = np.median(light if mask is None else light[mask])
    shade = (light - pivot) * strength
    dark = np.clip(-shade / max(pivot, 40) * 1.25, 0, .95)
    bright = np.clip(shade / max(255 - pivot, 60) * 1.35, 0, .9)
    return center + dark[..., None] * ([24, 15, 22] - center) + bright[..., None] * ([255, 242, 212] - center)


def _end(grain, heart, bark, parent):
    # On the two painted cut ends the bark is much less saturated than the rings.
    # Follow the chipped shape of the rind around all four sides.
    y, x = np.indices((64, 64))
    edge = np.minimum.reduce((x, y, 63-x, 63-y))
    saturation = (grain[..., 0] - grain[..., 2]) / (grain[..., 0] + 1)
    threshold = .61 if parent == "oak" else .68
    rind = np.clip((threshold - saturation) * 14 + .5, 0, 1) * (edge < 10)
    core = _grade(grain, heart)
    # Use the outer two rows as the bark's midpoint independently of the interior.
    rim = _grade(grain, bark, mask=edge < 2)
    return core * (1-rind[..., None]) + rim * rind[..., None]


def _birch(grain):
    # Thin paper bark, with tapered horizontal scars over quiet vertical fibers.
    image = Image.fromarray(_grade(grain, "eeeeea", .48).astype("uint8"))
    brush = ImageDraw.Draw(image)
    for x, y, length in ((5, 9, 16), (38, 16, 8), (49, 28, 15), (19, 39, 13), (4, 53, 9), (43, 58, 6)):
        brush.polygon([(x, y), (x+length-3, y-1), (x+length, y+2), (x+3, y+3)], "#645a57")
        brush.line([(x+3, y+1), (x+length-2, y)], "#302732", 2)
    return np.asarray(image)


def _bamboo(grain, color, ends=False):
    # Four culms across, each with a beveled rim and its own node height.
    y, x = np.indices((64, 64))
    u, v = x % 16 - 7.5, y % 16 - 7.5
    if ends:
        radius = np.maximum(np.maximum(abs(u), abs(v)), .70 * (abs(u) + abs(v)))
        relief = np.select([radius > 8, radius > 6, radius > 4, radius > 3],
                           [-.51, .07, .24, -.41], -.23) - (u + v) * .009
    else:
        node = (y - np.choose(x // 16, [34, 9, 51, 19]) + (abs(u) > 5)) % 64
        relief = np.interp(u, [-7.5, -5, -2, 4, 6.5, 7.5], [-.17, .08, .21, 0, -.24, -.52])
        relief += np.select([node == 0, node <= 2, node == 3], [.27, .1, -.3], 0)
    return _grade(grain, color, .62) * (1 + relief[..., None])


def build(original: Path):
    """Return 64px ZIP entries with their qualified parent IDs. Never touch the library."""
    files, masters = {}, {}

    def load(name):
        if name not in masters:
            try:
                masters[name] = _master(original, name)
            except (OSError, KeyError, ValueError, TypeError) as exc:
                warnings.warn(f"Skipping variants of {name}: {exc}", stacklevel=2)
                masters[name] = None
        return masters[name]

    def emit(name, parent, art):
        entry = "assets/minecraft/textures/block/" + name + ".png"
        image = Image.fromarray(np.clip(art, 0, 255).round().astype("uint8")).convert("RGBA")
        files[entry] = png(image), "minecraft:" + parent

    for name, (parent, boards, stripped, bark, heart, shift) in WOODS.items():
        trunk = name + ("_stem" if name in ("crimson", "warped") else "_log")
        for suffix, target, color in (
                ("planks", name + "_planks", boards), ("log", trunk, bark),
                ("stripped", "stripped_" + trunk, stripped),
                ("end", trunk + "_top", heart), ("cut", "stripped_" + trunk + "_top", heart)):
            if target in ANIMATED:
                continue
            key = parent + ("_planks" if suffix == "planks" else "_log")
            if suffix in ("stripped", "cut") or target == "birch_log":
                key = "stripped_" + key
            if suffix in ("end", "cut"):
                key += "_top"
            grain = load(key)
            if grain is None:
                continue
            if suffix in ("end", "cut"):
                grain = np.rot90(grain, shift % 4)
            elif suffix == "planks":
                # Stagger the joined ends of the four boards independently.
                grain = np.vstack([np.roll(course, shift + 19 * i, axis=1)
                                   for i, course in enumerate(np.vsplit(grain, 4))])
            else:
                grain = np.roll(grain, shift, axis=1)
            if suffix == "end":
                art = _end(grain, heart, bark, parent)
            elif target == "birch_log":
                art = _birch(grain)
            else:
                art = _grade(grain, color)
            emit(target, key, art)

    for ends in (False, True):
        key = "stripped_oak_log" + ("_top" if ends else "")
        grain = load(key)
        if grain is None:
            continue
        suffix = "_top" if ends else ""
        emit("bamboo_block" + suffix, key, _bamboo(grain, "958f40" if ends else "809038", ends))
        reeds = _bamboo(grain, "bba84c" if ends else "c8b14d", ends)
        emit("stripped_bamboo_block" + suffix, key, reeds)
        if not ends:
            horizontal = reeds.transpose(1, 0, 2)
            emit("bamboo_planks", key, horizontal)
            y, x = np.indices((64, 64))
            emit("bamboo_mosaic", key, np.where(((x // 32) == (y // 32))[..., None], reeds, horizontal))
    return files
