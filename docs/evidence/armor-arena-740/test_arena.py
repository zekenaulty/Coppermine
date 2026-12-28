"""Negative controls for the published arena observer records. Copies sanitized text only."""
import json
from pathlib import Path
import tempfile
import unittest
from verify_arena import trial


class RejectCorruption(unittest.TestCase):
    def setUp(self):
        sample = Path(__file__).parent / "receipts" / "p10"
        self.assertEqual(trial(sample)["result"], "defeat")
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.path = Path(tmp.name) / sample.name
        self.path.mkdir()
        for name in ("events.rows", "inputs.rows", "saved.json"):
            (self.path / name).write_text((sample / name).read_text())

    def change(self, before, after):
        path = self.path / "events.rows"
        text = path.read_text()
        self.assertIn(before, text)
        path.write_text(text.replace(before, after, 1))
        with self.assertRaises(ValueError):
            trial(self.path)

    def test_missing_event(self):
        self.change(" hit n=2 ", " hit n=3 ")

    def test_incomplete_pair(self):
        self.change(" beforeHealth=20.0 ", " beforeHealth=NaN ")

    def test_restore_counted_as_lethal_post(self):
        self.change(" afterHealth=0.0 ", " afterHealth=20.0 ")

    def test_wrong_attacker(self):
        self.change(" owner=minecraft:zombie ", " owner=minecraft:spider ")

    def test_pending_recovery(self):
        self.change(" pending=0 ", " pending=1 ")

    def test_missing_wear(self):
        path = self.path / "saved.json"
        saved = json.loads(path.read_text())
        saved["gear"][0]["damage"] -= 1
        path.write_text(json.dumps(saved))
        with self.assertRaises(ValueError):
            trial(self.path)


if __name__ == "__main__":
    unittest.main()
