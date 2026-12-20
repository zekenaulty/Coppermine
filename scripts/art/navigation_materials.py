"""Workshop map controls and Jade's matched progress sprites, fitted to the pinned mods."""
from io import BytesIO

import numpy as np
from PIL import Image

from .texture_sheets import digest, png
from .wheel_materials import _grain


# SHA-256 prefixes of decoded RGBA. Preserve directional strokes, not just the
# bounding rectangle. Jade's filled and inactive arrows have different masks.
_ICONS = {
    ("ftbchunks", "circle"): "98e9138f60f0aaaa",
    ("ftbchunks", "rectangle"): "dee49e1ca21a1d48",
    ("ftbchunks", "freehand"): "aafae96bb24abb02",
    ("ftbchunks", "minimap_info"): "773c5e5fd97fb461",
    ("ftbchunks", "player"): "0ced88677bd76dba",
    ("ftbchunks", "compass_e"): "742c01fc844fbee2",
    ("ftbchunks", "compass_n"): "64a1385bc0a66ff7",
    ("ftbchunks", "compass_s"): "97d909b8e74bacc1",
    ("ftbchunks", "compass_w"): "d04ecd6ba729ba4e",
    ("ftbquests", "gui/pagebreak"): "3c7da87e2aa42c0f",
    ("jade", "gui/sprites/progress"): "d5822055fc3c1fe8",
    ("jade", "gui/sprites/progress_base"): "caff99d4545c238d",
}
SUPPORTED = frozenset(_ICONS)
# FTB Chunks keeps its moving pointer crisp. The assembler carries the
# original texture.blur=false sidecar through to each tier unchanged.
_PLAYER_META = "23cafa521768d1245f5a4e46eca8e09851c971b4ddf4db7832cc0aa88827f05a"


def _map_icon(name, guide, swatches):
    y, x = (np.indices(guide.shape[:2])+.5)/4
    r, g, b = guide[..., :3].transpose(2, 0, 1)
    iron = _grain(swatches, 3, 16, 16, (0, 0, 0))
    brass = _grain(swatches, 1, 16, 16, (0, 0, 0))
    dark = (16, 20, 24) + np.clip(iron*.28, -9, 12)
    gold = (246, 178, 66) + np.clip(brass*.54, -35, 41)
    pearl = (254, 244, 208) + np.clip(brass*.23, -15, 13)
    if name.startswith("compass_"):
        # Bright strokes on dark terrain, deep offset shadows over snow.
        # Keep the four letters at the native locations used by drawCompass.
        ink = pearl
        if name == "compass_n":
            ink = (132, 254, 242) + np.clip(iron*.5, -12, 15)
        return np.where((r == 255)[..., None], ink, dark)

    enamel = _grain(swatches, 6, 16, 16, (24, 140, 138))
    if name == "player":
        # The map rotates around (8,8). Keep the point at negative Y with
        # a wide, dark heel and bright central keel even at alpha 200/255.
        u = abs(x-8)
        art = dark.copy()
        flight = (r > 0) | ((y >= 2) & (u < 1) & (y < 3))
        art[flight] = gold[flight]
        center = flight & (u < (y-1)*.35)
        art[center] = pearl[center]
        tail = flight & (y > 9+.48*u)
        art[tail] = enamel[tail]
        art[flight & (y > 10+.48*u) & (u < 1)] = (17, 51, 56)
        return art

    if name == "minimap_info":
        # An engraved brass map case with a parchment coastline, blue bay
        # and two small rows of notes at the foot, as on the map screen.
        paper = _grain(swatches, 7, 16, 16, (238, 212, 159))
        edge = np.minimum.reduce((x, y, 16-x, 16-y))
        sea = (b > r) & (y < 11)
        land = (g > b) & (b < 100) & (y < 10)
        ink = (y >= 11) & (r == 153) & (g == 158)
        paper[sea] = enamel[sea] + (0, 17, 47)
        paper[land] = (100, 146, 64) + iron[land]*.55
        paper[ink] = (94, 56, 33)
        paper[edge < 1.2] = gold[edge < 1.2]
        paper[edge < .55] = dark[edge < .55]
        return paper

    if name == "freehand":
        # Preserve the tilted pencil, silver ferrule, wood and dotted trail.
        cedar = _grain(swatches, 4, 16, 16, (171, 114, 63))
        art = dark.copy()
        for region, paint in ((r == 255, enamel), (r == 198, pearl), ((r == 141) | (r == 157), cedar),
                              ((r == 231) | (r == 222), gold), ((x > 6) & (y >= 12), pearl)):
            art[region] = paint[region]
        return art

    # Rectangle and circle are the two other GuiClaimMode tools. The
    # south-east drag handle must remain legible against a dark map.
    art = dark.copy()
    art[r > 0] = gold[r > 0]
    inset = np.hypot(x-5.5, y-5.5) if name == "circle" else np.maximum(abs(x-5.5), abs(y-5.5))
    art[inset < 2.4] = enamel[inset < 2.4]
    handle = (x >= 9) & (y >= 9)
    art[handle] = pearl[handle]
    return art


