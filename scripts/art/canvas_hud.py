"""Copper & Canvas: the interface's colour variants and HUD extras, made from the pack's own paintings (Dec 26).

The game draws many sprites as colour variants of one drawing: hearts poisoned, withered, frozen, absorbing, on a
mount or in hardcore, each blinking; the hunger drumstick; seven boss bar colours and the horse's jump bar. A
recolour (recolour) takes our painting of the base sprite and gives it the variant's colours, as the game's own pair
shows them: our painting's light, ranked, is laid on the variant's palette ranked the same way, so its shading,
gloss and grain stay ours, and where the variant draws a pattern the base doesn't (a frozen heart's frost, a
hardcore heart's eyes) that pattern is added on top, enlarged with Scale2x. The bars are recoloured glass in our
own frame (glass_bar, boss_bar); their notches are our own copper dividers (notches). The offhand slot is cut from
our hotbar, the list separators from our copper, the menu veils from our walnut, and a hanging sign's editor from
that wood's own painted planks.
"""
import numpy as np
from PIL import Image, ImageFilter

from art import canvas
from art import canvas_sprites as sprites

LUMA = np.array([0.299, 0.587, 0.114])


def _rgba(image):
    return np.asarray(image.convert("RGBA"), dtype=np.float64)


def _lum(a):
    return a[..., :3] @ LUMA


def _blur(a, sigma):
    """A 2D array blurred with a Gaussian of SIGMA pixels (separable, edges repeated)."""
    if sigma <= 0:
        return a
    r = max(1, int(3 * sigma))
    k = np.exp(-0.5 * (np.arange(-r, r + 1) / sigma) ** 2)
    k /= k.sum()
    p = np.pad(a, r, mode="edge")
    p = np.apply_along_axis(lambda row: np.convolve(row, k, mode="valid"), 1, p)
    return np.apply_along_axis(lambda col: np.convolve(col, k, mode="valid"), 0, p)


def _image(a):
    return Image.fromarray(np.clip(np.rint(a), 0, 255).astype(np.uint8), "RGBA")


def recolour(ours, game_base, game_variant, ratio=(0.55, 1.8), pattern=1.0):
    """Our painting of GAME_BASE in GAME_VARIANT's colours. Each of the base's colours stands for a class (a heart's
    body, its shadow, its gloss); the variant's mean over a class is that class's new colour. Our pixels are ranked by
    light and laid on the classes in the base's own proportions, then keep their light relative to the class (within
    RATIO), so our shading survives. Whatever the variant draws within a class beyond its mean (a pattern) is added,
    enlarged with Scale2x, times PATTERN. The alpha is ours."""
    o, b, v = _rgba(ours), _rgba(game_base), _rgba(game_variant)
    factor = max(1, round(o.shape[1] / b.shape[1]))
    shown = b[..., 3] > 0
    keys, inverse, counts = np.unique(b[shown][:, :3], axis=0, return_inverse=True, return_counts=True)
    inverse = inverse.ravel()
    means = np.array([v[shown][inverse == k, :3].mean(0) for k in range(len(keys))])
    order = np.argsort(keys @ LUMA)
    weights = counts[order] / counts.sum()
    centres = np.cumsum(weights) - weights / 2
    ref_lum, ref_rgb = (keys @ LUMA)[order], means[order]
    lit = o[..., 3] > 0
    out = o.copy()
    if lit.any():
        light = _lum(o)
        ranks = np.empty(lit.sum())
        ranks[np.argsort(light[lit], kind="stable")] = (np.arange(lit.sum()) + 0.5) / lit.sum()
        rgb = np.stack([np.interp(ranks, centres, ref_rgb[:, c]) for c in range(3)], -1)
        ref = np.interp(ranks, centres, ref_lum)
        keep = np.clip(light[lit] / np.maximum(ref, 1), *ratio)
        out[lit, :3] = rgb * keep[:, None]
    # the variant's pattern: what it draws beyond each class's mean, on the base's own pixels
    residual = np.zeros(b.shape[:2] + (3,))
    label = np.full(b.shape[:2], -1)
    label[shown] = inverse
    for k in range(len(keys)):
        here = label == k
        residual[here] = v[here, :3] - means[k]
    residual[~shown | (v[..., 3] == 0)] = 0
    big = sprites.enlarge(np.concatenate([residual + 256, shown[..., None] * 1.0], -1), factor)
    big = big[: o.shape[0], : o.shape[1]]
    if big.shape[:2] == o.shape[:2]:
        soft = np.stack([_blur(big[..., c] - 256, factor / 6) for c in range(3)], -1)
        out[lit, :3] += pattern * soft[lit]
    out[..., :3] = np.clip(out[..., :3], 0, 255)
    return _image(out)


