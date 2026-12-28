"""The #232 buyer replay must reject plausible but inconclusive receipts."""
import json
from pathlib import Path
import sys
import unittest

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE / "scenarios"))
import explorer_unload as replay  # noqa: E402

EVIDENCE = HERE.parents[1] / "docs/evidence/explorer-clipboard-232/unload/trial.json"


class ExplorerUnloadTest(unittest.TestCase):
    def setUp(self):
        self.trial = json.loads(EVIDENCE.read_text(encoding="utf-8"))
        self.server = self.trial["server"]
        self.absent = self.trial["cases"][1]

    def reject(self, reason):
        with self.assertRaisesRegex(SystemExit, reason):
            replay.verify_trial(self.trial)

    def test_recorded_world(self):
        replay.verify_trial(self.trial)

    def test_client_drop_must_be_in_the_clipboard(self):
        self.trial["client"][self.absent["clientDrop"] - 1]["screen"] = ""
        self.reject("client drop")

    def test_client_already_reloaded_before_receipt(self):
        self.absent["clientHold"] += 1
        self.reject("callback before receipt")

    def test_return_control_requires_load_before_apply(self):
        self.trial["cases"][3]["clientApply"] -= 1
        self.reject("callback before receipt")

    def test_server_recovers_during_refusal(self):
        sample = next(r for r in self.server if self.absent["attempt"] < r["tick"] < self.absent["hold"])
        sample["state"]["target"] = True
        self.reject("before deliberate reentry")

    def test_loaded_control_must_stay_ticking(self):
        case = self.trial["cases"][0]
        sample = next(r for r in self.server if case["attempt"] < r["tick"] < case["hold"])
        sample["state"]["ticking"] = False
        self.reject("keep the buyer ticking")

    def test_full_chunk_miss_alone_is_not_eviction(self):
        self.server.remove(next(r for r in self.server if r["phase"] == "unload"))
        self.reject("eviction and return")

    def test_missing_heartbeat(self):
        self.server.remove(next(r for r in self.server if r["tick"] > self.absent["attempt"]
                                and r["samples"] % 80 == 0))
        self.reject("heartbeat")

    def test_refusal_cannot_also_change_the_rule(self):
        record = self.trial["stock"][2]
        record["rule"] = record["rule"].replace("Priority: 7", "Priority: 31")
        self.reject("Unexpected settings")

    def test_delivery_cannot_leave_copper_in_both_barrels(self):
        stock = self.trial["stock"]
        stock[-1]["supply"] = stock[0]["supply"]
        self.reject("Inventory mismatch")

    def test_timely_click_without_timely_inventory(self):
        reading = self.trial["delivery"]
        reading["arrived"] = reading["opened"] + 100
        self.reject("outside observation window")


if __name__ == "__main__":
    unittest.main()
