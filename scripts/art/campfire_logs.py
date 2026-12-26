"""The campfire's logs rebuilt where their painting read the texture as an icon sheet (#504). No paint is needed.

The game's campfire_log is a sheet: a strip of bark (rows 0-3), one log end (the 4 by 4 cell at rows 4-7), and the
ash bed (rows 8-13). campfire_log_lit has the same bark, the logs' glowing underside across rows 4-7 and the glowing
coal bed in rows 8-13. Their paintings drew small campfire pictures in the log end and the underside, and planks
with a picture on the coal bed, and every campfire shows them. Here:

- **The log end** is the edition's painted oak log top (the game's nearest log end by colour), cut to the cell and
  brought to the game cell's colour, face by face as the boats are.
- **Each lit frame's bark, underside and coal bed** are the painted unlit bark and ash bed with the game's char and
  glow moved onto them (guides.state_variant, as a mob's state is built): the painting's brushwork, charred and lit
  where the game's frame is. (The lit painting left out the bark's char and embers, so its animation moved ember
  colours onto plain bark as red and green specks.)
  The soul campfire's lit logs are built the same way from its own frames.

Only the misread paintings are rebuilt: MISREAD names them by their master's SHA-256 (its first 16 hex digits), so a
repainted log keeps its new painting. The soul campfire's lit logs have no painting of their own (pack builds them
from the campfire's), so they follow campfire_log_lit.
"""
import hashlib
import io

import numpy as np
from PIL import Image

from art import canvas_guides as guides

LOG = "minecraft:block/campfire_log"
LIT = ("minecraft:block/campfire_log_lit", "minecraft:block/soul_campfire_log_lit")
TOP = "minecraft:block/oak_log_top"
END = (0, 4, 4, 8)  # (x0, y0, x1, y1) in game texels
BARK = (0, 0, 16, 4)
UNDER = (0, 4, 16, 8)
BED = (0, 8, 16, 14)
MATCH = (0.6, 1.6)  # the most a channel's mean is scaled to meet the game cell's
MISREAD = {LOG: "77d19f51cbd4c240", LIT[0]: "f9504c631058649d"}  # Dec 26: icons in the log end, underside and bed


def rebuild(master):
    """The resources to rebuild: MASTER maps a resource to its master's bytes, or None when it has no master."""
    chosen = set()
    for resource, digest in MISREAD.items():
        data = master(resource)
        if data is not None and hashlib.sha256(data).hexdigest().startswith(digest):
            chosen.add(resource)
    if LIT[0] in chosen and master(LIT[1]) is None:
        chosen.add(LIT[1])
    return chosen


def scaled(box, k):
    return tuple(v * k for v in box)


def log_end(top, game_cell, size):
    """TOP (the painted log top) cut to SIZE pixels square and brought to GAME_CELL's mean colour (an RGBA array)."""
    piece = np.asarray(top.convert("RGB").resize((size, size), Image.LANCZOS)).astype(float)
    want = game_cell[..., :3].reshape(-1, 3).astype(float).mean(axis=0)
    have = piece.reshape(-1, 3).mean(axis=0)
    piece *= np.clip(want / np.maximum(have, 1.0), *MATCH)
    return np.clip(piece.round(), 0, 255).astype(np.uint8)


def lit_region(painted_log, game_log, game_frame, painted_box, game_box, k):
    """GAME_FRAME's GAME_BOX built from PAINTED_LOG's PAINTED_BOX (the unlit painting at k pixels a texel): the
    painting's brushwork with the game's change from GAME_LOG's PAINTED_BOX moved onto it. RGBA, the frame's alpha."""
    painting = painted_log.crop(scaled(painted_box, k))
    base = Image.fromarray(game_log).crop(painted_box)
    variant = Image.fromarray(game_frame).crop(game_box)
    rgb = np.asarray(guides.state_variant(painting, base, variant))
    alpha = np.kron(np.asarray(variant)[..., 3] > 0, np.ones((k, k), np.uint8)) * 255
    return np.dstack([rgb, alpha.astype(np.uint8)])


def logs(sources, edition, chosen):
    """{resource: image} for the campfire's unlit log sheet and its lit strips named in CHOSEN (rebuild), rebuilt as
    above. EDITION maps a resource to the edition's image of it, or None. Only textures the edition has are
    rebuilt."""
    def game(resource):
        return np.asarray(Image.open(io.BytesIO(sources.read(resource))).convert("RGBA")) \
            if sources.has(resource) else None

    made = {}
    painted, game_log, top = edition(LOG), game(LOG), edition(TOP)
    if painted is None or game_log is None:
        return made
    k = painted.width // game_log.shape[1]
    if top is not None and LOG in chosen:
        sheet = np.asarray(painted.convert("RGBA")).copy()
        x0, y0, x1, y1 = scaled(END, k)
        sheet[y0:y1, x0:x1, :3] = log_end(top, game_log[END[1]:END[3], END[0]:END[2]], x1 - x0)
        painted = Image.fromarray(sheet, "RGBA")
        made[LOG] = painted
    for lit in LIT:
        strip, frames = edition(lit), game(lit)
        if lit not in chosen or strip is None or frames is None or strip.width != painted.width:
            continue
        size = frames.shape[1]
        out = np.asarray(strip.convert("RGBA")).copy()
        for n in range(frames.shape[0] // size):
            frame = frames[n * size:(n + 1) * size]
            top_row = n * size * k
            for painted_box, game_box in ((BARK, BARK), (BARK, UNDER), (BED, BED)):
                x0, y0, x1, y1 = scaled(game_box, k)
                out[top_row + y0:top_row + y1, x0:x1] = lit_region(painted, game_log, frame, painted_box, game_box, k)
        made[lit] = Image.fromarray(out, "RGBA")
    return made
