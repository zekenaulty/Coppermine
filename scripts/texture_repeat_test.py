"""Lossless repeat, band and filter checks for the offline archive comparison."""
from base64 import b64decode
from io import BytesIO
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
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


CHROME = os.getenv("CHROME_BIN") or shutil.which("chromium") or shutil.which("google-chrome") or shutil.which("chrome")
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

    @unittest.skipUnless(CHROME, "Set CHROME_BIN for native zoom checks")
    def test_centered_joins_and_fields_toggle_native_size(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            image = Image.new("RGB", (512, 512), "navy")
            metrics = review.signals(np.asarray(image), mirror_u=True)
            panel = review.panel("Proof", image, metrics, 1, offsets=True)
            page = root / "proof.html"
            page.write_text(review._PAGE + panel + """
<script>window.addEventListener('load',()=>{
 document.querySelectorAll('details').forEach(d=>d.open=true);
 const widths=Array.from(document.querySelectorAll('.art img,.offsets img'),img=>{
  const start=img.clientWidth;
  img.click();
  const width=img.clientWidth;
  img.click();
  return start===img.clientWidth && width!==start ? width : -1;
 });
 document.body.dataset.widths=widths.join(',');
})</script>""", encoding="utf-8")
            result = subprocess.run([
                CHROME, "--headless", "--disable-background-networking", "--disable-component-update",
                "--host-resolver-rules=MAP * ~NOTFOUND", "--no-first-run", "--disable-gpu",
                f"--user-data-dir={root / 'profile'}", "--dump-dom", page.as_uri(),
            ], capture_output=True, check=True, timeout=30)
            widths = re.search(rb'data-widths="([^"]+)"', result.stdout)
            self.assertIsNotNone(widths, result.stderr)
            self.assertEqual(widths[1], b"512,1536,512,512,512,512,1536")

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

    def test_offsets_relocate_the_seam_without_altering_pixels(self):
        x = np.arange(32*32*3, dtype=np.uint16).reshape((32, 32, 3)).astype(np.uint8)
        src = Image.fromarray(x)
        for axis, shift in (("x", (0, 16)), ("y", (16, 0)), ("xy", (16, 16))):
            centered = review.shifted(src, axis)
            np.testing.assert_array_equal(np.asarray(centered), np.roll(x, shift, axis=(0, 1)))
            self.assertEqual(review.shifted(centered, axis).tobytes(), src.tobytes())
        with self.assertRaises(ValueError):
            review.shifted(src, "z")

    def test_mirror_reverses_u_only_and_exposes_a_kink_with_zero_edge_error(self):
        y, x = np.indices((32, 32))
        field = np.stack((x*5, x*4+y, y), axis=-1).astype(np.uint8)
        pixels = np.asarray(review.repeat(Image.fromarray(field), mirror_u=True))
        np.testing.assert_array_equal(field, pixels[32:64, 32:64])
        for tile in (pixels[32:64, :32], pixels[:32, 32:64]):
            np.testing.assert_array_equal(field[:, ::-1], tile)
        stats = review.signals(field, mirror_u=True)
        mirror = stats["x"]["normal_to_mirror"]
        self.assertEqual(mirror["edge"], 0)
        self.assertGreater(mirror["bend"], 0)
        self.assertGreater(stats["y"]["normal_to_mirror"]["tangent"], 0)
        self.assertEqual(stats["x"]["interior_bend"], 0)

    def test_quiet_edges_and_repeated_features(self):
        for n in review.CORE:
            with self.subTest(tier=n):
                y, x = np.indices((n, n))
                grain = np.repeat((((x % (n//4))*7 + y*3) % 193)[:, :, None], 3, axis=2)
                self.assertEqual(review.signals(grain)["x"]["motif"], dict(lag=n//4, correlation=1.))
                grain[:, :2] = grain[:, -2:] = 50
                quiet = review.signals(grain)["x"]
                self.assertEqual((quiet["first"], quiet["last"], quiet["edge_rms"]), (0, 0, 0))
                self.assertGreater(quiet["interior"], 0)
                grain[0, 0] = 150
                self.assertGreater(review.signals(grain)["diagonal_corners"], 0)
                incident = review.signals(grain)["x"]["translated"]
                self.assertGreater(incident["corners"], incident["edge"])
                self.assertGreater(incident["tangent"], 0)
                self.assertIsNone(review.signals(grain*0)["x"]["motif"])

    def test_high_resolution_fallback_is_explicit_and_unlike_sizes_are_not_subtracted(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            a, b = root / "a", root / "b"
            for path, side in ((a, 64), (b, 256)):
                path.mkdir()
                pack = path / review.PRIMARY.replace("64x", "256x")
                with ZipFile(pack, "w") as archive:
                    archive.writestr(review.entry(NAME), png(Image.new("RGB", (side, side), "navy")))
                with self.assertRaisesRegex(ValueError, "manifest"):
                    review.read_tier(path, [NAME], 256)
                tier = dict(sha256=review.digest(pack.read_bytes()), sizes={review.entry(NAME): side})
                (path / "coverage.json").write_text(json.dumps(dict(tiers={"256": tier})))
            result = review.compare([NAME], root / "report", before=a, after=b, tiers=[256], mirror_u=[NAME])
            row = result["sprites"][NAME]["256"]
            self.assertEqual((row["before"]["pixels"], row["after"]["pixels"]), (64, 256))
            self.assertNotIn("difference", row)
            self.assertIn("mirror_to_normal", row["after"]["y"])
            with self.assertRaisesRegex(ValueError, "mirrored names"):
                review.compare([NAME], root / "invalid", before=a, mirror_u=["minecraft:stone"])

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
