"""Copper & Canvas (#504): input images for requests, and the finishes that turn responses into masters.

Guides are drawn here, never copied from another pack: a layout guide is flat grey shapes in a repeating pattern,
and a silhouette is only the outline of a game texture's alpha channel, so no third-party pixels are sent. A guided
request (mod art whose UV layout must survive) enlarges the mod's own texture, and says so in its source log.
"""
import re
import zlib

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from art import tiling

SIZE = 1024
MAGENTA = (255, 0, 255)


def _canvas(tone=150):
    return Image.new("RGB", (SIZE, SIZE), (tone, tone, tone))


def bricks(rows=4, columns=2, joint=1 / 64, offset=0.5, tones=(150, 176)):
    """A running bond that repeats on every side: rows of bricks, every other row shifted by offset of a brick."""
    image = _canvas(70)
    draw = ImageDraw.Draw(image)
    height, width, gap = SIZE / rows, SIZE / columns, SIZE * joint
    for row in range(rows):
        shift = (row % 2) * offset * width
        for column in range(-1, columns + 1):
            left = column * width + shift
            tone = tones[(row + column) % len(tones)]
            for dx in (-SIZE, 0, SIZE):
                box = (left + dx + gap / 2, row * height + gap / 2, left + dx + width - gap / 2,
                       (row + 1) * height - gap / 2)
                draw.rectangle(box, fill=(tone, tone, tone))
    return image


def planks(rows=4, splits=((0.0,), (0.5,), (0.25,), (0.75,)), joint=1 / 96, tones=(140, 160, 150, 170)):
    """Horizontal boards, each row with its own end joints, repeating on every side."""
    image = _canvas(60)
    draw = ImageDraw.Draw(image)
    height, gap = SIZE / rows, SIZE * joint
    for row in range(rows):
        cuts = sorted(splits[row % len(splits)])
        edges = [c * SIZE for c in cuts] + [cuts[0] * SIZE + SIZE]
        for index, (left, right) in enumerate(zip(edges, edges[1:])):
            tone = tones[(row + index) % len(tones)]
            for dx in (-SIZE, 0):
                draw.rectangle((left + dx + gap / 2, row * height + gap / 2, right + dx - gap / 2,
                                (row + 1) * height - gap / 2), fill=(tone, tone, tone))
    return image


def grid(count=2, joint=1 / 48, tones=(150, 168)):
    """count x count square tiles, the joints falling on the canvas edges so the grid continues."""
    image = _canvas(70)
    draw = ImageDraw.Draw(image)
    step, gap = SIZE / count, SIZE * joint
    for row in range(count):
        for column in range(count):
            tone = tones[(row + column) % len(tones)]
            draw.rectangle((column * step + gap / 2, row * step + gap / 2, (column + 1) * step - gap / 2,
                            (row + 1) * step - gap / 2), fill=(tone, tone, tone))
    return image


LAYOUTS = {"bricks": bricks, "planks": planks, "grid": grid}


def layout(name, **options):
    return LAYOUTS[name](**options)


def silhouette(source):
    """The source's alpha as a flat grey shape on magenta, at full size. Only the outline is sent."""
    alpha = source.getchannel("A").resize((SIZE, SIZE), Image.NEAREST)
    image = Image.new("RGB", (SIZE, SIZE), MAGENTA)
    image.paste((160, 160, 160), mask=alpha.point(lambda a: 255 if a >= 128 else 0))
    return image


def enlarged(source):
    """A mod texture enlarged with nearest neighbour; transparent areas shown flat magenta. See-through pixels (glass,
    a glow, breaking cracks) are shown over neutral grey instead: shown as magenta, they came back painted magenta
    (the weathered iron windows' pink glass)."""
    frame = source.crop((0, 0, source.width, source.width)) if source.height > source.width else source
    big = frame.resize((SIZE, SIZE), Image.NEAREST).convert("RGBA")
    image = Image.new("RGB", (SIZE, SIZE), MAGENTA)
    image.paste(Image.alpha_composite(Image.new("RGBA", big.size, (128, 128, 128, 255)), big).convert("RGB"),
                mask=big.getchannel("A").point(lambda a: 255 if a > 0 else 0))
    return image


DOOR = (1024, 1536)
DOOR_X = 128  # the door fills x 128..896: two 768-pixel squares, upper above lower


def door(top, bottom, style="silhouette"):
    """Both halves of a door stacked as one tall picture on magenta, so one request paints a matching door."""
    make = silhouette if style == "silhouette" else enlarged
    half = DOOR_X * 6
    image = Image.new("RGB", DOOR, MAGENTA)
    image.paste(make(top).resize((half, half), Image.NEAREST), (DOOR_X, 0))
    image.paste(make(bottom).resize((half, half), Image.NEAREST), (DOOR_X, half))
    return image


def split_door(painted):
    """The upper and lower halves of a painted door, each as a 1024-pixel square."""
    half = DOOR_X * 6
    painted = painted.convert("RGB").resize(DOOR, Image.LANCZOS)
    top = painted.crop((DOOR_X, 0, DOOR_X + half, half)).resize((SIZE, SIZE), Image.LANCZOS)
    bottom = painted.crop((DOOR_X, half, DOOR_X + half, 2 * half)).resize((SIZE, SIZE), Image.LANCZOS)
    return top, bottom


def sprite_alpha(painted, source, size=None, reach=2.0):
    """A sprite painted on a transparent ground, cut to its own painted outline (#504: plants painted on a glowing
    dark ground showed that ground as a blur inside the game's blocky cut-out). The painting's alpha is kept where
    the game's shape, grown by REACH of its texels, allows it: a stray far from the shape goes, while a leaf drawn a
    little wider than the game's stays whole (a tight bound chopped leaves into fragments)."""
    painted = painted.convert("RGBA")
    if size:
        painted = painted.resize((size, size), Image.LANCZOS)
    frame = source.crop((0, 0, source.width, source.width)) if source.height > source.width else source
    shape = frame.convert("RGBA").getchannel("A").point(lambda v: 255 if v >= 128 else 0)
    shape = shape.resize(painted.size, Image.NEAREST)
    grow = int(round(reach * painted.width / frame.width))
    if grow > 0:
        shape = shape.filter(ImageFilter.MaxFilter(2 * grow + 1))
    alpha = np.minimum(np.asarray(painted.getchannel("A")), np.asarray(shape))
    out = painted.copy()
    out.putalpha(Image.fromarray(alpha.astype(np.uint8)))
    return out


def check_painted_alpha(cell, result, size, item):
    """Compare against the untouched cell, independently of RGB, masks and cleanup."""
    if (cell.mode != "RGBA" or cell.width != cell.height or result.mode != "RGBA"
            or result.size != (size, size)):
        raise ValueError(f"Expected square RGBA painted cutout for {item} at {size}px")
    alpha = cell.getchannel("A").resize((size, size), Image.Resampling.LANCZOS, reducing_gap=3.0)
    expected = np.asarray(alpha) >= 128
    actual = np.asarray(result.getchannel("A"))
    filled = int(((actual != 0) & ~expected).sum())
    lost = int(((actual != 255) & expected).sum())
    if filled or lost or expected.all() or not expected.any():
        raise ValueError(f"Painted contour mismatch for {item} at {size}px: "
                         f"{filled} clear pixels filled, {lost} solid pixels lost. "
                         "Use the transparent drawing, never the provider mask.")


def sprite_edition(image, size, sharpen=True):
    """A sprite master at an edition size: resized with its alpha (premultiplied, so the clear ground's colour
    never bleeds into the edges), then cut at half alpha as the game's cut-out layer does."""
    small = image.convert("RGBA").convert("RGBa").resize((size, size), Image.LANCZOS, reducing_gap=3.0).convert("RGBA")
    rgb, alpha = small.convert("RGB"), small.getchannel("A")
    if sharpen and size <= 128:
        rgb = rgb.filter(ImageFilter.UnsharpMask(radius=0.8 if size <= 32 else 1.0, percent=70, threshold=1))
    out = rgb.convert("RGBA")
    out.putalpha(alpha.point(lambda v: 255 if v >= 128 else 0))
    return out


def sprite_cover(master, source):
    """How much of the game's cut-out a sprite master covers in an edition at four times the game's size, as a share
    of the game's own opaque area. Plants painted from words asking for thin, airy or sparse growth came back as
    threads covering a sixth to a third of the game's shape (#504: cave, weeping and twisting vines, hanging roots);
    a well-painted plant covers about two thirds or more."""
    frame = source.crop((0, 0, source.width, source.width)) if source.height > source.width else source
    size = frame.width * 4
    painted = np.asarray(sprite_edition(master, size, sharpen=False).getchannel("A")) == 255
    game = np.asarray(frame.convert("RGBA").getchannel("A").resize((size, size), Image.NEAREST)) >= 128
    return float(painted.sum() / max(game.sum(), 1))


def _box(a, r):
    """Mean over a (2r+1)-square window, edges clamped, by summed-area tables; A is 2D or HxWxC."""
    a = np.asarray(a, dtype=np.float64)
    if r <= 0:
        return a
    s = np.pad(a, [(r + 1, r), (r + 1, r)] + [(0, 0)] * (a.ndim - 2), mode="edge").cumsum(0).cumsum(1)
    n = 2 * r + 1
    return (s[n:, n:] - s[:-n, n:] - s[n:, :-n] + s[:-n, :-n]) / (n * n)


def _components(mask):
    """(labels, count): the 4-connected regions of a small boolean grid (game texels), numbered from 1."""
    labels = np.zeros(mask.shape, np.int32)
    count = 0
    for y, x in zip(*np.nonzero(mask)):
        if labels[y, x]:
            continue
        count += 1
        labels[y, x] = count
        stack = [(y, x)]
        while stack:
            cy, cx = stack.pop()
            for ny, nx in ((cy + 1, cx), (cy - 1, cx), (cy, cx + 1), (cy, cx - 1)):
                if 0 <= ny < mask.shape[0] and 0 <= nx < mask.shape[1] and mask[ny, nx] and not labels[ny, nx]:
                    labels[ny, nx] = count
                    stack.append((ny, nx))
    return labels, count


def _grow(seeds, within, steps):
    """SEEDS grown 4-connectedly through WITHIN, at most STEPS pixels."""
    flood = seeds & within if within is not None else seeds.copy()
    flood |= seeds
    for _ in range(steps):
        grown = flood.copy()
        grown[1:] |= flood[:-1]
        grown[:-1] |= flood[1:]
        grown[:, 1:] |= flood[:, :-1]
        grown[:, :-1] |= flood[:, 1:]
        grown &= within | seeds
        if (grown == flood).all():
            break
        flood = grown
    return flood


def painted_cutout(master, source, band=1.0, limit=0.5, report=None, faces=None, keep=None):
    """A cutout taken from the painting itself (#504 transparency pilot): bool alpha at the master's size.

    The game's alpha, enlarged nearest-neighbour, steps every texel; the painted shape follows its own contour, so
    guide ground inside the steps stays opaque (a mauve band under the flour) and paint past them is cut (bone,
    flame tips). Inside a band BAND texels wide around the game's edge, the ground (flat and smooth: the guide colour
    and the soft glow the model paints round its subject) is flood-filled from ground pixels and stopped by texture
    (painted material and its outline); the rest of the band is material. Outside the band the game's alpha is kept
    exactly. A game opening the result would mostly close, or a solid piece it would mostly open, keeps the game's
    alpha and is flagged in REPORT: that is a disagreement about the model, not its edge (an RGB repair's job). KEEP
    lists texel boxes (x0, y0, x1, y1) that keep the game's alpha whatever the painting says: a hole the painting fills
    with a dark recess, closed just under LIMIT, that shows in game as a painted patch where the game sees through."""
    m = np.asarray(master.convert("RGBA"), dtype=np.float64)
    h, w = m.shape[:2]
    frame = source.crop((0, 0, source.width, source.width)) if source.height > source.width else source
    cell = w / frame.width
    texels = np.asarray(frame.convert("RGBA").getchannel("A")) >= 128
    game = np.asarray(Image.fromarray(texels.astype(np.uint8) * 255).resize((w, h), Image.NEAREST)) > 127
    r = max(1, int(round(band * cell)))
    near = _box(game, r)
    zone, far_clear, far_solid = (near > 1e-9) & (near < 1 - 1e-9), near <= 1e-9, near >= 1 - 1e-9
    lum = m[..., :3] @ np.array([0.299, 0.587, 0.114])
    k = max(2, int(round(cell / 16)))
    texture = np.sqrt(np.maximum(_box(lum * lum, k) - _box(lum, k) ** 2, 0))
    quiet = float(np.percentile(texture[far_clear], 99)) if far_clear.any() else 1.5
    busy = float(np.percentile(texture[far_solid], 10)) if far_solid.any() else 6.0
    edge = float(np.sqrt(max(quiet, 0.5) * max(busy, quiet * 1.5)))
    smooth = texture < edge
    # Smooth painted material (a warped trapdoor's swirls between its openings) must not let the ground through: a
    # pixel coloured like the nearby material blocks the flood, while the glow, a blend of ground and material, passes.
    rgb = m[..., :3]
    blur = lambda a, s: _box(_box(_box(a, s), s), s)

    def local(weight, s):
        wsum = blur(weight.astype(np.float64), s)
        return blur(rgb * weight[..., None], s) / np.maximum(wsum, 1e-6)[..., None], wsum

    ground, reach = local(far_clear, 2 * r)
    inside, _ = local(~game, r)
    ground = np.where((reach > 0.02)[..., None], ground, inside)
    material, _ = local(far_solid if far_solid.any() else game, 2 * r)
    axis = material - ground
    span = np.maximum((axis ** 2).sum(-1), 1.0)
    toward = ((rgb - ground) * axis).sum(-1) / span
    # Ground-like: a blend of ground and material (the glow), or close to the ground itself. A dark recess painted on
    # light material (a skeleton horse's black hooves on grey ground) is neither, and stays opaque.
    off_line = np.sqrt(np.maximum(((rgb - ground) ** 2).sum(-1) - toward ** 2 * span, 0))
    blend = (toward > -0.1) & (toward < 0.85) & (off_line < 0.5 * np.sqrt(span) + 20)
    near_ground = np.sqrt(((rgb - ground) ** 2).sum(-1)) < 0.5 * np.sqrt(span) + 12
    ground_like = smooth & (blend | near_ground)
    seeds = far_clear | (zone & ~game & ground_like)
    passable = (zone & ground_like) | seeds
    flood = _grow(seeds, passable, 4 * r + 8)
    alpha = np.where(zone, ~flood, game)
    # Paint the band would add that touches nothing solid (specks on the guide ground) stays clear.
    alpha &= _grow(far_solid | (game & alpha), alpha, 4 * r + 8) | game
    if faces is not None:
        # An entity skin: change nothing outside the model's faces (invisible) or on a face the game leaves wholly
        # clear (a skeleton horse's mane box: still drawn, so paint closed there floats as a thin line in game).
        allowed = np.zeros((h, w), bool)
        for x0, y0, x1, y1 in faces:
            if texels[y0:y1, x0:x1].any():
                allowed[int(y0 * cell):int(y1 * cell), int(x0 * cell):int(x1 * cell)] = True
        alpha = np.where(allowed, alpha, game)
    flags = []
    for solid, (labels, count) in ((False, _components(~texels)), (True, _components(texels))):
        big = np.asarray(Image.fromarray(labels).resize((w, h), Image.NEAREST))
        for n in range(1, count + 1):
            part = big == n
            share = float(((alpha != game) & part).sum()) / max(int(part.sum()), 1)
            if share >= limit:
                alpha[part] = game[part]
                ys, xs = np.nonzero(labels == n)
                flags.append({"kind": "solid piece mostly opened" if solid else "opening mostly closed",
                              "texels": [int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1],
                              "share": round(share, 2)})
    # After the guard, so it judges every opening exactly as it would without KEEP: a box only ever reverts itself.
    for x0, y0, x1, y1 in keep or ():
        ys, xs = slice(int(y0 * cell), int(y1 * cell)), slice(int(x0 * cell), int(x1 * cell))
        alpha[ys, xs] = game[ys, xs]
    if report is not None:
        report.update(edge=round(edge, 2), band_px=r, opened=int((game & ~alpha).sum()),
                      closed=int((~game & alpha).sum()), outside_band_changed=int(((alpha != game) & ~zone).sum()),
                      flags=flags)
    return alpha


