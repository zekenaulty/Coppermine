"""Tests for art.boat_planks, art.chest_interior and art.material_entities: PYTHONPATH=. python -m unittest art.boat_planks_test"""
import unittest

import numpy as np
from PIL import Image

from art import boat_planks, chest_interior, material_entities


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
        # the boards turn to run down the handle: no seam crosses it, and none runs down its length
        self.assertGreater(handle.mean(axis=1).min(), handle.mean() * 0.8)
        self.assertGreater(handle.mean(axis=0).min(), handle.mean() * 0.8)
        side = made[0:6 * 4, 0:28 * 4, :3].mean(axis=-1)
        self.assertLess(side.mean(axis=1).min(), side.mean() * 0.6)  # a wide face's seams run along it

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


class ChestLatchTest(unittest.TestCase):
    def test_a_black_latch_half_takes_the_other_halfs_metal(self):
        cells = [("/lock", 2, (0, 1, 1, 5)), ("/lock", 3, (1, 1, 2, 5)), ("/lock", 5, (3, 1, 4, 5))]
        rigs = {chest_interior.RIGS["left"]: rig(cells, (64, 64)), chest_interior.RIGS["right"]: rig(cells, (64, 64))}
        game = np.full((64, 64, 4), (150, 110, 60, 255), np.uint8)
        game[1:5, 0:4, :3] = 160  # a grey latch
        wood = np.full((256, 256, 4), (150, 110, 60, 255), np.uint8)
        left, right = wood.copy(), wood.copy()
        left[4:20, 0:16, :3] = (150, 165, 180)  # the left half's latch: blue-grey metal
        right[4:20, 0:16, :3] = 5  # the right half's: near black

        class Sources:
            index = ["assets/minecraft/textures/entity/chest/normal_left.png",
                     "assets/minecraft/textures/entity/chest/normal_right.png"]

            def image(self, resource):
                return Image.fromarray(game, "RGBA")
        edition = {"minecraft:entity/chest/normal_left": Image.fromarray(left, "RGBA"),
                   "minecraft:entity/chest/normal_right": Image.fromarray(right, "RGBA")}.get
        made = chest_interior.latches(Sources(), edition, rigs)
        self.assertEqual(sorted(made), ["minecraft:entity/chest/normal_right"])
        latch = np.asarray(made["minecraft:entity/chest/normal_right"]).astype(int)[4:20][:, [*range(8), *range(12, 16)], :3]
        self.assertGreater(latch[..., 2].mean(), latch[..., 0].mean() + 10)  # the left's blue-grey hue
        self.assertGreater(latch.mean(), 120)  # at the game's brightness, not black (the cells the rig draws)
        self.assertTrue((np.asarray(made["minecraft:entity/chest/normal_right"])[40:] == right[40:]).all())


