"""Offline tests for the opt-in Workshop painting importer."""
from io import BytesIO
import json
from pathlib import Path
import unittest
import warnings
from zipfile import ZipFile

try:
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow") from None

from art.texture_sheets import digest, png
from art.workshop_paintings import paintings


class WorkshopPaintings(unittest.TestCase):
    def archive(self, name="block/stone", data=None, *, method="painting", names=None,
                missing=False, duplicate=False, bad_hash=False):
        if data is None:
            data = png(Image.new("RGB", (64, 64), "blue"))
        manifest = {"paintings": [name] if names is None else names,
                    "textures": {name: {"method": method, "output": digest(b"" if bad_hash else data)}}}
        buffer = BytesIO()
        with ZipFile(buffer, "w") as archive:
            archive.writestr("copperline-overlay.json", json.dumps(manifest))
            if not missing:
                member = f"assets/coppermine/textures/{name}.png"
                archive.writestr(member, data)
                if duplicate:
                    with warnings.catch_warnings():
                        warnings.simplefilter("ignore", UserWarning)
                        archive.writestr(member, data)
        return buffer

    def test_dated_workshop_only_returns_original_paintings(self):
        path = Path(__file__).resolve().parents[1] / "art-and-assets/2026-12-19/Copperline-64x.zip"
        result = paintings(path)
        self.assertEqual(len(result), 15)
        self.assertEqual(sum(name.startswith("block/") for name in result), 12)
        self.assertIn("item/verdant_cartridge", result)
        self.assertNotIn("block/conduit_shaft", result)

    def test_preserves_cutouts(self):
        image = Image.new("RGBA", (64, 64))
        image.putpixel((2, 2), (255, 0, 0, 128))
        data = png(image)
        self.assertEqual(paintings(self.archive("item/sub/part", data)), {"item/sub/part": data})

    def test_requires_unique_names_records_members_and_matching_hashes(self):
        for case in (dict(names=[]), dict(names=["block/stone"] * 2), dict(method="registered materials"),
                     dict(missing=True), dict(duplicate=True), dict(bad_hash=True)):
            with self.subTest(case=case), self.assertRaises(ValueError):
                paintings(self.archive(**case))

    def test_cannot_import_a_plain_pack_or_escape_the_namespace(self):
        plain = BytesIO()
        with ZipFile(plain, "w") as archive:
            archive.writestr("pack.mcmeta", "{}")
        with self.assertRaisesRegex(ValueError, "manifest"):
            paintings(plain)
        for name in ("gui/icon", "item/../block/name", "block/.", "block/x.png", r"item/..\escape", "block//name"):
            with self.subTest(name=name), self.assertRaises(ValueError):
                paintings(self.archive(name))

    def test_requires_a_real_nonempty_64px_png(self):
        for data in (b"invalid", png(Image.new("RGBA", (64, 64))), png(Image.new("RGB", (64, 128)))):
            with self.assertRaises(ValueError):
                paintings(self.archive(data=data))
