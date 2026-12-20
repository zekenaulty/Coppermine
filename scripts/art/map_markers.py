"""Engrave the ink of Minecraft 1.21.1 and Create 6.0.10 map decorations."""
from io import BytesIO

import numpy as np
from PIL import Image

from .furniture_materials import _coords, _grain
from .texture_sheets import digest, png


# Native PNG SHA-256 prefixes. The 16 banners share one cutout, as do the
# four direction arrows. The monochrome off-map distance dots stay vanilla.
_PREFIX = "map/decorations/"
_VANILLA = {
    "black_banner": "1c04c842786373c5", "blue_banner": "2b083eca05bc576e",
    "brown_banner": "818fa4652145bdef", "cyan_banner": "0db7cc638857ec74",
    "gray_banner": "57c6e63d26da798d", "green_banner": "6248b54f54cbb296",
    "light_blue_banner": "ddc7b580c2fbf4af", "light_gray_banner": "4a3ff735b9e79ce4",
    "lime_banner": "cf21e7daec58d90b", "magenta_banner": "f92c5d30bcd344f0",
    "orange_banner": "09320e04f5f61369", "pink_banner": "07785c4018513b1a",
    "purple_banner": "c592ada531d4efa3", "red_banner": "57709f41b96cd588",
    "white_banner": "44a04ae96f519d4f", "yellow_banner": "35fbdf2cc9122579",
    "blue_marker": "1db139d43c5a4ab2", "frame": "accd477a1f81d4c8",
    "player": "4837ed9f00e31020", "red_marker": "c37b7d8d0070651e",
    "target_point": "70a9e23af0ff0032", "target_x": "8bffb011886c270d", "red_x": "e5ea3a64848b18b5",
    "desert_village": "c66e2bad7deb7ef9", "plains_village": "a342e0473ac023c8",
    "savanna_village": "4f1b1f5e48fed858", "snowy_village": "99be24a0ec2fb88d",
    "taiga_village": "7479912abf832ca7", "jungle_temple": "b93277c5ce960ed8",
    "ocean_monument": "3b6db6c48b4cc89f", "swamp_hut": "de0b77b9b6d9d139",
    "trial_chambers": "43c5e55362b3c6d0", "woodland_mansion": "05b3a2b5d0f4fdb5",
}
_PINS = {("minecraft", _PREFIX + name): value for name, value in _VANILLA.items()}
_PINS["create", _PREFIX + "station"] = "14ff606c8a0cc073"
SUPPORTED = frozenset(_PINS)


def _engrave(name, source, swatches):
    # MapRenderer turns the full 8-unit quad in sixteenths and applies its
    # half-pixel offset. V0 is the +Y edge. Retain the native orientation
    # and all padding, including the asymmetric point at (4, 0).
    side = source.width * 4
    guide = np.asarray(source.resize((side, side), Image.Resampling.NEAREST))
    ink = (guide[..., 3] == 255) & (guide[..., :3] == 0).all(axis=2)
    x, y = _coords(guide)
    steel = _grain(guide, swatches[3], .36)
    brass = _grain(guide, swatches[1], .85)
    line = np.array([11, 21, 24]) + steel[..., None]

    def pin(cx, cy):
        # Countersunk brass at the centre of one outline texel. Keep a dark
        # rim even when the whole icon resolves to only eight screen pixels.
        radius = np.hypot(x-cx, y-cy)
        line[radius < .5] = (33, 20, 14)
        stud = radius < .29
        # At 45 degrees the white X can sample four pins in just twelve
        # outline pixels. Use dark copper there to retain a solid contour.
        metal = (105, 54, 27) if name == "target_x" else (167, 102, 46)
        line[stud] = metal + brass[stud, None]

    if name.endswith("_banner"):
        # Preserve the jet-black border directly against even the darkest dye.
        ink &= (y < 1) | (y >= 6)
        line[(y > .25) & (y < .65)] += (48, 19, 1)
        line[(y >= 6) & (abs(x-4) < .31)] += (63, 32, 8)
        pin(1.5, .5)
        pin(6.5, .5)
    elif name in ("frame", "player", "red_marker", "blue_marker"):
        ink &= y >= 1
        pin(4.5, 6.5)
    elif name == "station":
        # StationMapDecorationRenderer uses a fixed 9-unit quad translated
        # +0.5 X. Its central 3x3 aperture must reveal the map below.
        for cx, cy in ((.5, 4.5), (8.5, 4.5), (4.5, .5), (4.5, 8.5)):
            pin(cx, cy)
    elif name == "target_point":
        ink &= y < 7
        pin(1.5, .5)
        pin(7.5, .5)
    elif name in ("red_x", "target_x"):
        for cx, cy in (((.5, .5), (7.5, .5), (.5, 7.5), (7.5, 6.5)) if name == "red_x"
                       else ((1.5, 1.5), (7.5, 1.5), (1.5, 7.5), (7.5, 7.5))):
            pin(cx, cy)
    else:
        # Architectural symbols. Cut one narrow copper rule into the plinth,
        # interrupted wherever the roof, posts or native openings reach it.
        line[(y > 7.25) & (y < 7.6)] += (71, 28, 4)
        line += np.where((x+y) % 1 < .28, 6, -3)[..., None]

    rgb = guide[..., :3].copy()
    rgb[ink] = np.clip(line[ink], 0, 255).round().astype(np.uint8)
    return Image.fromarray(rgb)


def render(row, data, meta, swatches):
    key = row["Namespace"], row["Texture"]
    if key not in SUPPORTED or meta is not None or row.get("Animated", "False") != "False":
        return None, "unreviewed map decoration"
    if not digest(data).startswith(_PINS[key]):
        return None, "changed marker artwork"
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        source = image.convert("RGBA")
    master = _engrave(key[1].removeprefix(_PREFIX), source, swatches)
    outputs = {}
    for tier in (16, 32, 64):
        side = source.width*tier//16
        tile = master.resize((side, side), Image.Resampling.BOX)
        tile.putalpha(source.getchannel("A").resize(tile.size, Image.Resampling.NEAREST))
        outputs[tier] = png(tile)
    return outputs, "fitted map marker"
