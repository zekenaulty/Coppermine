"""The other mods' interfaces in the pack's materials (#504 interface Phase 4, Dec 26).

Each mod is drawn the way it draws itself (notes/interface-plan.md, "How each kind of interface is drawn"):

- JEI: nine-slice panels, buttons, slots, tabs and a scrollbar, made from the pieces the pack already has. Its
  windows and side lists are an oak board in the riveted copper frame (oak_frame), as the game's container screens
  are, so JEI's dark text reads on them as on a chest. The recipe area is the station kit's paper, the slots the
  painted socket, the buttons the kit's copper buttons, the scrollbar the kit's walnut track and copper thumb, the
  search field the game's text field and the category tabs the game's tab, drawn at JEI's size. JEI's small icons
  and its brewing stand are retinted (copper_canvas.INTERFACE_SPRITES).
- Jade: its default theme (jade_themes/dark.json) in walnut with a copper border, like the station tooltip.
- FTB Quests: a copy of its theme file with a seamless walnut background and a copper widget border, and FTB
  Library's three button textures from the pack's copper button.
- Lootr: its toast background is the game's toast as the pack builds it.

Sizes and nine-slice borders are in GUI pixels, as the game reads them, whatever the edition's scale.
"""
import json

import numpy as np
from PIL import Image

from art import canvas_guides as guides
from art.canvas_station import _image, _rgba, _ring, nine_slice, oak

J = "jei:gui/sprites/"
FRAME = 4  # the oak frame's border, GUI pixels: the copper frame is 3.5 wide

# resource -> how it is made: "oak_frame"; ("station", sprite); ("game", resource, w, h) a pack texture drawn at
# w by h GUI pixels by its own nine-slice; ("copy", resource) a pack texture as it is; ("socket", w) the painted
# socket at w GUI pixels; ("tab", selected) a category tab (tab). Each gets the .mcmeta that goes with it.
JEI = {
    J + "gui_background_v2": "oak_frame",
    J + "ingredient_list_background_v2": "oak_frame",
    J + "bookmark_list_background_v2": "oak_frame",
    J + "interactive_ingredient_tooltip_background": "oak_frame",
    J + "catalyst_tab_v2": "oak_frame",
    J + "recipe_options_tab_v2": "oak_frame",
    J + "recipe_preview_background_v2": ("station", "paper"),
    J + "single_recipe_background_v2": ("station", "paper"),
    J + "ingredient_list_slot_background_v2": ("socket", 18),
    J + "bookmark_list_slot_background_v2": ("socket", 18),
    J + "recipe_catalyst_slot_background_v2": ("socket", 18),
    J + "slot": ("socket", 18),
    J + "output_slot": ("socket", 26),
    J + "button_enabled_v2": ("station", "button"),
    J + "button_highlight_v2": ("station", "button_highlighted"),
    J + "button_disabled_v2": ("station", "button_disabled"),
    J + "button_pressed_v2": ("station", "button_selected"),
    J + "button_pressed_highlight_v2": ("station", "button_selected_highlighted"),
    J + "scrollbar_background_v2": ("station", "scroll_track"),
    J + "scrollbar_marker_v2": ("station", "button"),
    J + "search_background_v2": ("copy", "minecraft:gui/sprites/widget/text_field"),
    J + "tab_selected": ("tab", True),
    J + "tab_unselected": ("tab", False),
}
LOOTR = {"lootr:gui/sprites/toast/container_alert": ("copy", "minecraft:gui/sprites/toast/advancement")}
FTB_BUTTONS = {"ftblibrary:gui/nord_button": "minecraft:gui/sprites/widget/button",
               "ftblibrary:gui/nord_button_hovered": "minecraft:gui/sprites/widget/button_highlighted",
               "ftblibrary:gui/nord_button_disabled": "minecraft:gui/sprites/widget/button_disabled"}
SPRITES = {**JEI, **LOOTR}
QUEST_BACKGROUND = "copper_canvas:gui/quest_background"  # FTB Quests' tiled background, 64 GUI pixels square
QUEST_TILE = 64


