"""Workshop fittings on the locked Minecraft 1.21.1 equipment and effect meshes."""
from io import BytesIO

import numpy as np
from PIL import Image

from .furniture_materials import _coords, _grain, _patch
from .texture_sheets import digest, png


# Decoded RGBA SHA-256 prefixes. Ordinary and tipped arrows are identical
# here. BeeStingerLayer's 2x1 sample and the 15-pixel bobber stay native.
_LAYOUT = {
    "entity/elytra": ((64, 32), "b8b7f370137c514c"),
    "entity/lead_knot": ((32, 32), "e79a3c01c2603cce"),
    "entity/trident": ((32, 32), "cfc50220a28cc802"),
    "entity/shield_base": ((64, 64), "98b6fc386c777ee3"),
    "entity/shield_base_nopattern": ((64, 64), "ffdb10246c27cace"),
    "entity/projectiles/arrow": ((32, 32), "18e8f2c38c363b1e"),
    "entity/projectiles/tipped_arrow": ((32, 32), "18e8f2c38c363b1e"),
    "entity/projectiles/spectral_arrow": ((32, 32), "7eef492563eedc71"),
    "entity/breeze/breeze": ((32, 32), "3665af6834450ad3"),
    "entity/slime/magmacube": ((64, 32), "2250eb605ed80ffd"),
    "entity/slime/slime": ((64, 32), "e7be6fa556b09cc9"),
}
SUPPORTED = frozenset(("minecraft", path) for path in _LAYOUT)


def _brass(panel, radius):
    panel[radius < 1] = (56, 37, 28)
    panel[radius < .76] = (187, 99, 48)
    panel[radius < .49] = (247, 181, 84)


def _elytra(canvas, swatches):
    # ElytraModel mirrors this one 10x20 rear surface. Only the default
    # membrane is changed. Player cloak and custom wing textures are separate.
    wing = _patch(canvas, 36, 2, 10, 20)
    x, y = _coords(wing)
    wing += _grain(wing, swatches[6], .9)[..., None] + (-13, 8, 5)
    # Three folding spars converge on a single pivot. Pick up the existing
    # cut edge at export instead of filling the ragged negative space.
    dx, dy = x-2, y-3
    ribs = np.minimum.reduce((abs(dx-.19*dy), abs(dx-.54*dy), abs(dx-1.45*dy)/1.6))
    wing[(ribs < .43) & (dy > 0)] = (42, 55, 62)
    wing[(ribs < .19) & (dy > 0)] = (187, 129, 71)
    _brass(wing, np.hypot(dx, dy)/1.58)
    wing[np.hypot(dx, dy) < .48] = (40, 107, 104)


def _knot(canvas, swatches):
    # LeashKnotModel uses only the 6x8x6 box at the origin. Leave the
    # separate unused strip below it and both spiral end caps alone.
    rope = _patch(canvas, 0, 6, 24, 8)
    x, y = _coords(rope)
    twist = (x - .68*y) % 2
    rope += (_grain(rope, swatches[7], .75) + 17*np.cos(twist*np.pi))[..., None]
    clip = abs(x % 6 - 3)
    rope[clip < .95] *= .48
    rope[clip < .67] += (85, 43, 5)
    _brass(rope, np.hypot(clip, abs(y-4)-2.5)/.58)


def _trident(canvas, swatches):
    # ThrownTridentRenderer and the held item share TridentModel's 1x25
    # pole. Keep all tips and the second, flat trident drawing unchanged.
    handle = _patch(canvas, 0, 7, 4, 25)
    x, y = _coords(handle)
    handle += _grain(handle, swatches[6], .73)[..., None]
    grip = (y > 10) & (y < 17)
    handle[grip] *= (.47, .46, .5)
    handle[grip & ((y+x*.5) % 1 < .3)] += (37, 49, 45)
    collar = np.minimum.reduce([abs(y-v) for v in (1, 10, 17, 23.5)])
    handle[collar < .73] = (80, 49, 27)
    handle[collar < .47] = (188, 103, 47)
    handle[(collar < .36) & (x % 1 < .52)] = (239, 178, 83)


def _shield(canvas, swatches, plain):
    # ShieldModel 12x22 plate. BannerRenderer's base and all 42 patterns
    # occupy [2,12) x [2,22). The common work must stay outside that region.
    face = _patch(canvas, 1, 1, 12, 22)
    x, y = _coords(face)
    dx, dy = np.minimum(x, 12-x), np.minimum(y, 22-y)
    rim = np.minimum(dx, dy)
    edge = rim < 1
    face[edge] += _grain(face, swatches[2])[edge, None] + (-30, -9, -4)
    face[rim < .28] -= 37
    _brass(face, np.hypot(dx-.5, dy-.5)/.55)
    back = _patch(canvas, 14, 1, 12, 22)
    back += _grain(back, swatches[4], .8)[..., None]
    if not plain:
        return
    wood = _patch(canvas, 2, 2, 10, 20)
    wood += _grain(wood, swatches[4], .86)[..., None]
    # A cog-shaped boss only on the undecorated shield.
    x, y = _coords(wood)
    r = np.hypot(x-5, y-10)
    teeth = r - .84*(np.cos(8*np.arctan2(y-10, x-5)) > 0)
    wood[teeth < 3.36] = (50, 31, 22)
    wood[teeth < 3.02] = (173, 85, 38)
    wood[(teeth < 2.86) & (y < 10)] = (224, 147, 65)
    wood[r < 2] = (29, 64, 65)
    wood[r < 1.58] = (44, 122, 112)
    _brass(wood, r/.95)


