"""Workshop metal, fur and cloth for the reviewed 1.21.1 wearable and mob atlases."""
from io import BytesIO

import numpy as np
from PIL import Image

from .livestock_materials import _brush, _relief
from .texture_sheets import digest, png


# Decoded 8-bit alpha fingerprints. Crackiness layers are technical masks
# rendered over iron_golem and wolf_armor and deliberately stay inherited.
_CATALOG = {}


def _add(folder, rig, finish, mask, variants, ns="minecraft"):
    for variant in variants.split():
        _CATALOG[ns, folder + "/" + variant] = rig, finish, mask


_add("entity/cat", "cat", "coat", "845f6799c74c",
     "all_black british_shorthair calico jellie ragdoll tabby white")
_add("entity/cat", "cat", "coat", "af9b083f3881", "ocelot red siamese")
_add("entity/cat", "cat", "coat", "fa2f8f47908d", "black")
_add("entity/cat", "cat", "coat", "9c57134fe1a2", "persian")
_add("entity/cat", "cat", "collar", "ef9364b5e636", "cat_collar")
for _color in ("", "_ashen", "_black", "_chestnut", "_rusty", "_snowy", "_spotted", "_striped", "_woods"):
    _add("entity/wolf", "wolf", "coat", "ff98d2b9f711" if _color == "_snowy" else "e892b4248139",
         " ".join("wolf" + _color + status for status in ("", "_angry", "_tame")))
_add("entity/wolf", "wolf", "collar", "78cf10c1ac0a", "wolf_collar")
_add("entity/wolf", "wolf", "scute", "425fe41bac9e", "wolf_armor")
_add("entity/wolf", "wolf", "scute_dye", "b099c0fc3e5a", "wolf_armor_overlay")
_add("entity/iron_golem", "golem", "iron", "921b6f807408", "iron_golem")
_add("entity/zombie", "zombie", "hide", "3412698e5b4e", "zombie husk")
_add("entity/zombie", "drowned", "hide", "ed685e01f555", "drowned")
_add("entity/zombie", "drowned", "cloth", "0e14eb1efcec", "drowned_outer_layer")
_add("entity/skeleton", "skeleton", "bone", "07c58250f536", "skeleton")
_add("entity/skeleton", "skeleton", "bone", "e4501e559376", "stray wither_skeleton")
_add("entity/skeleton", "bogged", "bone", "e83134d30eaf", "bogged")
_add("entity/skeleton", "humanoid", "cloth", "a3b6630edba7", "bogged_overlay")
_add("entity/skeleton", "humanoid", "cloth", "3351a566da30", "stray_overlay")
for _finish, _mask, _variants in (
    ("chain", "04a673e26d1f", "chainmail_layer_1"), ("chain", "6c9592a1d23c", "chainmail_layer_2"),
    ("diamond", "eb65bc232915", "diamond_layer_1"), ("diamond", "25a12648ddbc", "diamond_layer_2"),
    ("gold", "c38305666b92", "gold_layer_1"), ("gold", "25a12648ddbc", "gold_layer_2"),
    ("iron", "c38305666b92", "iron_layer_1"), ("iron", "25a12648ddbc", "iron_layer_2"),
    ("leather", "e97f9b5b2c81", "leather_layer_1"), ("leather", "25a12648ddbc", "leather_layer_2"),
    ("binding", "b1dd06e88c64", "leather_layer_1_overlay"),
    ("binding", "cdd28ebd62bd", "leather_layer_2_overlay"),
    ("netherite", "485c33d5f1c5", "netherite_layer_1"), ("netherite", "c53edf997485", "netherite_layer_2"),
    ("scute", "26edc94aafde", "turtle_layer_1"),
):
    _add("models/armor", "humanoid", _finish, _mask, _variants)
for _finish, _mask, _variant in (
    ("cardboard", "816217c76cf0", "cardboard_layer_1"),
    ("cardboard", "d9527df77d7d", "cardboard_layer_2"),
    ("copper", "3177777efa50", "copper_diving_layer_1"),
    ("netherite", "f1f2e9904792", "netherite_diving_layer_1"),
    ("netherite", "cd31115aea8f", "netherite_diving_layer_2"),
):
    _add("models/armor", "humanoid", _finish, _mask, _variant, "create")
