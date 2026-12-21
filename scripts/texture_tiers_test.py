"""Local pack export checks with no client, network, or paid requests."""
from contextlib import redirect_stdout
from io import BytesIO, StringIO
from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile

try:
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow") from None

import texture_tiers as tiers
from art.texture_sheets import digest, png
from art.workshop_paintings import paintings

METADATA = b'{"pack":{"pack_format":34,"description":"Original"}}'
SAMPLE = "assets/minecraft/textures/block/ore.png"


class TierTests(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.original = Path(folder.name) / "original"
        self.original.mkdir()
        self.output = self.original.parent / "preview"
        self.archive = self.original / tiers.PRIMARY
        self.files = {"pack.mcmeta": METADATA, SAMPLE: png(Image.new("RGB", (64, 64), "red"))}

    def export(self, source=None):
        self.archive.write_bytes(tiers.zip_bytes(self.files))
        with redirect_stdout(StringIO()):
            return tiers.export(self.original, self.output, source)

    def test_real_painting_sources_and_fallbacks(self):
        assets = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19"
        originals = paintings(assets / "Copperline-64x.zip")
        self.files = {"pack.mcmeta": METADATA}
        for key, data in originals.items():
            self.files["assets/coppermine/textures/" + key + ".png"] = data
        source = assets / "Copperline-art-sources.zip"
        results = self.export(source)
        self.assertEqual(self.export(source), results)
        self.assertEqual(self.archive.read_bytes(), (self.output / tiers.PRIMARY).read_bytes())
        for size in (16, 32, 64, 256, 512):
            row = results[str(size)]
            self.assertEqual((row["at_target"], row["fallback"]), (15, 0) if size <= 64 else (8, 7))
            path = self.output / f"Copperline-Original-{size}x.zip"
            self.assertEqual(digest(path.read_bytes()), row["sha256"])
            with ZipFile(path) as pack:
                self.assertIsNone(pack.testzip())
                self.assertEqual(set(pack.namelist()), set(self.files))
                for name, side in row["sizes"].items():
                    with Image.open(BytesIO(pack.read(name))) as image:
                        self.assertEqual(image.size, (side, side))
                    if side == 64:
                        self.assertEqual(pack.read(name), self.files[name])
        self.files["assets/coppermine/textures/block/tin_block.png"] = png(Image.new("RGB", (64, 64)))
        with self.assertRaisesRegex(ValueError, "does not reproduce"):
            self.export(source)

    def test_reused_sheet_validates_inputs_and_never_enlarges(self):
        raw = png(Image.new("RGB", (320, 320), "red"))
        spec = dict(raw=digest(raw), recipe=dict(textures=["minecraft:ore"]))
        sheet = self.original / "sheets" / digest(tiers.encode(spec))
        sheet.mkdir(parents=True)
        (sheet / "raw.png").write_bytes(raw)
        (sheet / "recipe.json").write_bytes(tiers.encode(spec))
        results = self.export()
        self.assertEqual(set(results), {"16", "32", "64", "256"})
        (sheet / "raw.png").write_bytes(b"changed")
        with self.assertRaisesRegex(ValueError, "sheet or recipe changed"):
            self.export()

    def test_independent_frames_and_metadata(self):
        frames = Image.new("RGBA", (64, 128), "red")
        frames.paste("blue", (0, 64, 64, 128))
        self.files[SAMPLE] = png(frames)
        self.files[SAMPLE + ".mcmeta"] = b'{"animation":{"frames":[1,0],"frametime":3}}'
        results = self.export()
        self.assertEqual(set(results), {"16", "32", "64"})
        with ZipFile(self.output / "Copperline-Original-16x.zip") as pack:
            self.assertEqual(pack.read(SAMPLE + ".mcmeta"), self.files[SAMPLE + ".mcmeta"])
            with Image.open(BytesIO(pack.read(SAMPLE))) as small:
                self.assertEqual(small.size, (16, 32))
                self.assertEqual(small.getpixel((9, 15)), (255, 0, 0, 255))
                self.assertEqual(small.getpixel((9, 16)), (0, 0, 255, 255))

    def test_partial_opacity_survives_each_frame_at_both_smaller_sizes(self):
        strip = Image.new("RGBA", (64, 192))
        for i, alpha in enumerate([96, 128, 208]):
            strip.paste((20, 60, 90, alpha), (0, i*64, 64, (i+1)*64))
        for size in [16, 32]:
            result = tiers.render(strip, size)
            for i, alpha in enumerate([96, 128, 208]):
                mask = result.crop((0, i*size, size, (i+1)*size)).getchannel("A")
                self.assertEqual(mask.getextrema(), (alpha, alpha))

    def test_refuses_unknown_uv_layouts_or_lost_cutouts_before_writing(self):
        for name in ("assets/coppermine/textures/entity/test.png", "assets/minecraft/textures/gui/test.png"):
            with self.subTest(name=name):
                self.files[name] = self.files[SAMPLE]
                with self.assertRaisesRegex(ValueError, "layout"):
                    self.export()
                del self.files[name]
        self.files[SAMPLE + ".mcmeta"] = b'{"animation":{"width":32}}'
        with self.assertRaisesRegex(ValueError, "frame layout"):
            self.export()
        del self.files[SAMPLE + ".mcmeta"]
        sparse = Image.new("RGBA", (64, 64))
        sparse.putpixel((2, 2), (255, 255, 255, 255))
        self.files[SAMPLE] = png(sparse)
        with self.assertRaisesRegex(ValueError, "coverage"):
            self.export()
        self.assertFalse(self.output.exists())

    def test_conflicting_output_is_preserved(self):
        self.output.mkdir()
        conflict = self.output / "index.html"
        conflict.write_bytes(b"personal notes")
        with self.assertRaisesRegex(ValueError, "Keeping existing"):
            self.export()
        self.assertEqual(list(self.output.iterdir()), [conflict])
        self.assertEqual(conflict.read_bytes(), b"personal notes")
