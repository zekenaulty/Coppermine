"""Workshop enamel and instrument rims on Minecraft Java 1.21.1 menu controls."""
from io import BytesIO

import numpy as np
from PIL import Image

from .furniture_materials import _coords, _grain
from .texture_sheets import digest, png


_MENU = "gui/container/gamemode_switcher"
_PINS = {
    _MENU: "6970b7682c9c9d24",
    "gui/sprites/spectator/scroll_left": "48a6c72a8b5e2f45",
    "gui/sprites/spectator/scroll_right": "d37b28319363d7da",
    "gui/sprites/spectator/close": "26200d68dc94a93f",
    "gui/sprites/spectator/teleport_to_player": "8dec8c205e9d434b",
    "gui/sprites/spectator/teleport_to_team": "ba4d97f565d83a96",
}
SUPPORTED = frozenset(("minecraft", name) for name in _PINS)


def _switcher(rgb, swatches):
    # GameModeSwitcherScreen still blits 125x75 from this 128-square sheet.
    # Text starts at y=7 and 63. The 26-square slots at (3+31i,27) and
    # selection overlay are separate sprites. Keep the translucent tray native.
    x, y = _coords(rgb)
    title = rgb[..., 0] == 33
    frame = rgb[..., 0] == 85
    grain = _grain(rgb, swatches[2], .6)
    rgb[title] = (16, 40, 44) + .32*grain[title, None]
    dx, dy = np.minimum(x, 125-x), np.minimum(y, 22-y)
    rim = np.minimum(dx, dy)
    rgb[frame] = (155, 86, 44) + grain[frame, None]
    rgb[frame & (rim < 1.8)] += (58, 58, 27)
    rgb[frame & (rim > 2.5)] *= .60
    # Flush pins and a pair of cut turquoise gauges sit entirely on the rim.
    pin = np.hypot(dx-3, dy-2.4)
    rgb[frame & (pin < 1.2)] = (61, 39, 24)
    rgb[frame & (pin < .72)] = (255, 215, 124)
    gauge = abs(x-62.5) + abs(dy-2)*3
    rgb[frame & (gauge < 6)] = (23, 65, 66)
    rgb[frame & (gauge < 3.8)] = (102, 225, 197)


def _glyph(rgb, role, swatches):
    # SpectatorGui multiplies all three channels by 1 or .25, with its own
    # fade alpha. The hotbar and key labels are painted independently.
    if role == "scroll_right":
        rgb = rgb[:, ::-1]
    x, y = _coords(rgb)
    if role.startswith("scroll_"):
        # Match both the seven-pixel arrow and its asymmetric slot padding.
        tone = rgb[..., 0].copy()
        rgb[tone == 55] = (99, 53, 28)
        rgb[tone == 139] = (214, 144, 66)
        rgb[tone == 255] = (255, 239, 177)
        rgb[tone > 0] += _grain(rgb, swatches[1], .55)[tone > 0, None]
        pivot = np.hypot(x-5.55, y-7.4)
        rgb[pivot < 1.2] = (22, 66, 68)
        rgb[pivot < .76] = (101, 235, 208)
    elif role == "close":
        # Red enamel on the original exclusion sign, including the diagonal.
        red, green = rgb[..., 0].copy(), rgb[..., 1].copy()
        rgb[:] = (238, 47, 30)
        rgb[red < 201] = (166, 26, 19)
        rgb[green > 40] = (254, 118, 81)
        rgb[green > 100] = (255, 170, 110)
        rgb += _grain(rgb, swatches[0], .5)[..., None]
    else:
        # These are category emblems. PlayerMenuItem and TeamSelectionItem
        # render live faces separately. Restrict the bezel to pearl pixels
        # behind the authored face and the red, green and blue team borders.
        team = role == "teleport_to_team"
        pearl = ((x < 4) | (y < 5)) & (y < 11) if team else ((x < 5) | (y < 6))
        r = np.hypot(x-7.5, y-7.5)
        rgb[pearl] += (-12, 8, 20) + _grain(rgb, swatches[6], .45)[pearl, None]
        rgb[pearl & (r > 4.8) & (r < 5.9)] = (158, 86, 38)
        rgb[pearl & (r > 5.1) & (r < 5.65)] = (251, 191, 102)


def render(row, data, meta, swatches):
    name = row["Texture"]
    if ((row["Namespace"], name) not in SUPPORTED or row["Category"] != "gui"
            or meta is not None or row["Animated"] != "False"):
        return None, "Unreviewed or dynamic spectator control"
    size = (128, 128) if name == _MENU else (16, 16)
    if (not row["SHA-256"].startswith(_PINS[name]) or digest(data) != row["SHA-256"]
            or (int(row["Width"]), int(row["Height"])) != size):
        return None, "Changed spectator source"
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.size != size or image.is_animated:
            return None, "Changed spectator layout"
        source = image.convert("RGBA")
    guide = np.asarray(source.resize((size[0]*4, size[1]*4), Image.Resampling.NEAREST))
    rgb = guide[..., :3].astype(float)
    if name == _MENU:
        _switcher(rgb, swatches)
    else:
        _glyph(rgb, name.rsplit("/", 1)[1], swatches)
    keep = guide[..., 3] != 255
    rgb[keep] = guide[keep, :3]
    master = Image.fromarray(np.clip(rgb.round(), 0, 255).astype(np.uint8))
    outputs = {}
    for tier in (16, 32, 64):
        dims = size[0]*tier//16, size[1]*tier//16
        result = master.resize(dims, Image.Resampling.BOX)
        result.putalpha(source.getchannel("A").resize(dims, Image.Resampling.NEAREST))
        outputs[tier] = png(result)
    return outputs, "workshop-spectator"
