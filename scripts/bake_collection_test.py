"""The same Workshop archive must validate in Linux and Windows checkouts."""
import io
import sys
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch
from zipfile import ZipFile

from PIL import Image
from art import bake_collection


class WorkshopMetadata(unittest.TestCase):
    def test_historical_bake_targets_current_sprites_and_rejects_mixed_exports(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            sprite = root / "item" / "part.png"
            sprite.parent.mkdir()
            Image.new("RGBA", (16, 16), "red").save(sprite)
            archive = root / "old.zip"
            image = io.BytesIO()
            Image.new("RGBA", (64, 64), "blue").save(image, format="PNG")
            with ZipFile(archive, "w") as pack:
                pack.writestr("assets/mycraft/textures/item/part.png", image.getvalue())
            with patch.object(bake_collection, "ROOT", root), patch.object(sys, "argv", ["bake", str(archive), "--write"]):
                bake_collection.main()
                with Image.open(sprite) as baked:
                    self.assertEqual(baked.getpixel((0, 0)), (0, 0, 255, 255))
                with ZipFile(archive, "a") as pack:
                    pack.writestr("assets/coppermine/textures/item/part.png", image.getvalue())
                with self.assertRaisesRegex(ValueError, "namespace"):
                    bake_collection.main()

    def test_line_endings_do_not_hide_changed_timing(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            sprite = root / "block" / "wheel.png"
            sprite.parent.mkdir()
            Image.new("RGBA", (16, 32), "red").save(sprite)
            archive = root / "workshop.zip"
            image = io.BytesIO()
            Image.new("RGBA", (64, 128), "red").save(image, format="PNG")
            path = "assets/coppermine/textures/block/wheel.png"
            timing = b'{"animation":{"frametime":3}}\n'
            with ZipFile(archive, "w") as pack:
                pack.writestr(path, image.getvalue())
                pack.writestr(path + ".mcmeta", timing)
            sidecar = sprite.with_suffix(".png.mcmeta")
            with patch.object(bake_collection, "ROOT", root), patch.object(sys, "argv", ["bake", str(archive)]):
                sidecar.write_bytes(timing.replace(b"\n", b"\r\n"))
                bake_collection.main()
                sidecar.write_bytes(timing.replace(b"3", b"4"))
                with self.assertRaisesRegex(ValueError, "Changed animation timing"):
                    bake_collection.main()
