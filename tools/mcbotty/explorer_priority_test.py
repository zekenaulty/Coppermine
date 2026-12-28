"""#232 Check that a control, premature write or misplaced copper cannot pass the live comparison."""
import json
from pathlib import Path
import sys
import unittest

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE / "scenarios"))
import explorer_priority as replay  # noqa: E402

EVIDENCE = HERE.parents[1] / "docs/evidence/explorer-priority-232"


class ExplorerPriorityTest(unittest.TestCase):
    def setUp(self):
        self.steps = json.loads((EVIDENCE / "trial.json").read_text(encoding="utf-8"))
        self.by_name = {r["stage"]: r for r in self.steps}

    def reject(self, reason):
        with self.assertRaisesRegex(SystemExit, reason):
            replay.verify_trial(self.steps)

    def test_competing_viewers(self):
        replay.verify_trial(self.steps)

    def test_control_does_not_show_a_station_edit(self):
        control = json.loads((EVIDENCE / "control.json").read_text(encoding="utf-8"))
        replay.verify_trial(control, control=True)
        with self.assertRaisesRegex(SystemExit, "in order"):
            replay.verify_trial(control)

    def test_cancel_cannot_write(self):
        self.by_name["cancelled"]["rule"] = self.by_name["changed"]["rule"]
        self.reject("Unexpected setting")

    def test_drafts_do_not_commit(self):
        self.by_name["drafts"]["rule"] = self.by_name["changed"]["rule"]
        self.reject("Unexpected setting")

    def test_round_robin_would_confuse_the_ordering_check(self):
        for row in self.steps:
            row["ports"] = row["ports"].replace("RoundRobin: 0b", "RoundRobin: 1b")
        self.reject("fixed-order")

    def test_flipped_priority_cannot_change_extraction(self):
        changed = self.by_name["changed"]
        changed["rule"] = changed["rule"].replace("ExtractChannel: 11b", "ExtractChannel: 12b")
        self.reject("Unexpected setting")

    def test_same_total_wrong_first_buyer(self):
        low = self.by_name["low"]
        low["selected"], low["other"] = low["other"], low["selected"]
        self.reject("misdirected")

    def test_duplicate_stock(self):
        self.by_name["high"]["other"] = self.by_name["fallback"]["other"]
        self.reject("duplicated")

    def test_fallback_requires_full_preferred_output(self):
        self.by_name["full"]["selected"] = self.by_name["high"]["selected"]
        self.reject("stock")

    def test_read_before_last_batch(self):
        self.by_name["fallback"]["stock"] = self.by_name["fallback"]["tick"] + 1
        self.reject("overlapping")


if __name__ == "__main__":
    unittest.main()
