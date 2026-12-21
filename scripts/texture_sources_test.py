"""Fixture checks for the full-snapshot, read-only source iterator."""
import csv
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import warnings
from zipfile import ZipFile

try:
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow") from None

from art.texture_sheets import digest, png
from art.texture_sources import verified_sources
import texture_inventory as inv


class SourceTests(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        self.csv = self.root / "inventory.csv"
        self.game = self.root / "client.jar"
        self.mod = self.root / "mod.jar"
        self.assets = self.root / "textures"
        self.assets.mkdir()
        self.sprite = png(Image.new("RGB", (8, 8), "red"))
        self.animation = b'{"animation": {"frametime": 3}}\n'
        self.sidecar = self.assets / "part.png.mcmeta"
        (self.assets / "part.png").write_bytes(self.sprite)
        self.sidecar.write_bytes(b'{"texture": {"blur": false}}')
        with ZipFile(self.game, "w") as jar:
            jar.writestr("version.json", '{"id":"1.21.1"}')
            jar.writestr("assets/minecraft/textures/block/dirt.png", self.sprite)
        with ZipFile(self.mod, "w") as jar:
            jar.writestr("assets/create/textures/block/gear.png", self.sprite)
            jar.writestr("assets/create/textures/block/gear.png.mcmeta", self.animation)
        self.mods = [{"filename": self.mod.name, "sha256": digest(self.mod.read_bytes())}]
        self.enterContext(patch.object(inv.guidance, "lock_data", return_value=({"minecraft": "1.21.1"}, self.mods)))
        self.rows = inv.inventory(self.game, self.root, self.assets, "1.21.1", self.mods)
        self.write(self.rows)

    def write(self, rows):
        with self.csv.open("w", encoding="utf-8-sig", newline="") as stream:
            csv.writer(stream).writerows([inv.HEADER, *rows])

    def sources(self):
        return verified_sources(self.csv, self.game, self.root, self.assets)

    def test_exact_bytes_in_canonical_order(self):
        self.write(reversed(self.rows))
        records = list(self.sources())
        self.assertEqual([dict(zip(inv.HEADER, map(str, row))) for row in self.rows], [row for row, _, _ in records])
        self.assertEqual([self.sprite] * 3, [data for _, data, _ in records])
        self.assertEqual([self.animation, None, self.sidecar.read_bytes()], [meta for _, _, meta in records])

    def test_full_preflight_before_first_yield(self):
        self.sidecar.write_bytes(self.animation)
        with self.assertRaisesRegex(ValueError, "Animated mismatch for coppermine:part"):
            next(self.sources())
        self.sidecar.unlink()
        (self.assets / "part.png").write_bytes(png(Image.new("RGB", (8, 8), "green")))
        with self.assertRaisesRegex(ValueError, "SHA-256 mismatch for coppermine:part"):
            next(self.sources())

    def test_reject_duplicate_incomplete_and_stale_snapshots(self):
        for rows, problem in ((self.rows * 2, "Duplicate"), (self.rows[:-1], "rows"), ([], "rows")):
            self.write(rows)
            with self.assertRaisesRegex(ValueError, problem):
                next(self.sources())
        self.write(self.rows)
        self.mod.write_bytes(b"changed")
        with self.assertRaisesRegex(ValueError, "SHA-256 mismatch"):
            next(self.sources())

    def test_ambiguous_or_malformed_animation_metadata(self):
        self.sidecar.write_bytes(b'{"animation": false}')
        with self.assertRaisesRegex(ValueError, "Invalid texture metadata"):
            next(self.sources())
        with ZipFile(self.mod, "a") as jar, warnings.catch_warnings():
            warnings.simplefilter("ignore", UserWarning)
            jar.writestr("assets/create/textures/block/gear.png.mcmeta", self.animation)
        self.mods[0]["sha256"] = digest(self.mod.read_bytes())
        with self.assertRaisesRegex(ValueError, "Duplicate archive member"):
            next(self.sources())


if __name__ == "__main__":
    unittest.main()
