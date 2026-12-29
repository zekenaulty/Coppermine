"""Offline mechanical saw trial. No assets or provider archives required."""
import unittest

try:
    import numpy as np
    import PIL
except ImportError:
    raise unittest.SkipTest("Install the Canvas requirements") from None

from art.canvas_guides import _components
from canvas_blade_trial import blade


class BladeTrialTest(unittest.TestCase):
    def test_motion_keeps_the_hub_fixed(self):
        for size in (16, 32, 64):
            frames = [blade(size, tick) for tick in range(4)]
            self.assertEqual(3, len({a[:, :, 3].tobytes() for a in frames}))
            np.testing.assert_array_equal(frames[0], frames[3])
            y, x = np.indices((size, size))
            hub = np.hypot(x + .5 - size / 2, size - y - .5) < size / 8
            for a in frames[1:]:
                np.testing.assert_array_equal(a[hub], frames[0][hub])

    def test_all_teeth_fit_both_models(self):
        for size in (16, 32, 64):
            for tick in range(3):
                pixels = blade(size, tick)
                self.assertEqual(set(np.unique(pixels[:, :, 3])), {0, 255})
                visible = pixels[:, :, 3] > 0
                self.assertFalse(pixels[~visible].any())
                self.assertEqual(_components(visible)[1], 1)
                cell = size // 16
                self.assertEqual(visible.sum(), visible[9 * cell:, cell:-cell].sum())
                self.assertGreater(visible.sum(), .22 * size ** 2)
        with self.assertRaises(ValueError):
            blade(128, 0)
