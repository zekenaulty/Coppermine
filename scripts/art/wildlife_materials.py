"""Apply Workshop fur, feather and wet-skin detail to the 1.21.1 wildlife rigs."""
from io import BytesIO

import numpy as np
from PIL import Image

from .livestock_materials import _brush, _relief
from .texture_sheets import digest, png


# SHA-256 prefixes over decoded RGBA, rather than alpha alone. The four bee
# states and every panda expression would otherwise be interchangeable.
_SKINS = {
    "axolotl": {
        "axolotl_blue": "3e1a053a07d39c10", "axolotl_cyan": "13ec03ec1b7c1a3b",
        "axolotl_gold": "12bf9b77f5270dce", "axolotl_lucy": "927959645fcf7180",
        "axolotl_wild": "b6d05114a30a2834",
    },
    "bee": {
        "bee": "efc9b9281faf1c2c", "bee_angry": "d99bed0a77a69ba3",
        "bee_angry_nectar": "e4a5e307ebb088d1", "bee_nectar": "a95be4a00e363455",
    },
    "fox": {
        "fox": "8e710b4dea5f3519", "fox_sleep": "df77fc9a95fa88b5",
        "snow_fox": "aa89090925b1bb2c", "snow_fox_sleep": "5b2860e5cb31e774",
    },
    "frog": {
        "cold_frog": "c2ebcfa2b5471e49", "temperate_frog": "2d40b6eee4995ad3", "warm_frog": "81a0d19262623c89",
    },
    "panda": {
        "aggressive_panda": "41cd1573a4b82bc0", "brown_panda": "038ff320f1b13bfe",
        "lazy_panda": "e0a4f376be880c08", "panda": "aa937dfc876b2e62", "playful_panda": "7d98623120ffa556",
        "weak_panda": "79af766df7cec0d5", "worried_panda": "abdc86b4f8cf3858",
    },
    "parrot": {
        "parrot_blue": "ed6c2c0eca009864", "parrot_green": "fda3a4b32c4b2d16", "parrot_grey": "9acb84dc3f44daf6",
        "parrot_red_blue": "3cc8c375f2c48110", "parrot_yellow_blue": "acf0a43e1eb2102b",
    },
}
SUPPORTED = frozenset(("minecraft", f"entity/{rig}/{name}") for rig, skins in _SKINS.items() for name in skins)
_SIZE = {"axolotl": (64, 64), "bee": (64, 64), "fox": (48, 32),
         "frog": (48, 48), "panda": (64, 64), "parrot": (32, 32)}

# (U, V, width, height, depth, surface) from each *Model.createBodyLayer.
# Reused mirrored boxes appear once. Leave eyes, beaks, antennae, tongue,
# stinger and fine leg silhouettes alone if they have no material assignment.
_BOXES = {
    "axolotl": [
        (0, 1, 8, 5, 5, "skin"), (0, 11, 8, 4, 10, "skin"),
        (2, 17, 0, 5, 9, "fin"), (2, 19, 0, 5, 12, "fin"),
        (3, 37, 8, 3, 0, "gill"), (0, 40, 3, 7, 0, "gill"), (11, 40, 3, 7, 0, "gill"),
    ],
    "bee": [(0, 0, 7, 7, 10, "down"), (0, 18, 9, 0, 6, "wing")],
    "fox": [
        (1, 5, 8, 6, 6, "coat"), (24, 15, 6, 11, 6, "coat"), (30, 0, 4, 9, 5, "mane"),
        (4, 24, 2, 6, 2, "coat"), (13, 24, 2, 6, 2, "coat"),
    ],
    "frog": [
        (3, 1, 7, 3, 9, "mottle"), (23, 22, 7, 0, 9, "skin"),
        (0, 13, 7, 3, 9, "mottle"), (23, 13, 7, 0, 9, "skin"), (26, 5, 7, 2, 3, "skin"),
        (0, 32, 2, 3, 3, "mottle"), (0, 38, 2, 3, 3, "mottle"),
        (0, 25, 3, 3, 4, "mottle"), (14, 25, 3, 3, 4, "mottle"),
        (18, 40, 8, 0, 8, "skin"), (2, 40, 8, 0, 8, "skin"),
        (18, 32, 8, 0, 8, "skin"), (2, 32, 8, 0, 8, "skin"),
    ],
    "panda": [
        (0, 6, 13, 10, 9, "coat"), (52, 25, 5, 4, 1, "coat"),
        (0, 25, 19, 26, 13, "coat"), (40, 0, 6, 9, 6, "coat"),
    ],
    "parrot": [
        (2, 8, 3, 6, 3, "feathers"), (22, 1, 3, 4, 1, "plume"),
        (19, 8, 1, 5, 3, "plume"), (2, 18, 0, 5, 4, "plume"),
    ],
}


def _faces(rig):
    for u, v, w, h, d, role in _BOXES[rig]:
        if w and d:
            yield u+d, v, w, d, role
            yield u+d+w, v, w, d, role
        for side in (d, w, d, w):
            if side and h:
                yield u, v+d, side, h, role
            u += side


