"""Run from this directory with the pipeline scripts on PYTHONPATH."""
import unittest
from pathlib import Path
from zipfile import ZipFile
import os

import repair


class RejectionTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with ZipFile(os.environ["CANVAS_CLIENT_JAR"]) as game:
            cls.provider = game.read(repair.BASE + "witch.png")
        with ZipFile(Path(os.environ["PACKS"])/"Copper-and-Canvas-16x-0033.zip") as z:
            cls.original = z.read(repair.BASE + "witch.png")

    def test_foreign_provider(self):
        with self.assertRaisesRegex(ValueError, "Provider changed"):
            repair.restore("witch", self.provider+b"?", self.original, b"", 1)

    def test_wrong_edition(self):
        with self.assertRaisesRegex(ValueError, "Layout changed"):
            repair.restore("witch", self.provider, self.original, b"", 2)

    def test_wrong_master(self):
        with self.assertRaisesRegex(ValueError, "Unexpected face sheet"):
            repair.restore("witch", self.provider, self.original, b"unknown", 1)

    def test_wrong_mask(self):
        square = repair.Image.open(repair.BytesIO(self.original)).convert("RGBA")
        square.putalpha(255)
        data = repair.BytesIO()
        square.save(data, "PNG")
        with self.assertRaisesRegex(ValueError, "Recheck the original crop"):
            repair.restore("witch", self.provider, data.getvalue(), b"", 1)


if __name__=="__main__":
    unittest.main()
