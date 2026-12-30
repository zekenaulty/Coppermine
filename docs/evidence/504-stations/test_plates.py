"""Offline regression tests. Supply JAR and PACKS as in README.md."""
from io import BytesIO
import json
import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

from PIL import Image
import plates


class StationBands(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.jar = Path(os.environ["JAR"])
        with ZipFile(cls.jar) as game:
            cls.original = {k: game.read(plates.path(k)) for k in plates.INPUTS}
        cls.output = plates.recover(cls.original)

    def test_row_ownership(self):
        # Independently specify start-inclusive, end-exclusive source ranges.
        ranges = {
            "table": [("table", 0, 181)],
            "tooling": [("tooling", 0, 180)],
            "grid": [("grid", 0, 180)],
            "drawer": [("table", 181, 192), ("drawer", 0, 170)],
            "coordinator": [("tooling", 180, 192), ("coordinator", 0, 170)],
            "navigation": [("grid", 180, 192), ("navigation", 0, 170)],
            "ports": [("drawer", 170, 192), ("ports", 0, 192)],
            "watch": [("coordinator", 170, 192), ("watch", 0, 192)],
        }
        self.assertEqual(set(self.output), set(ranges))
        used = set()
        for key, parts in ranges.items():
            tile = Image.open(BytesIO(self.output[key])).convert("RGBA")
            self.assertEqual(tile.getchannel("A").getextrema(), (255, 255))
            width = 214 if key in {"ports", "watch"} else 192
            self.assertEqual(tile.size, (width, width))
            x = (width - 192) // 2
            y = 0
            for src, a, b in parts:
                wanted = Image.open(BytesIO(self.original[src])).convert("RGBA")
                self.assertEqual(wanted.crop((0, a, 192, b)).tobytes(),
                                 tile.crop((x, y, x+192, y+b-a)).tobytes(), key)
                y += b-a
                for row in range(a, b):
                    self.assertNotIn((src, row), used)
                    used.add((src, row))
            if x:
                for edge, guard in ((11, range(11)), (202, range(203, 214))):
                    for i in guard:
                        self.assertEqual(tile.crop((i, 0, i+1, width)).tobytes(),
                                         tile.crop((edge, 0, edge+1, width)).tobytes())
        omitted = {(k, j) for k in ranges for j in range(192)} - used
        self.assertEqual(omitted, {("navigation", j) for j in range(170, 192)})

    def test_changed_source(self):
        with self.assertRaisesRegex(ValueError, "changed source"):
            plates.recover({**self.original, "drawer": self.original["drawer"] + b"x"})

    def test_geometry_and_alpha(self):
        for mode, size, message in [("RGBA", (192, 192), "alpha"),
                                    ("RGB", (191, 192), "dimensions")]:
            stream = BytesIO()
            Image.new(mode, size).save(stream, "PNG")
            raw = stream.getvalue()
            with patch.dict(plates.INPUTS, {"grid": (180, plates.digest(raw))}):
                with self.assertRaisesRegex(ValueError, message):
                    plates.read("grid", raw)

    def test_three_overlays(self):
        golden = json.loads(Path(__file__).with_name("verify.json").read_text())
        with TemporaryDirectory() as tmp:
            dest = Path(tmp)
            manifest = plates.build(self.jar, Path(os.environ["PACKS"]), dest)
            self.assertEqual(json.loads(json.dumps(manifest)), golden)
            for n in (16, 32, 64):
                with ZipFile(dest/f"CC-Station-{n}x.zip") as overlay:
                    self.assertEqual(set(overlay.namelist()), {"pack.mcmeta"} |
                                     {plates.path(k) for k in self.output})
                    self.assertIsNone(overlay.testzip())


if __name__ == "__main__":
    unittest.main()
