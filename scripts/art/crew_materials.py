"""Register the residual Copperline crew and Minecraft 1.21.1 zombie-villager layers."""
from io import BytesIO
import json

import numpy as np
from PIL import Image

from .collection_render import materialize
from .entity_materials import TIERS, fitted
from .texture_sheets import digest, png


# Native PNG hash prefixes pin the reviewed model/paint combinations. In
# particular, never process a previous pack export as the next source.
_ZOMBIE = "entity/zombie_villager/"
_VANILLA = {
    "zombie_villager": "a57cdcc4f5925915",
    "profession/armorer": "bee7095561cb9321", "profession/butcher": "c6d5137fecc564cb",
    "profession/cartographer": "75fb7e706cfe4aee", "profession/cleric": "0ab536de4adb5b74",
    "profession/farmer": "c4270c8900d731ca", "profession/fisherman": "8b41bbcb666f5998",
    "profession/fletcher": "d984b04a263bab0e", "profession/leatherworker": "2a432126dfc107b4",
    "profession/librarian": "3144e846ddf68623", "profession/mason": "f7b3394433c84e61",
    "profession/nitwit": "bb5999e28730fab8", "profession/shepherd": "3639f16cc2c3813c",
    "profession/toolsmith": "e18f9cf8d105b084", "profession/weaponsmith": "6b79ad4c4b5a22c4",
    "profession_level/diamond": "9294d842fff92c0c", "profession_level/emerald": "b58b86f5b3737d40",
    "profession_level/gold": "fa3a8332d780318d", "profession_level/iron": "922b6435dffe6845",
    "profession_level/stone": "3d74f25a112baa39",
    "type/desert": "f95e55efa8680a85", "type/jungle": "88e2650960c7c24c",
    "type/plains": "d71284b924ec0f44", "type/savanna": "bf14c3d8f26197ea",
    "type/snow": "a41f77f00f4fd5a2", "type/swamp": "f33e843fdc100302", "type/taiga": "c6832c0f785fa4af",
}
_TRADES = {
    "crusher": "aef4558423a1f45b", "line_fitter": "dbb6039c802c7c6a", "miller": "870a07a5e405df97",
    "ore_dresser": "cd28f8caf8bdf77c", "presswright": "f33259d17e71aaa5",
    "sawyer": "8c53a88dd8774294", "smelter": "1507307ff17bdb7c", "washer": "0167f310ce5aa585",
}
_CREW = {
    "entity/assembly_golem": "8feb424afd9b3276", "entity/clockwork_chopper": "63aaf40f79102e28",
    "entity/dungeon_bestiary": "3f247554375f210c", "entity/ratchet_marksman": "504be4fc7b775759",
    "entity/rivet_axeman": "e33ecb73e4baad07", "entity/slag_warden": "3e02e9fcb9d83e07",
    "entity/work_belt": "be184b34b410e1d5",
}
_ARMOR = ("f249b2d330690923", "3932293d7dff43fb", "c0947aa0e18b3e6c", "0f7350560ec06def", "f3670692567e2b51")
_REVIEWED = {
    **{("minecraft", _ZOMBIE + k): v for k, v in _VANILLA.items()},
    **{("coppermine", _ZOMBIE + "profession/" + k): v for k, v in _TRADES.items()},
    **{("coppermine", k): v for k, v in _CREW.items()},
    **{("coppermine", f"models/armor/clockwork_{i}"): v for i, v in enumerate(_ARMOR)},
}
SUPPORTED = frozenset(_REVIEWED)
_HATS = {"butcher": "partial", **dict.fromkeys(("farmer", "fisherman", "fletcher", "librarian", "shepherd"), "full")}

# The Java renderers address a bank of 8 materials, not an animation or a
# humanoid skin. Values are indices on Workshop's materials sheet. Keep glass,
# full-bright lenses and other reserved areas in the source palette.
# Each tuple specifies cell width, height, swatches and renderer-tinted cell.
_BANKS = {
    "entity/clockwork_chopper": (128, 32, (1, 2, 6, 7, 0, 4, None, 3), None),
    "entity/dungeon_bestiary": (128, 40, (2, 1, 0, None, 3, None, 5, 7), None),
    "entity/work_belt": (32, 32, (7, 5, 1, 2, 3, 7, 2, 6), 6),
    **{f"models/armor/clockwork_{i}": (64, 32, (3, plate, 1, 2, None, 5, 2, None), 3)
       for i, plate in enumerate((0, 1, 2, 6, 3))},
}