def _arrow(canvas, swatches, spectral):
    # ArrowRenderer wraps the 16x5 side around four vanes. The rear view
    # starts at V=5. Stay inside the one-pixel shaft, clear of both tips.
    shaft = _patch(canvas, 4, 2, 9, 1)
    x, y = _coords(shaft)
    edge = np.minimum(x, 9-x)
    if spectral:
        # Leave the bright yellow core and the white tracer exactly as drawn.
        collar = (edge < 2) & (shaft[..., 1] < 240)
        shaft[collar] += _grain(shaft, swatches[1])[collar, None]
        shaft[collar & (y < .5)] += (28, 25, 13)
    else:
        shaft += _grain(shaft, swatches[4], .73)[..., None]
        shaft[edge < 1.48] = (78, 47, 29)
        shaft[(edge < 1.48) & ((x+y*.5) % 1 < .57)] = (218, 140, 62)


def _breeze(canvas, swatches):
    # BreezeModel has three 2x8x2 rods using the same island. The separate
    # eyes and scrollable 128-square wind pass have no work in this strip.
    rods = _patch(canvas, 0, 19, 8, 8)
    x, y = _coords(rods)
    rods += _grain(rods, swatches[2], .82)[..., None]
    ring = abs(abs(y-4)-2.65)
    rods[ring < .55] *= .54
    rods[ring < .31] += (94, 100, 113)
    rods[(x % 2 < .5) & (abs(y-4) < 1.6)] += (36, 52, 54)


def _magma(canvas, swatches):
    # LavaSlimeModel has eight independently moving one-high rings. Two
    # face rows live off-strip. Do not paint the emissive eyes, inside cube
    # or the overlapping lid UVs revealed when it jumps.
    for layer in range(8):
        u, v = {2: (24, 18), 3: (24, 27)}.get(layer, (0, 8+layer))
        strip = _patch(canvas, u, v, 32, 1)
        x, y = _coords(strip)
        # Each side strip's middle 16 texels line up with the top/bottom
        # faces of higher-offset rings on the shared sheet.
        sides = (x < 8) | (x >= 24)
        grain = _grain(strip, swatches[8], .56)
        strip[sides] += grain[sides, None] * (1, .38, .22)
        # A flicker in the crack between adjacent moving plates.
        seam = (y > .72) & sides & ((x+layer*2.5) % 8 < 4.5)
        strip[seam] += (78, 23, 1)
        strip[seam & ((x+layer*2.5) % 8 < 1.5)] += (86, 53, 8)


def _slime(canvas, swatches):
    # SlimeOuterLayer covers the opaque 6-cube with a translucent 8-cube.
    # Paint only the interior sides, avoiding the front, eyes and mouth.
    for u in (0, 12, 18):
        gel = _patch(canvas, u, 22, 6, 6)
        x, y = _coords(gel)
        gel += _grain(gel, swatches[6], .57)[..., None]
        for cx, cy, size in ((1.65, 3.9, .94), (2.7, 2.1, .51), (4.65, 1.42, .69)):
            bubble = np.hypot(x-cx, y-cy)/size
            gel[(bubble > .58) & (bubble < 1)] -= (22, 29, 20)
            gel[(bubble < .72) & (y < cy)] += (65, 47, 64)


def render(row, data, meta, swatches):
    name = row["Texture"]
    if ((row["Namespace"], name) not in SUPPORTED or meta is not None
            or row.get("Animated", "False") != "False"):
        return None, "unreviewed expedition layer"
    size, signature = _LAYOUT[name]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.size != size or image.is_animated:
            return None, "changed expedition layout"
        source = image.convert("RGBA")
    if not digest(source.tobytes()).startswith(signature):
        return None, "changed expedition artwork"
    guide = source.resize((size[0]*4, size[1]*4), Image.Resampling.NEAREST)
    original = np.asarray(guide)
    canvas = original[..., :3].astype(float)
    role = name.rsplit("/", 1)[1]
    if role.startswith("shield_base"):
        _shield(canvas, swatches, role == "shield_base_nopattern")
    elif role.endswith("arrow"):
        _arrow(canvas, swatches, role == "spectral_arrow")
    else:
        painter = {"elytra": _elytra, "lead_knot": _knot, "trident": _trident,
                   "breeze": _breeze, "magmacube": _magma, "slime": _slime}
        painter[role](canvas, swatches)
    keep = original[..., 3] != 255
    canvas[keep] = original[keep, :3]
    master = Image.fromarray(np.clip(canvas, 0, 255).round().astype(np.uint8))
    outputs = {}
    for tier in (16, 32, 64):
        target = size[0]*tier//16, size[1]*tier//16
        art = master.resize(target, Image.Resampling.BOX)
        art.putalpha(source.getchannel("A").resize(target, Image.Resampling.NEAREST))
        outputs[tier] = png(art)
    return outputs, "fitted expedition"