def oak_frame(pieces, socket, grain, scale, border=FRAME):
    """An oak board in the painted panel's riveted copper frame, BORDER GUI pixels wide, as a nine-slice whose middle
    is exactly one seamless oak tile (GRAIN, canvas_station.oak_tile), so the game repeats it without a break."""
    s = round(scale)
    tw, th = grain.width // s, grain.height // s
    gw, gh = tw + 2 * border, th + 2 * border
    game = Image.new("RGBA", (gw, gh), (198, 198, 198, 255))  # the game's light panel: an oak board
    for x, y in ((0, 0), (1, 0), (0, 1)):  # the game panels' cut corners
        for cx, cy in ((x, y), (gw - 1 - x, y), (x, gh - 1 - y), (gw - 1 - x, gh - 1 - y)):
            game.putpixel((cx, cy), (0, 0, 0, 0))
    built = guides.compose_screen(game, pieces, scale * 16, socket, frame=3.5, bezel=3.5)
    size = (gw * s, gh * s)
    built = built.resize(size, Image.LANCZOS) if built.size != size else built
    a = _rgba(built)
    outer = ~_ring(size[0], size[1], 2 * s, max(size)) & (a[..., 2] > a[..., 1] + 12)  # the guide's magenta trace
    lum = a[..., :3].mean(-1)
    a[outer, :3] = np.stack([lum * 1.25, lum * 0.75, lum * 0.55], -1)[outer]
    board = _rgba(oak(grain, scale, edge=False, pale=0.0))
    a[border * s:border * s + grain.height, border * s:border * s + grain.width] = board
    return _image(a), nine_slice(gw, gh, border)


def tab(frame, scale, selected, size=24):
    """A JEI category tab, SIZE GUI pixels square: the oak frame drawn a little taller and cut off above its bottom
    edge, so the tab opens into the window below it, as the game's creative tabs do; an unselected tab is darker."""
    image, meta = frame
    drawn = _rgba(render_nine(image, meta["gui"]["scaling"], size, size + FRAME, scale))
    drawn = drawn[:round(size * scale)]
    if not selected:
        drawn[..., :3] *= 0.72
    return _image(drawn)


def render_nine(image, scaling, w, h, scale):
    """IMAGE (a pack sprite with SCALING, its .mcmeta's gui.scaling) drawn at W by H GUI pixels as the game draws a
    nine-slice: corners once, edges and middle repeated at the sprite's own size."""
    s = round(scale)
    sw, sh = scaling["width"], scaling["height"]
    b = scaling["border"]
    b = {"left": b, "right": b, "top": b, "bottom": b} if isinstance(b, int) else b
    a = _rgba(image.resize((sw * s, sh * s), Image.LANCZOS) if image.size != (sw * s, sh * s) else image)
    xs = _axis(sw, w, b["left"], b["right"])
    ys = _axis(sh, h, b["top"], b["bottom"])
    px = np.repeat(np.asarray(xs) * s, s) + np.tile(np.arange(s), len(xs))
    py = np.repeat(np.asarray(ys) * s, s) + np.tile(np.arange(s), len(ys))
    return _image(a[py][:, px])


def _axis(size, target, first, last):
    """For each of TARGET GUI pixels, the sprite pixel the game draws there: the first and last borders once, the
    middle repeated."""
    middle = max(1, size - first - last)
    out = []
    for i in range(target):
        if i < first:
            out.append(i)
        elif i >= target - last:
            out.append(size - (target - i))
        else:
            out.append(first + (i - first) % middle)
    return out


def sprites(edition, scaling_of, pieces, socket, grain, scale, station):
    """JEI's and Lootr's sprites: resource -> (image, .mcmeta dict or None). EDITION(resource) opens one of the
    edition's interface textures, SCALING_OF(resource) its gui.scaling (or None), STATION(name) one of the station
    kit's sprites as (image, .mcmeta dict)."""
    s = round(scale)
    socket_image = edition("minecraft:gui/sprites/container/slot")
    made = {}
    frame = None
    for resource, how in SPRITES.items():
        if how == "oak_frame":
            frame = frame or oak_frame(pieces, socket, grain, scale)
            made[resource] = frame
        elif how[0] == "station":
            made[resource] = station(how[1])
        elif how[0] == "tab":
            frame = frame or oak_frame(pieces, socket, grain, scale)
            made[resource] = (tab(frame, scale, how[1]), None)
        elif how[0] == "socket":
            w = how[1]
            made[resource] = (socket_image.resize((w * s, w * s), Image.LANCZOS), None)
        elif how[0] == "copy":
            scaling = scaling_of(how[1])
            made[resource] = (edition(how[1]), None if scaling is None else {"gui": {"scaling": scaling}})
        elif how[0] == "game":
            _, base, w, h = how
            scaling = scaling_of(base)
            image = edition(base)
            made[resource] = (render_nine(image, scaling, w, h, scale) if scaling else
                              image.resize((w * s, h * s), Image.LANCZOS), None)
    return made


