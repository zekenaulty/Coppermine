"""Tests for art/fire_family.py."""
import unittest

import numpy as np
from PIL import Image

from art import fire_family


def strip(colours, frames=2, size=4):
    """A strip of FRAMES square frames: a left half of COLOURS' first colour, a right half of its second, a clear
    top row."""
    a = np.zeros((size * frames, size, 4), np.uint8)
    for n in range(frames):
        a[n * size + 1:(n + 1) * size, :size // 2] = (*colours[0], 255)
        a[n * size + 1:(n + 1) * size, size // 2:] = (*colours[1], 255)
    return Image.fromarray(a, "RGBA")


class Edition:
    def __init__(self, images):
        self.images = images

    def __call__(self, resource):
        return self.images.get(resource)


class Sources:
    def __init__(self, strips):
        self.strips = strips

    def has(self, resource):
        return resource in self.strips

    def read(self, resource):
        import io
        out = io.BytesIO()
        self.strips[resource].save(out, "PNG")
        return out.getvalue()


class FireFamilyTest(unittest.TestCase):
    def test_keeps_the_painting_shape_and_brightness_order(self):
        painted = strip([(120, 40, 0), (255, 230, 150)], size=8)
        game = strip([(0, 90, 100), (200, 255, 255)], size=4)
        made = np.asarray(fire_family.recolour(painted, game))
        alpha = np.asarray(painted)[..., 3]
        self.assertTrue((made[..., 3] == alpha).all())
        self.assertTrue((made[alpha == 0, :3] == 0).all())
        dark, light = made[1, 0, :3].astype(int), made[1, 7, :3].astype(int)
        self.assertLess(dark @ fire_family.LUMA, light @ fire_family.LUMA)
        self.assertGreater(dark[2], dark[0])  # the painting's dark lick is now teal, not orange
        self.assertGreater(light[1], 200)

    def test_builds_only_where_the_fire_is_painted_and_frames_match(self):
        game = {"minecraft:block/soul_fire_0": strip([(0, 90, 100), (200, 255, 255)], frames=2),
                "minecraft:block/soul_fire_1": strip([(0, 90, 100), (200, 255, 255)], frames=2)}
        edition = Edition({"minecraft:block/fire_0": strip([(120, 40, 0), (255, 230, 150)], frames=2, size=16),
                           "minecraft:block/fire_1": strip([(120, 40, 0), (255, 230, 150)], frames=3, size=16)})
        made = fire_family.strips(Sources(game), edition)
        self.assertEqual(sorted(made), ["minecraft:block/soul_fire_0"])  # fire_1's frame count differs
        self.assertEqual(made["minecraft:block/soul_fire_0"].size, (16, 32))

    def test_campfire_keeps_the_game_tongue_and_takes_the_fire_palette(self):
        fire = strip([(120, 40, 0), (255, 230, 150)], frames=4, size=16)
        tongue = np.zeros((8, 4, 4), np.uint8)  # two 4x4 frames: a narrow tongue, bright at the root
        tongue[1:4, 1:3] = (200, 120, 20, 255)
        tongue[3, 1:3] = (255, 250, 200, 255)
        tongue[5:8, 1:3] = tongue[1:4, 1:3]
        game = {"minecraft:block/campfire_fire": Image.fromarray(tongue, "RGBA"),
                "minecraft:block/soul_campfire_fire": Image.fromarray(tongue[..., [2, 1, 0, 3]].copy(), "RGBA")}
        made = fire_family.strips(Sources(game), Edition({"minecraft:block/fire_0": fire}))
        flame = np.asarray(made["minecraft:block/campfire_fire"])
        self.assertEqual(flame.shape, (32, 16, 4))
        expected = np.kron(tongue[..., 3] > 0, np.ones((4, 4))) * 255
        self.assertTrue((flame[..., 3] == expected).all())
        root, tip = flame[15, 6, :3].astype(int), flame[4, 6, :3].astype(int)
        self.assertGreater(root @ fire_family.LUMA, tip @ fire_family.LUMA)  # lit as the game lights it
        self.assertGreater(root[0], root[2])  # in the fire's warm palette
        soul = np.asarray(made["minecraft:block/soul_campfire_fire"])
        self.assertTrue((soul[..., 3] == flame[..., 3]).all())
        self.assertGreater(soul[15, 6, 2], soul[15, 6, 0])  # and the soul flame is cool


if __name__ == "__main__":
    unittest.main()
