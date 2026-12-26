"""A chest's inside floor, dark as the game draws it (#504). No paint is needed.

When a chest opens, the game shows the top face of its lower box: the chest's wood rim around a dark well. Several
painted chests drew wood or even the lock plate there instead (the plain chest, both halves of the double chest,
the Christmas chest and Lootr's chests), so an open chest showed a bright floor. Here that face is rebuilt from the
same chest's painted underside, the face of the same size whose rim is the same wood, darkened texel by texel as
much as the game's floor is darker than the game's underside. The rim keeps the painting's wood; the well goes dark.

Only a floor painted clearly brighter than the game's is rebuilt (BRIGHTER), so chests whose painting already got it
right keep their own.
"""
import numpy as np
from PIL import Image

RIGS = {"single": "ChestRenderer.createSingleBodyLayer", "left": "ChestRenderer.createDoubleBodyLeftLayer",
        "right": "ChestRenderer.createDoubleBodyRightLayer"}
FLOOR, UNDERSIDE = 1, 0  # the lower box's faces: its top (seen inside an open chest) and its bottom
BRIGHTER = (1.6, 10.0)  # rebuilt when the painted floor's mean is over 1.6 x the game's plus 10
LUMA = np.array([0.2126, 0.7152, 0.0722])


def chests(sources):
    """The chest textures the game has that use the chest model: Minecraft's and Lootr's."""
    found = []
    for entry in sources.index:
        if not entry.endswith(".png"):
            continue
        if entry.startswith("assets/minecraft/textures/entity/chest/"):
            found.append("minecraft:" + entry[len("assets/minecraft/textures/"):-4])
        elif entry.startswith("assets/lootr/textures/chest"):
            found.append("lootr:" + entry[len("assets/lootr/textures/"):-4])
    return sorted(found)


def rig_name(resource):
    return RIGS["left" if resource.endswith("_left") else "right" if resource.endswith("_right") else "single"]


def faces(rig):
    """(floor rect, underside rect) of the rig's lower box, in texels."""
    bottom = {face: rect for part, _, face, rect in rig["faces"] if part == "/bottom"}
    return bottom[FLOOR], bottom[UNDERSIDE]


def luma(pixels):
    return pixels[..., :3] @ LUMA


def needs_floor(game, painted, rig):
    """Whether PAINTED (the edition's image of the chest texture GAME) has a floor clearly brighter than the game's."""
    (x0, y0, x1, y1), _ = faces(rig)
    game = np.asarray(game.convert("RGBA")).astype(float)
    painted = np.asarray(painted.convert("RGBA")).astype(float)
    k = painted.shape[0] // game.shape[0]
    inner = luma(game[y0 + 1:y1 - 1, x0 + 1:x1 - 1]).mean()
    drawn = luma(painted[(y0 + 1) * k:(y1 - 1) * k, (x0 + 1) * k:(x1 - 1) * k]).mean()
    scale, margin = BRIGHTER
    return drawn > inner * scale + margin


def floor(game, painted, rig):
    """PAINTED with its floor rebuilt from its underside, darkened as the game's floor is."""
    (fx0, fy0, fx1, fy1), (ux0, uy0, ux1, uy1) = faces(rig)
    game = np.asarray(game.convert("RGBA")).astype(float)
    out = np.asarray(painted.convert("RGBA")).astype(float).copy()
    k = out.shape[0] // game.shape[0]
    if (fx1 - fx0, fy1 - fy0) != (ux1 - ux0, uy1 - uy0):
        raise ValueError("the chest's floor and underside differ in size")
    ratio = game[fy0:fy1, fx0:fx1, :3] / np.maximum(game[uy0:uy1, ux0:ux1, :3], 8.0)
    ratio = np.kron(np.clip(ratio, 0.0, 1.5), np.ones((k, k, 1)))
    underside = out[uy0 * k:uy1 * k, ux0 * k:ux1 * k, :3]
    out[fy0 * k:fy1 * k, fx0 * k:fx1 * k, :3] = underside * ratio
    return Image.fromarray(np.clip(np.round(out), 0, 255).astype(np.uint8), "RGBA")


def floors(sources, edition, rigs):
    """{resource: image} for every chest whose painted floor needs rebuilding. EDITION maps a resource to the
    edition's image of it, or None."""
    made = {}
    for resource in chests(sources):
        painted = edition(resource)
        rig = rigs.get(rig_name(resource))
        if painted is None or rig is None:
            continue
        game = sources.image(resource)
        if game.size != tuple(rig["size"]):
            continue
        if needs_floor(game, painted, rig):
            made[resource] = floor(game, painted, rig)
    return made
