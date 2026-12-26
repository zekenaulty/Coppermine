"""Text on the Copper & Canvas interface: can the game's labels be read on the pack's panels? (#504, Dec 26)

The game writes container titles and the "Inventory" label in one fixed colour, LABEL (0x404040), with no shadow.
It chose that grey for its own light grey panel (0xc6c6c6), where the contrast is 6.1:1. The pack's oak is mid-toned
and grained, so the same grey reads worse, and worst over the dark grain. Zeke noted text visibility was a problem
before the font changed (Dec 26).

audit() measures it from the built textures. SCREENS gives each container texture's label positions, as the game's
screens place them in 1.21.1 (`titleLabelX/Y`, `inventoryLabelX/Y`, centred titles), with the English label. The
band under each label (one GUI pixel above the capitals to one below the baseline, as wide as the label in the
pack's font) is sampled from the texture, and the contrast of a text colour against that band is reported at its
median and at its darkest tenth: a letter over dark grain is where reading fails.

Contrast is WCAG's ratio of relative luminances, (lighter + 0.05) / (darker + 0.05).

What the pack does about it:
- text_shader() rewrites the game's text vertex shader so that exactly LABEL, in the interface only (an orthographic
  projection: signs and name tags in the world use a perspective one), becomes INK, a walnut ink. Measured on
  Test 18's built screens, the labels went from 2.7-4.3:1 over the darkest tenth of the oak to 4.5-7.4:1, without
  changing the oak. Every other colour, and every mod's own text colour, is left alone.
- fit_face() deepens or lightens a widget's face until its label colour reaches a contrast (TEXT_FACES): the copper
  button's white label, its lit state's, and the disabled button's grey. The game draws those labels with a shadow,
  which helps, but the lit copper had fallen to 3.3:1 at its middle, against the game's own 4.6.
"""

import numpy as np
from PIL import Image

LABEL = 0x404040  # AbstractContainerScreen.renderLabels' colour, 4210752
VANILLA_PANEL = 0xc6c6c6
TARGET = 4.5  # over the darkest tenth of the band; the game's own panel gives 6.1
INK = 0x24160c  # walnut ink for the game's label grey, on the pack's screens
# widget sprite -> (its label's colour, the contrast its face's middle must reach). The game's own button gives its
# white label 5.0:1 and its lit state 4.6; the disabled grey label gets 5.3.
_W = "minecraft:gui/sprites/widget/"
TEXT_FACES = {_W + "button": (0xFFFFFF, 5.0), _W + "button_highlighted": (0xFFFFFF, 4.5),
              _W + "button_disabled": (0xA0A0A0, 4.5)}

# texture: (gui width, gui height, [(label, x or "centre", y), ...]), with x and y in GUI pixels from the screen's
# top left. The inventory label sits at imageHeight - 94 unless a screen moves it.
SCREENS = {
    "anvil": (176, 166, [("Repair & Name", 60, 6), ("Inventory", 8, 72)]),
    "blast_furnace": (176, 166, [("Blast Furnace", "centre", 6), ("Inventory", 8, 72)]),
    "brewing_stand": (176, 166, [("Brewing Stand", 8, 6), ("Inventory", 8, 72)]),
    "cartography_table": (176, 166, [("Cartography Table", 8, 4), ("Inventory", 8, 72)]),
    "crafter": (176, 166, [("Crafter", "centre", 6), ("Inventory", 8, 72)]),
    "crafting_table": (176, 166, [("Crafting", 29, 6), ("Inventory", 8, 72)]),
    "dispenser": (176, 166, [("Dispenser", "centre", 6), ("Inventory", 8, 72)]),
    "enchanting_table": (176, 166, [("Enchant", 8, 6), ("Inventory", 8, 72)]),
    "furnace": (176, 166, [("Furnace", "centre", 6), ("Inventory", 8, 72)]),
    "grindstone": (176, 166, [("Repair & Disenchant", 8, 6), ("Inventory", 8, 72)]),
    "hopper": (176, 133, [("Item Hopper", 8, 6), ("Inventory", 8, 39)]),
    "horse": (176, 166, [("Horse", 8, 6), ("Inventory", 8, 72)]),
    "inventory": (176, 166, [("Crafting", 97, 8)]),
    "loom": (176, 166, [("Loom", 8, 4), ("Inventory", 8, 72)]),
    "shulker_box": (176, 167, [("Shulker Box", 8, 6), ("Inventory", 8, 73)]),
    "smithing": (176, 166, [("Upgrade Gear", 44, 15), ("Inventory", 8, 72)]),
    "stonecutter": (176, 166, [("Stonecutter", 8, 5), ("Inventory", 8, 72)]),
    "villager": (276, 166, [("Armorer", "centre", 6), ("Trades", 33, 6), ("Inventory", 107, 72)]),
    # A three-row chest: the game draws the texture's top (rows * 18 + 17 tall) and then its bottom 96 rows from
    # texture y 126, so the inventory label at screen y 74 is texture y 129.
    "generic_54": (176, 222, [("Chest", 8, 6), ("Inventory", 8, 129)]),
}
# The villager screen's centred title sits in the trade area's right part: x = 49 + imageWidth / 2 - width / 2.
CENTRE_OFFSET = {"villager": 49}


