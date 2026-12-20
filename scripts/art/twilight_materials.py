"""Face-fitted Workshop finishes for the 1.21.1 End, Wither and Warden rigs."""
from io import BytesIO

import numpy as np
from PIL import Image

from .livestock_materials import _brush
from .texture_sheets import digest, png


# Decoded RGBA fingerprints lock the markings as well as the silhouette.
_SKINS = {
    "enderdragon/dragon": ("dragon", (256, 256), "0cc487bc13d45a5e"),
    "enderman/enderman": ("enderman", (64, 32), "9e7dff86f34e465e"),
    "endermite": ("endermite", (64, 32), "de64b074733775ce"),
    "phantom": ("phantom", (64, 64), "b5bf63029dc47e49"),
    "wither/wither": ("wither", (64, 64), "33e4eb84c331b224"),
    "wither/wither_invulnerable": ("wither", (64, 64), "df23c90e17c2070b"),
    "end_crystal/end_crystal": ("crystal", (128, 64), "1a32772db1c79033"),
    "warden/warden": ("warden", (128, 128), "1f8a2fb340812428"),
}
SUPPORTED = frozenset(("minecraft", "entity/" + name) for name in _SKINS)

# texOffs, addBox dimensions and finish from the mapped client model layers,
# including EnderDragonRenderer.DragonModel and EndCrystalRenderer. Repeated
# or mirrored bones which use the same UVs are registered once.
_BOXES = {
    "dragon": [
        (176, 44, 12, 5, 16, "muzzle"), (112, 30, 16, 16, 16, "head"),
        (0, 0, 2, 4, 6, "ridges"), (112, 0, 2, 2, 4, "ridges"),
        (176, 65, 12, 4, 16, "muzzle"), (192, 104, 10, 10, 10, "hide"),
        (48, 0, 2, 4, 6, "ridges"), (0, 0, 24, 24, 64, "hide"), (220, 53, 2, 6, 12, "ridges"),
        (112, 88, 56, 8, 8, "bone"), (-56, 88, 56, 0, 56, "sail"),
        (112, 136, 56, 4, 4, "bone"), (-56, 144, 56, 0, 56, "tip"),
        (112, 104, 8, 24, 8, "hide"), (226, 138, 6, 24, 6, "hide"), (144, 104, 8, 4, 16, "claw"),
        (0, 0, 16, 32, 16, "hide"), (196, 0, 12, 32, 12, "hide"), (112, 0, 18, 6, 24, "claw"),
    ],
    "enderman": [
        (0, 16, 8, 8, 8, "hood"), (0, 0, 8, 8, 8, "veil"), (32, 16, 8, 12, 4, "veil"),
        (56, 0, 2, 30, 2, "limb"),
    ],
    "endermite": [
        (0, 0, 4, 3, 2, "mite"), (0, 5, 6, 4, 5, "mite"), (0, 14, 3, 3, 1, "mite"),
        (0, 18, 1, 2, 1, "mite"),
    ],
    "phantom": [
        (0, 8, 5, 3, 9, "skin"), (3, 20, 3, 2, 6, "spine"), (4, 29, 1, 1, 6, "spine"),
        (23, 12, 6, 2, 9, "wing"), (16, 24, 13, 1, 9, "wing"), (0, 0, 7, 3, 5, "skin"),
    ],
    "wither": [
        (0, 16, 20, 3, 3, "bone"), (0, 22, 3, 10, 3, "spine"), (24, 22, 11, 2, 2, "bone"),
        (12, 22, 3, 6, 3, "spine"), (0, 0, 8, 8, 8, "skull"), (32, 0, 6, 6, 6, "skull"),
    ],
    "crystal": [
        (0, 0, 8, 8, 8, "glass"), (32, 0, 8, 8, 8, "core"), (0, 16, 12, 4, 12, "pedestal"),
    ],
    "warden": [
        (0, 0, 18, 21, 11, "sculk"), (90, 11, 9, 21, 0, "rib"), (0, 32, 16, 16, 10, "sculk"),
        (52, 32, 16, 16, 0, "tendril"), (58, 0, 16, 16, 0, "tendril"),
        (44, 50, 8, 28, 8, "sculk"), (0, 58, 8, 28, 8, "sculk"),
        (76, 48, 6, 13, 6, "sculk"), (76, 76, 6, 13, 6, "sculk"),
    ],
}


