"""Shields and the armour stand made of the pack's painted materials (#504). No paint is needed.

The game drew these from a few flat materials. Each texel of the game's texture is sorted into one (classify):
wood, iron (grey), dark (near-black grey) and canvas (near-white grey, the shield's pattern ground). Every face the
model draws (art-and-assets/copper-canvas/entity-uv.json) is then filled class by class from the edition's painting
of that class's material, cut once per face so its boards run on under the rim and studs, boards along the face's
long side and narrow faces cut from within one board (as for boats, art/boat_planks.py). Each class keeps the game's
brightness on that face relative to the game's own texture of the material, so a dark handle stays dark.

- Shields: spruce boards (the painted wood nearest the game's shield, measured Dec 26), iron from the iron block's
  inner part (its painting is framed at the edge). shield_base's canvas is pale birch boards held under CANVAS, so
  the pattern masks the game dyes over it keep the grain (banner_cloth.patterns with the shield prefix).
- The armour stand: oak sticks and a smooth stone base plate.

The minecart is one material, iron, whose game texture draws its shape in light: ribs on the sides, a rounded panel
in the floor, wheel rivets. Filling it flat would lose them, so it is built in relief instead (RELIEF): each texel
keeps the game's light, moved to the painted iron's tone, and carries the painted iron's fine grain (the painting
less its own blur, cut per face as above).
"""
import zlib

import numpy as np
from PIL import Image

from art import boat_planks, fire_family

ENTITIES = {
    "minecraft:entity/shield_base": ("ShieldModel.createLayer",
                                     {"w": "minecraft:block/spruce_planks", "i": "minecraft:block/iron_block",
                                      "d": "minecraft:block/iron_block", "c": "minecraft:block/birch_planks"}),
    "minecraft:entity/shield_base_nopattern": ("ShieldModel.createLayer",
                                               {"w": "minecraft:block/spruce_planks", "i": "minecraft:block/iron_block",
                                                "d": "minecraft:block/iron_block"}),
    "minecraft:entity/armorstand/wood": ("ArmorStandModel.createBodyLayer",
                                         {"w": "minecraft:block/oak_planks", "i": "minecraft:block/smooth_stone",
                                          "d": "minecraft:block/smooth_stone"}),
}
RELIEF = {"minecraft:entity/minecart": ("MinecartModel.createBodyLayer", "minecraft:block/iron_block")}
# The worn armour of each metal, both layers, in its painted block (Dec 26): the game's plates, rivets and shading in
# the painting's tone and grain. Chainmail is iron rings. Leather (dyed) and turtle have no painted material.
ARMOUR_RIG = "HumanoidArmorModel.createBodyLayer"
ARMOUR = {"iron": "minecraft:block/iron_block", "gold": "minecraft:block/gold_block",
          "diamond": "minecraft:block/diamond_block", "netherite": "minecraft:block/netherite_block",
          "chainmail": "minecraft:block/iron_block"}
RELIEF.update({f"minecraft:models/armor/{metal}_layer_{layer}": (ARMOUR_RIG, block)
               for metal, block in ARMOUR.items() for layer in (1, 2)})
# The grain a worn plate may take, as a factor on the game's light: the painted iron's own range (its 1st to 99th
# percentile is 0.87 to 1.14). Diamond's facet edges (down to 0.67) read as cracks on armour, and netherite's
# highlights (up to 1.43) as scratches.
ARMOUR_GRAIN = (0.85, 1.15)
RELIEF_CLIP = {resource: ARMOUR_GRAIN for resource in RELIEF if resource.startswith("minecraft:models/armor/")}
RELIEF_BLUR = 1.5  # texels: what the grain is measured against
# Worn pieces whose colours stay the game's (Dec 26), so only the painting's fine grain is added (keep_colour):
# the game dyes leather (its layers are grey), and the diving helmets carry a glass visor beside the metal. Leather,
# the turtle shell and the elytra take the creatures' painted swatches (copper_canvas:material/*, from the library);
# the others a painted block (the trident hammered copper, as worked metal; prismarine read as cracks). The
# diving arm (64 x 64, its own layout) and the riptide swirl stay the game's.
GRAIN = {
    **{f"minecraft:models/armor/leather_layer_{layer}{part}": (ARMOUR_RIG, "copper_canvas:material/leather")
       for layer in (1, 2) for part in ("", "_overlay")},
    "minecraft:models/armor/turtle_layer_1": (ARMOUR_RIG, "copper_canvas:material/leather"),
    "minecraft:entity/elytra": ("ElytraModel.createLayer", "copper_canvas:material/fabric"),
    "minecraft:entity/trident": ("TridentModel.createLayer", "minecraft:block/copper_block"),
    **{f"create:models/armor/cardboard_layer_{layer}": (ARMOUR_RIG, "create:block/cardboard_block_side")
       for layer in (1, 2)},
    "create:models/armor/copper_diving_layer_1": (ARMOUR_RIG, "minecraft:block/copper_block"),
    **{f"create:models/armor/netherite_diving_layer_{layer}": (ARMOUR_RIG, "minecraft:block/netherite_block")
       for layer in (1, 2)},
}
# Paintings with a frame at the edge: cut from inside it.
FRAMED = {"minecraft:block/iron_block", "minecraft:block/gold_block", "minecraft:block/diamond_block",
          "minecraft:block/netherite_block", "minecraft:block/copper_block"}
