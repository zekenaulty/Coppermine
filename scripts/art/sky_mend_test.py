import unittest

import numpy as np
from PIL import Image

from art import sky_mend


class SkyMendTest(unittest.TestCase):
    def test_painting_stays_on_the_bodies_and_the_game_glow_elsewhere(self):
        game = np.zeros((8, 16, 4), np.uint8)
        game[..., 3] = 255
        game[..., 2] = 30  # the faint blue glow
        game[3:5, 3:5] = (200, 200, 210, 255)  # a moon
        painted = np.full((64, 128, 4), 255, np.uint8)  # bright haze everywhere
        made = np.asarray(sky_mend.mend(Image.fromarray(painted), Image.fromarray(game))).astype(int)
        self.assertGreater(made[28:36, 28:36, :3].min(), 240)  # the painted moon is kept
        self.assertEqual(made[2:6, 100:120, 0].max(), 0)  # far off, the game's glow, not the haze
        self.assertEqual(made[2:6, 100:120, 2].min(), 30)


if __name__ == "__main__":
    unittest.main()