def ftb_buttons(edition, scaling_of, scale):
    """FTB Library's nord buttons (200 by 20 GUI pixels, drawn whole) from the pack's copper button and its states,
    as the game draws a 200-wide button."""
    out = {}
    for resource, base in FTB_BUTTONS.items():
        image, scaling = edition(base), scaling_of(base)
        out[resource] = render_nine(image, scaling, 200, 20, scale) if scaling else image
    return out


def quest_background(socket, scale, calm=0.25, depth=0.85, soften=0.55):
    """FTB Quests' tiled background: the pack's sunken walnut, QUEST_TILE GUI pixels square, repeating both ways.
    The grain is enlarged so that one seamless repeat fills the whole tile: at the slot's own grain the walnut
    repeated every 22 GUI pixels and read as stripes behind the quests. It is a little darker (DEPTH), CALM of the
    way to its own grey, and its grain is SOFTEN as strong, so the repeat sits back and the quest icons stand out."""
    s = round(scale)
    side = QUEST_TILE * s
    across = socket.width * 0.4 * 18 * scale / socket.width  # walnut_floor's repeat at grain 1, image pixels
    floor = guides.walnut_floor(socket, side, side, scale, grain=side / across)
    floor = floor.resize((side, side), Image.LANCZOS) if floor.size != (side, side) else floor
    a = np.asarray(floor.convert("RGB"), dtype=np.float64)
    grey = a.mean(-1, keepdims=True)
    a = (a * (1 - calm) + grey * calm) * depth
    mean = a.reshape(-1, 3).mean(0)
    a = mean + (a - mean) * soften
    return Image.fromarray(np.clip(np.rint(a), 0, 255).astype(np.uint8), "RGB").convert("RGBA")


def _hex(rgb, alpha=None):
    r, g, b = (int(round(min(255, max(0, c)))) for c in rgb)
    return "#%02X%02X%02X" % (r, g, b) if alpha is None else "#%02X%02X%02X%02X" % (alpha, r, g, b)


MOD_NAME = "#9DB8FF"  # the mod name's usual blue, made pale enough to read on walnut


def jade_theme(materials):
    """Jade's default theme (jade_themes/dark.json) in the station tooltip's walnut and copper. Jade writes the
    mod's name in the game's dark blue, which can't be read on walnut; it gets a pale blue."""
    walnut, copper = materials.means["walnut"], materials.means["copper"]
    light, dark = _hex(copper * 1.1 + 10), _hex(copper * 0.6)
    return {"version": 100,
            "tooltipStyle": {"backgroundColor": _hex(walnut * 0.55), "borderColor": [light, light, dark, dark]},
            "text": {"modNameStyle": {"color": MOD_NAME, "italic": True}}}


FTB_KEYS = {
    "background": "@background@; color=#FFFFFFFF; tile_size=" + str(QUEST_TILE),
    "key_reference_background": "@background@; color=#FFFFFFFF; tile_size=" + str(QUEST_TILE),
    "chapter_panel_background": "hollow_rectangle:{{widget_border}}; round_edges + {{background}}; color=#D8D8D8; padding=1",
    "context_menu": "hollow_rectangle:{{widget_border}}; round_edges + {{background}}; color=#D8D8D8; padding=1",
    "selected_chapter_highlight_1": "#60C08040",
    "selected_chapter_highlight_2": "#28C08040",
    "hover_text_color": "#FFE7A8",
    "widget_border": "@border@",
}


def ftb_theme(game_text, materials):
    """FTB Quests' theme file (GAME_TEXT, its ftb_quests_theme.txt) with the pack's walnut background and copper
    widget border; every other line, and every line this doesn't know, is kept. Raises if a key it sets is gone."""
    copper = materials.means["copper"]
    values = {"background": QUEST_BACKGROUND.replace(":", ":textures/") + ".png", "border": _hex(copper * 0.55)}
    seen, lines = set(), []
    for line in game_text.splitlines():
        key, sep, rest = line.partition(":")
        name = key.strip()
        if sep and name in FTB_KEYS and not line.startswith((" ", "\t", "#")):
            spacing = rest[:len(rest) - len(rest.lstrip())]
            value = FTB_KEYS[name]
            for placeholder, text in values.items():
                value = value.replace(f"@{placeholder}@", text)
            lines.append(f"{key}:{spacing}{value}")
            seen.add(name)
        else:
            lines.append(line)
    missing = set(FTB_KEYS) - seen
    if missing:
        raise ValueError(f"FTB Quests' theme no longer has {sorted(missing)}")
    return "\n".join(lines) + "\n"


