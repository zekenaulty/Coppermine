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

Step 4 moved the screens' hand-drawn shapes onto the kit, with these pieces:

- paper, wash, well: an oak card with a fine dark edge; the oak see-through; sunken walnut with a shadowed top edge.
  Paper and wash are as big as one seamless oak tile, so where the game repeats their middle the grain runs on.
- rule: a brass divider. cover: opaque walnut lined in brass top and bottom, for a menu opened over slots.
- board: the village board, oak planks (a joint every 18 GUI rows, where the mod draws its plank lines) in a walnut
  frame with a walnut heading band 28 GUI pixels deep; three planks as wide as the oak tile repeat.
- tile, tile_on: the Channels and block-face grids' small walnut tile with a fine copper edge; lifted, in brass.
- button_danger(_highlighted): the copper button turned red, for a filter that hides things.
- scroll_track(_highlighted), scroll_thumb(_highlighted, _pressed, _disabled), scroll_grip(_disabled): a sunken
  walnut track in brass; a copper thumb, lit under the cursor and more when dragged, pewter when unusable.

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


def tiled(w, h):
    return {"gui": {"scaling": {"type": "tile", "width": w, "height": h}}}


def _swatch(materials, name, w, h):
    s = materials.swatches[name]
    reps = (-(-w // s.width), -(-h // s.height))
    a = np.tile(np.asarray(s, dtype=np.float64), (reps[1], reps[0], 1))[:h, :w]
    return np.dstack([a, np.full((h, w), 255.0)])


def oak_tile(materials, scale):
    """The panel's oak made to repeat both ways, its sides a whole number of GUI pixels: the game repeats a sliced
    sprite's middle at its own size, so a piece built on this tile repeats without a break in the grain."""
    from art import canvas
    t = canvas.seamless_x(materials.swatches["board"].convert("RGB"))
    t = canvas.seamless_x(t.transpose(Image.ROTATE_90)).transpose(Image.ROTATE_270)
    size = (max(1, round(t.width / scale)) * round(scale), max(1, round(t.height / scale)) * round(scale))
    return t.resize(size, Image.LANCZOS) if size != t.size else t


def oak(tile, scale, edge=True, alpha=255, pale=0.4):
    """TILE, PALE of the way to the station art's parchment, so a dark label reads on it as on paper. With EDGE, one
    GUI pixel of the tile's own wrap-around frames it, its outer half darkened: a nine-slice border of 1."""
    a = np.dstack([np.asarray(tile.convert("RGB"), dtype=np.float64), np.full((tile.height, tile.width), 255.0)])
    a[..., :3] = a[..., :3] * (1 - pale) + np.array([226, 212, 182]) * pale
    if edge:
        e = round(scale)
        a = np.pad(a, ((e, e), (e, e), (0, 0)), mode="wrap")
        a[_ring(a.shape[1], a.shape[0], 0, max(1, round(scale / 2))), :3] *= 0.55
    a[..., 3] = alpha
    return _image(a)


def well(socket, scale, size=(64, 64)):
    w, h = round(size[0] * scale), round(size[1] * scale)
    a = walnut(socket, w, h, scale, tone=0.85)
    line = max(1, round(scale / 2))
    a[:line, :, :3] *= 0.55
    a[:, :line, :3] *= 0.7
    return _image(a)


def rule(scale):
    n = max(2, round(4 * scale))
    a = np.zeros((n, n, 4))
    a[..., :3] = BRASS * 0.85
    a[..., 3] = 255
    return _image(a)


def cover(socket, scale, size=(64, 32)):
    w, h = round(size[0] * scale), round(size[1] * scale)
    a = walnut(socket, w, h, scale, tone=0.75)
    line = max(1, round(scale))
    a[:line] = _brass(a, np.ones((h, w), bool))[:line]
    a[-line:] = _brass(a, np.ones((h, w), bool), shade=np.full((h, w), 90.0))[-line:]
    return _image(a)


def board(tile, socket, scale, planks=3):
    """Oak planks in a walnut frame 3 GUI pixels wide, under a walnut heading band 28 deep. The middle the game repeats
    is PLANKS planks, each 18 rows deep, cut from different rows of TILE and as wide as it, their joints in rows 11,
    29 and so on, where the mod's own board draws them; each plank's top meets the one before under a joint, so the
    repeat doesn't show."""
    f, top, deep = round(3 * scale), round(28 * scale), round(18 * scale)
    grain = np.asarray(tile.convert("RGB"), dtype=np.float64)
    if grain.shape[0] < deep * planks:
        grain = np.tile(grain, (-(-deep * planks // grain.shape[0]), 1, 1))
    step = (grain.shape[0] - deep) // max(1, planks - 1) if planks > 1 else 0
    joint = max(1, round(scale / 2))
    cut = []
    for n in range(planks):
        plank = grain[n * step:n * step + deep].copy()
        plank[-joint:] *= 0.5
        plank[-2 * joint:-joint] *= 0.85
        cut.append(plank)
    middle = np.roll(np.concatenate(cut), round(12 * scale), axis=0)
    w, h = middle.shape[1] + 2 * f, top + middle.shape[0] + f
    a = walnut(socket, w, h, scale, tone=0.6)
    a[top:top + middle.shape[0], f:f + middle.shape[1], :3] = middle
    return _image(a)


def tile(socket, scale, on):
    n = round(16 * scale)
    a = walnut(socket, n, n, scale, tone=1.05 if on else 0.7)
    edge = _ring(n, n, 0, max(1, round(scale / 2)))
    if on:
        a = _brass(a, edge)
    else:
        a[edge, :3] = np.array([150, 82, 48]) * 0.8
    return _image(a)


def danger(button):
    a = _rgba(button)
    lum = a[..., :3].mean(-1, keepdims=True) / 140.0
    a[..., :3] = np.clip(np.array([176, 58, 44]) * (0.35 + 0.75 * lum), 0, 255)
    return _image(a)


def scroll_track(socket, scale, hot):
    w, h = round(6 * scale), round(16 * scale)
    a = walnut(socket, w, h, scale, tone=0.45 if hot else 0.6)
    a = _brass(a, _ring(w, h, 0, max(1, round(scale / 2))), shade=np.full((h, w), 110.0))
    return _image(a)


def scroll_thumb(materials, scale, state):
    w, h = round(4 * scale), round(16 * scale)
    if state == "disabled":
        a = np.dstack([np.full((h, w, 3), 160.0) * np.array([1.0, 0.97, 0.88]), np.full((h, w), 255.0)])
    else:
        a = _swatch(materials, "copper", w, h)
        lift = {"plain": 0.0, "highlighted": 0.16, "pressed": 0.3}[state]
        a[..., :3] = a[..., :3] + (255 - a[..., :3]) * lift
    line = max(1, round(scale / 2))
    a[:line, :, :3] = a[:line, :, :3] + (255 - a[:line, :, :3]) * 0.55
    a[-line:, :, :3] *= 0.55
    return _image(a)


def scroll_grip(scale, live):
    w, h = round(2 * scale), round(4 * scale)
    a = np.zeros((h, w, 4))
    colour = np.array([110, 56, 30]) if live else np.array([96, 96, 88])
    line = max(1, round(scale))
    a[:line, :, :3], a[:line, :, 3] = colour, 255
    a[-line:, :, :3], a[-line:, :, 3] = colour, 255
    return _image(a)


def sprites(edition, pieces, socket, materials, scale):
    """Every station sprite: name -> (image, .mcmeta dict or None). EDITION(resource) opens one of the edition's
    already written interface textures (the copper button and its states, the socket)."""
    slot = edition("minecraft:gui/sprites/container/slot").resize((round(18 * scale),) * 2, Image.LANCZOS)
    plain = small_button(edition("minecraft:gui/sprites/widget/button"), scale)
    lit = small_button(edition("minecraft:gui/sprites/widget/button_highlighted"), scale)
    dim = pale(plain)
    chosen = selected(socket, scale)
    grain = oak_tile(materials, scale)
    paper, wash, planks = oak(grain, scale), oak(grain, scale, edge=False, alpha=110), board(grain, socket, scale)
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
        "button_danger": (danger(plain), nine_slice(*BUTTON, border)),
        "button_danger_highlighted": (danger(lit), nine_slice(*BUTTON, border)),
        "paper": (paper, nine_slice(paper.width // round(scale), paper.height // round(scale), 1)),
        "wash": (wash, tiled(wash.width // round(scale), wash.height // round(scale))),
        "well": (well(socket, scale), nine_slice(64, 64, 1)),
        "rule": (rule(scale), None),
        "cover": (cover(socket, scale), nine_slice(64, 32, {"left": 0, "top": 1, "right": 0, "bottom": 1})),
        "board": (planks, nine_slice(planks.width // round(scale), planks.height // round(scale),
                                     {"left": 3, "top": 28, "right": 3, "bottom": 3})),
        "tile": (tile(socket, scale, False), nine_slice(16, 16, 1)),
        "tile_on": (tile(socket, scale, True), nine_slice(16, 16, 1)),
        "scroll_track": (scroll_track(socket, scale, False), nine_slice(6, 16, 1)),
        "scroll_track_highlighted": (scroll_track(socket, scale, True), nine_slice(6, 16, 1)),
        "scroll_grip": (scroll_grip(scale, True), None),
        "scroll_grip_disabled": (scroll_grip(scale, False), None),
    }
    thumb = {"left": 0, "top": 1, "right": 0, "bottom": 1}
    for state, name in (("plain", "scroll_thumb"), ("highlighted", "scroll_thumb_highlighted"),
                        ("pressed", "scroll_thumb_pressed"), ("disabled", "scroll_thumb_disabled")):
        made[name] = (scroll_thumb(materials, scale, state), nine_slice(4, 16, thumb))
    return made


MUTED = 0x514638  # StationUi.MUTED, the mod's quieter text on paper


def theme(materials, paper=None):
    """station_theme.json: the tooltip in the pack's walnut with a copper border. The text colours stay the mod's,
    which read on walnut, except MUTED: with PAPER (the pack's paper sprite) it is deepened, keeping its hue, until
    it reaches canvas_text.TARGET over the darkest tenth of the paper (Dec 26: the mod's grey gave 4.1:1 on the
    pack's oak paper). The mod's ERROR red is drawn on paper and on dark panels alike, where no one colour reads on
    both, so it is left to the mod."""
    from art import canvas_text
    hexed = lambda rgb, alpha=255: "#%02x%02x%02x%02x" % (alpha, *(int(round(min(255, max(0, c)))) for c in rgb))
    walnut, copper = materials.means["walnut"], materials.means["copper"]
    made = {"tooltip": {"background": hexed(walnut * 0.55, 0xf0), "border_start": hexed(copper * 1.25 + 20),
                        "border_end": hexed(copper * 0.6)}}
    if paper is not None:
        a = np.asarray(paper.convert("RGBA"), dtype=np.float64)
        dark = np.percentile(canvas_text.luminance(a[a[..., 3] > 128][:, :3]), 10)
        muted = canvas_text.rgb(MUTED)
        k = 1.0
        while k > 0.3 and canvas_text.contrast(dark, canvas_text.luminance(np.rint(muted * k))) < canvas_text.TARGET:
            k -= 0.02
        if k < 1.0:
            made["text"] = {"muted": "#%02x%02x%02x" % tuple(int(c) for c in np.rint(muted * k))}
    return made
