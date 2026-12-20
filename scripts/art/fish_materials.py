"""Face-local Workshop scales and fin rays for the Minecraft 1.21.1 fish rigs."""
from io import BytesIO

import numpy as np
from PIL import Image

from .livestock_materials import _brush
from .texture_sheets import digest, png


# Decoded RGBA SHA-256 prefixes. Pattern shape, dye values and partial
# coverage are part of the contract, including texels outside the base.
_SKINS = {
    "cod": "99aefe5b1c3d2dc1", "salmon": "2693d0508528467e", "pufferfish": "dac68774c819a9d8",
    "tropical_a": "56340a958addea78", "tropical_b": "c07e2e12c8d2cdd8",
    "tropical_a_pattern_1": "41668f6f8c6a39ff", "tropical_a_pattern_2": "be2c5537aa2b802a",
    "tropical_a_pattern_3": "9473930cc79056f7", "tropical_a_pattern_4": "c606a5c2a3f8b4d9",
    "tropical_a_pattern_5": "3d10513d0764e5f0", "tropical_a_pattern_6": "c702ce68615dece4",
    "tropical_b_pattern_1": "da2fae0f18809664", "tropical_b_pattern_2": "6c4e7404737ed56d",
    "tropical_b_pattern_3": "b07af05ad4b0b8c9", "tropical_b_pattern_4": "3e9976030b13002e",
    "tropical_b_pattern_5": "7cbcb631ceb9d65b", "tropical_b_pattern_6": "f365c755e7d51ebe",
}
SUPPORTED = frozenset(("minecraft", "entity/fish/" + skin) for skin in _SKINS)

# (u, v, width, height, depth) from *Model.createBodyLayer. Salmon has an
# articulated waist. The puffer renderer selects a different box per state.
_BODIES = {
    "cod": [(0, 0, 2, 4, 7)],
    "salmon": [(0, 13, 3, 5, 8), (0, 0, 3, 5, 8)],
    "pufferfish": [(0, 27, 3, 2, 3), (12, 22, 5, 5, 5), (0, 0, 8, 8, 8)],
    "tropical_a": [(0, 0, 2, 3, 6)],
    "tropical_b": [(0, 20, 2, 6, 6)],
}
# Two opposing faces of each zero-width membrane after unfolding texOffs.
# (u, v, depth, height) with the tail first. Tops and bottoms fan vertically.
_FINS = {
    "cod": [(22, 7, 4, 4), (20, 0, 6, 1)],
    "salmon": [(20, 16, 6, 5), (2, 4, 3, 2), (0, 6, 4, 2)],
    "tropical_a": [(22, 0, 6, 3), (10, 1, 6, 3)],
    "tropical_b": [(21, 21, 5, 6), (20, 17, 6, 4), (20, 27, 6, 4)],
}


