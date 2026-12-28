"""Varied surfaces: alternatives of one texture that any neighbour can sit beside (#579).

The game picks a block's model by weight for each position on its own, so any alternative may stand next to any
other, on every side. Each alternative here keeps the original's outer edge pixel for pixel and takes another
painting only inside a cut, laid where the two already agree (image quilting's minimum-error cut). Every join in a
wall is then the original's own join, and only the inside of a block changes from one block to the next.
"""
import numpy as np
from PIL import Image

ANALYSIS = 64  # the size the placement of another painting is chosen at, so every edition picks the same one


def _array(image):
    return np.asarray(image.convert("RGBA"), dtype=np.float64)


def bands(width):
    """(KEEP, ZONE) in pixels for a tile WIDTH wide: the outer KEEP pixels are always the original's, and the cut
    lies between KEEP and ZONE from each edge (2 and 16 at 64 px)."""
    keep = max(1, round(width * 2 / 64))
    return keep, max(keep + 2, round(width * 16 / 64))


def _side(cost, held, keep, zone):
    """For each line of COST [line, offset], the offset where the original ends: a path moving at most one offset a
    line, between KEEP and ZONE, minimising the cost of the cut along it plus HELD [line, offset], the price of
    keeping each pixel of the original nearer the edge than the cut."""
    offsets = np.arange(keep, zone + 1)
    price = np.cumsum(held, axis=1)  # price[:, o - 1]: keeping pixels 0..o-1
    cost = cost[:, keep:zone + 1] + price[:, offsets - 1] - price[:, keep - 1][:, None]
    total = cost[0].copy()
    back = np.zeros(cost.shape, dtype=np.int8)
    for line in range(1, len(cost)):
        left = np.concatenate(([np.inf], total[:-1]))
        right = np.concatenate((total[1:], [np.inf]))
        stacked = np.stack((left, total, right))
        choice = np.argmin(stacked, axis=0)
        total = stacked[choice, np.arange(len(offsets))] + cost[line]
        back[line] = choice - 1
    path = np.empty(len(cost), dtype=np.int64)
    path[-1] = int(np.argmin(total))
    for line in range(len(cost) - 1, 0, -1):
        path[line - 1] = path[line] + back[line, path[line]]
    return offsets[path]


