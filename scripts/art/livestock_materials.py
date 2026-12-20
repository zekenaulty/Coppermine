"""Face-local Workshop finishes for the Minecraft 1.21.1 livestock rigs."""
from io import BytesIO

import numpy as np
from PIL import Image

from .texture_sheets import digest, png


# CubeListBuilder.texOffs and addBox dimensions from the mapped 1.21.1
# *Model.createBodyLayer/createBodyMesh methods. Mirrored legs, horns, ears
# and baby variants which sample the same box appear only once.
_HORSE = [
    # Ordinary horse skins also carry the unused cargo chest island.
    (26, 21, 8, 8, 3, "chest"),
    (0, 32, 10, 10, 22, "coat"), (0, 35, 4, 12, 7, "coat"), (0, 13, 6, 5, 7, "face"),
    (56, 36, 2, 16, 2, "mane"), (0, 25, 4, 5, 5, "face"), (48, 21, 4, 11, 4, "coat"),
    (42, 36, 3, 14, 4, "mane"), (26, 0, 10, 9, 9, "tack"), (29, 5, 1, 2, 2, "brass"),
    (32, 2, 0, 3, 16, "tack"), (1, 1, 6, 5, 6, "tack"), (19, 0, 4, 5, 2, "tack"),
]
_BOXES = {
    "cow": [
        (0, 0, 8, 8, 6, "face"), (22, 0, 1, 3, 1, "horn"), (18, 4, 12, 18, 10, "coat"),
        (52, 0, 4, 6, 1, "skin"), (0, 16, 4, 12, 4, "coat"),
    ],
    "pig": [
        (0, 0, 8, 8, 8, "face"), (16, 16, 4, 3, 1, "skin"),
        (28, 8, 10, 16, 8, "skin"), (0, 16, 4, 6, 4, "skin"),
    ],
    "sheep": [
        (0, 0, 6, 6, 8, "face"), (28, 8, 8, 16, 6, "coat"), (0, 16, 4, 12, 4, "skin"),
    ],
    "fleece": [
        (0, 0, 6, 6, 6, "wool"), (28, 8, 8, 16, 6, "wool"), (0, 16, 4, 6, 4, "wool"),
    ],
    "chicken": [
        (0, 0, 4, 6, 3, "face"), (14, 0, 4, 2, 2, "horn"), (14, 4, 2, 2, 2, "skin"),
        (0, 9, 6, 8, 6, "feathers"), (26, 0, 3, 5, 3, "horn"), (24, 13, 1, 4, 6, "feathers"),
    ],
    "goat": [
        (2, 61, 3, 2, 1, "skin"), (23, 52, 0, 7, 5, "mane"), (12, 55, 2, 7, 2, "horn"),
        (34, 46, 5, 7, 10, "face"), (1, 1, 9, 11, 16, "coat"), (0, 28, 11, 14, 11, "coat"),
        (36, 29, 3, 6, 3, "coat"), (49, 29, 3, 6, 3, "coat"),
        (49, 2, 3, 10, 3, "coat"), (35, 2, 3, 10, 3, "coat"),
    ],
    "rabbit": [
        (26, 24, 2, 1, 7, "coat"), (8, 24, 2, 1, 7, "coat"),
        (30, 15, 2, 4, 5, "coat"), (16, 15, 2, 4, 5, "coat"), (0, 0, 6, 5, 10, "coat"),
        (8, 15, 2, 7, 2, "coat"), (0, 15, 2, 7, 2, "coat"), (32, 0, 5, 4, 5, "face"),
        (52, 0, 2, 5, 1, "skin"), (58, 0, 2, 5, 1, "skin"),
        (52, 6, 3, 3, 2, "wool"), (32, 9, 1, 1, 1, "skin"),
    ],
    "horse": _HORSE + [(19, 16, 2, 3, 1, "coat")],
    "donkey": _HORSE + [(0, 12, 2, 7, 1, "skin")],
    "llama": [
        (0, 0, 4, 4, 9, "face"), (0, 14, 8, 18, 6, "wool"), (17, 0, 3, 3, 2, "skin"),
        (29, 0, 12, 18, 10, "wool"), (45, 28, 8, 8, 3, "chest"),
        (45, 41, 8, 8, 3, "chest"), (29, 29, 4, 14, 4, "coat"),
    ],
}


def _faces(rig):
    for x, y, w, h, d, role in _BOXES[rig]:
        if w:
            yield x+d, y, w, d, role
            yield x+d+w, y, w, d, role
        for span in (d, w, d, w):
            if span:
                yield x, y+d, span, h, role
            x += span


# SHA-256 prefixes of the decoded alpha planes. Some coats have unused but
# opaque ear/chest islands. Markings can use hundreds of distinct alpha levels.
_CATALOG = {}


