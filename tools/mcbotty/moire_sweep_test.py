"""Offline tests for the #579 moiré sweep's wall and scoring geometry. No Minecraft or bridge needed."""
import re
import sys
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
sys.path.insert(0, str(HERE / "scenarios"))
import moire_sweep  # noqa: E402

try:
    import numpy as np
except ImportError:  # the scoring needs numpy; the build commands don't
    np = None


class MoireSweepTest(unittest.TestCase):
    def test_every_fill_is_under_the_game_limit_and_inside_the_cleared_area(self):
        commands = moire_sweep.build()
        cleared = [c for c in commands if c.endswith("minecraft:air")]
        self.assertTrue(cleared)
        boxes = []
        for command in commands:
            x0, y0, z0, x1, y1, z1 = map(int, re.findall(r"-?\d+", command)[:6])
            self.assertLessEqual((abs(x1 - x0) + 1) * (abs(y1 - y0) + 1) * (abs(z1 - z0) + 1), 32768, command)
            boxes.append((x0, z0, x1, z1))
        cx0 = min(b[0] for b in boxes[:len(cleared) * 2])
        cx1 = max(b[2] for b in boxes[:len(cleared) * 2])
        cz0 = min(b[1] for b in boxes[:len(cleared) * 2])
        cz1 = max(b[3] for b in boxes[:len(cleared) * 2])
        for x0, z0, x1, z1 in boxes:
            self.assertTrue(cx0 <= x0 <= x1 <= cx1 and cz0 <= z0 <= z1 <= cz1)
        self.assertGreater(moire_sweep.X0, 240, "clear of the galleries' stages, which reach x 232")

    @unittest.skipIf(np is None, "numpy not installed")
    def test_square_shots_put_the_middle_at_the_centre_and_a_block_where_the_game_drew_it(self):
        shots = dict(moire_sweep.shots())
        x, y, z, yaw, pitch = shots["d32"]
        u, v, depth = moire_sweep.project(moire_sweep.MIDDLE, (x, y, z), yaw, pitch)
        self.assertAlmostEqual(u, 640, places=3)
        self.assertAlmostEqual(v, 360, places=3)
        self.assertAlmostEqual(depth, 32, places=6)
        right = moire_sweep.project((moire_sweep.MIDDLE[0] + 1, moire_sweep.MIDDLE[1], moire_sweep.MIDDLE[2]),
                                    (x, y, z), yaw, pitch)
        self.assertAlmostEqual(right[0] - u, 14.1, delta=0.2)  # measured in game at 1280 by 720
        self.assertIsNone(moire_sweep.project((x, y, z + 5), (x, y, z), yaw, pitch))  # behind the camera

    @unittest.skipIf(np is None, "numpy not installed")
    def test_erosion_keeps_only_pixels_whose_whole_square_is_set(self):
        mask = np.zeros((12, 12), np.int32)
        mask[2:10, 3:11] = 1
        kept = moire_sweep.eroded(mask, 2)
        self.assertEqual(kept.sum(), 4 * 4)
        self.assertTrue(kept[4:8, 5:9].all())
        self.assertFalse(moire_sweep.eroded(mask, 5).any())


if __name__ == "__main__":
    unittest.main()
