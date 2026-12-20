"""Workshop finishes for measured Create 6.0.10 GUI regions and companion mod controls."""
from io import BytesIO

import numpy as np
from PIL import Image

from .texture_sheets import digest, png


# AllGuiTextures uses logical 256px sheets. Only admit reviewed native (x, y, w, h)
# regions, and pin each sheet to the locked JAR. No glyph atlas, brands or train markers.
# Do not touch the cards below SCHEDULE, train assembly lettering, stock counters,
# search toggles, redstone indicators, or the shadow and heat masks in JEI.
CREATE = {
    "assemble": ("44a0e1b0373ccb94", (0, 0, 200, 178)),
    "clipboard": ("6b0f2aba5d69ef5f", (0, 0, 256, 256)),
    "computer": ("26ff66997ae7abf5", (0, 0, 200, 102)),
    "curiosities": ("498eae10756c8428", (0, 0, 234, 103), (0, 131, 188, 101)),
    "curiosities_2": ("fa1a820bcb7c792d", (0, 0, 179, 109), (0, 109, 179, 109)),
    "display_link": ("981d64c94b376e67", (0, 0, 235, 162), (20, 172, 233, 82)),
    "factory_gauge": ("7e4e3b4f909b6693", (32, 0, 192, 96), (32, 112, 192, 40), (32, 176, 200, 64)),
    "filters": ("ce988d0d0335a3e7", (0, 0, 214, 99), (0, 99, 241, 85)),
    "filters_2": ("78f1ee368aece2e2", (0, 0, 218, 79)),
    "frogport_and_mailbox": ("90f2abae98c5400f", (0, 0, 214, 17), (0, 23, 214, 24), (0, 47, 220, 82)),
    "jei/widgets": ("84244bbcaf6bb0bb", (0, 0, 18, 18), (0, 75, 54, 54), (0, 156, 18, 18), (20, 156, 18, 18)),
    "requester": ("e96587eac82d74f4", (16, 16, 232, 120), (16, 160, 184, 88)),
    "schedule": ("9ec0d384f1aa645a", (0, 0, 256, 226)),
    "schedule_2": ("a929d236714897b1", (0, 0, 256, 89), (0, 111, 200, 127)),
    "schematics": ("219329ce2d2a224f", (10, 8, 192, 123), (10, 139, 214, 85)),
    "schematics_2": ("ea549af30fb86994", (0, 0, 213, 79), (0, 77, 213, 42), (0, 119, 213, 99)),
    "sequencer": ("746a91b765dba277", (0, 0, 173, 161), (0, 162, 162, 22)),
    "stock_keeper": ("ffbc0e703f7cc40f", (0, 0, 256, 36), (0, 48, 256, 20), (0, 80, 256, 80)),
    "stock_keeper_categories": ("4c9ffbc2802da932", (32, 0, 192, 18), (32, 32, 192, 20),
                                (32, 79, 200, 33), (32, 208, 192, 38)),
    "threshold_switch": ("6a1c9208c3c95cfa", (0, 0, 182, 103), (0, 105, 115, 22), (0, 129, 115, 22)),
    "toolbox": ("a9f5289f107597e3", (0, 0, 188, 171)),
    "value_settings": ("e55f655e900bf778", (0, 9, 64, 14), (0, 31, 161, 11), (0, 44, 22, 20)),
    "widgets": ("7d4539fedc0e99d4", (0, 0, 54, 18), (90, 0, 18, 18), (0, 230, 256, 16)),
    "advancements": ("d96ff7747f62a11d", (0, 0, 16, 16)),
    "overlay": ("dc67714a17271a4c", (0, 0, 16, 16)),
}

