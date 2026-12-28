"""Tests for art.banner_cloth: PYTHONPATH=scripts python -m unittest art.banner_cloth_test"""
import unittest

import numpy as np
from PIL import Image

from art import banner_cloth


class FakeSources:
    def __init__(self, images):
        self.images = images
        self.index = [f"assets/minecraft/textures/entity/banner/{name.rsplit('/', 1)[1]}.png" for name in images] + [
            "assets/minecraft/textures/entity/banner_base.png", "assets/minecraft/textures/entity/shield/base.png"]

    def image(self, resource):
        return self.images[resource]


def mask(shape):
    image = np.zeros((64, 64, 4), np.uint8)
    image[..., :3] = 230
    image[..., 3] = shape
    return Image.fromarray(image, "RGBA")


class BannerClothTest(unittest.TestCase):
    def setUp(self):
        flag = np.zeros((64, 64), np.uint8)
        flag[1:41, 1:21] = 255
        cross = np.zeros((64, 64), np.uint8)
        cross[10:12, 1:21] = 255
        cross[12, 1:21] = 191
        self.sources = FakeSources({"minecraft:entity/banner/base": mask(flag),
                                    "minecraft:entity/banner/cross": mask(cross)})
        cloth = np.full((256, 256, 3), 200, np.uint8)
        cloth[:, 40:44] = 120  # a fold
        self.cloth = Image.fromarray(cloth, "RGB")

    def test_every_banner_mask_is_made_and_shields_are_left(self):
        made = banner_cloth.patterns(self.cloth, self.sources)
        self.assertEqual(list(made), ["minecraft:entity/banner/base", "minecraft:entity/banner/cross"])

    def test_a_pattern_keeps_its_exact_shape_at_the_edition_size(self):
        made = banner_cloth.patterns(self.cloth, self.sources)["minecraft:entity/banner/cross"]
        self.assertEqual(made.size, (256, 256))
        alpha = np.asarray(made.getchannel("A"))
        want = np.asarray(self.sources.image("minecraft:entity/banner/cross").getchannel("A").resize((256, 256),
                                                                                                    Image.NEAREST))
        self.assertTrue((alpha == want).all())  # 191 at the soft edge stays 191
        self.assertTrue((np.asarray(made)[alpha == 0] == 0).all())

    def test_the_cloth_keeps_the_games_brightness_and_shows_the_folds(self):
        made = np.asarray(banner_cloth.patterns(self.cloth, self.sources)["minecraft:entity/banner/base"]).astype(float)
        flag = made[..., 3] > 0
        self.assertAlmostEqual(made[..., 0][flag].mean(), banner_cloth.BRIGHT, delta=1.0)
        self.assertLess(made[100, 42, 0], made[100, 60, 0] - 50)  # the fold is darker than the open cloth

    def test_a_cloth_of_the_wrong_proportion_is_refused(self):
        with self.assertRaises(ValueError):
            banner_cloth.pattern(self.sources.image("minecraft:entity/banner/cross"), np.zeros((256, 200)))


if __name__ == "__main__":
    unittest.main()
