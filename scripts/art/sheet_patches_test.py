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


if __name__ == "__main__":
    unittest.main()
