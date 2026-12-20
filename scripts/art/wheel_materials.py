"""Fit original Workshop materials to Create 6.0.10's shared mechanism UVs."""
from io import BytesIO

import numpy as np
from PIL import Image

from .texture_sheets import png

# Native texels, half-open bounds. Cog and mill JSON UVs use half this scale.
# Include reserved islands too. The union must reproduce the entire input mask.
_PARTS = {
    "axis": (16, [("shaft", 6, 0, 10, 16)]),
    "cogwheel_axis": (16, [("spindle", 6, 0, 10, 16)]),
    "axis_top": (16, [("cap", 6, 6, 10, 10)]),
    "waterwheel_metal": (16, [
        # Both water_wheel OBJs sample the left strip. The mixer uses the right.
        ("socket", 0, 0, 2, 2), ("socket", 0, 2, 3, 5),
        ("socket", 0, 5, 3, 9), ("iron", 0, 9, 3, 12),
        ("socket", 10, 0, 16, 6), ("iron", 10, 6, 16, 8),
    ]),
    "cogwheel": (32, [
        ("hub", 0, 0, 8, 8), ("wood", 0, 8, 8, 12),
        ("hub", 8, 0, 20, 12), ("wood", 0, 12, 12, 15),
        ("wood", 20, 0, 28, 8), ("wood", 29, 0, 32, 8),
        ("tooth", 14, 12, 32, 15), ("tooth", 14, 16, 32, 19), ("wood", 10, 16, 13, 19),
    ]),
    "large_cogwheel": (32, [
        ("hub", 0, 0, 20, 20), ("wood", 0, 20, 20, 23),
        *(("wood", x, 0, x+2, 14) for x in (20, 24, 26, 28, 30)),
        ("tooth", 0, 23, 30, 26), ("tooth", 0, 26, 30, 29),
        ("wood", 20, 19, 23, 22), ("wood", 23, 31, 32, 32),
    ]),
    "millstone": (32, [
        ("grind", 0, 0, 12, 12), ("stone", 0, 12, 12, 17),
        ("stone", 16, 0, 28, 1), ("stone", 12, 9, 20, 16),
        ("hopper", 20, 4, 32, 16), ("wood", 20, 16, 32, 20),
        ("runner", 0, 17, 18, 20), ("runner", 0, 20, 18, 26),
        ("stone", 18, 20, 21, 26), ("base", 0, 26, 16, 32),
    ]),
}
SUPPORTED = frozenset(_PARTS)


def _grain(swatches, index, w, h, center):
    # A square crop squeezed to a shaft would flatten every brush mark. Sample
    # proportionally, with walnut grain running along the length of each billet.
    paint = swatches[index]
    if index == 4 and h > w:
        paint = paint.transpose(Image.Transpose.ROTATE_90)
    ratio = paint.width / max(w, h)
    ox, oy = (paint.width - w*ratio)/2, (paint.height - h*ratio)/2
    tile = paint.resize((4*w, 4*h), Image.Resampling.LANCZOS,
                        box=(ox, oy, paint.width-ox, paint.height-oy))
    colors = np.asarray(tile, dtype=float)
    return center + (colors - np.median(colors, axis=(0, 1))) * 1.15


