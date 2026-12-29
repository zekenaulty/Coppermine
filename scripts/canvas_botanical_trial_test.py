"""Safety checks for the optional #504 botanical replay."""
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

try:
    import numpy as np
    import PIL
except ImportError:
    raise unittest.SkipTest("Botanical replay requires Pillow and NumPy") from None

from canvas_botanical_trial import grass, joins, replay


class BotanicalTrial(unittest.TestCase):
    def test_endpoints_cannot_hide_a_break_or_borrow_another_stalk(self):
        source = np.zeros((16, 16), dtype=bool)
        source[:, 1::4] = True
        self.assertEqual(joins(source)["connected"], [True] * 4)
        source[0, 1] = False
        source[9, 9] = False
        source[8, 5:10] = source[10, 5:10] = True
        self.assertEqual(joins(source), dict(overlap=[0, 1, 1, 1], connected=[False, True, False, True]))
        source[-1, 9] = False
        with self.assertRaisesRegex(ValueError, "four cane roots"):
            joins(source)

    def test_cap_tints_only_the_identified_paint(self):
        base = np.full((16, 16, 4), (110, 55, 20, 255), dtype=np.uint8)
        base[:4] = (130, 145, 60, 255)
        original = np.zeros_like(base)
        original[:3] = (20, 20, 20, 255)
        cap, stats = grass(base, original)
        self.assertEqual(stats["uncovered_before"], 16)
        self.assertEqual(stats["over_soil_before"], 0)
        self.assertTrue(np.all(cap[:4, :, 3] == 255))
        self.assertTrue(np.all(cap[:, :, 0] == cap[:, :, 1]))
        self.assertTrue(np.all(cap[:, :, 0] == cap[:, :, 2]))
        self.assertFalse(cap[4:].any())
        base[8, 3] = base[0, 0]
        with self.assertRaisesRegex(ValueError, "coverage"):
            grass(base, original)

    def test_wrong_source_has_no_output(self):
        with TemporaryDirectory() as d:
            path = Path(d)
            wrong = path / "wrong.png"
            wrong.write_bytes(b"placeholder")
            with self.assertRaisesRegex(ValueError, "Snapshot 5"):
                replay(path, wrong, path / "trial")
            self.assertFalse((path / "trial").exists())
