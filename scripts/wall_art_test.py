"""Gallery registration uses source dimensions in blocks and actual crop resolution."""
from io import BytesIO
import json
from pathlib import Path
import tempfile
import unittest

try:
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow") from None

from art import wall_art
from art.texture_sheets import digest, png


class WallArtTests(unittest.TestCase):
    def setUp(self):
        root = tempfile.TemporaryDirectory()
        self.addCleanup(root.cleanup)
        self.root = Path(root.name)
        self.folder = self.root / "voyages"
        self.folder.mkdir()
        self.path = self.folder / "selection.json"
        sheet = Image.new("RGBA", (640, 320), "gold")
        sheet.paste("navy", (0, 160, 640, 320))
        self.sheet = sheet
        self.row = dict(Namespace="minecraft", Category="painting", Texture="painting/sea",
                        Width="32", Height="16", Animated="False")
        self.write({"sea": [0, 0, 320, 160], "pool": [320, 160, 640, 320]})

    def write(self, images):
        raw = png(self.sheet)
        (self.folder / "sheet.png").write_bytes(raw)
        self.path.write_text(json.dumps(dict(images=images, sha256=digest(raw), prompt="Two paintings")))

    def test_full_composition_and_per_block_detail(self):
        gallery = wall_art.load(self.root)
        self.assertEqual(len(gallery), 2)
        self.assertEqual({}, wall_art.load(None))
        for name, color in (("sea", (255, 215, 0, 255)), ("pool", (0, 0, 128, 255))):
            work = gallery[wall_art.PREFIX + name + ".png"]
            sprites, details = wall_art.render(work, self.row, None, (16, 32, 64, 256, 512))
            self.assertEqual(details["pixels"], 160)
            self.assertEqual(sprites[256], sprites[64])
            self.assertEqual(sprites[512], sprites[64])
            for size in (16, 32, 64):
                with Image.open(BytesIO(sprites[size])) as img:
                    self.assertEqual(img.size, (2*size, size))
                    self.assertEqual(img.getcolors(), [(2*size*size, color)])
            for change in (dict(Width="16"), dict(Animated="True"), dict(Height="13")):
                with self.assertRaises(ValueError):
                    wall_art.render(work, self.row | change, None, (64,))
            with self.assertRaises(ValueError):
                wall_art.render(work, self.row, b"{}", (64,))

    def test_reject_unsafe_cuts_and_unreviewed_replacements(self):
        (self.folder / "sheet.png").write_bytes(b"edited")
        with self.assertRaisesRegex(ValueError, "Changed"):
            wall_art.load(self.root)
        for bad in ({"../escape": [1, 1, 300, 300]}, {"sea": [0, 0, 641, 160]},
                    {"sea": [0, 0, 320, 160], "pool": [319, 159, 640, 320]}):
            self.write(bad)
            with self.assertRaises(ValueError):
                wall_art.load(self.root)
        self.sheet.putpixel((0, 0), (0, 0, 0, 0))
        self.write({"sea": [0, 0, 320, 160]})
        with self.assertRaisesRegex(ValueError, "transparent"):
            wall_art.load(self.root)

    def test_high_detail_tiers_never_stretch_short_axis(self):
        row = self.row | dict(Width="16")
        for h in (250, 256):
            self.write({"orb": [0, 0, 256, h]})
            work, = wall_art.load(self.root).values()
            sprites, _ = wall_art.render(work, row, None, (64, 256))
            self.assertEqual(sprites[64] == sprites[256], h < 256)
