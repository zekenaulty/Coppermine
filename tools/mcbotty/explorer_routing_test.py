"""#232 Check the paid turn, independent routing edits and actual deliveries across restart."""
import json
from pathlib import Path
import sys
import unittest

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE / "scenarios"))
import explorer_routing as replay  # noqa: E402

EVIDENCE = HERE.parents[1] / "docs/evidence/explorer-routing-232"


class ExplorerRoutingTest(unittest.TestCase):
    def setUp(self):
        self.steps = json.loads((EVIDENCE / "trial.json").read_text(encoding="utf-8"))
        self.by_name = {r["stage"]: r for r in self.steps}

    def reject(self):
        with self.assertRaises(SystemExit):
            replay.verify_trial(self.steps)

    def test_live_routing_and_restart(self):
        replay.verify_trial(self.steps)

    def test_missing_final_save(self):
        self.steps.pop()
        self.reject()

    def test_delivery_before_loading_stock(self):
        self.by_name["nearest-1"]["tick"] = self.by_name["nearest-load"]["tick"] - 1
        self.reject()

    def test_paid_during_preview_needs_one_interval(self):
        self.by_name["paid"]["tick"] = self.by_name["proposals"]["tick"]
        self.reject()

    def test_lost_freeze_reply_still_attempts_to_resume(self):
        calls = []

        def command(name):
            calls.append(name)
            if name == "tick freeze":
                raise TimeoutError
            return "running"

        with self.assertRaises(TimeoutError), replay.paused(command):
            self.fail("Entered without a confirmed freeze")
        self.assertEqual(calls, ["tick freeze", "tick unfreeze"])

    def test_preview_cannot_switch_to_nearest(self):
        self.by_name["proposals"]["item"]["ports"][0]["RoundRobin"] = 0
        self.reject()

    def test_item_apply_cannot_change_fluid_routing(self):
        self.by_name["item-nearest"]["fluid"]["ports"][0]["RoundRobin"] = 0
        self.reject()

    def test_apply_cannot_rewind_the_turn_paid_during_preview(self):
        self.by_name["item-nearest"]["item"]["ports"][0].pop("Cursor")
        self.reject()

    def test_nearest_cannot_spend_a_rotating_turn(self):
        self.by_name["nearest-1"]["fluid"]["ports"][0]["Cursor"] = 2
        self.reject()

    def test_cold_save_must_retain_nearest(self):
        self.by_name["cold"]["fluid"]["ports"][0].pop("RoundRobin")
        self.reject()

    def test_restored_source_must_retain_its_odd_turn(self):
        self.by_name["restored"]["item"]["ports"][0].pop("Cursor")
        self.reject()

    def test_resumed_turn_must_pay_far_even_if_totals_match(self):
        stocks = self.by_name["resume-1"]["item"]["stocks"]
        stocks[1], stocks[2] = stocks[1] + stocks[2], 0
        self.reject()

    def test_lost_fluid(self):
        self.by_name["resume-3"]["fluid"]["stocks"][2] -= 1
        self.reject()

    def test_receiver_priority_cannot_change(self):
        far = self.by_name["rotating"]["fluid"]["ports"][2]
        far["Priority"] = far.get("Priority", 0) + 1
        self.reject()

    def test_negative_source_cannot_pay_a_surplus(self):
        stocks = self.by_name["stopped"]["item"]["stocks"]
        stocks[0] -= 1
        stocks[1] += 1
        self.reject()


if __name__ == "__main__":
    unittest.main()