def _group(rig, mask, folder, variants, finish=None):
    for name in variants.split():
        _CATALOG["entity/" + folder + name] = rig, mask, finish


_group("cow", "4f8db41ebd9ae5d9", "cow/", "cow red_mooshroom brown_mooshroom")
_group("chicken", "d2e7344e194fc945", "", "chicken")
_group("goat", "8ec91e88590ae845", "goat/", "goat")
_group("pig", "20532f39f31001c7", "pig/", "pig")
_group("pig", "94cb1d425f59efaa", "pig/", "pig_saddle", "tack")
_group("sheep", "f69afb0564a36c93", "sheep/", "sheep")
_group("fleece", "2249f5730557ebb1", "sheep/", "sheep_fur")
_group("rabbit", "369d2f4a3536a694", "rabbit/", "black brown caerbannog gold salt toast white white_splotched")
_group("donkey", "1f81026ab7273149", "horse/", "donkey mule")
_group("horse", "444de1951797848a", "horse/horse_", "black darkbrown gray")
_group("horse", "7511c89beb9c3382", "horse/horse_", "brown")
_group("horse", "cf984fb88b53c2e7", "horse/horse_", "chestnut white")
_group("horse", "e730c986f1377603", "horse/horse_", "creamy")
for _name, _mask in (
    ("blackdots", "131bab02c108632c"), ("white", "378750db6a68b086"),
    ("whitedots", "ce707d15a558a237"), ("whitefield", "73a21e3728105b6d"),
):
    _group("horse", _mask, "horse/horse_markings_", _name, "markings")
for _name, _mask in (
    ("diamond", "44d7287b99a7d4e4"), ("gold", "64f6f0a78c870c61"),
    ("iron", "f13040d5c16aa4a5"), ("leather", "27b902d071837fe6"),
):
    _group("horse", _mask, "horse/armor/horse_armor_", _name, _name)
_group("llama", "386a75e9bcbc0b4a", "llama/", "brown creamy")
_group("llama", "71792ad5ea84bae1", "llama/", "gray")
_group("llama", "e1f224c75b5060a3", "llama/", "white")
for _name, _mask in (
    ("black", "918af56d1fc75b9c"), ("blue", "af08ee490c4df39a"),
    ("brown green light_blue lime orange pink purple yellow", "c1210a9719db59f0"),
    ("cyan", "11b3b749989bb307"), ("gray", "635e88aa1cb6a888"),
    ("light_gray", "93eb96cbc27e8b43"), ("magenta", "542d82c8a57906ef"),
    ("red trader_llama", "174d29daf995a54e"), ("white", "cbd2fc402e7da0da"),
):
    _group("llama", _mask, "llama/decor/", _name, "carpet")
SUPPORTED = frozenset(_CATALOG)


# Pupil locations in the native face islands, including the horse's side views.
_EYES = {
    "cow": (6, 13, 9), "pig": (8, 15, 11), "chicken": (3, 6, 4), "sheep": (8, 13, 10),
    "goat": (37, 55, 58), "rabbit": (38, 40, 6), "horse": (4, 15, 21),
    "donkey": (4, 15, 21), "llama": (7, 12, 22),
}
# Workshop materials sheet indices. Sample luminance only, so markings and
# armor colors remain independent of the material's own pigment.
_MATERIAL = {
    "coat": 5, "face": 5, "skin": 5, "mane": 5, "markings": 5, "tack": 5, "leather": 5,
    "wool": 7, "feathers": 7, "carpet": 7, "horn": 8, "chest": 4,
    "brass": 1, "gold": 1, "iron": 2, "diamond": 6,
}


def _brush(cell):
    tile = cell.convert("L").resize((112, 112), Image.Resampling.LANCZOS)
    values = np.asarray(tile, dtype=float)
    return np.clip((values - values.mean()) / max(6, values.std()), -2, 2)


