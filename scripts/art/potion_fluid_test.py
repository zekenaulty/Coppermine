"""Tests for art/potion_fluid.py."""
import io
import json
import unittest

import numpy as np
from PIL import Image

from art import potion_fluid


class Sources:
    def __init__(self, strips, metas):
        self.strips, self.metas = strips, metas

    def has(self, resource):
        return resource in self.strips

    def read(self, resource, suffix=""):
        if suffix == ".mcmeta":
            return json.dumps(self.metas[resource]).encode()
        out = io.BytesIO()
        self.strips[resource].save(out, "PNG")
        return out.getvalue()


def grey_strip(frames, size, low, high):
    a = np.zeros((size * frames, size, 4), np.uint8)
    a[..., 3] = 255
    a[..., :3] = np.linspace(low, high, size * frames * size).reshape(size * frames, size, 1).round()
    return Image.fromarray(a, "RGBA")


class PotionFluidTest(unittest.TestCase):
    def test_painted_water_relevelled_to_the_potions_greys_with_waters_timing(self):
        sources = Sources({potion_fluid.POTION: grey_strip(4, 16, 190, 230), potion_fluid.WATER: grey_strip(4, 16, 140, 210)},
                          {potion_fluid.WATER: {"animation": {"frametime": 2}}})
        water = grey_strip(4, 64, 100, 220)
        strip, meta = potion_fluid.potion(sources, {potion_fluid.WATER: water}.get)
        a = np.asarray(strip).astype(int)
        self.assertEqual(a.shape, (256, 64, 4))
        self.assertTrue((a[..., 0] == a[..., 1]).all() and (a[..., 1] == a[..., 2]).all())  # still grey, for the tint
        self.assertGreaterEqual(a[..., :3].min(), 188)
        self.assertLessEqual(a[..., :3].max(), 231)
        self.assertLess(a[0, 0, 0], a[-1, -1, 0])  # the painting's light order is kept
        self.assertEqual(meta, {"animation": {"frametime": 2}})

    def test_nothing_without_painted_water_or_with_other_frame_counts(self):
        sources = Sources({potion_fluid.POTION: grey_strip(4, 16, 190, 230), potion_fluid.WATER: grey_strip(4, 16, 140, 210)},
                          {potion_fluid.WATER: {"animation": {"frametime": 2}}})
        self.assertIsNone(potion_fluid.potion(sources, {}.get))
        self.assertIsNone(potion_fluid.potion(sources, {potion_fluid.WATER: grey_strip(3, 64, 100, 220)}.get))


if __name__ == "__main__":
    unittest.main()