GREY, DARK, LIGHT = 28, 45, 200  # channel spread under GREY is grey; grey under DARK is dark, over LIGHT is canvas
LUMA = np.array([0.2126, 0.7152, 0.0722])
CANVAS = 215.0  # the canvas's mean, under white so the grain survives


def classify(game):
    """Per texel of GAME (an RGBA array): 'w' wood, 'i' iron, 'd' dark, 'c' canvas, '.' clear."""
    rgb = game[..., :3].astype(float)
    lum, spread = rgb.mean(axis=-1), rgb.max(axis=-1) - rgb.min(axis=-1)
    opaque = game[..., 3] > 0
    labels = np.full(lum.shape, ".", dtype="<U1")
    labels[opaque] = "w"
    grey = opaque & (spread < GREY)
    labels[grey] = "i"
    labels[grey & (lum < DARK)] = "d"
    labels[grey & (lum > LIGHT)] = "c"
    return labels


def inner(painted, texel):
    """A framed painting's inside, mirrored out to the painting's size so it still tiles."""
    core = painted[texel:-texel, texel:-texel]
    size = painted.shape[0]
    pad = (size - core.shape[0]) // 2
    return np.pad(core, ((pad, size - core.shape[0] - pad), (pad, size - core.shape[1] - pad), (0, 0)), mode="reflect")


def material_cut(painted, w, h, name):
    """A W x H pixel cut of the tiling PAINTED, boards along the cut's long side."""
    along_y = h > w  # cut lying down, boards along x, then stood up
    cw, ch = (h, w) if along_y else (w, h)
    dx, dy = boat_planks.board_cut(painted, cw, ch, zlib.crc32(name.encode()))
    piece = boat_planks.cut(painted, cw, ch, dx, dy)
    return np.rot90(piece, -1) if along_y else piece


def compose(game, rig, materials, name=""):
    """GAME (a PIL image, the rig's size) rebuilt from MATERIALS: {class: (painted array, game RGB mean)}."""
    game = np.asarray(game.convert("RGBA")).astype(float)
    labels = classify(game)
    some = next(iter(materials.values()))[0]
    texel = some.shape[0] // 16
    out = np.zeros((game.shape[0] * texel, game.shape[1] * texel, 4))
    for part, face, (x0, y0, x1, y1) in boat_planks.faces(rig):
        source, kinds = game[y0:y1, x0:x1], labels[y0:y1, x0:x1]
        w, h = (x1 - x0) * texel, (y1 - y0) * texel
        for kind in sorted(set(kinds.ravel()) - {"."}):
            if kind not in materials:
                continue
            painted, mean = materials[kind]
            piece = material_cut(painted, w, h, f"{name}{part}{face}{kind}").astype(float)
            chosen = kinds == kind
            target = source[..., :3][chosen].mean(axis=0)
            if kind == "c":
                target = target * min(1.0, CANVAS / max(target.mean(), 1))
            ratio = target / np.maximum(mean, 1)
            if kind == "c":  # the canvas's grain is what the dyes show: keep it under white
                ratio = ratio * min(1.0, CANVAS / max((piece[..., :3] * ratio).mean(), 1))
            mask = np.kron(chosen, np.ones((texel, texel))) > 0
            region = out[y0 * texel:y1 * texel, x0 * texel:x1 * texel]
            region[mask, :3] = np.clip(piece[..., :3][mask] * ratio, 0, 255)
            region[mask, 3] = 255
    out[..., 3] = np.where(np.kron(game[..., 3] > 0, np.ones((texel, texel))) > 0, out[..., 3], 0)
    out[out[..., 3] == 0, :3] = 0
    return Image.fromarray(np.round(out).astype(np.uint8), "RGBA")


