"""Check shared shell painting, full sheets and moving model cutouts offline."""
from io import BytesIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

try:
    from PIL import Image, ImageChops
    from art import tidal_materials as sea
    from art.texture_sheets import digest, png
except ImportError as error:
    if error.name != "PIL":
        raise
    raise unittest.SkipTest("Conduit checks need Pillow") from None


class TidalTests(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name)
        sheet = Image.new("RGB", (512, 512))
        self.boxes = {}
        for index, name in enumerate(("base", "cage", "closed_eye", "open_eye")):
            x, y = index % 2 * 256, index // 2 * 256
            box = [x, y, x+256, y+256]
            self.boxes[name] = box
            sheet.paste(("#f1dea4", "#bc6622", "#0090bd", "#ff3206")[index], box)
        sheet.paste("#291306", (86, 86, 170, 170))
        raw = png(sheet)
        (self.folder / "sheet.png").write_bytes(raw)
        recipe = dict(boxes=self.boxes, prompt="Two shell plates and two eye states", sha256=digest(raw))
        (self.folder / "selection.json").write_text(json.dumps(recipe))

    def test_whole_group_and_shared_selection(self):
        self.assertEqual(sea.load(None), {})
        jobs = sea.load(self.folder)
        records = {k: dict(info, source=sea.SOURCES[k][1], method=sea.METHOD) for k, (_, info) in jobs.items()}
        self.assertEqual(records.keys(), sea.SOURCES.keys())
        sea.verify(records)
        records[sea.CHIPS]["box"] = self.boxes["cage"]
        with self.assertRaisesRegex(ValueError, "shared"):
            sea.verify(records)
        records.pop(sea.CHIPS)
        with self.assertRaisesRegex(ValueError, "Incomplete"):
            sea.verify(records)

    def test_measured_limit_depends_on_uv_not_atlas_size(self):
        jobs = sea.load(self.folder)
        records = {k: dict(info, source=sea.SOURCES[k][1], method=sea.METHOD,
                           pixels=682 if k in (sea.BASE, sea.CHIPS) else 512)
                   for k, (_, info) in jobs.items()}
        sea.verify(records)
        for key in jobs:
            bad = dict(records[key], pixels=records[key]["pixels"]+1)
            with self.assertRaisesRegex(ValueError, "pixels"):
                sea.verify(records | {key: bad})

    def test_locked_active_and_idle_geometry(self):
        jar = Path.home() / ".gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar"
        if not jar.is_file():
            self.skipTest("Needs the original 1.21.1 client")
        jobs = sea.load(self.folder)
        results = {}
        with ZipFile(jar) as z:
            for key, (dims, sha) in sea.SOURCES.items():
                data = z.read(key)
                row = dict(Width=dims[0], Height=dims[1], Animated="False", **{"SHA-256": sha})
                with self.assertRaisesRegex(ValueError, "geometry"):
                    sea.render(jobs[key], key, row, data, b"{}")
                core, details = sea.render(jobs[key], key, row, data, None)
                self.assertEqual(set(core), {16, 32, 64})
                self.assertEqual(details["pixels"], 682 if key in (sea.BASE, sea.CHIPS) else 512)
                tiers = dict.fromkeys((16, 32, 64, 256, 512, 1024))
                results[key], high = sea.render(jobs[key], key, row, data, None, tiers)
                self.assertEqual(high, details)
                self.assertEqual(results[key].keys(), tiers.keys())
                self.assertEqual(results[key].pop(1024), core[64])
                self.assertEqual({n: results[key][n] for n in core}, core)
                original = Image.open(BytesIO(data)).convert("RGBA")
                for size, blob in results[key].items():
                    k = size // 16
                    out = Image.open(BytesIO(blob)).convert("RGBA")
                    self.assertEqual(out.size, (dims[0]*k, dims[1]*k))
                    source = original.resize(out.size, Image.Resampling.NEAREST)
                    self.assertEqual(out.getchannel("A").tobytes(), source.getchannel("A").tobytes())
                    diff = ImageChops.difference(source.convert("RGB"), out.convert("RGB"))
                    red, green, blue = diff.split()
                    changed = ImageChops.lighter(red, ImageChops.lighter(green, blue))
                    self.assertEqual(changed.point(bool, "1").tobytes(),
                                     source.getchannel("A").point(bool, "1").tobytes())
            for name in ("wind", "wind_vertical"):
                path = sea.PREFIX + name + ".png"
                self.assertNotIn(path, jobs)
                timing = json.loads(z.read(path + ".mcmeta"))["animation"]
                self.assertEqual(timing, {"height": 32, "frametime": 3})
                self.assertEqual(Image.open(BytesIO(z.read(path))).size, (64, 22*32))
        for size in (16, 32, 64, 256, 512):
            k = size // 16
            get = lambda key: Image.open(BytesIO(results[key][size])).convert("RGBA")
            self.assertEqual(get(sea.BASE).crop((6*k, 0, 18*k, 12*k)).tobytes(),
                             get(sea.CHIPS).crop((2*k, 2*k, 14*k, 14*k)).tobytes())
            self.assertEqual(get(sea.CLOSED).getpixel((4*k, 4*k)), (0, 144, 189, 255))
            self.assertEqual(get(sea.OPEN).getpixel((4*k, 4*k)), (255, 50, 6, 255))


if __name__ == "__main__":
    unittest.main()
