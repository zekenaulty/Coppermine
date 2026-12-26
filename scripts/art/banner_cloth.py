"""Banner patterns that show the pack's painted cloth (#504).

The game draws a banner's flag in layers: banner_base (the pole, the bar and a cloth nobody sees), then the base
pattern, entity/banner/base, over the whole flag in the banner's own dye, then each pattern mask in its dye. So a
painted banner_base shows only on the pole and bar; the flag stays the game's flat cloth. Here the base pattern and
every pattern mask take the painted cloth's light and shade at the edition's size. Each keeps its exact shape: a
pattern is a pixel design, so its alpha is the game's, enlarged texel for texel. No paint is needed.

Shields work the same way over shield_base (SHIELD, SHIELD_PREFIX), whose pattern ground the pack builds from pale
birch boards (art/material_entities.py), so a shield's dyes show wood grain.
"""
import numpy as np
from PIL import Image

CLOTH = "minecraft:entity/banner_base"
PREFIX = "minecraft:entity/banner/"
BASE = PREFIX + "base"
SHIELD = "minecraft:entity/shield_base"
SHIELD_PREFIX = "minecraft:entity/shield/"
# The game's masks are greys between 209 and 246, and the dye multiplies them. The cloth's average over the flag is
# set to the game's own, so every dye keeps its colour and only the folds change.
BRIGHT = 230.0


def names(sources, prefix=PREFIX):
    """The pattern masks under PREFIX the game has, as resource names, the base pattern first."""
    folder = "assets/" + prefix.replace(":", "/textures/", 1)
    base = prefix + "base"
    found = sorted(entry[len(folder):-len(".png")] for entry in sources.index
                   if entry.startswith(folder) and entry.endswith(".png") and "/" not in entry[len(folder):])
    return [base] + [prefix + name for name in found if prefix + name != base]


def shade(cloth, flag):
    """The painted CLOTH's light and shade as a grey array, averaging BRIGHT where FLAG (the base pattern's alpha,
    enlarged to the cloth's size) is opaque."""
    rgb = np.asarray(cloth.convert("RGB"), dtype=float)
    light = rgb @ [0.2126, 0.7152, 0.0722]
    covered = flag > 0
    if not covered.any():
        raise ValueError("the base pattern covers none of the cloth")
    return np.clip(light * (BRIGHT / light[covered].mean()), 0, 255)


def pattern(mask, grey):
    """MASK (the game's) at GREY's size: its alpha enlarged texel for texel, its colour the cloth's grey."""
    height, width = grey.shape
    if width % mask.width or height % mask.height or width // mask.width != height // mask.height:
        raise ValueError(f"the cloth ({width}x{height}) isn't a whole multiple of the mask ({mask.width}x{mask.height})")
    alpha = np.asarray(mask.convert("RGBA").getchannel("A").resize((width, height), Image.NEAREST))
    value = np.round(grey).astype(np.uint8)
    rgba = np.dstack([value, value, value, alpha])
    rgba[alpha == 0, :3] = 0  # a clear texel carries no colour, as in the game's masks
    return Image.fromarray(rgba, "RGBA")


def patterns(cloth, sources, prefix=PREFIX):
    """{resource: image} for the base pattern and every pattern mask under PREFIX, from the edition's painted cloth
    (banner_base for banners, shield_base for shields)."""
    resources = names(sources, prefix)
    base = sources.image(prefix + "base").convert("RGBA")
    flag = np.asarray(base.getchannel("A").resize(cloth.size, Image.NEAREST))
    grey = shade(cloth, flag)
    return {resource: pattern(sources.image(resource), grey) for resource in resources}