def _faces(rig):
    for u, v, w, h, d, role in _BOXES[rig]:
        if rig == "crystal":  # 128x64 skin on a 64x32 layer
            u, v, w, h, d = 2*u, 2*v, 2*w, 2*h, 2*d
        if w and d:
            yield u+d, v, w, d, role, "up"
            yield u+d+w, v, w, d, role, "down"
        for span, side in zip((d, w, d, w), ("west", "north", "east", "south")):
            if h and span:
                yield u, v+d, span, h, role, side
            u += span


def _reserved(rig, rgba):
    """Protect the underpainting of live emission, face marks and crystal runes."""
    r, g, b, alpha = rgba.transpose(2, 0, 1)
    mask = alpha == 0
    if rig == "dragon":
        mask |= r != b  # All 86 eye, nostril and inner mouth accents.
    elif rig == "enderman":
        mask |= r == 255
    elif rig == "endermite":
        mask |= r > b
    elif rig == "phantom":
        mask |= g > np.maximum(r, b)
    elif rig == "wither":
        # Both heads and both flashing states share facial UVs with the
        # projectile renderer. Keep the sockets, teeth and smiles unaltered.
        mask[11:16, 8:16] = True
        mask[7:12, 38:44] = True
    elif rig == "crystal":
        mask[:32, 64:] |= g[:32, 64:] < 40
    elif rig == "warden":
        # Heart, bioluminescent insets and both pulsating spot passes. The
        # tendrils use a separate emissive draw of the body itself (below).
        for x, y, right, bottom in (
            (0, 89, 32, 94), (11, 48, 25, 66), (44, 82, 76, 86), (60, 50, 68, 58),
            (78, 56, 92, 67), (78, 84, 92, 95), (16, 18, 23, 27),
        ):
            mask[y:bottom, x:right] = True
        for x, y in (
            (8, 14), (37, 15), (30, 19), (3, 23), (38, 27), (7, 28), (17, 45), (30, 45),
            (39, 48), (2, 49), (30, 51), (50, 51), (7, 54), (1, 55), (35, 55), (56, 55),
            (25, 57), (98, 57), (9, 59), (93, 61), (2, 69), (71, 75), (58, 78), (46, 79),
            (4, 80), (44, 81), (54, 81), (60, 81), (30, 83), (9, 84), (5, 85), (14, 86),
            (19, 86), (10, 87), (4, 88), (24, 88), (94, 90),
        ):
            mask[y, x] = True
    return mask


