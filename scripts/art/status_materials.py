"""Register Workshop metal, enamel and paper to verified 1.21.1 status sprites."""
from io import BytesIO

import numpy as np
from PIL import Image

from .collection_render import materialize
from .texture_sheets import digest, png


# Exact dimensions and SHA-256 prefixes of the reviewed native PNGs. List arrows
# live on 32px padded sheets: their position distinguishes select, move and join.
_LAYOUT = {
    "container/beacon/cancel": ((18, 18), "f4487bc09fe5a715"),
    "container/beacon/confirm": ((18, 18), "e9e71cd9f86e5a3a"),
    "container/brewing_stand/fuel_length": ((18, 4), "1fe417e8197b1483"),
    "container/cartography_table/duplicated_map": ((50, 66), "f1d51915e33eeb50"),
    "container/cartography_table/locked": ((10, 14), "216bd42fad35ffc1"),
    "container/cartography_table/map": ((66, 66), "50124a95e7f0553e"),
    "container/cartography_table/scaled_map": ((66, 66), "a35688f02ffc3b37"),
    "container/crafter/powered_redstone": ((16, 16), "4f05cb40d15fb3c8"),
    "container/crafter/unpowered_redstone": ((16, 16), "e5c5b952c1f66d8a"),
    "container/enchanting_table/level_1": ((16, 16), "9e803b636672c728"),
    "container/enchanting_table/level_1_disabled": ((16, 16), "c8580cb8becd3601"),
    "container/enchanting_table/level_2": ((16, 16), "7e4d7d4f92dc3a76"),
    "container/enchanting_table/level_2_disabled": ((16, 16), "11d4bd79029c5448"),
    "container/enchanting_table/level_3": ((16, 16), "793ad69acb1fa929"),
    "container/enchanting_table/level_3_disabled": ((16, 16), "c5635bf4575d9736"),
    "container/villager/discount_strikethrough": ((9, 2), "cda0a45e8300a511"),
    "icon/accessibility": ((15, 15), "283e131a45b0358e"),
    "icon/chat_modified": ((9, 9), "5fa1b5b75f7a26c5"),
    "icon/checkmark": ((9, 8), "072a638d70bb3d7b"),
    "icon/draft_report": ((15, 15), "d9ab8fb9acd12018"),
    "icon/info": ((20, 20), "8a58d506c9fb1c34"),
    "icon/invite": ((14, 14), "7a09e64f21c295c7"),
    "icon/language": ((15, 15), "bcbded8f5ce71171"),
    "icon/link": ((15, 15), "7797433591cd7b91"),
    "icon/link_highlighted": ((15, 15), "5b7c459bafa259f4"),
    "icon/news": ((14, 14), "59cf4de138c8efb5"),
    "icon/ping_1": ((10, 8), "cf16ebf324d8406a"),
    "icon/ping_2": ((10, 8), "a0a8ae2c4d169362"),
    "icon/ping_3": ((10, 8), "3d4986b310a1a750"),
    "icon/ping_4": ((10, 8), "132df1226895674d"),
    "icon/ping_5": ((10, 8), "2cf7bc87a1f04389"),
    "icon/ping_unknown": ((10, 8), "fd0c11f37addf195"),
    "icon/search": ((12, 12), "7be0ff7ab3088e1b"),
    "icon/unseen_notification": ((10, 10), "afe71e9d4a1d7375"),
    "icon/video_link": ((15, 15), "821bd681f589f0a9"),
    "icon/video_link_highlighted": ((15, 15), "b8023c5a9cba6801"),
    "notification/1": ((8, 8), "156b06ea247b52dd"),
    "notification/2": ((8, 8), "ee89e352f448deab"),
    "notification/3": ((8, 8), "59143042f3dbeebe"),
    "notification/4": ((8, 8), "fb59f718777ec7b9"),
    "notification/5": ((8, 8), "26742fb315b498c9"),
    "notification/more": ((8, 8), "b7f0326f38b221d1"),
    "pending_invite/accept": ((18, 18), "a0084cfc7f8e697b"),
    "pending_invite/accept_highlighted": ((18, 18), "8aa2e1b25cae1072"),
    "pending_invite/reject": ((18, 18), "ab64e3bc7c051843"),
    "pending_invite/reject_highlighted": ((18, 18), "8f6bb3cd1b3f7f66"),
    "server_list/incompatible": ((10, 8), "fd0c11f37addf195"),
    "server_list/join": ((32, 32), "64062e626a6ec2db"),
    "server_list/join_highlighted": ((32, 32), "929c71f6ed1cfc19"),
    "server_list/move_down": ((32, 32), "a680c288103fda6c"),
    "server_list/move_down_highlighted": ((32, 32), "eab5d555fd97c18f"),
    "server_list/move_up": ((32, 32), "2e13b676f3890dec"),
    "server_list/move_up_highlighted": ((32, 32), "a5833b61fe2f67c8"),
    "server_list/ping_1": ((10, 8), "cf16ebf324d8406a"),
    "server_list/ping_2": ((10, 8), "a0a8ae2c4d169362"),
    "server_list/ping_3": ((10, 8), "3d4986b310a1a750"),
    "server_list/ping_4": ((10, 8), "132df1226895674d"),
    "server_list/ping_5": ((10, 8), "2cf7bc87a1f04389"),
    "server_list/pinging_1": ((10, 8), "256c40cf69079ce4"),
    "server_list/pinging_2": ((10, 8), "4a598781af2d6f76"),
    "server_list/pinging_3": ((10, 8), "0d1b38f8f8d8bb10"),
    "server_list/pinging_4": ((10, 8), "6f36c4decdbe02f0"),
    "server_list/pinging_5": ((10, 8), "7d9f58ce264bcd48"),
    "server_list/unreachable": ((10, 8), "fd0c11f37addf195"),
    "social_interactions/mute_button": ((20, 20), "c26dfcd98056eba4"),
    "social_interactions/mute_button_highlighted": ((20, 20), "f18d19aed6286aab"),
    "social_interactions/report_button": ((20, 20), "265a2ade863e67d6"),
    "social_interactions/report_button_disabled": ((20, 20), "c1921b8a8732b2ba"),
    "social_interactions/report_button_highlighted": ((20, 20), "48c869a9293d819d"),
    "social_interactions/unmute_button": ((20, 20), "6bc93fa8b5999348"),
    "social_interactions/unmute_button_highlighted": ((20, 20), "08a178c06ffa0461"),
    "statistics/block_mined": ((18, 18), "aaac93d820bf13cb"),
    "statistics/header": ((18, 18), "01d56ba532d1cf49"),
    "statistics/item_broken": ((18, 18), "c777282187073739"),
    "statistics/item_crafted": ((18, 18), "d044acdd346a5823"),
    "statistics/item_dropped": ((18, 18), "7453f0fd76d3076a"),
    "statistics/item_picked_up": ((18, 18), "2455161a0aa1ca7d"),
    "statistics/item_used": ((18, 18), "caf9f3aef911d5c3"),
    "statistics/sort_down": ((18, 18), "81fa7d2e9da67952"),
    "statistics/sort_up": ((18, 18), "9798119120b1044a"),
    "toast/mouse": ((20, 20), "fedd06dab0b59e0b"),
    "toast/movement_keys": ((20, 20), "1a617af0b703325f"),
    "toast/recipe_book": ((20, 20), "6591374aa8b8784c"),
    "toast/right_click": ((20, 20), "893a06d5345cbf43"),
    "toast/social_interactions": ((20, 20), "7fb1843cd3cb389f"),
    "toast/system": ((160, 32), "4e2a0fa4ef3dbfd3"),
    "toast/tree": ((20, 20), "bdc3be9ee4eb84d9"),
    "toast/wooden_planks": ((20, 20), "43d5603309de030c"),
    "transferable_list/move_down": ((32, 32), "6fa9ab6289857822"),
    "transferable_list/move_down_highlighted": ((32, 32), "3a8e8449ee65aaf2"),
    "transferable_list/move_up": ((32, 32), "e56b1e0b6c1ad2e5"),
    "transferable_list/move_up_highlighted": ((32, 32), "0e2a2b84c09aafb5"),
    "transferable_list/select": ((32, 32), "6ce6d82825f70534"),
    "transferable_list/select_highlighted": ((32, 32), "6f3c5906c14f0908"),
    "transferable_list/unselect": ((32, 32), "26acbc34ae778e50"),
    "transferable_list/unselect_highlighted": ((32, 32), "cbbb45b0dc5ebe18"),
    "world_list/error": ((32, 32), "7ed54555d3d9f13e"),
    "world_list/error_highlighted": ((32, 32), "44a379bf50ef7a09"),
    "world_list/join": ((32, 32), "8dc78f00e0245d2c"),
    "world_list/join_highlighted": ((32, 32), "54a4da2f439a7c1e"),
    "world_list/marked_join": ((32, 32), "7ab4768f182fe108"),
    "world_list/marked_join_highlighted": ((32, 32), "64e291e787a4dd53"),
    "world_list/warning": ((32, 32), "1edb7867851049e7"),
    "world_list/warning_highlighted": ((32, 32), "0c7dac7d47a8f4c6"),
}
SUPPORTED = {("minecraft", "gui/sprites/" + n) for n in _LAYOUT}

