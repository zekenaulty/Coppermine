"""Offline contracts for the four authored landmark families."""
import gzip
import hashlib
import io
import json
import tempfile
import unittest
from zipfile import ZipFile

import village_landmarks as lm


class FourAges(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.plan = json.loads((lm.ROOT / "docs/village-studio/landmarks.json").read_text())

    def test_stage_chain(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = lm.Path(tmp) / "trial"
            lm.build_street(self.plan, out)
            with ZipFile(out / "landmarks.zip") as pack:
                self.assertEqual(len(pack.namelist()), 17)
                for family in lm.FAMILIES:
                    prior, old, stops = None, {}, {}
                    for step in range(1, 5):
                        key = f"{family}_{step}"
                        raw = gzip.decompress(pack.read(f"data/coppermine/structure/landmarks/{key}.nbt"))
                        t = lm.n.File.parse(io.BytesIO(raw))
                        blocks = lm.cells(t)
                        report = json.loads((out / (key + ".json")).read_text())
                        self.assertEqual(report["source"], prior)
                        prior = hashlib.sha256(raw).hexdigest()
                        self.assertEqual(report["target"], prior)
                        self.assertEqual(report["mode"], "renovation" if old else "new")
                        self.assertTrue(stops.items() <= report["stops"].items())
                        stops = report["stops"]
                        self.assertEqual(blocks[22,0,0][1]["name"], "minecraft:building_entrance")
                        for edit in report["remove"]:
                            self.assertEqual(old.pop(tuple(edit["at"])), edit["old"])
                        for edit in report["place"]:
                            self.assertNotIn(tuple(edit["at"]), old)
                            old[tuple(edit["at"])] = edit["new"]
                        self.assertEqual(old, {p:s.snbt() for p,(s,_) in blocks.items()})
                        self.assertTrue(all(0 <= v < int(t["size"][i]) for p in blocks for i,v in enumerate(p)))
                        if family == "mill":
                            for x in (17,27):
                                self.assertEqual(blocks[x,3,12][0]["Name"], "create:large_water_wheel")
                                self.assertEqual(blocks[x,3,17][0]["Name"], "create:chute")
                            self.assertEqual((6,3,14) in blocks and blocks[6,3,14][0]["Name"] == "coppermine:milling_column", step > 1)

    def test_doorway_cannot_be_bypassed_by_routing_around_a_post(self):
        site = lm.Site("inn", self.plan["inn"])
        site.stage(1)
        site.put(22,1,11,"oak_log")
        with self.assertRaisesRegex(ValueError, "north approach"):
            site.audit()

    def test_stair_head_cannot_be_sealed(self):
        site = lm.Site("gate", self.plan["gate"])
        site.stage(1)
        site.fill(27,7,24,28,8,24,"stone")
        with self.assertRaisesRegex(ValueError,"unreachable"):
            site.audit()


if __name__ == "__main__":
    unittest.main()
