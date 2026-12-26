"""Tests for art.boat_planks and art.chest_interior: PYTHONPATH=. python -m unittest art.boat_planks_test"""
import unittest

import numpy as np
from PIL import Image

from art import boat_planks, chest_interior


def planks(size, seam_rows=(15, 31, 47, 63), base=(180, 130, 70)):
    """Planks SIZE px square with boards running along x, a dark seam on each of SEAM_ROWS."""
    image = np.zeros((size, size, 4), np.uint8)
    image[..., :3] = base
    image[..., 3] = 255
    for row in seam_rows:
        image[row % size, :, :3] = (60, 40, 20)
    return image


def rig(faces, size):
    return {"size": size, "assumed": False, "faces": [(part, 0, face, rect) for part, face, rect in faces]}


class BoatPlanksTest(unittest.TestCase):
    def setUp(self):
        self.game_planks = Image.fromarray(planks(16, (3, 7, 11, 15)), "RGBA")
        self.painted = Image.fromarray(planks(64), "RGBA")
        game = np.zeros((32, 64, 4), np.uint8)
        game[0:6, 0:28] = (150, 110, 60, 255)  # a hull side, wide: 28 x 6 texels
        game[8:26, 40:42] = (200, 150, 80, 255)  # a paddle handle, narrow and tall: 2 x 18
        game[8:14, 50:57] = (90, 60, 30, 255)  # a dark blade: 7 x 6
        self.game = Image.fromarray(game, "RGBA")
        self.rig = rig([("/side", 0, (0, 0, 28, 6)), ("/paddle", 0, (40, 8, 42, 26)), ("/paddle", 1, (50, 8, 57, 14))],
                       (64, 32))

    def test_a_boat_is_made_at_the_planks_scale_and_keeps_the_games_shape(self):
        made = boat_planks.compose(self.game, self.game_planks, self.painted, self.rig, name="t")
        self.assertEqual(made.size, (256, 128))
        alpha = np.asarray(made)[..., 3] > 0
        want = np.kron(np.asarray(self.game)[..., 3] > 0, np.ones((4, 4))) > 0
        self.assertTrue((alpha == want).all())

    def test_a_narrow_face_is_cut_from_within_one_board(self):
        made = np.asarray(boat_planks.compose(self.game, self.game_planks, self.painted, self.rig, name="t")).astype(float)
        handle = made[8 * 4:26 * 4, 40 * 4:42 * 4, :3].mean(axis=-1)
        # the boards turn to run down the handle, and no seam runs down its length
        self.assertGreater(handle.mean(axis=0).min(), handle.mean() * 0.8)

    def test_each_face_keeps_the_games_brightness(self):
        made = np.asarray(boat_planks.compose(self.game, self.game_planks, self.painted, self.rig, name="t")).astype(float)
        side = made[0:24, 0:112, :3].mean()
        blade = made[32:56, 200:228, :3].mean()
        self.assertLess(blade, side * 0.75)  # the game's blade is darker than its hull, so the painted one is too

    def test_every_wood_has_a_boat_and_a_chest_boat(self):
        found = boat_planks.textures()
        self.assertEqual(len(found), 18)
        self.assertEqual(found["minecraft:entity/boat/bamboo"], ("RaftModel.createBodyModel", "minecraft:block/bamboo_planks"))
        self.assertEqual(found["minecraft:entity/chest_boat/oak"][0], "ChestBoatModel.createBodyModel")


class ChestFloorTest(unittest.TestCase):
    def setUp(self):
        game = np.full((64, 64, 4), 255, np.uint8)
        game[..., :3] = (150, 110, 60)
        game[20:32, 29:41, :3] = 10  # the floor's dark well inside a one-texel rim
        self.game = Image.fromarray(game, "RGBA")
        self.rig = rig([("/bottom", 0, (14, 19, 28, 33)), ("/bottom", 1, (28, 19, 42, 33))], (64, 64))
        painted = np.full((256, 256, 4), 255, np.uint8)
        painted[..., :3] = (190, 140, 80)
        self.painted = Image.fromarray(painted, "RGBA")

    def test_a_bright_painted_floor_is_rebuilt_dark_with_its_rim(self):
        self.assertTrue(chest_interior.needs_floor(self.game, self.painted, self.rig))
        made = np.asarray(chest_interior.floor(self.game, self.painted, self.rig)).astype(float)
        self.assertLess(made[21 * 4:31 * 4, 30 * 4:40 * 4, :3].mean(), 30)  # the well
        self.assertGreater(made[19 * 4:20 * 4, 28 * 4:42 * 4, :3].mean(), 120)  # the rim keeps the painted wood
        self.assertTrue((made[0:19 * 4] == np.asarray(self.painted)[0:19 * 4]).all())  # nothing else changes

    def test_a_floor_painted_dark_is_left_alone(self):
        dark = np.asarray(chest_interior.floor(self.game, self.painted, self.rig))
        self.assertFalse(chest_interior.needs_floor(self.game, Image.fromarray(dark, "RGBA"), self.rig))

    def test_double_chests_use_their_own_halves(self):
        self.assertEqual(chest_interior.rig_name("minecraft:entity/chest/normal_left"),
                         "ChestRenderer.createDoubleBodyLeftLayer")
        self.assertEqual(chest_interior.rig_name("lootr:chest"), "ChestRenderer.createSingleBodyLayer")


if __name__ == "__main__":
    unittest.main()
