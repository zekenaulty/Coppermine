"""Offline Copperline panel and widget finishes, registered to the 1.21.1 GUI sheets."""
from io import BytesIO
import json
import re

import numpy as np
from PIL import Image, ImageColor

from art.collection_render import materialize
from art.texture_sheets import digest, png

# Outer dimensions of the drawn panel, not the surrounding transparent UV padding.
PANELS = dict.fromkeys((
    "anvil blast_furnace brewing_stand cartography_table crafter crafting_table dispenser "
    "enchanting_table furnace grindstone horse inventory loom shulker_box smithing smoker stonecutter"
).split(), (176, 166))
PANELS.update(beacon=(230, 219), generic_54=(176, 222), hopper=(176, 133), villager=(276, 166))
for tab in ("inventory", "item_search", "items"):
    PANELS["creative_inventory/tab_" + tab] = (195, 136)

# Only recolor structural inks. Keep pictograms, status marks and dyed artwork intact.
PLATE = {"c6c6c6": "e5c795", "8b8b8b": "426364", "373737": "152c32", "555555": "79422c",
         "4c4c4c": "79422c", "ffffff": "ffdc8d", "999999": "965939", "d8d8d8": "ffdf96",
         "b3b3b3": "bc7847"}
PROJECT = {"b6ad98": "466565", "ae9e83": "375657", "b4b29b": "4f7070", "ada58f": "406162",
           "716c5e": "1a3538", "675c4b": "152c32", "686657": "183338", "454e42": "10292d",
           "eee0bd": "ffdc8d", "e9d4ad": "e6aa61", "ebdbb8": "ffdc8d", "d2ccb0": "ebad63",
           "d5c6a6": "e5c795", "d1bfa0": "e2bf89", "455d52": "214749", "526b5c": "305e5b"}


# The current portraits already include their recovered headers and finished trim.
FINISHED_PORTRAITS = {
    "gui/station/drawer": "82b9a731e71107fd6fda021439b115281979fefbfa8babe080e5a1965eab8126",
    "gui/station/table": "022ad0f5325eaf03309a9cd8c2da210c14e16ad7efc2a85322cade2e8fb80b29",
}
# Only these historical inputs still need the footer treatment.
PORTRAITS = {
    "gui/station/drawer": ("b17a02ea07f98837113900d11b4e14264adebd4c503af5249de68edf176923f2", 170),
    "gui/station/table": ("1a2e0c9876b177d90b2041ccd7019b28d97cf640aa2ccc7af5220fb0f387c11c", 181),
}

# The button outlines in JEI and recipe controls are not interchangeable. Keep active,
# unavailable and highlighted states distinct, and leave status reds and icon art alone.
CONTROLS = {**PLATE, "8892c9": "35918e", "444964": "155357", "afb6da": "88e6cb",
            "343e75": "1b4a50", "00073e": "073234", "00031e": "0d3035", "5f647f": "406d71",
            "218756": "14665b", "936b6b": "845153", "8d7e99": "aa7873", "6a6a6a": "4c4c48",
            "cccccc": "eab473", "808bbc": "217874", "bac4ff": "f6d797", "57619d": "17494d",
            "717171": "456966", "aaaaaa": "e4a468", "535353": "36312e"}
GLYPHS = {"ffffff": "fff2ca", "383838": "1e2728", "3e3e3e": "202a2b", "313131": "422d27",
          "717171": "c68649", "959595": "ffe19a", "818181": "d69752", "aaaaaa": "ffe497",
          "3a3a3a": "73422a", "8b8b8b": "375859", "686868": "794128"}
NOTICES = {"212121": "193033", "303030": "203a3c", "222222": "192e32", "555555": "ab6738",
           "dedede": "f1dcad", "aaaaaa": "a86137", "c6c6c6": "ecc987", "808080": "ba854f",
           "373737": "1f3b3d", "ffffff": "ffdd9a"}
SLICED = {"advancements/title_box", "social_interactions/background", "popup/background",
          "completion_overlay_background", "interactive_ingredient_tooltip_background",
          "container/bundle/background", "recipe_book/overlay_recipe"}


