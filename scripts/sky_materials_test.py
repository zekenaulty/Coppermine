"""Offline atlas checks on the locked sky and a synthetic paired painting."""
from io import BytesIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

try:
    from PIL import Image, ImageChops
    from art import sky_materials as sky
    from art.texture_sheets import digest, png
except ImportError as error:
    if error.name != "PIL":
        raise
    raise unittest.SkipTest("Sky checks need Pillow") from None


class SkyTests(unittest.TestCase):
    def setUp(self):
        folder = TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        im = Image.new("RGB", (512, 256), "#ffb955")
        im.paste("#8db2df", (256, 0, 512, 256))
        raw = png(im)
        (self.root / "sheet.png").write_bytes(raw)
        self.note = dict(sha256=digest(raw), prompt="paired sky", boxes={
            "sun": [0, 0, 256, 256], "moon_phases": [256, 0, 512, 256]})
        self.save()

    def save(self):
        (self.root / "selection.json").write_text(json.dumps(self.note))

    def test_require_two_independent_cuts(self):
        self.assertEqual(sky.load(None), {})
        self.assertEqual(set(sky.load(self.root)), {sky.SUN, sky.MOON})
        self.note["boxes"]["sun"] = self.note["boxes"]["moon_phases"]
        self.save()
        with self.assertRaisesRegex(ValueError, "overlapping"):
            sky.load(self.root)
        (self.root / "sheet.png").write_bytes(b"new master")
        with self.assertRaisesRegex(ValueError, "undocumented"):
            sky.load(self.root)

    def test_reject_partial_set_and_mixed_sheet(self):
        jobs = sky.load(self.root)
        records = {k: dict(info, source=sky.SOURCES[k][1], method=sky.METHOD) for k, (_, info) in jobs.items()}
        sky.verify(records)
        with self.assertRaisesRegex(ValueError, "Incomplete"):
            sky.verify({sky.MOON: records[sky.MOON]})
        records[sky.MOON]["sheet"] = "a"*64
        with self.assertRaisesRegex(ValueError, "inconsistent"):
            sky.verify(records)

    def test_native_face_limit_and_fallback(self):
        jobs = sky.load(self.root)
        records = {k: dict(info, source=sky.SOURCES[k][1], method=sky.METHOD, pixels=512)
                   for k, (_, info) in jobs.items()}
        sky.verify(records)
        for bogus in (256, 513, 512.0, "512", None):
            records[sky.MOON]["pixels"] = bogus
            with self.assertRaisesRegex(ValueError, "pixels"):
                sky.verify(records)
        # A single pixel in the master must survive the exact-fit tier.
        master, info = jobs[sky.SUN]
        master.putpixel((31, 126), (10, 20, 30))
        tiers = dict.fromkeys((256, 512, 1024))
        raw = png(Image.new("RGB", (32, 32)))
        row = dict(Width=32, Height=32, Animated="False", **{"SHA-256": digest(raw)})
        with patch.dict(sky.SOURCES, {sky.SUN: ((32, 32), digest(raw))}):
            outputs, details = sky.render((master, info), sky.SUN, row, raw, None, tiers)
            with self.assertRaisesRegex(ValueError, "measured square"):
                smaller = master.crop((0, 0, 240, 240))
                sky.render((smaller, info), sky.SUN, row, raw, None, tiers)
        self.assertEqual(details["pixels"], 512)
        self.assertNotIn("pixels", info)
        self.assertEqual(outputs.keys(), tiers.keys())
        face = Image.open(BytesIO(outputs[512])).crop((384, 384, 640, 640))
        self.assertEqual(face.tobytes(), sky._solar_light(master).tobytes())
        self.assertEqual(Image.open(BytesIO(outputs[1024])).size, (128, 128))

    def test_face_location_and_shared_lunar_coordinates(self):
        jobs = sky.load(self.root)
        ground = Image.new("RGB", (128, 64), "#010203")
        for i in range(8):
            x, y = i%4*32, i//4*32
            ground.paste((200, 200, 200), (x+12, y+12, x+20, y+20))
            ground.putpixel((x+17, y+16), (47, 47, 47))
        ground.putpixel((4, 9), (130, 130, 130))
        out = sky._register(jobs[sky.MOON][0], ground, True, 64)
        self.assertEqual(out.getpixel((16, 36)), (130, 130, 130))
        for i in range(8):
            x, y = i%4*128, i//4*128
            self.assertEqual(out.getpixel((x+68, y+64)), (47, 47, 47))
            self.assertEqual(out.getpixel((x+48, y+48)), out.getpixel((48, 48)))
            self.assertNotEqual(out.getpixel((x+48, y+48)), (200, 200, 200))
            self.assertEqual(out.getpixel((x+47, y+48)), (1, 2, 3))

    def test_noon_blend_keeps_golden_rays_and_white_core(self):
        gold = Image.new("RGB", (3, 1))
        gold.putdata([(253, 150, 0), (253, 205, 32), (254, 255, 245)])
        light = sky._solar_light(gold)
        noon = (129, 171, 255)
        dark, middle, core = [tuple(min(255, c + bg) for c, bg in zip(light.getpixel((i, 0)), noon))
                              for i in range(3)]
        self.assertLess(dark[0], middle[0])
        self.assertLess(dark[1], middle[1])
        self.assertLess(middle[1], core[1])
        self.assertEqual(core, (255, 255, 255))

    def test_locked_light_and_eight_phase_masks(self):
        jar = Path.home() / ".gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar"
        if not jar.is_file():
            self.skipTest("Needs the original 1.21.1 client")
        jobs = sky.load(self.root)
        with ZipFile(jar) as z:
            for key, (dims, sha) in sky.SOURCES.items():
                data = z.read(key)
                row = dict(Width=dims[0], Height=dims[1], Animated="False", **{"SHA-256": sha})
                with self.assertRaisesRegex(ValueError, "light masks"):
                    sky.render(jobs[key], key, row, data, b"{}")
                outputs, info = sky.render(jobs[key], key, row, data, None)
                self.assertEqual(set(outputs), {16, 32, 64})
                self.assertEqual(info["pixels"], 512)
                extra, high = sky.render(jobs[key], key, row, data, None, {256: {}, 512: {}, 1024: {}})
                self.assertEqual(set(extra), {256, 512, 1024})
                self.assertEqual(extra.pop(1024), outputs[64])
                self.assertEqual(info, high)
                raw = Image.open(BytesIO(data)).convert("RGB")
                for size, blob in (outputs | extra).items():
                    k = size // 16
                    actual = Image.open(BytesIO(blob)).convert("RGB")
                    self.assertEqual(actual.size, (dims[0]*k, dims[1]*k))
                    base = raw.resize(actual.size, Image.Resampling.NEAREST)
                    # Number of lit source texels in each phase, including thin crescents.
                    expected = [64] if key == sky.SUN else [64, 42, 32, 14, 0, 14, 32, 42]
                    for i, n in enumerate(expected):
                        x, y = (i%4)*32*k, (i//4)*32*k
                        box = (x, y, x+32*k, y+32*k)
                        diff = ImageChops.difference(actual.crop(box), base.crop(box))
                        red, green, blue = diff.split()
                        same = ImageChops.lighter(red, ImageChops.lighter(green, blue)).histogram()[0]
                        changes = (32*k)**2 - same
                        self.assertEqual(changes, n*k*k, (i, size))


if __name__ == "__main__":
    unittest.main()
