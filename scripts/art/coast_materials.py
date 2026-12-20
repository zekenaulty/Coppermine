"""Workshop finishes for the seven remaining Minecraft 1.21.1 aquatic body sheets."""
from io import BytesIO

import numpy as np
from PIL import Image

from .livestock_materials import _brush
from .texture_sheets import digest, png


# Decoded RGBA, including the markings of each variant. The guardian beam,
# renderer lighting and swimming animations are independent of these atlases.
_SKINS = {
    "dolphin": ("dolphin", (64, 64), "10872e6c164499bb"),
    "guardian": ("guardian", (64, 64), "b0ef580c6d716075"),
    "guardian_elder": ("guardian", (64, 64), "a3407d3db460aa05"),
    "squid/squid": ("squid", (64, 32), "6afc74ede2d3dcae"),
    "squid/glow_squid": ("squid", (64, 32), "dd0cc0bd057dd282"),
    "tadpole/tadpole": ("tadpole", (16, 16), "69dc0d032a56c5e5"),
    "turtle/big_sea_turtle": ("turtle", (128, 64), "3a13e3086ea65b41"),
}
SUPPORTED = frozenset(("minecraft", "entity/" + n) for n in _SKINS)

# createBodyLayer: (u, v, width, height, depth, finish). Each repeated or
# mirrored box appears once. Leave the guardian's tracked pupil, the turtle
# belly and egg layer, and squid mouth on their original UVs.
_BOXES = {
    "dolphin": (
        (22, 0, 8, 7, 13, "skin"), (51, 0, 1, 4, 5, "fin"), (48, 20, 1, 4, 7, "fin"),
        (0, 19, 4, 5, 11, "skin"), (19, 20, 10, 1, 6, "fluke"), (0, 0, 8, 7, 6, "skin"),
        (0, 13, 2, 2, 4, "skin"),
    ),
    "guardian": (
        (0, 0, 12, 12, 16, "plate"), (0, 28, 2, 12, 12, "plate"),
        (16, 40, 12, 2, 12, "plate"), (0, 0, 2, 9, 2, "spike"),
        (40, 0, 4, 4, 8, "tail"), (0, 54, 3, 3, 7, "tail"),
        (41, 32, 2, 2, 6, "tail"), (25, 19, 1, 9, 9, "fin"),
    ),
    "squid": ((0, 0, 12, 16, 12, "mantle"), (48, 0, 2, 18, 2, "arm")),
    "tadpole": ((0, 0, 3, 2, 3, "skin"), (0, 0, 0, 2, 7, "fin")),
    "turtle": (
        (3, 0, 6, 5, 6, "scales"), (7, 37, 19, 20, 6, "shell"),
        (1, 23, 4, 1, 10, "paddle"), (1, 12, 4, 1, 10, "paddle"),
        (27, 30, 13, 1, 5, "paddle"), (27, 24, 13, 1, 5, "paddle"),
    ),
}


def _faces(rig):
    # Unfold CubeListBuilder. TurtleModel rotates its body +90° around X:
    # the south face points upward, with the head at the small-V end.
    for u, v, w, h, d, role in _BOXES[rig]:
        if w:
            yield u+d, v, w, d, role, "up"
            if role != "mantle":
                yield u+d+w, v, w, d, role, "down"
        for width, side in ((d, "west"), (w, "north"), (d, "east"), (w, "south")):
            if width and not (role == "shell" and side == "north"):
                yield u, v+d, width, h, role, side
            u += width


def _scutes(x, y):
    # Five central shields and two offset rows of costal plates. The gap
    # between the two nearest centres gives each suture a narrow bevel.
    # The outer rows bow toward the front and back of the carapace.
    y = 10 + (y-10)*(1 + .18*((x-9.5)/9.5)**2) + .45*np.cos((x-9.5)*.86)
    cells = [np.hypot((x-9.5-5.6*col)*.82, y-4*row-(2 if col == 0 else 0))
             for col in (-1, 0, 1) for row in range(6 if col else 5)]
    first, second = np.partition(np.stack(cells), 1, axis=0)[:2]
    gap = second-first
    ridge = np.where(gap < .36, -35, np.where(gap < .86, 16, 0))
    return ridge + 10 - 4*first


