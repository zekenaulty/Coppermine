"""Block sheets whose painting read the texture as one picture, mended from that painting's own patches (#504).

Some block textures are sheets of small cells that a model's cubes sample one by one: a turtle egg's shell pieces, a
sea pickle's sides and tops, the bamboo stalk's strips and leaf cells. Their paintings drew a scene instead (a pile of
eggs, a cluster of pickles, a bamboo grove), so each cube showed a slice of a picture. No paint is needed to mend
them: for each cell a model samples, the painting is searched for the patch whose shrunken copy best matches the
game's cell (best_patch, over every placement at the painting's own pixel offsets), and that patch, brought to the
game cell's colour, fills the cell. A cube's face then shows the painting's shell, skin or stalk brushwork, laid out
as the game's is.

The cells come from the models' explicit face UVs (Sources.uses), largest first; a cell that overlaps one already
filled fills only its new texels, so faces sharing texels agree. Only the misread paintings are mended: SHEETS names
them by their master's SHA-256 (its first 16 hex digits), so a repainted sheet keeps its painting. Found by comparing
every model face with its painting (docs/evidence/504-sheets).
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
}
MATCH = (0.6, 1.6)  # the most a channel's mean is scaled to meet the game cell's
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


def best_patch(paint, cell, k):
    """(score, y, x): the k-scaled patch of PAINT (an RGBA array, k pixels a texel) whose box-shrunk copy best
    matches CELL (an RGBA array of game texels), as the mean channel difference over the cell's opaque texels; its
    top left at (y, x) in the painting's pixels. (inf, 0, 0) when no patch is solid where the cell is."""
    h, w = cell.shape[:2]
    opaque = cell[..., 3] > 0
    best = (float("inf"), 0, 0)
    for oy in range(k):
        for ox in range(k):
            sub = paint[oy:, ox:]
            gh, gw = sub.shape[0] // k, sub.shape[1] // k
            if gh < h or gw < w:
                continue
            small = sub[:gh * k, :gw * k].reshape(gh, k, gw, k, 4).mean(axis=(1, 3))
            for y in range(gh - h + 1):
                for x in range(gw - w + 1):
                    window = small[y:y + h, x:x + w]
                    if (window[..., 3] < SOLID)[opaque].any():
                        continue
                    score = float(np.abs(window[..., :3] - cell[..., :3]).mean(axis=-1)[opaque].mean())
                    if score < best[0]:
                        best = (score, oy + y * k, ox + x * k)
    return best


def mend(painting, game, rects):
    """PAINTING (RGBA, k pixels a game texel) with each of RECTS refilled from its best patch (above), cut to the
    game cell's alpha and brought to its colour. GAME is the game's texture (RGBA array)."""
    paint = np.asarray(painting.convert("RGBA")).astype(float)
    k = paint.shape[1] // game.shape[1]
    out = paint.copy()
    written = np.zeros(paint.shape[:2], bool)
    for x0, y0, x1, y1 in rects:
        cell = game[y0:y1, x0:x1].astype(float)
        opaque = cell[..., 3] > 0
        if not opaque.any():
            continue
        score, py, px = best_patch(paint, cell, k)
        if score == float("inf"):
            continue
        patch = paint[py:py + (y1 - y0) * k, px:px + (x1 - x0) * k].copy()
        want = cell[..., :3][opaque].mean(axis=0)
        have = patch[..., :3].reshape(-1, 3).mean(axis=0)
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
