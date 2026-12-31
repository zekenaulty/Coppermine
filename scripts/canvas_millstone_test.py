"""Synthetic #900 controls for the cap geometry, reviewed inputs and ZIP path."""
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

from PIL import Image

import copper_canvas as cc
from art import canvas, millstone as mill


def digest(data):
    return sha256(data).hexdigest()


class Millstone(unittest.TestCase):
    def test_one_physical_rim_no_inset_and_no_adjacent_changes(self):
        atlas = Image.new("RGB", (640, 640), "magenta")
        atlas.paste((146, 146, 146), (362, 443, 387, 510))
        for n, lip, side, foot in [(1, 39, 13, 23), (2, 57, 27, 36), (4, 66, 39, 51)]:
            stock = Image.new("RGBA", (32*n, 32*n), (30, 40, 50, 117))
            expected = stock.copy()
            for y in range(20*n, 26*n):
                for x in range(18*n, 21*n):
                    shade = 146 - side if x in (18*n, 21*n-1) else 146
                    if y == 26*n-1:
                        shade = 146 - foot
                    rgb = (149+lip, 146+lip, 141+lip) if y == 20*n else (shade,)*3
                    expected.putpixel((x, y), (*rgb, 117))
            self.assertEqual(mill.single_rim(atlas, stock, n*16).tobytes(), expected.tobytes())


class MillPack(unittest.TestCase):
    def setUp(self):
        root = self.root = Path(self.enterContext(TemporaryDirectory()))
        library = canvas.Library(root / "library")
        self.other = "create:block/gearbox"
        self.image = Image.new("RGB", (640, 640), "grey")
        self.record = dict(kind="guided", style="copper-canvas", wrap=False, alpha=True)
        for key in (mill.NAME, self.other):
            library.save_master(key, self.image, self.record)
        self.path = library.master_path(mill.NAME)
        source = canvas.png(Image.new("RGBA", (32, 32), "white"))
        with ZipFile(root / "fixture.jar", "w") as jar:
            for key in (mill.NAME, self.other):
                jar.writestr(cc.Sources.entry(key), source)
            for key in mill.MODELS:
                jar.writestr(cc.Sources.entry(key, "models", ".json"), b"{}")

        class Sources(cc.Sources):
            def __init__(self):
                super().__init__(root / "unused", root, root / "unused")

        self.enterContext(patch.object(cc, "MOD_CACHE", root))
        self.enterContext(patch.object(cc, "Sources", Sources))
        self.enterContext(patch.object(canvas, "Library", return_value=library))
        self.enterContext(patch.object(mill, "MASTER", digest(self.path.read_bytes())))
        self.enterContext(patch.object(mill, "PROVIDER", digest(source)))
        self.enterContext(patch.object(mill, "MODELS", {k: digest(b"{}") for k in mill.MODELS}))
        self.out = root / "out"
        self.key = Sources.entry(mill.NAME)
        self.png = self.out / self.key
        self.meta = self.png.with_suffix(".png.mcmeta")
        self.archive = root / "pack.zip"

    def pack(self, size, only=mill.NAME):
        return cc.main(["pack", str(self.out), "--no-font", "--no-variants", "--size", str(size),
                        "--zip", str(self.archive), "--only", only])

    def test_paired_pins_and_ordinary_128(self):
        for size in (16, 32, 64):
            with self.assertRaisesRegex(ValueError, "base edition"):
                self.pack(size)
            base = digest(self.png.read_bytes())
            with Image.open(self.png) as image:
                stream = BytesIO()
                mill.single_rim(self.image, image, size).save(stream, "PNG")
            expected = stream.getvalue()
            profile = mill.EDITIONS[size][2]
            with patch.dict(mill.EDITIONS, {size: (base, "wrong", profile)}):
                with self.assertRaisesRegex(ValueError, "result"):
                    self.pack(size)
            self.assertFalse(self.archive.exists())
            with patch.dict(mill.EDITIONS, {size: (base, digest(expected), profile)}):
                self.assertEqual(self.pack(size), 0)
            with ZipFile(self.archive) as z:
                self.assertEqual(z.read(self.key), expected)
            self.archive.unlink()
        self.assertEqual(self.pack(128), 0)
        with Image.open(self.png) as image:
            self.assertEqual(image.size, (256, 256))

    def test_stale_files_and_sidecars(self):
        self.png.parent.mkdir(parents=True)
        for size in (16, 32, 64, 128):
            for path in (self.meta, self.png):
                path.write_bytes(b"{}" if path == self.meta else canvas.png(self.image))
                with self.assertRaisesRegex(ValueError, "Stale millstone"):
                    self.pack(size, self.other)
                path.unlink()
        self.meta.write_bytes(b'{"animation":{}}')
        with self.assertRaisesRegex(ValueError, "fresh static"):
            self.pack(32)
        with self.assertRaisesRegex(ValueError, "Stale millstone metadata"):
            self.pack(128)
        self.assertFalse(self.archive.exists())

    def test_provider_models_and_record(self):
        record = dict(self.record, resource=mill.NAME, sha256=mill.MASTER)
        sources = cc.Sources()
        for key in ("kind", "resource", "sha256", "alpha", "wrap"):
            bad = {**record, key: not record[key]}
            with self.assertRaisesRegex(ValueError, "master"):
                mill.selected(bad, self.path, sources, 16)
        for key in mill.MODELS:
            with patch.dict(mill.MODELS, {key: "stale"}), self.assertRaisesRegex(ValueError, "model"):
                self.pack(16)
        with patch.object(mill, "PROVIDER", "stale"), self.assertRaisesRegex(ValueError, "provider"):
            self.pack(16)
        with ZipFile(self.root / "fixture.jar", "a") as jar:
            jar.writestr(self.key + ".mcmeta", b"{}")
        with self.assertRaisesRegex(ValueError, "metadata"):
            self.pack(16)
        self.assertFalse(self.archive.exists())

    def test_other_style_and_new_painting(self):
        record = self.path.with_suffix(".json")
        data = json.loads(record.read_text())
        for change in ({"style": "other"}, {}):
            if not change:
                self.image.putpixel((0, 0), (1, 2, 3))
                self.image.save(self.path)
                change["sha256"] = digest(self.path.read_bytes())
            record.write_text(json.dumps({**data, **change}))
            self.meta.parent.mkdir(parents=True, exist_ok=True)
            self.meta.write_bytes(b"{}")
            with self.assertRaisesRegex(ValueError, "Stale millstone metadata"):
                self.pack(32)
            self.meta.unlink()
            self.assertEqual(self.pack(32), 0)