# Plain brass, selected turquoise, error red and caution amber have distinct
# inlays. Keep the warning glyph shape and its separate highlighted state.
_ARROWS = {
    "000000": "10171a", "373737": "673b24", "8b8b8b": "d19350", "ffffff": "ffeab5",
    "00073e": "0c3238", "343e75": "146b6d", "8892c9": "54d8bf", "fcffff": "ecfff5",
    "501a1a": "46191b", "802a2a": "942c26", "ff5555": "ff6552",
    "3c2700": "3c220f", "6b4700": "88401d", "ffaa00": "ffb331",
}
# The tab list and multiplayer screen share the five live strengths and the
# red cross. The animated search uses a different blue lamp at every step.
_PING = {
    "5b5b5b": "597376", "383838": "273d43", "00ff21": "59ff84", "00870f": "117636",
    "004eff": "4babff", "002982": "174586", "ff0000": "ff4340", "820000": "8c1819",
}
_SEAL = {
    "b90f0f": "a61c25", "9d0d0d": "801b21", "740a0a": "4e1516", "8c0b0b": "672221",
    "d22323": "aa2721", "dd3232": "b23522", "e4b9b9": "fff0b6", "eabdbd": "fff6cf",
    "ecc0c0": "fff9d4",
}
_PAPER = {"d6be96": "efd39e", "99876c": "a96639", "373737": "473022"}
# SystemToast.renderBackgroundRow reuses 64px spans and middle rows. A flat
# field preserves arbitrary joins, the yellow title and the white body at x=18.
_NOTICE = {"082c4c": "112e34", "286485": "b56b36", "000000": "0a181c"}