# The hover, pressed and disabled inks share a sheet. Keep their value order and
# leave literal whites, black outlines and colored pictograms unpainted.
PLATE = {
    "c6c6c6": "e5c795", "8b8b8b": "426364", "373737": "152c32", "555555": "79422c",
    "a3a3a3": "c59159", "747474": "526667", "787878": "536966", "6f6f6f": "805038",
    "404040": "284749", "303030": "1c383e", "575757": "375356", "202020": "10262b",
    "2b2a30": "192f34", "38373c": "253d41", "353434": "223e41", "464242": "315155",
    "492f17": "703c25", "3a2411": "562f22", "442b15": "63351e", "301e0e": "3a241c",
    "baa58e": "c49d6d", "a1907d": "b28b60", "8e7f6f": "876746", "494848": "553725",
    "8c5d4b": "8d5134", "875a4d": "82492f", "b59370": "cd955b", "926651": "a76640",
    "714a40": "63331e", "603d39": "45291c", "a27c60": "dda059", "70522e": "694127",
    "68849f": "40837f", "a8c4df": "95d9c6", "44485a": "1e4245", "8a9090": "739693",
    "e4b763": "efb05d", "bf9a44": "df9e49", "ffeb8c": "ffe49c", "b06ea8": "b47782",
    "6475ad": "426d80", "828fbc": "527f91", "7fa9f2": "6aa9be", "8fb7ff": "79b8ca",
    "677db0": "54848a", "5e73a4": "49747c", "697fc3": "498280", "888b79": "889b80",
    "cea05a": "dda762", "bf8e55": "c88c48", "9c6846": "99552e", "704630": "613423",
}
SPECIAL = {
    # These two panels use a3a3a3 as a fine checker with 8b8b8b, not a bright bevel.
    "filters_2": {**PLATE, "a3a3a3": "557770", "6f6f6f": "2c494a"},
    "frogport_and_mailbox": {**PLATE, "a3a3a3": "557770", "6f6f6f": "2c494a"},
    "clipboard": {"bebec0": "e4a85a", "5b3d09": "7a3e22", "311a00": "3a2017", "4b2f02": "542d1b",
                  "412800": "49261a", "5e400c": "804523"},
    "widgets": {"8b8b8b": "426364", "a5afe6": "5fb4a7", "8892c9": "347b72", "b5b5b5": "636561",
                "ccd3f7": "a8f2d7", "616681": "225354", "444964": "142e33",
                "e5d0b5": "f2dba8", "d7c5af": "e1bd89", "704630": "613423", "9c6846": "99552e"},
    "jei/widgets": {"a8a8a8": "62817e", "a8a8a9": "688781", "b6b6b6": "97b7a5",
                    "b2b2b2": "81a29a", "8b8b8b": "426364", "373737": "152c32"},
    "overlay": {"5674b5": "467d88", "516a9b": "386b76"},
    "advancements": dict(zip("8b6b5e 917664 816258 6b514d 977f6a 765953 9d8870 a49078".split(),
                             "905e40 9b6b4b 855638 68412d a07655 794b32 ae805c b88b65".split(), strict=True)),
}

# Reviewed title rails have a clear pocket to the left of the title at x + 7.
PINS = {"filters": (7, 7), "filters_2": (7, 7), "toolbox": (7, 7), "threshold_switch": (7, 7),
        "sequencer": (7, 7), "display_link": (7, 7), "computer": (7, 7), "factory_gauge": (39, 7),
        "stock_keeper_categories": (39, 7), "requester": (23, 23)}


def _panel(image, name):
    rgba = np.asarray(image)
    rgb = rgba[:, :, :3]
    region = np.zeros(rgba.shape[:2], bool)
    for x, y, w, h in CREATE[name][1:]:
        region[y:y+h, x:x+w] = True
    region &= rgba[:, :, 3] == 255
    inks = SPECIAL.get(name, PLATE)
    colors = rgb.copy()
    # Resolve once per unique source ink, before any resampling. Never filter a UV neighbour.
    palette, index = np.unique(rgb[region], axis=0, return_inverse=True)
    for ink in palette:
        key = ink.tobytes().hex()
        if key in inks:
            ink[:] = list(bytes.fromhex(inks[key]))
    colors[region] = palette[index.ravel()]
    if name == "filters_2":
        # Package Filter renders a fixed dark title over this 210x15 header.
        # The same blue ink appears elsewhere in the sheet, including the pin.
        header = colors[:15, :210]
        ink = rgb[:15, :210]
        for old, new in (((104, 132, 159), (140, 205, 187)), ((168, 196, 223), (186, 239, 217))):
            header[region[:15, :210] & (ink == old).all(axis=2)] = new
    if name == "widgets":
        # The 90,0 disabled variant shares its center ink with the normal button.
        disabled = colors[:18, 90:108]
        disabled[(disabled == (66, 99, 100)).all(axis=2)] = (52, 60, 59)
    return Image.fromarray(colors), (colors != rgb).any(axis=2)


