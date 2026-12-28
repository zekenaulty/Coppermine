"""Copper & Canvas: the game's small interface sprites in the pack's materials, without paint (Dec 26).

A retint keeps a game sprite's exact shape and its light levels and moves them onto the pack's painted materials:
copper from the button, oak from the panel's board, walnut from the socket's floor, and the inlay's walnut-to-brass
ramp for marks. Each sprite has a role (copper_canvas.INTERFACE_SPRITES), which says which material its greys
become; coloured pixels (a red cross, a green tick, a purple bow) keep their colour, so they mean what they meant.
The pixel shapes are enlarged with Scale2x, which keeps a pixel drawing's hard edges and rounds its diagonals,
then the material's painted grain is laid over them, so a small sprite sits among painted ones without drifting from
the game's drawing.
"""
import numpy as np
from PIL import Image

from art import canvas_guides as guides

HIGHLIGHT = np.array([255, 228, 172], dtype=np.float64)  # the brass the brightest bevels reach
# Each material's own tone stands at this game grey: the game's panel grey for the board, its button grey for copper
# and its dark list grey for walnut. Darker greys run down to an outline near black, lighter ones up to brass.
BASE = {"board": 198, "copper": 139, "walnut": 55}
CHROMA = 48  # a pixel whose channels spread wider than this is a colour to keep, not a grey to move


def scale2x(a):
    """One Scale2x pass over an (h, w, channels) array: each pixel becomes four, a corner taking its neighbour's value
    where two neighbours agree and the others don't, so diagonal edges step at half the size and straight edges stay
    straight. Every channel is compared, so alpha and any label channel travel with the colour."""
    p = np.pad(a, ((1, 1), (1, 1), (0, 0)), mode="edge")
    up, right, left, down = p[:-2, 1:-1], p[1:-1, 2:], p[1:-1, :-2], p[2:, 1:-1]
    same = lambda x, y: (x == y).all(-1)
    corners = (
        same(left, up) & ~same(left, down) & ~same(up, right), up,
        same(up, right) & ~same(up, left) & ~same(right, down), right,
        same(down, left) & ~same(down, right) & ~same(left, up), left,
        same(right, down) & ~same(right, up) & ~same(down, left), down)
    h, w, c = a.shape
    out = np.empty((h * 2, w * 2, c), a.dtype)
    for (dy, dx), (when, value) in zip(((0, 0), (0, 1), (1, 0), (1, 1)), zip(corners[::2], corners[1::2])):
        out[dy::2, dx::2] = np.where(when[..., None], value, a)
    return out


def enlarge(a, factor):
    """A pixel drawing (h, w, channels) made FACTOR times larger: Scale2x passes for the first three doublings, then
    plain repeats, so a 512x edition is still crisp."""
    passes = 0
    while factor >= 2 and passes < 3 and factor % 2 == 0:
        a = scale2x(a)
        factor //= 2
        passes += 1
    if factor > 1:
        a = a.repeat(factor, axis=0).repeat(factor, axis=1)
    return a


class Materials:
    """The painted materials a retint draws on, each as a repeating swatch with its mean colour."""

    def __init__(self, copper, board, walnut):
        self.swatches = {"copper": copper.convert("RGB"), "board": board.convert("RGB"), "walnut": walnut.convert("RGB")}
        self.means = {name: np.asarray(s, dtype=np.float64).reshape(-1, 3).mean(0) for name, s in self.swatches.items()}

    def colour(self, name, grey):
        """The material NAME's colour for game greys GREY (an array, 0 to 255): its own tone at BASE[name], an outline
        near black at 0, the brass highlight at 255."""
        grey = np.asarray(grey, dtype=np.float64)[..., None]
        base, mean = BASE[name], self.means[name]
        dark = mean * (0.12 + 0.88 * np.clip(grey / base, 0, 1))
        light = mean + (HIGHLIGHT - mean) * np.clip((grey - base) / (255 - base), 0, 1)
        return np.where(grey <= base, dark, light)

    def grain(self, name, width, height, scale):
        """The material's painted texture over WIDTH by HEIGHT pixels as a light factor near 1: its fine marks
        without its overall tone, at the scale it is painted at for SCALE pixels to a GUI pixel."""
        from PIL import ImageFilter
        swatch = self.swatches[name]
        k = max(0.25, scale / 4)
        if abs(k - 1) > 0.01:
            swatch = swatch.resize((max(8, round(swatch.width * k)), max(8, round(swatch.height * k))), Image.LANCZOS)
        tiled = np.asarray(guides._tile_to(swatch, width, height), dtype=np.float64).mean(-1)
        blurred = np.asarray(Image.fromarray(np.clip(tiled, 0, 255).astype(np.uint8))
                             .filter(ImageFilter.GaussianBlur(max(1.0, scale * 1.5))), dtype=np.float64)
        return np.clip(tiled / np.maximum(blurred, 1), 0.85, 1.15)