def _controls(ns, name, size):
    sprite = name.removeprefix("gui/sprites/")
    if ns == "coppermine" and name in ("gui/station/parchment", "gui/station/table", "gui/station/drawer"):
        return "station" if size == (192, 192) else None
    if ns == "invtweaks" and name == "gui/button_sprites" and size == (256, 256):
        return "plate"
    if ns == "curios":
        if name == "gui/curios/inventory" and size == (256, 256):
            return "plate"
        if re.fullmatch(r"gui/curios/(button(_small)?|cosmetic_(on|off))(_highlighted)?", name):
            return "control"
    if ns == "minecraft" and name == "gui/recipe_book" and size == (256, 256):
        return "plate"
    if not name.startswith("gui/sprites/"):
        return None
    if ns == "jei":
        if sprite == "completion_overlay_background":
            return "notice"
        if sprite == "brewing_stand_background_v2" and size == (64, 60):
            return "plate"
        if re.fullmatch(r"icons/(arrow_(next|previous)_v2|(history|bookmark)_button_(enabled|disabled)|"
                        r"config_button|recipe_(transfer|bookmark)|list_badge|tag_badge|shapeless_icon_v2)"
                        r"|recipe_arrow(_filled)?|recipe_plus_sign", sprite):
            return "glyph"
    if ns == "minecraft":
        if sprite in {"advancements/title_box", "social_interactions/background", "popup/background",
                      "toast/advancement", "toast/recipe", "toast/tutorial"}:
            return "notice"
        if re.fullmatch(r"advancements/tab_((above|below)_(left|middle|right)|(left|right)_(top|middle|bottom))"
                        r"(_selected)?", sprite):
            return "plate"
        if re.fullmatch(r"recipe_book/(button|(furnace_)?filter_(enabled|disabled)|"
                        r"(furnace|crafting)_overlay(_disabled)?|page_(forward|backward)|"
                        r"slot_(many_)?(un)?craftable|tab(_selected)?)(_highlighted)?", sprite):
            return "control"
        if re.fullmatch(r"widget/(cross_button|checkbox(_selected)?)(_highlighted)?", sprite):
            return "check" if "checkbox" in sprite else "control"
        if re.fullmatch(r"widget/tab(_selected)?(_highlighted)?", sprite):
            return "tab"
    return None