def _bank(source, layout, swatches):
    width, height, roles, tint = layout
    rgba = np.array(source)
    columns = source.width // width
    for slot, index in enumerate(roles):
        if index is None:
            continue
        left, top = slot % columns * width, slot // columns * height
        tile = rgba[top:top+height, left:left+width, :3]
        # Never blur between neighboring cells. Retain the original embossed
        # detail and center each material's fine brushwork on its existing hue.
        sheet = swatches[index].convert("L").resize((width, height), Image.Resampling.LANCZOS)
        values = np.asarray(sheet, dtype=float)
        relief = np.clip((values - values.mean())*.42, -15, 17)
        colors = tile.astype(float)
        if slot == tint:
            colors = (colors @ [.299, .587, .114])[..., None]
        tile[:] = np.clip(colors + relief[..., None], 0, 255).round().astype(np.uint8)
    return Image.fromarray(rgba)


def _assembly(art, source):
    # AssemblyGolemRenderer.createBodyLayer, torso front (4,16)..(11,21)
    # and two opposing 4x4 back-gear faces. Leave the full-bright visor alone.
    rgba = np.array(art)
    for x in (4, 10):
        for y in (16, 19):
            stud = rgba[4*y:4*y+4, 4*x:4*x+4, :3]
            stud[:] = (67, 44, 35)
            stud[1:3, 1:3] = (200, 117, 55)
            stud[1, 1] = (255, 225, 145)
    y, x = np.indices((16, 16)) - 7.5
    radius = np.hypot(x, y)
    for u in (25, 30):
        gear = rgba[108:124, 4*u:4*u+16, :3]
        gear[radius < 5] = (76, 46, 33)
        gear[radius < 4] = (200, 118, 56)
        gear[(radius < 4) & (x+y < -2)] = (251, 203, 112)
        gear[radius < 2] = (48, 51, 56)
    visor = source.crop((24, 12, 34, 14)).resize((40, 8), Image.Resampling.NEAREST)
    rgba[48:56, 96:136] = np.asarray(visor)
    return Image.fromarray(rgba)


def render(row, data, meta, swatches):
    """Return native-size material banks or source-relative, registered crew layers."""
    key = (row["Namespace"], row["Texture"])
    if (key not in SUPPORTED or row.get("Animated", "False") != "False"
            or not digest(data).startswith(_REVIEWED[key])):
        return None, "unreviewed crew layout"
    name = key[1]
    hat = _HATS.get(name.rsplit("/", 1)[-1]) if name.startswith(_ZOMBIE + "profession/") else None
    if meta is not None:
        try:
            valid = hat and json.loads(meta) == {"villager": {"hat": hat}}
        except ValueError:
            valid = False
        if not valid:
            return None, "changed crew metadata"
    elif hat:
        return None, "missing crew hat metadata"

    # ZombieVillagerModel has longer, separate arms than VillagerModel.
    # These specific profession and badge sheets are byte-identical in 1.21.1,
    # so they must see exactly the same material pass as the living villagers.
    if (name.startswith((_ZOMBIE + "profession/", _ZOMBIE + "profession_level/"))
            and name.rsplit("/", 1)[-1] not in {"armorer", "nitwit", "weaponsmith"}):
        return fitted(data, "villager", swatches), "fitted crew"

    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        source = image.convert("RGBA")
    if name in _BANKS:
        master = _bank(source, _BANKS[name], swatches)
        return dict.fromkeys(TIERS, png(master)), "native crew atlas"
    if name == "entity/slag_warden":
        # Insignia overlay for the 128x128 iron golem. The copper shutters and
        # apron are authored at native scale, with the underlying body exposed.
        master = materialize(source, source.size, swatches, atlas=True)
        return dict.fromkeys(TIERS, png(master)), "native crew overlay"

    side = source.width
    master = materialize(source, (side*4, side*4), swatches, atlas=True)
    if name == "entity/assembly_golem":
        master = _assembly(master, source)
    outputs = {}
    for tier in TIERS:
        size = (side*tier//16, side*tier//16)
        art = master if tier == 64 else master.resize(size, Image.Resampling.BOX)
        if art.getchannel("A").tobytes() != source.getchannel("A").resize(size, Image.Resampling.NEAREST).tobytes():
            raise ValueError(f"Lost {name} mask registration at {tier}x")
        outputs[tier] = png(art)
    return outputs, "fitted crew"
