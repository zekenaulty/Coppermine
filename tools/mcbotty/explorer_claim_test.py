"""Use the real #232 claim receipts to reject misleading access and delivery results."""
import json
from pathlib import Path
import sys
import unittest

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE / "scenarios"))
import explorer_claim as claim  # noqa: E402

EVIDENCE = HERE.parents[1] / "docs/evidence/explorer-clipboard-232/claim/trial.json"


class ExplorerClaimTest(unittest.TestCase):
    def setUp(self):
        self.trial = json.loads(EVIDENCE.read_text(encoding="utf-8"))
        self.steps = {row["step"]: row for row in self.trial["party"]}
        self.stock = {row["stage"]: row for row in self.trial["stock"]}

    def reject(self, expected):
        with self.assertRaisesRegex(SystemExit, expected):
            claim.verify(self.trial)

    def test_observed_claim_and_release(self):
        claim.verify(self.trial)

    def test_claim_preceded_preview(self):
        self.trial["denied"]["preview"] = self.steps["claim"]["before"] + 1
        self.reject("Claim change outside")

    def test_claimed_more_than_one_chunk(self):
        self.steps["claim"]["reply"] = "Claimed chunks: 10"
        self.reject("claim lifetime")

    def test_interaction_never_revoked(self):
        self.steps["check-hide"]["reply"] = "Block Interact Mode = public"
        self.reject("inspection controls")

    def test_duplicate_release(self):
        self.trial["party"].insert(-1, self.steps["release"])
        self.reject("party command")

    def test_party_not_left(self):
        self.trial["party"].pop()
        self.reject("party command")

    def test_reversed_last_command(self):
        leave = self.steps["leave"]
        leave["after"] = leave["before"] - 1
        self.reject("party command")

    def test_tracking_gap_while_loaded(self):
        self.trial["server"][2]["state"].update(tracked=False, pending=True)
        self.reject("tracking change")

    def test_client_lost_the_buyer(self):
        self.trial["client"].append(dict(phase="unload"))
        self.reject("tracking change")

    def test_denied_write_cannot_move_stock(self):
        self.stock["refused"]["supply"] = self.stock["received"]["supply"]
        self.reject("Inventory mismatch")

    def test_fresh_priority_cannot_also_change_routing(self):
        row = self.stock["saved"]
        row["rule"] = row["rule"].replace("Rule: 3", "RoundRobin: 0b, Rule: 3")
        self.reject("Unexpected settings")


if __name__ == "__main__":
    unittest.main()