def _station(inks, name):
    # StationUi overlays parchment at 51% before adding its own label wash. Buttons and
    # slots are Java primitives. Keep the paper quiet and leave the portrait artwork alone.
    if name.endswith("/parchment"):
        light = np.asarray(Image.fromarray(inks).convert("L")).astype(float)
        inks[:] = np.clip((241, 221, 179) + (light[:, :, None] - 215)*.55, 0, 255)
        return
    # These two portraits include the top edge of the following illustration. Cover only
    # that strip with a matching enamel footer, below the tool or chest silhouette.
    top = PORTRAITS[name][1]
    footer = inks[top:]
    h, w = footer.shape[:2]
    y, x = np.ogrid[:h, :w]
    footer[:] = _rgb("16373b")
    for row, color in ((0, "241e19"), (1, "e9a356"), (2, "8f4a2e"), (-2, "875233"), (-1, "2a1f19")):
        footer[row] = _rgb(color)
    edge = np.minimum(x, w-1-x)
    footer[(y == h//2) & (edge > 12)] = _rgb("a96a3a")
    pin = abs(y-h//2) + np.minimum(abs(edge-7), abs(edge-95))
    for radius, color in ((4, "63361f"), (3, "eeb564"), (2, "234044"), (1, "66ccaf")):
        footer[pin <= radius] = _rgb(color)


def _style(ns, name, size, bounds):
    if ns == "minecraft":
        if name.startswith("gui/container/"):
            key = name.removeprefix("gui/container/")
            if size == (512 if key == "villager" else 256, 256) and bounds == PANELS.get(key):
                return "panel"
        if re.fullmatch(r"gui/sprites/container/(creative_inventory/tab_(top|bottom)_(un)?selected_[1-7]|"
                        r"(creative_inventory|loom|stonecutter|villager)/scroller(_disabled)?|"
                        r"slot|horse/chest_slots|bundle/(slot|background))", name):
            return "plate"
        if name == "gui/sprites/recipe_book/overlay_recipe":
            return "plate"
        if re.fullmatch(r"gui/sprites/widget/(button(_disabled)?|slider(_handle)?|text_field)(_highlighted)?", name):
            if size == (8 if "slider_handle" in name else 200, 20):
                return "button"
        if name in ("gui/sprites/widget/scroller", "gui/sprites/widget/scroller_background"):
            return "scroller"
    if ns == "create" and name == "gui/player_inventory" and size == (256, 256) and bounds == (176, 108):
        return "panel"
    if ns == "coppermine" and name == "gui/container/project_table" and size == (256, 256) and bounds == (176, 240):
        return "project"
    if ns == "ftblibrary" and re.fullmatch(r"gui/nord_button(_disabled|_hovered)?", name) and size == (200, 20):
        return "button"
    if ns == "jei":
        if size == (20, 20) and re.fullmatch(r"gui/sprites/button_(disabled|enabled|highlight|pressed|pressed_highlight)_v2", name):
            return "button"
        if name == "gui/sprites/search_background_v2" and size == (20, 20):
            return "button"
        if re.fullmatch(r"gui/sprites/((bookmark_list|ingredient_list)(_slot)?_background_v2|"
                        r"(gui|recipe_preview|single_recipe|recipe_catalyst_slot|scrollbar)_background_v2|"
                        r"(recipe_options_tab|catalyst_tab|scrollbar_marker)_v2|interactive_ingredient_tooltip_background|"
                        r"(output_)?slot|tab_(un)?selected)", name):
            return "plate"
    return _controls(ns, name, size)


def _borders(meta, size):
    if meta is None:
        return ()
    info = json.loads(meta)
    if not isinstance(info, dict) or set(info) != {"gui"} or not isinstance(info["gui"], dict):
        return None
    rule = info["gui"].get("scaling", {})
    if (not isinstance(rule, dict) or rule.get("type") != "nine_slice"
            or (rule.get("width"), rule.get("height")) != size):
        return None
    border = rule.get("border")
    edges = [border.get(k) for k in ("left", "right", "top", "bottom")] if isinstance(border, dict) else [border]*4
    if (any(type(n) is not int or n < 0 for n in edges)
            or sum(edges[:2]) >= size[0] or sum(edges[2:]) >= size[1]):
        return None
    return edges


def _rgb(value):
    return ImageColor.getrgb("#" + value)


def _button(src, name):
    # Retain bevel polarity, disabled contrast and the light outline on keyboard focus.
    value = src[:, :, 1].astype(np.float32)
    focus = "highlight" in name or "hovered" in name
    if "disabled" in name:
        base = (44, 48, 48)
    elif "pressed" in name:
        base = (28, 56, 60)
    elif "text_field" in name or "search" in name or name.endswith(("slider", "slider_highlighted")):
        base = (15, 31, 35)
    else:
        base = (41, 94, 93) if focus else (35, 70, 73)
    shade = (value - np.median(value))[:, :, None]
    colors = np.clip(base + shade, 0, 255).astype(np.uint8)
    colors[value >= 145] = _rgb("e6a853")
    edge = np.ones(value.shape, dtype=bool)
    edge[1:-1, 1:-1] = False
    colors[edge] = _rgb("ffdf92" if focus else "542f22" if "disabled" not in name else "202627")
    return colors


def _forge(frame, factor, wood):
    # Mounts stay in the unused corner margins. The rails use actual walnut grain.
    h, w = frame.shape[:2]
    yy, xx = np.ogrid[:h, :w]
    x = (np.minimum(xx, w-1-xx) + .5) / factor
    y = (np.minimum(yy, h-1-yy) + .5) / factor
    rim = np.minimum(x, y)
    grain = np.asarray(wood.resize((96*factor, 14*factor), Image.Resampling.LANCZOS).convert("L"))
    sample = (np.maximum(x, y)*factor).astype(int) % grain.shape[1]
    light = grain[(rim*factor).astype(int) % grain.shape[0], sample].astype(float)
    rail = (rim < 4.5) & (rim >= 1.75)
    frame[rail] = np.clip((112, 61, 38) + .9 * (light[rail, None] - grain.mean()), 0, 255)
    frame[(rim >= 4.5) & (rim < 5)] = _rgb("f3c882")
    for width, color in ((1.75, "edaa59"), (.85, "331f1c")):
        frame[rim < width] = _rgb(color)
    # A mitred copper cap with a small enamel pin at each corner.
    frame[x+y < 10] = _rgb("703520")
    frame[x+y < 9] = _rgb("d88c46")
    distance = abs(x-3.5) + abs(y-3.5)
    for radius, color in ((3.4, "442922"), (2.65, "f5bc61"), (1.9, "6f3724"), (1.4, "1c8e87"), (.7, "9df3c8")):
        frame[distance <= radius] = _rgb(color)


def render(row, data, meta, swatches):
    """Return tier PNGs plus a method name, or (None, inheritance reason). Keep the input sidecar byte-for-byte."""
    if row["Category"] != "gui" or row["Animated"] != "False":
        return None, "Non-GUI or animated texture"
    name, ns = row["Texture"], row["Namespace"]
    with Image.open(BytesIO(data), formats=["PNG"]) as image:
        if image.is_animated or image.size != (int(row["Width"]), int(row["Height"])):
            return None, "Unverified GUI dimensions"
        source = image.convert("RGBA")
    if ns == "coppermine" and name in PORTRAITS:
        actual = digest(data)
        if meta is not None or row.get("SHA-256", actual) != actual:
            return None, "Changed station portrait or metadata"
        if actual == FINISHED_PORTRAITS[name]:
            return dict.fromkeys((16, 32, 64), data), "native station painting"
        if actual != PORTRAITS[name][0]:
            return None, "Changed portrait needs a new crop review"
    box = source.getbbox()
    if not box:
        return None, "Empty or unregistered GUI bounds"
    style = _style(ns, name, source.size, box[2:])
    if not style or (style in ("panel", "project") and box[:2] != (0, 0)):
        return None, "GUI artwork or dynamic control outside registered layouts"
    borders = _borders(meta, source.size)
    sprite = name.removeprefix("gui/sprites/")
    needs_slices = (style in ("scroller", "tab") or (style == "button" and ns != "ftblibrary")
                    or (style == "plate" and name.endswith("_v2") and sprite != "brewing_stand_background_v2")
                    or sprite in SLICED)
    if borders is None or bool(borders) != needs_slices:
        return None, "Unverified GUI scaling or metadata"
    original = np.asarray(source.crop(box) if style in ("panel", "project") else source)
    palette = {"project": PROJECT, "glyph": GLYPHS, "control": CONTROLS, "notice": NOTICES,
               "tab": {"000000": "132b30", "ffffff": "ffda91"}}.get(style, PLATE)
    inks = original[:, :, :3].copy()
    if style == "station":
        if source.getchannel("A").getextrema() != (255, 255):
            return None, "Unverified station overlay"
        _station(inks, name)
    elif style == "check":
        inks[:] = _button(original, name)
        # The check mark itself is a white cutout against a dark field.
        inks[1:-1, 1:-1][original[1:-1, 1:-1, 0] > 200] = _rgb("fff4d4")
    elif style == "scroller":
        inks[:] = _rgb("152f34") if name.endswith("background") else _rgb("d99951")
        inks[original[:, :, 0] == 128] = _rgb("884527")
    elif style == "button":
        inks = _button(original, name)
    else:
        for old, new in palette.items():
            inks[(original[:, :, :3] == _rgb(old)).all(axis=2)] = _rgb(new)
    # The tab sprites use translucent frame ink. Preserve its exact opacity and empty centre.
    opacity = original[:, :, 3]
    selected = (inks != original[:, :, :3]).any(axis=2) & (opacity > 0 if style == "tab" else opacity == 255)
    if not selected.any():
        return None, "Unrecognized panel inks"
    result = {}
    for tier, factor in ((16, 1), (32, 2), (64, 4)):
        size = (source.width*factor, source.height*factor)
        output = np.array(source.resize(size, Image.Resampling.NEAREST))
        colors = inks.repeat(factor, 0).repeat(factor, 1)
        mask = selected.repeat(factor, 0).repeat(factor, 1)
        h, w = mask.shape
        if style in ("panel", "project"):
            # Create uses the last eight rows as a hanging pointer instead of a rectangular rim.
            body = colors[:100*factor] if ns == "create" else colors
            raw = output[:h, :w]
            if style == "panel":
                # Villager slots reach into the side rail. Never cover their edge or an indicator.
                protected = ~np.isin(raw[:, :, 0], [0, 85, 198, 255]) | (np.ptp(raw[:, :, :3], axis=2) != 0)
                saved = colors[protected]
            _forge(body, factor, swatches[4])
            if style == "panel":
                colors[protected] = saved
            mask |= (colors != raw[:, :, :3]).any(axis=2) & (raw[:, :, 3] == 255)
        # Leave a quiet edge at every repeated nine-slice boundary. Its logical dimensions
        # stay in the original metadata, so all three tiers use the same screen-space cuts.
        grain = mask.copy()
        if borders:
            left, right, top, bottom = (n*factor for n in borders)
            for x in (0, left, w-right, w):
                grain[:, max(0, x-factor):x+factor] = False
            for y in (0, top, h-bottom, h):
                grain[max(0, y-factor):y+factor] = False
        art = materialize(Image.fromarray(colors).convert("RGBA"), (w, h), swatches, atlas=True, ui=True)
        colors[grain] = np.asarray(art)[grain, :3]
        output[:h, :w, :3][mask] = colors[mask]
        result[tier] = png(Image.fromarray(output))
    return result, "workshop-panel" if style in ("panel", "project", "station") else "workshop-widget"
