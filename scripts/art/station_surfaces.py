"""Preserve the station illustrations and register workshop hardware to the 1.21.1 HUD."""
from io import BytesIO
from itertools import product

import numpy as np
from PIL import Image, ImageDraw

from .collection_render import materialize
from .interface_materials import PLATE
from .texture_sheets import digest, png


STATIONS = """artisan assembly chute column coordinator crew engine funnel furnace garden gardener
              grid kiln mixer navigation orders plant ports press quarry smelt tooling watch watermill""".split()
# The recovered plates are final at every tier. Ports and watch regained 22
# rows apiece and use square side margins to keep the wheel and dial round.
FINISHED = {
    "coordinator": "e9ce621aa58f0314e41f4c36c23d0570388d054a7b5587e0c034ac6007910b94",
    "grid": "07678c26fc0a4a5bf428ec8622df2a522bf901117e3b8c5369c1ce24e3d1b044",
    "navigation": "49de21fb13533b7dec9f97f44625b282735dcaf1813ba75a1f7b95f04fc82dd5",
    "ports": "cda91fcba3b327d9aaf7d9c2b464348bdb6b4b353f0d8d914acf1ad088a4d2fc",
    "tooling": "0a8164eace93c41906255376289dae37740ecdce29dda2973a295bc2bd4fab8e",
    "watch": "cfe7c4daef31fdea8dda592f7a7850134077c662c7e1d1d98c51570a2a2b54fb",
}
ORIGINAL_192 = {
    "ports": "bc980d3f2c5723039d3ea4a9e43a6eba82114af52fe64376bfa7642324d0c7fc",
    "watch": "9ad4bdada29eef33717e0ef47efb7d04d7f910e5ba58492dc4334da2413ad69d",
}
# First row of the neighbouring illustration. Only these exact plates have reviewed crops.
REPAIRS = {
    "coordinator": (170, "70e7a68b4aaede2e0b1eeea77b3067da7718ee17cf3f338fc21d19d3195a7186"),
    "grid": (180, "bc518bb294dc6cc252c8c5d644b5e4eff1ce427254b94bef99139f0b2aec7838"),
    "navigation": (170, "ca5bdc8ec3d5ded2fd56a42137942b3670f570427d26c406ca6dd9fb5a5a0768"),
    "tooling": (180, "72173d91ea9977a758ec8f9a7cdcb6fef90591c4532f21bb2daa31e0b615b8d1"),
}
SIZES = {("coppermine", "gui/station/" + name): (214, 214) if name in ORIGINAL_192 else (192, 192)
         for name in STATIONS}


def _sprites(size, names):
    for name in names:
        SIZES["minecraft", "gui/sprites/" + name] = size


# Fixed-size quads only. Crosshair inversion and boss-bar notch masks stay game-owned.
_sprites((9, 9), ("hud/heart/" + "".join(parts) for parts in product(
    ("", "absorbing_", "frozen_", "poisoned_", "withered_"), ("", "hardcore_"),
    ("full", "half"), ("", "_blinking"))))
_sprites((9, 9), ("hud/" + s for s in """
    heart/container heart/container_blinking heart/container_hardcore heart/container_hardcore_blinking
    heart/vehicle_container heart/vehicle_full heart/vehicle_half air air_bursting armor_empty armor_full armor_half
    food_empty food_empty_hunger food_full food_full_hunger food_half food_half_hunger""".split()))
_sprites((182, 5), (f"boss_bar/{color}_{state}" for color in "blue green pink purple red white yellow".split()
                    for state in ("background", "progress")))
_sprites((182, 5), ("hud/" + name for name in (
    "experience_bar_background", "experience_bar_progress", "jump_bar_background",
    "jump_bar_progress", "jump_bar_cooldown")))
_sprites((182, 22), ["hud/hotbar"])
_sprites((24, 23), ["hud/hotbar_selection"])
_sprites((29, 24), ["hud/hotbar_offhand_left", "hud/hotbar_offhand_right"])
_sprites((18, 18), ["hud/hotbar_attack_indicator_background", "hud/hotbar_attack_indicator_progress"])
_sprites((24, 24), ["hud/effect_background", "hud/effect_background_ambient"])
_sprites((26, 26), ["gamemode_switcher/selection", "gamemode_switcher/slot"])
_sprites((20, 20), ("widget/" + lock + "_button" + state for lock in ("locked", "unlocked")
                    for state in ("", "_disabled", "_highlighted")))