def _face(part, w, h, swatches):
    y, x = (np.indices((4*h, 4*w)) + .5) / 4
    u, v = x - w/2, y - h/2
    edge = np.minimum(w/2 - abs(u), h/2 - abs(v))
    radius = np.hypot(u, v)
    if part in {"spindle", "socket", "hub", "hopper"}:
        brass = _grain(swatches, 1, w, h, (202, 132, 52))

    if part in {"shaft", "spindle", "cap", "socket", "iron"}:
        tile = _grain(swatches, 2, w, h, (112, 122, 131))
        if part in {"shaft", "spindle"}:
            # Ease the brush strokes into the same reflection at both ends of
            # the full and half shafts sampled by the water wheel and mill.
            fade = np.clip((np.minimum(y % 8, 8 - y % 8) - .125)/1.5, 0, 1)
            tile = (112, 122, 131) + (tile - (112, 122, 131))*fade[..., None]
            edge = w/2 - abs(u)
            tile += (42*np.exp(-((x-1.1)/.45)**2) - 31*(x > 2.8))[..., None]
            if part == "spindle":
                band = abs(abs(v) - 3)
                tile[band < .9] *= .42
                tile[band < .6] = brass[band < .6]
                tile[(band < .6) & (x < 1.5)] += 32
        elif part == "socket":
            pin = radius / min(w, h)
            tile[pin < .36] *= .3
            tile[pin < .25] = brass[pin < .25]
            tile[(pin < .25) & (u+v < 0)] += 32
        elif part == "cap":
            tile[edge < .8] *= .76
            tile[(edge >= .8) & (u+v < 0)] += 29
    elif part in {"grind", "stone", "runner", "base"}:
        tile = _grain(swatches, 8, w, h, (136, 136, 134))
        if part == "grind":
            # Shared stationary bed and spinning quern. Cut tangential furrows
            # around the eye, without drawing a second moving gear in the face.
            furrow = (np.arctan2(v, u)*6/np.pi + radius*.12) % 1
            ring = (radius > 2) & (radius < 5.4)
            tile[ring & (furrow < .15)] *= .55
            tile[ring & (furrow > .85)] += 38
            tile[abs(radius - 1.8) < .3] *= .5
        elif part == "runner":
            tile[abs(u) > 6] += 29
        elif part == "base":
            tile += 28
            tile[(y > 1.6) & (y < 2.1)] *= .52
            tile[(abs(abs(u) - 5) < .6) & (y >= 2.1)] *= .7
    else:
        tile = _grain(swatches, 4, w, h, (120, 78, 43))
        if part == "tooth":
            tile[abs(u) > w/2 - 2.5] += (32, 25, 13)
        elif part in {"hub", "hopper"}:
            # Square rails, warm bolt heads and a dark relieved center. The
            # large gear also reads the centered 14x14 crop of this plate.
            inset = {8: 1.25, 12: 2, 20: 5}[w]
            pin = np.hypot(abs(u) - (w/2-inset), abs(v) - (h/2-inset))
            tile[pin < .94] *= .38
            tile[pin < .63] = brass[pin < .63]
            tile[(pin < .63) & (v % 1 < .5)] += 30
            if part == "hopper":
                opening = np.maximum(np.maximum(abs(u), abs(v)), (abs(u)+abs(v))*.6)
                tile[opening < 3.65] *= .51
                tile[opening < 3] = (19, 15, 17)
            else:
                tile[abs(radius - 2.7) < .66] *= .38
                collar = abs(radius - 2.7) < .37
                tile[collar] = brass[collar]

    # Narrow ink and glint on each island, never filtering over an atlas seam.
    tile[edge < .27] *= .47
    tile[(edge >= .27) & (edge < .56)] += 29
    return np.clip(tile, 0, 255).astype(np.uint8)


def render(row, data, meta, swatches):
    """Use the original only as a registration mask. Reject unknown layouts."""
    name = row["Texture"].removeprefix("block/")
    if (row["Namespace"] != "create" or row["Texture"] != "block/" + name
            or name not in SUPPORTED or row.get("Animated", "False") != "False" or meta is not None):
        return None, "unsupported mechanism or metadata"
    size, parts = _PARTS[name]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.is_animated or image.size != (size, size):
            return None, "unverified mechanism dimensions"
        alpha = image.convert("RGBA").getchannel("A")
    layout = Image.new("L", alpha.size)
    for _, x, y, right, bottom in parts:
        layout.paste(255, (x, y, right, bottom))
    if layout.tobytes() != alpha.tobytes():
        return None, "unverified mechanism mask"

    master = Image.new("RGBA", (4*size, 4*size))
    for part, x, y, right, bottom in parts:
        face = _face(part, right-x, bottom-y, swatches)
        master.paste(Image.fromarray(face), (4*x, 4*y))
    outputs = {}
    for tier in (16, 32, 64):
        side = size * tier // 16
        art = master if tier == 64 else master.resize((side, side), Image.Resampling.BOX)
        if art.getchannel("A").tobytes() != alpha.resize(art.size, Image.Resampling.NEAREST).tobytes():
            raise ValueError(f"Lost {name} mask registration at {tier}x")
        outputs[tier] = png(art)
    return outputs, "fitted mechanism"