def _grey(rgb):
    return rgb.mean(-1)


def _chroma(rgb):
    return rgb.max(-1) - rgb.min(-1)


def retint(game, role, materials, scale):
    """GAME, a small sprite, in the pack's materials at SCALE pixels to a GUI pixel, by ROLE:

    copper: every grey becomes copper (buttons, scrollers, handles, the beacon's buttons)
    plate: copper, its body too even where the game coloured it (the recipe book's green "filter on" plate: the tick
        on it says so)
    framed: the sprite's body (its commonest colour) becomes oak and its other greys copper (tabs, plaques)
    field: the body becomes walnut and the other greys copper (the anvil's name field)
    inset: dark greys become walnut and light ones copper (text fields, checkboxes, dark backgrounds)
    mark: greys move along the inlay's walnut-to-brass ramp (arrows, ticks, level marks, icons)
    keep: the colours stay; only the shape is enlarged (the cartography table's paper maps)

    Coloured pixels keep their colour in every role; every pixel keeps its alpha."""
    rgba = np.asarray(game.convert("RGBA"), dtype=np.float64)
    rgb, alpha = rgba[..., :3], rgba[..., 3]
    grey, coloured = _grey(rgb), _chroma(rgb) > CHROMA
    opaque = alpha > 0
    label = np.zeros(grey.shape, np.int64)  # 0 keep, 1 copper, 2 board, 3 walnut, 4 inlay
    if role in ("copper", "plate"):
        label[:] = 1
    elif role in ("framed", "field"):
        colours, counts = np.unique(rgba[opaque & ~coloured][:, :3], axis=0, return_counts=True)
        label[:] = 1
        if len(colours):
            body = colours[int(np.argmax(counts))]
            label[(np.abs(rgb - body).sum(-1) <= 6)] = 2 if role == "framed" else 3
    elif role == "inset":
        label[:] = np.where(grey < 70, 3, 1)
    elif role == "mark":
        label[:] = 4
    keep = coloured
    if role == "plate":
        colours, counts = np.unique(rgba[opaque][:, :3], axis=0, return_counts=True)
        if len(colours):
            keep = coloured & (np.abs(rgb - colours[int(np.argmax(counts))]).sum(-1) > 6)
    label[keep] = 0
    if role == "keep":
        label[:] = 0
    mapped = rgb.copy()
    names = {1: "copper", 2: "board", 3: "walnut"}
    for code, name in names.items():
        where = label == code
        if code == 3:  # walnut stays a dark floor, for white text: black is deep walnut, a light field its own tone
            mapped[where] = materials.colour(name, np.minimum(grey[where], 85) * 0.5 + 25)
        else:
            mapped[where] = materials.colour(name, grey[where])
    if (label == 4).any():
        mapped[label == 4] = guides._inlay_colour(grey[label == 4] / 255)
    stack = np.dstack([np.rint(mapped), alpha, label]).astype(np.int64)
    big = enlarge(stack, int(round(scale)))
    out = big[..., :3].astype(np.float64)
    h, w = out.shape[:2]
    for code, name in list(names.items()) + [(4, "board"), (0, "board")]:
        where = big[..., 4] == code
        if where.any():
            strength = 0.5 if code in (0, 4) else 1.0
            factor = 1 + (materials.grain(name, w, h, scale) - 1) * strength
            out[where] *= factor[where][..., None]
    rgba = np.dstack([np.clip(np.rint(out), 0, 255), big[..., 3]]).astype(np.uint8)
    return Image.fromarray(rgba, "RGBA")


