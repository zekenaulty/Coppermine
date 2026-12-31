"""Synthetic controls, independent of the private paintings and provider jars."""
from io import BytesIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
from unittest import TestCase
from unittest.mock import patch

from PIL import Image

from art import model_sheets as sheets


def png(image):
    stream = BytesIO()
    image.save(stream, "PNG")
    return stream.getvalue()


class SheetTest(TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.key = "strider/strider_saddle"
        self.name = sheets.PREFIX + self.key
        self.path = self.root / "master.png"
        self.lib = SimpleNamespace(master_path=lambda _: self.path)
        self.square = Image.new("RGBA", (64, 64))
        self.square.putpixel((1, 1), (18, 33, 48, 71))
        self.square.putpixel((7, 5), (88, 48, 32, 255))
        self.packed = png(self.square)
        self.path.write_bytes(self.packed)
        full = Image.new("RGBA", (64, 128))
        full.paste(self.square)
        self.full = png(full)
        self.source = SimpleNamespace(read=lambda name, suffix="": None if suffix else self.full,
                                      entry=lambda _: "out.png")
        self.row = dict(style="copper-canvas", kind="guided", resource=self.name, sha256=sheets.digest(self.packed))
        self.path.with_suffix(".json").write_text(json.dumps(self.row))
        self.enterContext(patch.dict(sheets.MASTERS, {self.key: self.row["sha256"]}, clear=True))
        self.enterContext(patch.dict(sheets.PROVIDERS, {self.key: sheets.digest(self.full)}))
        self.pins = dict(before=sheets.digest(self.packed), after=sheets.digest(self.full))
        self.enterContext(patch.dict(sheets.PINS["16"], {self.key: self.pins}))

    def selected(self, size=16):
        return sheets.selected(self.lib, self.source, size, None)

    def test_fractional_static_uv_and_freshness(self):
        self.assertFalse(self.selected(128))
        self.assertFalse(self.selected(256))
        chosen = self.selected()
        path = self.root / "out.png"
        path.write_bytes(self.packed)
        with self.assertRaisesRegex(ValueError, "Missing"):
            sheets.complete(chosen, self.root, self.source, 16, set())
        self.assertEqual(sheets.complete(chosen, self.root, self.source, 16, {self.name}), {self.name: self.full})
        path.with_suffix(".png.mcmeta").touch()
        with self.assertRaisesRegex(ValueError, "animated"):
            sheets.complete(chosen, self.root, self.source, 16, {self.name})

    def test_master_role_and_other_style(self):
        for change in ({"kind": "silhouette"}, {"resource": "minecraft:entity/other"}, {"sha256": "stale"}):
            self.path.with_suffix(".json").write_text(json.dumps(self.row | change))
            with self.assertRaisesRegex(ValueError, "role"):
                self.selected()
        self.path.with_suffix(".json").write_text(json.dumps(self.row | {"style": "other"}))
        self.assertFalse(self.selected())

    def test_provider_metadata_and_missing_coverage(self):
        self.source.read = lambda name, suffix="": b"{}" if suffix else self.full
        with self.assertRaisesRegex(ValueError, "metadata"):
            self.selected()
        self.source.read = lambda name, suffix="": None if suffix else b"wrong"
        with self.assertRaisesRegex(ValueError, "provider"):
            self.selected()
        self.square.putalpha(255)
        with self.assertRaisesRegex(ValueError, "crop"):
            sheets.restore(self.key, self.full, png(self.square), b"", 1)

    def test_size_source_and_final_pin(self):
        for key, n, data in [(self.key, 128, self.packed), ("other", 16, self.packed), (self.key, 16, b"wrong")]:
            with self.assertRaises(ValueError):
                sheets.finish(key, n, self.full, data, b"")
        self.pins["after"] = "tampered"
        with self.assertRaisesRegex(ValueError, "output"):
            sheets.finish(self.key, 16, self.full, self.packed, b"")

    def test_cold_requires_warm_and_matching_mask(self):
        with patch.dict(sheets.PINS["16"], {sheets.COLD: self.pins}), \
                patch.object(sheets, "restore", return_value=self.square):
            with self.assertRaisesRegex(ValueError, "warm"):
                sheets.finish(sheets.COLD, 16, self.full, self.packed, b"")
        with self.assertRaisesRegex(ValueError, "mask"):
            sheets.winter(self.square, self.full, png(Image.new("RGBA", (64, 128))))
