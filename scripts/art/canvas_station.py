"""Coppermine's station kit in the pack's materials (#504 interface Phase 3, Dec 26).

Coppermine's StationUi draws its rim, panels, slots, progress bars and buttons from GUI sprites under
coppermine:gui/sprites/station/ (the mod's own copies replay its old flat fills). These are the pack's copies, made
from pieces the pack already has, so the station screens match the game's built screens:

- frame: the painted panel's riveted copper frame round a walnut floor, at the 3 GUI pixels the station art leaves.
- panel: see-through walnut with a fine brass line along its top, where the mod's panel has its light line.
- slot, slot_disabled, ghost_slot: the painted socket; dimmed; and darkened with the mod's brass corner brackets.
- progress_background, progress_fill: a sunken walnut track; a pale grained bar the mod tints with the bar's colour.
- button, _highlighted: the pack's copper button (widget/button and its lit state) cut to 3-pixel caps, so the
  mod's small square buttons keep whole corners and no rivet is cut in half.
- button_disabled: the same button in pale pewter, since the mod labels a disabled button in dark brown.
- button_primary(_highlighted): the copper button with a brass rim inside its edge.
- button_selected(_highlighted, _disabled): pressed walnut in a brass rim, like a socket; a selected tab is usually
  also disabled, and must still read as chosen.

Sizes and nine-slice borders are in GUI pixels, as the game reads them, whatever the edition's scale.
"""
import numpy as np
from PIL import Image

from art import canvas_guides as guides

NAMESPACE = "coppermine:gui/sprites/station/"
BRASS = np.array([232, 190, 104], dtype=np.float64)
BUTTON = (20, 18)  # the mod's own button sprite's size, so a default 18-high button draws its rows unsliced


def nine_slice(w, h, border):
    return {"gui": {"scaling": {"type": "nine_slice", "width": w, "height": h, "border": border}}}


def _rgba(image):
    return np.asarray(image.convert("RGBA"), dtype=np.float64)


def _image(a):
    return Image.fromarray(np.clip(np.rint(a), 0, 255).astype(np.uint8), "RGBA")


def _ring(w, h, inset, width):
    """A WIDTH-pixel band INSET pixels inside a W by H rectangle's edge."""
    y, x = np.mgrid[0:h, 0:w]
    d = np.minimum(np.minimum(x, w - 1 - x), np.minimum(y, h - 1 - y))
    return (d >= inset) & (d < inset + width)


def _brass(a, mask, shade=None):
    """A's pixels under MASK in brass, keeping a little of their own light (or SHADE) so it reads as metal."""
    out = a.copy()
    light = (shade if shade is not None else a[..., :3].mean(-1)) / 160.0
    out[mask, :3] = np.clip(BRASS * (0.72 + 0.36 * light[mask, None]), 0, 255)
    return out


def walnut(socket, w, h, scale, tone=1.0):
    floor = np.asarray(guides.walnut_floor(socket, w, h, scale).convert("RGB"), dtype=np.float64) * tone
    return np.dstack([floor, np.full((h, w), 255.0)])


def frame(pieces, socket, scale, size=64):
    """The riveted copper frame, 4 GUI pixels wide with its rivets in the corners, round walnut."""
    px = round(size * scale)
    game = Image.new("RGBA", (size, size), (73, 56, 44, 255))  # the mod's dark rim centre: a dark panel
    for x, y in ((0, 0), (1, 0), (0, 1)):  # the game panels' cut corners, where the painted frame is clear
        for cx, cy in ((x, y), (size - 1 - x, y), (x, size - 1 - y), (size - 1 - x, size - 1 - y)):
            game.putpixel((cx, cy), (0, 0, 0, 0))
    built = guides.compose_screen(game, pieces, scale * 16, socket, frame=3.5, bezel=3.5)
    built = built.resize((px, px), Image.LANCZOS) if built.size != (px, px) else built
    # The painted panel's dark outer edge carries a trace of the guide's magenta; make it dark copper.
    a = _rgba(built)
    outer = ~_ring(px, px, round(2 * scale), px) & (a[..., 2] > a[..., 1] + 12)
    lum = a[..., :3].mean(-1)
    a[outer, :3] = np.stack([lum * 1.25, lum * 0.75, lum * 0.55], -1)[outer]
    return _image(a)