def _page(guide, swatches):
    # ViewQuestPanel uses this in a context menu. Do not bridge the tear.
    r = guide[..., 0]
    y, x = (np.indices(r.shape)+.5)/4
    paper = _grain(swatches, 7, 16, 16, (248, 225, 178))
    frame = (r == 223) & ((x < 3) | (x >= 13) | (y < 2) | (y >= 14))
    paper[frame] = (138, 84, 47)
    paper[(r == 223) & ~frame] = (34, 75, 78)
    paper[(x >= 4) & (x < 12) & (abs(y-11.5) < .42)] = (190, 128, 67)
    return paper


def _progress(guide, active, swatches):
    # ElementHelper overlays the filled sprite from the left and changes its
    # visible width. Keep a continuous spine with no extra ticks or markers.
    y, x = (np.indices(guide.shape[:2])+.5)/4
    if not active:
        steel = _grain(swatches, 2, 22, 16, (99, 119, 128))
        return np.clip(steel, (65, 85, 94), (126, 146, 154))
    gold = _grain(swatches, 1, 22, 16, (250, 185, 64))
    paint = np.clip(gold, (221, 155, 43), (255, 219, 108))
    ridge = (y < 7.3) & ((x < 14.7) | (abs(y-(x-14)) < 1))
    paint[ridge] = (255, 241, 162)
    paint[guide[..., 0] == 104] = (101, 58, 26)
    return paint


def render(row, data, meta, swatches):
    key = row["Namespace"], row["Texture"]
    if key not in SUPPORTED or row.get("Animated", "False") != "False":
        return None, "unsupported navigation sprite"
    namespace, name = key
    if name == "player":
        if meta is None or digest(meta) != _PLAYER_META:
            return None, "changed player sampling"
    elif meta is not None:
        return None, "unexpected navigation metadata"
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.is_animated or image.size != (22 if namespace == "jade" else 16, 16):
            return None, "changed navigation layout"
        source = image.convert("RGBA")
    if not digest(source.tobytes()).startswith(_ICONS[key]):
        return None, "changed navigation markings or mask"

    guide = np.asarray(source.resize((4*source.width, 64), Image.Resampling.NEAREST))
    if namespace == "ftbchunks":
        paint = _map_icon(name, guide, swatches)
    elif namespace == "ftbquests":
        paint = _page(guide, swatches)
    else:
        paint = _progress(guide, name.endswith("/progress"), swatches)
    master = guide[..., :3].copy()
    opaque = guide[..., 3] == 255
    master[opaque] = paint[opaque].clip(0, 255).round().astype(np.uint8)
    rgb = Image.fromarray(master)
    outputs = {}
    for tier in (16, 32, 64):
        size = source.width*tier//16, tier
        art = rgb.resize(size, Image.Resampling.BOX)
        art.putalpha(source.getchannel("A").resize(size, Image.Resampling.NEAREST))
        outputs[tier] = png(art)
    return outputs, "fitted navigation"
