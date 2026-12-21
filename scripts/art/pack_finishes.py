"""Material registration for private pack previews. Keep technical and unresolved assets explicit."""
from io import BytesIO
import json

from PIL import Image, ImageChops

from .collection_render import materialize
from .texture_sheets import png

TIERS = (16, 32, 64)
LIGHT_LEVELS = {f"item/light_{i:02}" for i in range(16)}


def role(row):
    ns, name, kind = row["Namespace"], row["Texture"], row["Category"]
    if (ns, name) == ("ftblibrary", "icons/color_blank"):
        return "runtime color swatch"
    if ns == "ftbchunks" or kind in {"trims", "colormap", "font", "map", "shapes", "special",
                                    "misc", "environment", "painting"}:
        return "technical or authored art"
    if kind in {"models", "entity"}:
        return "unmeasured entity layout"
    if kind == "gui":
        return "interface layout"
    if name in LIGHT_LEVELS or name.startswith((
            "item/filled_map", "block/destroy_stage_", "item/empty_armor_slot",
            "item/empty_slot", "block/debug", "block/structure_")):
        return "renderer mask or technical icon"
    if name in {"block/barrier_open", "block/barrier_open_ctm"}:
        return "custom CTM pair"
    if kind not in {"item", "block", "fluid", "particle", "mob_effect", "icons", "slot", "tasks", "faces"}:
        return "review renderer"
    return None


def render(row, data, meta, swatches):
    """Keep the original coordinate system. Only an explicit animation has frame boundaries."""
    reason = role(row)
    if reason:
        return None, reason
    name, kind = row["Texture"], row["Category"]
    info = json.loads(meta) if meta is not None else {}
    if info.keys() - {"animation", "texture"}:
        return None, "custom metadata"
    anim = info.get("animation")
    if anim is not None and ("width" in anim or "height" in anim):
        return None, "explicit frame dimensions"
    with Image.open(BytesIO(data), formats=["PNG"]) as im:
        if im.is_animated:
            return None, "animated PNG"
        src = im.convert("RGBA")
    width, height = src.size
    stride = width if anim is not None else height
    if height % stride:
        return None, "nonstandard animation layout"
    if not src.getchannel("A").getbbox():
        return None, "invisible placeholder"
    # Copperline's painted shaft already ships at the primary resolution.
    if row["Namespace"] == "coppermine" and name == "block/conduit_shaft":
        return None, "native 64x mechanism"
    # Treat UV islands, tint masks and shared edges in the same coordinates at every tier.
    # Use the exact artwork at the source resolution for game-selected masks and flow fields.
    if name.startswith(("block/water_", "block/lava_")) or kind == "fluid":
        return None, "fluid flow field"
    if max(width, stride) > 256 or width * height > 262144:
        return None, "large atlas"
    target = Image.new("RGBA", (width * 4, height * 4))
    for y in range(0, height, stride):
        frame = src.crop((0, y, width, y + stride))
        rendered = materialize(frame, (width * 4, stride * 4), swatches, atlas=True)
        target.paste(rendered, (0, y*4))
    outputs = {}
    for size in TIERS:
        dimensions = (width * size // 16, height * size // 16)
        art = target if size == 64 else target.resize(dimensions, Image.Resampling.BOX)
        guide = src.resize(dimensions, Image.Resampling.NEAREST)
        mask = guide.getchannel("A")
        if art.getchannel("A").tobytes() != mask.tobytes():
            raise ValueError(f"Mask changed: {name}")
        delta = ImageChops.difference(art.convert("RGB"), guide.convert("RGB"))
        if not ImageChops.multiply(delta.convert("L"), mask).getbbox():
            return None, "no visible finish"
        outputs[size] = png(art)
    return outputs, "registered animation" if anim is not None else "registered material"
