"""Fit Workshop finishes to four static Minecraft 1.21.1 entity atlases."""
from io import BytesIO

import numpy as np
from PIL import Image

from .furniture_materials import _coords, _grain, _patch
from .texture_sheets import digest, png


# Pin decoded RGBA, including opaque unused regions and the armor stand credit.
_LAYOUT = {
    "entity/minecart": ((64, 32), "1e6e5c96aee255f606a7d4b935c546f2a2fd5584bf848751d8a4872fd036285b"),
    "entity/bell/bell_body": ((32, 32), "71beddde5e137842cc51d0093d1795fab1fd4edf781ee8a0592ce1095bef6ac1"),
    "entity/armorstand/wood": ((64, 64), "89a190e90eb9f9e926b3a400064c5a927b8acd91b8afc976e34683a82f206b86"),
    "entity/enchanting_table_book": ((64, 32), "33999be5c0123e034f442c870949db57513606cfcf5183a4ea1129628a3d586e"),
}
SUPPORTED = frozenset(("minecraft", name) for name in _LAYOUT)


def _finish(face, material, amount, relief=1):
    """Retain the source lighting while working the swatch into this UV island."""
    tint = np.asarray(material.resize((1, 1)))[0, 0].astype(float)
    face += amount * (tint - face)
    face += _grain(face, material, relief)[..., None]


def _inlay(face, radius):
    # Stepped brass bezel around a bevel-cut piece of verdigris enamel.
    x, y = _coords(face)
    dx, dy = x-face.shape[1]/8, y-face.shape[0]/8
    distance = (abs(dx) + abs(dy)) / radius
    face[distance < 1.24] = (69, 37, 24)
    face[distance < 1] = (250, 190, 85)
    face[distance < .69] = (25, 76, 72)
    face[distance < .48] = (57, 168, 144)
    face[(distance < .45) & (dx+dy < 0)] = (142, 230, 188)


def _minecart(canvas, swatches):
    # MinecartModel reuses the same 16x8x2 box for all four walls. The
    # south face points outwards. Both the rim and floor have independent UVs.
    for rect in ((2, 0, 16, 2), (0, 2, 20, 8), (2, 10, 40, 2), (0, 12, 44, 16)):
        _finish(_patch(canvas, *rect), swatches[2], .1, .8)
    wall = _patch(canvas, 20, 2, 16, 8)
    _finish(wall, swatches[6], .54, .75)
    x, y = _coords(wall)
    edge = np.minimum(x, 16-x)
    wall[(y < .65) | (y > 7.3)] -= 50
    wall[y < .25] += 88
    wall[edge < 2.4] = (72, 43, 34)
    wall[edge < 2.1] = (181, 89, 48)
    wall[edge < .5] += 40
    stud = np.hypot(edge-1.1, abs(y-4)-2.5)
    wall[stud < .82] = (77, 48, 36)
    wall[stud < .55] = (247, 184, 87)
    # The central brass wheel is baked into the enamel. Eight broad teeth
    # leave a readable ring around the axle even on the 16px version.
    dx, dy = x-8, y-4
    radius = np.hypot(dx, dy)
    toothed = radius - .65*(np.cos(8*np.arctan2(dy, dx)) > 0)
    wall[toothed < 2.75] = (38, 53, 51)
    wall[toothed < 2.38] = (183, 102, 42)
    wall[(toothed < 2.38) & (dy < 0)] = (244, 181, 81)
    wall[radius < 1.38] = (32, 76, 74)
    wall[radius < .71] = (248, 199, 105)
    floor = _patch(canvas, 24, 12, 20, 16)
    x, y = _coords(floor)
    frame = np.minimum.reduce([x, y, 20-x, 16-y])
    floor[(frame > 1) & (frame < 1.5)] += (73, 26, 3)


def _bell(canvas, swatches):
    # BellRenderer hangs a 6x7x6 body over an 8x2x8 lip. Keep the bright
    # strike band continuous across the four sides as the bell swings.
    for rect in ((6, 0, 12, 6), (8, 13, 16, 8), (0, 21, 32, 2)):
        _finish(_patch(canvas, *rect), swatches[1], .17, .7)
    for u in range(0, 24, 6):
        flank = _patch(canvas, u, 6, 6, 7)
        _finish(flank, swatches[1], .27, .8)
        x, y = _coords(flank)
        flank[(y < .55) | (y > 6.45)] -= (56, 72, 44)
        flank[(y > .55) & (y < .85)] += 43
        flank[np.minimum(x, 6-x) < .5] -= (15, 24, 20)
        # Chased four-point star cut in the brass, flaring towards the rim.
        star = np.sqrt(abs(x-3)) + np.sqrt(abs(y-3.5))
        flank[star < 1.72] = (161, 93, 26)
        flank[star < 1.41] = (255, 204, 71)
        flank[star < 1] = (255, 249, 176)
    _patch(canvas, 0, 21, 32, 2)[:2] -= (44, 76, 38)