def _wrap_components(mask):
    """(labels, count): the 4-connected regions of MASK on a torus. A tiling face continues past each edge on the
    opposite one, so a crystal the edge cuts is one region."""
    h, w = mask.shape
    labels = np.zeros((h, w), np.int32)
    count = 0
    for y, x in zip(*np.nonzero(mask)):
        if labels[y, x]:
            continue
        count += 1
        labels[y, x] = count
        stack = [(y, x)]
        while stack:
            cy, cx = stack.pop()
            for ny, nx in (((cy + 1) % h, cx), ((cy - 1) % h, cx), (cy, (cx + 1) % w), (cy, (cx - 1) % w)):
                if mask[ny, nx] and not labels[ny, nx]:
                    labels[ny, nx] = count
                    stack.append((ny, nx))
    return labels, count


def _nearest_distance(points, palette, limit=1500, seed=0):
    """Each of POINTS' (n x 3) distance to the nearest of PALETTE's (m x 3), PALETTE thinned to LIMIT."""
    if len(palette) > limit:
        palette = palette[np.random.default_rng(seed).choice(len(palette), limit, replace=False)]
    out = np.empty(len(points))
    for i in range(0, len(points), 2048):
        out[i:i + 2048] = np.min(np.linalg.norm(points[i:i + 2048, None, :] - palette[None, :, :], axis=-1), axis=1)
    return out


def _spread(palette, seed=0):
    """How far a held-out half of PALETTE lies from the other half: the material's own colour spread."""
    rng = np.random.default_rng(seed)
    pick = rng.permutation(len(palette))
    half = len(pick) // 2
    return max(float(np.percentile(_nearest_distance(palette[pick[:half]], palette[pick[half:]]), 95)), 3.0)


def _epx(mask):
    """Scale2x (EPX) of a 2-D label array: twice the size, diagonals rounded, edges crisp."""
    p = np.pad(mask, 1, mode="wrap")
    c, a, b, l, d = p[1:-1, 1:-1], p[:-2, 1:-1], p[1:-1, 2:], p[1:-1, :-2], p[2:, 1:-1]
    e0 = np.where((a == l) & (a != d) & (l != b), a, c)
    e1 = np.where((b == a) & (b != l) & (a != d), b, c)
    e2 = np.where((l == d) & (l != b) & (d != a), l, c)
    e3 = np.where((d == b) & (d != a) & (b != l), d, c)
    out = np.empty((mask.shape[0] * 2, mask.shape[1] * 2), dtype=mask.dtype)
    out[0::2, 0::2], out[0::2, 1::2], out[1::2, 0::2], out[1::2, 1::2] = e0, e1, e2, e3
    return out


def _grow_wrap(mask, texels, n):
    """MASK (n x n, 0-1) grown by TEXELS game texels, wrapping with the tile."""
    r = max(1, int(round(texels * n / 16)))
    out = mask.copy()
    for dy in range(-r, r + 1):
        for dx in range(-r, r + 1):
            out = np.maximum(out, np.roll(mask, (dy, dx), (0, 1)))
    return out


def _blur(mask, sigma):
    """A gaussian blur on the torus, by FFT, so a softened mask still wraps with the tile."""
    if sigma <= 0:
        return mask
    h, w = mask.shape
    fy, fx = np.fft.fftfreq(h)[:, None], np.fft.fftfreq(w)[None, :]
    return np.real(np.fft.ifft2(np.fft.fft2(mask) * np.exp(-2 * (np.pi * sigma) ** 2 * (fx ** 2 + fy ** 2))))


def layer_region(game_derived, game_base):
    """Where (16 x 16, 0-1) the game draws GAME_DERIVED's layer over GAME_BASE: the texels they differ in. When the
    two share almost nothing (the game shifted or redrew the base under the layer, as for copper and lapis ore), the
    texels whose colour lies outside the base's own."""
    gd = np.asarray(game_derived.convert("RGB"), dtype=np.float64)
    gb = np.asarray(game_base.convert("RGB"), dtype=np.float64)
    differ = (gd != gb).any(-1).astype(np.float64)
    if differ.mean() > 0.85:
        dl, bl = _lab(gd.reshape(-1, 3)), _lab(gb.reshape(-1, 3))
        differ = (_nearest_distance(dl, bl) > _spread(bl)).reshape(differ.shape).astype(np.float64)
    return differ


def layer_over(derived, base, game_derived, game_base, method="paint", key=None, follows=True, depth=None,
               report=None):
    """DERIVED's edition remade as BASE's edition with only DERIVED's layer on top (#504 layer graph).

    The game draws many faces as another face plus a layer: an ore is stone plus ore, mossy bricks are bricks plus
    moss, a grass side is dirt plus grass. Painted on their own, ours did not share their base, so a vein of iron sat
    in a different stone from the stone around it. Here the base comes from our own BASE edition and only the layer
    from our painting of DERIVED, where the game draws it (layer_region of GAME_DERIVED over GAME_BASE).

    METHOD "paint" (ores, moss, grass, nylium): our painting's own version of the base material is learnt from its
    texels where the game face is pure base, kept only where it also resembles BASE (so a misplaced vein is not
    learnt as stone). The layer is whatever departs from it, within the game's layer region grown by a texel. With
    KEY, an (r, g, b) hue (the purple of crying obsidian, gilded blackstone's gold), the layer is instead the texels
    that lean toward that hue beyond the base's own lean. FOLLOWS says whether our painting keeps the game's layout
    (a sheet painting does; a free tile does not): only then is its layer held to the game's region.
    METHOD "region" (podzol's and mycelium's top band, states of one block): our painting is kept exactly where the
    game's layer is, softened at its edge, for a layer too close to the base in colour for "paint" to find.
    METHOD "shade" (cracks): the layer is the game's own change of lightness, deepened by DEPTH (1.6), scaled up
    crisply (EPX) and laid over BASE: a crack is a darker line in the same material, which no colour test finds.
    METHOD "tint" (coarse dirt's pebbles, rooted dirt's roots, a suspicious block's buried find): as "shade", but the
    game's whole change of colour (lightness as a ratio, hue as a shift, DEPTH 1.0), for a layer our painting lost.
    METHOD "same": the game draws the two alike, so BASE's edition is DERIVED's.
    Returns an RGB image at BASE's size."""
    b = np.asarray(base.convert("RGB"), dtype=np.float64)
    n = b.shape[0]
    if method == "same":
        if report is not None:
            report.update(method="same")
        return Image.fromarray(b.astype(np.uint8), "RGB")
    gd = np.asarray(game_derived.convert("RGB"), dtype=np.float64)
    gb = np.asarray(game_base.convert("RGB"), dtype=np.float64)
    g = gd.shape[0]
    differ = layer_region(game_derived, game_base)
    region = np.asarray(Image.fromarray((differ * 255).astype(np.uint8)).resize((n, n), Image.NEAREST)) / 255.0
    if method in ("shade", "tint"):
        gdl, gbl = _lab(gd), _lab(gb)
        step = (1.6 if method == "shade" else 1.0) if depth is None else depth
        ratio = ((gdl[..., 0] + 5) / (gbl[..., 0] + 5)) ** step
        shift = (gdl[..., 1:] - gbl[..., 1:]) * step if method == "tint" else np.zeros((g, g, 2))
        change = np.concatenate([ratio[..., None], shift], -1) * differ[..., None] + \
            np.array([1.0, 0.0, 0.0]) * (1 - differ[..., None])
        # One label per distinct change, scaled up by EPX: the change keeps the game's crisp shapes, rounded at
        # diagonals, and its channels stay together.
        keys, labels = np.unique(np.round(change * np.array([64, 1, 1])).reshape(-1, 3), axis=0, return_inverse=True)
        labels = labels.reshape(g, g)
        while labels.shape[0] < n:
            labels = _epx(labels)
        labels = np.asarray(Image.fromarray(labels.astype(np.int32)).resize((n, n), Image.NEAREST))
        change = keys[labels] / np.array([64, 1, 1])
        change = np.stack([_blur(change[..., c] - (c == 0), n / 320) + (c == 0) for c in range(3)], -1)
        lab = _lab(b)
        out = _rgb(np.concatenate([lab[..., :1] * change[..., :1], lab[..., 1:] + change[..., 1:]], -1))
        if report is not None:
            report.update(method=method, changed=round(float(
                ((np.abs(change[..., 0] - 1) > 0.03) | (np.abs(change[..., 1:]) > 2).any(-1)).mean()), 3))
        return Image.fromarray(np.clip(out + 0.5, 0, 255).astype(np.uint8), "RGB")
    d = np.asarray(derived.convert("RGB").resize((n, n), Image.LANCZOS), dtype=np.float64)
    if method == "region":
        m = np.clip(_blur(region, n / 128), 0, 1)
        out = b * (1 - m[..., None]) + d * m[..., None]
        if report is not None:
            report.update(method="region", layer=round(float(m.mean()), 3))
        return Image.fromarray(np.clip(out + 0.5, 0, 255).astype(np.uint8), "RGB")
    # The layer is found at no more than 128 px (colour tests are costly at 512) and its mask scaled to the edition.
    s = min(n, 128)
    small = lambda a: np.asarray(Image.fromarray(a.astype(np.uint8)).resize((s, s), Image.BOX), dtype=np.float64)
    dl, bl = _lab(small(d).reshape(-1, 3)), _lab(small(b).reshape(-1, 3))
    zone = np.asarray(Image.fromarray((differ * 255).astype(np.uint8)).resize((s, s), Image.NEAREST)) / 255.0
    if key is not None:
        aim = _lab(np.array(key, dtype=np.float64))[1:]
        aim = aim / (np.linalg.norm(aim) + 1e-6)
        lean, base_lean = dl[:, 1:] @ aim, bl[:, 1:] @ aim
        far = np.clip((lean - float(np.percentile(base_lean, 99))) / max(float(np.std(base_lean)) * 2, 3.0), 0, 1)
    else:
        own = dl[(1 - _grow_wrap(zone, 1, s)).ravel() > 0.5]
        if len(own) >= 64:  # keep only what also resembles our base: a vein in the pure region is not stone
            own = own[_nearest_distance(own, bl) <= 3 * _spread(bl)]
        if len(own) < 64:
            own = bl
        far = np.clip((_nearest_distance(dl, own) - _spread(own)) / _spread(own), 0, 1)
    far = far.reshape(s, s)
    if follows:
        far = far * _grow_wrap(zone, 1, s)
    far = np.asarray(Image.fromarray((far * 255).astype(np.uint8)).resize((n, n), Image.BILINEAR)) / 255.0
    m = np.clip(_blur(far, n / 90), 0, 1)
    out = b * (1 - m[..., None]) + d * m[..., None]
    if report is not None:
        report.update(method="paint" if key is None else "key", layer=round(float(m.mean()), 3))
    return Image.fromarray(np.clip(out + 0.5, 0, 255).astype(np.uint8), "RGB")


def sway_frames(still, seed, frames=32, band=0.25, shift=1.0, lift=0.25, slant=(1, 1), wobble=0.08, blur=0.035):
    """Frames of a gust of wind crossing a face of blades (a grass top), wrapping with the tile (#504).

    The face splits into its broad shading (a blur on the torus) and its blade detail. As a band rolls across once a
    loop (along SLANT, its front bent by WOBBLE, as in glow_frames), the detail under it leans by up to SHIFT texels of
    the edition along the wind and gains LIFT more contrast; the broad shading never moves. So every frame keeps the
    still's local average: a field seen from afar, where the detail blurs away, shows no stripes, and up close the
    blades stir. A grey face stays grey, for the game's tint. SEED is unused; it is kept for the GLOW table's call."""
    rgb = np.asarray(still.convert("RGB"), dtype=np.float64)
    h, w = rgb.shape[:2]
    fy, fx = np.fft.fftfreq(h)[:, None], np.fft.fftfreq(w)[None, :]
    kernel = np.exp(-2 * (np.pi * blur * w) ** 2 * (fx ** 2 + fy ** 2))
    low = np.real(np.fft.ifft2(np.fft.fft2(rgb, axes=(0, 1)) * kernel[..., None], axes=(0, 1)))
    detail = rgb - low
    yy, xx = np.mgrid[0:h, 0:w]
    u, v = (xx + 0.5) / w, (yy + 0.5) / h
    bend = wobble * (np.sin(2 * np.pi * (u - v)) + 0.5 * np.sin(2 * np.pi * (2 * u + v) + 1.3))
    along = (slant[0] * u + slant[1] * v + bend) % 1.0
    norm = float(np.hypot(*slant)) or 1.0
    dx, dy = slant[0] / norm, slant[1] / norm
    spectrum = np.fft.fft2(detail, axes=(0, 1))
    out = []
    for k in range(frames):
        d = (along - k / frames + 0.5) % 1.0 - 0.5
        gust = np.exp(-0.5 * (d / band) ** 2)
        # Lean by a whole-face shift blended by the gust: the detail shifted SHIFT texels (exactly, on the torus, by
        # phase) where the gust is full and not at all where it is calm.
        phase = np.exp(-2j * np.pi * (fx * dx * shift + fy * dy * shift))
        moved = np.real(np.fft.ifft2(spectrum * phase[..., None], axes=(0, 1)))
        leaned = detail + (moved - detail) * gust[..., None]
        frame = low + leaned * (1 + lift * gust)[..., None]
        out.append(Image.fromarray(np.clip(np.round(frame), 0, 255).astype(np.uint8), "RGB"))
    return out


