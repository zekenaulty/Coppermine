"""Regression checks for the saved street. No API or running Minecraft needed."""
import json
import tempfile
import unittest
from unittest.mock import patch

import village_studio as studio


class Pilot(unittest.TestCase):
    def setUp(self):
        self.plan = json.loads((studio.ROOT / "docs/village-studio/pilot.json").read_text())
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = studio.Path(tmp.name) / "pilot"

    def test_pack_is_isolated_and_reproducible(self):
        with patch.object(studio, "respond", side_effect=AssertionError("unexpected API call")):
            studio.build(self.plan, self.folder)
            other = self.folder.parent / "other"
            studio.build(self.plan, other)
        with studio.ZipFile(self.folder / "village-pilot.zip") as a, studio.ZipFile(other / "village-pilot.zip") as b:
            self.assertEqual(set(a.namelist()), {"pack.mcmeta"} | {
                f"data/coppermine/structure/village_pilot/{key}.nbt" for key in studio.LOTS})
            for path in a.namelist():
                self.assertEqual(a.read(path), b.read(path))
                if not path.endswith(".nbt"):
                    continue
                key = studio.Path(path).stem
                t = studio.n.File.parse(studio.io.BytesIO(studio.gzip.decompress(a.read(path))))
                old = studio.n.load(studio.source(key))
                self.assertEqual(old["entities"].snbt(), t["entities"].snbt())
                after = studio.cells(t)
                for pos, (state, tag) in studio.cells(old).items():
                    if tag or pos[1] < studio.LOTS[key][2]+4 or not state["Name"].startswith("minecraft:"):
                        self.assertEqual(after[pos], (state, tag))

    def test_delta_reconstructs_every_cell(self):
        for key, design in self.plan["buildings"].items():
            _, before, after, _ = studio.renovate(key, design)
            delta = studio.changes(before, after)
            actual = {p: s.snbt() for p, (s, _) in before.items()}
            for edit in delta["remove"]:
                self.assertEqual(actual.pop(edit["at"]), edit["old"])
            for edit in delta["place"]:
                self.assertNotIn(edit["at"], actual)
                actual[edit["at"]] = edit["new"]
            self.assertEqual(actual, {p: s.snbt() for p, (s, _) in after.items()})

    def test_stair_headroom_and_landing(self):
        for key, design in self.plan["buildings"].items():
            _, _, blocks, (_, _, depth) = studio.renovate(key, design)
            floor = studio.LOTS[key][2]
            landing = 6 if key == "dispatch_post" else 5
            for step in range(1, 5):
                x, y, z = landing - 5 + step, floor + step, depth - 2
                self.assertTrue(blocks[x,y,z][0]["Name"].endswith("_stairs"))
                for i in (1, 2):
                    self.assertNotIn((x, y+i, z), blocks)
            for z in range(7 if key == "dispatch_post" else depth - 4, depth - 1):
                self.assertIn((landing, floor+4, z), blocks)
                for i in (5, 6):
                    self.assertNotIn((landing, floor+i, z), blocks)

    def test_stale_or_unapproved_edits_fail_closed(self):
        for change in ({"mode":"new"}, {"sources":dict(self.plan["sources"], washhouse="stale")}):
            with self.assertRaises(ValueError):
                studio.build(dict(self.plan, **change), self.folder)
        self.plan["buildings"]["sand_mill"]["roof"] = "command_block"
        with self.assertRaises(ValueError):
            studio.build(self.plan, self.folder)
        self.assertFalse(self.folder.exists())


if __name__ == "__main__":
    unittest.main()
