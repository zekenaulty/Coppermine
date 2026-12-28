"""Match natural turns to the constant floor in the four original 64× client views."""
from pathlib import Path
import unittest

import numpy as np
from PIL import Image


def floor(material, trial):
    path = Path(__file__).with_name("floors") / f"{material}-{trial}.png"
    with Image.open(path) as view:
        if view.size != (1024, 1024):
            raise ValueError(f"Unexpected camera size in {path.name}")
        rgb = np.asarray(view.convert("RGB"), dtype=np.float64)
    # North to south, west to east, then the rows and columns of a single top face.
    return rgb.reshape(16, 64, 16, 64, 3).transpose(0, 2, 1, 3, 4)


def bands(tiles):
    """Delta in screen luma at each north-south seam. Pass transposed tiles for west-east."""
    lines = tiles.mean(axis=3) @ np.array([.2126, .7152, .0722])
    before = lines[:-1, :, -1] - lines[:-1, :, -6:-2].mean(axis=2)
    after = lines[1:, :, 0] - lines[1:, :, 2:6].mean(axis=2)
    return (before + after) / 2


class Floor(unittest.TestCase):
    def test_visible_turns_and_bands(self):
        layout = None
        for name, ns, we, pair, hits, delta in [
            ("blue_concrete_powder", -13.48, -1.40, (180, 0), 19, -25.32),
            ("sand", 3.44, -.42, (270, 90), 18, .01),
        ]:
            with self.subTest(name=name):
                fixed = floor(name, "locked")
                face = fixed[0, 0]
                self.assertTrue(np.all(fixed == face))
                natural = floor(name, "staged")
                matches = np.stack([
                    (natural == np.rot90(face, -i)).all(axis=(2, 3, 4)) for i in range(4)
                ])
                self.assertTrue((matches.sum(axis=0) == 1).all())
                turns = matches.argmax(axis=0) * 90
                if layout is not None:
                    np.testing.assert_array_equal(turns, layout)
                layout = turns
                np.testing.assert_array_equal(np.unique(turns, return_counts=True)[1], [55, 66, 67, 68])
                selected = (turns[:-1] == pair[0]) & (turns[1:] == pair[1])
                self.assertEqual(selected.sum(), hits)
                self.assertTrue((bands(natural)[selected].round(2) == delta).all())
                self.assertTrue((bands(fixed).round(2) == ns).all())
                self.assertTrue((bands(fixed.transpose(1, 0, 3, 2, 4)).round(2) == we).all())