_add("models/armor", "sleeves", "netherite", "d8df5f012e10", "netherite_diving_arm", "create")
SUPPORTED = frozenset(_CATALOG)


# texOffs, box width/height/depth from WolfModel, OcelotModel, IronGolemModel
# and the HumanoidModel derivatives. Both arms/legs reuse the same UVs except
# on DrownedModel. Stray and bogged clothing uses full-width humanoid limbs.
_HEAD = [(0, 0, 8, 8, 8), (32, 0, 8, 8, 8), (16, 16, 8, 12, 4)]
_HUMAN = _HEAD + [(0, 16, 4, 12, 4), (40, 16, 4, 12, 4)]
_THIN = _HEAD + [(0, 16, 2, 12, 2), (40, 16, 2, 12, 2)]
_BOXES = {
    "wolf": [(0, 0, 6, 6, 4), (16, 14, 2, 2, 1), (0, 10, 3, 3, 4), (18, 14, 6, 9, 6),
             (21, 0, 8, 6, 7), (0, 18, 2, 8, 2), (9, 18, 2, 8, 2)],
    "cat": [(0, 0, 5, 4, 5), (0, 24, 3, 2, 2), (0, 10, 1, 1, 2), (6, 10, 1, 1, 2),
            (20, 0, 4, 16, 6), (0, 15, 1, 8, 1), (4, 15, 1, 8, 1), (8, 13, 2, 6, 2), (40, 0, 2, 10, 2)],
    "golem": [(0, 0, 8, 10, 8), (24, 0, 2, 4, 2), (0, 40, 18, 12, 11), (0, 70, 9, 5, 6),
              (60, 21, 4, 30, 6), (60, 58, 4, 30, 6), (37, 0, 6, 16, 5), (60, 0, 6, 16, 5)],
    "humanoid": _HUMAN, "zombie": _HUMAN, "skeleton": _THIN,
    "drowned": _HUMAN + [(32, 48, 4, 12, 4), (16, 48, 4, 12, 4)],
    "bogged": _THIN + [(50, y, 6, 4, 0) for y in (16, 22, 28)],
}


def _faces(rig):
    if rig == "sleeves":
        # NetheriteBacktankFirstPersonRenderer draws PlayerModel sleeves.
        # Keep a continuous cuff across slim (3) and ordinary (4) arm UVs.
        for u, v in ((40, 32), (48, 48)):
            yield u+4, v, 8, 4
            yield u, v+4, 16, 12
        return
    for u, v, w, h, d in _BOXES[rig]:
        if d:
            yield u+d, v, w, d
            yield u+d+w, v, w, d
        for side in (d, w, d, w):
            if side:
                yield u, v+d, side, h
            u += side


# Reference the same original Workshop brushes as the livestock coats.
_SWATCH = {"hide": 5, "bone": 8, "cloth": 7, "coat": 5, "scute": 5, "scute_dye": 5, "collar": 5,
           "binding": 5, "leather": 5, "chain": 2, "iron": 2, "gold": 1, "diamond": 6, "netherite": 3,
           "copper": 0, "cardboard": 7}


def _surface(finish, u, v, w, h, brush):
    if finish == "coat":
        return _relief("coat", w, h, u, v, brush)
    y, x = (np.indices((4*h, 4*w)) + .5)/4
    edge = np.minimum.reduce((x, w-x, y, h-y))
    grain = brush[(4*y+4*v).astype(int) % 112, (4*x+4*u).astype(int) % 112]
    tone = 9*grain + 5 - 10*y/h
    if finish == "chain":
        # One little ring per opaque texel. Keep every hole open.
        radius = np.hypot(x % 1 - .5, y % 1 - .5)
        tone += np.where(radius < .27, -48, np.where(y % 1 < .5, 30, 3))
    elif finish in {"scute", "scute_dye"}:
        # Use the same relief across the wolf shell and its dyed panels.
        row = y/2.5
        scallop = row % 1 + .8*((x/2.5 + .5*np.floor(row)) % 1 - .5)**2
        tone += np.where(scallop > .94, -25, np.where(scallop > .82, 18, 0))
    elif finish == "cardboard":
        tone += np.where(x % 1 < .3, -9, 3)
        tone[edge < .27] -= 17
    elif finish in {"collar", "leather", "binding"}:
        tone += np.where((x+y) % 1.5 < .75, 8, -8)
    elif finish == "bone":
        tone += 12*np.cos(2*np.pi*x/w - np.pi)
        tone[edge < .26] -= 9
    elif finish == "cloth":
        tone += 5*np.cos(2*np.pi*(x+y)) + 6*np.sin(2*np.pi*x)
    elif finish != "hide":
        tone[edge < .3] -= 21
        tone[(edge >= .3) & (edge < .56)] += 14
        tone += 18*np.exp(-((x+.6*y-w*.68)/1.1)**2)
    return tone


