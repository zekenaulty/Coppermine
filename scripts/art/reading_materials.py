"""Fit the Workshop's leather, parchment and brass to the 1.21.1 reading screens."""
from io import BytesIO

import numpy as np
from PIL import Image

from .texture_sheets import digest, png


# Native sheet dimensions and PNG SHA-256 prefixes from the locked client.
_LAYOUT = {
    "gui/book": ((256, 256), "1d4b1788be10f3b0"),
    "gui/advancements/window": ((256, 256), "3ebcf086c611f6f6"),
}
# Preserve the progression from pale sand and end stone to dark red netherrack.
# Each tab has its own ground color, material swatch and amount of native relief.
_GROUNDS = {
    "adventure": ("0d79e2d6fa8b4d40", (220, 199, 151), 7, .85),
    "end": ("773f82a8b65dda7f", (185, 214, 184), 6, .62),
    "husbandry": ("324fa08c758ea228", (143, 95, 59), 4, .68),
    "nether": ("125388f467a64d0e", (106, 49, 38), 0, .75),
    "stone": ("a21cf913ad64be51", (91, 114, 116), 8, .80),
}
for _name, _material in _GROUNDS.items():
    _LAYOUT["gui/advancements/backgrounds/" + _name] = ((16, 16), _material[0])
for _prefix in ("gui/", "gui/inworld_"):
    _LAYOUT[_prefix + "menu_background"] = ((16, 16), "3b44f6dda6042416")
    _LAYOUT[_prefix + "menu_list_background"] = ((16, 16), "f37467f09c7253c3")
    _LAYOUT[_prefix + "header_separator"] = ((32, 2), "31e331cfa74884bb")
    _LAYOUT[_prefix + "footer_separator"] = ((32, 2), "d094e814973e333b")
SUPPORTED = {("minecraft", name) for name in _LAYOUT}