class MaterialEntitiesTest(unittest.TestCase):
    def setUp(self):
        game = np.zeros((64, 64, 4), np.uint8)
        game[0:24, 0:14] = (150, 150, 150, 255)  # an iron rim around the front face
        game[2:22, 2:12] = (106, 82, 45, 255)  # wood
        game[5, 3] = (150, 150, 150, 255)  # a stud
        game[0:24, 20:34] = (150, 150, 150, 255)
        game[2:22, 22:32] = (235, 235, 235, 255)  # canvas
        game[30:34, 0:4] = (20, 20, 20, 255)  # dark
        self.game = Image.fromarray(game, "RGBA")
        self.rig = rig([("/plate", 0, (1, 1, 13, 23)), ("/canvas", 0, (21, 1, 33, 23)), ("/handle", 0, (0, 30, 4, 34))],
                       (64, 64))
        wood, iron = planks(64), planks(64, (), (200, 200, 205))
        self.materials = {"w": (wood, np.array([115.0, 85, 49])), "i": (iron, np.array([220.0, 220, 220])),
                          "d": (iron, np.array([220.0, 220, 220])), "c": (planks(64, (), (192, 175, 121)),
                                                                          np.array([192.0, 175, 121]))}

    def test_texels_sort_into_their_materials(self):
        labels = material_entities.classify(np.asarray(self.game))
        self.assertEqual(labels[1, 1], "i")
        self.assertEqual(labels[10, 6], "w")
        self.assertEqual(labels[5, 3], "i")
        self.assertEqual(labels[10, 26], "c")
        self.assertEqual(labels[31, 1], "d")
        self.assertEqual(labels[40, 40], ".")

    def test_each_material_fills_its_own_texels_at_the_games_brightness(self):
        made = np.asarray(material_entities.compose(self.game, self.rig, self.materials, name="t")).astype(float)
        stud = made[5 * 4:6 * 4, 3 * 4:4 * 4, :3]
        wood = made[8 * 4:20 * 4, 4 * 4:10 * 4, :3]
        self.assertLess(np.ptp(stud.mean(axis=-1)), 40)  # the stud is iron, not wood
        self.assertGreater(stud[..., 2].mean(), wood[..., 2].mean() + 40)  # grey iron against brown wood
        self.assertLess(made[30 * 4:34 * 4, 0:16, :3].mean(), 40)  # the dark handle stays dark
        canvas = made[2 * 4:22 * 4, 22 * 4:32 * 4, :3]
        self.assertLessEqual(canvas.mean(), material_entities.CANVAS + 1)  # under white, so the grain survives
        self.assertGreater(canvas.mean(), 180)

    def test_relief_keeps_the_games_light_in_the_paintings_tone_and_grain(self):
        game = np.zeros((32, 64, 4), np.uint8)
        game[0:10, 0:20] = (120, 120, 120, 255)
        game[2:8, 4:8] = (70, 70, 70, 255)  # a rib, darker
        rig = {"size": (64, 32), "assumed": False, "faces": [("/side", 0, "north", (0, 0, 20, 10))]}
        iron = planks(64, (7, 23, 39, 55), (200, 200, 230))  # its seams are the grain
        made = np.asarray(material_entities.relief(Image.fromarray(game, "RGBA"), rig, iron,
                                                   np.array([220.0, 220, 220]), name="t")).astype(float)
        rib, plate = made[2 * 4:8 * 4, 4 * 4:8 * 4, :3], made[2 * 4:8 * 4, 12 * 4:18 * 4, :3]
        self.assertLess(rib.mean(), plate.mean() - 30)  # the rib is still drawn in light
        self.assertGreater(plate[..., 2].mean(), plate[..., 0].mean() + 5)  # the painting's cooler tone
        self.assertGreater(plate.mean(axis=-1).std(), 5)  # and its grain
        self.assertEqual(made[20:, 100:, 3].max(), 0)  # clear stays clear

    def test_armour_grain_is_bounded_and_faces_past_the_layer_are_skipped(self):
        game = np.zeros((32, 64, 4), np.uint8)
        game[0:16, 0:32] = (120, 120, 120, 255)
        rig = {"size": (64, 64), "assumed": True,
               "faces": [("/body", 0, "north", (0, 0, 32, 16)), ("/left_leg", 0, "north", (16, 48, 20, 60))]}
        cracked = planks(64, (7, 23, 39, 55), (200, 200, 230))  # deep seams, far past the bounds
        made = np.asarray(material_entities.relief(Image.fromarray(game, "RGBA"), rig, cracked,
                                                   np.array([220.0, 220, 220]), name="t",
                                                   clip=material_entities.ARMOUR_GRAIN)).astype(float)
        self.assertEqual(made.shape[:2], (128, 256))  # the 64 x 64 rig's leg face, past the layer, is skipped
        tone = cracked[..., :3].reshape(-1, 3).mean(axis=0) / 220  # the painting's mean over the game's
        low, high = material_entities.ARMOUR_GRAIN
        light = made[:64, :128, :3] / (120 * tone)
        self.assertGreaterEqual(light.min(), low - 0.02)
        self.assertLessEqual(light.max(), high + 0.02)
        self.assertEqual(material_entities.RELIEF["minecraft:models/armor/gold_layer_2"][1], "minecraft:block/gold_block")
        self.assertNotIn("minecraft:entity/minecart", material_entities.RELIEF_CLIP)  # the minecart keeps its grain

    def test_grain_only_keeps_the_games_colours_and_texels_off_the_faces(self):
        game = np.zeros((32, 64, 4), np.uint8)
        game[0:10, 0:20] = (150, 150, 150, 255)  # leather's grey, which the game dyes
        game[2:6, 4:8] = (40, 120, 200, 255)  # a blue visor beside it
        game[20:24, 40:44] = (90, 60, 30, 255)  # a texel block on no face of the rig
        rig = {"size": (64, 32), "assumed": False, "faces": [("/side", 0, "north", (0, 0, 20, 10))]}
        brown = planks(64, (7, 23, 39, 55), (150, 90, 50))  # a strongly coloured painting
        made = np.asarray(material_entities.relief(Image.fromarray(game, "RGBA"), rig, brown, None, name="t",
                                                   clip=material_entities.ARMOUR_GRAIN, keep_colour=True)).astype(float)
        plate, visor = made[7 * 4:10 * 4, 10 * 4:20 * 4, :3], made[2 * 4:6 * 4, 4 * 4:8 * 4, :3]
        self.assertLess(np.ptp(plate.mean(axis=(0, 1))), 2)  # still grey: the painting's brown is not taken
        self.assertGreater(plate.mean(axis=-1).std(), 2)  # but its grain is
        self.assertGreater(visor[..., 2].mean(), visor[..., 0].mean() + 100)  # the visor stays blue
        low, high = material_entities.ARMOUR_GRAIN
        self.assertGreaterEqual(plate.min() / 150, low - 0.02)
        self.assertLessEqual(plate.max() / 150, high + 0.02)
        np.testing.assert_array_equal(made[20 * 4:24 * 4, 40 * 4:44 * 4], np.kron(game[20:24, 40:44], np.ones((4, 4, 1))))
        self.assertEqual(material_entities.GRAIN["minecraft:models/armor/leather_layer_2"][1],
                         "copper_canvas:material/leather")


if __name__ == "__main__":
    unittest.main()