def _stand(canvas, swatches):
    # ArmorStandModel neck, legs, body sticks and optional arms. Wrap each
    # ferrule all the way around the 2x2 post, including the hidden rear face.
    for u, v, height in ((0, 0, 7), (8, 0, 11), (16, 0, 7), (24, 0, 12),
                         (32, 16, 12), (40, 16, 11), (48, 16, 7)):
        post = _patch(canvas, u, v+2, 8, height)
        _finish(post, swatches[4], .23, .85)
        x, y = _coords(post)
        band = np.minimum(y, height-y)
        post[band < 1.12] = (89, 47, 28)
        post[band < .85] = (185, 96, 50)
        post[(band < .85) & (x % 2 < .5)] += 48
    for rect in ((3, 26, 24, 3), (0, 29, 30, 3), (2, 48, 16, 2), (0, 50, 20, 2)):
        _finish(_patch(canvas, *rect), swatches[4], .27)
    for u in (12, 24):
        slab = _patch(canvas, u, 32, 12, 12)
        _finish(slab, swatches[8], .29, .8)
        x, y = _coords(slab)
        dx, dy = np.minimum(x, 12-x), np.minimum(y, 12-y)
        slab[np.minimum(dx, dy) < .5] -= 48
        slab[(np.maximum(dx, dy) < 2.65) & (np.minimum(dx, dy) < 1)] = (176, 99, 58)
    _finish(_patch(canvas, 0, 44, 48, 1), swatches[8], .35)


def _book(canvas, swatches):
    # BookModel is shared by the lectern, enchanting table and enchanting UI.
    # Front and back of each thin cover occupy adjacent six-wide panels.
    for u in (0, 6, 16, 22):
        cover = _patch(canvas, u, 0, 6, 10)
        _finish(cover, swatches[5], .52, .8)
        x, y = _coords(cover)
        dx, dy = np.minimum(x, 6-x), np.minimum(y, 10-y)
        cover[np.minimum(dx, dy) < .5] = (79, 41, 26)
        cover[(np.minimum(dx, dy) >= .5) & (np.minimum(dx, dy) < .75)] = (209, 129, 53)
        cover[dx+dy < 1.75] = (246, 185, 72)
        if u in (6, 22):  # Outer faces. Keep the lining quiet behind the pages.
            _inlay(cover, 2)
    spine = _patch(canvas, 12, 0, 4, 10)
    _finish(spine, swatches[5], .38)
    _, y = _coords(spine)
    spine[abs(abs(y-5)-3.5) < .35] = (230, 165, 66)
    # Preserve the ink on both stacks and both faces of the shared turning leaf.
    for u, v in ((1, 11), (7, 11), (13, 11), (19, 11), (24, 10), (29, 10)):
        paper = _patch(canvas, u, v, 5, 8)
        ink = paper[:, :, 0] < 240
        vellum = paper.copy()
        _finish(vellum, swatches[7], .13, .45)
        paper[~ink] = vellum[~ink]


def render(row, data, meta, swatches):
    name = row["Texture"]
    if ((row["Namespace"], name) not in SUPPORTED or meta is not None
            or row.get("Animated", "False") != "False"):
        return None, "unreviewed village fixture"
    size, signature = _LAYOUT[name]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.size != size or image.is_animated:
            return None, "changed village fixture layout"
        source = image.convert("RGBA")
    if digest(source.tobytes()) != signature:
        return None, "changed village fixture artwork"
    guide = source.resize((size[0]*4, size[1]*4), Image.Resampling.NEAREST)
    canvas = np.array(guide.convert("RGB"), dtype=float)
    paint = {"entity/minecart": _minecart, "entity/bell/bell_body": _bell,
             "entity/armorstand/wood": _stand, "entity/enchanting_table_book": _book}
    paint[name](canvas, swatches)
    master = Image.fromarray(np.clip(canvas, 0, 255).round().astype(np.uint8))
    outputs = {}
    for tier in (16, 32, 64):
        target = size[0]*tier//16, size[1]*tier//16
        art = master.resize(target, Image.Resampling.BOX)
        art.putalpha(source.getchannel("A").resize(target, Image.Resampling.NEAREST))
        outputs[tier] = png(art)
    return outputs, "fitted village fixture"