def _finish(source, rig, finish, swatches):
    guide = source.resize((source.width*4, source.height*4), Image.Resampling.NEAREST)
    colors = np.array(guide.convert("RGB"), dtype=float)
    alpha = np.asarray(guide.getchannel("A")) > 0
    delta = np.zeros_like(alpha, dtype=float)
    brushes = {}
    for u, v, w, h in _faces(rig):
        # Separate zombie cloth and exposed skin, including the drowned's left leg.
        role = finish
        if finish == "hide" and ((16 <= v < 32 and u < 40) or (v >= 48 and u < 32)):
            role = "cloth"
        idx = _SWATCH[role]
        if idx not in brushes:
            brushes[idx] = _brush(swatches[idx])
        delta[4*v:4*(v+h), 4*u:4*(u+w)] = _surface(role, u, v, w, h, brushes[idx])

    if finish in {"collar", "binding", "leather"}:
        # Stitch the worn outline, including narrow strips inside UV faces.
        padded = np.pad(alpha, 1)
        rim = alpha & ~(padded[:-2, 1:-1] & padded[2:, 1:-1] & padded[1:-1, :-2] & padded[1:-1, 2:])
        y, x = np.indices(alpha.shape)
        delta[rim] -= 29
        delta[rim & ((x+y) % 7 < 3)] += 60
    if finish in {"leather", "collar", "scute_dye"}:
        # The renderer multiplies only these layers by the selected dye.
        colors[:] = colors.mean(axis=2, keepdims=True)

    # Protect state cues at the original sample locations. These include angry
    # wolf eyes, golem vines and the two Create helmet lenses.
    if finish == "coat":
        if rig == "wolf":
            delta[4*4:8*4, 4*4:10*4] = 0
        else:
            delta[5*4:9*4, 5*4:10*4] = 0
    elif rig == "golem":
        delta[8*4:18*4, 8*4:16*4] = 0
        delta[colors[..., 1] > colors[..., 0]+20] = 0
    elif finish in {"bone", "hide", "copper", "netherite"}:
        delta[8*4:16*4, 8*4:16*4] = 0
    elif finish == "cardboard":
        delta[11*4:13*4, 40*4:48*4] = 0

    # Attenuate relief on near-black fur and hollow sockets.
    light = colors @ [.299, .587, .114]
    colors += (delta * np.clip(light/42, 0, 1))[..., None]
    colors[~alpha] = 0
    master = Image.fromarray(np.clip(colors, 0, 255).round().astype(np.uint8))
    master.putalpha(guide.getchannel("A"))
    return master


def render(row, data, meta, swatches):
    """Fit static 1.21.1 layers while retaining the source UV and alpha registration."""
    key = row["Namespace"], row["Texture"]
    if key not in SUPPORTED or meta is not None or row.get("Animated", "False") != "False":
        return None, "unsupported armor layer or metadata"
    rig, finish, expected = _CATALOG[key]
    size = (128, 128) if rig == "golem" else (64, 64) if rig in {"sleeves", "zombie", "drowned"} else (64, 32)
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.is_animated or image.size != size:
            return None, "unverified armor dimensions"
        source = image.convert("RGBA")
    alpha = source.getchannel("A")
    if not digest(alpha.tobytes()).startswith(expected):
        return None, "unverified armor mask"

    master = _finish(source, rig, finish, swatches)
    output = {}
    for tier in (16, 32, 64):
        dims = source.width*tier//16, source.height*tier//16
        art = master if tier == 64 else master.resize(dims, Image.Resampling.BOX)
        if art.getchannel("A").tobytes() != alpha.resize(dims, Image.Resampling.NEAREST).tobytes():
            raise ValueError(f"Lost {key} mask registration at {tier}x")
        output[tier] = png(art)
    return output, "fitted armor"
