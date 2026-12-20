"""Inlaid empty-slot guides for the 1.21.1 Workshop inventory panels."""
from io import BytesIO

import numpy as np
from PIL import Image

from .texture_sheets import digest, png
from .wheel_materials import _grain


# SHA-256 prefixes of decoded RGBA. These icons are block-atlas sprites,
# separate from the equipped item models and the panel's own painted wells.
_GUIDES = {
    "empty_armor_slot_boots": "d09c68ee6fca37cf",
    "empty_armor_slot_chestplate": "2b889b121699da2f",
    "empty_armor_slot_helmet": "225927b741a47c12",
    "empty_armor_slot_leggings": "41a33950278cb2ad",
    "empty_armor_slot_shield": "ddec8d356a24be89",
    "empty_slot_amethyst_shard": "c7de8d6f7ce01a87",
    "empty_slot_axe": "d2e7132c1255820c",
    "empty_slot_diamond": "7837f755c13b1f59",
    "empty_slot_emerald": "66089c9023e9c503",
    "empty_slot_hoe": "14152365a1ae0edf",
    "empty_slot_ingot": "a49d53f873789ec2",
    "empty_slot_lapis_lazuli": "2d8d2a916ad66b89",
    "empty_slot_pickaxe": "71170f4b7b48cedb",
    "empty_slot_quartz": "4b284a8ce0efccac",
    "empty_slot_redstone_dust": "9d9f424c702dec9b",
    "empty_slot_shovel": "c497af834068a22e",
    "empty_slot_smithing_template_armor_trim": "a768a77b76dee675",
    "empty_slot_smithing_template_netherite_upgrade": "d7f63ef9736c1467",
    "empty_slot_sword": "720bb280a2596d65",
}
SUPPORTED = frozenset(("minecraft", "item/" + name) for name in _GUIDES)


def _engraving(mask, swatches):
    # A shallow, dark incision. Keep the edge inside the original stroke so
    # holes stay open at 16x and smithing's two fading outlines never grow.
    padded = np.pad(mask, 1)
    shade = ~padded[:-2, 1:-1] | ~padded[1:-1, :-2]
    lip = ~padded[2:, 1:-1] | ~padded[1:-1, 2:]
    iron = _grain(swatches, 3, 16, 16, (0, 0, 0))
    copper = _grain(swatches, 0, 16, 16, (0, 0, 0))
    # Limit reflections. Even the brightest copper edge should remain darker
    # than the teal slot, including the dim end of the panel's wood grain.
    ink = (13, 23, 26) + np.clip(iron*.20, -5, 5)
    ink[shade] *= .53
    ink[lip & ~shade] = (37, 21, 15) + np.clip(copper[lip & ~shade]*.1, -5, 5)
    return ink.round().astype(np.uint8)


def render(row, data, meta, swatches):
    """Preserve the empty-slot silhouette and let CyclingSlotBackground handle its fade."""
    name = row["Texture"]
    if (row["Namespace"], name) not in SUPPORTED or meta is not None or row.get("Animated", "False") != "False":
        return None, "unsupported slot guide"
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.is_animated or image.size != (16, 16):
            return None, "changed slot guide layout"
        source = image.convert("RGBA")
    if not digest(source.tobytes()).startswith(_GUIDES[name.removeprefix("item/")]):
        return None, "changed slot guide ink or silhouette"

    guide = np.asarray(source.resize((64, 64), Image.Resampling.NEAREST))
    mask = guide[..., 3] == 255
    master = guide[..., :3].copy()
    master[mask] = _engraving(mask, swatches)[mask]
    # Keep the original RGB of transparent texels (including the shield).
    rgb = Image.fromarray(master)
    outputs = {}
    for tier in (16, 32, 64):
        art = rgb.resize((tier, tier), Image.Resampling.BOX)
        art.putalpha(source.getchannel("A").resize(art.size, Image.Resampling.NEAREST))
        outputs[tier] = png(art)
    return outputs, "fitted slot guide"