def glow_frames(still, seed, frames=16, amplitude=0.16, lo=45, hi=97, groups=None, min_group=1, wave=0.0,
                heat=0.35, band=None, gain=0.9, spill=0.3, slant=(1, 1), dusk=0.2, hot=None, dim=None, wobble=0.0,
                key=None, rise=0.0, glow=None, soften=0.0):
    """A glow made from a painted still, for a face the game keeps still (#504 glow trial): FRAMES images, nothing
    painted and nothing taken from another pack.

    Only light texels move: each texel's weight rises from the LO to the HI percentile of the face's own luminance, so
    dark mortar and shadow stay byte-identical. With GROUPS (a luminance percentile), the light falls into regions
    (a glowstone's crystals) that each pulse on their own phase, drawn from SEED; regions under MIN_GROUP texels (light
    specks in the mortar) stay still. WAVE adds a phase that travels across the face. Regions and the wave both wrap
    with the tile, so neighbouring blocks join without a seam. A texel brightens toward a hotter, whiter light (HEAT)
    and dims toward its own shade, by up to AMPLITUDE.

    BAND (a width, as a share of the loop) adds a band of light that rolls across the face once a loop, along SLANT
    (whole periods across the face: (1, 1) is a diagonal), so every block of a wall carries it at once and a wide wall
    shows it sweeping as long parallel bands. At its crest light texels gain up to GAIN toward the hot light and the
    rest SPILL of that (the mortar catches it); between crests the light settles DUSK of GAIN below the still. HOT
    names the material's own light colour (glowstone's warm gold-white, redstone's orange-red) to brighten toward;
    without it a texel brightens toward a whiter version of itself (HEAT). DIM names the colour the light settles
    toward between crests (glowstone's deep amber); without it a texel darkens in its own hue. WOBBLE bends the
    band's front by up to that share of the loop, in whole periods across the face, so it rolls rather than marches.

    KEY says which texels are "the light": None for the lightest (luminance), "dark" for the darkest (a soul sand's
    pits), or an (r, g, b) colour for the texels that lean furthest toward its hue (redstone in grey stone). LO, HI and
    GROUPS are percentiles of that measure. RISE adds a phase that climbs the face, whole loops per face height, so a
    glow seems to well up and drift upward. GLOW is a colour the moving texels are lit toward additively, like light
    from within (soul fire in the pits), instead of brightening their own colour. SOFTEN (a share of the face) blurs
    the glow's reach across the wrap, so a light fades out from where it rises instead of filling a hard shape."""
    rgba = np.asarray(still.convert("RGBA"), dtype=np.float64)
    rgb, alpha = rgba[..., :3], rgba[..., 3:]
    h, w = rgb.shape[:2]
    lum = rgb @ np.array([0.299, 0.587, 0.114])
    if key is None:
        score = lum
    elif key == "dark":
        score = -lum
    else:  # how far each texel leans toward the key's hue, beyond its own grey
        aim = np.array(key, dtype=np.float64)
        aim = aim - aim.mean()
        score = (rgb - rgb.mean(axis=-1, keepdims=True)) @ aim / max(float(aim @ aim), 1e-6)
    low, high = np.percentile(score, lo), np.percentile(score, hi)
    weight = np.clip((score - low) / max(high - low, 1e-6), 0, 1) ** 1.2
    phase = np.zeros((h, w))
    if groups is not None:
        labels, count = _wrap_components(score > np.percentile(score, groups))
        sizes = np.bincount(labels.ravel(), minlength=count + 1)
        weight = np.where((labels > 0) & (sizes[labels] >= min_group), weight, 0.0)
        rng = np.random.default_rng(zlib.crc32(seed.encode("utf-8")))
        phase = rng.random(count + 1)[labels]
    if soften:  # a gaussian on the torus, by FFT, so the softened glow still wraps with the tile
        fy, fx = np.fft.fftfreq(h)[:, None], np.fft.fftfreq(w)[None, :]
        sigma = soften * w
        kernel = np.exp(-2 * (np.pi * sigma) ** 2 * (fx ** 2 + fy ** 2))
        spread = np.real(np.fft.ifft2(np.fft.fft2(weight) * kernel))
        if groups is not None:
            phase = np.real(np.fft.ifft2(np.fft.fft2(phase * weight) * kernel)) / np.maximum(spread, 1e-6)
        weight = np.clip(spread / max(float(spread.max()), 1e-6), 0, 1)
    if rise:
        phase = phase + rise * (np.mgrid[0:h, 0:w][0] + 0.5) / h  # lower texels later: the glow climbs
    if wave:
        yy, xx = np.mgrid[0:h, 0:w]
        phase = phase + wave * (np.sin(2 * np.pi * xx / w) + np.sin(2 * np.pi * (yy / h + 0.25))) / 4
    if hot is not None:  # the material's light: a lighter texel goes nearer to it than a dark one
        hot = rgb + (np.array(hot, dtype=np.float64) - rgb) * (0.55 + 0.45 * np.clip(lum / 255, 0, 1))[..., None]
    else:
        hot = rgb + (255 - rgb) * np.array([1.0, 0.9, 0.6]) * heat
    if dim is not None:  # the light's own shade, keeping each texel's relative lightness
        shade = np.array(dim, dtype=np.float64) * (0.6 + 0.4 * np.clip(lum / 255, 0, 1))[..., None]
    if band:
        yy, xx = np.mgrid[0:h, 0:w]
        u, v = (xx + 0.5) / w, (yy + 0.5) / h
        bend = wobble * (np.sin(2 * np.pi * (u - v)) + 0.5 * np.sin(2 * np.pi * (2 * u + v) + 1.3))
        along = (slant[0] * u + slant[1] * v + bend) % 1.0
        reach = weight + spill * (1 - weight)
    out = []
    for k in range(frames):
        a = amplitude * np.sin(2 * np.pi * (k / frames + phase)) * weight
        moving = weight > 0
        if band:
            d = (along - k / frames + 0.5) % 1.0 - 0.5  # signed distance to the crest, wrapping with the tile
            crest = np.exp(-0.5 * (d / band) ** 2)
            a = a + gain * ((1 + dusk) * crest - dusk) * reach
            moving = np.ones_like(moving)
        up, down = np.clip(a, 0, None)[..., None], np.clip(-a, 0, None)[..., None]
        if glow is not None:  # light from within: it swells briefly on each texel's beat and is gone between beats
            swell = amplitude * weight * (0.5 + 0.5 * np.sin(2 * np.pi * (k / frames + phase))) ** 3
            frame = rgb + np.array(glow, dtype=np.float64) * swell[..., None] * 2.2
        elif dim is not None:
            frame = rgb + (hot - rgb) * np.clip(up * 2.2, 0, 1) + (shade - rgb) * np.clip(down * 2.2, 0, 1)
        else:
            frame = rgb + (hot - rgb) * np.clip(up * 2.2, 0, 1) - rgb * np.clip(down * 0.9, 0, 0.6)
        frame = np.where(moving[..., None], np.clip(np.round(frame), 0, 255), rgb)
        out.append(Image.fromarray(np.dstack([frame, alpha]).astype(np.uint8), "RGBA"))
    return out


def cutout_edition(master, alpha, size, sharpen=True):
    """MASTER at SIZE cut by ALPHA (painted_cutout): RGB resized premultiplied by the cutout, so the guide ground
    never bleeds into the edge, and the cutout taken as each output pixel's covered share, cut at half."""
    rgba = np.dstack([np.asarray(master.convert("RGB")), alpha.astype(np.uint8) * 255])
    small = Image.fromarray(rgba, "RGBA").convert("RGBa").resize((size, size), Image.LANCZOS, reducing_gap=3.0)
    rgb = small.convert("RGBA").convert("RGB")
    if sharpen and size <= 128:
        rgb = rgb.filter(ImageFilter.UnsharpMask(radius=0.8 if size <= 32 else 1.0, percent=70, threshold=1))
    cover = Image.fromarray(alpha.astype(np.uint8) * 255).resize((size, size), Image.BOX)
    out = rgb.convert("RGBA")
    out.putalpha(cover.point(lambda v: 255 if v >= 128 else 0))
    return out


def apply_alpha(image, source, size=None):
    """Put the source's own alpha on a painted image, scaled to size with nearest neighbour (texel-exact)."""
    size = size or image.size[0]
    frame = source.crop((0, 0, source.width, source.width)) if source.height > source.width else source
    alpha = frame.getchannel("A").resize((size, size), Image.NEAREST)
    result = image.convert("RGB").resize((size, size), Image.LANCZOS).convert("RGBA")
    result.putalpha(alpha)
    return result


def overlay(base, painted, border=0.16, feather=0.04):
    """Keep the base exactly near all four edges and take the painted image inside, so a variant (an ore, moss,
    cracks) sits on the same repeating base and joins its neighbours like the base does."""
    size = base.size[0]
    painted = painted.convert("RGB").resize((size, size), Image.LANCZOS)
    inner, soft = int(size * border), max(1, int(size * feather))
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rectangle((inner, inner, size - inner, size - inner), fill=255)
    mask = mask.filter(ImageFilter.GaussianBlur(soft))
    return Image.composite(painted, base.convert("RGB"), mask)


def neutral(image, source=None, mask=None):
    """Grey version of a painting for a texture the game tints. With the game's own texture, its mean and spread
    of grey are matched, so the tinted result is as bright as the game expects. MASK (bool, the image's size)
    limits what is measured in the painting: a sprite's own subject, not the clear space around it."""
    grey = np.asarray(image.convert("L"), dtype=np.float64)
    measured = grey[mask] if mask is not None and mask.any() else grey
    mean, spread = 150.0, 45.0
    if source is not None:
        rgba = np.asarray(source.convert("RGBA"), dtype=np.float64)
        solid = rgba[..., 3] >= 128
        values = rgba[..., :3].mean(axis=-1)[solid] if solid.any() else rgba[..., :3].mean(axis=-1).ravel()
        mean, spread = float(values.mean()), float(max(values.std(), 8.0))
    matched = (grey - measured.mean()) / max(measured.std(), 1.0) * spread + mean
    return Image.fromarray(np.clip(matched + .5, 0, 255).astype(np.uint8)).convert("RGB")


def periodic(image):
    return tiling.make_periodic(image.convert("RGB"))


def _lab(rgb):
    """sRGB (0-255) to CIE Lab, D65."""
    c = rgb / 255.0
    c = np.where(c > 0.04045, ((c + 0.055) / 1.055) ** 2.4, c / 12.92)
    xyz = c @ np.array([[0.4124, 0.2126, 0.0193], [0.3576, 0.7152, 0.1192], [0.1805, 0.0722, 0.9505]])
    xyz /= np.array([0.95047, 1.0, 1.08883])
    f = np.where(xyz > 0.008856, np.cbrt(xyz), 7.787 * xyz + 16 / 116)
    return np.stack([116 * f[..., 1] - 16, 500 * (f[..., 0] - f[..., 1]), 200 * (f[..., 1] - f[..., 2])], axis=-1)


def _rgb(lab):
    fy = (lab[..., 0] + 16) / 116
    fx, fz = fy + lab[..., 1] / 500, fy - lab[..., 2] / 200
    f = np.stack([fx, fy, fz], axis=-1)
    xyz = np.where(f ** 3 > 0.008856, f ** 3, (f - 16 / 116) / 7.787) * np.array([0.95047, 1.0, 1.08883])
    c = xyz @ np.array([[3.2406, -0.9689, 0.0557], [-1.5372, 1.8758, -0.2040], [-0.4986, 0.0415, 1.0570]])
    c = np.where(c > 0.0031308, 1.055 * np.clip(c, 0, None) ** (1 / 2.4) - 0.055, 12.92 * c)
    return np.clip(c * 255, 0, 255)


def calibrate(image, source, strength=0.6, mask=None):
    """Pull a painting's average colour, lightness and contrast part of the way toward the game's own texture, so a
    material keeps the colour players know it by and the pack stays even in value. Only statistics of the source
    are used, never its pixels."""
    if strength <= 0 or source is None:
        return image
    rgba = np.asarray(source.convert("RGBA"), dtype=np.float64)
    solid = rgba[..., 3] >= 128
    target = _lab(rgba[..., :3][solid] if solid.any() else rgba[..., :3].reshape(-1, 3))
    lab = _lab(np.asarray(image.convert("RGB"), dtype=np.float64))
    # Measure the painting only where the game shows it, so a magenta backdrop never counts.
    kept = mask if mask is not None else np.asarray(source.getchannel("A").resize(image.size, Image.NEAREST)) >= 128
    painted = lab[kept] if kept.any() else lab.reshape(-1, 3)
    mean, spread = painted.mean(axis=0), painted[..., 0].std()
    goal, goal_spread = target.mean(axis=0), max(target[..., 0].std(), 4.0)
    shifted = lab.copy()
    # Lightness: move the mean, and the spread half as far (painted detail keeps some of its own contrast).
    scale = 1 + strength * 0.5 * (goal_spread * 1.25 / max(spread, 1e-6) - 1)
    shifted[..., 0] = (lab[..., 0] - mean[0]) * scale + mean[0] + strength * (goal[0] - mean[0])
    shifted[..., 1:] = lab[..., 1:] + strength * (goal[1:] - mean[1:])
    return Image.fromarray((_rgb(shifted) + .5).astype(np.uint8))


def _stats(source, region=None):
    """Lab mean, lightness spread and colour spread of a game texture's solid pixels (inside REGION when given)."""
    rgba = np.asarray(source.convert("RGBA"), dtype=np.float64)
    solid = rgba[..., 3] >= 128
    if region is not None and (solid & region).any():
        solid = solid & region
    lab = _lab(rgba[..., :3][solid] if solid.any() else rgba[..., :3].reshape(-1, 3))
    return lab.mean(axis=0), max(lab[..., 0].std(), 2.0), max(float(np.hypot(lab[..., 1].std(), lab[..., 2].std())), 1.0)


def dyed_region(base, target, tolerance=6, least=0.05):
    """The texels a colour variant changes, as a boolean array on the game texture's grid, when the variant leaves
    a real share of its texels alone (a bed's frame and pillow, a shulker's inside); None when it recolours all."""
    a = np.asarray(base.convert("RGBA"), dtype=np.int16)
    b = np.asarray(target.convert("RGBA"), dtype=np.int16)
    if a.shape != b.shape:
        return None
    shown = (a[..., 3] > 0) | (b[..., 3] > 0)
    # Only texels both textures show can be dyed: colour under clear texels is no change, and a texel one shows and
    # the other hides is the cut-out's business (a darker painted margin there threw the dye's measure off).
    both = (a[..., 3] >= 128) & (b[..., 3] >= 128)
    changed = (np.abs(a - b).max(axis=2) > tolerance) & both
    kept = (shown & ~changed).sum()
    return changed if changed.any() and kept >= least * max(1, shown.sum()) else None


def texel_colour(paint, game, soften=0.25):
    """PAINT in GAME's colours texel by texel: each texel takes the game's Lab colour, with the painting's own light
    and shade within it (its lightness less a texel-wide blur of it) laid over, and the colour edges softened over
    SOFTEN of a texel. For overlay parts a few texels across, whose meaning is their colour."""
    size = paint.size
    cell = size[0] / game.width

    def blur(channel, radius):  # a float channel (about 0 to 100, or -128 to 127 for a and b) blurred
        image = Image.fromarray(np.clip(channel + 128, 0, 255).round().astype(np.uint8), "L")
        return np.asarray(image.filter(ImageFilter.GaussianBlur(max(radius, 0.5))), dtype=np.float64) - 128

    g = _lab(np.asarray(game.convert("RGB").resize(size, Image.NEAREST), dtype=np.float64))
    p = _lab(np.asarray(paint.convert("RGB"), dtype=np.float64))
    out = np.empty_like(g)
    out[..., 0] = g[..., 0] + (p[..., 0] - blur(p[..., 0], cell / 2))
    for k in (1, 2):
        out[..., k] = blur(g[..., k], cell * soften)
    return Image.fromarray((_rgb(out) + .5).astype(np.uint8))


def move_face(image, uv_size, search, front, mirror=None):
    """IMAGE (an entity texture, any size, laid out as UV_SIZE game texels) with a feature painted across two of a
    box's faces moved onto the one face it belongs on (#504, the horses' noses, Dec 25): the painter drew the muzzle
    as one portrait over its front and side faces, so in game half the nose sat on the muzzle's side.
    SEARCH, a texel box (x0, y0, x1, y1), holds the feature. Its darkest texels (the nostrils) give its centre. A
    window as tall as FRONT around that centre, and half again as wide, is scaled into FRONT. MIRROR, a pair of
    texel boxes (source, target), then fills the side the feature spilled onto with the other side, flipped, so both
    sides are plain fur. Returns a new image."""
    out = image.convert("RGBA").copy()
    sx, sy = image.width / uv_size[0], image.height / uv_size[1]
    px = lambda box: (round(box[0] * sx), round(box[1] * sy), round(box[2] * sx), round(box[3] * sy))
    area = np.asarray(image.convert("L").crop(px(search)), dtype=np.float64)
    dark = area <= np.percentile(area, 12)
    ys, xs = np.nonzero(dark)
    cx = search[0] + (xs.mean() + 0.5) / sx if len(xs) else (front[0] + front[2]) / 2
    width = (front[2] - front[0]) * 1.5
    x0 = min(max(cx - width / 2, search[0]), search[2] - width)
    window = (x0, front[1], x0 + width, front[3])
    box = (window[0] * sx, window[1] * sy, window[2] * sx, window[3] * sy)
    target = px(front)
    patch = image.convert("RGBA").resize((target[2] - target[0], target[3] - target[1]), Image.LANCZOS, box=box)
    if mirror is not None:
        source, spill = px(mirror[0]), px(mirror[1])
        side = image.convert("RGBA").crop(source).transpose(Image.FLIP_LEFT_RIGHT)
        out.paste(side.resize((spill[2] - spill[0], spill[3] - spill[1]), Image.LANCZOS), spill[:2])
    out.paste(patch, target[:2])
    return out


