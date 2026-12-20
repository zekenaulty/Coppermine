"""Dye five Copperline paintings using only the target block's color statistics."""
from io import BytesIO

import numpy as np
from PIL import Image

from .bake_collection import bake
from .texture_sheets import digest, png

DYES = "orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black".split()
# The shulker block PNG supplies particles. Its placed shell is a separate entity atlas.
MATERIALS = ("wool", "shulker_box", "terracotta", "concrete", "concrete_powder")
PARENTS = {f"block/{dye}_{kind}": f"white_{kind}" for kind in MATERIALS for dye in DYES}
SUPPORTED = set(PARENTS)


def _opaque(data, size):
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.size != (size, size) or image.is_animated:
            raise ValueError(f"Expected a static {size}x{size} square")
        rgba = image.convert("RGBA")
        if rgba.getchannel("A").getextrema() != (255, 255):
            raise ValueError("Unexpected cutout or translucency")
        return rgba


def _dye(painting, target):
    """Keep the painting's weave, grains and contours. Fit the dye independently per material."""
    luma = np.array([.299, .587, .114])
    center = np.median(target, axis=(0, 1))
    light = np.asarray(painting.convert("RGB"), dtype=float) @ luma
    # Limit how strongly a quiet vanilla tile can flatten the brushwork, or amplify fine noise.
    gain = np.clip(1.45 * np.std(target @ luma) / max(1, np.std(light)), .72, 1.4)
    relief = (light - np.median(light)) * gain
    # Compress shadows on black dyes and highlights on light dyes without clipping the midtone.
    base = center @ luma
    shadow = 1 - np.exp(np.minimum(relief, 0) / max(base, 12))
    glint = 1 - np.exp(-np.maximum(relief, 0) / max(255 - base, 20))
    rgb = center + shadow[..., None] * ([4, 3, 7] - center) + glint[..., None] * ([255, 248, 235] - center)
    return Image.fromarray(np.rint(rgb).clip(0, 255).astype(np.uint8)).convert("RGBA")


def render(row, data, meta, painted64):
    """Return tier PNGs and the qualified parent painting, or a reason to leave the target alone."""
    parent = PARENTS.get(row["Texture"])
    if not parent or row["Namespace"] != "minecraft" or row["Category"] != "block":
        return None, "Not a supported dyed block"
    if meta is not None or row["Animated"] != "False":
        return None, "Unexpected metadata on a dyed block"
    if digest(data) != row["SHA-256"]:
        return None, "Changed dye source"
    entry = f"assets/minecraft/textures/block/{parent}.png"
    if entry not in painted64 or entry + ".mcmeta" in painted64:
        return None, "Missing or nonstatic white painting"
    try:
        painting = _opaque(painted64[entry], 64)
        target = np.asarray(_opaque(data, 16).convert("RGB"), dtype=float)
    except (ValueError, OSError) as error:
        return None, f"Unverified dye layout: {error}"
    # Downsampling after dyeing shifts saturated wool and powder. Match each tier's
    # midtone after filtering the master to keep the same dye at inventory scale.
    outputs = {size: png(_dye(bake(painting, (size, size)), target)) for size in (16, 32, 64)}
    return outputs, "minecraft:" + parent