def slot_hint(game, socket, scale, materials):
    """A slot hint (the horse's saddle and armour slots, the loom's banner, dye and pattern slots, the crafter's
    disabled slot, the bundle's slots) as the pack's socket with the game's hint inlaid: an 18-pixel sprite is a
    whole slot and gets the whole socket; a 16-pixel one is drawn inside a slot and gets the socket's floor. The hint
    is every texel unlike the sprite's well (its commonest colour), off the slot's own bevel, in the inlay's ramp."""
    rgba = np.asarray(game.convert("RGBA"), dtype=np.float64)
    h, w = rgba.shape[:2]
    whole = w >= 18
    size = round(18 * scale)
    full = guides.socket_at(socket, size, size)
    if whole:
        base = full.resize((round(w * scale), round(h * scale)), Image.LANCZOS) if (w, h) != (18, 18) else full
    else:
        inset = round(scale)
        base = full.crop((inset, inset, inset + round(w * scale), inset + round(h * scale)))
    rgb = rgba[..., :3]
    colours, counts = np.unique(rgb.reshape(-1, 3), axis=0, return_counts=True)
    well = colours[int(np.argmax(counts))]
    hint = (np.abs(rgb - well).sum(-1) > 12) & (rgba[..., 3] > 0)
    if whole:
        hint[:1, :] = hint[-1:, :] = hint[:, :1] = hint[:, -1:] = False
    colour = guides._inlay_colour(_grey(rgb) / 255)
    coloured = _chroma(rgb) > CHROMA
    colour[coloured] = rgb[coloured]
    stack = np.dstack([np.rint(colour), hint * 255]).astype(np.int64)
    big = enlarge(stack, int(round(scale)))
    out = np.asarray(base.convert("RGBA"), dtype=np.float64).copy()
    bh, bw = min(out.shape[0], big.shape[0]), min(out.shape[1], big.shape[1])
    mask = (big[:bh, :bw, 3] > 0)[..., None] * 0.85
    out[:bh, :bw, :3] = out[:bh, :bw, :3] * (1 - mask) + big[:bh, :bw, :3] * mask
    return Image.fromarray(np.clip(np.rint(out), 0, 255).astype(np.uint8), "RGBA")


def slot_sheet(game, socket, scale):
    """A sprite made only of slots (the horse's chest slots): the pack's socket in each, clear between."""
    out = Image.new("RGBA", (round(game.width * scale), round(game.height * scale)), (0, 0, 0, 0))
    return guides.lock_screen(out, game, socket)


def bar_from(ours, width, end=3):
    """A bar WIDTH GUI pixels long cut from one of ours (the villager's experience bar from the HUD's): its two ends,
    END GUI pixels each, kept, and as much of its middle as fits between them."""
    scale = ours.height / 5 if ours.height else 1
    e, total = round(end * scale), round(width * scale)
    out = Image.new("RGBA", (total, ours.height))
    out.paste(ours.crop((0, 0, total - e, ours.height)), (0, 0))
    out.paste(ours.crop((ours.width - e, 0, ours.width, ours.height)), (total - e, 0))
    return out


def lighter(image, amount=0.3):
    """IMAGE lifted toward the brass highlight, its alpha kept (the villager's bar for experience a trade will add)."""
    rgba = np.asarray(image.convert("RGBA"), dtype=np.float64).copy()
    rgba[..., :3] += (HIGHLIGHT - rgba[..., :3]) * amount
    return Image.fromarray(np.clip(np.rint(rgba), 0, 255).astype(np.uint8), "RGBA")


def warn(image, amount=0.4, red=(190, 52, 40)):
    """IMAGE tinted toward red, its alpha kept: the recipe book's overlay for a recipe the player lacks ingredients for,
    which the game tints red."""
    rgba = np.asarray(image.convert("RGBA"), dtype=np.float64).copy()
    rgba[..., :3] += (np.array(red, dtype=np.float64) - rgba[..., :3]) * amount
    return Image.fromarray(np.clip(np.rint(rgba), 0, 255).astype(np.uint8), "RGBA")
