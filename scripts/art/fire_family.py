"""Soul fire and the campfire flames from the pack's painted fire (#504). No paint is needed.

- **Soul fire** is the game's fire in soul colours: the same 32 frames in the same order, with flames drawn a little
  differently (84% of soul fire's shape lies inside the painted fire's). Each soul fire strip is the edition's painted
  fire strip, frame for frame and shape for shape, with its colours moved to soul fire's (recolour): every pixel
  keeps its brightness rank among the painting's pixels and takes the colour the game's soul fire has at that rank.
- **A campfire's flame** is one tall tongue, 8 frames, not fire's carpet of licks. Each frame keeps the game's tongue
  (its alpha, at the edition's size) and the game's light (bright at the root, its smoothed brightness), and takes
  its licks from a painted fire frame: the painting's fine brightness, its broad light taken out, added on. The
  frame is then coloured by rank from the painted fire, so it burns in the painting's palette. The soul campfire's
  flame is that, recoloured to soul fire's.
"""
import io

import numpy as np
from PIL import Image

SOUL_FROM = {"minecraft:block/soul_fire_0": "minecraft:block/fire_0",
             "minecraft:block/soul_fire_1": "minecraft:block/fire_1"}
FIRE = "minecraft:block/fire_0"
CAMPFIRE = "minecraft:block/campfire_fire"
SOUL_CAMPFIRE = "minecraft:block/soul_campfire_fire"
LUMA = np.array([0.2126, 0.7152, 0.0722])
STEPS = 64  # brightness ranks in a colour ramp
LICKS = 0.8  # how much of the painting's fine brightness a campfire frame takes
LIGHT_BLUR = 3 / 64  # the game's light, smoothed (as a share of the frame's width)
LICK_BLUR = 6 / 64  # the painting's broad light, taken out of its licks


def ramp(soul):
    """STEPS colours of SOUL's opaque pixels (an RGBA array, any frames), darkest rank first."""
    pixels = soul[soul[..., 3] > 0][:, :3].astype(float)
    if not len(pixels):
        raise ValueError("the strip has no opaque pixels")
    order = np.argsort(pixels @ LUMA, kind="stable")
    ranked = pixels[order]
    edges = np.linspace(0, len(ranked), STEPS + 1).round().astype(int)
    last = len(ranked) - 1  # fewer pixels than steps: a step takes the pixel at its rank
    return np.array([ranked[min(a, last):max(b, min(a, last) + 1)].mean(axis=0) for a, b in zip(edges[:-1], edges[1:])])


def recolour(painted, soul):
    """PAINTED (a strip, RGBA) in the colours of SOUL (a strip, RGBA), each pixel by its brightness rank."""
    out = np.asarray(painted.convert("RGBA")).astype(float).copy()
    colours = ramp(np.asarray(soul.convert("RGBA")))
    opaque = out[..., 3] > 0
    light = out[..., :3][opaque] @ LUMA
    rank = np.empty(len(light))
    rank[np.argsort(light, kind="stable")] = np.arange(len(light))
    position = rank / max(len(light) - 1, 1) * (STEPS - 1)
    low = np.floor(position).astype(int)
    high = np.minimum(low + 1, STEPS - 1)
    blend = (position - low)[:, None]
    out[..., :3][opaque] = colours[low] * (1 - blend) + colours[high] * blend
    out[~opaque, :3] = 0
    return Image.fromarray(np.clip(np.round(out), 0, 255).astype(np.uint8), "RGBA")


def blur(values, sigma):
    """VALUES (2-D) under a Gaussian of SIGMA pixels, edges extended."""
    reach = max(1, int(3 * sigma))
    x = np.arange(-reach, reach + 1)
    kernel = np.exp(-x * x / (2 * sigma * sigma))
    kernel /= kernel.sum()
    padded = np.pad(values.astype(float), reach, mode="edge")
    padded = np.apply_along_axis(lambda v: np.convolve(v, kernel, "valid"), 0, padded)
    return np.apply_along_axis(lambda v: np.convolve(v, kernel, "valid"), 1, padded)


def frames_of(strip):
    """A strip's square frames, as RGBA arrays."""
    a = np.asarray(strip.convert("RGBA"))
    size = a.shape[1]
    return [a[n * size:(n + 1) * size] for n in range(a.shape[0] // size)]


def campfire(painted_fire, game_campfire):
    """The campfire flame's strip at the painted fire's size: the game's tongues lit as the game lights them, with
    the painting's licks, in the painting's palette."""
    painted, game = frames_of(painted_fire), frames_of(game_campfire)
    size = painted[0].shape[1]
    scale = size // game[0].shape[1]
    built = []
    for n, frame in enumerate(game):
        paint = painted[n * len(painted) // len(game)].astype(float)
        have = (paint[..., 3] > 0).astype(float)
        lick = paint[..., :3] @ LUMA * have
        spread = LICK_BLUR * size
        lick = np.where(have > 0, lick, blur(lick, spread) / np.maximum(blur(have, spread), 1e-3))
        light = blur(np.kron(frame[..., :3].astype(float) @ LUMA, np.ones((scale, scale))), LIGHT_BLUR * size)
        out = np.zeros((size, size, 4))
        out[..., :3] = np.clip(light + LICKS * (lick - blur(lick, spread)), 0, 255)[..., None]
        out[..., 3] = np.kron(frame[..., 3] > 0, np.ones((scale, scale))) * 255
        built.append(out)
    grey = Image.fromarray(np.concatenate(built).round().astype(np.uint8), "RGBA")
    return recolour(grey, painted_fire)


def strips(sources, edition):
    """{resource: strip} for soul fire and the campfire flames, each where the edition has painted the fire it comes
    from. EDITION maps a resource to the edition's image of it, or None; the game's strips are read whole from
    SOURCES. A strip whose frame count differs from its fire's is left to the game."""
    def game(resource):
        return Image.open(io.BytesIO(sources.read(resource))).convert("RGBA") if sources.has(resource) else None

    made = {}
    for soul, fire in SOUL_FROM.items():
        painted, original = edition(fire), game(soul)
        if painted is not None and original is not None \
                and painted.height // painted.width == original.height // original.width:
            made[soul] = recolour(painted, original)
    painted, original = edition(FIRE), game(CAMPFIRE)
    if painted is not None and original is not None and painted.width % original.width == 0:
        made[CAMPFIRE] = campfire(painted, original)
        soul = game(SOUL_CAMPFIRE)
        if soul is not None:
            made[SOUL_CAMPFIRE] = recolour(made[CAMPFIRE], soul)
    return made
