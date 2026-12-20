"""Fit Workshop swatches to 1.21.1 block-entity, hanging-sign and boat surfaces."""
from io import BytesIO

import numpy as np
from PIL import Image

from .texture_sheets import digest, png


# Native dimensions and SHA-256 prefixes of the full 8-bit alpha plane.
# Red lacks the apron of unused opaque pixels on the other bed sheets.
_COLORS = ("white orange magenta light_blue yellow lime pink gray light_gray "
           "cyan purple blue brown green red black").split()
_BOATS = "acacia birch cherry dark_oak jungle mangrove oak spruce bamboo".split()
_SIGNS = _BOATS + ["crimson", "warped"]
_LAYOUT = {
    "entity/banner_base": ((64, 64), "ef3c8c4b0300"),
    **{f"entity/shulker/shulker{suffix}": ((64, 64), "05a7ac5c732f")
       for suffix in [""] + ["_" + c for c in _COLORS]},
    **{f"entity/bed/{c}": ((64, 64), "efe966315cd5" if c == "red" else "f8320e54a661") for c in _COLORS},
    **{f"entity/signs/{w}": ((64, 32), "ae7400143292") for w in _SIGNS},
    **{f"entity/signs/hanging/{w}": ((64, 32), "b78da22b2c33") for w in _SIGNS},
    **{f"gui/hanging_signs/{w}": ((16, 16), "78a626d25055") for w in _SIGNS},
    **{f"entity/chest/{n}": ((64, 64), "03840a616edc") for n in ("normal", "trapped", "ender", "christmas")},
    **{f"entity/chest/{n}_left": ((64, 64), "5bd8e6e9e055") for n in ("normal", "trapped")},
    **{f"entity/chest/{n}_right": ((64, 64), "2069e0a52476") for n in ("normal", "trapped")},
    "entity/chest/christmas_left": ((64, 64), "910886fda56f"),
    "entity/chest/christmas_right": ((64, 64), "3a2be2c68238"),
    **{f"entity/boat/{w}": ((128, 64), {"bamboo": "9f65c38252c0", "jungle": "bf7edec4c489"}
                           .get(w, "5fc40d2d3580")) for w in _BOATS},
    **{f"entity/chest_boat/{w}": ((128, 128), "6fd3ddc96136" if w == "bamboo" else "d351d762b6f7")
       for w in _BOATS},
}

# Lootr 1.21.1-1.11.38.127 uses the same model UVs but several states have
# identical alpha. Pin the decoded RGBA, including the opaque old_chest apron.
_LOOTR = {
    "chest": "108475a9a042d904", "chest_opened": "4c02ef16e5217d59",
    "chest_trapped": "4b1f7e4faf6199aa", "chest_trapped_opened": "0f30073b006d92cf",
    "old_chest": "72dc33e64422ad70", "old_chest_opened": "ea2b38bf4d30a8c3",
    "old_chest_trapped": "007f76c276d5cb7a", "old_chest_trapped_opened": "62ed113042c6eecc",
    "shulker": "9c5445e22a6fe86d", "shulker_opened": "7d8bf5b69df054fb",
    "old_shulker": "2fd9d86b97dbb6a6", "old_shulker_opened": "665de45b881da724",
}
SUPPORTED = frozenset(("minecraft", name) for name in _LAYOUT) | frozenset(("lootr", name) for name in _LOOTR)


def _patch(canvas, x, y, w, h):
    return canvas[4*y:4*(y+h), 4*x:4*(x+w)]


def _coords(tile):
    y, x = (np.indices(tile.shape[:2]) + .5) / 4
    return x, y


def _grain(tile, material, depth=1, *, double=False):
    """Use only luminance relief, keeping the dye, species and hardware palette."""
    h, w = tile.shape[:2]
    if double:
        w *= 2
    cell = material.convert("L").resize((w, h), Image.Resampling.LANCZOS)
    values = np.asarray(cell, dtype=float)
    return np.clip((values-values.mean()) / max(values.std(), 6), -2, 2)*depth*11


def _shade(tile, amount):
    # Keep true black recesses dark and avoid blowing out white fabric.
    light = tile @ [.299, .587, .114]
    amount = amount * np.clip(light/45, 0, 1)
    amount = np.minimum(amount, np.maximum(0, 255-light)*.85)
    tile += amount[..., None]


