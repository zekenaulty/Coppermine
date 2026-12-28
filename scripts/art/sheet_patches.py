"""Block sheets whose painting read the texture as one picture, mended from that painting's own patches (#504).

Some block textures are sheets of small cells that a model's cubes sample one by one: a turtle egg's shell pieces, a
sea pickle's sides and tops, the bamboo stalk's strips and leaf cells. Their paintings drew a scene instead (a pile of
eggs, a cluster of pickles, a bamboo grove), so each cube showed a slice of a picture. No paint is needed to mend
them: for each cell a model samples, the painting is searched for the patch that best matches the game's cell
(best_patch, at every pixel offset, scored at the game's texel size), and that patch, brought to the game cell's
colour, fills the cell. A cube's face then shows the painting's shell, skin or stalk brushwork, laid out
as the game's is.

The cells come from the models' explicit face UVs (Sources.uses), largest first; a cell that overlaps one already
filled fills only its new texels, so faces sharing texels agree. Only the misread paintings are mended: SHEETS names
them by their master's SHA-256 (its first 16 hex digits), so a repainted sheet keeps its painting. Found by comparing
every model face with its painting (docs/evidence/504-sheets).

A candle's wick is one texel (WICK), dark in the game whether lit or not (the flame is a particle). Most lit
paintings drew a flame there and some unlit ones a pale wick, so both states take the unlit painting's wick,
darkened where needed to at most WICK_LIFT above the game's own wick (wicks).

A few thin cells are off in paintings that are otherwise right (cells): Create's table cloths drew the hem's bottom
row, the rail's lower row and the fold column in the cloth's light tone (CELL_MENDS: each such cell is mended from
the painting's best patch, as above), and the fluid pipe's family painting covers the black hole an open pipe end
shows (GAME_CELLS: kept as the game draws it).
"""
import hashlib

import numpy as np
from PIL import Image

SHEETS = {
    "minecraft:block/turtle_egg": "cdad07e0147daea7",
    "minecraft:block/turtle_egg_slightly_cracked": "a834507ebbd0a958",
    "minecraft:block/turtle_egg_very_cracked": "dd81fa22c618326d",
    "minecraft:block/sea_pickle": "f329f5b42298ad81",
    "minecraft:block/bamboo_stalk": "abbe275ddf1fd2ca",
    "minecraft:block/mangrove_propagule_hanging": "56241832f81a5bc8",
}
CANDLES = ["candle"] + [f"{colour}_candle" for colour in (
    "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple",
    "blue", "brown", "green", "red", "black")]
WICK = (0, 5)  # the wick's texel (x, y) in every candle texture
WICK_LIFT = 24  # how much brighter than the game's wick a painted wick may be
CLOTHS = [f"create:block/table_cloth/{colour}" for colour in (
    "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple",
    "blue", "brown", "green", "red", "black", "andesite", "brass", "copper")]
CELL_MENDS = {cloth: [(0, 31, 16, 32), (0, 17, 16, 18), (19, 18, 20, 29), (19, 17, 20, 18)] for cloth in CLOTHS}
GAME_CELLS = {"create:block/pipes_connected": [(24, 16, 32, 24)]}
MATCH = (0.6, 1.6)  # the most a channel's mean is scaled to meet the game cell's
LUMA = np.array([0.2126, 0.7152, 0.0722])
SOLID = 250  # a patch must be opaque everywhere the game's cell is (alpha, after shrinking)


def rebuild(master):
    """The sheets to mend: MASTER maps a resource to its master's bytes, or None when it has none."""
    chosen = set()
    for resource, digest in SHEETS.items():
        data = master(resource)
        if data is not None and hashlib.sha256(data).hexdigest().startswith(digest):
            chosen.add(resource)
    return chosen


