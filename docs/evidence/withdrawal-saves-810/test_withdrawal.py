"""Expected states and counts, independent of the withdrawal implementation."""

import json
import unittest

from replay import RECIPIENT, TABLE, cases, fresh


class IndependentSaves(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        matrix = list(cases())
        cls.rows = {row["case"]: row for row in matrix}
        if len(matrix) != len(cls.rows):
            raise AssertionError("duplicate scenario")

    def settled(self, row, owner="A", used=0):
        self.assertEqual((row["table"], row["owner"], row["status"]), (67, owner, "settled"))
        self.assertEqual((row["ids"], row["delivered"], row["output"], row["used"]),
                         (owner, 1, 1 - used, used))

    def test_control_has_two_outputs_for_one_debit(self):
        cuts = {
            "before-delivery": "68/-/free/-/0",
            "after-delivery": "68/-/free/A/1",
            "before-settlement": "68/-/free/A/1",
            "after-settlement": "67/A/settled/A/1",
        }
        for cut, expected in cuts.items():
            for order in ("AB", "BA"):
                with self.subTest(cut=cut, order=order):
                    row = self.rows[f"control:{cut}:{order}"]
                    self.assertEqual(row["at_cut"], expected)
                    if cut in ("after-delivery", "before-settlement") and order == "BA":
                        self.assertEqual((row["table"], row["ids"], row["output"], row["delivered"]),
                                         (67, "AB", 2, 2))
                    else:
                        self.settled(row, "A" if cut == "after-settlement" else order[0])

    def test_every_write_and_both_contenders(self):
        cuts = {
            "before-debit": "68/-/free/-/0",
            "after-debit": "67/A/pending/-/0",
            "before-delivery": "67/A/pending/-/0",
            "after-delivery": "67/A/pending/A/1",
            "before-settlement": "67/A/pending/A/1",
            "after-settlement": "67/A/settled/A/1",
            "before-use": "67/A/pending/A/1",
            "after-use": "67/A/pending/A/0",
        }
        for cut, expected in cuts.items():
            for order in ("AB", "BA"):
                with self.subTest(cut=cut, order=order):
                    row = self.rows[f"take:{cut}:{order}"]
                    self.assertEqual(row["at_cut"], expected)
                    winner = order[0] if cut == "before-debit" else "A"
                    self.settled(row, winner, int(cut == "after-use"))
                    self.assertEqual(row["attempts"].split(), [
                        k + ("=settled" if k == winner else "=sealed") for k in order])

    def test_lost_reply_retries_finish_even_after_use(self):
        for status in ("available", "used"):
            row = self.rows["reply:" + status]
            self.assertTrue(row["attempts"].startswith("no-reply"))
            self.assertTrue(row["attempts"].endswith("B=sealed A=settled A=settled"))
            self.settled(row, used=int(status == "used"))

    def test_slow_writer_never_exposes_a_staged_record(self):
        for write in ("debit", "delivery", "settlement", "use"):
            row = self.rows["delay:" + write]
            self.assertEqual(row["at_cut"], self.rows[f"take:before-{write}:AB"]["at_cut"])
            self.assertEqual(row["attempts"], "A=sealed B=sealed A=settled B=sealed")
            self.settled(row, used=int(write == "use"))

    def test_exact_records_can_unseal_without_regrant(self):
        for side in ("table", "recipient"):
            blocked = self.rows["missing:" + side]
            self.assertEqual(blocked["attempts"], "B=sealed A=sealed")
            self.assertEqual((blocked["delivered"], blocked["used"], blocked["output"]), (1, 1, 0))
            restored = self.rows["returned:" + side]
            self.assertEqual(restored["attempts"], "B=sealed A=settled")
            self.settled(restored, used=1)

    def test_identical_recovery_inputs_require_opposite_answers(self):
        for case, previous in (("unsent", 0), ("spent-then-rewound", 1)):
            held = self.rows["uncertain:" + case]
            self.assertEqual(held["at_cut"], "67/A/pending/-/0")
            self.assertEqual(held["attempts"], "A=sealed B=sealed")
            self.assertEqual((held["status"], held["delivered"], held["used"], held["output"]),
                             ("pending", previous, previous, 0))
            replayed = self.rows["trust:" + case]
            self.assertEqual(replayed["attempts"], "A=settled B=sealed")
            self.assertEqual((replayed["delivered"], replayed["used"], replayed["output"]),
                             (previous + 1, previous, 1))

    def test_no_duplicate_output_or_second_debit_on_late_retry(self):
        with fresh() as t:
            self.assertEqual(t.run(), "settled")
            self.assertEqual(t.run(action="use"), "used")
            saved = t.pair()
            for token in "ABBA":
                self.assertEqual(t.run(token), "settled" if token == "A" else "sealed")
            self.assertEqual(t.pair(), saved)
            self.assertEqual((t.delivered, t.used, t.last), (1, 1, 0))

    def test_foreign_receipt_or_wrong_debit_does_not_unseal(self):
        for side in (TABLE, RECIPIENT):
            with fresh() as t:
                self.assertEqual(t.run(fault="lost-reply"), "no-reply")
                path = t.root / side
                state = json.loads(path.read_bytes())
                if side == TABLE:
                    state["quantity"] = 66
                else:
                    state["received"] = ["unrelated"]
                path.write_text(json.dumps(state))
                saved = t.pair()
                self.assertEqual(t.run(), "sealed")
                self.assertEqual(t.pair(), saved)


if __name__ == "__main__":
    unittest.main()