def _sign(canvas, name, swatches):
    # The hanging board in SignEditScreen and both 14x10 faces of the in-world
    # HangingSignRenderer are addressed at three different offsets.
    if name.startswith("gui/"):
        beam, links = (0, 0, 16, 2), (0, 2, 16, 4)
        faces = [(1, 6, 14, 10)]
    elif "/hanging/" in name:
        beam, links = (0, 0, 40, 6), (0, 6, 26, 6)
        faces = [(2, 14, 14, 10), (18, 14, 14, 10)]
    else:
        beam, links = (0, 14, 8, 16), None
        faces = [(2, 2, 24, 12), (28, 2, 24, 12)]
    wood = _patch(canvas, *beam)
    _shade(wood, _grain(wood, swatches[4]))
    if links:
        chain = _patch(canvas, *links)
        _shade(chain, _grain(chain, swatches[2]))
    for rect in faces:
        face = _patch(canvas, *rect)
        x, y = _coords(face)
        edge = np.minimum.reduce([x, y, rect[2]-x, rect[3]-y])
        # The text itself is drawn later. Confine the bevel to the perimeter.
        shade = _grain(face, swatches[4], .48)
        shade[edge < .25] -= 19
        shade[(edge >= .25) & (edge < .5)] += 11
        _shade(face, shade)


def _bed(canvas, swatches):
    # BedRenderer maps the pillow and the foot to separate boxes. Lay out one
    # continuous diamond quilt in bed space, then return the pieces to the atlas.
    for rect in ((6, 0, 16, 6), (28, 6, 16, 16), (28, 28, 16, 16), (50, 0, 12, 24)):
        wood = _patch(canvas, *rect)
        _shade(wood, _grain(wood, swatches[4], .85))
    pillow = _patch(canvas, 1, 6, 26, 8)
    _shade(pillow, _grain(pillow, swatches[7], .65))
    head, foot = _patch(canvas, 1, 14, 26, 8), _patch(canvas, 1, 28, 26, 16)
    quilt = np.vstack((head, foot))
    x, y = _coords(quilt)
    hem = np.minimum(abs(x-5.75), abs(x-20.25))
    diagonal = np.minimum((x+y) % 4, (x-y) % 4)
    shade = _grain(quilt, swatches[7], .8)
    shade[diagonal < .25] -= 15
    shade[(diagonal >= .25) & (diagonal < .5)] += 8
    shade[hem < .45] -= 21
    shade[(hem < .24) & (y % 1.5 < .9)] += 49
    _shade(quilt, shade)
    head[:], foot[:] = np.vsplit(quilt, [len(head)])


def _shell(canvas, swatches):
    # ShulkerModel: lid (0,0), lower shell (0,28), separate living head (0,52).
    # The open lip is a cutout; never draw a new outline into the opening.
    shell = _patch(canvas, 0, 0, 64, 52)
    _shade(shell, _grain(shell, swatches[6], .85))
    lid = _patch(canvas, 16, 0, 16, 16)
    x, y = _coords(lid)
    radius = np.maximum(abs(x-8), abs(y-8)) + .35*np.minimum(abs(x-8), abs(y-8))
    shade = np.zeros_like(radius)
    shade[abs(radius-5.65) < .24] -= 22
    shade[abs(radius-5.2) < .2] += 19
    shade[abs(abs(x-8) + abs(y-8) - 2) < .32] += 17
    _shade(lid, shade)
    for start, height in ((16, 12), (44, 8)):
        sides = _patch(canvas, 0, start, 64, height)
        x, y = _coords(sides)
        relief = np.where((x % 16 < .5) | (x % 16 > 15.5), -18., 0.)
        relief[y < .5] += 17
        _shade(sides, relief)


def _chest(canvas, name, swatches, cargo=False):
    # ChestRenderer splits 30-wide spans into two 15-wide boxes. On the back
    # the first half of the grain belongs to the opposite block. The lock is
    # a separate cube at the UV origin and must retain its trapped indicator.
    double = name.endswith(("_left", "_right"))
    width = 12 if cargo else 15 if double else 14
    depth = 12 if cargo else 14
    material = swatches[3 if name.endswith("/ender") else 7 if "/christmas" in name else 4]
    boxes = ((59, 4), (76, 8)) if cargo else ((0, 5), (19, 10))
    for v, height in boxes:
        for u in (0, width+depth):
            end = _patch(canvas, u, v+depth, depth, height)
            _shade(end, _grain(end, material))
        for u, y0, h, back in ((depth, v, depth, False), (depth+width, v, depth, False),
                               (depth, v+depth, height, False), (2*depth+width, v+depth, height, True)):
            panel = _patch(canvas, u, y0, width, h)
            span = 2*width if double else width
            start = width if double and (name.endswith("_left") != back) else 0
            x, y = _coords(panel)
            x += start
            grain = _grain(panel, material, double=double)
            if (y0 == v and u == depth) or back:
                grain = grain[::-1]
            grain = grain[:, 4*start:4*(start+width)]
            edge = np.minimum(x, span-x)
            grain[edge < .5] -= 12
            grain[(edge >= .5) & (edge < .75)] += 14
            if h == height and "/christmas" not in name:
                # Raised nail heads are inset from the outer bands, never the join.
                stud = np.hypot(edge-1.65, abs(y-h/2) - (h/2-1.5))
                grain[stud < .55] -= 33
                grain[stud < .35] += 64
            if name.endswith("/ender") and back and y0 == 33:
                grain[(abs(x-7) <= 3) & (abs(y-5) <= 3)] = 0  # Emerald inset
            _shade(panel, grain)