def luminance(rgb):
    """Relative luminance of sRGB colours (..., 3) in 0-255."""
    c = np.asarray(rgb, dtype=np.float64) / 255.0
    c = np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)
    return c[..., 0] * 0.2126 + c[..., 1] * 0.7152 + c[..., 2] * 0.0722


def rgb(colour):
    return np.array([(colour >> 16) & 255, (colour >> 8) & 255, colour & 255], dtype=np.float64)


def contrast(a, b):
    hi, lo = np.maximum(a, b), np.minimum(a, b)
    return (hi + 0.05) / (lo + 0.05)


def bands(texture, gui_width, labels, width_of, centre_offset=0):
    """The pixel bands under each label: name -> RGB pixels (n, 3). TEXTURE is the screen's texture at any scale;
    the GUI-to-texel factor comes from the texture's width against the game's 256-wide sheet (512 for the
    villager's). WIDTH_OF(text) is the label's width in GUI pixels."""
    a = np.asarray(texture.convert("RGBA"), dtype=np.float64)
    sheet = 512 if gui_width > 256 else 256
    k = a.shape[1] / sheet
    out = {}
    for text, x, y in labels:
        w = width_of(text)
        if x == "centre":
            x = centre_offset + (gui_width - w) // 2
        top, bottom = round((y - 1) * k), round((y + 9) * k)
        left, right = round((x - 1) * k), round((x + w + 1) * k)
        patch = a[top:bottom, left:right]
        out[text] = patch[patch[..., 3] > 128][:, :3]
    return out


def audit(textures, width_of, inks=(LABEL,)):
    """textures: name -> image. Returns rows of (screen, label, median rgb, {ink: (ratio at median, at darkest
    tenth)})."""
    rows = []
    for name, (gw, gh, labels) in SCREENS.items():
        if name not in textures:
            continue
        for text, pixels in bands(textures[name], gw, labels, width_of, CENTRE_OFFSET.get(name, 0)).items():
            if not len(pixels):
                continue
            lum = luminance(pixels)
            ratios = {}
            for ink in inks:
                li = luminance(rgb(ink))
                ratios[ink] = (float(contrast(np.median(lum), li)), float(contrast(np.percentile(lum, 10), li)))
            rows.append((name, text, np.median(pixels, axis=0).astype(int), ratios))
    return rows


def vanilla_width(ascii_sheet):
    """WIDTH_OF from the game's own ascii.png (8x8 cells, 16 per row, the game's character order from code 0)."""
    a = np.asarray(ascii_sheet.convert("RGBA"))[..., 3]
    cell = a.shape[1] // 16
    widths = {}
    for code in range(256):
        cx, cy = code % 16, code // 16
        block = a[cy * cell:(cy + 1) * cell, cx * cell:(cx + 1) * cell]
        cols = np.nonzero(block.max(axis=0) > 0)[0]
        widths[chr(code)] = (cols.max() + 1 if len(cols) else 0) * 8 // cell + 1
    widths[" "] = 4
    return lambda text: sum(widths.get(ch, 6) for ch in text) - 1