def _relief(role, w, h, u, v, brush):
    # Independent local coordinates keep scallops, fluting and stitch paths
    # from crossing an unrelated face in this densely packed atlas.
    y, x = (np.indices((4*h, 4*w)) + .5)/4
    edge = np.minimum.reduce((x, w-x, y, h-y))
    grain = brush[(y*4 + v*4).astype(int) % 112, (x*4 + u*4).astype(int) % 112]
    tone = 6*grain + 4 - 8*y/h
    if role in {"coat", "mane", "markings"}:
        # Break up the tufts with the hand-painted grain and comb the mane.
        length, curl = (4, .08) if role == "mane" else (1.75, .26)
        lock = (x*1.27 + .2*y + .31*np.floor(y/length + grain*.16) + curl*grain) % 1
        tone += np.where(lock < .23, -9, np.where(lock > .82, 9, 0))
        tone -= np.where((y/length + curl*grain + abs(lock-.5)*.42) % 1 < .13, 11, 0)
    elif role == "wool":
        # Use uneven bundles of curved wool instead of regular shingles.
        row = y/1.8 + grain*.1
        dx = (x/1.7 + .5*np.floor(row) + grain*.15) % 1 - .5
        hem = row % 1 + dx**2*1.7
        tone += np.where(hem > 1, -20, np.where(hem > .78, 14, 0))
    elif role == "feathers":
        row = y/2.5
        dx = (x/2.5 + .5*np.floor(row)) % 1 - .5
        hem = row % 1 + abs(dx)
        tone += np.where(hem > 1, -28, np.where(hem > .78, 13, 0))
        tone[abs(dx) < .06] -= 12
    elif role in {"tack", "leather", "carpet"}:
        seam = edge < .55
        tone[seam] -= 28
        tone[seam & ((x+y) % 1.5 < .75)] += 66
        if role == "carpet":
            tone += 12*np.cos(np.pi*(x+y))*np.cos(np.pi*(x-y))
    elif role in {"gold", "iron", "diamond", "brass", "chest", "horn"}:
        tone[edge < .3] -= 30
        tone[(edge >= .3) & (edge < .62)] += 32
        if role not in {"horn", "chest"}:
            tone += 24*np.exp(-((x+.7*y - w*.65)/1.2)**2)
    return tone


def _finish(source, rig, overlay, swatches):
    guide = source.resize((source.width*4, source.height*4), Image.Resampling.NEAREST)
    colors = np.asarray(guide.convert("RGB"), dtype=float)
    # The native color map locates individual breed markings and tiny details.
    # Compress it into paint bands, with cool shadows and warm coat highlights.
    light = colors @ [.299, .587, .114]
    paint = np.round(colors/12)*11 + (1 - light[..., None]/255)*(15, 13, 21)
    paint += (light[..., None]/255)*(16, 10, 4)
    brushes = {}
    for u, v, w, h, role in _faces(rig):
        role = overlay or role
        index = _MATERIAL[role]
        if index not in brushes:
            brushes[index] = _brush(swatches[index])
        patch = paint[4*v:4*(v+h), 4*u:4*(u+w)]
        patch += _relief(role, w, h, u, v, brushes[index])[..., None]
    if overlay in {"tack", "carpet", "leather"}:
        # On cutouts the stitched edge can fall well inside a cube face.
        mask = np.asarray(guide.getchannel("A")) > 0
        padded = np.pad(mask, 2)
        inside = (padded[:-4, 2:-2] & padded[4:, 2:-2]
                  & padded[2:-2, :-4] & padded[2:-2, 4:])
        rim = mask & ~inside
        y, x = np.indices(mask.shape)
        paint[rim] *= .66
        paint[rim & ((x + y) % 7 < 3)] += (68, 52, 36)
    if not overlay and rig in _EYES:
        left, right, y = _EYES[rig]
        for x in (left, right):
            pupil = paint[y*4:y*4+4, x*4:x*4+4]
            pupil *= .69
            pupil[0, 1] = (233, 229, 206)
            pupil[1, 1] += 42

    if rig == "fleece" or overlay in {"leather", "markings"}:
        # Fleece and leather are tinted by the renderer. Markings are layered
        # over the separately selected horse coat, with fractional coverage.
        paint[:] = (paint @ [.299, .587, .114])[..., None]
    art = Image.fromarray(np.clip(paint, 0, 255).astype(np.uint8))
    art.putalpha(guide.getchannel("A"))
    return art


def render(row, data, meta, swatches):
    name = row["Texture"]
    if (row["Namespace"] != "minecraft" or name not in SUPPORTED
            or row.get("Animated", "False") != "False" or meta is not None):
        return None, "unsupported livestock layer or metadata"
    rig, expected, overlay = _CATALOG[name]
    size = (128, 64) if rig == "llama" else (64, 64) if rig in {"horse", "donkey", "goat"} else (64, 32)
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.is_animated or image.size != size:
            return None, "unverified livestock dimensions"
        source = image.convert("RGBA")
    alpha = source.getchannel("A")
    if not digest(alpha.tobytes()).startswith(expected):
        return None, "unverified livestock mask"

    master = _finish(source, rig, overlay, swatches)
    outputs = {}
    for tier in (16, 32, 64):
        dims = source.width*tier//16, source.height*tier//16
        art = master if tier == 64 else master.resize(dims, Image.Resampling.BOX)
        if art.getchannel("A").tobytes() != alpha.resize(dims, Image.Resampling.NEAREST).tobytes():
            raise ValueError(f"Lost {name} mask registration at {tier}x")
        outputs[tier] = png(art)
    return outputs, "fitted livestock"