def dumps(meta):
    return json.dumps(meta, indent=2) + "\n"


def regions(alpha):
    """The opaque regions of a sheet (ALPHA, an L image), each as its bounding box (x0, y0, x1, y1) in sheet pixels:
    the 4-connected parts of its non-clear pixels, largest first. Create packs several panels on one sheet and
    draws each on its own, so each is framed on its own."""
    solid = np.asarray(alpha) > 0
    h, w = solid.shape
    seen = np.zeros_like(solid)
    boxes = []
    for y0 in range(h):
        for x0 in range(w):
            if not solid[y0, x0] or seen[y0, x0]:
                continue
            stack, xs, ys = [(y0, x0)], [], []
            seen[y0, x0] = True
            while stack:
                y, x = stack.pop()
                xs.append(x)
                ys.append(y)
                for ny, nx in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
                    if 0 <= ny < h and 0 <= nx < w and solid[ny, nx] and not seen[ny, nx]:
                        seen[ny, nx] = True
                        stack.append((ny, nx))
            boxes.append((len(xs), (min(xs), min(ys), max(xs) + 1, max(ys) + 1)))
    return [box for _, box in sorted(boxes, reverse=True)]


def split(rgba, box, dark=24):
    """BOX cut wherever two panels on a sheet meet edge to edge: two neighbouring rows (or columns) both dark
    outline wherever they are opaque, across most of the box, are one panel's last outline and the next one's
    first. Returns the boxes, recursively split."""
    x0, y0, x1, y1 = box
    a = np.asarray(rgba)[y0:y1, x0:x1]
    opaque = a[..., 3] > 0
    black = opaque & (a[..., :3].max(-1) < dark)

    def lines(axis):
        count = opaque.sum(axis=axis)
        full = black.sum(axis=axis)
        span = opaque.shape[1 - axis]
        return (count > 0.6 * span) & (full == count)

    for axis, horizontal in ((1, True), (0, False)):
        outline = lines(axis)
        for i in range(2, len(outline) - 3):
            if outline[i] and outline[i + 1]:
                if horizontal:
                    first, second = (x0, y0, x1, y0 + i + 1), (x0, y0 + i + 1, x1, y1)
                else:
                    first, second = (x0, y0, x0 + i + 1, y1), (x0 + i + 1, y0, x1, y1)
                return split(rgba, _shrink(rgba, first), dark) + split(rgba, _shrink(rgba, second), dark)
    return [box]


def _shrink(rgba, box):
    """BOX trimmed to its opaque pixels."""
    x0, y0, x1, y1 = box
    inner = rgba.getchannel("A").crop(box).getbbox()
    return box if inner is None else (x0 + inner[0], y0 + inner[1], x0 + inner[2], y0 + inner[3])


PANEL_GREY = (198, 198, 198)