def pack_width(providers, read, fallback):
    """WIDTH_OF for a built pack's font: PROVIDERS from its include/default.json, READ(file) opening a sheet of the
    pack's own ("copper_canvas:font/ascii.png"), and FALLBACK (vanilla_width) for characters only the game's sheets
    draw. Advances are the game's: the ink's right edge in GUI pixels, rounded, plus one."""
    widths = {" ": 4}
    for provider in providers:
        if provider.get("type") != "bitmap" or not provider["file"].startswith("copper_canvas:"):
            continue
        alpha = read(provider["file"]).convert("RGBA").getchannel("A")
        rows = provider["chars"]
        cw = alpha.width // max(len(row) for row in rows)
        ch = alpha.height // len(rows)
        factor = provider.get("height", 8) / ch
        for r, row in enumerate(rows):
            for c, char in enumerate(row):
                if char == "\0" or char in widths:
                    continue
                box = alpha.crop((c * cw, r * ch, (c + 1) * cw, (r + 1) * ch)).getbbox()
                widths[char] = int(0.5 + (box[2] if box else 0) * factor) + 1
    return lambda text: sum(widths[c] if c in widths else fallback(c) + 1 for c in text) - 1


_GAME_COLOUR = "    vertexColor = Color * texelFetch(Sampler2, UV2 / 16, 0);"


def text_shader(game_source, label=LABEL, ink=INK):
    """The game's rendertype_text.vsh (GAME_SOURCE) with LABEL turned into INK for text drawn in the interface. The
    vertex colour carries the text's colour exactly (as unsigned bytes), so the match is to within half a step. The
    projection's last element is 1 for the interface's orthographic projection and 0 for the world's perspective
    one. Raises if the game's shader no longer has the line this replaces."""
    if _GAME_COLOUR not in game_source:
        raise ValueError("the game's rendertype_text.vsh no longer sets vertexColor as expected")
    lr, lg, lb = (label >> 16) & 255, (label >> 8) & 255, label & 255
    ir, ig, ib = (ink >> 16) & 255, (ink >> 8) & 255, ink & 255
    replacement = f"""    // Copper & Canvas (#504): the game writes container labels in #{label:06x}, made for its light grey panel; on the
    // pack's oak it is too faint. In the interface only, that one colour becomes walnut ink #{ink:06x}.
    vec4 textColor = Color;
    if (ProjMat[3][3] != 0.0 && all(lessThan(abs(Color.rgb - vec3({lr}.0, {lg}.0, {lb}.0) / 255.0), vec3(0.5 / 255.0)))) {{
        textColor.rgb = vec3({ir}.0, {ig}.0, {ib}.0) / 255.0;
    }}
    vertexColor = textColor * texelFetch(Sampler2, UV2 / 16, 0);"""
    return game_source.replace(_GAME_COLOUR, replacement)


