"""Offline release-builder checks. Run python scripts/canvas_build_test.py."""
import hashlib
import json
import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
import warnings
import zipfile

import canvas_build as build


class BuildTest(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.base = Path(tmp.name)
        self.folder = self.base / "pack"
        self.zip = self.base / "pack.zip"

    def put(self, name, contents):
        path = self.folder / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(contents, encoding="utf-8")
        return path

    def example(self):
        for notice in build.LICENSES:
            self.put(notice, "notice")
        for ns in ("coppermine", "minecraft", "create"):
            self.put(f"assets/{ns}/textures/block/t.png", "fixture")
        self.put("pack.mcmeta", '{"pack":{"pack_format":34}}')

    def test_font_fallback_across_build_and_publish(self):
        import canvas_publish
        self.example()
        for name in build.LICENSES:
            (self.folder / name).unlink()
        hashes = build.package(self.folder, self.zip, size=16)
        canvas_publish.check_zip(self.zip, hashes, size=16)
        for size in (32, 64, 128, None):
            with self.subTest(size=size):
                with self.assertRaisesRegex(ValueError, "licences"):
                    build.inspect_zip(self.zip, size=size)
                with self.assertRaisesRegex(ValueError, "notices"):
                    canvas_publish.check_zip(self.zip, hashes, size=size)

    def test_16x_cannot_bypass_notices(self):
        import canvas_publish
        self.example()
        for name in build.LICENSES:
            (self.folder / name).unlink()
        for i, name in enumerate(("assets/copper_canvas/textures/font/sheet.png",
                                  "assets/minecraft/font/include/default.json",
                                  build.LICENSES[0])):
            with self.subTest(name=name):
                path = self.put(name, "fixture")
                target = self.base / f"derived-{i}.zip"
                with self.assertRaisesRegex(ValueError, "licences"):
                    build.package(self.folder, target, size=16)
                with zipfile.ZipFile(target) as archive:
                    hashes = {n: hashlib.sha256(archive.read(n)).hexdigest() for n in archive.namelist()}
                with self.assertRaisesRegex(ValueError, "notices"):
                    canvas_publish.check_zip(target, hashes, size=16)
                path.unlink()

    def test_replay(self):
        self.example()
        hashes = build.package(self.folder, self.zip)
        second = self.base / "replay.zip"
        os.utime(self.folder / "pack.mcmeta", (1000000000, 1000000000))
        self.assertEqual(build.package(self.folder, second), hashes)
        self.assertEqual(build.digest(self.zip), build.digest(second))

    def test_invalid_zip(self):
        self.example()
        build.package(self.folder, self.zip)
        with warnings.catch_warnings():
            warnings.simplefilter("ignore", UserWarning)
            with zipfile.ZipFile(self.zip, "a") as archive:
                archive.writestr("pack.mcmeta", b"{}")
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            build.inspect_zip(self.zip)
        with zipfile.ZipFile(self.zip, "w") as archive:
            archive.writestr("../escape", b"x")
        with self.assertRaisesRegex(ValueError, "unsafe"):
            build.inspect_zip(self.zip)

    def test_missing_resources(self):
        self.example()
        (self.folder / build.LICENSES[0]).unlink()
        with self.assertRaisesRegex(ValueError, "licences"):
            build.package(self.folder, self.zip)
        self.example()
        (self.folder / "assets/create/textures/block/t.png").unlink()
        with self.assertRaisesRegex(ValueError, "Missing create"):
            build.package(self.folder, self.base / "missing.zip")

    def test_wrong_inventory(self):
        files = [{"path": f"fonts/{name}", "sha256": "a" * 64} for name in build.FONTS]
        identity = "".join(f"{row['path']}\t{row['sha256']}\n" for row in files)
        sid = hashlib.sha256(identity.encode()).hexdigest()
        doc = {"files": files, "snapshot_id": sid}
        recipe = {"inventory": "manifest/snapshot-0001.json", "snapshot_id": sid}
        self.put(recipe["inventory"], json.dumps(doc))
        build.check_inventory(self.folder, recipe)
        with self.assertRaisesRegex(ValueError, "Snapshot ID"):
            build.check_inventory(self.folder, dict(recipe, snapshot_id="b" * 64))
        files.append(files[0])
        self.put(recipe["inventory"], json.dumps(doc))
        with self.assertRaisesRegex(ValueError, "Duplicate inventory"):
            build.check_inventory(self.folder, recipe)
        self.put("manifest/snapshot-0002.json", "{}")
        with self.assertRaisesRegex(ValueError, "Wrong snapshot"):
            build.check_inventory(self.folder, recipe)

    def test_only_known_broken_icon_falls_back(self):
        from PIL import Image

        self.example()
        icon = self.put(build.TRIAL_ICON, "")
        meta = self.put(build.TRIAL_ICON + ".mcmeta", json.dumps({"animation": {
            "frames": [{"index": i, "time": 2 if i else 10} for i in range(6)]}}))
        Image.new("RGB", (8, 48)).save(icon)
        self.assertEqual(build.vanilla_fallbacks(self.folder), [])
        build.package(self.folder, self.zip)
        Image.new("RGB", (32, 32)).save(icon)
        with self.assertRaisesRegex(ValueError, "Invalid frame"):
            build.package(self.folder, self.base / "bad.zip")
        self.assertEqual(build.vanilla_fallbacks(self.folder), [build.TRIAL_ICON])
        self.assertFalse(icon.exists() or meta.exists())

    def test_missing_atlas_check(self):
        with self.assertRaisesRegex(ValueError, "GUI atlas"):
            build.edition(lambda *args, **kw: "GUI atlas: the game would leave out icon",
                          {"channel": "test", "version": "1"}, 64, self.base, self.base)


if __name__ == "__main__":
    unittest.main()