def _grain(swatch, size, repeat=False):
    light = np.asarray(swatch.convert("L").resize(size, Image.Resampling.LANCZOS), dtype=float)
    if repeat:
        # At each join, sample the middle of the same brush. Crossfade before
        # reaching either cut. Both axes travel in their original direction.
        for axis, length in enumerate(light.shape):
            t = (np.arange(length) + .5) / length
            a = np.clip((np.minimum(t, 1-t) - .025) / .22, 0, 1)
            weight = (a*a*(3-2*a)).reshape((-1, 1) if axis == 0 else (1, -1))
            light = weight * light + (1-weight) * np.roll(light, length//2, axis=axis)
    return np.clip((light-light.mean()) / max(6, light.std()), -2, 2)


def _cog(art, x, y, cx, cy, radius):
    # Eight brass teeth, a bevel catching the light and a verdigris glass axle.
    box = (slice(*np.searchsorted(y[:, 0], (cy-6, cy+6))),
           slice(*np.searchsorted(x[0], (cx-6, cx+6))))
    art = art[box]
    dx, dy = x[box]-cx, y[box]-cy
    d = np.hypot(dx, dy) / radius
    teeth = np.cos(8*np.arctan2(dy, dx)) > -.1
    art[d <= 1.1] = (41, 28, 22)
    rim = (d < .78) | (teeth & (d <= 1))
    art[rim] = (180, 95, 39)
    art[rim & (dx+dy <= 0)] = (255, 202, 109)
    art[(d > .53) & (d < .68)] = (249, 173, 76)
    art[d <= .49] = (12, 47, 51)
    art[d <= .26] = (103, 237, 200)


def _book(rgb, x, y, swatches):
    # BookViewScreen and BookEditScreen blit 192x192 at (0, 2). Leave the
    # indicator at y=16, the 114x128 writing area at (36,30) and both arrows clear.
    r, g = rgb[:, :, 0], rgb[:, :, 1]
    leather = _grain(swatches[5], x.shape[::-1])
    paper = _grain(swatches[7], x.shape[::-1])
    art = (r[..., None] - 90) * .48 + (27, 61, 62) + leather[..., None] * 6
    art[r < 42] = (17, 20, 21)
    page = g > 85
    art[page] = rgb[page] * (.99, .95, .86) + paper[page, None] * 2.5
    # Keep the hand-sewn loops on the source spine, picking out the copper thread.
    loops = (r > 130) & ~page
    art[loops] = (r[loops, None]-148) * .96 + (121, 54, 24)
    dx = np.minimum(x-20, 166-x)
    dy = np.minimum(y-1, 181-y)
    rail = (np.minimum(dx, dy) >= 2) & (np.minimum(dx, dy) < 3)
    art[rail] = (175, 101, 48)
    stitch = (dy >= 4) & (dy < 5) & (x % 5 < 3) & (dx > 10)
    art[stitch] = (248, 187, 95)
    distance = abs(x-93)
    art[(y >= 11) & (y < 12) & (distance < 52)] = (195, 142, 79)
    art[(abs(distance-52) + abs(y-11.5)) < 1.7] = (110, 69, 39)
    art[(distance + abs(y-11.5)) < 3] = (155, 91, 38)
    art[(distance + abs(y-11.5)) < 1.6] = (29, 102, 95)
    for cx in (26.5, 159.5):
        for cy in (7.5, 174.5):
            _cog(art, x, y, cx, cy, 4.6)
    return art


def _window(x, y, swatches):
    # AdvancementsScreen blits 252x140. Protect the scroll viewport at (9,18)
    # and the entire title line (fixed #404040 at 8,6, including translated text).
    edge = np.minimum.reduce((x, 252-x, y, 140-y))
    copper = _grain(swatches[0], x.shape[::-1])
    brass = _grain(swatches[1], x.shape[::-1])
    art = (27, 63, 65) + copper[..., None] * 6
    art[edge < 1] = (18, 21, 22)
    art[(edge >= 1) & (edge < 2)] = (247, 178, 88)
    art[(edge >= 2) & (edge < 3)] = (137, 67, 29)
    art[(edge >= 6) & (edge < 8)] = (172, 89, 43)
    art[edge >= 8] = (40, 27, 24)
    title = (y >= 3) & (y < 16) & (x >= 6) & (x < 246)
    art[title] = (238, 205, 150) + brass[title, None] * 5
    art[(y >= 16) & (y < 17) & (x >= 6) & (x < 246)] = (150, 78, 33)
    # Link the central winding wheel to the two bottom corner gears.
    track = (abs(y-135.5) < .5) & (x >= 8) & (x < 244)
    art[track] = (184, 111, 55)
    art[track & (abs(x-126) % 12 < 2)] = (255, 200, 106)
    for cx in (4.5, 247.5):
        for cy in (4.5, 74.5, 135.5):
            _cog(art, x, y, cx, cy, 3.6)
    _cog(art, x, y, 126, 135.5, 4)
    return art


def _finish(source, name, scale, swatches):
    out = np.array(source.resize((source.width*scale, source.height*scale), Image.Resampling.NEAREST))
    # Limit work to sampled UVs, retaining the unused atlas and every shadow byte.
    if name == "gui/book":
        sample = out[:192*scale, :192*scale]
    elif name == "gui/advancements/window":
        sample = out[:140*scale, :252*scale]
    else:
        sample = out
    rgb = sample[:, :, :3]
    y, x = (np.indices(sample.shape[:2]) + .5) / scale
    active = sample[:, :, 3] == 255
    if name == "gui/book":
        art = _book(rgb.astype(float), x, y, swatches)
    elif name == "gui/advancements/window":
        art = _window(x, y, swatches)
    elif "/backgrounds/" in name:
        _, base, slot, power = _GROUNDS[name.split("/")[-1]]
        level = rgb.mean(axis=2)
        tone = (level-level.mean()) * power + 5 * _grain(swatches[slot], x.shape[::-1], True)
        art = base + tone[..., None]
    else:
        # Screen and AbstractSelectionList repeat 32x32 logical fields and 32x2
        # strips. Preserve blend strength, scrolling phase and header/footer polarity.
        active = sample[:, :, 3] > 0
        if name.endswith("_separator"):
            high = sample[:, :, 3] == 51
            art = np.where(high[..., None], (255, 216, 151), (15, 25, 27))
            art[(abs(x-16) < 1) & ~high] = (117, 72, 39)
        else:
            base = (2, 10, 12) if "_list_" in name else (5, 17, 19)
            art = base + _grain(swatches[6], x.shape[::-1], True)[..., None] * 1.5
    rgb[active] = np.clip(art[active].round(), 0, 255).astype(np.uint8)
    return png(Image.fromarray(out))


def render(row, data, meta, swatches):
    name = row["Texture"]
    if ((row["Namespace"], name) not in SUPPORTED or row["Category"] != "gui"
            or meta is not None or row["Animated"] != "False"):
        return None, "Unreviewed or dynamic reading surface"
    size, prefix = _LAYOUT[name]
    if (not row["SHA-256"].startswith(prefix) or digest(data) != row["SHA-256"]
            or (int(row["Width"]), int(row["Height"])) != size):
        return None, "Changed reading surface"
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.size != size or image.is_animated:
            return None, "Changed reading layout"
        source = image.convert("RGBA")
    method = ("workshop-panel" if size == (256, 256) else
              "workshop-trim" if size == (32, 2) else "workshop-backdrop")
    return {tier: _finish(source, name, tier//16, swatches) for tier in (16, 32, 64)}, method
