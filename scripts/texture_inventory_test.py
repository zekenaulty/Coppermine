"""Offline texture inventory fixtures. No local game installation is required."""
import csv
from hashlib import sha256
from io import BytesIO
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

try:
    from PIL import Image
except ModuleNotFoundError:
    raise unittest.SkipTest("The optional texture tools require Pillow") from None

import texture_inventory as inv


def png(height=16):
    out = BytesIO()
    Image.new("RGBA", (16, height), "blue").save(out, "PNG")
    return out.getvalue()


class InventoryTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.assets = self.root / "coppermine/textures"
        (self.assets / "item").mkdir(parents=True)
        (self.assets / "item/part.png").write_bytes(png())
        self.game = self.root / "client.jar"
        with ZipFile(self.game, "w") as jar:
            jar.writestr("version.json", '{"id":"1.21.1"}')
            jar.writestr("assets/minecraft/textures/block/stone.png", png())
            jar.writestr("assets/minecraft/textures/gui/icons.png", png(32))
            jar.writestr("pack.png", png())
        self.mod = self.root / "mod.jar"
        with ZipFile(self.mod, "w") as jar:
            jar.writestr("assets/mod/textures/block/steam.png", png(32))
            jar.writestr("assets/mod/textures/block/steam.png.mcmeta", '{"animation":{}}')
            jar.writestr("assets/mod/textures/block/static.png", png(32))
        (self.root / "extra.jar").write_bytes(b"unlocked JAR should never be opened")
        self.mods = [{"filename": self.mod.name, "sha256": sha256(self.mod.read_bytes()).hexdigest()}]

    def scan(self):
        return inv.inventory(self.game, self.root, self.assets, "1.21.1", self.mods)

    def test_all_namespaces_animation_and_static_strips(self):
        rows = self.scan()
        self.assertEqual([(r[0], r[2]) for r in rows], [
            ("minecraft", "block/stone"), ("minecraft", "gui/icons"), ("mod", "block/static"),
            ("mod", "block/steam"), ("coppermine", "item/part")])
        self.assertEqual(rows[2][3:7], (16, 32, False, "Check UV layout"))
        self.assertEqual(rows[3][3:7], (16, 32, True, "Preserve animation"))
        self.assertEqual(rows[0][-1], sha256(png()).hexdigest())
        self.assertEqual(rows[4][-3], "Check inventory silhouette")

    def test_version_and_server_jar(self):
        with self.assertRaisesRegex(ValueError, "1.21.2"):
            inv.inventory(self.game, self.root, self.assets, "1.21.2", self.mods)
        with ZipFile(self.game, "w") as jar:
            jar.writestr("version.json", '{"id":"1.21.1"}')
        with self.assertRaisesRegex(ValueError, "No Minecraft client textures"):
            self.scan()

    def test_hash_mismatch_and_missing_source(self):
        with self.assertRaisesRegex(ValueError, "No Copperline source"):
            inv.inventory(self.game, self.root, self.root / "empty", "1.21.1", self.mods)
        self.mod.write_bytes(b"another version")
        with self.assertRaisesRegex(ValueError, "SHA-256 mismatch"):
            self.scan()

    def test_does_not_silently_replace_shared_paths(self):
        with ZipFile(self.mod, "a") as jar:
            jar.writestr("assets/minecraft/textures/block/stone.png", png())
        self.mods[0]["sha256"] = sha256(self.mod.read_bytes()).hexdigest()
        with self.assertRaisesRegex(ValueError, "Duplicate texture minecraft:block/stone"):
            self.scan()

    def test_csv_round_trip_without_overwriting_an_earlier_snapshot(self):
        out = self.root / "snapshot/plan.csv"
        args = ["--minecraft-jar", str(self.game), "--mod-cache", str(self.root), "--out", str(out)]
        with patch.object(inv, "ASSETS", self.assets), patch.object(inv.guidance, "lock_data",
                                                                  return_value=({"minecraft": "1.21.1"}, self.mods)):
            inv.main(args)
            with out.open(encoding="utf-8-sig", newline="") as stream:
                rows = list(csv.DictReader(stream))
            self.assertEqual(len(rows), 5)
            self.assertEqual(rows[3]["Source"], "mod.jar")
            self.assertEqual(rows[3]["Animated"], "True")
            with self.assertRaises(FileExistsError):
                inv.main(args)