_sprites((23, 13), ("widget/page_" + direction + state for direction in ("forward", "backward")
                    for state in ("", "_highlighted")))
_sprites((80, 80), ["widget/slot_frame"])
for state in ("obtained", "unobtained"):
    _sprites((200, 26), ["advancements/box_" + state])
    _sprites((26, 26), ("advancements/" + frame + "_frame_" + state for frame in ("challenge", "goal", "task")))
for machine in ("furnace", "blast_furnace", "smoker"):
    _sprites((24, 16), [f"container/{machine}/burn_progress"])
    _sprites((14, 14), [f"container/{machine}/lit_progress"])
for size, slots in {
    (28, 21): "anvil/error smithing/error grindstone/error cartography_table/error villager/out_of_stock",
    (110, 16): "anvil/text_field anvil/text_field_disabled",
    (22, 22): "beacon/button beacon/button_disabled beacon/button_highlighted beacon/button_selected",
    (9, 28): "brewing_stand/brew_progress", (12, 29): "brewing_stand/bubbles",
    (18, 20): "bundle/blocked_slot",
    (18, 18): "horse/armor_slot horse/llama_armor_slot horse/saddle_slot crafter/disabled_slot",
    (108, 19): "enchanting_table/enchantment_slot enchanting_table/enchantment_slot_disabled "
               "enchanting_table/enchantment_slot_highlighted",
    (120, 32): "inventory/effect_background_large", (32, 32): "inventory/effect_background_small",
    (16, 16): "loom/banner_slot loom/dye_slot loom/pattern_slot",
    (14, 14): "loom/pattern loom/pattern_highlighted loom/pattern_selected",
    (16, 18): "stonecutter/recipe stonecutter/recipe_highlighted stonecutter/recipe_selected",
    (102, 5): "villager/experience_bar_background villager/experience_bar_current villager/experience_bar_result",
    (10, 9): "villager/trade_arrow villager/trade_arrow_out_of_stock",
}.items():
    _sprites(size, ("container/" + s for s in slots.split()))
SUPPORTED = set(SIZES)


