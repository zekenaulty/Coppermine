"""Synthetic controls for the still-tile profile. No asset library needed."""
from io import BytesIO
import unittest

import numpy as np
from PIL import Image

from . import seam_profile, tiling


def fixture(value, size=64):
    tile = np.full((size, size), 128, dtype=np.uint8)
    tile[:, [0, -1]] = value
    return Image.fromarray(tile)


class SeamProfileTest(unittest.TestCase):
    def test_matched_edges_and_inverse(self):
        for value in (28, 228):
            for size in (16, 32, 64, 128):
                with self.subTest(value=value, size=size):
                    im = fixture(value, size)
                    baseline = tiling.seam_report(im)["axes"]["x"]
                    self.assertEqual(baseline["seam"]["seam"], 0)
                    report = seam_profile.measure(im)["axes"]
                    self.assertEqual(report["x"]["seam"], baseline["seam"])
                    self.assertEqual(report["x"]["drift"], baseline["drift"])
                    profile = report["x"]["stripe"]
                    self.assertEqual(profile["first"], 1)
                    self.assertEqual(profile["width"], 2 if size <= 64 else 4)
                    self.assertEqual(profile["support"], 1)
                    self.assertEqual(profile["contrast"], (value - 128) * 2 / profile["width"])
                    self.assertEqual(report["y"]["stripe"]["score"], 0)

    def test_interior_stripe_and_rotation(self):
        image = Image.fromarray(np.roll(np.asarray(fixture(8)), 33, axis=1))
        for axis in ("x", "y"):
            profile = seam_profile.measure(image, all_cuts=True)["axes"][axis]
            self.assertEqual(profile["stripe"]["score"], 0)
            self.assertEqual(profile["stripe_cuts"][33]["score"], 120)
            image = image.transpose(Image.Transpose.TRANSPOSE)

    def test_repair_can_move_a_line_inside_the_tile(self):
        field = np.full((64, 64), 107, dtype=np.uint8)
        field[7:9] = 177
        axis = seam_profile.measure(Image.fromarray(field))["axes"]["y"]
        self.assertEqual(axis["seam"]["seam"], 0)
        self.assertEqual(axis["stripe"]["score"], 0)
        self.assertEqual(axis["stripe_peak"], {"score": 70, "cuts": [8]})

    def test_periodic_field_with_identical_cuts(self):
        tile = np.arange(32, dtype=np.uint8) % 4 * 20
        field = np.tile(tile, (32, 1))
        for name in ("step", "stripe"):
            profile = seam_profile.measure(Image.fromarray(field), all_cuts=True)["axes"]["x"]
            values = [d["score"] for d in profile[name + "_cuts"]]
            self.assertEqual(values[:4] * 8, values)
            self.assertGreaterEqual(profile[name]["last"] - profile[name]["first"], 7)

    def test_true_flat_has_no_preferred_cut(self):
        for axis in seam_profile.measure(fixture(128))["axes"].values():
            for name in ("step", "stripe"):
                self.assertEqual(axis[name + "_peak"]["cuts"], [])
                row = axis[name]
                self.assertEqual((row["score"], row["support"]), (0, 0))
                self.assertEqual((row["first"], row["last"], row["percentile"]), (1, 64, 50))

    def test_equal_strength_at_different_support(self):
        field = np.zeros((64, 64, 3), dtype=np.uint8)
        # Same strength because 243 * 56**2 == 192 * 63**2.
        field[:56, [-1, 0], 0] = 243
        field[:63, [31, 32], 0] = 192
        axis = seam_profile.measure(Image.fromarray(field))["axes"]["x"]
        self.assertEqual(axis["stripe_peak"]["cuts"], [0, 32])
        self.assertEqual((axis["stripe"]["first"], axis["stripe"]["last"]), (1, 2))

    def test_single_edge_is_a_step_and_not_a_stripe(self):
        field = np.full((64, 64), 96, dtype=np.uint8)
        field[:, 32:] = 204
        axis = seam_profile.measure(Image.fromarray(field))["axes"]["x"]
        self.assertEqual(axis["stripe"]["score"], 0)
        self.assertEqual(axis["step"]["contrast"], -108)
        self.assertEqual((axis["step"]["first"], axis["step"]["last"]), (1, 2))
        self.assertEqual(axis["step_peak"]["cuts"], [0, 32])

    def test_support_and_cancellation(self):
        field = np.array(fixture(28))
        field[32:] = 128
        row = seam_profile.measure(Image.fromarray(field))["axes"]["x"]["stripe"]
        self.assertEqual((row["contrast"], row["support"], row["score"]), (-50, .5, 25))
        field[32:, [0, -1]] = 228
        self.assertEqual(seam_profile.measure(Image.fromarray(field))["axes"]["x"]["stripe"]["score"], 0)

    def test_circular_shift_is_exact_at_every_position(self):
        array = np.random.default_rng(579).integers(0, 256, size=(53, 53, 3), dtype=np.uint8)
        prior = seam_profile.measure(Image.fromarray(array), all_cuts=True)["axes"]
        for x, y in ((1, -9), (27, 22), (0, 34)):
            shifted = np.roll(array, (y, x), axis=(0, 1))
            after = seam_profile.measure(Image.fromarray(shifted), all_cuts=True)["axes"]
            for axis, offset in (("x", x), ("y", y)):
                for key in ("step_cuts", "stripe_cuts"):
                    before = prior[axis][key]
                    self.assertEqual(before[-offset:] + before[:-offset], after[axis][key])

    def test_reject_non_tiles(self):
        frames = BytesIO()
        fixture(28).save(frames, format="PNG", save_all=True, append_images=[fixture(228)])
        with Image.open(frames) as sequence:
            for im in (sequence, Image.new("RGBA", (64, 64)), Image.new("RGB", (32, 64)), fixture(1, 15)):
                with self.assertRaises(ValueError):
                    seam_profile.measure(im)


if __name__ == "__main__":
    unittest.main()
