import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

from convert_pack import convert


class ConvertPackTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.target = self.root / "Coppermine.zip"

    def test_workshop_archive_preserves_every_texture_and_animation(self):
        source = Path(__file__).parent / "2026-12-19" / "Copperline-64x.zip"
        convert(source, self.target)
        with ZipFile(source) as old, ZipFile(self.target) as new:
            self.assertEqual(len(old.namelist()), len(new.namelist()))
            self.assertIn("Coppermine", json.loads(new.read("pack.mcmeta"))["pack"]["description"])
            for name in old.namelist():
                if name != "pack.mcmeta":
                    self.assertEqual(old.read(name), new.read(name.replace("assets/mycraft/", "assets/coppermine/")), name)
        with self.assertRaises(FileExistsError):
            convert(source, self.target)

    def test_compatibility_folder_and_references(self):
        pack = self.root / "Copperline Local Compatibility"
        files = {
            "pack.mcmeta": b'{"pack":{"pack_format":34,"description":"Custom pack"}}',
            "assets/ftblibrary/textures/faces/mycraft/example.png": b"face",
            "assets/mycraft/lang/en_us.json": b'{"config.jade.plugin_mycraft.gate_guide":"Copperline gate guide"}',
            "assets/other/models/item/test.json": b'{"parent":"mycraft:item/test","textures":{"a":"other:item/mycraft"}}',
            "assets/other/textures/item/mycraft.png": b"unchanged",
        }
        for name, data in files.items():
            path = pack / name
            path.parent.mkdir(exist_ok=True, parents=True)
            path.write_bytes(data)
        convert(pack, self.target)
        with ZipFile(self.target) as new:
            self.assertEqual(new.read("assets/ftblibrary/textures/faces/coppermine/example.png"), b"face")
            self.assertEqual(json.loads(new.read("assets/coppermine/lang/en_us.json")),
                             {"config.jade.plugin_coppermine.gate_guide": "Coppermine gate guide"})
            self.assertEqual(json.loads(new.read("assets/other/models/item/test.json")),
                             {"parent": "coppermine:item/test", "textures": {"a": "other:item/mycraft"}})
            self.assertEqual(new.read("assets/other/textures/item/mycraft.png"), b"unchanged")
        self.assertEqual({p.relative_to(pack).as_posix(): p.read_bytes() for p in pack.rglob("*") if p.is_file()}, files)

    def test_does_not_publish_partial_or_ambiguous_copies(self):
        for files in ({"../escape": ""}, {"assets/mycraft/x": "old", "assets/coppermine/x": "new"},
                      {"assets/mycraft/lang/en_us.json": '{"item.mycraft.x":"old","item.coppermine.x":"new"}'}):
            with self.subTest(files=files):
                source = self.root / "original.zip"
                with ZipFile(source, "w") as archive:
                    archive.writestr("pack.mcmeta", '{"pack":{"pack_format":34,"description":"Custom pack"}}')
                    for key, value in files.items():
                        archive.writestr(key, value)
                with self.assertRaises(ValueError):
                    convert(source, self.target)
                self.assertFalse(self.target.exists())


if __name__ == "__main__":
    unittest.main()
