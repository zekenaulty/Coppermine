"""Register Workshop clay glaze and brass brackets on decorated pots."""
from io import BytesIO

import numpy as np
from PIL import Image

from .furniture_materials import _coords, _grain, _patch, _shade
from .texture_sheets import digest, png


# The motifs share a silhouette. Check SHA-256 of the full decoded RGBA to
# distinguish the reviewed 1.21.1 sherds and guard the pigment selections.
_FOLDER = "entity/decorated_pot/"
_PATTERNS = {
    "angler": "2b09ed1ab2ebc07a", "archer": "669ad74175183edc", "arms_up": "895010bec3be8634",
    "blade": "c22c9052c26abae9", "brewer": "35614f811f4107ca", "burn": "1e6ac398891cbefb",
    "danger": "9c9744370799c76f", "explorer": "b917164b60274e8c", "flow": "60e8fd37b262b8c1",
    "friend": "c478cb517fda3688", "guster": "48b5b457355860d6", "heart": "d8deb4bae87ac63a",
    "heartbreak": "1bb9e92635758061", "howl": "38b4ba8fc9381372", "miner": "f09fdee975fa61e3",
    "mourner": "40b74e2f90012ed9", "plenty": "ab10bd44adf92e49", "prize": "ee368634379b28b7",
    "scrape": "92e68f5951bbd80c", "sheaf": "e3df26d56ed5f4e8", "shelter": "bcb7da01c33adc56",
    "skull": "f24c682dd1f8a1ae", "snort": "dd0194191768dfbc",
}
_LAYOUT = {
    **{("minecraft", _FOLDER + name + "_pottery_pattern"): ((16, 16), signature)
       for name, signature in _PATTERNS.items()},
    ("minecraft", _FOLDER + "decorated_pot_side"): ((16, 16), "49f70046d0aea3cb"),
    ("minecraft", _FOLDER + "decorated_pot_base"): ((32, 32), "fd0911bb317a7f80"),
    ("lootr", _FOLDER + "loot_pottery_pattern"): ((16, 16), "78983d385f8ec573"),
    ("lootr", "entity/loot_pot"): ((32, 32), "44e247e243773ec4"),
    ("lootr", "entity/loot_pot_open"): ((64, 32), "15bff3cfa5e89113"),
}
SUPPORTED = frozenset(_LAYOUT)


def _side(canvas, swatches):
    # DecoratedPotRenderer.createSidesLayer uses the north face at (1,0)
    # for each independently chosen side. Keep its full perimeter original.
    face = _patch(canvas, 1, 0, 14, 16)
    original = face.copy()
    x, y = _coords(face)
    dx, dy = np.minimum(x, 14-x), np.minimum(y, 16-y)
    # Three dark slip colors carry every sherd design. Relief sits just
    # outside the original glyph, never painting over a narrow stroke.
    mark = original[..., 0] < 100
    rim = np.roll(mark, 1, axis=0).astype(float) - np.roll(mark, -1, axis=0)
    glaze = _grain(face, swatches[0], .58) + 6*np.cos((x-4)*.7) + 15*rim
    _shade(face, glaze)
    # Paired corner brackets turn inward along the two old clay bands.
    rail = (dy >= 1.25) & (dy < 1.75) & (dx < 4.5)
    bend = (dx >= 1.25) & (dx < 1.75) & (dy < 2.75)
    brass = (rail | bend) & (dx >= 1.25) & (dy >= 1.25)
    grain = _grain(face, swatches[1], .8)
    face[brass] = (210, 146, 68) + grain[brass, None]
    face[brass & (y % 1 < .5)] += (23, 26, 22)
    pin = np.hypot(dx-1.5, dy-1.5)
    face[pin < .48] = (114, 69, 41)
    face[pin < .3] = (255, 212, 126)
    # The darkest glaze stays lighter than all of the motif pigments.
    face[..., 0] = np.maximum(101, face[..., 0])
    protected = mark | (dx < 1) | (dy < 1)
    face[protected] = original[protected]


def _base(canvas, swatches, opened):
    # createBaseLayer neck boxes at (0,0) and (0,5) share cap texels.
    # LootrDecoratedPotRenderer.createBodyLayer has an identical neck.
    neck = _patch(canvas, 0, 0, 32, 12)
    original = neck.copy()
    red, green, _ = original.transpose(2, 0, 1)
    clay = (red >= 100) & (red < 160) & (red-green > 30)
    _shade(neck, _grain(neck, swatches[0], .55))
    band = _patch(neck, 0, 9, 32, 1)
    x, y = _coords(band)
    line = (y >= .25) & (y < .75)
    band[line] = (195, 125, 60) + _grain(band, swatches[1], .75)[line, None]
    band[line & (x % 8 < .5)] += (45, 52, 50)
    neck[~clay] = original[~clay]  # mouth and Lootr gold / silver hardware

    # The 14x14 horizontal faces start at U=0 and U=14. Lootr's open
    # 64x32 sherds overlap in UV space on a copy shifted right by 14.
    # Shade each plane once. Leave the narrow broken edges at V=27 alone.
    for u in ((14, 28) if opened else (0, 14)):
        plane = _patch(canvas, u, 13, 14, 14)
        x, y = _coords(plane)
        radius = np.hypot(x-7, y-7)
        glaze = _grain(plane, swatches[0], .55) + 4*np.cos(3.8*radius)
        glaze[abs(radius-5.5) < .18] += 13
        glaze[abs(radius-5.8) < .13] -= 9
        glaze[np.minimum.reduce((x, y, 14-x, 14-y)) < 1] = 0
        _shade(plane, glaze)


def render(row, data, meta, swatches):
    """Return the three source-relative resolutions for a verified pot atlas."""
    key = row["Namespace"], row["Texture"]
    if key not in SUPPORTED or meta is not None or row.get("Animated", "False") != "False":
        return None, "unreviewed pottery layer"
    size, signature = _LAYOUT[key]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.size != size or image.is_animated:
            return None, "changed pottery layout"
        source = image.convert("RGBA")
    if not digest(source.tobytes()).startswith(signature):
        return None, "changed pottery pigments or mask"

    w, h = size
    guide = source.resize((w*4, h*4), Image.Resampling.NEAREST)
    canvas = np.array(guide.convert("RGB"), dtype=float)
    if size == (16, 16):
        _side(canvas, swatches)
    else:
        _base(canvas, swatches, opened=key[1] == "entity/loot_pot_open")
    canvas[np.asarray(guide.getchannel("A")) == 0] = 0
    master = Image.fromarray(np.clip(canvas, 0, 255).round().astype(np.uint8))
    master.putalpha(guide.getchannel("A"))
    outputs = {}
    for tier in (16, 32, 64):
        target = w*tier//16, h*tier//16
        art = master if tier == 64 else master.resize(target, Image.Resampling.BOX)
        if art.getchannel("A").tobytes() != source.getchannel("A").resize(target, Image.Resampling.NEAREST).tobytes():
            raise ValueError(f"Lost {key} mask registration at {tier}x")
        outputs[tier] = png(art)
    return outputs, "fitted pottery"