def cells(uses, width):
    """The rectangles (x0, y0, x1, y1) in game texels that a texture's model faces sample, largest first. USES is
    Sources.uses(namespace)[texture]: (part, side, uv) for each face with an explicit uv; WIDTH the game texture's."""
    found = set()
    for _part, _side, uv in uses:
        u0, v0, u1, v1 = (round(c * width / 16) for c in uv)
        rect = (min(u0, u1), min(v0, v1), max(u0, u1), max(v0, v1))
        if rect[2] > rect[0] and rect[3] > rect[1]:
            found.add(rect)
    return sorted(found, key=lambda r: (-(r[2] - r[0]) * (r[3] - r[1]), r))


def best_patch(paint, cell, k, halves=False):
    """(score, y, x): the patch of PAINT (an RGBA array, k pixels a texel) that best matches CELL (an RGBA array of
    game texels), its top left at (y, x) in the painting's pixels, at any pixel offset. A patch is scored at the
    game's texel size (shrunk k times, so painted brushwork inside a texel costs nothing): the mean channel
    difference over the cell's opaque texels. With HALVES it is scored at half a texel too and the two averaged, so a
    patch that straddles two flat materials cannot pass for their average (a latch's metal against its wood); left
    off, a painting's detailed stalk or speckled shell is not marked down for its detail. (inf, 0, 0) when no patch
    is solid where the cell is."""
    from numpy.lib.stride_tricks import sliding_window_view
    h, w = cell.shape[0] * k, cell.shape[1] * k
    if paint.shape[0] < h or paint.shape[1] < w:
        return float("inf"), 0, 0
    blocks = sorted({k, max(k // 2, 1)} if halves else {k}, reverse=True)
    targets = []
    for b in blocks:
        big = np.kron(cell.astype(float), np.ones((k // b, k // b, 1)))
        targets.append((b, big, big[..., 3] > 0))
    opaque = np.kron(cell[..., 3] > 0, np.ones((k, k), bool))
    best = (float("inf"), 0, 0)
    for y in range(paint.shape[0] - h + 1):
        windows = sliding_window_view(paint[y:y + h], (h, w, 4))[0, :, 0]  # (x, h, w, 4)
        n = windows.shape[0]
        total = np.zeros(n)
        for b, big, mask in targets:
            small = windows.reshape(n, h // b, b, w // b, b, 4).mean(axis=(2, 4))
            diff = np.abs(small[..., :3] - big[..., :3]).mean(axis=-1)
            total += (diff * mask).sum(axis=(1, 2)) / max(int(mask.sum()), 1)
        scores = total / len(targets)
        scores[((windows[..., 3] < SOLID) & opaque).any(axis=(1, 2))] = np.inf
        x = int(np.argmin(scores))
        if scores[x] < best[0]:
            best = (float(scores[x]), y, x)
    return best


def mend(painting, game, rects, source=None, hue=False, halves=False):
    """PAINTING (RGBA, k pixels a game texel) with each of RECTS refilled from its best patch (above) in SOURCE (a
    painting at the same scale: the painting itself by default), cut to the game cell's alpha and brought to its
    colour: channel by channel, or with HUE kept, its brightness only. GAME is the game's texture (RGBA array);
    HALVES as for best_patch."""
    out = np.asarray(painting.convert("RGBA")).astype(float).copy()
    paint = out if source is None else np.asarray(source.convert("RGBA")).astype(float)
    k = out.shape[1] // game.shape[1]
    paint = paint.copy()
    written = np.zeros(out.shape[:2], bool)
    for x0, y0, x1, y1 in rects:
        cell = game[y0:y1, x0:x1].astype(float)
        opaque = cell[..., 3] > 0
        if not opaque.any():
            continue
        score, py, px = best_patch(paint, cell, k, halves)
        if score == float("inf"):
            continue
        patch = paint[py:py + (y1 - y0) * k, px:px + (x1 - x0) * k].copy()
        want = cell[..., :3][opaque].mean(axis=0)
        have = patch[..., :3].reshape(-1, 3).mean(axis=0)
        if hue:
            patch[..., :3] *= np.clip((want @ LUMA) / max(float(have @ LUMA), 1.0), *MATCH)
        else:
            patch[..., :3] *= np.clip(want / np.maximum(have, 1.0), *MATCH)
        patch[..., 3] = np.kron(opaque, np.ones((k, k))) * 255
        fresh = ~written[y0 * k:y1 * k, x0 * k:x1 * k]
        region = out[y0 * k:y1 * k, x0 * k:x1 * k]
        region[fresh] = patch[fresh]
        written[y0 * k:y1 * k, x0 * k:x1 * k] = True
    return Image.fromarray(np.clip(out.round(), 0, 255).astype(np.uint8), "RGBA")


def sheets(sources, edition, chosen):
    """{resource: image} for each sheet in CHOSEN (rebuild) the edition has, mended as above. EDITION maps a
    resource to the edition's image of it, or None."""
    made = {}
    for resource in sorted(chosen):
        painting = edition(resource)
        if painting is None or not sources.has(resource):
            continue
        game = np.asarray(sources.image(resource).convert("RGBA"))
        rects = cells(sources.uses(resource.split(":", 1)[0]).get(resource, []), game.shape[1])
        if rects and painting.width % game.shape[1] == 0:
            made[resource] = mend(painting, game, rects)
    return made


def wicks(sources, edition):
    """{candle: image} for both states of every candle: its painting with the wick texel from the same colour's unlit
    painting, no brighter than WICK_LIFT above the game's wick. EDITION maps a resource to the edition's image of it,
    or None."""
    made = {}
    for candle in CANDLES:
        unlit = edition(f"minecraft:block/{candle}")
        if unlit is None or not sources.has(f"minecraft:block/{candle}"):
            continue
        k = unlit.width // sources.image(f"minecraft:block/{candle}").width
        if k < 1:
            continue
        box = (WICK[0] * k, WICK[1] * k, (WICK[0] + 1) * k, (WICK[1] + 1) * k)
        wick = np.asarray(unlit.convert("RGBA").crop(box)).astype(float)
        for state in ("", "_lit"):
            resource = f"minecraft:block/{candle}{state}"
            painting = unlit if not state else edition(resource)
            if painting is None or painting.size != unlit.size or not sources.has(resource):
                continue
            game = np.asarray(sources.image(resource).convert("RGB")).astype(float)[WICK[1], WICK[0]] @ LUMA
            lum = wick[..., :3].reshape(-1, 3).mean(axis=0) @ LUMA
            scaled = wick.copy()
            scaled[..., :3] *= min(1.0, (game + WICK_LIFT) / max(lum, 1))
            mended = painting.convert("RGBA").copy()
            mended.paste(Image.fromarray(np.round(scaled).astype(np.uint8), "RGBA"), box[:2])
            made[resource] = mended
    return made


def fixed_cells(sources, edition):
    """{resource: image} for CELL_MENDS (each cell mended from the painting's best patch) and GAME_CELLS (each cell
    as the game draws it, a texel to k x k pixels). EDITION maps a resource to the edition's image of it, or None."""
    made = {}
    for resource, rects in CELL_MENDS.items():
        painting = edition(resource)
        if painting is None or not sources.has(resource):
            continue
        game = np.asarray(sources.image(resource).convert("RGBA"))
        if painting.width % game.shape[1] == 0:
            made[resource] = mend(painting, game, rects)
    for resource, rects in GAME_CELLS.items():
        painting = edition(resource)
        if painting is None or not sources.has(resource):
            continue
        game = np.asarray(sources.image(resource).convert("RGBA"))
        k = painting.width // game.shape[1]
        if k < 1 or painting.width % game.shape[1]:
            continue
        out = np.asarray(painting.convert("RGBA")).copy()
        for x0, y0, x1, y1 in rects:
            out[y0 * k:y1 * k, x0 * k:x1 * k] = np.kron(game[y0:y1, x0:x1], np.ones((k, k, 1), np.uint8))
        made[resource] = Image.fromarray(out, "RGBA")
    return made
