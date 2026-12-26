"""Tests for art/sheet_patches.py."""
import hashlib
import unittest

import numpy as np
from PIL import Image

from art import sheet_patches as sheets


class SheetPatchesTest(unittest.TestCase):
    def test_rebuilds_only_the_misread_paintings(self):
        original = dict(sheets.SHEETS)
        try:
            sheets.SHEETS.clear()
            sheets.SHEETS.update({"a:block/x": hashlib.sha256(b"x").hexdigest()[:16],
                                  "a:block/y": hashlib.sha256(b"y").hexdigest()[:16]})
            masters = {"a:block/x": b"x", "a:block/y": b"repainted"}
            self.assertEqual(sheets.rebuild(masters.get), {"a:block/x"})
        finally:
            sheets.SHEETS.clear()
            sheets.SHEETS.update(original)

    def test_cells_from_face_uvs_largest_first(self):
        uses = [("part", "up", [0, 0, 4, 4]), ("part", "down", [0, 0, 4, 4]), ("part", "north", [4, 0, 12, 8]),
                ("part", "east", [8, 8, 8, 12])]  # the last is a line: no texels
        self.assertEqual(sheets.cells(uses, 16), [(4, 0, 12, 8), (0, 0, 4, 4)])
        self.assertEqual(sheets.cells(uses, 32), [(8, 0, 24, 16), (0, 0, 8, 8)])

    def test_best_patch_finds_the_matching_brushwork(self):
        k = 4
        paint = np.zeros((64, 64, 4))
        paint[..., 3] = 255
        paint[..., :3] = (200, 30, 30)  # a red painting with one green square at (40, 20) in pixels
        paint[40:48, 20:28, :3] = (30, 200, 30)
        cell = np.zeros((2, 2, 4))
        cell[..., :3], cell[..., 3] = (30, 200, 30), 255
        score, y, x = sheets.best_patch(paint, cell, k)
        self.assertEqual((y, x), (40, 20))
        self.assertLess(score, 1)

    def test_halves_keep_a_patch_from_straddling_two_materials(self):
        paint = np.zeros((32, 32, 4))
        paint[..., 3] = 255
        paint[..., :3] = (150, 110, 60)  # wood, with a strip of blue-grey metal 13 pixels wide
        paint[:, 3:16, :3] = (150, 165, 180)
        cell = np.zeros((4, 1, 4))
        cell[..., :3], cell[..., 3] = 160, 255  # a grey latch column, one texel wide
        _, _, x = sheets.best_patch(paint, cell, 4)
        self.assertIn(x, (2, 13))  # by the texel alone: three pixels of metal and one of wood average nearer grey
        _, _, x = sheets.best_patch(paint, cell, 4, halves=True)
        self.assertTrue(3 <= x <= 12)  # with halves: all metal

    def test_mend_fills_each_cell_cut_and_coloured_as_the_game(self):
        game = np.zeros((16, 16, 4), np.uint8)
        game[0:4, 0:4] = (240, 230, 200, 255)  # a pale shell cell
        game[0, 0, 3] = 0  # with a clear corner
        game[8:12, 4:8] = (40, 120, 40, 255)  # a green cell
        paint = np.zeros((64, 64, 4), np.uint8)
        paint[..., 3] = 255
        paint[:32] = (60, 140, 60, 255)  # within MATCH of the green cell
        paint[32:] = (230, 220, 190, 255)
        mended = np.asarray(sheets.mend(Image.fromarray(paint, "RGBA"), game, [(0, 0, 4, 4), (4, 8, 8, 12)]))
        shell = mended[0:16, 0:16].astype(int)
        self.assertTrue((shell[0:4, 0:4, 3] == 0).all())  # the game's clear corner
        self.assertLess(np.abs(shell[4:, 4:, :3].mean(axis=(0, 1)) - (240, 230, 200)).max(), 3)
        green = mended[32:48, 16:32].astype(int)
        self.assertLess(np.abs(green[..., :3].mean(axis=(0, 1)) - (40, 120, 40)).max(), 3)
        self.assertTrue((mended[16:32, 32:64] == paint[16:32, 32:64]).all())  # unsampled texels keep the painting

    def test_candles_take_their_unlit_paintings_wick_no_brighter_than_the_games(self):
        class Game:
            def has(self, resource):
                return resource in ("minecraft:block/red_candle", "minecraft:block/red_candle_lit")

            def image(self, resource):
                image = Image.new("RGBA", (16, 16), (200, 40, 40, 255))
                image.putpixel((0, 5), (30, 30, 30, 255))  # the game's dark wick
                return image
        unlit = Image.new("RGBA", (64, 64), (200, 40, 40, 255))
        unlit.paste((40, 30, 20, 255), (0, 20, 4, 24))  # a dark painted wick
        lit = Image.new("RGBA", (64, 64), (230, 60, 60, 255))
        lit.paste((220, 200, 150, 255), (0, 20, 4, 24))  # a flame painted on the wick
        paintings = {"minecraft:block/red_candle": unlit, "minecraft:block/red_candle_lit": lit}
        made = sheets.wicks(Game(), paintings.get)
        self.assertEqual(sorted(made), ["minecraft:block/red_candle", "minecraft:block/red_candle_lit"])
        out = np.asarray(made["minecraft:block/red_candle_lit"])
        self.assertEqual(out[20:24, 0:4, :3].tolist(), [[[40, 30, 20]] * 4] * 4)  # dark enough: kept as painted
        self.assertEqual(out[30, 30, :3].tolist(), [230, 60, 60])  # the rest is the lit painting
        self.assertEqual(np.asarray(lit)[21, 1, :3].tolist(), [220, 200, 150])  # the edition's image is not changed
        unlit.paste((150, 150, 150, 255), (0, 20, 4, 24))  # a pale painted wick
        out = np.asarray(sheets.wicks(Game(), paintings.get)["minecraft:block/red_candle"]).astype(float)
        self.assertLessEqual(out[20:24, 0:4, :3].mean(), 30 + sheets.WICK_LIFT + 1)
    def test_game_cells_keep_the_games_texels_and_the_rest_its_painting(self):
        class Game:
            def has(self, resource):
                return resource == "create:block/pipes_connected"

            def image(self, resource):
                image = Image.new("RGBA", (32, 32), (200, 120, 80, 255))
                image.paste((0, 0, 0, 255), (24, 16, 32, 24))
                image.putpixel((31, 23), (90, 120, 255, 255))  # a marker texel
                return image
        painting = Image.new("RGBA", (128, 128), (190, 110, 70, 255))
        made = sheets.fixed_cells(Game(), {"create:block/pipes_connected": painting}.get)
        out = np.asarray(made["create:block/pipes_connected"])
        self.assertEqual(out[64:88, 96:120, :3].max(), 0)  # the hole is black
        self.assertEqual(out[92:96, 124:128, :3].tolist(), [[[90, 120, 255]] * 4] * 4)
        self.assertEqual(out[10, 10, :3].tolist(), [190, 110, 70])


if __name__ == "__main__":
    unittest.main()