def keep_marks(image, source, colours):
    """IMAGE with the game's texels of exactly COLOURS (RGB tuples) stamped back over it, enlarged without smoothing:
    lettering the game draws pixel by pixel (the light block item's level digits) stays crisp and in its colours."""
    game = np.asarray(source.convert("RGBA"), dtype=np.int16)
    mark = np.zeros(game.shape[:2], bool)
    for colour in colours:
        mark |= (game[..., :3] == colour).all(axis=2) & (game[..., 3] > 0)
    if not mark.any():
        return image
    big = lambda a: np.asarray(Image.fromarray(a).resize(image.size, Image.NEAREST))
    where = big(mark.astype(np.uint8) * 255) > 127
    out = np.asarray(image.convert("RGBA")).copy()
    out[where] = big(game.astype(np.uint8))[where]
    return Image.fromarray(out, "RGBA")


def graft_state(body, state, game_body, game_state, tolerance=24):
    """BODY's painting with STATE's painting copied in where the game's state texture differs from its body texture
    (a lit bulb's glow, a power dot), feathered over a quarter of a texel. Both paintings are brought to BODY's size."""
    a = np.asarray(game_body.convert("RGBA"), dtype=np.int16)
    b = np.asarray(game_state.convert("RGBA"), dtype=np.int16)
    changed = (np.abs(a - b).max(axis=2) > tolerance).astype(np.uint8) * 255
    grid = Image.fromarray(changed, "L").resize(body.size, Image.NEAREST)
    mask = grid.filter(ImageFilter.GaussianBlur(max(1.0, body.width / a.shape[1] / 4)))
    weight = np.maximum(np.asarray(mask, dtype=np.float64), np.asarray(grid, dtype=np.float64))[..., None] / 255.0
    lit = np.asarray(state.convert("RGB").resize(body.size, Image.LANCZOS), dtype=np.float64)
    out = weight * lit + (1 - weight) * np.asarray(body.convert("RGB"), dtype=np.float64)
    return Image.fromarray((out + .5).astype(np.uint8))


def recolor(master, base, target, keep=0.3, masked=False, dye=False):
    """A colour variant from one painted master (red wool from white wool, spruce planks from oak): the painting
    lands on the game variant's average colour, keeps `keep` of its own lean away from the game's base, and its
    lightness and colour variation scale as the game variant's do against the base. Brushwork and layout stay;
    only the game textures' statistics are used, never their pixels.

    MASKED recolours only the texels the game's variant changes (dyed_region), measured and shifted there alone, so
    a red bed keeps the white bed's painted wooden frame and pillow. DYE (always so when masked) holds the light and
    colour gains down and takes the game's colour outright: a dye changes the colour, not the painting's light and
    shade."""
    region = dyed_region(base, target) if masked else None
    (base_mean, base_l, base_c), (goal_mean, goal_l, goal_c) = _stats(base, region), _stats(target, region)
    rgb = np.asarray(master.convert("RGB"), dtype=np.float64)
    lab = _lab(rgb)
    # The painting's own colour is measured where it shows: a sign or a bed is half clear canvas, and whatever colour
    # lies under the clear part is not the painting's.
    seen = np.asarray(master.convert("RGBA"))[..., 3] > 0 if master.mode in ("RGBA", "LA", "P") else None
    # ... and where the game's base texture is solid, the texels its statistics come from (a painting may run on past
    # the game's cut-out, and a darker margin there left the solid part lighter than the goal).
    solid = np.asarray(base.convert("RGBA"))[..., 3] >= 128
    if not solid.all():
        on_master = np.asarray(Image.fromarray((solid * 255).astype(np.uint8)).resize(master.size, Image.NEAREST)) > 127
        seen = on_master if seen is None else seen & on_master
    if seen is not None and not seen.any():
        seen = None
    inside = None
    if region is not None:
        grid = Image.fromarray((region * 255).astype(np.uint8)).resize(master.size, Image.NEAREST)
        soft = grid.filter(ImageFilter.GaussianBlur(max(1.0, master.width / region.shape[1] / 6)))
        hard = np.asarray(grid) > 127
        # Dyed texels are dyed through; the soft edge falls outside them (a bed's narrow dyed strips are mostly
        # edge, and a feather inside them left them half white).
        inside = np.maximum(np.asarray(soft, dtype=np.float64), hard * 255.0)[..., None] / 255.0
        if seen is not None and (hard & seen).any():
            hard = hard & seen
        own = lab[hard].mean(axis=0) if hard.any() else lab.reshape(-1, 3).mean(axis=0)
    else:
        own = lab[seen].mean(axis=0) if seen is not None else lab.reshape(-1, 3).mean(axis=0)
    l_gain, c_gain = goal_l / base_l, goal_c / base_c
    if region is not None or dye:
        # A dyed part of a nearly colourless base (a white bed's blanket): the game's dyed texels vary in colour ten
        # or more times as much as its white ones, and that gain on the painting's faint shading tints blotched the
        # blanket. Dye changes the colour, not the painting's light and shade, so the gains are held down.
        l_gain, c_gain = min(l_gain, 2.0), min(c_gain, 1.5)
        keep = 0.0  # a dye's colour is the game's: the painting's own lean stays in what the dye leaves alone
    shifted = np.empty_like(lab)
    shifted[..., 0] = goal_mean[0] + keep * (own[0] - base_mean[0]) + (lab[..., 0] - own[0]) * l_gain
    # Colour as a complex number a + ib. A coloured master is turned and scaled so its mean lands on the goal and a
    # colourless pixel (an ink joint) stays colourless; a near-neutral master (white wool) takes the goal's hue
    # by a plain shift, so its shadows are dyed too. Between the two the methods blend.
    z = lab[..., 1] + 1j * lab[..., 2]
    o = complex(own[1], own[2])
    g = complex(goal_mean[1], goal_mean[2]) + keep * (o - complex(base_mean[1], base_mean[2]))
    turned = z * (g / o) if abs(o) > 1e-6 else z
    shifted_z = (z - o) * c_gain + g
    w = float(np.clip((abs(o) - 4) / 10, 0, 1))
    z2 = w * turned + (1 - w) * shifted_z
    shifted[..., 1], shifted[..., 2] = z2.real, z2.imag
    out = _rgb(shifted)
    if inside is not None:
        out = inside * out + (1 - inside) * rgb
    return Image.fromarray((out + .5).astype(np.uint8))


