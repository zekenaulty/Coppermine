"""Lossless repeat, band and filter checks for the offline archive comparison."""
from base64 import b64decode
from io import BytesIO
import json
from pathlib import Path
import re
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

try:
    import numpy as np
    from PIL import Image
except ImportError:
    raise unittest.SkipTest("The texture comparison requires Pillow and NumPy") from None

import texture_repeat as review
from art.texture_sheets import png


NAME = "minecraft:oak_planks"


def fixtures(folder, color, *, animated=False):
    folder.mkdir()
    for tier in review.CORE:
        image = Image.new("RGBA", (tier, tier), color)
        with ZipFile(folder / review.PRIMARY.replace("64x", f"{tier}x"), "w") as pack:
            pack.writestr("pack.mcmeta", '{"pack":{"pack_format":34}}')
            pack.writestr(review.entry(NAME), png(image))
            if animated:
                pack.writestr(review.entry(NAME) + ".mcmeta", '{"animation":{}}')


class RepeatTests(unittest.TestCase):
    def test_flat_gallery_and_whole_field_filter(self):
        color = (211, 205, 196, 255)
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            fixtures(root / "original", color)
            out = root / "review"
            review.compare([NAME], out, before=root / "original")
            page = (out / "index.html").read_text(encoding="utf-8")
            images = re.findall('src="data:image/png;base64,([^"]+)"', page)
            self.assertEqual(len(images), 9)
            for i, encoded in enumerate(images):
                with Image.open(BytesIO(b64decode(encoded))) as image:
                    tier = review.CORE[i//3]
                    side = (tier, 3*tier, 72)[i % 3]
                    self.assertEqual(image.size, (side, side))
                    self.assertEqual(image.convert("RGBA").getcolors(), [(side*side, color)])

    def test_direction_and_lossless_boundaries(self):
        y, x = np.indices((64, 64))
        guide = np.stack((2*x, 3*y, x+y), axis=-1).astype(np.uint8)
        image = Image.fromarray(guide)
        expected = np.tile(guide, (3, 3, 1))
        np.testing.assert_array_equal(np.asarray(review.repeat(image)), expected)
        reduced = Image.fromarray(expected).resize((72, 72), Image.Resampling.BICUBIC)
        self.assertEqual(review.repeat(image, 24).tobytes(), reduced.tobytes())
        np.testing.assert_array_equal(np.asarray(image), guide)

    def test_equal_edges_can_hide_strong_bands(self):
        guide = np.full((64, 64, 3), 57., dtype=float)
        guide[:, 16:48] = 139
        result = review.signals(guide)
        self.assertEqual(result["x"]["edge_rms"], 0)
        self.assertEqual(result["x"]["band_span"], 82)
        self.assertEqual(result["y"]["band_span"], 0)
        guide[:, 0, 2] += 90
        x = review.signals(guide)["x"]
        self.assertEqual(x["worst"], 90)
        self.assertGreater(x["near_start"], 0)
        self.assertEqual(x["near_end"], 0)
        self.assertEqual(x["interior"], 0)

    def test_compare_does_not_write_packs(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            a, b, out = root / "a", root / "b", root / "out"
            fixtures(a, "black")
            fixtures(b, (12, 12, 12, 255))
            before = {p: p.read_bytes() for d in (a, b) for p in d.iterdir()}
            result = review.compare([NAME], out, before=a, after=b)
            self.assertEqual(result, json.loads((out / "report.json").read_bytes()))
            self.assertEqual(result["sprites"][NAME]["64"]["difference"]["rms"], 12)
            self.assertEqual(before, {p: p.read_bytes() for d in (a, b) for p in d.iterdir()})
            with self.assertRaisesRegex(ValueError, "outside"):
                review.compare([NAME], a / "out", before=a)
            with self.assertRaisesRegex(ValueError, "outside"):
                review.compare([NAME], b, after=b)

    def test_reject_unregistered_inputs_before_output(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            fixtures(root / "animation", "red", animated=True)
            fixtures(root / "cutout", (32, 12, 12, 128))
            for folder in ("animation", "cutout"):
                with self.assertRaises(ValueError):
                    review.compare([NAME], root / "out", after=root / folder)
            with self.assertRaises(ValueError):
                review.compare([NAME], root / "out")
            with self.assertRaises(ValueError):
                review.entry("minecraft:../entity/cow")
            self.assertFalse((root / "out").exists())


if __name__ == "__main__":
    unittest.main()