def _remap(rgb, inks):
    result = rgb.copy()
    for old, new in inks.items():
        result[(rgb == list(bytes.fromhex(old))).all(axis=2)] = list(bytes.fromhex(new))
    return result


def _ramp(level, colors):
    steps = np.linspace(0, 255, len(colors))
    return np.stack([np.interp(level, steps, channel) for channel in np.array(colors).T], axis=2)


def _inks(name, rgb):
    group, label = name.split("/", 1)
    if label.startswith(("ping_", "pinging_")) or name in ("server_list/incompatible", "server_list/unreachable"):
        return _remap(rgb, _PING)
    if group in ("server_list", "world_list", "transferable_list") or name.startswith("statistics/sort_"):
        return _remap(rgb, _ARROWS)
    if group == "notification":
        return _remap(rgb, _SEAL)
    if name == "toast/system":
        result = _remap(rgb, _NOTICE)
        # The top, bottom and two side caps never enter the repeated center.
        # Keep both long rails uniform so every clipped run ends with a clean join.
        y, x = np.indices(rgb.shape[:2])
        dx, dy = np.minimum(x, 159-x), np.minimum(y, 31-y)
        rail = (rgb == (40, 100, 133)).all(axis=2)
        result[rail & ((y == 1) | (x == 1))] = (245, 175, 89)
        result[rail & (dx < 3) & (dy < 3)] = (98, 221, 191)
        return result
    if name == "statistics/header":
        return _remap(rgb, {"ffffff": "ffdf96", "8b8b8b": "a6bcb6", "373737": "462f25"})
    if name == "icon/info":
        return _remap(rgb, {"129ed9": "085a69", "fff9f9": "fff5d6"})
    if label.startswith("cartography_table/") and not label.endswith("/locked"):
        # CartographyTableScreen draws live content separately. The dashed
        # scaling guide, black crop and duplicate-page folds remain in place.
        return _remap(rgb, _PAPER)

    art = rgb.astype(float)
    r, g, b = art.transpose(2, 0, 1)
    if group == "pending_invite" or label.startswith("beacon/"):
        # The selected invite icons are *darker*. Use one monotonic transfer
        # for each signal so the hover polarity cannot be lost.
        if "accept" in label or label.endswith("confirm"):
            return g[..., None] * (.23, 1.13, .51) + (3, 0, 3)
        return r[..., None] * (1.15, .27, .18) + (0, 3, 3)
    if label.startswith("crafter/"):
        if label.endswith("/powered_redstone"):
            return r[..., None] * (1, .18, .09)
        return r[..., None] * (.78, .95, .97)
    if label.startswith("enchanting_table/"):
        # Keep the green experience gem and separate disabled numeral.
        bronze = (r > g) & (g < 120)
        if label.endswith("_disabled"):
            art[bronze] *= (1.18, 1.16, .94)
        else:
            art[bronze] += (26, 4, 1)
            art[(r > 150) & (g > 150)] += (17, -3, 12)
        return art
    if label == "brewing_stand/fuel_length":
        # BrewingStandScreen draws only the first n columns. No fixed end cap.
        return art * (1.06, .90, 1.10) + (2, 0, 12)
    if label == "villager/discount_strikethrough":
        return _remap(rgb, {"ba370f": "d44922", "373737": "3d1c17"})
    if label == "cartography_table/locked":
        return _ramp(r, [(17, 24, 25), (75, 41, 25), (173, 88, 33), (236, 167, 71), (255, 235, 162)])
    if group == "social_interactions":
        # Only the steel backplate. Leave the colored slash, speech bubble,
        # warning and the white hover rim exactly as drawn.
        iron = _ramp(r, [(14, 22, 26), (38, 53, 56), (52, 96, 96), (200, 150, 82), (255, 255, 255)])
        if label.endswith("_disabled"):
            iron[r == 103] = (133, 146, 140)
        return np.where(((r == g) & (g == b) & (r < 255))[..., None], iron, art)

    # Tutorial and statistics miniatures. Give steel fittings a warm glint,
    # retaining colored material cues, key labels and the active red mouse key.
    metal = _ramp(r, [(10, 21, 25), (39, 54, 57), (124, 87, 53), (227, 167, 89), (255, 244, 199)])
    neutral = np.ptp(art, axis=2) <= 9
    result = np.where(neutral[..., None], metal, art)
    if name in ("toast/tree", "toast/wooden_planks") or group == "statistics":
        wood = (r > g) & (g > b+8)
        result[wood] = art[wood] * (1.12, .99, .91)
        leaves = (g > r+20) & (g > b+20)
        result[leaves] += (5, 7, 18)
    elif name in ("icon/link", "icon/link_highlighted", "icon/checkmark"):
        result[~neutral] *= (1, 1.04, .97)
        result[~neutral] += (14, 9, 10)
    elif name == "toast/social_interactions":
        result[~neutral] *= (.80, 1, .92)
    elif name == "icon/unseen_notification":
        result[r > 100] *= (1.07, 1.08, .85)
    elif name == "icon/news":
        result[r < 100] = (20, 56, 61)
    return result