def _surface(role, side, w, h, brushes):
    # One local field per face keeps a corrugation off the neighboring island.
    iy, ix = np.indices((4*h, 4*w))
    y, x = (iy+.5)/4, (ix+.5)/4
    edge = np.minimum.reduce((x, w-x, y, h-y))
    steel, iron, leather, patina, slate = brushes

    def grain(brush):
        return brush[iy % brush.shape[0], ix % brush.shape[1]]

    def glint(distance, radius=.32):
        return np.exp(-(distance/radius)**2)

    bevel = 12*glint(edge-.56) - 9*(edge < .26)
    if role in ("head", "muzzle", "hide", "mite"):
        # Overlapping scalloped chitin, smaller on the mite and muzzle.
        pitch = {"mite": 1.7, "muzzle": 2.6}.get(role, 3.7)
        span = pitch*.68
        row = np.floor(y/span)
        offset = (x/pitch + .5*(row % 2)) % 1 - .5
        lip = y % span - span*(.8 - 1.65*offset**2)
        relief = 6*grain(iron) + 15*glint(lip+.18) - 13*glint(lip-.22) + .48*bevel
        return relief, (.85, .68, 1.45)
    if role in ("sail", "tip"):
        # Each membrane fans out from the spar on the opposite side of its
        # UV box. The tip's pivot is at bottom right, the root's at bottom left.
        run = x if role == "sail" else w-x
        fan = np.arctan2(h-y, run)
        folds = np.cos(22*fan + .09*grain(leather))
        return 4*grain(leather) + 6*folds + 6*folds**6, (.75, .66, 1.25)
    if role in ("limb", "hood", "veil"):
        seam = x - .2*np.sin(y*.68) - .05*grain(slate)
        stripe = glint(seam % 2 - .5) * (.65+.35*np.cos(y*.72))
        return 4*grain(slate) + 12*stripe - 2 + .38*bevel, (.85, .62, 1.55)
    if role in ("wing", "skin"):
        # The left and right phantom wings both sample the same folded vanes.
        quill = ((x + (.34 if side == "up" else -.34)*y) % 2.6) - 1.3
        return 8*grain(leather) + 19*glint(quill) - 12*glint(quill-.5) + .56*bevel, (.8, 1, 1.22)
    if role in ("glass", "core"):
        # Double rotating cage, then the rune-bearing core.
        cut = np.minimum(abs(x-y), abs(w-x-y))
        facet = 20*glint(cut, .64) - 14*glint(cut-1.1, .6)
        return 7*grain(steel) + facet + 1.55*bevel, (.8, 1.35, .75)
    if role == "pedestal":
        return 12*grain(slate) + 1.45*bevel, (.88, .98, 1.14)
    if role == "sculk":
        # Sinuous upgrowths below the shoulder plates and between sculk flecks.
        oxidized = grain(patina)
        veins = (x + .53*np.sin(y*.69+x*.36) + .18*oxidized) % 3.6
        growth = glint(veins-.85) * (.55+.45*np.cos(y*.55+x))
        return 4*oxidized + 13*growth + .4*bevel, (.36, 1.06, 1.31)
    # Bone, claws and the two Wither states. Use the same relief when
    # switching states so the invulnerability flash doesn't swim.
    axis = y if w > h else x
    ridge = glint(axis-.29*min(h, w), .46)
    return 7*grain(steel) + 4*grain(iron) + 13*ridge + bevel - 4, (.91, .99, 1.13)


def _finish(source, rig, swatches):
    brushes = [_brush(swatches[i]) for i in (2, 3, 5, 6, 8)]
    keep = _reserved(rig, np.asarray(source))
    art = np.array(source.convert("RGB").resize((source.width*4, source.height*4), Image.Resampling.NEAREST))
    for u, v, w, h, role, side in _faces(rig):
        locked = keep[v:v+h, u:u+w]
        if role == "tendril" or locked.all():
            continue
        delta, tint = _surface(role, side, w, h, brushes)
        delta[locked.repeat(4, axis=0).repeat(4, axis=1)] = 0
        face = art[4*v:4*(v+h), 4*u:4*(u+w)]
        face[:] = np.clip(face + delta[..., None]*tint, 0, 255).round().astype(np.uint8)
    return Image.fromarray(art)


def render(row, data, meta, swatches):
    name = row["Texture"]
    if (row["Namespace"], name) not in SUPPORTED or meta is not None or row.get("Animated", "False") != "False":
        return None, "unsupported twilight layer"
    rig, size, signature = _SKINS[name.removeprefix("entity/")]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.is_animated or image.size != size:
            return None, "changed twilight layout"
        source = image.convert("RGBA")
    if not digest(source.tobytes()).startswith(signature):
        return None, "changed twilight markings or mask"
    master = _finish(source, rig, swatches)
    outputs = {}
    for tier in (16, 32, 64):
        size = source.width*tier//16, source.height*tier//16
        art = master.resize(size, Image.Resampling.BOX)
        art.putalpha(source.getchannel("A").resize(size, Image.Resampling.NEAREST))
        outputs[tier] = png(art)
    return outputs, "fitted twilight"
