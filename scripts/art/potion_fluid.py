"""Create's potion fluid from the pack's painted water (#504). No paint is needed.

The game tints Create's potion fluid by the potion's colour, so its texture is grey: 32 frames of swirling liquid,
brighter than water's (a mean of 208 against water's 177), with an animation of its own (its frames match neither
water's nor Create's other fluids'). Its description read the potion as a bottle, so it was never painted. Here it is
the edition's painted water strip, frame for frame, with each pixel's brightness moved by rank to the game potion's
greys (art/fire_family.recolour), so a tinted potion is as light as Create draws it. It keeps water's timing (two
ticks a frame), since the frames are water's. potion_flow then flows from it like every other still (FLOW_FROM).
"""
import io
import json

from PIL import Image

from art import fire_family

POTION = "create:fluid/potion_still"
WATER = "minecraft:block/water_still"


def potion(sources, edition):
    """(strip, mcmeta) for the potion still, or None when the edition has no painted water or the frame counts
    differ. EDITION maps a resource to the edition's image of it, or None."""
    water = edition(WATER)
    if water is None or not sources.has(POTION) or not sources.has(WATER):
        return None
    game = Image.open(io.BytesIO(sources.read(POTION))).convert("RGBA")
    if water.height // water.width != game.height // game.width:
        return None
    strip = fire_family.recolour(water, game)
    meta = json.loads(sources.read(WATER, ".mcmeta").decode("utf-8-sig"))
    return strip, meta
