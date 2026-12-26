"""Boats and rafts made of the pack's own painted planks (#504). No paint is needed.

The game's boats are plank boards laid along each face of the boat model, with the paddles in the same wood. Here
every face the model draws (art-and-assets/copper-canvas/entity-uv.json) takes the edition's painted planks of its
wood:
- the boards run along the face's long side, as the game's do;
- a narrow face (a paddle's handle, a hull's rim) is cut from within one board, clear of the dark seams;
- each face keeps the game's brightness and colour for that face, relative to the game's planks, so the hull's
  inside and the paddle blades stay as much darker or lighter as the game has them;
- the raft keeps its green bindings: texels the game drew greener than its bamboo planks keep that tint, texel for
  texel over the painted bamboo.
A chest boat's chest is the edition's painted chest, face for face, each resized to the smaller box. The game draws
its chest model upside down, so faces are paired by what the game's own two textures show there (chest_pairs), not
by their place in the model.
"""
import zlib

import numpy as np
from PIL import Image

WOODS = ["oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "bamboo"]
RIGS = {"boat": "BoatModel.createBodyModel", "chest_boat": "ChestBoatModel.createBodyModel",
        "boat/bamboo": "RaftModel.createBodyModel", "chest_boat/bamboo": "ChestRaftModel.createBodyModel"}
CHEST = "minecraft:entity/chest/normal"
CHEST_RIG = "ChestRenderer.createSingleBodyLayer"
CHEST_PARTS = {"/chest_lid": "/lid", "/chest_lock": "/lock", "/chest_bottom": "/bottom"}
SHAPE = 1.6  # how far a chest face's proportions may differ from the boat face it is paired with
TURNS = {"none": lambda a: a, "flip x": lambda a: a[:, ::-1], "flip y": lambda a: a[::-1], "half turn": lambda a: a[::-1, ::-1]}
NARROW = 3  # texels across the boards at or under which a face is cut from within one board
BINDING = 6  # how much greener than the planks a raft texel must be to count as a binding
LUMA = np.array([0.2126, 0.7152, 0.0722])


def textures():
    """{resource: (rig name, planks resource)} for every boat and chest boat texture the game has."""
    found = {}
    for wood in WOODS:
        planks = f"minecraft:block/{wood}_planks"
        for kind in ("boat", "chest_boat"):
            rig = RIGS.get(f"{kind}/{wood}", RIGS[kind])
            found[f"minecraft:entity/{kind}/{wood}"] = (rig, planks)
    return found


def faces(rig):
    """The rig's distinct face rectangles in texels, (part, face index, (x0, y0, x1, y1)), widest first."""
    seen, found = set(), []
    for part, _, face, rect in rig["faces"]:
        x0, y0, x1, y1 = rect
        if x1 <= x0 or y1 <= y0 or rect in seen:
            continue  # an edge-on face, or one a mirrored part shares (the water patch reads the bottom's pixels)
        seen.add(rect)
        found.append((part, face, rect))
    return sorted(found, key=lambda f: -(f[2][2] - f[2][0]) * (f[2][3] - f[2][1]))


def seam_score(planks, start, span):
    """How clear of seams rows START..START+SPAN of PLANKS (an RGB array that tiles) are: the darkest row's mean."""
    rows = planks[..., :3] @ LUMA
    means = rows.mean(axis=1)
    picked = means[np.arange(start, start + span) % len(means)]
    return picked.min()


def board_cut(planks, w, h, seed):
    """(dx, dy) in pixels for a W x H pixel cut of PLANKS, whose boards run along x. Faces of NARROW texels or fewer
    across the boards are cut where the rows are brightest, so no seam runs down them."""
    size = planks.shape[0]
    rng = np.random.default_rng(seed)
    dx = int(rng.integers(size))
    texel = size // 16
    if h <= NARROW * texel:
        starts = sorted(range(0, size, max(1, texel // 2)), key=lambda s: (-seam_score(planks, s, h), s))
        return dx, starts[0]
    return dx, int(rng.integers(size))


def cut(planks, w, h, dx, dy):
    size = planks.shape[0]
    tiled = np.tile(planks, ((dy + h) // size + 1, (dx + w) // size + 1, 1))
    return tiled[dy:dy + h, dx:dx + w]


def chest_pairs(boat_game, chest_game, boat_rig, chest_rig):
    """{boat face rect: (chest face rect, turn)}: for each chest face of the boat, the face of the game's chest that
    looks most like it in the game's own pixels (from the same part, resized, turned or flipped)."""
    boat_game = np.asarray(boat_game.convert("RGBA")).astype(float)
    chest_game = np.asarray(chest_game.convert("RGBA")).astype(float)
    pairs = {}
    for part, _, face, (x0, y0, x1, y1) in boat_rig["faces"]:
        if part not in CHEST_PARTS or x1 <= x0 or y1 <= y0:
            continue
        target = boat_game[y0:y1, x0:x1]
        best = None
        for cpart, _, cface, (cx0, cy0, cx1, cy1) in chest_rig["faces"]:
            if cpart != CHEST_PARTS[part] or cx1 <= cx0 or cy1 <= cy0:
                continue
            shape = ((cx1 - cx0) / (cy1 - cy0)) / ((x1 - x0) / (y1 - y0))
            if not 1 / SHAPE <= shape <= SHAPE:
                continue  # a side pairs with a side, a top with a top
            piece = Image.fromarray(chest_game[cy0:cy1, cx0:cx1].astype(np.uint8), "RGBA")
            for turn, apply in TURNS.items():
                shaped = np.asarray(Image.fromarray(apply(np.asarray(piece))).resize((x1 - x0, y1 - y0), Image.BOX))
                error = np.abs(shaped.astype(float)[..., :3] - target[..., :3]).mean()
                if best is None or error < best[0]:
                    best = (error, (cx0, cy0, cx1, cy1), turn)
        if best is not None:
            pairs[(x0, y0, x1, y1)] = best[1:]
    return pairs


def compose(game, game_planks, painted_planks, rig, painted_chest=None, game_chest=None, chest_rig=None, name=""):
    """The boat texture GAME (its size the rig's) in PAINTED_PLANKS, at the planks' scale."""
    game = np.asarray(game.convert("RGBA")).astype(float)
    game_planks = np.asarray(game_planks.convert("RGB")).astype(float)
    painted = np.asarray(painted_planks.convert("RGBA")).astype(float)
    texel = painted.shape[0] // game_planks.shape[0]
    height, width = game.shape[:2]
    out = np.zeros((height * texel, width * texel, 4))
    planks_mean = game_planks.reshape(-1, 3).mean(axis=0)
    bamboo = "bamboo" in name
    pairs = {}
    if painted_chest is not None:
        chest = np.asarray(painted_chest.convert("RGBA"))
        chest_texel = chest.shape[0] // game_chest.height
        pairs = chest_pairs(Image.fromarray(game.astype(np.uint8), "RGBA"), game_chest, rig, chest_rig)
    for part, face, (x0, y0, x1, y1) in faces(rig):
        source = game[y0:y1, x0:x1]
        if (source[..., 3] == 0).all():
            continue
        w, h = (x1 - x0) * texel, (y1 - y0) * texel
        region = (slice(y0 * texel, y1 * texel), slice(x0 * texel, x1 * texel))
        if part in CHEST_PARTS and (x0, y0, x1, y1) in pairs:
            (cx0, cy0, cx1, cy1), turn = pairs[(x0, y0, x1, y1)]
            ct = chest_texel
            piece = TURNS[turn](chest[cy0 * ct:cy1 * ct, cx0 * ct:cx1 * ct])
            out[region] = np.asarray(Image.fromarray(np.ascontiguousarray(piece), "RGBA").resize((w, h), Image.LANCZOS))
            continue
        along_y = h > w  # the boards run along the face's long side
        boards = np.rot90(painted, 1) if along_y else painted
        cw, ch = (h, w) if along_y else (w, h)
        dx, dy = board_cut(boards, cw, ch, zlib.crc32(f"{name}{x0},{y0},{x1},{y1}".encode()))
        piece = cut(boards, cw, ch, dx, dy)
        if along_y:
            piece = np.rot90(piece, -1)
        opaque = source[..., 3] > 0
        ratio = source[..., :3][opaque].mean(axis=0) / np.maximum(planks_mean, 1)
        piece = piece.copy()
        piece[..., :3] *= ratio
        if bamboo:
            greener = source[..., 1] - source[..., 0] > BINDING
            if greener.any():
                tint = source[..., :3] / np.maximum(source[..., :3][opaque & ~greener].mean(axis=0), 1) \
                    if (opaque & ~greener).any() else np.ones_like(source[..., :3])
                big = np.kron(greener, np.ones((texel, texel))) > 0
                scale = np.kron(tint, np.ones((texel, texel, 1)))
                piece[big, :3] = piece[big, :3] * scale[big]
        piece[..., 3] = np.kron(source[..., 3], np.ones((texel, texel)))
        out[region] = piece
    out[..., 3] = np.where(np.kron(game[..., 3] > 0, np.ones((texel, texel))) > 0, out[..., 3], 0)
    out[out[..., 3] == 0, :3] = 0
    return Image.fromarray(np.clip(np.round(out), 0, 255).astype(np.uint8), "RGBA")


def boats(sources, edition, rigs):
    """{resource: image} for every boat texture whose wood the edition has painted. EDITION maps a resource to the
    edition's image of it, or None."""
    made = {}
    chest = edition(CHEST)
    for resource, (rig, planks) in textures().items():
        painted = edition(planks)
        if painted is None or not sources.has(resource) or rig not in rigs:
            continue
        with_chest = "chest_boat" in resource
        if with_chest and chest is None:
            continue
        made[resource] = compose(sources.image(resource), sources.image(planks), painted, rigs[rig],
                                 chest if with_chest else None,
                                 sources.image(CHEST) if with_chest else None,
                                 rigs[CHEST_RIG] if with_chest else None, name=resource)
    return made