def flash(ours, game_base, game_variant, toward=(255, 250, 240), amount=0.85):
    """Our painting lit where the game's variant lights its base (a heart container's white blinking outline): the
    pixels whose light the variant raises, enlarged with Scale2x and softened, are taken AMOUNT of the way to
    TOWARD."""
    o, b, v = _rgba(ours), _rgba(game_base), _rgba(game_variant)
    factor = max(1, round(o.shape[1] / b.shape[1]))
    raised = np.clip((_lum(v) - _lum(b)) / np.maximum(255 - _lum(b), 1), 0, 1) * (v[..., 3] > 0)
    big = sprites.enlarge(raised[..., None], factor)[..., 0][: o.shape[0], : o.shape[1]]
    big = _blur(big, factor / 4)
    t = np.clip(big * amount, 0, 1)[..., None] * (o[..., 3:] > 0)
    o[..., :3] = o[..., :3] * (1 - t) + np.array(toward, dtype=np.float64) * t
    return _image(o)


def cut(ours, game_shape, grow=0):
    """Our painting kept only where the game's sprite is drawn (an air bubble's bursting fragments), the shape
    enlarged with Scale2x and grown by GROW of our pixels."""
    o = _rgba(ours)
    factor = max(1, round(o.shape[1] / game_shape.width))
    shape = sprites.enlarge(_rgba(game_shape)[..., 3:] > 0, factor)[..., 0][: o.shape[0], : o.shape[1]]
    mask = Image.fromarray(np.uint8(shape * 255), "L")
    if grow:
        mask = mask.filter(ImageFilter.MaxFilter(2 * grow + 1))
    o[..., 3] = np.minimum(o[..., 3], np.asarray(mask, dtype=np.float64))
    return _image(o)