def light_band(panel, dark=24, least=8, plain=6):
    """PANEL (one panel cut from a Create sheet) with its title band, if it has one, turned into the panel's own light
    grey: the band is the run of plain rows under the top outline (Create's grey or brass plate, its highlight and
    shade rows included) down to the next black line, judged across the middle of the panel. Create writes its
    titles in a dark colour on that plate; built as it is, the plate would become sunken walnut and the title would
    vanish into it, so it becomes oak. Only each row's own plate colour changes, not the outline or bevel at its
    ends. A tab standing above the outline (the postbox's) is passed over, and a plate counts as plain while its
    colour varies by PLAIN or less across the middle (the postbox's blue band varies by 4.9; Dec 26)."""
    a = np.asarray(panel.convert("RGBA")).copy()
    h, w = a.shape[:2]
    if h < least + 4 or w < 16:
        return panel
    middle = a[:, w // 10:w - w // 10]
    top = 0
    while top < h and middle[top, :, 3].min() == 0:
        top += 1  # a tab standing above the outline
    if top + least + 4 > h or middle[top, :, :3].max() >= dark:
        return panel  # no top outline
    bottom = top + 1
    while bottom < h:
        row = middle[bottom]
        if row[..., 3].min() == 0:
            return panel
        colour = row[:, :3].astype(int)
        if colour.max() < dark:
            break  # the black line under the band
        if colour.std(0).max() > plain:
            return panel  # not a plain plate
        bottom += 1
    if bottom - 1 - top < least or bottom >= h:
        return panel
    for y in range(top + 1, bottom):
        plate = np.median(middle[y, :, :3], 0)
        same = (np.abs(a[y, :, :3].astype(int) - plate).max(-1) <= 6) & (a[y, :, 3] > 0)
        a[y, same, :3] = PANEL_GREY
    return Image.fromarray(a, "RGBA")


PAPER_LIGHT = 225  # Create's text fields (248, 248, 236) and clipboard paper (255, 250, 238); its grey is 198


def paper_fields(panel, least=24):
    """Create's cream text fields and paper on PANEL (every channel at least PAPER_LIGHT, LEAST texels or more), as
    a mask, with PANEL where they were in its grey: the board is drawn under them like the rest of the panel, then
    paled into the station kit's paper (compose_screen's PAPER), so the dark text Create writes there still reads
    (Dec 26: built like any recess they turned walnut)."""
    a = np.asarray(panel.convert("RGBA")).copy()
    cream = (a[..., 3] == 255) & (a[..., :3].min(-1) >= PAPER_LIGHT)
    labels, count = guides._components(cream)
    mask = np.zeros_like(cream)
    for n in range(1, count + 1):
        part = labels == n
        if part.sum() >= least:
            mask |= part
    a[mask, :3] = PANEL_GREY
    return mask, Image.fromarray(a, "RGBA")


def build_sheet(game, pieces, size, socket, smallest=24):
    """A Create GUI sheet built from the pack's pieces on its exact layout, each panel on it on its own
    (guides.compose_screen): the board in the copper frame, recesses in walnut, cream fields in paper
    (paper_fields), slots in the socket, marks inlaid. Regions smaller than SMALLEST GUI pixels both ways (loose
    buttons and marks packed beside the panels) are left as the game drew them, enlarged. Returns the sheet at the
    edition's size."""
    scale = size / 16
    rgba = game.convert("RGBA")
    s = round(scale)
    out = rgba.resize((rgba.width * s, rgba.height * s), Image.NEAREST)
    boxes = [part for box in regions(rgba.getchannel("A")) for part in split(rgba, box)]
    for x0, y0, x1, y1 in boxes:
        if x1 - x0 < smallest and y1 - y0 < smallest:
            continue
        paper, panel = paper_fields(light_band(rgba.crop((x0, y0, x1, y1))))
        built = guides.compose_screen(panel, pieces, size, socket, paper=paper)
        region = out.crop((x0 * s, y0 * s, x1 * s, y1 * s))
        drawn = np.asarray(built.getchannel("A")) > 0
        a = np.asarray(region).copy()
        a[drawn] = np.asarray(built)[drawn]
        out.paste(Image.fromarray(a, "RGBA"), (x0 * s, y0 * s))
    return out


# Create's sheets built from the pack's pieces: the Phase 4 pilot (the inventory drawn under its screens, the filter
# and toolbox screens), and from Dec 26, by Zeke's decision on #504, every other sheet of panels. Create's sheets of
# loose sprites stay Create's: the builder frames a lone arrow or shadow as if it were a panel (JEI's widgets), and
# its icons, value bars, train-map markers and widgets are marks it would leave as drawn anyway.
CREATE_SHEETS = ["create:gui/" + name for name in (
    "player_inventory", "filters", "toolbox",
    "assemble", "clipboard", "computer", "curiosities", "curiosities_2", "display_link", "factory_gauge",
    "filters_2", "frogport_and_mailbox", "requester", "schedule", "schedule_2", "schematics", "schematics_2",
    "sequencer", "stock_keeper", "stock_keeper_categories", "threshold_switch")]

# Create's advancement tab background is its dripstone cut brick, texel for texel, as the game's tabs are its
# blocks: the pack's own painting of that block takes its place.
CREATE_TWINS = {"create:gui/advancements": "create:block/palettes/stone_types/brick/dripstone_cut_brick"}