def kept(original, other, keep, zone, bias=0.15, salience=2.0):
    """Boolean mask of the pixels taken from ORIGINAL (arrays of one size): a band round the edge, closed by four
    minimum-error cuts, one per side. Every pixel of the original kept has a price, BIAS times the median
    difference, raised by SALIENCE for a pixel far from the original's usual brightness: whatever the band keeps
    repeats on every block, so a pale or dark stone there would become the landmark that repeats."""
    height, width = original.shape[:2]
    diff = ((original[..., :3] - other[..., :3]) ** 2).sum(-1)
    light = original[..., :3] @ np.array([0.299, 0.587, 0.114])
    unusual = np.abs(light - np.median(light))
    unusual = unusual / max(float(unusual.mean()), 1e-6)
    held = bias * float(np.median(diff)) * (1 + salience * unusual)
    mask = np.zeros((height, width), dtype=bool)
    for turn in range(4):  # left, top, right, bottom: each side as the left of the tile turned that far
        d, h = np.rot90(diff, turn), np.rot90(held, turn)
        boundary = np.zeros_like(d)
        boundary[:, 1:] = d[:, :-1] + d[:, 1:]  # the two pixels the cut runs between
        ends = _side(boundary, h, keep, min(zone, d.shape[1] // 2 - 1))
        side = np.arange(d.shape[1])[None, :] < ends[:, None]
        mask |= np.rot90(side, -turn)
    return mask


def roll(image, shift):
    """IMAGE wrapped round by SHIFT, fractions (x, y) of its size."""
    width, height = image.size
    return Image.fromarray(np.roll(np.asarray(image), (round(shift[1] * height), round(shift[0] * width)),
                                   axis=(0, 1)))


def shifts(original, other, count=1, away=0.0, avoid=()):
    """COUNT wraps (x, y), in fractions of the tile, that make OTHER agree best with ORIGINAL in the band the cut
    runs through, judged at ANALYSIS pixels. Each lies at least AWAY (a fraction of the tile, measured round the
    wrap) from the others and from every shift in AVOID: pass ((0, 0),) when OTHER is ORIGINAL itself, so its stones
    move somewhere else."""
    a = _array(original.resize((ANALYSIS, ANALYSIS), Image.LANCZOS))[..., :3]
    b = _array(other.resize((ANALYSIS, ANALYSIS), Image.LANCZOS))[..., :3]
    keep, zone = bands(ANALYSIS)
    index = np.arange(ANALYSIS)
    edge = np.minimum(index, ANALYSIS - 1 - index)
    distance = np.minimum(edge[:, None], edge[None, :])
    ring = (distance >= keep) & (distance < zone)
    cost = np.empty((ANALYSIS, ANALYSIS))
    for dy in range(ANALYSIS):
        for dx in range(ANALYSIS):
            cost[dy, dx] = (((a - np.roll(b, (dy, dx), axis=(0, 1))) ** 2).sum(-1))[ring].mean()
    wrap = np.minimum(index, ANALYSIS - index)
    chosen, taken = [], [(round(x * ANALYSIS) % ANALYSIS, round(y * ANALYSIS) % ANALYSIS) for x, y in avoid]
    for _ in range(count):
        open_ = np.ones_like(cost, dtype=bool)
        for x, y in taken:
            dx, dy = wrap[(index - x) % ANALYSIS], wrap[(index - y) % ANALYSIS]
            open_ &= (dy[:, None] ** 2 + dx[None, :] ** 2) >= (away * ANALYSIS) ** 2
        if not open_.any():
            break
        dy, dx = np.unravel_index(np.argmin(np.where(open_, cost, np.inf)), cost.shape)
        taken.append((int(dx), int(dy)))
        chosen.append((int(dx) / ANALYSIS, int(dy) / ANALYSIS))
    return chosen


def alternative(original, painting, shift=(0.0, 0.0)):
    """ORIGINAL with PAINTING (same size, matched in tone), wrapped by SHIFT, inside a minimum-error cut. Returns the
    image and the share of its pixels that are still the original's."""
    painting = roll(painting.convert("RGBA").resize(original.size, Image.LANCZOS), shift)
    a, b = _array(original), _array(painting)
    keep, zone = bands(original.width)
    mask = kept(a, b, keep, zone)
    out = np.where(mask[..., None], a, b)
    image = Image.fromarray(out.round().clip(0, 255).astype(np.uint8), "RGBA")
    return image.convert(original.mode), float(mask.mean())


def wall(tiles, weights, count, seed):
    """COUNT x COUNT blocks, each picked from TILES by WEIGHTS with its own draw, as the game places them."""
    rng = np.random.default_rng(seed)
    weights = np.asarray(weights, dtype=float)
    picks = rng.choice(len(tiles), size=(count, count), p=weights / weights.sum())
    width, height = tiles[0].size
    out = Image.new("RGB", (width * count, height * count))
    for y in range(count):
        for x in range(count):
            out.paste(tiles[picks[y, x]].convert("RGB"), (x * width, y * height))
    return out, picks


def repeat_score(image, tile):
    """Mean correlation between a wall and itself moved one block across and one block down: 1.0 when every block
    is the same picture. It measures repetition, not quality; blur lowers it too."""
    a = np.asarray(image.convert("L"), dtype=np.float64)
    scores = []
    for axis in (0, 1):
        x = a[:-tile, :] if axis == 0 else a[:, :-tile]
        y = a[tile:, :] if axis == 0 else a[:, tile:]
        x, y = x - x.mean(), y - y.mean()
        scores.append(float((x * y).sum() / np.sqrt((x * x).sum() * (y * y).sum())))
    return sum(scores) / 2
