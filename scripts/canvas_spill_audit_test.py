"""Offline, synthetic tests for the diagnostic. Do not modify the production despill path."""
import unittest

try:
    import numpy as np
    from PIL import Image
except ImportError:
    raise unittest.SkipTest("Spill tracing requires Pillow and NumPy") from None

from art import canvas_guides as guides
from canvas_spill_audit import fixture, MASKS, trace


class DespillAudit(unittest.TestCase):
    def test_axis_donors_and_synchronous_fill(self):
        source = fixture()
        before = source.tobytes()
        stats = {"none": (7, 0, 0, 0), "x": (4, 5, 0, 0), "y": (5, 0, 7, 0), "both": (4, 5, 7, 1)}
        seen = set()
        for mode, expected in stats.items():
            with self.subTest(mode=mode):
                result = trace(source, wrap=mode)
                s = result.summary()
                self.assertEqual((s["max_depth"], s["direct_x"], s["direct_y"], s["direct_both"]), expected)
                self.assertEqual(s["direct_any"], s["direct_x"] + s["direct_y"] - s["direct_both"])
                self.assertEqual((s["area"], s["untouched"], s["filled"], s["unresolved"]), (221, 185, 35, 1))
                self.assertEqual(result.depth[8, 11], -1)
                self.assertEqual(result.depth[4, 7], 0)
                self.assertEqual(result.depth[3, 6], 1)
                self.assertEqual(result.crossings[2, 1], 0)  # transferred locally, not a seam crossing
                self.assertEqual(result.finished.getpixel((11, 8)), (0, 0, 0, 255))
                seen.add(result.finished.getpixel((0, 0)))
        self.assertEqual(len(seen), 4)
        self.assertEqual(source.tobytes(), before)
        self.assertEqual(trace(source).crossings[0, 0], 3)
        self.assertEqual(trace(source, wrap="none").depth[1].tolist()[:7], list(range(7, 0, -1)))

    def test_production_bytes_include_unresolved_and_partial_alpha(self):
        rng = np.random.default_rng(504)
        for shape in ((1, 1), (1, 8), (8, 1), (9, 11)):
            rgba = rng.integers(0, 256, (*shape, 4), dtype=np.uint8)
            rgba[rng.random(shape) < .65] = (255, 0, 255, 157)
            rgba[rng.random(shape) < .05, 3] = 0
            source = Image.fromarray(rgba)
            for mask in MASKS.values():
                for rounds in (0, 1, 3, 128):
                    with self.subTest(shape=shape, mask=mask.__name__, rounds=rounds):
                        expected = guides.despill(source, rounds, mask)
                        result = trace(source, mask=mask, rounds=rounds)
                        self.assertEqual(result.finished.tobytes(), expected.tobytes())
                        np.testing.assert_array_equal(np.asarray(result.finished)[:, :, 3], rgba[:, :, 3])
        self.assertEqual(trace(fixture()).finished.tobytes(), guides.despill(fixture()).tobytes())

    def test_clean_rgb_and_hidden_colour_untouched(self):
        for source in (Image.new("RGB", (4, 5), "green"), Image.new("RGBA", (4, 5), (255, 0, 255, 0))):
            result = trace(source)
            self.assertIs(result.finished, source)
            self.assertFalse(result.depth.any())
            self.assertFalse(result.crossings.any())
            self.assertEqual(result.summary()["max_depth"], 0)

    def test_one_pass_is_not_a_cascade(self):
        r = trace(fixture(), wrap="none", rounds=1)
        self.assertEqual(r.summary()["first_fill"], {"1": 5})
        self.assertEqual(r.summary()["unresolved"], 31)
        self.assertTrue(np.all(r.depth[:5, :6] == -1))
        with self.assertRaises(ValueError):
            trace(fixture(), rounds=-1)
