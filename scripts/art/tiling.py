"""Seamless block faces: a 2x2 seam check, periodic edit guides and wrap-safe extraction.

Two ways to ask an image model for a tile that repeats:

* ``periodic``: send a reference tile repeated 2x2 with a strong style prompt. The model
  paints across the visible internal joins. A centred period is cut from the response
  and its own wrap edges are neighbouring response pixels, so the outer join is as
  continuous as the painting itself. Two short cyclic min-cut paths replace the
  remaining difference between the repeats.
* ``cells``: send a guide of self-contained cells whose mortar runs along the whole
  tile edge. Nothing crosses the boundary, so mortar meets mortar.

Every result is measured with ``seam_report`` before anyone has to look at it.
"""
from __future__ import annotations

import hashlib
import io

import numpy as np
from PIL import Image, ImageDraw

# Recorded in each request: the guide and prompt format. Part of the job's identity.
VERSION = "tiling-v1"
# Recorded with each finished face. A saved response can be finished again offline.
FINISH = "quilt-v2"
# The wrap step may be this many times the median step between neighbouring lines.
SEAM_LIMIT = 1.6
# Flat colour has no interior steps, so compare against at least this RMS in 8-bit units.
STEP_FLOOR = 2.0
# The change of average colour across the join may exceed the tile's 90th percentile
# change by this factor. Hand-painted PureBDcraft terrain stays under 1.4, heavy random
# grain passes 99 times in 100, and a 12-unit gradient under that grain always fails.
DRIFT_LIMIT = 1.8
# A shift of average colour below this, in 8-bit units, is invisible.
DRIFT_FLOOR = 1.5
GUIDE = 1024
PERIOD = GUIDE // 2


def png(image):
    stream = io.BytesIO()
    image.save(stream, "PNG")
    return stream.getvalue()


def _rgb(image):
    return np.asarray(image.convert("RGB"), dtype=np.float64)


def _image(array):
    return Image.fromarray(np.clip(np.rint(array), 0, 255).astype(np.uint8), "RGB")


def tile(image, count=2):
    """Exact pixel repeats, never filtered across the join."""
    field = Image.new(image.mode, (image.width * count, image.height * count))
    for y in range(count):
        for x in range(count):
            field.paste(image, (x * image.width, y * image.height))
    return field


def _reduce(rgb, factor):
    if factor == 1:
        return rgb
    h, w = rgb.shape[0] // factor, rgb.shape[1] // factor
    return rgb[:h * factor, :w * factor].reshape(h, factor, w, factor, 3).mean(axis=(1, 3))


def texel_grid(steps):
    """Detect art drawn on a coarser texel grid, e.g. a 16-texel design stored at 64.

    Such art steps sharply at every texel boundary and barely inside a texel. The wrap
    always falls on a texel boundary, so it must be compared with the other boundaries.
    """
    n = len(steps)
    found = []
    for size in (2, 4, 8):
        if n % size or n // size < 4:
            continue
        boundary = steps[size - 1::size]
        inner = np.delete(steps, np.arange(size - 1, n, size))
        contrast = float(np.median(boundary)) / max(float(np.median(inner)), 1e-6)
        if contrast > 2.5:
            found.append((contrast, size))
    if not found:
        return 1
    best = max(c for c, _ in found)
    # Every multiple of the true grid also qualifies; prefer the finest strong one.
    return min(size for c, size in found if c >= .8 * best)


def _join(rgb, axis):
    """Measure the internal join of a 2x2 repeat against the tile's other line steps."""
    lines = np.moveaxis(rgb, axis, 0)
    n = len(lines)
    field = np.concatenate([lines, lines])  # one axis of the 2x2 mosaic
    steps = np.sqrt(np.mean(np.diff(field, axis=0)[:n] ** 2, axis=(1, 2)))
    # steps[n-1] crosses the copy boundary in the middle of the mosaic.
    grid = texel_grid(steps)
    interior = steps[grid - 1:n - 1:grid]
    typical = float(np.median(interior))
    return dict(seam=round(float(steps[n - 1]), 3), typical=round(typical, 3),
                strongest=round(float(interior.max()), 3), grid=grid,
                ratio=round(float(steps[n - 1] / max(typical, STEP_FLOOR)), 3))