def offhand(hotbar, game_offhand, hotbar_width=182, half=11, fade=6):
    """The offhand slot (29x24 in GUI pixels, its frame on one side) from our hotbar: the first slot's left half
    and the last slot's right half, crossfaded where they meet, placed where the game's frame is."""
    h = _rgba(hotbar)
    scale = h.shape[1] / hotbar_width
    w = round(half * scale)
    left, right = h[:, :w], h[:, -w:]
    frame = np.concatenate([left, right], 1)
    f = min(fade, w // 2)
    if f:  # across the join, the left half running on into the right half (each extended past its edge)
        t = np.linspace(0, 1, 2 * f)[None, :, None]
        from_left = np.concatenate([left[:, w - f:], left[:, -1:].repeat(f, 1)], 1)
        from_right = np.concatenate([right[:, :1].repeat(f, 1), right[:, :f]], 1)
        frame[:, w - f: w + f] = from_left * (1 - t) + from_right * t
    g = _rgba(game_offhand)
    ys, xs = np.nonzero(g[..., 3] > 0)
    out = np.zeros((round(g.shape[0] * scale), round(g.shape[1] * scale), 4))
    x0, y0 = round(xs.min() * scale), round(ys.min() * scale)
    fh, fw = min(frame.shape[0], out.shape[0] - y0), min(frame.shape[1], out.shape[1] - x0)
    out[y0:y0 + fh, x0:x0 + fw] = frame[:fh, :fw]
    return _image(out)


def _hue_mask(a, spread=0.09):
    """The glass of a bar: its coloured pixels whose hue is near their commonest hue."""
    rgb = a[..., :3]
    chroma = rgb.max(-1) - rgb.min(-1)
    hsv = np.asarray(Image.fromarray(np.uint8(np.clip(rgb, 0, 255))).convert("HSV"), dtype=np.float64) / 255
    coloured = (chroma > 40) & (a[..., 3] > 0)
    if not coloured.any():
        return coloured, 0.0
    hist = np.bincount(np.int64(hsv[..., 0][coloured] * 36) % 36, minlength=36)
    peak = (hist.argmax() + 0.5) / 36
    near = np.abs(((hsv[..., 0] - peak) + 0.5) % 1 - 0.5) < spread
    return coloured & near, peak


def glass_of(image):
    """Where a bar's glass is (its commonest coloured hue), as a boolean array."""
    return _hue_mask(_rgba(image))[0]


def glass_bar(ours, colours):
    """Our glass bar in other colours: its glass pixels (the commonest hue) take, column by column, the hue and
    saturation of COLOURS (an (our width, 3) array of target colours) and keep their light relative to the glass's
    mean; the frame and dividers are left as they are."""
    a = _rgba(ours)
    glass, _ = _hue_mask(a)
    if not glass.any():
        return _image(a)
    light = _lum(a)
    mean = light[glass].mean()
    target = np.asarray(colours, dtype=np.float64)[None, : a.shape[1]].repeat(a.shape[0], 0)
    rgb = target * (light / mean)[..., None]
    a[glass, :3] = np.clip(rgb[glass], 0, 255)
    return _image(a)


def columns_of(game_bar, width, rows=(1, 4)):
    """The mean colour of each column of a game bar's inside rows, stretched to WIDTH of ours."""
    g = _rgba(game_bar)
    inside = g[rows[0]:rows[1]]
    weight = (inside[..., 3:] > 0) * 1.0
    cols = (inside[..., :3] * weight).sum(0) / np.maximum(weight.sum(0), 1)
    factor = width / g.shape[1]
    return cols[np.minimum((np.arange(width) / factor).astype(int), g.shape[1] - 1)]


def _wrap_x(a, fade):
    """A strip made to repeat left to right: its last FADE columns crossfaded into its first, so the result
    (FADE narrower) runs on into itself."""
    w = a.shape[1] - fade
    out = a[:, :w].copy()
    t = np.linspace(0, 1, fade + 2)[1:-1][None, :, None]
    out[:, :fade] = a[:, w:] * (1 - t) + a[:, :fade] * t
    return out


def plain_bar(ours, pitch, ends, divider=6):
    """Our segmented bar with its dividers taken out, for the bars the game draws without notches. One segment
    between its dividers (PITCH apart, DIVIDER wide) is made to repeat and runs from ENDS to the other end,
    crossfaded into the caps; across its glass each row is the segments' median, with half the pane's own texture
    laid back on, so the glass is one smooth tube rather than repeating panes."""
    a = _rgba(ours)
    h, w = a.shape[:2]
    first = ends + pitch // 2  # a segment's interior, clear of the divider at each end
    lo, hi = first - pitch // 2 + divider, first + pitch // 2 - divider
    fade = max(2, (hi - lo) // 4)
    tile = _wrap_x(a[:, lo:hi], fade)
    glass, _ = _hue_mask(a)
    inside = glass[:, ends:w - ends]
    if inside.any():
        rows = inside.mean(1) > 0.5
        span = a[:, ends:w - ends]
        profile = np.median(np.where(inside[..., None], span, np.nan), axis=1)
        profile = np.where(np.isnan(profile), tile.mean(1), profile)
        texture = tile - tile.mean(1, keepdims=True)
        tile[rows] = (profile[:, None] + 0.5 * texture)[rows]
    reps = -(-w // tile.shape[1]) + 1
    strip = np.tile(tile, (1, reps, 1))[:, :w]
    span = max(2, pitch // 6)
    x = np.arange(w)
    t = (np.clip((x - ends) / span, 0, 1) * np.clip((w - ends - x) / span, 0, 1))[None, :, None]
    return _image(a * (1 - t) + strip * t)


def tint(ours, colour, amount, mask=None):
    """Our painting taken AMOUNT of the way to COLOUR scaled to each pixel's own light, where MASK (or wherever it
    is drawn)."""
    a = _rgba(ours)
    c = np.asarray(colour, dtype=np.float64)
    light = _lum(a)
    toned = c[None, None] * (light / max(c @ LUMA, 1))[..., None]
    t = amount * ((a[..., 3] > 0) if mask is None else mask)[..., None]
    a[..., :3] = np.clip(a[..., :3] * (1 - t) + toned * t, 0, 255)
    return _image(a)


def divider(ours, centre, half, rows):
    """One of our bar's dividers as a sprite piece: the columns CENTRE-HALF..CENTRE+HALF over ROWS, opaque at the
    middle and fading at the sides. The bar's own glass beside the divider becomes a soft shadow, since the piece
    lies over glass of any colour."""
    a = _rgba(ours)
    glass = _hue_mask(a)[0]
    piece = a[rows[0]:rows[1], centre - half: centre + half].copy()
    beside = glass[rows[0]:rows[1], centre - half: centre + half]
    piece[beside, :3] = 18
    piece[beside, 3] *= 0.45
    edge = np.abs(np.arange(2 * half) - half + 0.5) / half
    piece[..., 3] *= np.clip((1 - edge) * 2.2, 0, 1)[None, :]
    return piece


def notches(game_overlay, piece, scale, rows):
    """A boss bar's notched overlay with our dividers at the game's notches (the columns its overlay darkens most)."""
    g = _rgba(game_overlay)
    core = g[2, :, 3]
    marks = core >= core.max() * 0.99 if core.max() > 0 else np.zeros_like(core, bool)
    out = np.zeros((round(g.shape[0] * scale), round(g.shape[1] * scale), 4))
    x = 0
    while x < len(marks):
        if marks[x]:
            end = x
            while end + 1 < len(marks) and marks[end + 1]:
                end += 1
            centre = round((x + end + 1) / 2 * scale)
            half = piece.shape[1] // 2
            lo, hi = max(0, centre - half), min(out.shape[1], centre + half)
            out[rows[0]:rows[1], lo:hi] = piece[:, lo - (centre - half): piece.shape[1] - ((centre + half) - hi)]
            x = end + 1
        else:
            x += 1
    return _image(out)


def separator(copper, game_separator, scale, period):
    """A list's header or footer separator as a copper rail: our copper, seamless across PERIOD of our pixels, its
    game-lit row lit and its game-shadowed row darkened, at the game's opacities raised so the rail reads."""
    g = _rgba(game_separator)
    h = round(g.shape[0] * scale)
    swatch = copper.convert("RGB").resize((period, max(h, 4)), Image.LANCZOS)
    rail = np.asarray(canvas.seamless_x(swatch).convert("RGBA"), dtype=np.float64)[:h]
    out = np.zeros((h, period, 4))
    rows = np.minimum((np.arange(h) / scale).astype(int), g.shape[0] - 1)
    for y in range(h):
        light = g[rows[y], 0, :3].mean() / 255
        tone = 1.25 if light > 0.5 else 0.55
        out[y, :, :3] = np.clip(rail[y, :, :3] * tone + (sprites.HIGHLIGHT - rail[y, :, :3]) * 0.25 * (light > 0.5), 0, 255)
        out[y, :, 3] = min(255, g[rows[y], 0, 3] * 1.0 + 150)
    return _image(out)


def veil(walnut, game_veil, size, darken=0.6, grain=0.5):
    """A menu's see-through background (the game's is black at a fixed opacity) as our walnut at that opacity:
    a seamless tile SIZE across, darkened by DARKEN so text stays readable on it, its grain at GRAIN of its painted
    contrast, since full grain over a blurred world reads as lines across it (Test 15)."""
    g = _rgba(game_veil)
    tile = walnut.convert("RGB").resize((size, size), Image.LANCZOS)
    tile = canvas.seamless_x(tile)
    tile = canvas.seamless_x(tile.transpose(Image.Transpose.TRANSPOSE)).transpose(Image.Transpose.TRANSPOSE)
    a = np.asarray(tile.convert("RGBA"), dtype=np.float64)
    mean = a[..., :3].reshape(-1, 3).mean(0)
    a[..., :3] = (mean + (a[..., :3] - mean) * grain) * darken
    a[..., 3] = g[..., 3].mean()
    return _image(a)


def hanging_sign(game_sign, wood, scale, chains):
    """A hanging sign editor's background from that wood's painted block: the game's wood pixels take our block at
    the same place (both are block-sized), shaded by the game's own light so its board edges and bracket read. The
    chains (CHAINS, a boolean array in the game's pixels: where every wood's sign agrees) keep the game's iron,
    enlarged with Scale2x."""
    g = _rgba(game_sign)
    factor = round(scale)
    size = (g.shape[1] * factor, g.shape[0] * factor)
    painted = np.asarray(wood.convert("RGBA").resize(size, Image.LANCZOS), dtype=np.float64)
    big = sprites.enlarge(np.concatenate([g, np.asarray(chains, dtype=np.float64)[..., None]], -1), factor)
    big = big[: size[1], : size[0]]
    iron = big[..., 4] > 0.5
    woody = (big[..., 3] > 0) & ~iron
    light = _lum(big)
    ref = light[woody].mean() if woody.any() else 1
    shade = np.clip(light / max(ref, 1), 0.55, 1.35)
    out = big[..., :4].copy()
    out[woody, :3] = np.clip(painted[woody, :3] * shade[woody, None], 0, 255)
    return _image(out)