def _finish(image, name, tier, panel, selected, swatches):
    scale = tier // 16
    dims = (image.width * scale, image.height * scale)
    output = np.array(image.resize(dims, Image.Resampling.NEAREST))
    mask = selected.repeat(scale, 0).repeat(scale, 1)
    rgb = output[:, :, :3]
    y, x = np.nonzero(mask)
    inks = np.asarray(panel)[y//scale, x//scale].astype(float)
    # Keep the repeating tiles, cursor strips and scrollable rows seamless. The other
    # surfaces sample the same coordinate system for copper, paper, enamel and walnut.
    if name not in {"advancements", "overlay", "value_settings", "stock_keeper", "stock_keeper_categories"}:
        material = np.where(inks[:, 1] > inks[:, 0], 6, np.where(inks[:, 0] > 210, 7,
                            np.where(inks[:, 0] > 155, 0, 4)))
        for slot in np.unique(material):
            take = material == slot
            grain = swatches[slot].convert("L").resize((68*scale, 22*scale), Image.Resampling.LANCZOS)
            relief = np.asarray(grain, dtype=float)
            relief = np.clip((relief - relief.mean()) * .32, -8, 8)
            inks[take] += relief[y[take] % grain.height, x[take] % grain.width, None]
    if name in PINS:
        px, py = PINS[name]
        d = abs((x+.5)/scale - px-.5) + abs((y+.5)/scale - py-.5)
        for radius, ink in ((3.2, (66, 38, 25)), (2.5, (255, 211, 114)), (1.6, (25, 75, 75)), (.8, (99, 222, 188))):
            inks[d <= radius] = ink
    rgb[mask] = np.clip(inks.round(), 0, 255).astype(np.uint8)
    return png(Image.fromarray(output))


# The FTB quest theme multiplies pin, link, guide and reward icons by dynamic colors.
# Leave those, Jade's progress tint pair and JEI's sliced exclusion shadow alone.
CONTROLS = {
    "ftbquests": ("gui/", "alert arrow_collapsed arrow_expanded arrow_left arrow_right chain_link close "
                          "editor editor_white eraser info quest_locked save settings"),
    "ftbteams": ("", "teams"),
    "jade": ("gui/sprites/", "energy"),
    "jei": ("gui/sprites/", "brewing_stand_arrow brewing_stand_blaze_heat brewing_stand_bubbles "
                            "icons/bookmarks_first icons/config_button_cheat icons/craftable_first "
                            "icons/flame icons/flame_empty icons/info"),
    "lootr": ("gui/sprites/toast/", "container_alert decay refresh"),
}
SUPPORTED = {("create", "gui/" + name) for name in CREATE}
SUPPORTED.update((ns, prefix + name) for ns, (prefix, names) in CONTROLS.items() for name in names.split())


def _control(source, name, tier):
    scale = tier // 16
    out = np.array(source.resize((source.width*scale, source.height*scale), Image.Resampling.NEAREST))
    rgb, alpha = out[:, :, :3], out[:, :, 3]
    inks = rgb.astype(float)
    if name.endswith("/container_alert"):
        # LootrToast draws dark text at x=30. Keep the entire center bright.
        for old, new in (("fcf168", "ffe3a3"), ("e2a51c", "d98a3a"), ("724d21", "60331f")):
            inks[(rgb == list(bytes.fromhex(old))).all(axis=2)] = list(bytes.fromhex(new))
    else:
        # Preserve signal hues and antialiased edges. Neutral outlines and polished
        # enamel faces get a narrow glint on the exposed upper and left edges.
        neutral = np.ptp(rgb, axis=2) == 0
        if name.endswith(("/bookmarks_first", "/craftable_first")):
            inks[neutral] = (35, 75, 78)
        elif name.endswith(("/brewing_stand_arrow", "/brewing_stand_bubbles")):
            inks[neutral & (rgb[:, :, 0] == 255)] = (54, 166, 148)
            inks[neutral & (rgb[:, :, 0] == 139)] = (36, 70, 72)
        elif name.endswith(("/flame", "/flame_empty")):
            inks[neutral & (rgb[:, :, 0] == 139)] = (67, 88, 85)
            inks[neutral & (rgb[:, :, 0] == 198)] = (229, 199, 149)
        else:
            inks[neutral] *= (.99, .91, .76)
        mask = np.pad(alpha > 127, 1)
        inks[~mask[:-2, 1:-1] | ~mask[1:-1, :-2]] += (21, 17, 10)
        inks[~mask[2:, 1:-1] | ~mask[1:-1, 2:]] *= .76
    rgb[alpha == 255] = np.clip(inks[alpha == 255], 0, 255).astype(np.uint8)
    return png(Image.fromarray(out))


def render(row, data, meta, swatches):
    ns, path = row["Namespace"], row["Texture"]
    key = ns, path
    if (key not in SUPPORTED or row["Animated"] != "False" or meta is not None or digest(data) != row["SHA-256"]
            or row["Category"] != ("teams" if ns == "ftbteams" else "gui")):
        return None, "Unreviewed or dynamic mod control"
    try:
        with Image.open(BytesIO(data), formats=["PNG"]) as im:
            if im.is_animated or im.size != (int(row["Width"]), int(row["Height"])):
                return None, "Changed GUI registration"
            source = im.convert("RGBA")
    except (OSError, ValueError):
        return None, "Unreadable GUI asset"
    if source.getchannel("A").getextrema()[1] != 255:
        return None, "Empty or translucent overlay"
    if ns == "create":
        name = path.removeprefix("gui/")
        side = 16 if name in {"advancements", "overlay"} else 256
        if source.size != (side, side) or not row["SHA-256"].startswith(CREATE[name][0]):
            return None, "Changed Create UV sheet"
        panel, mask = _panel(source, name)
        if not mask.any():
            return None, "Unrecognized panel inks"
        return {t: _finish(source, name, t, panel, mask, swatches) for t in (16, 32, 64)}, "workshop-panel"
    expected = {
        "brewing_stand_arrow": (7, 27), "brewing_stand_blaze_heat": (18, 4), "brewing_stand_bubbles": (11, 28),
        "flame": (14, 14), "flame_empty": (14, 14), "container_alert": (160, 32),
        "decay": (20, 20), "refresh": (20, 20),
    }.get(path.split("/")[-1], (16, 16))
    if source.size != expected:
        return None, "Changed control footprint"
    return {t: _control(source, path, t) for t in (16, 32, 64)}, "workshop-widget"
