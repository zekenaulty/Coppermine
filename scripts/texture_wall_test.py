"""Regression cases for phase, measured sheet boundaries and replay."""
from io import BytesIO
import json
from pathlib import Path
import tempfile
import unittest

try:
    import numpy
    from PIL import Image
except ImportError:
    raise unittest.SkipTest("Install Pillow and NumPy for offline texture checks") from None

from art.texture_sheets import Tile, cell_boxes, png, split
from texture_tiers import checked_cells
import texture_wall as wall


class WallTests(unittest.TestCase):
    def test_per_row_drift_needs_explicit_bounds(self):
        # The original grid replays exactly, including any bleed from bad boundaries.
        tiles = [Tile(str(i), None, None, "sample") for i in range(4)]
        for drift in (0, 1, 2, 3, 4, 8):
            x = 512 + drift
            sheet = Image.new("RGB", (1024, 1024), (32,)*3)
            sheet.paste((208,)*3, (x, 0, 1024, 512))
            sheet.paste((96,)*3, (0, 512, 512, 1024))
            sheet.paste((144,)*3, (512, 512, 1024, 1024))
            cuts = {"boxes": [[0, 0, x, 512], [x, 0, 1024, 512],
                              [0, 512, 512, 1024], [512, 512, 1024, 1024]]}
            for bounds in (None, cuts):
                raw = png(sheet)
                images = {t.name: Image.open(BytesIO(data)).convert("RGBA")
                          for t, data in split(raw, tiles, cuts=bounds)}
                masters, evidence = {}, {}
                checked_cells(raw, (2, 2), list(images), images, masters, evidence, bounds)
                self.assertEqual(len(masters), 4)
                self.assertEqual(evidence["1"]["box"][0], x if bounds else 512)
                lo, hi = images["1"].getchannel("R").getextrema()
                self.assertEqual(hi == lo == 208, bool(bounds or not drift))

    def test_bad_cuts(self):
        for cuts in ({"boxes": [[0, 0, 130, 128], [126, 0, 256, 128]]},
                     {"boxes": [[128, 0, 256, 128], [0, 0, 128, 128]]},
                     {"x": [1], "y": []}, {"x": [128], "y": [], "inset": -1},
                     {"x": [128], "y": [], "inset": 36}, {"x": [128.5], "y": []}, {}):
            with self.assertRaises(ValueError):
                cell_boxes((256, 128), (2, 1), cuts)

    def test_registered_edit_keeps_neighbors_and_source(self):
        with tempfile.TemporaryDirectory() as tmp:
            base = Path(tmp)
            source, plan, edited = base/"source.png", base/"plan.json", base/"edit.png"
            out = base/"review"
            sheet = Image.new("RGB", (514, 514), "navy")
            sheet.paste("gold", (0, 0, 257, 257))
            sheet.putpixel((0, 0), (0, 255, 0))
            source.write_bytes(png(sheet))
            plan.write_text(json.dumps(dict(textures=["a", "b", "c", "d"])))
            wall.prepare(source, plan, ["a"], out)
            with Image.open(out/"guide.png") as guide:
                self.assertEqual(guide.getpixel((128, 128)), (0, 255, 0))
            edited.write_bytes(png(Image.new("RGB", (512, 512), "red")))
            for _ in range(2):
                wall.review(source, plan, ["a"], out, "join", edited)
            self.assertEqual(source.read_bytes(), png(sheet))
            with Image.open(out/"candidate.png") as art:
                self.assertEqual(art.getpixel((0, 0)), (255, 0, 0))
                self.assertEqual(art.getpixel((129, 129)), (255, 215, 0))
                for box in cell_boxes(sheet.size, (2, 2))[1:]:
                    self.assertEqual(art.crop(box).tobytes(), sheet.crop(box).tobytes())
            edited.write_bytes(png(Image.new("RGB", (512, 512), "orange")))
            with self.assertRaisesRegex(ValueError, "Keeping existing"):
                wall.review(source, plan, ["a"], out, "join", edited)

    def test_grain_pass_repairs_only_center_of_stacked_join(self):
        src = Image.new("RGB", (257, 257), "red")
        src.putpixel((145, 150), (10, 122, 10))
        guide = wall.wrap(src, vertical=True)
        self.assertEqual(guide.getpixel((145, 21)), (10, 122, 10))
        result = wall.interior(src, Image.new("RGB", src.size, "blue"), grain=True)
        self.assertEqual(result.getpixel((128, 0)), (0, 0, 255))
        self.assertEqual(result.getpixel((128, 256)), (0, 0, 255))
        for box in ((0, 0, 56, 257), (201, 0, 257, 257), (0, 65, 257, 192)):
            self.assertEqual(result.crop(box).tobytes(), src.crop(box).tobytes())

    def test_no_transparent_or_tiny_replacements(self):
        with tempfile.TemporaryDirectory() as tmp:
            base = Path(tmp)
            source, plan = base/"sheet.png", base/"plan.json"
            plan.write_text(json.dumps(dict(textures=["a"])))
            source.write_bytes(png(Image.new("RGBA", (128, 128))))
            with self.assertRaisesRegex(ValueError, "static opaque"):
                wall.prepare(source, plan, ["a"], base)
            source.write_bytes(png(Image.new("RGB", (128, 128))))
            with self.assertRaisesRegex(ValueError, "native pixels"):
                wall.review(source, plan, ["a"], base, "replace", source)
