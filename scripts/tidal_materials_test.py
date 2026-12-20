"""Check shared shell painting, full sheets and moving model cutouts offline."""
from io import BytesIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

try:
    from PIL import Image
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
                results[key], _ = sea.render(jobs[key], key, row, data, None)
                original = Image.open(BytesIO(data)).convert("RGBA")
                for size, blob in results[key].items():
                    k = size // 16
                    out = Image.open(BytesIO(blob)).convert("RGBA")
                    self.assertEqual(out.size, (dims[0]*k, dims[1]*k))
                    source = original.resize(out.size, Image.Resampling.NEAREST)
                    self.assertEqual(out.getchannel("A").tobytes(), source.getchannel("A").tobytes())
                    for y in range(out.height):
                        for x in range(out.width):
                            old, new = source.getpixel((x, y)), out.getpixel((x, y))
                            if old[3]:
                                self.assertNotEqual(old, new)
                            else:
                                self.assertEqual(old, new)
            for name in ("wind", "wind_vertical"):
                path = sea.PREFIX + name + ".png"
                self.assertNotIn(path, jobs)
                timing = json.loads(z.read(path + ".mcmeta"))["animation"]
                self.assertEqual(timing, {"height": 32, "frametime": 3})
                self.assertEqual(Image.open(BytesIO(z.read(path))).size, (64, 22*32))
        for size in (16, 32, 64):
            k = size // 16
            get = lambda key: Image.open(BytesIO(results[key][size])).convert("RGBA")
            self.assertEqual(get(sea.BASE).crop((6*k, 0, 18*k, 12*k)).tobytes(),
                             get(sea.CHIPS).crop((2*k, 2*k, 14*k, 14*k)).tobytes())
            self.assertEqual(get(sea.CLOSED).getpixel((4*k, 4*k)), (0, 144, 189, 255))
            self.assertEqual(get(sea.OPEN).getpixel((4*k, 4*k)), (255, 50, 6, 255))


if __name__ == "__main__":
    unittest.main()