def render(row, data, meta, swatches):
    key = row["Namespace"], row["Texture"]
    if key not in SUPPORTED or row["Category"] != "gui" or meta is not None or row["Animated"] != "False":
        return None, "Unreviewed or dynamic status sprite"
    name = key[1].removeprefix("gui/sprites/")
    size, pin = _LAYOUT[name]
    if (not row["SHA-256"].startswith(pin) or digest(data) != row["SHA-256"]
            or (int(row["Width"]), int(row["Height"])) != size):
        return None, "Changed status sprite"
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.size != size or image.is_animated:
            return None, "Changed status layout"
        source = image.convert("RGBA")
    native = np.asarray(source)
    colors = np.clip(_inks(name, native[:, :, :3]).round(), 0, 255).astype(np.uint8)
    ink = (native[:, :, 3] == 255) & (colors != native[:, :, :3]).any(axis=2)
    if not ink.any():
        return None, "Unrecognized status inks"
    enamel = Image.fromarray(colors).convert("RGBA")
    outputs = {}
    for tier in (16, 32, 64):
        k = tier//16
        dims = source.width*k, source.height*k
        result = np.array(source.resize(dims, Image.Resampling.NEAREST))
        mask = ink.repeat(k, 0).repeat(k, 1)
        base = np.asarray(enamel.resize(dims, Image.Resampling.NEAREST))[mask, :3].astype(int)
        if name != "toast/system":
            grain = materialize(enamel, dims, swatches, atlas=True, ui=True)
            # A single highlighted texel may be a digit or a status lamp.
            base += np.clip(np.asarray(grain)[mask, :3] - base, -5, 5)
        result[mask, :3] = base
        outputs[tier] = png(Image.fromarray(result))
    return outputs, "workshop-status"