# Exact nectar changes measured against both plain and angry bee sheets.
# Protect these positions on the dry versions too, so changing the nectar
# state never introduces unrelated changes in fur or wing detail.
_POLLEN = {
    0: (12, 14, 19, 21), 1: (10, 13, 22), 2: (15,), 3: (11, 19), 4: (15,), 5: (12, 21), 7: (13,),
    10: (1, 27, 31), 11: (5, 22, 25, 28, 29, 30, 33), 12: (3, 12, 28, 29, 30),
    13: (3, 19, 23, 26, 29, 30, 31), 14: (0, 5, 14, 21, 28, 33), 15: (2, 7, 25, 30, 31), 16: (13,),
}


def _protect(delta, rig):
    # Native row/column ranges include the sides of the muzzle and the
    # axolotl pupils that straddle two model faces.
    if rig == "bee":
        delta[12*4:16*4, 9*4:18*4] = 0
        for y, columns in _POLLEN.items():
            for x in columns:
                delta[4*y:4*y+4, 4*x:4*x+4] = 0
    elif rig == "fox":
        delta[12*4:16*4, 6*4:16*4] = 0
    elif rig == "panda":
        delta[15*4:25*4, 9*4:22*4] = 0
    elif rig == "axolotl":
        delta[8*4:9*4, 4*4:14*4] = 0


# The same Workshop leather and cloth brushes used by livestock. Only the
# luminance of the teal enamel drives wet highlights and translucent fins.
_MATERIAL = {"coat": 5, "mane": 5, "feathers": 7, "plume": 7, "down": 7,
             "wing": 6, "skin": 6, "mottle": 6, "gill": 6, "fin": 6}


def _surface(role, u, v, w, h, brush):
    if role in {"coat", "mane", "feathers"}:
        return _relief(role, w, h, u, v, brush)
    y, x = (np.indices((h*4, w*4)) + .5) / 4
    grain = brush[(4*(v+y)).astype(int) % 112, (4*(u+x)).astype(int) % 112]
    if role == "down":
        # Short curls leave the bee's alternating bands intact.
        return .72*_relief("wool", w, h, u, v, brush) + 4*grain
    if role == "plume":
        # Align barbs with the shaft of each long flight feather.
        shaft = (x + .10*grain) % 1.5 - .75
        light = np.cos(2*np.pi*(y*.85 - abs(shaft)*.6))
        return 7*grain + 11*light - 17*(abs(shaft) < .14) + 6 - 12*y/h
    if role in {"fin", "wing", "gill"}:
        # The original cutout controls the outline and holes in each vane.
        bands = (x + .42*y + .13*grain) % 2
        return 7*grain + np.where(bands < .32, 17, np.where(bands < .64, -13, 0))
    # Soft glaze with a broken highlight along the upper edge of each curve.
    tone = 8*grain + 13*np.exp(-((y/h-.22)*8)**2) - 6*y/h
    if role == "mottle":
        dx = (x + .7*np.floor(y/2) + .2*grain) % 2.4 - 1.2
        dy = (y + .18*grain) % 2 - 1
        radius = np.hypot(dx, dy)
        tone += np.where(radius < .37, -19, np.where((radius < .58) & (dy < 0), 10, 0))
    return tone


def _finish(source, rig, swatches):
    guide = source.resize((source.width*4, source.height*4), Image.Resampling.NEAREST)
    rgb = np.asarray(guide.convert("RGB"), dtype=float)
    delta = np.zeros(rgb.shape[:2])
    brushes = {}
    for u, v, w, h, role in _faces(rig):
        index = _MATERIAL[role]
        if index not in brushes:
            brushes[index] = _brush(swatches[index])
        delta[4*v:4*(v+h), 4*u:4*(u+w)] = _surface(role, u, v, w, h, brushes[index])
    _protect(delta, rig)
    # Move toward white or black along the source hue, including saturated
    # feathers. Keep dark coats out of the chalky end of the highlight range.
    amount = np.clip(delta / 145, -.19, .14)[..., None]
    light = np.minimum(1., rgb.max(axis=2, keepdims=True)/70)
    paint = rgb + np.where(amount > 0, (255-rgb)*amount*light, rgb*amount)
    paint[np.asarray(guide.getchannel("A")) == 0] = 0
    master = Image.fromarray(paint.round().astype(np.uint8))
    master.putalpha(guide.getchannel("A"))
    return master


def render(row, data, meta, swatches):
    """Only register static variants with known dimensions and state cues."""
    name = row["Texture"]
    if (row["Namespace"], name) not in SUPPORTED or meta is not None or row.get("Animated", "False") != "False":
        return None, "unsupported wildlife layer"
    _, rig, skin = name.split("/")
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.is_animated or image.size != _SIZE[rig]:
            return None, "changed wildlife layout"
        source = image.convert("RGBA")
    if not digest(source.tobytes()).startswith(_SKINS[rig][skin]):
        return None, "changed wildlife markings or mask"
    master = _finish(source, rig, swatches)
    alpha = source.getchannel("A")
    outputs = {}
    for tier in (16, 32, 64):
        size = source.width*tier//16, source.height*tier//16
        art = master if tier == 64 else master.resize(size, Image.Resampling.BOX)
        if art.getchannel("A").tobytes() != alpha.resize(size, Image.Resampling.NEAREST).tobytes():
            raise ValueError(f"Lost {name} mask registration at {tier}x")
        outputs[tier] = png(art)
    return outputs, "fitted wildlife"