def face_pixels(a):
    """A widget's face: the middle half of its rows and three quarters of its columns, where its label sits."""
    h, w = a.shape[:2]
    mid = a[h // 4:h - h // 4, w // 8:w - w // 8]
    return mid[mid[..., 3] > 128][:, :3]


def fit_face(image, ink, target):
    """IMAGE, darkened (for a light INK) or lightened towards parchment (for a dark one) as little as it takes for the
    middle of its face to reach TARGET contrast with INK. Its shading, grain and outline keep their proportions."""
    a = np.asarray(image.convert("RGBA"), dtype=np.float64)
    li = luminance(rgb(ink))
    face = face_pixels(a)
    if not len(face):
        return image
    light = li > np.median(luminance(face))

    def made(k):
        b = a.copy()
        if light:
            b[..., :3] *= 1 - k
        else:
            b[..., :3] += (np.array([236.0, 226.0, 204.0]) - b[..., :3]) * k
        return np.clip(np.rint(b), 0, 255)  # judged as it will be saved, in whole steps

    def ok(k):
        return contrast(np.median(luminance(face_pixels(made(k)))), li) >= target

    if ok(0.0):
        return image
    lo, hi = 0.0, 1.0
    for _ in range(24):
        mid = (lo + hi) / 2
        lo, hi = (lo, mid) if ok(mid) else (mid, hi)
    return Image.fromarray(made(hi).astype(np.uint8), "RGBA")


# Frames from McBotty: screen class -> (SCREENS key, gui height, labels in screen GUI pixels when they differ from
# SCREENS). A chest's frame is the three-row screen, 168 high, its inventory label at 74.
FRAME_SCREENS = {
    "AnvilScreen": "anvil", "BlastFurnaceScreen": "blast_furnace", "BrewingStandScreen": "brewing_stand",
    "CartographyTableScreen": "cartography_table", "CrafterScreen": "crafter", "CraftingScreen": "crafting_table",
    "DispenserScreen": "dispenser", "EnchantmentScreen": "enchanting_table", "FurnaceScreen": "furnace",
    "GrindstoneScreen": "grindstone", "HopperScreen": "hopper", "HorseInventoryScreen": "horse",
    "InventoryScreen": "inventory", "LoomScreen": "loom", "ShulkerBoxScreen": "shulker_box",
    "SmithingScreen": "smithing", "StonecutterScreen": "stonecutter", "MerchantScreen": "villager",
    "ContainerScreen": "generic_54",
}
FRAME_LAYOUT = {"generic_54": (176, 168, [("Chest", 8, 6), ("Inventory", 8, 74)])}


def frame_labels(frame, meta, width_of, inks=(LABEL, INK), near=14):
    """Where a McBotty FRAME (an image, with its META json) shows a container's labels: for each label, how many of
    its band's pixels are within NEAR of each ink, and the contrast of the ink found most against the band's darkest
    tenth of background. The screen is centred, so its top left is (gui size - screen size) / 2, at the frame's GUI
    scale. Returns None for a screen this doesn't know."""
    cls = (meta.get("screen") or {}).get("class", "").rsplit(".", 1)[-1]
    name = FRAME_SCREENS.get(cls)
    if name is None:
        return None
    gw, gh, labels = FRAME_LAYOUT.get(name, SCREENS[name])
    window = meta["window"]
    s = window["gui_scale"]
    left, top = (window["gui_width"] - gw) // 2, (window["gui_height"] - gh) // 2
    a = np.asarray(frame.convert("RGB"), dtype=np.float64)
    out = {"screen": name, "labels": {}}
    for text, x, y in labels:
        w = width_of(text)
        if x == "centre":
            x = CENTRE_OFFSET.get(name, 0) + (gw - w) // 2
        band = a[round((top + y - 1) * s):round((top + y + 9) * s), round((left + x - 1) * s):round((left + x + w + 1) * s)]
        px = band.reshape(-1, 3)
        counts = {ink: int((np.abs(px - rgb(ink)).max(-1) <= near).sum()) for ink in inks}
        found = max(counts, key=counts.get)
        # The background: the band less the letters and a GUI pixel round them, where the font's soft edges blend
        # the ink into the panel and would read as dark panel.
        lettering = np.zeros(band.shape[:2], bool)
        for ink in inks:
            lettering |= np.abs(band - rgb(ink)).max(-1) <= near
        reach = max(1, int(round(s)))
        padded = np.pad(lettering, reach)
        fringe = np.zeros_like(lettering)
        for dy in range(-reach, reach + 1):
            for dx in range(-reach, reach + 1):
                fringe |= padded[reach + dy:reach + dy + lettering.shape[0], reach + dx:reach + dx + lettering.shape[1]]
        back = luminance(band[~fringe])
        ratio = float(contrast(np.percentile(back, 10), luminance(rgb(found)))) if len(back) else None
        out["labels"][text] = {"counts": {f"{k:06x}": v for k, v in counts.items()}, "ink": f"{found:06x}",
                               "contrast_darkest_tenth": ratio}
    return out
