"""Fixed-order extraction receipts for the two-viewer Explorer fixture (#232, #638)."""
import json
from pathlib import Path
import sys
import unittest

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE / "scenarios"))
import explorer_edit as run  # noqa: E402


class ExplorerEditTest(unittest.TestCase):
    def setUp(self):
        samples = HERE.parents[1] / "docs/evidence/explorer-edit-232/first-samples.json"
        self.before, self.staged, self.original = json.loads(samples.read_text(encoding="utf-8"))

    def test_fixed_order_keeps_existing_cursor(self):
        run.verify_fixture(self.before)
        run.verify_settings(self.before, self.staged, changed=False)
        run.verify_settings(self.before, dict(self.original, ports=self.before["ports"]), changed=True)
        # The historical delivery advanced Cursor from 2 to 3. That would now be a regression.
        with self.assertRaisesRegex(SystemExit, "settings"):
            run.verify_settings(self.before, self.original, changed=True)

    def test_fixed_order_without_a_cursor(self):
        before = dict(self.before, ports=self.before["ports"].replace(", Cursor: 2", ""))
        run.verify_fixture(before)
        saved = dict(self.original, ports=before["ports"])
        run.verify_settings(before, saved, changed=True)
        for change in (dict(ports=self.before["ports"]), dict(exit=saved["exit"].replace("12b", "13b")),
                       dict(rule=saved["rule"].replace("Priority: 7", "Priority: 6")), dict(rule=before["rule"])):
            with self.subTest(change=change), self.assertRaisesRegex(SystemExit, "settings"):
                run.verify_settings(before, dict(saved, **change), changed=True)

    def test_requires_fixed_order_on_the_north_item_source(self):
        original = self.before["ports"]
        for ports in (original.replace("RoundRobin: 0b", "RoundRobin: 1b"),
                      original.replace("RoundRobin: 0b, ", "").replace("south: {", "south: {RoundRobin: 0b, "),
                      original.replace("item:", "energy:"),
                      original.replace("ExtractChannel: 4b", "ExtractChannel: 5b")):
            with self.subTest(ports=ports), self.assertRaisesRegex(SystemExit, "round robin"):
                run.verify_fixture(dict(self.before, ports=ports))

    def test_every_occupied_slot_must_be_counted(self):
        for bad in ('{count: 1, Slot: 2b, id: "other:metal"}', '{count: 65, Slot: 2b, id: "minecraft:iron_ingot"}'):
            with self.subTest(bad=bad), self.assertRaisesRegex(SystemExit, "occupied"):
                run.stacks(self.before["supply"][:-1] + ", " + bad + "]")


if __name__ == "__main__":
    unittest.main()