def derive(master, base, derived, size):
    """Rebuild a texture that a mod composes from pieces of another (a connected-texture sheet, a short or piston
    variant) from the painted master of that other texture.

    base and derived are the mod's own images. Each derived texel is traced to the base texel it copies: the same
    local position when the colours match, otherwise the nearest base texel of the same colour, preferring the same
    column. The painted master is resampled to the base's texel grid at the edition size, and each derived texel
    takes the painted block of its source texel. Transparent texels stay transparent.
    """
    base = np.asarray(base.convert("RGBA"), dtype=np.int64)
    derived = np.asarray(derived.convert("RGBA"), dtype=np.int64)
    bw = base.shape[1]
    r = max(1, size // bw)
    painted = np.asarray(master.convert("RGB").resize((bw * r, bw * r), Image.LANCZOS))
    colours = {}
    for y in range(base.shape[0]):
        for x in range(bw):
            colours.setdefault(tuple(base[y, x]), []).append((x, y))
    flat = base.reshape(-1, 4)
    out = np.zeros((derived.shape[0] * r, derived.shape[1] * r, 4), dtype=np.uint8)
    for y in range(derived.shape[0]):
        for x in range(derived.shape[1]):
            texel = derived[y, x]
            if texel[3] == 0:
                continue
            lx, ly = x % bw, y % bw
            options = colours.get(tuple(texel))
            if options is None:
                distance = ((flat[:, :3] - texel[:3]) ** 2).sum(axis=1)
                nearest = distance.min()
                options = [(i % bw, i // bw) for i in np.flatnonzero(distance == nearest)]
            bx, by = min(options, key=lambda p: (p != (lx, ly), abs(p[0] - lx) * 4 + abs(p[1] - ly)))
            out[y * r:(y + 1) * r, x * r:(x + 1) * r, :3] = painted[by * r:(by + 1) * r, bx * r:(bx + 1) * r]
            out[y * r:(y + 1) * r, x * r:(x + 1) * r, 3] = texel[3]
    return Image.fromarray(out, "RGBA")


FACE_COLOURS = {"front": (214, 92, 72), "back": (72, 110, 196), "left": (92, 170, 96), "right": (200, 170, 60),
                "top": (170, 110, 190), "bottom": (90, 170, 180)}


def keep_dark_faces(image, source, rects, dark=40, lighter=2.0):
    """Darken the faces the game paints near-black (a chest's floor, the inside of a lid) wherever the painting made
    them light: the model reads a black square as a blank to fill, and an open chest then showed a latch on its floor.
    Each texel of such a face is darkened to the game texel's lightness, never lightened, so the painting's grain
    stays under the game's dark. RECTS are face rectangles in SOURCE texels; other faces are untouched."""
    src = np.asarray(source.convert("RGBA"), float)
    out = np.asarray(image.convert("RGBA"), float).copy()
    sx, sy = image.width / source.width, image.height / source.height
    luma = lambda px: px[..., 0] * 0.299 + px[..., 1] * 0.587 + px[..., 2] * 0.114
    changed = False
    for x0, y0, x1, y1 in rects:
        game = src[y0:y1, x0:x1]
        solid = game[..., 3] >= 128
        if game.size == 0 or solid.mean() < 0.9 or luma(game[solid]).mean() >= dark:
            continue
        X0, Y0, X1, Y1 = round(x0 * sx), round(y0 * sy), round(x1 * sx), round(y1 * sy)
        face = out[Y0:Y1, X0:X1]
        if luma(face).mean() < lighter * luma(game[solid]).mean():
            continue  # painted dark already (an enderman, a black cat): the painting's own darks stay
        block = np.asarray(Image.fromarray(face.clip(0, 255).astype(np.uint8)).resize((x1 - x0, y1 - y0), Image.BOX), float)
        factor = np.clip(luma(game) / np.maximum(luma(block), 1.0), 0.0, 1.0)
        factor = np.asarray(Image.fromarray((factor * 255).astype(np.uint8)).resize((X1 - X0, Y1 - Y0), Image.NEAREST), float) / 255
        face[..., :3] *= factor[..., None]
        changed = True
    if not changed:
        return image
    return Image.fromarray(out.clip(0, 255).astype(np.uint8), "RGBA").convert(image.mode)


def box_faces(u, v, w, h, d):
    """The six faces of a Minecraft model box at texture offset (u, v), as (name, x0, y0, x1, y1) in texels."""
    return [("top", u + d, v, u + d + w, v + d), ("bottom", u + d + w, v, u + d + 2 * w, v + d),
            ("right", u, v + d, u + d, v + d + h), ("front", u + d, v + d, u + d + w, v + d + h),
            ("left", u + d + w, v + d, u + 2 * d + w, v + d + h), ("back", u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h)]


def on_model(source, boxes, least=0.1):
    """SOURCE with every texel that no face of BOXES covers made clear: the part of an entity skin the game can
    show. Some skins are opaque off the model (the parrots are 70% white there), and that white must not count
    as the creature's colour or as paint gone missing. SOURCE itself when the boxes cover under LEAST of its
    solid texels, so a rig that misses parts never narrows the measure to a corner."""
    rgba = source.convert("RGBA")
    covered = Image.new("L", rgba.size, 0)
    for _, u, v, w, h, d in boxes:
        for _, x0, y0, x1, y1 in box_faces(u, v, w, h, d):
            if x1 > x0 and y1 > y0:
                covered.paste(255, (x0, y0, x1, y1))
    alpha = np.asarray(rgba.getchannel("A")) >= 128
    inside = np.asarray(covered) > 0
    if not alpha.any() or (alpha & inside).sum() < least * alpha.sum():
        return source
    if (alpha & ~inside).sum() == 0:
        return source
    seen = np.asarray(rgba).copy()
    seen[~inside, 3] = 0
    return Image.fromarray(seen, "RGBA")


def uv_legend(source, boxes):
    """A face-ID legend for an entity atlas: each face of each named box filled with its side's colour and
    labelled with the part and side, on magenta. boxes is a list of (part, u, v, w, h, d) in texels."""
    from PIL import ImageDraw, ImageFont
    scale = SIZE // source.width
    image = Image.new("RGB", (SIZE, source.height * scale), MAGENTA)
    draw = ImageDraw.Draw(image)
    try:
        font = ImageFont.truetype("arial.ttf", max(10, scale * 2))
    except OSError:
        font = ImageFont.load_default()
    for part, u, v, w, h, d in boxes:
        for side, x0, y0, x1, y1 in box_faces(u, v, w, h, d):
            if x1 <= x0 or y1 <= y0:
                continue
            box = (x0 * scale, y0 * scale, x1 * scale - 1, y1 * scale - 1)
            draw.rectangle(box, fill=FACE_COLOURS[side], outline=(30, 30, 30), width=2)
            label = f"{part}\n{side}"
            left, top, right, bottom = draw.multiline_textbbox((0, 0), label, font=font)
            if right - left < box[2] - box[0] - 4 and bottom - top < box[3] - box[1] - 4:
                draw.multiline_text(((box[0] + box[2] - right) / 2, (box[1] + box[3] - bottom) / 2), label,
                                    fill=(255, 255, 255), font=font, align="center")
    return image


REGION_COLOURS = [(230, 120, 40), (60, 150, 230), (90, 190, 90), (220, 200, 60), (170, 90, 210), (60, 200, 200),
                  (230, 90, 140), (140, 110, 70), (120, 120, 220), (200, 140, 100)]


def region_legend(source, rects):
    """A legend for a block-model atlas: each rectangle the model samples filled with a flat colour and numbered
    1, 2, ... in the order given (largest first, so smaller ones draw on top), on magenta. rects in texels."""
    from PIL import ImageDraw, ImageFont
    scale = SIZE // source.width
    image = Image.new("RGB", (SIZE, source.height * scale), MAGENTA)
    draw = ImageDraw.Draw(image)
    try:
        font = ImageFont.truetype("arialbd.ttf", max(14, scale * 3))
    except OSError:
        font = ImageFont.load_default()
    for number, (x0, y0, x1, y1) in enumerate(rects, 1):
        box = (x0 * scale, y0 * scale, x1 * scale - 1, y1 * scale - 1)
        draw.rectangle(box, fill=REGION_COLOURS[(number - 1) % len(REGION_COLOURS)], outline=(20, 20, 20), width=3)
        label = str(number)
        left, top, right, bottom = draw.textbbox((0, 0), label, font=font)
        draw.text(((box[0] + box[2] - right - left) / 2, (box[1] + box[3] - bottom - top) / 2), label,
                  fill=(255, 255, 255), font=font, stroke_width=2, stroke_fill=(0, 0, 0))
    return image


def wrap_horizontally(image, band=0.08):
    """Quilt a wide painting against itself across its left and right edges only, so it wraps around 360 degrees."""
    from art import tiling
    rgb = np.asarray(image.convert("RGB"), dtype=np.float64)
    width = max(16, int(round(rgb.shape[1] * band)))
    x, _ = tiling._quilt_axis(rgb, rgb.shape[1] - width, 0, width)
    return Image.fromarray(np.clip(x + .5, 0, 255).astype(np.uint8))


def cube_faces(panorama, size=1024):
    """The six faces of Minecraft's title-screen cube map from one equirectangular painting (360 degrees across,
    180 degrees down, horizon at mid-height). Order as the game names them: front, right, back, left, up, down."""
    pano = np.asarray(panorama.convert("RGB"), dtype=np.float64)
    height, width = pano.shape[:2]
    b, a = (np.mgrid[0:size, 0:size] + .5) / size * 2 - 1
    one = np.ones_like(a)
    directions = [(a, -b, one), (one, -b, -a), (-a, -b, -one), (-one, -b, a), (a, one, b), (a, -one, -b)]
    faces = []
    for dx, dy, dz in directions:
        lon = np.arctan2(dx, dz)
        lat = np.arctan2(dy, np.hypot(dx, dz))
        u = (lon / (2 * np.pi) + .5) * width - .5
        v = np.clip((.5 - lat / np.pi) * height - .5, 0, height - 1)
        u0 = np.floor(u).astype(int)
        v0 = np.floor(v).astype(int)
        fu, fv = (u - u0)[..., None], (v - v0)[..., None]
        u0 %= width
        u1 = (u0 + 1) % width
        v1 = np.minimum(v0 + 1, height - 1)
        pixels = (pano[v0, u0] * (1 - fu) * (1 - fv) + pano[v0, u1] * fu * (1 - fv)
                  + pano[v1, u0] * (1 - fu) * fv + pano[v1, u1] * fu * fv)
        faces.append(Image.fromarray(np.clip(pixels + .5, 0, 255).astype(np.uint8)))
    return faces


def spill_mask(rgba):
    """Opaque pixels of guide magenta at any brightness: green far below red and blue, which stay close."""
    r, g, b, a = (rgba[..., i].astype(np.float64) for i in range(4))
    return (a > 0) & (g < 0.3 * np.minimum(r, b)) & (np.abs(r - b) < 0.25 * np.maximum(r, b)) & (np.minimum(r, b) > 40)


def face_drift(master, source, box):
    """Whether a painted head keeps the game's face where the game draws it (#504: the sheep's face was painted as
    one portrait across the head's strip, two texels right of its square, and only half of it showed in game).
    box is a rig box (part, u, v, w, h, d) in the game texture's texels. The painting is reduced to the game's grid
    and its front square's light-and-dark pattern correlated with the game's at shifts of up to three texels across
    and two up, within the head's unwrap. Returns (correlation in place, best correlation, dx, dy), or None for a
    face with no features to place (plain, or mostly empty in a layer)."""
    _, u, v, w, h, d = box
    game = np.asarray(source.convert("RGBA"), dtype=np.float64)
    paint = np.asarray(master.convert("RGBA").resize(source.size, Image.BOX), dtype=np.float64)
    x0, y0 = u + d, v + d
    front = game[y0:y0 + h, x0:x0 + w]
    if front.shape[:2] != (h, w) or (front[..., 3] > 0).mean() < 0.9:
        return None
    weights = np.array([.2126, .7152, .0722])
    g = front[..., :3] @ weights
    g = g - g.mean()
    if g.std() < 8:
        return None
    best, in_place = (-2.0, 0, 0), None
    for dy in range(-2, 3):
        for dx in range(-3, 4):
            ys, xs = y0 + dy, x0 + dx
            if ys < v or xs < u or ys + h > v + d + h or xs + w > u + 2 * (w + d):
                continue  # stay on the head's own unwrap
            p = paint[ys:ys + h, xs:xs + w, :3] @ weights
            if p.shape != (h, w):
                continue
            p = p - p.mean()
            score = float((g * p).sum() / (np.sqrt((g ** 2).sum() * (p ** 2).sum()) + 1e-9))
            if (dx, dy) == (0, 0):
                in_place = score
            if score > best[0]:
                best = (score, dx, dy)
    if in_place is None:
        return None
    return round(in_place, 3), round(best[0], 3), best[1], best[2]


def face_drifted(found):
    """face_drift's verdict: the best match lies off the square, and the face in place matches poorly or much worse
    (the sheep -0.07 in place against 0.26 two texels right; a well-placed pig 0.43 in place and nowhere better)."""
    if found is None:
        return False
    in_place, best, dx, dy = found
    return (dx, dy) != (0, 0) and (in_place < 0.3 or best - in_place > 0.15)


def checks(master, source):
    """What a finish should not hide (after the lantern study in the tile lab): the share of the game's drawn
    pixels that came out near-black where the game's texture isn't dark (paint missing or moved, background
    showing through), and the share still magenta before despill refills it."""
    rgba = np.asarray(master.convert("RGBA")).astype(np.float64)
    h, w = rgba.shape[:2]
    if source is None:
        drawn, light = rgba[..., 3] > 0, np.ones((h, w), bool)
    else:
        src = np.asarray(source.convert("RGBA").resize((w, h), Image.NEAREST)).astype(np.float64)
        drawn, light = src[..., 3] >= 128, src[..., :3].max(axis=-1) >= 60
    total = max(int(drawn.sum()), 1)
    dark = drawn & light & (rgba[..., :3].max(axis=-1) < 28) & (rgba[..., 3] >= 128)  # a sprite's clear space is no paint
    found = {"dark_intrusion": round(float(dark.sum()) / total, 4),
             "magenta": round(float((spill_mask(rgba) & drawn).sum()) / total, 4)}
    if source is not None and 8 <= min(source.size) and max(source.size) <= 64:
        found["grid"] = round(grid_score(master, source.width, source.height), 2)
    return found


def grid_score(image, width, height, k=8):
    """How much a painting's edges sit on the game texture's pixel grid: brightness steps across the grid lines
    over steps everywhere else, with the painting reduced to k pixels per game pixel. Paintings score about 1.2;
    a painting that copied the game's pixels as squares (the first birch log trial) scored 4. Designs made of
    straight lines on the grid (target, crafting table) also score high, so a high score asks for a look."""
    lum = np.asarray(image.convert("L").resize((width * k, height * k), Image.BOX), dtype=np.float64)
    gx, gy = np.abs(np.diff(lum, axis=1)), np.abs(np.diff(lum, axis=0))
    on_x = np.zeros(gx.shape[1], bool)
    on_x[k - 1::k] = True
    on_y = np.zeros(gy.shape[0], bool)
    on_y[k - 1::k] = True
    return float((gx[:, on_x].mean() + gy[on_y].mean()) / (gx[:, ~on_x].mean() + gy[~on_y].mean() + 1e-6))


def guide_pink(rgba):
    """Pinks and purples of any lightness, red and blue both well above green: the guide's magenta as resizing and
    blending leave it, which despill's hue test lets through. Only for textures whose game art has no such colour (a
    warped window's glass came back with pink strokes, from 255, 116, 207 to 122, 54, 112)."""
    rgba = np.asarray(rgba, dtype=np.float64)
    r, g, b = rgba[..., 0], rgba[..., 1], rgba[..., 2]
    high, low = np.maximum(np.maximum(r, g), b), np.minimum(np.minimum(r, g), b)
    span = np.maximum(high - low, 1e-6)
    hue = np.where(high == r, ((g - b) / span) % 6, np.where(high == g, (b - r) / span + 2, (r - g) / span + 4)) * 60
    # ... and the muted pinks and violets blending leaves at its edges (a pale pink rim under the flour)
    muted = (hue >= 250) & (hue <= 350) & (span / np.maximum(high, 1e-6) > 0.15) & (high > 50)
    return ((r - g > 45) & (b - g > 30) | muted) & (rgba[..., 3] > 0)


def _hue(rgba):
    """Hue (0-360), saturation and value (0-255) of RGB(A) texels."""
    rgba = np.asarray(rgba, dtype=np.float64)
    r, g, b = rgba[..., 0], rgba[..., 1], rgba[..., 2]
    high, low = np.maximum(np.maximum(r, g), b), np.minimum(np.minimum(r, g), b)
    span = np.maximum(high - low, 1e-6)
    hue = np.where(high == r, ((g - b) / span) % 6, np.where(high == g, (b - r) / span + 2, (r - g) / span + 4)) * 60
    return hue, span / np.maximum(high, 1e-6), high


def _rgb_from_hsv(hue, sat, val):
    """RGB (0-255 floats) from hue (degrees), saturation (0-1) and value (0-255) arrays: _hue's inverse."""
    h = (np.asarray(hue, dtype=np.float64) % 360) / 60
    c = val * sat
    x = c * (1 - np.abs(h % 2 - 1))
    zero = np.zeros_like(c)
    sector = np.floor(h).astype(int) % 6
    r = np.choose(sector, [c, x, zero, zero, x, c])
    g = np.choose(sector, [x, c, c, x, zero, zero])
    b = np.choose(sector, [zero, zero, x, c, c, x])
    m = val - c
    return np.stack([r + m, g + m, b + m], axis=-1)


def _magenta_ground(image, game, near=2, allowed=0.01):
    """(explained, shown) for stray_magenta, both at IMAGE's size: texels within NEAR game texels of a pink or purple
    of the game's own, and texels the game shows (alpha above zero). None when the game's art puts pinks and
    purples on ALLOWED or more of its texels, or shows nothing."""
    g = np.asarray(game.convert("RGBA"), dtype=np.float64)
    ghue, gsat, gval = _hue(g)
    shown = g[..., 3] > 0
    family = shown & (ghue >= 260) & (ghue <= 355) & (gsat > 0.12) & (gval > 40)
    if not shown.any() or family[shown].mean() >= allowed:
        return None

    def around(mask, reach):  # MASK grown by REACH game texels, at IMAGE's size
        padded = np.pad(mask, reach, mode="edge")
        h, w = mask.shape
        out = np.zeros_like(mask)
        for dy in range(-reach, reach + 1):
            for dx in range(-reach, reach + 1):
                out |= padded[reach + dy:reach + dy + h, reach + dx:reach + dx + w]
        return np.asarray(Image.fromarray(out.astype(np.uint8) * 255).resize(image.size, Image.NEAREST)) > 0

    return around(family, near), ~around(~shown, 1)


def stray_magenta(image, game, near=2, allowed=0.01):
    """Guide magenta the game's own art does not explain (#504 magenta check), as two masks at IMAGE's size: EDGE, a
    sliver where the painting met the guide's ground at a cut-out's edge (within a game texel of a clear one: the
    polar bear's ear tips), and INSIDE, strong magenta painted within a face. Only pinks and magentas (hue 280 to
    350) that no pink or purple of the game's lies within NEAR game texels of count, and only in textures whose game
    art puts pinks and purples on under ALLOWED of its texels: amethyst, chorus, magenta wool or the dragon's eyes are
    left to the eye, and so are violet-blues (a blue shulker, a black cat's sheen)."""
    rgba = np.asarray(image.convert("RGBA"), dtype=np.float64)
    hue, _, _ = _hue(rgba)
    pink = guide_pink(rgba) & (hue >= 280) & (hue <= 350)
    none = np.zeros(pink.shape, bool)
    ground = _magenta_ground(image, game, near, allowed) if pink.any() else None
    if ground is None:
        return none, none
    explained, inner = ground
    stray = pink & ~explained
    edge = stray & ~inner
    strong = (rgba[..., 0] - rgba[..., 1] > 60) & (rgba[..., 2] - rgba[..., 1] > 60)
    return edge, stray & ~edge & strong


def retint(image, game, mask, reach=3):
    """IMAGE with MASK's texels in the game's own hue (#504, magenta inside a face): each takes the hue of the game
    texel nearest its own hue among the game's coloured texels within REACH game texels of it (or anywhere in the
    texture when none are that close), and keeps its own value and, up to that texel's, its saturation. So the
    illusioner's orchid dots take the game's indigo dots' hue, not the robe's blue; a music disc's magenta band takes
    its label's violet; an indicator's pink gleam turns red. With no coloured game texel at all, MASK's texels take
    the hue and saturation of the game's grey or off-white under them. Returns RGBA."""
    rgba = np.asarray(image.convert("RGBA"), dtype=np.float64).copy()
    if not mask.any():
        return Image.fromarray(rgba.astype(np.uint8), "RGBA")
    hue, sat, val = _hue(rgba)
    g = np.asarray(game.convert("RGBA"), dtype=np.float64)
    ghue, gsat, gval = _hue(g)
    gh, gw = g.shape[:2]
    cy, cx = np.nonzero((g[..., 3] > 0) & (gsat > 0.15) & (gval > 40))
    ys, xs = np.nonzero(mask)
    ty = np.minimum((ys * gh) // rgba.shape[0], gh - 1)
    tx = np.minimum((xs * gw) // rgba.shape[1], gw - 1)
    new_hue, new_sat = hue[ys, xs].copy(), sat[ys, xs].copy()
    for key in np.unique(ty * gw + tx):
        at = np.nonzero(ty * gw + tx == key)[0]
        y, x = divmod(int(key), gw)
        if not len(cy):
            new_hue[at], new_sat[at] = ghue[y, x], np.minimum(new_sat[at], gsat[y, x])
            continue
        close = np.nonzero((np.abs(cy - y) <= reach) & (np.abs(cx - x) <= reach))[0]
        pool = close if len(close) else np.arange(len(cy))
        far = np.abs((ghue[cy[pool], cx[pool]][None, :] - hue[ys[at], xs[at]][:, None] + 180) % 360 - 180)
        pick = pool[np.argmin(far, axis=1)]
        new_hue[at] = ghue[cy[pick], cx[pick]]
        new_sat[at] = np.minimum(new_sat[at], gsat[cy[pick], cx[pick]])
    rgba[ys, xs, :3] = _rgb_from_hsv(new_hue, new_sat, val[ys, xs])
    return Image.fromarray(np.clip(np.rint(rgba), 0, 255).astype(np.uint8), "RGBA")


def unmagenta(image, game, report=None):
    """IMAGE with the guide magenta stray_magenta finds put right. Slivers at its cut-out edges (EDGE) are refilled
    from the paint beside them; where the refill only spread more of it (a band wider than a sliver, beside mauve
    paint: a sign's side, a barrel's rim), those texels take the game's colour there with the painting's own light
    and shade (texel_colour). Where magenta was painted inside a face (INSIDE), every violet, purple, pink and
    pinkish red there (hue 265 round to 360) that the game's art does not explain, faint ones included, takes the
    game's own hue (retint): the nixie tube's pink rim turns the brown of its base."""
    edge, inside = stray_magenta(image, game)
    if not edge.any() and not inside.any():
        return image
    out = image.convert("RGBA")
    left = np.zeros(edge.shape, bool)
    if edge.any():
        out = despill(out, rounds=32, mask=lambda _: edge)
        rgba = np.asarray(out).copy()
        hue, _, _ = _hue(rgba)
        left = edge & guide_pink(rgba) & (hue >= 280) & (hue <= 350)
        left &= np.asarray(game.convert("RGBA").getchannel("A").resize(image.size, Image.NEAREST)) > 0
        if left.any():
            rgba[left, :3] = np.asarray(texel_colour(image.convert("RGB"), game))[left]
            out = Image.fromarray(rgba, "RGBA")
    region = np.zeros(edge.shape, bool)
    if inside.any():
        rgba = np.asarray(out)
        hue, sat, _ = _hue(rgba)
        explained, _ = _magenta_ground(image, game)
        region = (rgba[..., 3] > 0) & (hue >= 265) & (sat > 0.15) & ~explained  # violet round to pinkish red
        out = retint(out, game, region)
    if report is not None:
        report.update(magenta=int(edge.sum()), recoloured=int(left.sum()), retinted=int(region.sum()))
    return out if image.mode == "RGBA" else out.convert(image.mode)


def despill(image, rounds=128, mask=None):
    """Refill opaque pixels that kept the guide's magenta (where a painting and the game's cut-out don't quite meet)
    from their opaque, non-magenta neighbours. Only magenta hues count (dark edges included), so violet and pink paint stay.
    Paint travels at most `rounds` pixels (an eighth of a 1024 master, the tile lab's bound); anything further stays
    magenta for review. MASK (a function of the RGBA array) chooses the pixels to refill instead."""
    rgba = np.asarray(image.convert("RGBA")).astype(np.float64)
    a = rgba[..., 3]
    spill = (mask or spill_mask)(rgba)
    if not spill.any():
        return image
    good = (a > 0) & ~spill
    colour = np.where(good[..., None], rgba[..., :3], 0.0)
    for _ in range(rounds):
        if not (spill & ~good).any():
            break
        total = np.zeros_like(colour)
        count = np.zeros(good.shape)
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                total += np.roll(np.roll(colour, dy, 0), dx, 1)
                count += np.roll(np.roll(good, dy, 0), dx, 1)
        fill = spill & ~good & (count > 0)
        colour[fill] = total[fill] / count[fill][:, None]
        good = good | fill
    rgba[..., :3] = np.where(spill[..., None], colour, rgba[..., :3])
    return Image.fromarray(np.clip(rgba + .5, 0, 255).astype(np.uint8), "RGBA")


def frame(base, frames, index, size):
    """Frame INDEX of a set the game switches between by a property (a clock's dial, a compass needle), at SIZE.
    base is the painted first frame at SIZE (RGBA). Painting every frame on its own gave each a different dial and
    needle, so the item flickered as it turned; here every frame keeps the painted case and only the pixels the game
    moves change, enlarged from the game's own frames."""
    stack = np.stack([np.asarray(f.convert("RGBA"), dtype=np.int16) for f in frames])
    moving = (stack != stack[0]).any(axis=(0, 3))
    flat = stack.reshape(len(frames), -1, 4)
    mode = np.empty(flat.shape[1:], dtype=np.int16)
    for p in range(flat.shape[1]):
        values, counts = np.unique(flat[:, p], axis=0, return_counts=True)
        mode[p] = values[counts.argmax()]
    off = (stack != mode.reshape(stack.shape[1:])).any(axis=3)
    # A needle crosses a small share of its sweep in any one frame; a dial disc changes most of its window.
    needle = bool(moving.any()) and off[:, moving].mean() < 0.35
    up = lambda mask: np.asarray(Image.fromarray(mask.astype(np.uint8) * 255).resize((size, size), Image.NEAREST)) > 0
    out = np.asarray(base.convert("RGBA"), dtype=np.float64).copy()
    # The painted first frame drew its own hand or needle, often bigger than the game's: fill the moving area and a
    # game pixel around it (inside the sprite) from the painted dial nearby, a blur of the outside divided by the
    # blur of the mask.
    grow = moving.copy()
    grow[1:] |= moving[:-1]
    grow[:-1] |= moving[1:]
    grow[:, 1:] |= moving[:, :-1]
    grow[:, :-1] |= moving[:, 1:]
    sweep = up(grow & (stack[0][..., 3] >= 128))
    blur = lambda a: np.asarray(Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).filter(
        ImageFilter.GaussianBlur(max(2, size // 10))), dtype=np.float64)
    if needle:
        # A needle sweeps the whole dial, so the pixels nearest its sweep are the rim: fill with the painted dial's
        # own colour (its median; the painted needle is a small part of it), shaded as the painting shades it.
        median = np.median(out[sweep][:, :3], axis=0)
        shade = blur(out[..., :3].mean(axis=-1))
        shade = (shade - shade[sweep].mean()) * 0.5
        for c in range(3):
            out[..., c] = np.where(sweep, median[c] + shade, out[..., c])
    else:
        keep = (~sweep).astype(np.float64)
        weight = blur(keep * 255) / 255
        for c in range(3):
            out[..., c] = np.where(sweep, blur(out[..., c] * keep) / np.maximum(weight, 1e-3), out[..., c])
    change = up(off[index] & moving) if needle else up(moving)
    game = np.asarray(frames[index].convert("RGBA").resize((size, size), Image.NEAREST), dtype=np.float64)
    out[change] = game[change]
    return Image.fromarray(np.clip(out + .5, 0, 255).astype(np.uint8), "RGBA")


STATE_ENDING = re.compile(r"(_?\d+|_on|_off|_lit|_unlit|_powered|_unpowered|_active|_inactive)$")


def variant_stem(resource):
    """A texture's family within its folder: its name without state endings (level_3, side0, lamp_on, bulb_lit_powered)."""
    folder, _, name = resource.rpartition("/")
    while True:
        shorter = STATE_ENDING.sub("", name)
        if shorter == name:
            return f"{folder}/{name}"
        name = shorter


def source_difference(base, member):
    """The share of visible pixels where two game textures differ, and the mask of those pixels (None if their sizes
    differ)."""
    if base.size != member.size:
        return 1.0, None
    a = np.asarray(base.convert("RGBA")).astype(np.int16)
    b = np.asarray(member.convert("RGBA")).astype(np.int16)
    visible = (a[..., 3] > 0) | (b[..., 3] > 0)
    differ = visible & (np.abs(a - b).max(axis=-1) > 8)
    return float(differ.sum()) / max(int(visible.sum()), 1), differ


def state_variant(painting, base, variant, soften=1 / 6):
    """A mob's state that changes a few texels of its skin (tame or angry eyes, a sleeping fox, a bee's pollen, a
    ghast's open mouth) built from the base skin's PAINTING, at the painting's size. Where the game's BASE and VARIANT
    textures agree it is the painting; where they differ, the painting's own brushwork with its colour moved by the
    game's change (in Lab, softened over SOFTEN of a texel: a sixth by default, so a texel's edge stays where it
    is), so the eyes close or redden without a new painting.
    Texels the base leaves clear and the variant fills take the variant's colour flat; the variant's own alpha
    is applied at edition time, as for any cut-out."""
    size = painting.size
    paint = np.asarray(painting.convert("RGB"), dtype=np.float64)
    b = np.asarray(base.convert("RGBA"), dtype=np.float64)
    v = np.asarray(variant.convert("RGBA").resize(base.size, Image.NEAREST), dtype=np.float64)
    differ = (np.abs(b - v).sum(axis=-1) > 0) & (v[..., 3] > 0)
    delta = np.where(differ[..., None], _lab(v[..., :3]) - _lab(b[..., :3]), 0.0)
    rows = (np.arange(size[1]) * b.shape[0] // size[1]).clip(0, b.shape[0] - 1)
    cols = (np.arange(size[0]) * b.shape[1] // size[0]).clip(0, b.shape[1] - 1)
    up = delta[rows][:, cols]
    cell = size[0] / b.shape[1]
    # Pillow blurs only 8-bit images: each Lab channel's change goes through one at half scale (+-254 Lab units).
    soft = np.stack([(np.asarray(Image.fromarray(np.clip(up[..., k] / 2 + 128, 0, 255).round().astype(np.uint8), "L")
                                 .filter(ImageFilter.GaussianBlur(max(cell * soften, 0.5))), dtype=np.float64) - 128) * 2
                     for k in range(3)], axis=-1)
    out = _rgb(_lab(paint) + soft)
    filled = ((b[..., 3] == 0) & (v[..., 3] > 0))[rows][:, cols]
    out[filled] = v[..., :3][rows][:, cols][filled]
    return Image.fromarray((out + .5).astype(np.uint8), "RGB")


def compose_variant(base_painting, member_painting, differ):
    """A near-identical variant drawn from its family's base painting: the base everywhere, the member's own painting
    where their game textures differ (grown by a quarter of a game pixel and softened), so on/off states, levels and
    counters match instead of each being painted on its own (after linkiez/minecraft-lora's variant harmonising)."""
    size = base_painting.size
    member = member_painting.convert("RGBA").resize(size, Image.LANCZOS) if member_painting.size != size \
        else member_painting.convert("RGBA")
    cell = size[0] / differ.shape[1]
    mask = Image.fromarray((differ * 255).astype(np.uint8)).resize(size, Image.NEAREST)
    grow = max(int(cell / 4) | 1, 3)
    mask = mask.filter(ImageFilter.MaxFilter(grow)).filter(ImageFilter.GaussianBlur(cell / 8))
    m = np.asarray(mask).astype(np.float64)[..., None] / 255
    out = np.asarray(base_painting.convert("RGBA")).astype(np.float64) * (1 - m) + np.asarray(member).astype(np.float64) * m
    return Image.fromarray(np.clip(out + .5, 0, 255).astype(np.uint8))



# The interface (#504, Dec 25): screens, HUD sprites and widgets at the game's own proportions.
def gui_edition(image, source, size, sprite=False):
    """An interface texture at SIZE (pixels per 16 game pixels) in the game's own proportions: a 200 by 20 button is
    800 by 80 at 64x, not a square. A painted sprite keeps its painted outline; anything else is cut by the game's
    alpha, scaled texel-exact."""
    width, height = max(1, source.width * size // 16), max(1, source.height * size // 16)
    if sprite and image.mode == "RGBA":
        return image.resize((width, height), Image.LANCZOS)
    out = image.convert("RGB").resize((width, height), Image.LANCZOS).convert("RGBA")
    out.putalpha(source.convert("RGBA").getchannel("A").resize((width, height), Image.NEAREST))
    return out


def find_slots(game, sizes=(18, 26)):
    """The item slots drawn in a game screen, as texel boxes (x0, y0, x1, y1): the game's sunken squares, a dark
    (55 grey) top and left edge and a white bottom and right edge round a flat mid-grey (139) well. Each SIZE is a
    slot's outer width: 18 for an ordinary slot, 26 for a result slot."""
    rgb = np.asarray(game.convert("RGB"), dtype=np.int16)
    dark = np.abs(rgb - 55).sum(-1) <= 9
    light = rgb.min(-1) >= 250
    well = np.abs(rgb - 139).sum(-1) <= 9
    height, width = dark.shape
    found = []
    for size in sizes:
        for y in range(height - size + 1):
            for x in range(width - size + 1):
                if not dark[y, x] or (x and dark[y, x - 1] and dark[y, x - 1:x + size - 1].all()):
                    continue
                if not (dark[y, x:x + size - 1].all() and dark[y:y + size - 1, x].all()
                        and light[y + size - 1, x + 1:x + size].all() and light[y + 1:y + size, x + size - 1].all()):
                    continue
                inner = well[y + 1:y + size - 1, x + 1:x + size - 1]
                if inner.mean() >= 0.6:
                    found.append((x, y, x + size, y + size))
    return [b for b in found if not any(o != b and o[0] <= b[0] and o[1] <= b[1] and o[2] >= b[2] and o[3] >= b[3]
                                        for o in found)]


def black_windows(game, least=6):
    """Pure black areas of a game screen at least LEAST texels across (the inventory's player view), as a mask at the
    game's size; the panel's one-texel black outline does not count."""
    g = np.asarray(game.convert("RGBA"))
    black = (g[..., :3].max(-1) == 0) & (g[..., 3] == 255)
    core = black.copy()
    r = least // 2
    padded = np.pad(black, r, constant_values=False)
    h, w = black.shape
    for dy in range(-r, r + 1):
        for dx in range(-r, r + 1):
            core &= padded[r + dy:r + dy + h, r + dx:r + dx + w]
    grown = np.zeros_like(core)
    padded = np.pad(core, r, constant_values=False)
    for dy in range(-r, r + 1):
        for dx in range(-r, r + 1):
            grown |= padded[r + dy:r + dy + h, r + dx:r + dx + w]
    return grown & black


def without_slots(game):
    """GAME, a screen, with its item slots (find_slots) filled with its panel colour (the commonest opaque colour
    outside them): the guide a screen is painted from, so the painting has no sockets of its own to land a few pixels
    off the game's; the pack puts its own socket in each slot afterwards (lock_screen)."""
    rgba = np.asarray(game.convert("RGBA")).copy()
    slots = find_slots(game)
    outside = rgba[..., 3] == 255
    for x0, y0, x1, y1 in slots:
        outside[y0:y1, x0:x1] = False
    colours, counts = np.unique(rgba[outside][:, :3], axis=0, return_counts=True)
    panel = colours[int(np.argmax(counts))]
    for x0, y0, x1, y1 in slots:
        rgba[y0:y1, x0:x1, :3] = panel
    return Image.fromarray(rgba, "RGBA")


def socket_at(socket, width, height, rim=2 / 18):
    """The painted SOCKET at WIDTH by HEIGHT pixels: an ordinary slot's size is a plain resize; a larger one (the
    26-pixel result slot) keeps its rim at an ordinary slot's width, with RIM of the socket's width a corner, and only
    the rim's sides and the plain floor scaled to fill."""
    socket = socket.convert("RGBA")
    ordinary = round(width * 18 / max(width, height))
    if abs(width - height) > 1 or width <= ordinary + 1 or min(width, height) < 32:
        return socket.resize((width, height), Image.LANCZOS)
    cut = max(1, round(socket.width * rim))
    edge = max(1, round(width * 18 / 26 * rim))
    out = Image.new("RGBA", (width, height))
    xs = ((0, cut, 0, edge), (cut, socket.width - cut, edge, width - edge), (socket.width - cut, socket.width, width - edge, width))
    ys = ((0, cut, 0, edge), (cut, socket.height - cut, edge, height - edge), (socket.height - cut, socket.height, height - edge, height))
    for sx0, sx1, dx0, dx1 in xs:
        for sy0, sy1, dy0, dy1 in ys:
            out.paste(socket.crop((sx0, sy0, sx1, sy1)).resize((dx1 - dx0, dy1 - dy0), Image.LANCZOS), (dx0, dy0))
    return out


def lock_screen(image, game, socket, slots=None):
    """IMAGE, a painted screen at any scale, with the game's layout locked back in: every item slot of the game's
    (find_slots) gets the pack's one painted SOCKET filling it exactly (socket_at), so items sit in the middle of their
    sockets on every screen alike; pure black windows (black_windows) stay pure black."""
    out = image.convert("RGBA").copy()
    scale = image.width / game.width
    for x0, y0, x1, y1 in find_slots(game) if slots is None else slots:
        box = tuple(round(v * scale) for v in (x0, y0, x1, y1))
        out.alpha_composite(socket_at(socket, box[2] - box[0], box[3] - box[1]), box[:2])
    window = np.asarray(Image.fromarray(black_windows(game).astype(np.uint8) * 255).resize(out.size, Image.NEAREST)) > 0
    if window.any():
        rgba = np.asarray(out).copy()
        rgba[window, :3] = 0
        out = Image.fromarray(rgba, "RGBA")
    return out


def overlay_place(screen, overlay, least=0.3):
    """Where the game draws OVERLAY over SCREEN (a progress sprite, the furnace's flame or arrow), as a texel offset.
    Places on the drawn panel are scored by how many of the overlay's texels match the screen's, weighted up by how
    well their marks (texels unlike the overlay's commonest colour) overlap the overlay's own, so the lit arrow finds
    the empty arrow drawn under it rather than any plain stretch of panel. None when the best scores under LEAST."""
    rgba = np.asarray(screen.convert("RGBA"), dtype=np.int16)
    s = rgba[..., :3]
    o = np.asarray(overlay.convert("RGB"), dtype=np.int16)
    h, w = o.shape[:2]
    colours, counts = np.unique(o.reshape(-1, 3), axis=0, return_counts=True)
    panel = colours[int(np.argmax(counts))]
    marks = np.abs(o - panel).sum(-1) > 6
    view = np.lib.stride_tricks.sliding_window_view
    drawn = view(rgba[..., 3] > 0, (h, w)).all(axis=(-1, -2))
    agree = (np.abs(view(s, (h, w, 3))[..., 0, :, :, :] - o).sum(-1) <= 6).mean(axis=(-1, -2))
    windows = view(np.abs(s - panel).sum(-1) > 6, (h, w))
    overlap = (windows & marks).sum(axis=(-1, -2)) / np.maximum((windows | marks).sum(axis=(-1, -2)), 1)
    score = np.where(drawn, agree * (0.5 + overlap), 0)
    y, x = np.unravel_index(int(np.argmax(score)), score.shape)
    return (int(x), int(y)) if score[y, x] >= least else None


def progress_overlay(ours, game_screen, game_overlay, place=None):
    """The pack's own version of a progress sprite drawn over a screen (the furnace's flame and arrow): cut from the
    painted screen OURS where the game's overlay matches its screen, so its box blends into the painted panel, and
    lit where the overlay differs (the burning flame, the filled arrow): there the painted screen takes the game
    overlay's colours with its own light and shade (texel_colour). PLACE, where the game draws it, is found
    (overlay_place) unless given: a bar drawn over an empty gauge matches nothing there. None when it isn't found."""
    place = place or overlay_place(game_screen, game_overlay)
    if place is None:
        return None
    x, y = place
    w, h = game_overlay.size
    scale = ours.width / game_screen.width
    box = (round(x * scale), round(y * scale), round((x + w) * scale), round((y + h) * scale))
    crop = ours.convert("RGB").crop(box)
    under = np.asarray(game_screen.convert("RGB").crop((x, y, x + w, y + h)), dtype=np.int16)
    differs = np.abs(np.asarray(game_overlay.convert("RGB"), dtype=np.int16) - under).sum(-1) > 6
    mask = np.asarray(Image.fromarray(differs.astype(np.uint8) * 255).resize(crop.size, Image.NEAREST)) > 0
    lit = np.asarray(texel_colour(crop, game_overlay.convert("RGBA")))
    out = np.where(mask[..., None], lit, np.asarray(crop)).astype(np.uint8)
    image = Image.fromarray(out, "RGB").convert("RGBA")
    image.putalpha(game_overlay.convert("RGBA").getchannel("A").resize(crop.size, Image.NEAREST))
    return image


def lit_widget(image, scale, lift=0.16, rim=(255, 236, 196)):
    """A widget's highlighted state from its painted plain state: a little lighter, with a one-GUI-pixel (SCALE
    image pixels) warm rim round its edge, as the game outlines the button under the mouse. The rim follows the
    widget's own outline (its alpha), so a button with cut corners is lit along its cuts, not round a rectangle."""
    rgba = np.asarray(image.convert("RGBA"), dtype=np.float64).copy()
    rgba[..., :3] = rgba[..., :3] + (255 - rgba[..., :3]) * lift
    edge = max(1, int(round(scale)))
    alpha = image.convert("RGBA").getchannel("A")
    solid = np.pad(np.asarray(alpha) >= 128, edge, constant_values=False)
    h, w = rgba.shape[:2]
    inner = np.ones((h, w), bool)
    for dy in range(-edge, edge + 1):
        for dx in range(-edge, edge + 1):
            inner &= solid[edge + dy:edge + dy + h, edge + dx:edge + dx + w]
    rgba[(np.asarray(alpha) > 0) & ~inner, :3] = rim
    return Image.fromarray(np.clip(np.rint(rgba), 0, 255).astype(np.uint8), "RGBA")


def widget_outline(painted, gui_width, dark=55):
    """Where a painted widget's dark outline runs, in GUI pixels, for a frame with cut corners painted on a matte (the
    button, the slider): {"inset": {"left": u, "right": u}, "chamfer": {"tl": c, ...}}. The outline's outer edge stands
    INSET in from each end, and each corner is cut where u + v < its CHAMFER, u counted in from the end and v down
    from the top or up from the bottom. Measured on the master (GUI_WIDTH GUI pixels across), so every edition is cut
    alike: each row's first dark pixel within 6 GUI pixels of the end, the middle rows giving the inset and the rows
    in the cut its line."""
    lum = np.asarray(painted.convert("RGB"), dtype=np.float64).mean(-1)
    h, w = lum.shape
    t = w / gui_width
    reach = int(6 * t)
    insets, chamfers = {"left": [], "right": []}, {}
    for name, img in (("tl", lum), ("tr", lum[:, ::-1]), ("bl", lum[::-1]), ("br", lum[::-1, ::-1])):
        dark_rows = img[:, :reach] < dark
        u = np.where(dark_rows.any(1), np.argmax(dark_rows, 1), -1) / t
        v = np.arange(h) / t
        straight = u[int(h * .3):int(h * .5)]
        inset = float(np.median(straight[straight >= 0])) if (straight >= 0).any() else 0.0
        zone = (v >= 0.3) & (v <= 2.5) & (u > inset + 0.3)
        chamfers[name] = float(np.median((u + v)[zone])) if zone.any() else inset
        insets["left" if name[1] == "l" else "right"].append(inset)
    return {"inset": {side: float(np.mean(values)) for side, values in insets.items()}, "chamfer": chamfers}


def find_rivets(painted, gui_width, left, right, rim=4.0):
    """The rivets painted on a widget's two end caps (LEFT and RIGHT GUI pixels wide), each as (u, v, radius) in GUI
    pixels, u in from its own end: the circle whose rim is darkest against its bright dome, searched past the
    frame's RIM and round the middle height. Measured on the master (GUI_WIDTH GUI pixels across)."""
    lum = np.asarray(painted.convert("RGB"), dtype=np.float64).mean(-1)
    h, w = lum.shape
    t = w / gui_width
    gh = h / t
    angles = np.linspace(0, 2 * np.pi, 48, endpoint=False)
    found = []
    for img, cap in ((lum, left), (lum[:, ::-1], right)):
        def ring(cu, cv, r):
            xs = np.clip(((cu + r * np.cos(angles)) * t).astype(int), 0, w - 1)
            ys = np.clip(((cv + r * np.sin(angles)) * t).astype(int), 0, h - 1)
            return img[ys, xs].mean()
        best = None
        for cu in np.arange(rim + 1.5, cap - 1.0, 0.25):
            for cv in np.arange(gh / 2 - 2.5, gh / 2 + 2.51, 0.25):
                for r in np.arange(1.5, min(4.0, cap - cu, gh / 2) + 0.01, 0.25):
                    score = ring(cu, cv, r * 0.45) - ring(cu, cv, r)
                    if best is None or score > best[0]:
                        best = (score, float(cu), float(cv), float(r))
        if best is not None and best[0] > 25:
            found.append(best[1:])
        else:
            found.append(None)
    return found


def _smooth(x, fade):
    """0 below 0, 1 past FADE, a smoothstep between."""
    s = np.clip(x / fade, 0, 1)
    return s * s * (3 - 2 * s)


def assemble_widget(image, left, right, scale, outline, rivets=(), rim=4.0, top=3.75, fade=0.5):
    """A nine-slice widget (the button, the slider) rebuilt so its caps and middle are one surface: the owner saw the
    seam where the painted end caps met the repeating middle, and the matte painted round its cut corners (Dec 26).
    The middle (LEFT and RIGHT image pixels in from the ends) is made to repeat (canvas.seamless_x) and laid over the
    whole widget, in phase with where the game repeats it, so the caps share its background; from the painting the
    caps keep only their frame, the outline to RIM GUI pixels in (widget_outline), cut from the top and bottom rails
    along the frame's mitre (from the outer cut to the inner corner, TOP GUI pixels down), and their RIVETS
    (find_rivets), each set on a soft shadow. Outside the outline, the corners and the ends, is clear. SCALE is the
    image's pixels to a GUI pixel."""
    from art import canvas
    painted = np.asarray(image.convert("RGB"), dtype=np.float64)
    h, w = painted.shape[:2]
    tile = canvas.seamless_x(image.convert("RGB").crop((left, 0, w - right, h)))
    out = np.asarray(_tile_to(tile, w, h, offset=(-left) % tile.width), dtype=np.float64).copy()
    def coords(sub=1):
        ys, xs = np.mgrid[0:h * sub, 0:w * sub]
        x, y = (xs + 0.5) / sub, (ys + 0.5) / sub
        leftside, topside = x < w / 2, y < h / 2
        u = np.where(leftside, x, w - x) / scale
        v = np.where(topside, y, h - y) / scale
        inset = np.where(leftside, outline["inset"]["left"], outline["inset"]["right"])
        chamfer = np.select([topside & leftside, topside & ~leftside, ~topside & leftside],
                            [outline["chamfer"]["tl"], outline["chamfer"]["tr"], outline["chamfer"]["bl"]],
                            outline["chamfer"]["br"])
        return u, v, inset, chamfer
    u, v, inset, chamfer = coords()
    inside = np.minimum(u - inset, (u + v - chamfer) / np.sqrt(2))
    mitre = chamfer + v * (rim * np.sqrt(2) - top) / top
    keep = _smooth(rim + fade - inside, fade) * _smooth(mitre + fade / 2 - u, fade)
    out = out * (1 - keep[..., None]) + painted * keep[..., None]
    yy, xx = np.mgrid[0:h, 0:w]
    for side, rivet in zip(("left", "right"), rivets):
        if rivet is None:
            continue
        cu, cv, r = rivet
        cx = cu * scale if side == "left" else w - cu * scale
        cy = cv * scale
        far = np.hypot(xx + 0.5 - cx - 0.3 * scale, yy + 0.5 - cy - 0.45 * scale) / scale
        out *= 1 - 0.45 * _smooth(r + 0.6 - far, 0.8)[..., None]
        near = np.hypot(xx + 0.5 - cx, yy + 0.5 - cy) / scale
        take = _smooth(r + 0.3 - near, 0.3)[..., None]
        out = out * (1 - take) + painted * take
    sub = 4
    su, sv, sinset, schamfer = coords(sub)
    cover = ((su >= sinset) & (su + sv >= schamfer)).reshape(h, sub, w, sub).mean(axis=(1, 3))
    out[cover < 1] *= 0.35  # an edge pixel the outline only partly covers takes the outline's dark, not the matte
    rgba = np.dstack([np.clip(np.rint(out), 0, 255), np.rint(cover * 255)]).astype(np.uint8)
    return Image.fromarray(rgba, "RGBA")


def dim_widget(image, grey=0.6, dark=0.45):
    """A widget's disabled state from its painted plain state: mostly grey and darker, its painting still showing."""
    rgba = np.asarray(image.convert("RGBA"), dtype=np.float64).copy()
    mean = rgba[..., :3].mean(-1, keepdims=True)
    rgba[..., :3] = (rgba[..., :3] * (1 - grey) + mean * grey) * (1 - dark)
    return Image.fromarray(np.clip(np.rint(rgba), 0, 255).astype(np.uint8), "RGBA")


def panel_pieces(painted, texel=4):
    """The materials of the pack's painted panel (a screen painted as a plain board in a frame, cut to the game's
    panel outline; TEXEL painted pixels to a game pixel): the widest clean band of its board (no window or arrow in
    it), the four strips of its frame, each made to repeat along its length, and its four corners. Each side's width
    runs from the edge to just past the dark line where the frame meets the board: the darkest point of that side's
    edge-to-middle brightness profile (averaged along the edge, so the grain doesn't count) past the panel's own dark
    outer edge."""
    from art import canvas  # canvas imports this module
    rgba = painted.convert("RGBA")
    x0, y0, x1, y1 = rgba.getchannel("A").point(lambda a: 255 if a > 0 else 0).getbbox()
    rgba = rgba.crop((x0, y0, x1, y1))
    rgb = np.asarray(rgba.convert("RGB"), dtype=np.float64)
    h, w = rgb.shape[:2]
    lum = rgb.mean(-1)
    rows, cols = slice(int(h * .6), int(h * .8)), slice(int(w * .6), int(w * .8))
    sides = {}
    for side, profile in (("left", lum[rows].mean(0)), ("right", lum[rows].mean(0)[::-1]),
                          ("top", lum[:, cols].mean(1)), ("bottom", lum[:, cols].mean(1)[::-1])):
        reach = profile[: max(24, len(profile) // 6)]
        lit = int(np.argmax(reach > 70)) + 6  # past the panel's dark outer edge and into the copper
        sides[side] = int(np.argmin(reach[lit:]) + lit + 2)
    left, right, top, bottom = sides["left"], sides["right"], sides["top"], sides["bottom"]
    board = np.median(rgb[int(h * .6):int(h * .8), int(w * .3):int(w * .7)].reshape(-1, 3), axis=0)
    smooth = np.asarray(rgba.convert("RGB").filter(ImageFilter.GaussianBlur(max(2, texel))), dtype=np.float64)
    far = np.abs(smooth - board).sum(-1) > 120  # anything painted on the board, a window or an arrow, not its grain
    pad = int(round(2 * texel))
    dirty = far[:, left + pad:w - right - pad].mean(1) > 0.01
    dirty[:top + pad] = True
    dirty[h - bottom - pad:] = True
    best, start = (0, 0), None
    for y, bad in enumerate(list(dirty) + [True]):
        if not bad and start is None:
            start = y
        elif bad and start is not None:
            best = max(best, (start, y), key=lambda b: b[1] - b[0])
            start = None
    if best[1] - best[0] < 8 * texel:
        best = (top + pad, h - bottom - pad)
    image = rgba.convert("RGB")
    strip = lambda box: canvas.seamless_x(image.crop(box))
    upright = lambda box: canvas.seamless_x(image.crop(box).transpose(Image.ROTATE_90)).transpose(Image.ROTATE_270)
    return {
        "sides": sides, "texel": texel,
        "board": image.crop((left + pad, best[0], w - right - pad, best[1])),
        "top": strip((left, 0, w - right, top)), "bottom": strip((left, h - bottom, w - right, h)),
        "left": upright((0, top, left, h - bottom)), "right": upright((w - right, top, w, h - bottom)),
        "corners": {"tl": rgba.crop((0, 0, left, top)), "tr": rgba.crop((w - right, 0, w, top)),
                    "bl": rgba.crop((0, h - bottom, left, h)), "br": rgba.crop((w - right, h - bottom, w, h))},
    }


def _tile_to(image, width, height, offset=0):
    """IMAGE repeated to cover WIDTH by HEIGHT, from its top left, shifted OFFSET pixels left."""
    out = Image.new(image.mode, (width, height))
    for y in range(0, height, image.height):
        for x in range(-(offset % image.width), width, image.width):
            out.paste(image, (x, y))
    return out


def plank_board(pieces, width, height, scale, plank=18, phase=17):
    """The pack's board at WIDTH by HEIGHT pixels (SCALE pixels to a GUI pixel), laid as planks PLANK GUI pixels
    tall: each a strip of the painted board's clean band (panel_pieces), taken from a different height and made to
    repeat left to right (canvas.seamless_x), started at a different place along it, with a fine dark joint along its
    foot. A board tiled whole shows its repeat as a seam and the same knots in a grid; planks hide both, and are what
    a board of oak planks is. The joints fall PHASE GUI pixels down and every PLANK after, on the rows the game cuts a
    chest's screen at (it draws rows 0 to 17 + 18 per row of slots, then the player's part from 126), so the cut
    always lands on a joint."""
    from art import canvas
    band = pieces["board"]
    k = scale / pieces["texel"]
    if abs(k - 1) > 0.01:
        band = band.resize((max(8, round(band.width * k)), max(8, round(band.height * k))), Image.LANCZOS)
    tall = max(4, round(plank * scale))
    joint = max(1, round(scale / 2))
    out = Image.new("RGB", (width, height))
    strips = {}
    first = round(phase * scale) - tall
    for n, y in enumerate(range(first, height, tall)):
        top = (n * 7919) % max(1, band.height - tall) if band.height > tall else 0
        if top not in strips:
            piece = band.crop((0, top, band.width, min(band.height, top + tall)))
            strips[top] = canvas.seamless_x(piece.resize((piece.width, tall), Image.LANCZOS)
                                            if piece.height < tall else piece)
        out.paste(_tile_to(strips[top], width, tall, offset=(n * 4271) % strips[top].width), (0, y))
    rgb = np.asarray(out, dtype=np.float64).copy()
    for y in range(first + tall, height + tall, tall):
        rgb[max(0, y - joint):max(0, min(height, y))] *= 0.5
        rgb[max(0, y - 2 * joint):max(0, min(height, y - joint))] *= 0.85
    return Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8), "RGB")


def draw_frame(out, box, pieces, thickness, outside=False):
    """The pack's frame drawn on OUT round BOX (left, top, right, bottom, in OUT's pixels): its corners once and its
    strips repeated along each side, every piece scaled by one factor (never squashed), so its widest side is
    THICKNESS pixels. With OUTSIDE, the frame surrounds the box (a window's bezel) instead of lining it."""
    sides = pieces["sides"]
    k = thickness / max(sides.values())
    l, r, t, b = (max(1, round(sides[s] * k)) for s in ("left", "right", "top", "bottom"))
    x0, y0, x1, y1 = box
    if outside:
        x0, y0, x1, y1 = x0 - l, y0 - t, x1 + r, y1 + b
    def run(piece, length, along_x, across):
        size = (max(1, round(piece.width * k)), across) if along_x else (across, max(1, round(piece.height * k)))
        scaled = piece.resize(size, Image.LANCZOS)
        return _tile_to(scaled, length, across) if along_x else _tile_to(scaled, across, length)
    if x1 - x0 > l + r:
        out.paste(run(pieces["top"], x1 - x0 - l - r, True, t), (x0 + l, y0))
        out.paste(run(pieces["bottom"], x1 - x0 - l - r, True, b), (x0 + l, y1 - b))
    if y1 - y0 > t + b:
        out.paste(run(pieces["left"], y1 - y0 - t - b, False, l), (x0, y0 + t))
        out.paste(run(pieces["right"], y1 - y0 - t - b, False, r), (x1 - r, y0 + t))
    for name, size, at in (("tl", (l, t), (x0, y0)), ("tr", (r, t), (x1 - r, y0)),
                           ("bl", (l, b), (x0, y1 - b)), ("br", (r, b), (x1 - r, y1 - b))):
        corner = pieces["corners"][name].convert("RGBA").resize(size, Image.LANCZOS)
        out.paste(corner.convert("RGB"), at, corner.getchannel("A"))


INLAY = ((0.0, (24, 14, 10)), (0.22, (58, 36, 24)), (0.55, (128, 86, 42)), (1.0, (250, 222, 160)))


def _inlay_colour(lum):
    """A colour from the pack's inlay ramp, dark walnut through dark brass to bright brass, for game greys 0 to 1."""
    stops = np.array([s for s, _ in INLAY])
    colours = np.array([c for _, c in INLAY], dtype=np.float64)
    return np.stack([np.interp(lum, stops, colours[:, c]) for c in range(3)], axis=-1)


def screen_grounds(game, slots, least=200, side=10, fill=0.7):
    """The flat grounds of a game screen: (panel colour, recesses). A ground is a connected area of one colour,
    outside the slots, at least LEAST texels, SIDE texels each way and filling FILL of its box (so an arrow or a flame
    is not one; the panel, round its slots, needn't be). The panel colour is the largest light ground's (or the largest ground's on a dark screen such as the
    gamemode switcher); every other ground of another colour, pure black windows aside, is a recess, as
    [(mask, rgb)]: the villager's trade list, the loom's and stonecutter's grids, the beacon's effect panels, the
    enchanting options, the scrollbar tracks. Taking one panel colour for the whole screen read the beacon's two dark
    panels, larger together than its light one, as its panel (Dec 26)."""
    rgba = np.asarray(game.convert("RGBA")).astype(np.int32)
    free = rgba[..., 3] > 0
    for x0, y0, x1, y1 in slots:
        free[y0:y1, x0:x1] = False
    key = (rgba[..., 0] << 16) | (rgba[..., 1] << 8) | rgba[..., 2]
    grounds = []
    for colour in np.unique(key[free]):
        mask = free & (key == colour)
        if mask.sum() < least:
            continue
        labels, count = _components(mask)
        for n in range(1, count + 1):
            part = labels == n
            area = int(part.sum())
            if area < least:
                continue
            ys, xs = np.nonzero(part)
            w, h = xs.max() - xs.min() + 1, ys.max() - ys.min() + 1
            boxy = min(w, h) >= side and area >= fill * w * h  # a recess is boxy; the panel, round its slots, isn't
            grounds.append((area, part, np.array([colour >> 16, (colour >> 8) & 255, colour & 255]), boxy))
    if not grounds:
        opaque = (rgba[..., 3] == 255) & free
        if not opaque.any():  # a part that is all slots (a mod's 3 x 3 grid packed on its own): its own colours
            opaque = rgba[..., 3] > 0
        colours, counts = np.unique(rgba[opaque][:, :3], axis=0, return_counts=True)
        return colours[int(np.argmax(counts))], []
    light = [g for g in grounds if g[2].mean() >= 128]
    panel = max(light or grounds, key=lambda g: g[0])[2]
    recesses = [(part, rgb) for _, part, rgb, boxy in grounds
                if boxy and np.abs(rgb - panel).sum() > 12 and not (rgb.max() == 0 and (rgba[part][:, 3] == 255).all())]
    return panel, recesses


def screen_marks(game, slots, frame):
    """The marks the game draws on a screen's panel (arrows, flames, bars, text boxes), as a mask at the game's size,
    with the panel colour and the recesses (screen_grounds): texels inside the panel's FRAME-texel border unlike its
    panel colour and outside its recesses, its slots and black windows and a texel round them."""
    rgba = np.asarray(game.convert("RGBA")).astype(np.int16)
    opaque = rgba[..., 3] == 255
    panel, recesses = screen_grounds(game, slots)
    inside = opaque.copy()
    padded = np.pad(opaque, frame, constant_values=False)
    h, w = opaque.shape
    for dy in (-frame, 0, frame):
        for dx in (-frame, 0, frame):
            inside &= padded[frame + dy:frame + dy + h, frame + dx:frame + dx + w]
    marks = inside & (np.abs(rgba[..., :3] - panel).sum(-1) > 12)
    for part, _ in recesses:
        marks &= ~part
    taken = np.zeros_like(marks)
    for x0, y0, x1, y1 in slots:
        taken[max(0, y0 - 1):y1 + 1, max(0, x0 - 1):x1 + 1] = True
    window = black_windows(game)
    grown = window.copy()
    grown[1:] |= window[:-1]; grown[:-1] |= window[1:]; grown[:, 1:] |= window[:, :-1]; grown[:, :-1] |= window[:, 1:]
    return marks & ~taken & ~grown, panel, recesses


def walnut_floor(socket, width, height, scale, grain=2.0):
    """The painted socket's plain floor (its middle 40%) made to repeat both ways and tiled over WIDTH by HEIGHT
    pixels: the pack's sunken walnut, for recesses and dark panels. Its grain is GRAIN times as coarse as in a slot
    (an 18-GUI-pixel socket at SCALE pixels to a GUI pixel), so a wide recess doesn't repeat it in a fine grid."""
    from art import canvas
    s = socket.convert("RGB")
    floor = s.crop((int(s.width * .3), int(s.height * .3), int(s.width * .7), int(s.height * .7)))
    size = max(16, round(floor.width * 18 * scale / s.width * grain))
    floor = floor.resize((size, size), Image.LANCZOS)
    floor = canvas.seamless_x(floor)
    floor = canvas.seamless_x(floor.transpose(Image.ROTATE_90)).transpose(Image.ROTATE_270)
    return _tile_to(floor, width, height)


def _walnut_tone(rgb):
    """How bright a recess's walnut is, from its game colour: the game's darker recesses stay darker."""
    return float(np.clip(0.35 + np.mean(rgb) / 255, 0.45, 1.2))


PARCHMENT = np.array([226, 212, 182])  # the station art's parchment, as canvas_station.oak pales toward it
PAPER_PALE = 0.4  # how far toward it: the station kit's paper (canvas_station.oak), where dark labels read


def compose_screen(game, pieces, size, socket, frame=6.5, bezel=2.5, paper=None):
    """A screen built from the pack's own pieces on the game's exact layout (the interface pilot, Dec 25): the
    painted board (panel_pieces) fills the panel, the painted copper frame lines its edge FRAME GUI pixels wide,
    (its widest side), each black window keeps its size inside a BEZEL-pixel frame, each recess (screen_grounds) is
    sunken walnut (walnut_floor), a dark see-through panel (the gamemode switcher) is walnut in a slim solid BEZEL
    frame, the game's marks are inlaid in the pack's walnut and
    brass (screen_marks, INLAY) with their outlines smoothed, and every slot gets the pack's painted socket
    (lock_screen). SIZE is the pack's pixels per 16 game pixels. Painting a screen whole cannot hold the game's
    geometry to a pixel; this does, on every screen alike. PAPER, a mask at the game's size, marks texels drawn as
    the station kit's paper (the board PAPER_PALE of the way to PARCHMENT) under the marks and the frame: a mod's
    light text fields, which it writes on in dark text. The game's own screens pass none."""
    scale = size / 16
    width, height = round(game.width * scale), round(game.height * scale)
    alpha = game.convert("RGBA").getchannel("A")
    bbox = alpha.point(lambda a: 255 if a > 0 else 0).getbbox()
    out = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    if bbox is None:
        return out
    box = tuple(round(v * scale) for v in bbox)
    slots = find_slots(game)
    marks, panel, recesses = screen_marks(game, slots, int(np.ceil(frame)))
    bw, bh = box[2] - box[0], box[3] - box[1]
    dark = np.mean(panel) < 0.4 * 255
    if dark:  # a dark panel (the gamemode switcher): walnut throughout, the game's alpha kept
        floor = np.asarray(walnut_floor(socket, bw, bh, scale), dtype=np.float64) * _walnut_tone(panel)
        out.paste(Image.fromarray(np.clip(floor, 0, 255).astype(np.uint8), "RGB"), box[:2])
    else:
        out.paste(plank_board(pieces, bw, bh, scale), box[:2])
    if recesses:
        floor = np.asarray(walnut_floor(socket, width, height, scale), dtype=np.float64)
        base = np.asarray(out, dtype=np.float64)
        for part, rgb in recesses:
            big = np.asarray(Image.fromarray(part.astype(np.uint8) * 255).resize((width, height), Image.NEAREST)) > 0
            base[big, :3] = np.clip(floor[big] * _walnut_tone(rgb), 0, 255)
        out = Image.fromarray(base.astype(np.uint8), "RGBA")
    if paper is not None and paper.any():
        big = np.asarray(Image.fromarray(paper.astype(np.uint8) * 255).resize((width, height), Image.NEAREST)) > 0
        base = np.asarray(out, dtype=np.float64)
        base[big, :3] = base[big, :3] * (1 - PAPER_PALE) + PARCHMENT * PAPER_PALE
        out = Image.fromarray(base.astype(np.uint8), "RGBA")
    if marks.any():
        g = np.asarray(game.convert("RGB"), dtype=np.float64).mean(-1) / 255
        colour = _inlay_colour(g)
        big = np.asarray(Image.fromarray(colour.astype(np.uint8), "RGB").resize((width, height), Image.NEAREST),
                         dtype=np.float64)
        soft = Image.fromarray((marks * 255).astype(np.uint8)).resize((width, height), Image.BILINEAR)
        soft = soft.filter(ImageFilter.GaussianBlur(max(0.5, scale / 3)))
        mask = np.asarray(soft) >= 128
        base = np.asarray(out, dtype=np.float64)
        lum = base[..., :3].mean(-1, keepdims=True)
        blurred = np.asarray(Image.fromarray(np.clip(lum[..., 0], 0, 255).astype(np.uint8))
                             .filter(ImageFilter.GaussianBlur(scale * 2)), dtype=np.float64)[..., None]
        grain = np.clip(lum / np.maximum(blurred, 1), 0.8, 1.2)
        base[mask, :3] = np.clip(big * grain, 0, 255)[mask]
        out = Image.fromarray(base.astype(np.uint8), "RGBA")
    rim = max(2, round((bezel if dark else frame) * scale))
    draw_frame(out, box, pieces, rim)
    window = black_windows(game)
    if window.any():
        ys, xs = np.nonzero(window)
        wbox = tuple(round(v * scale) for v in (xs.min(), ys.min(), xs.max() + 1, ys.max() + 1))
        draw_frame(out, wbox, pieces, max(2, round(bezel * scale)), outside=True)
    out = lock_screen(out, game, socket, slots)
    rgba = np.asarray(out).copy()
    rgba[..., 3] = np.asarray(alpha.resize((width, height), Image.NEAREST))
    if not dark:  # a light screen's partly clear texels are the game's shadow (the advancements window's inner edge)
        game_rgb = np.asarray(game.convert("RGB").resize((width, height), Image.NEAREST))
        shade = (rgba[..., 3] > 0) & (rgba[..., 3] < 255)
        rgba[shade, :3] = game_rgb[shade]
    if dark:  # its frame is solid round the see-through walnut, and slim: the switcher's icons sit 2.5 pixels in
        ring = np.zeros((height, width), bool)
        ring[box[1]:box[3], box[0]:box[2]] = True
        ring[box[1] + rim:box[3] - rim, box[0] + rim:box[2] - rim] = False
        rgba[ring & (rgba[..., 3] > 0), 3] = 255
    return Image.fromarray(rgba, "RGBA")


def atlas_drops(sizes):
    """The sprites the game's atlas stitcher would silently leave out, from SIZES ({name: (width, height)}): a copy of
    Minecraft 1.21.1's Stitcher. Sprites are placed tallest first (then widest, then by name); when none of the
    regions so far has room, the atlas grows to the next power of two, rightward or downward by its rule, and a
    downward strip is only as wide as the atlas so far. A sprite wider than that strip is dropped without a word, and the game then
    draws its missing-texture check in its place. The pack's 4x hotbar (728 by 88) met exactly that in the pilot
    (Dec 25), after Curios's 256-pixel panel and the 96-pixel selection frame had set the atlas 352 wide."""
    def pow2(v):  # Mth.smallestEncompassingPowerOfTwo
        return 0 if v <= 0 else 1 << (v - 1).bit_length()

    class Region:
        def __init__(self, x, y, w, h):
            self.x, self.y, self.w, self.h, self.holder, self.subs = x, y, w, h, None, None

        def add(self, name, w, h):
            if self.holder is not None or w > self.w or h > self.h:
                return False
            if w == self.w and h == self.h:
                self.holder = name
                return True
            if self.subs is None:
                self.subs = [Region(self.x, self.y, w, h)]
                k, l = self.w - w, self.h - h
                if l > 0 and k > 0:
                    if max(self.h, k) >= max(self.w, l):
                        self.subs += [Region(self.x, self.y + h, w, l), Region(self.x + w, self.y, k, self.h)]
                    else:
                        self.subs += [Region(self.x + w, self.y, k, h), Region(self.x, self.y + h, self.w, l)]
                elif k == 0:
                    self.subs.append(Region(self.x, self.y + h, w, l))
                elif l == 0:
                    self.subs.append(Region(self.x + w, self.y, k, h))
            return any(sub.add(name, w, h) for sub in self.subs)

    storage, width, height, dropped = [], 0, 0, []
    limit = 16384
    for name, (w, h) in sorted(sizes.items(), key=lambda item: (-item[1][1], -item[1][0], item[0])):
        if any(region.add(name, w, h) for region in storage):
            continue
        i, j, k, l = pow2(width), pow2(height), pow2(width + w), pow2(height + h)
        wide, tall = k <= limit, l <= limit
        if not wide and not tall:
            dropped.append(name)
            continue
        grow_x, grow_y = wide and i != k, tall and j != l
        rightward = grow_x if grow_x != grow_y else wide and i <= j
        if rightward:  # the new region runs to the next power of two, the atlas's full height
            if height == 0:
                height = l
            region = Region(width, 0, k - width, height)
            width = k
        else:  # or down, only as wide as the atlas so far
            region = Region(0, height, width, l - height)
            height = l
        if not region.add(name, w, h):
            dropped.append(name)
        storage.append(region)
    return dropped
