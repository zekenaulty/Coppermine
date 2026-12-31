"""Exercise the checked-in gallery and the release ZIP contract with no private input."""
import io
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
import zipfile

from PIL import Image

import canvas_gallery as gallery


class GalleryTests(unittest.TestCase):
    def test_shipped_catalogue(self):
        entries = gallery.catalogue()
        self.assertGreaterEqual(len(entries), 22)
        for tier in (16, 32, 64, 128):
            sprites = gallery.sprites(tier)
            self.assertEqual(len(set(sprites.values())), len(entries))
            for key, row in entries.items():
                name = gallery.TEXTURES + key.removeprefix(gallery.PREFIX) + ".png"
                with Image.open(io.BytesIO(sprites[name])) as im:
                    px = min(tier, 64)
                    self.assertEqual(im.size, (px * row["width"], px * row["height"]))
                    self.assertEqual(im.convert("RGBA").getchannel("A").getextrema(), (255, 255))

    def test_reject_wrong_id_or_registration(self):
        catalogue = gallery.ROOT / gallery.CATALOGUE
        entries = gallery.read(catalogue)
        read = gallery.read
        for target, val in (
            (catalogue, [entries[0], entries[0]]),
            (catalogue, [dict(entries[0], id="minecraft:alban")]),
            (catalogue, [dict(entries[0], width=0)]),
            (gallery.ROOT / gallery.RESOURCES / gallery.PLACEABLE, dict(replace=True, values=[])),
            (gallery.ROOT / gallery.RESOURCES / gallery.PLACEABLE, dict(values=[])),
            (gallery.ROOT / gallery.RESOURCES / gallery.ENGLISH, {}),
        ):
            with self.subTest(target=target), patch.object(
                    gallery, "read", lambda path: val if path == target else read(path)):
                with self.assertRaises(ValueError):
                    gallery.catalogue()

    def test_narrow_output_and_source_change(self):
        self.assertEqual(gallery.sprites(16, ["minecraft:painting/aztec"]), {})
        key, work = next(iter(gallery.catalogue().items()))
        only = [key.replace(":", ":painting/")]
        self.assertEqual(len(gallery.sprites(32, only)), 1)
        with patch.object(gallery, "catalogue", return_value={key: dict(work, sha256="changed")}):
            with self.assertRaisesRegex(ValueError, "Changed painting"):
                gallery.sprites(32, only)

    def test_unrelated_placeable_and_duplicate(self):
        tag = gallery.ROOT / gallery.RESOURCES / gallery.PLACEABLE
        data = gallery.read(tag)
        data["values"].extend(["coppermine:other", {"id": "optional:other", "required": False}])
        read = gallery.read
        with patch.object(gallery, "read", lambda path: data if path == tag else read(path)):
            gallery.catalogue()
            data["values"].append(data["values"][0])
            with self.assertRaisesRegex(ValueError, "placeable inventory"):
                gallery.catalogue()

    def test_narrow_zip_stale_neighbor(self):
        cells = gallery.sprites(16)
        name = next(iter(cells))
        with TemporaryDirectory() as tmp:
            out = Path(tmp)
            path = out / name
            path.parent.mkdir(parents=True)
            path.write_bytes(cells[name])
            gallery.check_folder(out, cells)
            with self.assertRaisesRegex(ValueError, "Stale gallery"):
                gallery.check_folder(out, gallery.sprites(32))
            path.with_suffix(".png.mcmeta").write_bytes(b"{}")
            with self.assertRaisesRegex(ValueError, "Stale gallery"):
                gallery.check_folder(out, cells)

    def test_packaged_result(self):
        cells = gallery.sprites(16)
        with TemporaryDirectory() as tmp:
            target = Path(tmp) / "preview.zip"
            with zipfile.ZipFile(target, "w") as out:
                out.writestr("assets/minecraft/textures/painting/back.png", b"unrelated")
            with self.assertRaisesRegex(ValueError, "missing"):
                gallery.verify(target, 16)
            with zipfile.ZipFile(target, "a") as out:
                for name, raw in cells.items():
                    out.writestr(name, raw)
            gallery.verify(target, 16)
            with self.assertRaisesRegex(ValueError, "Wrong gallery edition"):
                gallery.verify(target, 32)
            with zipfile.ZipFile(target, "a") as out:
                out.writestr(next(iter(cells)) + ".mcmeta", b"{}")
            with self.assertRaisesRegex(ValueError, "Unexpected"):
                gallery.verify(target, 16)
