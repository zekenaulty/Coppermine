"""Check both in-hand map states, including plain paper and the finer checker grid."""
from io import BytesIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

try:
    from PIL import Image
    from art import chart_materials as charts
    from art.texture_sheets import digest, png
except ImportError as error:
    if error.name != "PIL":
        raise
    raise unittest.SkipTest("Map tests need Pillow") from None


class ChartTests(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name)
        paper = png(Image.new("RGB", (512, 512), (237, 215, 168)))
        (self.folder / "sheet.png").write_bytes(paper)
        (self.folder / "selection.json").write_text(json.dumps(dict(sha256=digest(paper), prompt="paper")))
        self.pages = charts.load(self.folder)

    def test_input_receipt_and_optional_layer(self):
        self.assertFalse(charts.load(None))
        (self.folder / "sheet.png").write_bytes(b"changed")
        with self.assertRaisesRegex(ValueError, "undocumented"):
            charts.load(self.folder)
        (self.folder / "selection.json").write_text('{"prompt":1, "prompt":2}')
        with self.assertRaisesRegex(ValueError, "Repeated"):
            charts.load(self.folder)

    def test_reject_half_pair_or_mixed_sources(self):
        records = {k: dict(work[1], source=charts.SOURCES[k][1], method=charts.METHOD)
                   for k, work in self.pages.items()}
        charts.verify(records)
        with self.assertRaisesRegex(ValueError, "inconsistent"):
            charts.verify({charts.PLAIN: records[charts.PLAIN]})
        records[charts.PLAIN]["selection"] = "0"*64
        with self.assertRaisesRegex(ValueError, "inconsistent"):
            charts.verify(records)

    def test_choose_detail_per_paper_density(self):
        recs = {}
        for key, (width, _) in charts.SOURCES.items():
            master = Image.new("RGB", (1024, 1024), "tan")
            original = png(Image.new("RGBA", (width, width), "#d6d6d6"))
            row = {"Width": width, "Height": width, "Animated": "False", "SHA-256": digest(original)}
            with patch.dict(charts.SOURCES, {key: (width, digest(original))}):
                outputs, details = charts.render((master, self.pages[key][1]), key, row, original, None,
                                                  (64, 256, 512))
            self.assertEqual(outputs[512], outputs[64])
            self.assertEqual(outputs[256] == outputs[64], key == charts.CHECKED)
            self.assertEqual(details["pixels"], 256 if key == charts.PLAIN else 128)
            recs[key] = dict(details, source=charts.SOURCES[key][1], method=charts.METHOD)
        charts.verify(recs)
        recs[charts.CHECKED]["pixels"] = 256
        with self.assertRaisesRegex(ValueError, "resolution"):
            charts.verify(recs)

    def test_original_grid_pitch_and_torn_edge(self):
        key = charts.CHECKED
        im = Image.new("RGBA", (128, 128), (214, 190, 150, 255))
        im.putpixel((0, 0), (0, 0, 0, 0))
        im.putpixel((60, 60), (194, 172, 136, 255))
        data = png(im)
        row = dict(Width=128, Height=128, Animated="False")
        row["SHA-256"] = digest(data)
        with patch.dict(charts.SOURCES, {key: (128, digest(data))}):
            out, _ = charts.render(self.pages[key], key, row, data, None)
            with self.assertRaisesRegex(ValueError, "registration"):
                charts.render(self.pages[key], key, row, data, b"{}")
        for n, raw in out.items():
            side, scale = n*8, n//16
            tile = Image.open(BytesIO(raw))
            self.assertEqual(tile.size, (side, side))
            self.assertEqual(tile.getchannel("A").tobytes(),
                             im.getchannel("A").resize(tile.size, Image.Resampling.NEAREST).tobytes())
            self.assertLess(tile.getpixel((60*scale, 60*scale))[0], tile.getpixel((61*scale, 60*scale))[0])

    def test_locked_silhouettes_are_registered(self):
        jar = Path.home() / ".gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar"
        if not jar.is_file():
            self.skipTest("Needs the cached vanilla 1.21.1 client")
        with ZipFile(jar) as archive:
            results = []
            for key, (width, sha) in charts.SOURCES.items():
                row = {"Width": width, "Height": width, "Animated": "False", "SHA-256": sha}
                out, _ = charts.render(self.pages[key], key, row, archive.read(key), None)
                results.append(out)
        for size in (16, 32, 64):
            plain, check = [Image.open(BytesIO(x[size])) for x in results]
            self.assertEqual(plain.size, (size*4,)*2)
            self.assertEqual(check.size, (size*8,)*2)
            self.assertEqual(plain.getchannel("A").resize(check.size, Image.Resampling.NEAREST).tobytes(),
                             check.getchannel("A").tobytes())


if __name__ == "__main__":
    unittest.main()