def _relief(role, side, w, h, brushes, elder):
    silver, enamel, slate, brass = brushes
    j, i = np.indices((h*4, w*4))
    if side == "east":
        i = i[:, ::-1]
    x, y = (i+.5)/4, (j+.5)/4
    edge = np.minimum.reduce([x, y, w-x, h-y])
    a = silver[j+9, i+17]
    b = enamel[j+18, i+7]
    c = slate[j+5, i+16]
    if role == "shell" and side == "south":
        return _scutes(x, y) + 6*b + 5*c - 17*(edge < .46)
    if role in ("scales", "shell", "paddle"):
        across, along = (x, y) if h >= w else (y, x)
        bands = (along/1.8 + .5*np.floor(across/1.5) + .12*b) % 1
        return 6*b + 5*c + np.where(bands < .16, -14, np.where(bands > .84, 10, 0))
    if role == "plate":
        # Keep the square profile; cut an octagonal lip into each large face.
        rim = np.minimum(edge, (w/2-abs(x-w/2)+h/2-abs(y-h/2)-2)*.71)
        bevel = np.where(rim < .54, -23, np.where(rim < 1.07, 17, 0))
        return 9*c + (6*a if elder else 6*b) + (bevel if min(w, h) >= 10 else 0)
    if role in ("spike", "tail"):
        run = y if role == "spike" else x
        metal = a if elder else brass[j+14, i+13]
        return 7*metal + 5*c + 8*np.cos(run*2.1) - 15*(edge < .23)
    if role == "mantle":
        if side == "up":
            return 7*b + 7*a + 8 - 2*np.hypot(x-w/2, y-h/2)
        rib = (x + .3*np.sin(y*.44)) % 3
        return 8*b + 6*a + np.where(rib < .44, -13, np.where(rib > 2.57, 10, 0))
    if role == "arm":
        # All eight tentacles reuse this long vertical strip.
        return 6*b + 8*a + 12*np.cos(y*2.4) - 9*(edge < .36)
    if role in ("fin", "fluke"):
        ray = abs(x-w/2) + .37*y if role == "fluke" else y + .18*x
        return 7*a + 4*b + np.where(ray % 1.5 < .36, -12, 5)
    if side in ("west", "east") and w >= 11:
        # Dolphin flank. The saddle bends from the darker back toward the
        # pale belly, joining the body and tail at the shared shoulder.
        run = x if w == 13 else x-w
        line = y - h*(.46 + .09*np.sin(run*.48))
        return 6*a + 4*b - 19*np.exp(-(line/.44)**2) + 21*np.exp(-((line-.62)/.36)**2)
    # Wet silver sheen along the dolphin's back and the tadpole's shoulders.
    distance = abs(x-w/2) if side in ("up", "down") else y
    highlight = np.exp(-((distance-.26*min(w, h)-.17*np.sin(x*.7))/.44)**2)
    return 7*a + 5*b + 18*highlight - 6 - 8*(edge < .23)


def _finish(source, skin, rig, swatches):
    brushes = [_brush(swatches[i]) for i in (2, 6, 8, 1)]
    delta = np.zeros((source.height*4, source.width*4))
    for u, v, w, h, role, side in _faces(rig):
        tile = _relief(role, side, w, h, brushes, skin == "guardian_elder")
        # TurtleModel stores its two left flippers separately. Reverse the
        # broad upper/under faces so each chevron points out from the body.
        if role == "paddle" and side in ("up", "down") and v in (12, 24):
            tile = tile[:, ::-1]
        delta[4*v:4*(v+h), 4*u:4*(u+w)] = tile

    guide = np.asarray(source.resize((source.width*4, source.height*4), Image.Resampling.NEAREST))
    rgb = guide[..., :3].astype(float)
    # Exact UV exceptions for eyes, eyelids and the guardian's socket.
    for x, y, w, h in {
        "dolphin": ((2, 10, 2, 1), (16, 10, 2, 1), (9, 1, 2, 3)),
        "guardian": ((18, 19, 8, 6),),
        "squid": ((13, 17, 3, 5), (20, 17, 3, 5)),
        "tadpole": ((2, 2, 2, 2), (5, 2, 2, 2)),
        "turtle": ((6, 8, 2, 1), (16, 8, 2, 1)),
    }[rig]:
        delta[4*y:4*(y+h), 4*x:4*(x+w)] = 0
    if skin == "squid/glow_squid":
        # GlowSquidRenderer already interpolates block light with dark ticks.
        # Neither bake in a permanent glow nor paint over its luminous spots.
        delta[(rgb[..., 1] >= 180) | (rgb[..., 1] == 72)] = 0
    delta[guide[..., 3] == 0] = 0
    amount = np.clip(delta/150, -.28, .17)[..., None]
    paint = rgb + np.where(amount > 0, (255-rgb)*amount, rgb*amount)
    return Image.fromarray(paint.round().astype(np.uint8))


def render(row, data, meta, swatches):
    name = row["Texture"]
    if (row["Namespace"], name) not in SUPPORTED or meta is not None or row.get("Animated", "False") != "False":
        return None, "unsupported coast layer"
    skin = name.removeprefix("entity/")
    rig, size, signature = _SKINS[skin]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.is_animated or image.size != size:
            return None, "changed coast layout"
        source = image.convert("RGBA")
    if not digest(source.tobytes()).startswith(signature):
        return None, "changed coast markings or mask"
    master = _finish(source, skin, rig, swatches)
    outputs = {}
    for tier in (16, 32, 64):
        size = source.width*tier//16, source.height*tier//16
        art = master.resize(size, Image.Resampling.BOX)
        art.putalpha(source.getchannel("A").resize(size, Image.Resampling.NEAREST))
        outputs[tier] = png(art)
    return outputs, "fitted coast"