def _repair(source, name, start, swatches):
    # StationArt draws both a centered crop and a square portrait. Leave the entire
    # subject in place. Finish the exposed bottom edge with a flush brass inlay.
    rail = Image.new("RGB", (192, 192 - start), "#133638")
    draw = ImageDraw.Draw(rail)
    h = rail.height
    for y, ink in ((0, "#231b18"), (1, "#fac878"), (2, "#985027"), (h-2, "#92502b"), (h-1, "#201b16")):
        draw.line((0, y, 191, y), ink)
    draw.line((8, h//2, 183, h//2), "#b7763d")
    # Mirror the coordinator's five bulbs, the three grid nodes, compass or bench rivets.
    centers = {"coordinator": (72, 84, 96, 108, 120), "grid": (86, 96, 106),
               "navigation": (96,), "tooling": (90, 102)}
    for x in (7, *centers[name], 184):
        y = h//2
        radius = 8 if name == "navigation" and x == 96 else 4
        draw.polygon([(x-4, y), (x, y-radius), (x+4, y), (x, y+radius)], "#d8974e", "#522d21")
        draw.rectangle((x-1, y-1, x+1, y+1), "#52d8c4" if name != "coordinator" else "#ffeb92")
    source.paste(materialize(rail.convert("RGBA"), rail.size, swatches, atlas=True, ui=True), (0, start))
    return png(source)


# Match the container panels' neutral inks. Never remap a warning, flame or disabled redstone signal.
INKS = {**PLATE, "686868": "a86539", "7c7c7c": "29494c", "b2b2b2": "bb9466",
        "494949": "454743", "2d2d2d": "1d2d31", "7778a0": "39877d", "cfd0f7": "86e6d3",
        "373860": "173c42", "a09172": "456969", "e0ca9f": "ffda8e", "544c3b": "192f36",
        "4e4737": "384843", "6d634d": "826954", "29251c": "152426", "51493a": "303f40",
        "332e24": "242f30", "211d17": "132226", "6b614c": "94613b", "b688ae": "279889",
        "fab9ef": "94f9d1", "654c61": "163c3a", "212121": "142d32", "000000": "101820",
        "00a8a8": "4bdbc0", "005454": "125e62", "b98f2c": "bf7332", "aa7e0f": "af6828",
        "dba213": "ffca70", "493606": "63321c", "036a96": "226265", "0489c1": "429295", "012e40": "163739"}


def _hardware(rgb, alpha, name, scale):
    # Hammered rails around the original translucent wells. Selection gets brighter
    # enamel and lights at the four corners, outside the 16x16 inventory cell.
    selected = name.endswith(("selection", "_highlighted"))
    if name.startswith("widget/page_"):
        # Page turns sit on pale paper, including on hover.
        ramp = ("471b14", "90351c", "c74b26", "da682e", "f5963b") if selected else (
            "131d20", "153739", "1b4242", "235050", "367570")
    elif selected:
        ramp = ("101d22", "295952", "47bba8", "ffe29a", "fffadd")
    elif name.endswith("_disabled"):
        ramp = ("101a20", "243135", "394446", "7a7567", "a9a08a")
    else:
        ramp = ("17171b", "683b26", "ba7341", "efac65", "ffda8c")
    steps = np.array([list(bytes.fromhex(v)) for v in ramp])
    level = rgb.mean(axis=2)
    art = np.stack([np.interp(level, (0, 67, 112, 158, 231), channel) for channel in steps.T], axis=2)
    if name.startswith("hud/hotbar"):
        art[(alpha >= 180) & (alpha <= 190)] = (20, 49, 51)
    h, w = alpha.shape
    y, x = np.indices((h, w))
    x, y = (x+.5)/scale, (y+.5)/scale
    if name == "hud/hotbar":
        # The eight 4px separators land between adjacent slots at a pitch of 20.
        dx = np.abs((x-1+10) % 20-10)
        dy = np.abs(np.minimum(y, 22-y)-3.5)
        art[dx+dy < 1.55] = (70, 41, 27)
        art[dx+dy < .95] = (87, 213, 185)
    elif name == "hud/hotbar_selection":
        distance = abs(np.minimum(x, 24-x)-2.5) + abs(np.minimum(y, 23-y)-2.5)
        art[distance < 1.7] = (255, 245, 180)
    return art.astype(np.uint8)


def _enchantment(colors, name, scale):
    # EnchantmentScreen paints its own text. Brown runes turn yellow on
    # hover, while unavailable offers use dark brown and half-bright green.
    # Keep the existing bevel, with a quieter grain inside the writing area.
    disabled = name.endswith("_disabled")
    if disabled:
        paper, price, trim = (177, 181, 169), (252, 250, 242), (104, 106, 96)
    elif name.endswith("_highlighted"):
        paper, price, trim = (22, 72, 70), (13, 41, 44), (118, 237, 198)
    else:
        paper, price, trim = (253, 234, 191), (23, 47, 49), (170, 103, 46)
    y, x = np.indices(colors.shape[:2]) // scale
    body = (x > 0) & (x < 107) & (y > 0) & (y < 18)
    grain = colors[..., 1].astype(float)
    grain = np.clip((grain - np.median(grain[body]))*.55, -6, 6)
    paint = colors.copy()
    # The level sprite starts at (1,1) and occupies 16x16. Make room for
    # the dark disabled level art even when there is no cost to display.
    if disabled:
        paint[body] = (172, 174, 157) + grain[body, None]
    paint[body & (x == 18)] = trim
    sheet = body & (x >= 19)
    paint[sheet] = np.clip(paper + grain[sheet, None], 0, 255)
    # EnchantmentNames trims the first line to 86 minus the price width.
    # The runes occupy y=2..8. Reserve only the lower-right corner for
    # right-aligned levels ending at x=106, including the digit shadows.
    edge = 90 + np.maximum(0, 12-y)
    pocket = sheet & (y >= 9) & (x >= edge)
    paint[pocket] = price + .4*grain[pocket, None]
    paint[sheet & (y >= 9) & (x == edge-1)] = trim
    return paint


def _enamel(rgb, alpha, bar):
    # Retain the state colors (poison, frost, absorption, cooldown, boss hue) and
    # give the existing silhouettes a lit upper edge. Never expand half-heart fills.
    art = rgb.astype(float)
    if bar:
        scale = len(art)//5
        art[:scale] = .35*art[:scale] + (61, 38, 24)
        art[-scale:] = .4*art[-scale:] + (21, 16, 18)
        art[scale:scale+1] = .86*art[scale:scale+1] + (35, 32, 21)
        art[3*scale:4*scale] *= .86
    else:
        art[(rgb == 0).all(axis=2)] = (15, 22, 25)
        art[(rgb == 40).all(axis=2)] = (39, 60, 61)
        art[(rgb == (184, 185, 196)).all(axis=2)] = (219, 173, 98)
        # Round the enamel across the full slot, so a clipped half keeps the same lighting.
        y, x = np.indices(alpha.shape)
        lens = np.exp(-((x/alpha.shape[1]-.34)**2 + (y/alpha.shape[0]-.25)**2)*23)
        art += lens[:, :, None] * (22, 19, 15)
        opaque = np.pad(alpha > 127, 1)
        light = ~opaque[:-2, 1:-1] | ~opaque[1:-1, :-2]
        shade = ~opaque[2:, 1:-1] | ~opaque[1:-1, 2:]
        art[light] = .81*art[light] + (46, 40, 29)
        art[shade] *= .79
    return np.clip(art, 0, 255).astype(np.uint8)


def render(row, data, meta, swatches):
    key = row["Namespace"], row["Texture"]
    if key not in SUPPORTED or row["Category"] != "gui" or meta is not None or row["Animated"] != "False":
        return None, "Unregistered GUI or dynamic overlay"
    if digest(data) != row["SHA-256"]:
        return None, "Changed GUI source"
    size = SIZES[key]
    if key[0] == "coppermine":
        plate = key[1].split("/")[-1]
        if plate in ORIGINAL_192 and row["SHA-256"] != FINISHED[plate]:
            if row["SHA-256"] != ORIGINAL_192[plate]:
                return None, "Changed station painting needs review"
            size = (192, 192)
    try:
        with Image.open(BytesIO(data), formats=["PNG"]) as image:
            if image.is_animated or image.size != size or image.size != (int(row["Width"]), int(row["Height"])):
                return None, "Changed sprite dimensions"
            source = image.convert("RGBA")
    except (ValueError, OSError):
        return None, "Unverified GUI pixels"
    if key[0] == "coppermine":
        if source.getchannel("A").getextrema() != (255, 255):
            return None, "Changed station opacity"
        method = "native station painting"
        if plate in REPAIRS and row["SHA-256"] != FINISHED[plate]:
            start, expected = REPAIRS[plate]
            if row["SHA-256"] != expected:
                return None, "Station crop needs review"
            data = _repair(source, plate, start, swatches)
            method = "native station repair"
        return dict.fromkeys((16, 32, 64), data), method

    name = key[1].removeprefix("gui/sprites/")
    result = {}
    for tier, scale in ((16, 1), (32, 2), (64, 4)):
        size = (source.width*scale, source.height*scale)
        out = np.array(source.resize(size, Image.Resampling.NEAREST))
        rgb, alpha = out[:, :, :3], out[:, :, 3]
        mask = alpha > 0
        if source.height == 5 or source.size == (9, 9) or name.startswith("hud/hotbar_attack"):
            colors = _enamel(rgb, alpha, source.height == 5)
        else:
            if name.startswith(("hud/hotbar", "widget/", "gamemode_switcher/")):
                colors = _hardware(rgb, alpha, name, scale)
            else:
                colors = rgb.copy()
                inks = INKS
                if "villager/trade_arrow" in name:
                    inks = {**INKS, "c6c6c6": "234347"}
                elif name.endswith(("/burn_progress", "/brew_progress", "/bubbles")):
                    inks = {**INKS, "ffffff": "22867e", "686868": "17393b"}
                for old, new in inks.items():
                    colors[(rgb == list(bytes.fromhex(old))).all(axis=2)] = list(bytes.fromhex(new))
                mask &= (colors != rgb).any(axis=2)
            if not mask.any():
                return None, "Unrecognized GUI inks"
            grain = materialize(Image.fromarray(colors).convert("RGBA"), size, swatches, atlas=True, ui=True)
            colors = np.asarray(grain)[:, :, :3]
            if name.startswith("container/enchanting_table/enchantment_slot"):
                colors = _enchantment(colors, name, scale)
        rgb[mask] = colors[mask]
        result[tier] = png(Image.fromarray(out))
    return result, "workshop-widget"
