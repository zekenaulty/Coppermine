"""Offline corruption controls on copies. Run python3 -B test_candidate.py [receipts]."""
import json
from pathlib import Path
import shutil
import sys
import tempfile
import unittest

from candidate_verify import HERE, trial


ROOT = HERE / "receipts"


class CandidateReceipts(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.sample = ROOT / "v227"
        # Never count a broken source receipt as a successful negative control.
        trial(cls.sample)

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name) / self.sample.name
        self.folder.mkdir()
        for name in ("events.rows", "inputs.rows", "saved.json"):
            shutil.copyfile(self.sample / name, self.folder / name)

    def corrupt(self, before, after, reason, count=1):
        path = self.folder / "events.rows"
        text = path.read_text()
        self.assertIn(before, text)
        path.write_text(text.replace(before, after, count))
        with self.assertRaisesRegex(ValueError, reason):
            trial(self.folder)

    def test_mixed_control_after_saturation(self):
        # The first 32-step candidate visit failed. Verify its independent setup,
        # then make sure the combat check still rejects the Hunger effect.
        from candidate_verify import checker
        baseline=checker(False)
        mixed=ROOT / "u32"
        baseline.fixture(baseline.read(mixed / "events.rows"),32)
        with self.assertRaisesRegex(ValueError, "perk or effect"):
            trial(mixed)
        self.assertEqual(trial(self.folder)["id"], "v227")

    def test_exclude_both_types_of_effect(self):
        for case in ("u32", "u227", "v32"):
            with self.subTest(case=case), self.assertRaisesRegex(ValueError,"perk or effect"):
                trial(ROOT/case)

    def test_wrong_setup_units(self):
        self.corrupt("units=227 ", "units=32 ", "saturated setup units")

    def test_wrong_gear_units_throughout(self):
        self.corrupt("/3/227/0/0/0", "/3/32/0/0/0", "route", -1)

    def test_mixed_price(self):
        self.corrupt("cost=1233 ", "cost=60 ", "cost")

    def test_wrong_route(self):
        self.corrupt("minecraft:iron_ingot=", "minecraft:iron_nugget=", "materials")

    def test_mixed_maximum(self):
        self.corrupt("max=2674 ", "max=1199 ", "capacity")

    def test_wrong_first_attacker(self):
        self.corrupt(" owner=minecraft:zombie ", " owner=minecraft:spider ", "first contact")

    def test_pending_recovery(self):
        self.corrupt(" pending=0 ", " pending=1 ", "return")

    def test_stopped_payments_shifted_between_metals(self):
        path = self.folder / "saved.json"
        saved = json.loads(path.read_text())
        paid = saved["gear"][0]["investments"]
        paid["minecraft:iron_ingot"] -= 1
        paid["minecraft:copper_ingot"] += 1
        path.write_text(json.dumps(saved))
        with self.assertRaisesRegex(ValueError, "saved gear"):
            trial(self.folder)


if __name__ == "__main__":
    if len(sys.argv) > 1 and not sys.argv[1].startswith("-"):
        ROOT = Path(sys.argv.pop(1))
    unittest.main()