def relief(game, rig, painted, game_mean, name="", clip=None, keep_colour=False):
    """GAME (a PIL image, the rig's size) in PAINTED's tone and grain, keeping the game's light texel by texel.
    GAME_MEAN is the game's own texture of the material, as an RGB mean. CLIP, (low, high), bounds the grain.
    KEEP_COLOUR keeps the game's colour and adds only the grain; texels outside the rig's faces then stay too."""
    game = np.asarray(game.convert("RGBA")).astype(float)
    texel = painted.shape[0] // 16
    tone = np.ones(3) if keep_colour else painted[..., :3].reshape(-1, 3).mean(axis=0) / np.maximum(game_mean, 1)
    big = np.kron(game, np.ones((texel, texel, 1)))
    out = big.copy() if keep_colour else np.zeros_like(big)
    for part, face, (x0, y0, x1, y1) in boat_planks.faces(rig):
        if x1 > game.shape[1] or y1 > game.shape[0]:
            continue  # a face past the texture (the armour rig is sized 64 x 64, its layers 64 x 32)
        w, h = (x1 - x0) * texel, (y1 - y0) * texel
        piece = material_cut(painted, w, h, f"{name}{part}{face}").astype(float)
        lum = piece[..., :3] @ LUMA
        grain = 1 + (lum - fire_family.blur(lum, RELIEF_BLUR * texel)) / max(lum.mean(), 1)
        if clip:
            grain = np.clip(grain, *clip)
        region = big[y0 * texel:y1 * texel, x0 * texel:x1 * texel]
        out[y0 * texel:y1 * texel, x0 * texel:x1 * texel, :3] = region[..., :3] * tone * grain[..., None]
        out[y0 * texel:y1 * texel, x0 * texel:x1 * texel, 3] = region[..., 3]
    out[out[..., 3] == 0, :3] = 0
    return Image.fromarray(np.clip(out, 0, 255).round().astype(np.uint8), "RGBA")


def material(sources, edition, resource):
    """(painted array, game RGB mean) for a material, or None when the edition has not painted it."""
    painted = edition(resource)
    if painted is None:
        return None
    array = np.asarray(painted.convert("RGBA"))
    if resource in FRAMED:
        array = inner(array, array.shape[0] // 16)
    return array, np.asarray(sources.image(resource).convert("RGB")).astype(float).reshape(-1, 3).mean(axis=0)


def entities(sources, edition, rigs):
    """{resource: image} for the shields, the armour stand, the minecart and the metal armour, where the edition has
    painted their materials. EDITION maps a resource to the edition's image of it, or None."""
    made = {}
    for resource, (rig_name, classes) in ENTITIES.items():
        if not sources.has(resource) or rig_name not in rigs:
            continue
        materials = {}
        for kind, name in classes.items():
            found = material(sources, edition, name)
            if found is None:
                break
            materials[kind] = found
        else:
            made[resource] = compose(sources.image(resource), rigs[rig_name], materials, name=resource)
    for resource, (rig_name, name) in RELIEF.items():
        found = material(sources, edition, name) if sources.has(resource) and rig_name in rigs else None
        if found is not None:
            made[resource] = relief(sources.image(resource), rigs[rig_name], *found, name=resource,
                                    clip=RELIEF_CLIP.get(resource))
    return made


def grain_source(drawn, library, name, size):
    """The painting a grain is cut from, at the edition's SIZE: the edition's own, else the library's master (the
    swatches, which replace no game texture). None when neither exists."""
    painted = drawn(name)
    if painted is None:
        path = library.master_path(name)
        if not path.is_file():
            return None
        painted = Image.open(path).convert("RGBA").resize((size, size), Image.LANCZOS)
    array = np.asarray(painted.convert("RGBA"))
    return inner(array, array.shape[0] // 16) if name in FRAMED else array


def grained(sources, drawn, rigs, library, size):
    """{resource: image} for GRAIN: each keeps the game's colours and takes its painting's fine grain."""
    made = {}
    for resource, (rig_name, name) in GRAIN.items():
        if not sources.has(resource) or rig_name not in rigs:
            continue
        painted = grain_source(drawn, library, name, size)
        if painted is not None:
            made[resource] = relief(sources.image(resource), rigs[rig_name], painted, None, name=resource,
                                    clip=ARMOUR_GRAIN, keep_colour=True)
    return made
