"""Check the eight independent segments, exact window and provenance."""
from io import BytesIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

try:
    from PIL import Image
    from art import optics_materials as lens
    from art.texture_sheets import digest, png
except ImportError as error:
    if error.name != "PIL":
        raise
    raise unittest.SkipTest("Spyglass checks need Pillow") from None


class LensTests(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name)
        sheet = Image.new("RGB", (1080, 1080), "#ffde90")
        aperture = [84, 79, 1000, 992]
        sheet.paste("#0000ff", aperture)
        sheet.paste("#009378", (0, 0, 84, 79))
        raw = png(sheet)
        (self.folder / "sheet.png").write_bytes(raw)
        recipe = dict(aperture=aperture, prompt="asymmetric frame", sha256=digest(raw))
        (self.folder / "selection.json").write_text(json.dumps(recipe))

    def test_reject_reuse_on_another_overlay_or_outside_master(self):
        self.assertEqual(lens.load(None), {})
        master, info = lens.load(self.folder)[lens.SCOPE]
        rec = dict(info, source=lens.SOURCE, method=lens.METHOD)
        lens.verify({lens.SCOPE: rec})
        with self.assertRaisesRegex(ValueError, "receipt"):
            lens.verify({"another": rec})
        for box in [[0, 79, 1000, 992], [84, 79, 1119, 992], [84, 79, 900, 992]]:
            with self.assertRaisesRegex(ValueError, "aperture"):
                lens.verify({lens.SCOPE: dict(rec, aperture=box)})
        (self.folder / "sheet.png").write_bytes(png(master.transpose(Image.Transpose.FLIP_LEFT_RIGHT)))
        with self.assertRaisesRegex(ValueError, "undocumented"):
            lens.load(self.folder)

    def test_single_pixel_no_bleed_at_each_joint(self):
        work = lens.load(self.folder)[lens.SCOPE]
        original = Image.new("RGBA", (256, 256), (25, 70, 88, 13))
        for n in (16, 32, 64):
            im = lens._frame(*work, original, n)
            self.assertEqual(im.getpixel((n-1, n-1)), (0, 147, 120, 255))
            self.assertEqual(im.getpixel((n, n)), (25, 70, 88, 13))
            for xy in [(n-1, n), (n, n-1), (15*n, n), (n, 15*n)]:
                self.assertEqual(im.getpixel(xy), (255, 222, 144, 255))

    def test_locked_glass_color_and_alpha(self):
        jar = Path.home() / ".gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar"
        if not jar.is_file():
            self.skipTest("Needs the original 1.21.1 client")
        with ZipFile(jar) as z:
            data = z.read(lens.SCOPE)
        original = Image.open(BytesIO(data)).convert("RGBA")
        work = lens.load(self.folder)[lens.SCOPE]
        row = dict(Width=256, Height=256, Animated="False", **{"SHA-256": lens.SOURCE})
        with self.assertRaisesRegex(ValueError, "aperture"):
            lens.render(work, row, data, b"{}")
        outputs, _ = lens.render(work, row, data, None)
        for n in (16, 32, 64):
            im = Image.open(BytesIO(outputs[n])).convert("RGBA")
            ref = original.resize((16*n, 16*n), Image.Resampling.NEAREST)
            aperture = (n, n, 15*n, 15*n)
            self.assertEqual(im.getchannel("A").tobytes(), ref.getchannel("A").tobytes())
            self.assertEqual(im.crop(aperture).tobytes(), ref.crop(aperture).tobytes())


if __name__ == "__main__":
    unittest.main()