def _boat(canvas, name, swatches):
    # BoatModel and RaftModel share an oar design, but use different origins.
    # The shaft and blade overlap in UV space and must be shaded together.
    if name.endswith("/bamboo"):
        hull = [(0, 0, 64, 24)]
        origins = [(0, 24), (40, 24)]
    else:
        hull = [(0, 0, 62, 19), (0, 19, 40, 8), (0, 27, 36, 8), (0, 35, 60, 8), (0, 43, 60, 8)]
        origins = [(62, 0), (62, 20)]
    for rect in hull:
        panel = _patch(canvas, *rect)
        shade = _grain(panel, swatches[4])
        if rect[3] == 8:
            _, y = _coords(panel)
            shade[(y >= 2) & (y < 2.25)] += 20
            shade[y >= 7.5] -= 16
        _shade(panel, shade)
    for x, y in origins:
        oar = _patch(canvas, x, y, 40, 20)
        _shade(oar, _grain(oar, swatches[4]))
    if name.startswith("entity/chest_boat/"):
        _chest(canvas, name, swatches, cargo=True)


def _standard(canvas, swatches):
    # BannerRenderer puts the 20x40 flag at (0,0). The pattern layers and
    # base color multiply against this white cloth. Fit only the two timbers.
    for rect, vertical in [((44, 2, 8, 42), True), ((0, 44, 44, 2), False), ((2, 42, 40, 2), False)]:
        part = _patch(canvas, *rect)
        x, y = _coords(part)
        if vertical:
            position = y
        else:
            position = np.minimum(x % 22, 22-x % 22)
        band = np.minimum(abs(position-2), abs(position-39))
        shade = _grain(part, swatches[4], .85)
        _shade(part, shade)
        part[band < 1] = (72, 40, 23)
        part[band < .75] = (172, 100, 49)
        part[band < .4] = (234, 171, 80)


def _lootr(canvas, name, swatches):
    # LootrChestBlockRenderer extends ChestRenderer. LootrShulkerBlockRenderer
    # bakes ModelLayers.SHULKER. Keep every state-bearing texel off the brush,
    # including the center gem footprint even on the unopened, empty socket.
    original = canvas.copy()
    red, green, blue = original.transpose(2, 0, 1)
    if "shulker" in name:
        _shell(canvas, swatches)
        material = (red == blue) & (green < red)  # Purple shell between metal strips
        _patch(material, 22, 6, 4, 4)[:] = False
    else:
        _chest(canvas, name, swatches)
        material = (red < 100) & (red > green) & (green > blue) & (blue < 30)  # Dark walnut
        _patch(material, 33, 5, 4, 4)[:] = False
    canvas[~material] = original[~material]


def render(row, data, meta, swatches):
    """Render only known static surfaces, preserving each original atlas cutout."""
    name = row["Texture"]
    if ((row["Namespace"], name) not in SUPPORTED or meta is not None
            or row.get("Animated", "False") != "False"):
        return None, "unreviewed furniture layer"
    lootr = row["Namespace"] == "lootr"
    size, signature = ((64, 64), _LOOTR[name]) if lootr else _LAYOUT[name]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.size != size or image.is_animated:
            return None, "changed furniture layout"
        source = image.convert("RGBA")
    alpha = source.getchannel("A")
    if not digest((source if lootr else alpha).tobytes()).startswith(signature):
        return None, "changed furniture mask"
    w, h = size
    guide = source.resize((w*4, h*4), Image.Resampling.NEAREST)
    canvas = np.array(guide.convert("RGB"), dtype=float)
    if lootr:
        _lootr(canvas, name, swatches)
    elif name == "entity/banner_base":
        _standard(canvas, swatches)
    elif name.startswith(("entity/signs/", "gui/hanging_signs/")):
        _sign(canvas, name, swatches)
    elif name.startswith("entity/bed/"):
        _bed(canvas, swatches)
    elif name.startswith("entity/shulker/"):
        _shell(canvas, swatches)
    elif name.startswith("entity/chest/"):
        _chest(canvas, name, swatches)
    else:
        _boat(canvas, name, swatches)

    canvas[np.asarray(guide.getchannel("A")) == 0] = 0
    master = Image.fromarray(np.clip(canvas, 0, 255).round().astype(np.uint8))
    master.putalpha(guide.getchannel("A"))
    outputs = {}
    for tier in (16, 32, 64):
        target = w*tier//16, h*tier//16
        art = master if tier == 64 else master.resize(target, Image.Resampling.BOX)
        if art.getchannel("A").tobytes() != alpha.resize(target, Image.Resampling.NEAREST).tobytes():
            raise ValueError(f"Lost {name} mask registration at {tier}x")
        outputs[tier] = png(art)
    return outputs, "fitted furniture"
