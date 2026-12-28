"""Check rejection of four corrupted copies of the recorded combined client trace."""
import json
import unittest
from verify_combined import ROOT, controls, live


class RejectTrace(unittest.TestCase):
    def setUp(self):
        self.rows = (ROOT / "trace.rows").read_text().splitlines()
        self.records = live((ROOT / "server.rows").read_text().splitlines(),
                            json.loads((ROOT / "before.json").read_text()),
                            json.loads((ROOT / "saved.json").read_text()))
        controls(self.rows, self.records)

    def corrupt(self, n, old, wrong):
        self.assertIn(old, self.rows[n-1])
        self.rows[n-1] = self.rows[n-1].replace(old, wrong)
        with self.assertRaises(ValueError):
            controls(self.rows, self.records)

    def test_missing_explanation(self):
        self.corrupt(67, "display=Make_room_for_change", "display=-")

    def test_blocked_payment(self):
        self.corrupt(69, "after.2.0.QUICK_MOVE", "send.1610612804")

    def test_old_price_after_recovery(self):
        self.corrupt(325, "send.1610612805", "send.1610612803")

    def test_early_hotbar_preview(self):
        self.corrupt(510, "preview=-/-", "preview=gear.1.344/-")


if __name__ == "__main__":
    unittest.main()
