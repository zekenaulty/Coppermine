"""Offline tests for the #504 pack scene and per-client resource packs. No Minecraft, bridge or Pillow needed."""
import json
import re
import shutil
import sys
import tempfile
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
sys.path.insert(0, str(HERE / "scenarios"))
import coppermine_client  # noqa: E402
import pack_gallery  # noqa: E402
import pack_scene  # noqa: E402

COORDS = re.compile(r"^(?:setblock|fill|summon) ")


class SceneTest(unittest.TestCase):
    def test_commands_are_single_lines_inside_the_cleared_area(self):
        commands = pack_scene.scene()
        self.assertTrue(all(isinstance(c, str) and c and "\n" not in c for c in commands))
        clear = [c for c in commands if c.startswith("fill") and c.endswith(" minecraft:air")]
        self.assertTrue(clear, "the scene starts by clearing its area")
        for command in commands:
            if not COORDS.match(command):
                continue
            words = command.split()
            start = 2 if words[0] == "summon" else 1
            x, y, z = (float(v) for v in words[start:start + 3])
            self.assertTrue(-32 <= x <= 32 and -63 <= y <= -40 and -16 <= z <= 40, command)

    def test_every_studied_block_is_placed(self):
        text = "\n".join(pack_scene.scene())
        for block in pack_scene.NATURAL + pack_scene.BUILT:
            self.assertIn(pack_scene.ns(block), text)
        for ore, _ in pack_scene.ORES:
            self.assertIn(ore, text)

    def test_shots_have_unique_names_and_one_floor_study_per_patch(self):
        shots = pack_scene.shots()
        names = [name for name, _, _ in shots]
        self.assertEqual(len(names), len(set(names)))
        floors = [n for n in names if n.startswith("floor-")]
        self.assertEqual(len(floors), len(pack_scene.NATURAL) + len(pack_scene.BUILT))
        self.assertTrue(all(t == 18000 for n, _, t in shots if n.startswith("night-")))
        self.assertTrue(all(t == 6000 for n, _, t in shots if not n.startswith("night-")))
        for name, (x, y, z, yaw, pitch), _ in shots:
            self.assertTrue(-32 <= x <= 32 and -61 < y and -90 <= pitch <= 90, name)


class PacksTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.root)
        self.client = coppermine_client.client_dir("canvas", self.root)
        self.client.mkdir(parents=True)
        (self.client / coppermine_client.MARKER).write_text("", encoding="utf-8")
        (self.client / "options.txt").write_text("fov:0.0\nresourcePacks:[\"vanilla\"]\nguiScale:2\n", encoding="utf-8")
        self.zip = self.root / "Pilot 64.zip"
        self.zip.write_bytes(b"PK\x05\x06" + bytes(18))
        self.folder = self.root / "pilot-64"
        (self.folder / "assets").mkdir(parents=True)
        (self.folder / "pack.mcmeta").write_text("{}", encoding="utf-8")

    def options(self):
        lines = (self.client / "options.txt").read_text(encoding="utf-8").splitlines()
        return dict(line.split(":", 1) for line in lines)

    def test_packs_are_copied_and_listed_lowest_priority_first(self):
        ids = coppermine_client.set_packs("canvas", [str(self.zip), str(self.folder)], self.root)
        self.assertEqual(ids, ["vanilla", "mod_resources", "file/Pilot 64.zip", "file/pilot-64"])
        options = self.options()
        self.assertEqual(json.loads(options["resourcePacks"]), ids)
        self.assertEqual(options["incompatibleResourcePacks"], "[]")
        self.assertEqual((options["fov"], options["guiScale"]), ("0.0", "2"))
        self.assertTrue((self.client / "resourcepacks" / "Pilot 64.zip").is_file())
        self.assertTrue((self.client / "resourcepacks" / "pilot-64" / "pack.mcmeta").is_file())

    def test_mod_resources_can_sit_above_a_pack_and_old_packs_are_removed(self):
        coppermine_client.set_packs("canvas", [str(self.zip)], self.root)
        ids = coppermine_client.set_packs("canvas", [str(self.folder), "mod_resources"], self.root)
        self.assertEqual(ids, ["vanilla", "file/pilot-64", "mod_resources"])
        self.assertEqual(sorted(p.name for p in (self.client / "resourcepacks").iterdir()), ["pilot-64"])

    def test_missing_pack_or_unprepared_client_is_refused(self):
        with self.assertRaises(SystemExit):
            coppermine_client.set_packs("canvas", [str(self.root / "nope.zip")], self.root)
        with self.assertRaises(SystemExit):
            coppermine_client.set_packs("other", [str(self.zip)], self.root)


if __name__ == "__main__":
    unittest.main()


class GalleryTest(unittest.TestCase):
    def test_plans_give_blocks_and_items_once_and_pages_stay_clear_of_the_scene(self):
        folder = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, folder)
        plan = folder / "a.json"
        plan.write_text(json.dumps({"jobs": [
            {"object": "a:block/mill"}, {"object": "a:block/mill"}, {"object": "a:item/gear"},
            {"target": "a:block/red_wool", "kind": "recolor"}, {"object": "a:block/storage/barrel_side"},
            {"object": "a:block/glow", "standalone": True}]}))
        blocks, items = pack_gallery.ids([plan])
        self.assertEqual((blocks, items), (["a:mill", "a:red_wool"], ["a:gear"]))
        laid = pack_gallery.pages([f"a:b{n}" for n in range(33)], ["a:i"])
        self.assertEqual([(name, len(cells)) for name, _, cells in laid], [("block-001", 32), ("block-002", 1),
                                                                         ("item-001", 1)])
        for index, (_, kind, cells) in enumerate(laid):
            for command in pack_gallery.build(index, kind, cells):
                words = command.split()
                if words[0] in ("setblock", "fill", "summon"):
                    start = 2 if words[0] == "summon" else 1
                    self.assertGreaterEqual(float(words[start]), 64, command)  # east of the pack scene

