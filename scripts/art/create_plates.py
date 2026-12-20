"""Workshop liveries for Create 6.0.10's hats and minecart coupling partials."""
from io import BytesIO

import numpy as np
from PIL import Image

from .texture_sheets import digest, png
from .wheel_materials import _grain


# Decoded RGBA. The visor is a cutout skin on train_hat, not a second mesh.
_SKINS = {
    "train_hat": "3200fc9dc9487453a8d483d3d30b03343fb28a3bfe638766a0e45a904261468a",
    "logistics_hat": "100a8e74c161e628fb40ec22e37c5ffe66659145c687f69200db9bacd2f9d8d4",
    "coupling": "5c566330e36777b8f313c31edd3111f43b1bd5752b6259c1e3d838f27109e538",
}
SUPPORTED = frozenset(("create", "entity/" + name) for name in _SKINS)

# Unique islands in models/entity/train_hat.json. Turn a face clockwise to
# work on it upright. East reuses west with reversed UVs, the two tilted brim
# planes share one face, and the inside crown reads the outside in reverse.
# (name, u, v, width, height, clockwise quarter turns)
_HAT = (
    ("brim", 0, 0, 9, 2, 2), ("front", 0, 2, 9, 3, 2), ("crown", 0, 5, 9, 9, 2),
    ("side", 9, 4, 3, 9, 1), ("back", 12, 4, 3, 9, 1),
    ("tab", 2, 14, 5, 2, 0), ("band", 7, 14, 9, 2, 0),
)
# models/entity/minecart_coupling/{ring,attachment,connector}. The mount
# borrows individual columns of its 5-square plate for the prongs and post.
_COUPLING = (
    ("eye", 0, 0, 5, 5, 0), ("rim", 5, 0, 5, 2, 0),
    ("mount", 0, 5, 5, 5, 0), ("drawbar", 5, 2, 1, 2, 0),
)