def _drift(rgb, axis):
    """A broad change of light or colour across the tile, seen as a jump in line means.

    Averaging each line first cancels cell and grain edges, whose sign varies along the
    line. A gradient or vignette steps the same way everywhere and survives the mean.
    """
    lines = np.moveaxis(rgb, axis, 0)
    profile = lines.mean(axis=1)
    n = len(profile)
    width = max(2, n // 16)  # one Minecraft texel
    windows = np.array([profile[(np.arange(width) + k) % n].mean(axis=0) for k in range(n)])
    # jump[k] compares the texel after line k with the texel before it.
    jump = np.linalg.norm(windows - np.roll(windows, width, axis=0), axis=-1)
    # Line means jump at every course or crack, so only a jump among the largest stands out.
    baseline = float(np.percentile(jump[1:], 90))
    return dict(jump=round(float(jump[0]), 3), baseline=round(baseline, 3),
                ratio=round(float(jump[0] / max(baseline, DRIFT_FLOOR)), 3))


def seam_report(image, *, limit=SEAM_LIMIT, drift_limit=DRIFT_LIMIT):
    """Tile the image 2x2 and compare the joins with ordinary neighbouring pixels.

    ``seam`` compares the step across each join with the tile's typical step between
    neighbouring lines. ``drift`` compares the change of average colour across the join,
    which finds lighting that changes across the tile even where grain hides the step.
    """
    if image.width != image.height or image.width < 16:
        raise ValueError(f"Seam check needs a square tile of at least 16 pixels, got {image.size}")
    if image.mode in ("RGBA", "LA", "PA") or "transparency" in image.info:
        if image.convert("RGBA").getchannel("A").getextrema() != (255, 255):
            raise ValueError("Seam check needs an opaque tile")
    rgb = _rgb(image)
    axes = {key: dict(seam=_join(rgb, axis), drift=_drift(rgb, axis)) for key, axis in (("x", 1), ("y", 0))}
    worst = max(a["seam"]["ratio"] for a in axes.values())
    drift = max(a["drift"]["ratio"] for a in axes.values())
    passed = worst <= limit and drift <= drift_limit
    return dict(size=image.width, limit=limit, drift_limit=drift_limit, worst=worst, drift=drift,
                result="pass" if passed else "fail", axes=axes)


def describe(report):
    x, y = report["axes"]["x"], report["axes"]["y"]
    return (f"{report['result'].upper()} seam {report['worst']:.2f}/{report['limit']} "
            f"drift {report['drift']:.2f}/{report['drift_limit']} "
            f"(x {x['seam']['seam']:.1f} vs {x['seam']['typical']:.1f}, "
            f"y {y['seam']['seam']:.1f} vs {y['seam']['typical']:.1f})")


def preview(image, scale=None, *, label=None):
    """A 2x2 repeat at a fixed display size, upscaled once with nearest neighbour."""
    field = tile(image.convert("RGB"))
    if scale is None:
        scale = max(1, 256 // field.width)
    if scale != 1:
        field = field.resize((field.width * scale, field.height * scale), Image.Resampling.NEAREST)
    if label:
        band = Image.new("RGB", (field.width, 18), "#182226")
        ImageDraw.Draw(band).text((4, 3), label, fill="#dcc6a1")
        sheet = Image.new("RGB", (field.width, field.height + 18))
        sheet.paste(field, (0, 0))
        sheet.paste(band, (0, field.height))
        return sheet
    return field


def _edge_blur(rgb, sigma):
    """Separable Gaussian that never reads across the wrap: edges repeat outwards."""
    radius = max(1, int(3 * sigma))
    offsets = np.arange(-radius, radius + 1)
    weights = np.exp(-.5 * (offsets / sigma) ** 2)
    weights /= weights.sum()
    for axis in (0, 1):
        pad = [(0, 0)] * 3
        pad[axis] = (radius, radius)
        padded = np.pad(rgb, pad, mode="edge")
        n = rgb.shape[axis]
        rgb = sum(w * np.take(padded, np.arange(n) + radius + o, axis=axis)
                  for o, w in zip(offsets, weights))
    return rgb


def make_periodic(image, *, scale=1 / 32):
    """Periodic component of Moisan's periodic plus smooth decomposition.

    Removes the smooth difference between opposite edges (lighting, a colour drift)
    without touching the texture's detail. It cannot reconnect a broken feature.
    The edge difference is read from a copy blurred over half a Minecraft texel, away
    from the wrap, so a thin designed line lying on the edge (a stratum, a plank gap)
    is not mistaken for drift and spread across the whole tile. Equal edge pixels alone
    would pass the seam check while bending such a line; this keeps the line.
    """
    u = _rgb(image)
    h, w, _ = u.shape
    b = _edge_blur(u, max(1.0, scale * w)) if scale else u
    v = np.zeros_like(u)
    v[0] += b[-1] - b[0]
    v[-1] += b[0] - b[-1]
    v[:, 0] += b[:, -1] - b[:, 0]
    v[:, -1] += b[:, 0] - b[:, -1]
    q = np.arange(h).reshape(h, 1)
    r = np.arange(w).reshape(1, w)
    denominator = 2 * np.cos(2 * np.pi * q / h) + 2 * np.cos(2 * np.pi * r / w) - 4
    denominator[0, 0] = 1
    smooth = np.empty_like(u)
    for c in range(3):
        spectrum = np.fft.fft2(v[..., c]) / denominator
        spectrum[0, 0] = 0
        smooth[..., c] = np.real(np.fft.ifft2(spectrum))
    return _image(u - smooth)


def wrap_resize(image, size):
    """Resample a periodic tile with its own neighbours on every side."""
    if image.size == (size, size):
        return image.copy()
    padded = tile(image, 3)
    scale_x, scale_y = size / image.width, size / image.height
    big = padded.resize((round(padded.width * scale_x), round(padded.height * scale_y)),
                        Image.Resampling.LANCZOS)
    left, top = round(image.width * scale_x), round(image.height * scale_y)
    return big.crop((left, top, left + size, top + size))


def _blur_along(rgb, axis, sigma):
    radius = max(1, int(3 * sigma))
    offsets = np.arange(-radius, radius + 1)
    weights = np.exp(-.5 * (offsets / sigma) ** 2)
    weights /= weights.sum()
    return sum(w * np.roll(rgb, int(o), axis=axis) for o, w in zip(offsets, weights))


def heal(image, axes=("x", "y"), band=.05, blur=.015):
    """Soften a reference's own broken join so the model is not shown a line to copy.

    For each named join, roll it to the middle, blur across it only, inside a narrow
    band, and roll back. Grain running across the join is smeared together rather than
    flattened, and the rest of the reference keeps every pixel.
    """
    rgb = _rgb(image)
    for key in axes:
        axis = 1 if key == "x" else 0
        n = rgb.shape[axis]
        rolled = np.roll(rgb, n // 2, axis=axis)
        soft = _blur_along(rolled, axis, blur * n)
        near = np.abs(np.arange(n) + .5 - n / 2) / n
        mask = np.clip(1 - near / band, 0, 1)
        shape = [1, 1, 1]
        shape[axis] = n
        mask = (mask * mask * (3 - 2 * mask)).reshape(shape)
        rgb = np.roll(mask * soft + (1 - mask) * rolled, -(n // 2), axis=axis)
    return _image(rgb)


def texels(image):
    """Size of the texel grid a square image was drawn on, 1 for continuous paint."""
    rgb = _rgb(image)
    sizes = []
    for axis in (0, 1):
        lines = np.moveaxis(rgb, axis, 0)
        steps = np.sqrt(np.mean(np.diff(np.concatenate([lines, lines[:1]]), axis=0) ** 2, axis=(1, 2)))
        sizes.append(texel_grid(steps))
    return min(sizes)


def periodic_guide(reference, *, size=GUIDE):
    """Repeat a reference 2x2 on the request canvas after removing its edge drift.

    Art on a coarse texel grid is averaged to its texels first, so the guide shows soft
    shapes to repaint rather than squares to copy.
    """
    reference = reference.convert("RGB")
    grid = texels(reference)
    if grid > 1:
        reference = _image(_reduce(_rgb(reference), grid))
    reference = make_periodic(reference)
    # Judge the join at the reference's own size; an upscale hides every step.
    report = seam_report(reference)
    broken = [key for key, axis in report["axes"].items()
              if axis["seam"]["ratio"] > report["limit"] or axis["drift"]["ratio"] > report["drift_limit"]]
    cell = wrap_resize(reference, size // 2)
    return tile(heal(cell, broken) if broken else cell)


def inner_report(image, position):
    """Step ratio across the line where the guide's own joins sat inside the final tile."""
    rgb = _rgb(image)
    result = {}
    for key, axis in (("x", 1), ("y", 0)):
        lines = np.moveaxis(rgb, axis, 0)
        n = len(lines)
        steps = np.sqrt(np.mean(np.diff(np.concatenate([lines, lines[:1]]), axis=0) ** 2, axis=(1, 2)))
        i = int(round(position[0 if key == "x" else 1] * n)) % n
        # The step entering line i, compared with every step in the tile.
        step = steps[i - 1]
        result[key] = round(float(step / max(float(np.median(steps)), STEP_FLOOR)), 3)
    return result


def _voronoi_sites(seed, count):
    rng = np.random.default_rng(int(hashlib.sha256(seed.encode()).hexdigest()[:16], 16))
    side = int(np.ceil(np.sqrt(count)))
    # Jittered grid: even cell sizes with no straight courses.
    points = [((x + rng.uniform(.1, .9)) / side, (y + rng.uniform(.1, .9)) / side)
              for y in range(side) for x in range(side)]
    rng.shuffle(points)
    return np.array(points[:count])


def cells_guide(seed, *, count=11, size=GUIDE, mortar=1 / 64):
    """Self-contained cells. Mortar covers the whole tile edge, so no cell crosses it.

    Every joint is two 64x texels wide. Along the canvas edge one texel sits on each
    side, so the outermost pixels of a 64x face are pure mortar and two tiles meet in a
    joint as wide as the inner ones.
    """
    sites = _voronoi_sites(seed, count)
    ys, xs = np.mgrid[0:size, 0:size]
    coords = np.stack(((xs + .5) / size, (ys + .5) / size), axis=-1)
    d = np.linalg.norm(coords[:, :, None, :] - sites[None, None], axis=-1)
    order = np.sort(d, axis=-1)
    # Distance to the nearest bisector approximates the distance to a cell wall.
    wall = (order[..., 1] - order[..., 0]) / 2
    edge = np.minimum.reduce([coords[..., 0], 1 - coords[..., 0], coords[..., 1], 1 - coords[..., 1]])
    joint = np.minimum(wall, edge) < mortar
    nearest = np.argmin(d, axis=-1)
    tones = np.linspace(150, 196, count)
    guide = np.where(joint[..., None], 70.0, tones[nearest][..., None]).repeat(3, axis=-1)
    return _image(guide)


def detrend(rgb, px, py):
    """Remove light that drifts across the whole canvas, measured between the repeats.

    Perfectly periodic content gives a zero difference one period apart, so it is left
    alone exactly. A gradient across the canvas shows up as a constant difference.
    """
    h, w, _ = rgb.shape
    slope_x = (rgb[:, px:] - rgb[:, :w - px]).mean(axis=(0, 1)) / px
    slope_y = (rgb[py:] - rgb[:h - py]).mean(axis=(0, 1)) / py
    y, x = np.mgrid[0:h, 0:w]
    trend = (x - (w - 1) / 2)[..., None] * slope_x + (y - (h - 1) / 2)[..., None] * slope_y
    return rgb - trend, round(float(np.sqrt(np.mean(trend ** 2))), 3)


def estimate_period(rgb, axis, nominal=PERIOD, search=24):
    """The model may stretch the repeat a little. Find the shift that best matches it."""
    lines = np.moveaxis(_reduce(rgb, 4), axis, 0)
    n = len(lines)
    best, chosen = None, nominal
    for period in range(nominal - search, nominal + search + 1, 4):
        shift = period // 4
        a, b = lines[:n - shift], lines[shift:]
        score = float(np.mean((a - b) ** 2))
        if best is None or score < best:
            best, chosen = score, period
    spread = float(np.mean((lines - lines.mean(axis=(0, 1))) ** 2))
    # 0 means the two repeats are identical, 1 means they are as different as noise.
    return chosen, round(best / max(spread, 1e-9) / 2, 4)


def _cyclic_cut(cost, low):
    """Minimum path through cost[line, offset] that ends on its starting offset.

    Each line moves at most one offset. Offsets stay at or above ``low`` so the first
    samples of the band always come from the copy that continues the opposite edge.
    All start offsets run together, one row of ``acc`` each.
    """
    lines, width = cost.shape
    starts = np.arange(low, width - low)
    acc = np.full((len(starts), width), np.inf)
    acc[np.arange(len(starts)), starts] = cost[0, starts]
    allowed = np.full(width, np.inf)
    allowed[low:width - low] = 0
    back = np.zeros((lines, len(starts), width), dtype=np.int8)
    for i in range(1, lines):
        left = np.pad(acc[:, :-1], ((0, 0), (1, 0)), constant_values=np.inf)
        right = np.pad(acc[:, 1:], ((0, 0), (0, 1)), constant_values=np.inf)
        stacked = np.stack((left, acc, right))
        choice = np.argmin(stacked, axis=0)
        acc = np.take_along_axis(stacked, choice[None], 0)[0] + cost[i] + allowed
        back[i] = choice - 1
    # Close the loop exactly: the last line uses the start offset.
    totals = acc[np.arange(len(starts)), starts]
    k = int(np.argmin(totals))
    path = np.empty(lines, dtype=np.int64)
    path[-1] = starts[k]
    for i in range(lines - 1, 0, -1):
        path[i - 1] = path[i] + back[i, k, path[i]]
    return path, float(totals[k] / lines)


def _quilt_axis(field, period, start, band, feather=3):
    """Cut one period along axis 1 and join its wrap through a cyclic min-cut.

    Columns [start, start+period) are the main copy. In the band [0, band) the result
    can take the copy one period later instead, which continues the main copy's last
    column pixel for pixel. Offset 0 always comes from that later copy.
    """
    main = field[:, start:start + period]
    later = field[:, start + period:start + period + band]
    if later.shape[1] < band:
        raise ValueError("The response is too small to quilt this period")
    cost = np.sum((main[:, :band] - later) ** 2, axis=-1)
    path, mean = _cyclic_cut(cost, feather + 1)
    offsets = np.arange(band)[None, :] - path[:, None]
    # A short ramp across the cut hides a small difference in tone between the copies.
    weight = np.clip(.5 - offsets / (2 * feather), 0, 1)[..., None]
    result = main.copy()
    result[:, :band] = weight * later + (1 - weight) * main[:, :band]
    return result, mean


def _quiet_start(field, period, band, size=64):
    """Choose where the period starts so its wrap falls on an ordinary line.

    Any phase of a periodic painting is the same texture, rolled. A wrap that lands on a
    plank gap or crack reads like a seam to the 2x2 check even though nothing is broken,
    so start where one final texel changes least into the next. Stay a band away from
    the canvas edges, where a model is most likely to paint a border.
    """
    w = field.shape[1]
    texel = max(1, period // size)
    sums = np.concatenate([np.zeros((field.shape[0], 1, 3)), np.cumsum(field, axis=1)], axis=1)
    starts = np.arange(band, w - period - 2 * band + 1)
    ends = starts + period
    before = (sums[:, ends] - sums[:, ends - texel]) / texel
    after = (sums[:, ends + texel] - sums[:, ends]) / texel
    score = np.sqrt(np.mean((after - before) ** 2, axis=(0, 2)))
    centre = (w - period) // 2
    # Prefer the centre among near-equal candidates.
    score = score * (1 + .05 * np.abs(starts - centre) / max(centre, 1))
    return int(starts[np.argmin(score)])


def extract_periodic(image, *, size=64, band=None):
    """Cut a seamless tile from a 2x2 periodic response.

    The tile starts a quarter of the way in, away from the canvas edges. Its wrap joins
    are neighbouring response pixels. A min-cut inside a narrow band chooses where to
    change from one repeat to the next.
    """
    rgb = _rgb(image)
    h, w, _ = rgb.shape
    if h != w or w < 256:
        raise ValueError(f"Expected a square periodic response, got {image.size}")
    nominal = w // 2
    px, _ = estimate_period(rgb, 1, nominal)
    py, _ = estimate_period(rgb, 0, nominal)
    rgb, trend = detrend(rgb, px, py)
    (px, match_x), (py, match_y) = estimate_period(rgb, 1, nominal), estimate_period(rgb, 0, nominal)
    band = band or max(16, nominal // 8)
    # Columns first, over every row, then rows of the column result.
    sx = _quiet_start(rgb, px, band, size)
    columns, cost_x = _quilt_axis(rgb, px, sx, band)
    swapped = np.swapaxes(columns, 0, 1)
    sy = _quiet_start(swapped, py, band, size)
    rows, cost_y = _quilt_axis(swapped, py, sy, band)
    period = _image(np.swapaxes(rows, 0, 1))
    if period.width != period.height:
        period = wrap_resize(period, (period.width + period.height) // 2)
    final = wrap_resize(period, size)
    # The guide joined its copies at the canvas middle. Check the painting didn't keep a line there.
    joins = ((w // 2 - sx) / px, (h // 2 - sy) / py)
    info = dict(mode="periodic", finish=FINISH, period=[px, py], band=band, origin=[sx, sy], trend=trend,
                repeat_mismatch=[match_x, match_y],
                cut_rms=[round(cost_x ** .5, 2), round(cost_y ** .5, 2)],
                guide_join=inner_report(final, joins))
    return final, period, info


def extract_cells(image, *, size=64):
    """A cells response is one whole tile whose edge is mortar. Even out its tone only."""
    if image.width != image.height:
        raise ValueError(f"Expected a square cells response, got {image.size}")
    period = make_periodic(image)
    change = np.sqrt(np.mean((_rgb(period) - _rgb(image)) ** 2))
    return wrap_resize(period, size), period, dict(mode="cells", finish=FINISH,
                                                   smoothed=round(float(change), 3))


def finish(raw, mode, *, size=64):
    """Turn a saved response into a final tile plus its seam report. Free and offline."""
    with Image.open(io.BytesIO(raw), formats=["PNG"]) as image:
        image = image.convert("RGB")
    if mode == "periodic":
        final, period, info = extract_periodic(image, size=size)
    elif mode == "cells":
        final, period, info = extract_cells(image, size=size)
    else:
        raise ValueError(f"Unknown tiling mode {mode!r}")
    info["seam"] = seam_report(final)
    info["master_seam"] = seam_report(period)
    return final, period, info


# The house STYLE in texture_sheets lights every square like an object, with bevels on
# the upper left and shadows on the lower right. Repeated, that becomes a visible grid.
# The original-mode art direction also asks for ornament and fasteners, which a first
# sample put on deepslate as brass plaques. A repeating surface gets neither.
STYLE = """Original flat, orthographic texture art for Copperline, a clockwork voxel world.
Paint a clean graphic European comic-book material, legible at 64 texels. Use confident
angular silhouettes, hand-cut facets, restrained dark local-color outlines, two or three
broad flat cel shadows. Light each small feature on its own from the upper left. The
surface as a whole is evenly lit, with no gradient, vignette, rim or bevel around the
canvas. Rich midtones and quiet areas. No photographic grain, busy noise, heavy black
lines, pixel stair-steps or pixelation. Flat UV map only. No cubes, scenes, perspective,
margins, gaps, labels, lettering, numbers, logos, watermarks, external cast shadows or
presentation frames. This is a repeating surface: no ornament, inlays, plaques, fasteners,
pipes or hardware, and no single motif that would stand out when repeated."""


def prompt(label, brief, *, mode):
    lines = [STYLE, brief]
    if mode == "periodic":
        lines.append(
            "Image 1 is a scale and layout guide: one tile repeated two by two. Repaint the "
            "whole canvas as " + label + " in this style, a strong restyle rather than an "
            "upscale. Keep the guide's colours, the identity of the material, its large "
            "shapes, their positions and the two-by-two repetition exactly, so all four "
            "quarters show the same tile. Paint straight across the internal joins as one "
            "continuous surface. No borders, frames, vignettes, seams, edge highlights or "
            "lighting that changes across the canvas. Even, flat, neutral light.")
    elif mode == "cells":
        lines.append(
            "Image 1 is a layout guide of self-contained cells divided by dark mortar lines. "
            "Paint " + label + " in its natural colours, as one stone, plate or tile inside "
            "each cell, filling it to the mortar. Keep every mortar line exactly where it is "
            "drawn, including the mortar along all four outer edges. Each cell is complete in "
            "itself: no crack, vein, grain or highlight crosses a mortar line or the canvas "
            "edge. Mortar is one even colour. No frames, vignettes or lighting that changes "
            "across the canvas.")
    else:
        raise ValueError(f"Unknown tiling mode {mode!r}")
    return "\n".join(filter(None, lines))


def request(label, brief, model, quality, *, mode, reference=None, seed=None):
    """Parameters and guide for one edit. The guide never needs a source the caller withheld.

    The house palette is left out on purpose: a periodic reference already carries its
    colours, and a cells guide names a natural material.
    """
    if mode == "periodic":
        if reference is None:
            raise ValueError(f"Periodic tiling needs a reference image for {label}")
        guide = periodic_guide(reference)
    elif mode == "cells":
        guide = cells_guide(seed or label)
    else:
        raise ValueError(f"Unknown tiling mode {mode!r}")
    params = dict(model=model, quality=quality, n=1, output_format="png",
                  size=f"{GUIDE}x{GUIDE}", prompt=prompt(label, brief, mode=mode))
    return params, png(guide)