def _relief(rig, swatches):
    # Extract luminance only. TropicalFishRenderer and TropicalFishPatternLayer
    # independently multiply the two neutral passes by their own DyeColor.
    silver, teal, brass = (_brush(swatches[i]) for i in (2, 6, 1))
    relief = np.zeros((128, 128))

    def place(u, v, tile):
        # TropicalFishModelA's second tail face extends to U=34. Its last
        # two columns are off-sheet. Never wrap detail into unrelated islands.
        h, w = tile.shape
        width = min(w, 128 - u*4)
        relief[v*4:v*4+h, u*4:u*4+width] = tile[:, :width]

    def scales(w, h, offset=0):
        j, i = np.indices((h*4, w*4))
        i += offset*4
        x, y = (i+.5)/4, (j+.5)/4
        grain = teal[j+9, i+12] * 6 + silver[j+28, i+17] * 4
        if rig == "pufferfish":
            # Burnished flecks on swollen skin. Keep the separate needles,
            # eyes, mouth and blue fins entirely on their native UVs.
            radius = np.hypot((x+.7*np.floor(y/1.6)) % 1.6 - .8, y % 1.6 - .8)
            return grain + 5*brass[j+24, i+12] + np.where(radius < .3, 14, -3)
        # Stagger the crescent edges with a little drift in the painted grain.
        row = y/1.2
        arc = (x/1.6 + .5*np.floor(row) - .32*np.sin(np.pi*(row % 1)) + grain*.004) % 1
        rim = np.where(arc < .18, -21, np.where(arc > .79, 14, 0))
        return grain + rim + 5 - 12*y/h

    def rays(w, h, tail=False):
        j, i = np.indices((h*4, w*4))
        grain = silver[j+34, i+48]
        run, across, span = (i, j, h) if tail else (j, i, w)
        line = ((across+.5 - span*2) / (3.4 + run*.08) + grain*.03) % 1
        return grain*6 + np.where(line < .33, -20, 6)

    for u, v, w, h, d in _BODIES[rig]:
        # Match opposite sides in local space. Continue from the salmon's
        # rear to its front without restarting the scale phase at the joint.
        flank = scales(d, h, d if rig == "salmon" and v == 0 else 0)
        place(u, v+d, flank)
        place(u+d+w, v+d, flank[:, ::-1])
        # Cold satin on the back, softer underbelly. Leave the puffer caps
        # alone as parts of those islands double as face or spine markings.
        if rig != "pufferfish":
            shine = 7*silver[12:12+4*d, 20:20+4*w] + 4*teal[8:8+4*d, 6:6+4*w]
            place(u+d, v, shine)
            place(u+d+w, v, shine[::-1]*.55)

    for index, (u, v, d, h) in enumerate(_FINS.get(rig, ())):
        fin = rays(d, h, tail=index == 0)
        place(u, v, fin)
        place(u+d, v, fin[:, ::-1])

    # The painted pectorals use a single face per side, mirrored in U.
    if rig != "pufferfish":
        right, left = {
            "cod": ((26, 1), (26, 4)), "salmon": ((0, 0), (4, 0)),
            "tropical_a": ((2, 16), (2, 12)), "tropical_b": ((2, 16), (2, 12)),
        }[rig]
        fin = rays(2, 2)
        place(*right, fin)
        place(*left, fin[:, ::-1])
    # Pin the tropical eyes for both dye passes and the large puffer's
    # turquoise fin roots that share the flank UVs.
    protected = {
        "tropical_a": [(5, 7), (8, 7)], "tropical_b": [(4, 29), (9, 29)],
        "pufferfish": [(5, 9), (6, 9), (17, 9), (18, 9)],
    }
    for x, y in protected.get(rig, ()):
        relief[y*4:y*4+4, x*4:x*4+4] = 0
    return relief


def render(row, data, meta, swatches):
    name = row["Texture"]
    if (row["Namespace"], name) not in SUPPORTED or meta is not None or row.get("Animated", "False") != "False":
        return None, "unsupported fish layer"
    skin = name.rsplit("/", 1)[1]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.is_animated or image.size != (32, 32):
            return None, "changed fish layout"
        source = image.convert("RGBA")
    if not digest(source.tobytes()).startswith(_SKINS[skin]):
        return None, "changed fish markings or mask"

    rig = skin.partition("_pattern_")[0]
    guide = np.asarray(source.resize((128, 128), Image.Resampling.NEAREST))
    rgb = guide[..., :3].astype(float)
    amount = np.clip(_relief(rig, swatches)/150, -.23, .17)[..., None]
    paint = rgb + np.where(amount > 0, (255-rgb)*amount, rgb*amount)
    keep = (guide[..., 3] != 255) | (rgb.max(axis=2) == 0)
    paint[keep] = rgb[keep]
    master = Image.fromarray(paint.round().astype(np.uint8))
    # Reduce RGB separately so BOX never premultiplies the alpha-104 Brinely
    # tail texel. Pattern rays frequently extend beyond the base silhouette.
    outputs = {}
    for tier in (16, 32, 64):
        size = tier*2, tier*2
        art = master.resize(size, Image.Resampling.BOX)
        art.putalpha(source.getchannel("A").resize(size, Image.Resampling.NEAREST))
        outputs[tier] = png(art)
    return outputs, "fitted fish"