def _hat(part, guide, logistics, swatches):
    h, w = (dim//4 for dim in guide.shape[:2])
    y, x = (np.indices(guide.shape[:2]) + .5)/4
    r, g, b = guide.transpose(2, 0, 1)
    # Keep the identifying claret/ivory pinstripes, emerald visor stripe,
    # dark leather and metal keeper in their own original material regions.
    canvas = _grain(swatches, 7, w, h, (0, 0, 0))
    leather = _grain(swatches, 5, w, h, (42, 48, 56))
    light = (r+g+b)/3
    cloth = np.array([221, 218, 209]) + canvas + .66*(light-203)[..., None]
    if logistics:
        green = _grain(swatches, 6, w, h, (24, 137, 79))
        color = green + (.8*(g-124))[..., None]
        fabric = np.where((g-r > 25)[..., None], color, cloth)
    else:
        red = np.array([154, 48, 57]) + canvas + (r-145)[..., None]*[.8, .26, .2]
        fabric = np.where((r-g > 35)[..., None], red, cloth)
    dark = (light < 95) & (np.ptp(guide, axis=2) < 30)
    paint = np.where(dark[..., None], leather + .62*(light-50)[..., None], fabric)
    gold = _grain(swatches, 1, w, h, (224, 158, 60))

    if part == "brim":
        # A single curved line of saddle stitching on both sides of the bill.
        edge = y - .055*(x - 4.5)**2
        paint[edge < .24] *= .59
        stitches = (abs(edge-.44) < .15) & ((x % .75) < .46)
        paint[stitches] += (46, 44, 31) if logistics else (66, 49, 28)
    elif part == "crown":
        seam = np.minimum.reduce((x, w-x, y, h-y))
        paint[seam < .26] *= .66
        paint[(seam > .26) & (seam < .55)] += 16
        paint[(abs(x-y) < .15) | (abs(w-x-y) < .15)] *= .89
    elif part in ("band", "tab"):
        # Brass buttons on the side straps and a winged central badge.
        u = x - (4.5 if part == "band" else 1)
        v = y - 1
        radius = np.hypot(u, v)
        paint = leather + (9-13*y)[..., None]
        paint[abs(v) > .65] *= .59
        if part == "band":
            wing = (abs(v+.23) < .32) & (abs(u) < 1.83) & (abs(u) + v < 1.57)
            paint[wing] = gold[wing] + 18
        paint[radius < 1] *= .43
        paint[radius < .84] = gold[radius < .84]
        paint[radius < .51] *= .59
        paint[radius < .34] = (253, 211, 110)
        paint[(radius < .8) & (v < -.34)] += 32
    else:
        # Binding follows the length of the band even on quarter-turned UVs.
        paint[(y < .25) | (y > h-.25)] *= .76
        paint[(y > .25) & (y < .51)] += 10
        if part == "back" and not logistics:
            # The little metal adjuster is on the back, below the dark slot.
            keeper = (r-b > 45) & (g-b > 36)
            paint[keeper] = gold[keeper] + (235-r[keeper])[:, None]*.23
            paint[keeper & (abs(x-4.5) < .35)] += 26
    return paint


def _coupling(part, guide, swatches):
    h, w = (dim//4 for dim in guide.shape[:2])
    y, x = (np.indices(guide.shape[:2]) + .5)/4
    iron = _grain(swatches, 3, w, h, (77, 85, 94))
    steel = _grain(swatches, 2, w, h, (131, 142, 151))
    if part == "eye":
        # Radial turn marks and a recessed dark pivot on the shared top/bottom.
        radius = np.hypot(x-2.5, y-2.5)
        plate = steel + np.where(x+y < 5, 19, -14)[..., None]
        plate[radius > 2.33] *= .64
        plate[abs(radius-1.62) < .14] *= .62
        plate[radius < 1.15] = iron[radius < 1.15]*.56
        brass = _grain(swatches, 1, w, h, (194, 135, 57))
        washer = (radius > .65) & (radius < .98)
        plate[washer] = brass[washer]
        return plate
    if part == "rim":
        # One mirrored 5x2 profile on all four rim faces.
        plate = (steel + steel[:, ::-1]) / 2
        plate += (26 - y*34)[..., None]
        plate[(y < .24) | (y > 1.76)] *= .67
        return plate
    if part == "drawbar":
        # One texel wide stretched over 16 model units. Keep every row
        # constant along U. The top/bottom also sample the first/last half.
        return steel.mean(axis=1, keepdims=True) + (24 - y*38)[..., None]
    # The attachment also samples the left two columns as long narrow faces.
    # Restrict bevels to individual columns so those faces read as rails.
    ribs = np.where(((x % 2) < 1)[..., None], iron, steel*.83)
    ribs += np.where(x % 1 < .25, 13, np.where(x % 1 > .75, -18, 0))[..., None]
    return ribs


def render(row, data, meta, swatches):
    name = row["Texture"]
    if (row["Namespace"], name) not in SUPPORTED or meta is not None or row.get("Animated", "False") != "False":
        return None, "unsupported Create plate"
    skin = name.rsplit("/", 1)[1]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.is_animated or image.size != (16, 16):
            return None, "changed Create plate layout"
        source = image.convert("RGBA")
    if digest(source.tobytes()) != _SKINS[skin]:
        return None, "changed Create plate markings or mask"

    guide = np.asarray(source.resize((64, 64), Image.Resampling.NEAREST))
    master = guide[..., :3].copy()
    islands = _COUPLING if skin == "coupling" else _HAT
    for part, u, v, w, h, turns in islands:
        cell = master[4*v:4*(v+h), 4*u:4*(u+w)]
        visible = guide[4*v:4*(v+h), 4*u:4*(u+w), 3] == 255
        if not visible.any():
            continue
        face = np.rot90(cell, -turns).astype(float)
        paint = (_coupling(part, face, swatches) if skin == "coupling"
                 else _hat(part, face, skin == "logistics_hat", swatches))
        cell[visible] = np.rot90(paint, turns)[visible].round().clip(0, 255).astype(np.uint8)
    # Only write inside measured UVs. The visor's stray green palette at
    # (10..13, 0) and transparent RGB stay exactly as supplied.
    outputs = {}
    rgb = Image.fromarray(master)
    for tier in (16, 32, 64):
        art = rgb.resize((tier, tier), Image.Resampling.BOX)
        if tier == 16 and skin == "train_hat":
            # Preserve a brass glint when the entire button becomes 2x2.
            # A plain average blends its gold rim into the leather surround.
            for x, width in ((2, 2), (10, 3)):
                area = (x, 14, x+width, 16)
                block = master[56:64, x*4:(x+width)*4].reshape(2, 4, width, 4, 3)
                glints = Image.fromarray(block.max(axis=(1, 3)))
                art.paste(Image.blend(art.crop(area), glints, .55), area)
        art.putalpha(source.getchannel("A").resize(art.size, Image.Resampling.NEAREST))
        outputs[tier] = png(art)
    return outputs, "fitted Create plates"