def panel(socket, scale, size=(64, 32), alpha=228):
    w, h = round(size[0] * scale), round(size[1] * scale)
    a = walnut(socket, w, h, scale, tone=0.9)
    a[..., 3] = alpha
    line = max(1, round(scale))
    a[:line] = _brass(a, np.ones((h, w), bool))[:line]
    a[:line, :, 3] = 255
    a[line:line + max(1, line // 2), :, :3] *= 0.7  # the line's shadow on the walnut
    return _image(a)


def slot_disabled(slot):
    return guides.dim_widget(slot, grey=0.7, dark=0.3)


def ghost_slot(slot, scale):
    """The socket darkened, with the mod's brass brackets on its corners (5 of its 18 pixels along each side)."""
    a = _rgba(slot)
    a[..., :3] *= 0.5
    n = a.shape[0]
    unit = n / 18
    y, x = np.mgrid[0:n, 0:n]
    edge = (x < unit) | (x >= n - unit) | (y < unit) | (y >= n - unit)
    near = lambda v: (v < 5 * unit) | (v >= n - 5 * unit)
    a = _brass(a, edge & near(x) & near(y), shade=np.full((n, n), 150.0))
    return _image(a)


def progress_background(socket, scale, size=(32, 8)):
    w, h = round(size[0] * scale), round(size[1] * scale)
    a = walnut(socket, w, h, scale, tone=0.55)
    line = max(1, round(scale / 2))
    a[:line, :, :3] *= 0.55  # sunken: shadowed under its top edge
    return _image(a)


def progress_fill(materials, scale, size=(32, 8)):
    """A near-white bar with the copper's grain in it: the mod multiplies it by the bar's colour."""
    w, h = round(size[0] * scale), round(size[1] * scale)
    grain = np.asarray(materials.swatches["copper"].convert("L").resize((w, h), Image.LANCZOS), dtype=np.float64)
    grain = (grain - grain.mean()) / (grain.std() + 1e-6)
    lum = np.clip(232 + 10 * grain, 205, 255)
    line = max(1, round(scale / 2))
    lum[:line] = 255
    lum[-line:] *= 0.86
    return _image(np.dstack([lum, lum, lum, np.full((h, w), 255.0)]))


def small_button(wide, scale, cap=3, size=BUTTON):
    """A game-style button (200 by 20 GUI pixels, rivets 9 in from each end) cut down to SIZE: CAP-pixel ends and
    rows, and a middle taken from the button's own riveted-free middle."""
    k = wide.width / 200
    src = _rgba(wide)
    c, w, h = round(cap * k), round(size[0] * k), round(size[1] * k)
    rows = np.r_[0:c, c:c + (h - 2 * c), src.shape[0] - c:src.shape[0]]
    mid0 = round(100 * k) - (w - 2 * c) // 2
    cols = np.r_[0:c, mid0:mid0 + (w - 2 * c), src.shape[1] - c:src.shape[1]]
    out = _image(src[rows][:, cols])
    target = (round(size[0] * scale), round(size[1] * scale))
    return out.resize(target, Image.LANCZOS) if out.size != target else out


def pale(button, colour=(182, 174, 152)):
    """A disabled button: pale pewter with the button's own shading, light enough for the mod's dark muted label
    (the game's disabled buttons are dark, but the mod writes a disabled label in dark brown)."""
    a = _rgba(button)
    lum = a[..., :3].mean(-1)
    solid = a[..., 3] > 128
    norm = lum / max(1.0, float(lum[solid].mean()) if solid.any() else 1.0)
    a[..., :3] = np.asarray(colour, dtype=np.float64) * np.clip(0.72 + 0.28 * norm, 0.45, 1.15)[..., None]
    return _image(a)


def primary(button, scale):
    a = _rgba(button)
    h, w = a.shape[:2]
    ring = _ring(w, h, round(1.25 * scale), max(1, round(0.75 * scale))) & (a[..., 3] > 128)
    return _image(_brass(a, ring))


def selected(socket, scale, size=BUTTON):
    """Pressed walnut in a brass rim, from the painted socket stretched to the button's size."""
    w, h = round(size[0] * scale), round(size[1] * scale)
    a = _rgba(guides.socket_at(socket, w, h))
    floor = walnut(socket, w, h, scale, tone=0.8)
    edge = _ring(w, h, 0, max(1, round(1.5 * scale)))
    a[~edge, :3] = floor[~edge, :3]
    a = _brass(a, edge & ~_ring(w, h, 0, max(1, round(0.5 * scale))))
    a[_ring(w, h, 0, max(1, round(0.5 * scale))), :3] *= 0.45
    return _image(a)


def sprites(edition, pieces, socket, materials, scale):
    """Every station sprite: name -> (image, .mcmeta dict or None). EDITION(resource) opens one of the edition's
    already written interface textures (the copper button and its states, the socket)."""
    slot = edition("minecraft:gui/sprites/container/slot").resize((round(18 * scale),) * 2, Image.LANCZOS)
    plain = small_button(edition("minecraft:gui/sprites/widget/button"), scale)
    lit = small_button(edition("minecraft:gui/sprites/widget/button_highlighted"), scale)
    dim = pale(plain)
    chosen = selected(socket, scale)
    border = 3
    made = {
        "frame": (frame(pieces, socket, scale), nine_slice(64, 64, 4)),
        "panel": (panel(socket, scale), nine_slice(64, 32, {"left": 1, "top": 2, "right": 1, "bottom": 1})),
        "slot": (slot, None),
        "slot_disabled": (slot_disabled(slot), None),
        "ghost_slot": (ghost_slot(slot, scale), None),
        "progress_background": (progress_background(socket, scale), nine_slice(32, 8, 1)),
        "progress_fill": (progress_fill(materials, scale), nine_slice(32, 8, 1)),
        "button": (plain, nine_slice(*BUTTON, border)),
        "button_highlighted": (lit, nine_slice(*BUTTON, border)),
        "button_disabled": (dim, nine_slice(*BUTTON, border)),
        "button_primary": (primary(plain, scale), nine_slice(*BUTTON, border)),
        "button_primary_highlighted": (primary(lit, scale), nine_slice(*BUTTON, border)),
        "button_selected": (chosen, nine_slice(*BUTTON, border)),
        "button_selected_highlighted": (guides.lit_widget(chosen, scale), nine_slice(*BUTTON, border)),
        "button_selected_disabled": (chosen, nine_slice(*BUTTON, border)),
    }
    return made


def theme(materials):
    """station_theme.json: the tooltip in the pack's walnut with a copper border (the text colours stay the mod's,
    which already read on walnut and on the station art's parchment)."""
    hexed = lambda rgb, alpha=255: "#%02x%02x%02x%02x" % (alpha, *(int(round(min(255, max(0, c)))) for c in rgb))
    walnut, copper = materials.means["walnut"], materials.means["copper"]
    return {"tooltip": {"background": hexed(walnut * 0.55, 0xf0), "border_start": hexed(copper * 1.25 + 20),
                        "border_end": hexed(copper * 0.6)}}
