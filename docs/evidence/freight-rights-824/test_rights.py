"""Check the #824 oracle and its sensitivity, independently of the recovery implementation."""

from pathlib import Path
import runpy
import unittest

cases = runpy.run_path(str(Path(__file__).with_name("cases.py")))


class Expectations(unittest.TestCase):
    def test_counts_do_not_double_count_the_receipt(self):
        states = cases["STATES"]
        self.assertEqual(set(states), {"withdrawn", *(end for _, _, end in cases["ROUTES"]),
                                       *(p.after for p in cases["PROBES"])})
        for name, state in states.items():
            with self.subTest(state=name):
                consumed = [unit for _, _, _, unit in state.tiles]
                self.assertEqual(len(set(consumed)), len(consumed))
                if state.west != "ready":
                    self.assertEqual((None,) * 4, state[3:])
                    continue
                left = set(range(16)) - set(consumed)
                self.assertEqual(tuple(sorted(left)), state.units)
                self.assertEqual((len(left),) * 2, (state.local, state.available))
                self.assertEqual(len(consumed), state.room)
                self.assertEqual((min(len(left), 8), max(0, 8 - len(left))), state.demand8)

    def test_same_four_require_current_authority(self):
        valid = [p for p in cases["PROBES"] if p.before != p.after]
        self.assertEqual(["repaired", "returned"], [p.before for p in valid])
        for p in valid:
            self.assertEqual(("Westgate guild", (12, 13, 14, 15), "used"),
                             (p.actor, p.request["units"], p.after))
            self.assertEqual(1 if p.before == "repaired" else 3, p.request.get("access", 1))
        self.assertIn(("returned", cases["WEST"], cases["FINAL"], "returned"), cases["PROBES"])

    def test_full_denials_even_when_two_clients_agree(self):
        check = cases["check_hidden"]
        for state in cases["STATES"]:
            for actor in cases["OUTSIDERS"]:
                check(state, actor, cases["DENIED"], cases["DENIED"])
                leak = b'{"available":4,"error":"access denied"}'
                with self.assertRaises(AssertionError):
                    check(state, actor, leak, leak)
        for state in ("no-proof-0", "no-proof-A", "replaced"):
            check(state, cases["WEST"], cases["SEALED"], cases["SEALED"])
            with self.assertRaises(AssertionError):
                check(state, cases["WEST"], cases["SEALED"], b'{"status":"sealed","tick":6000}')
        with self.assertRaises(AssertionError):
            check("suspended", cases["WEST"], cases["SEALED"], cases["SEALED"])

    def test_equal_totals_can_pay_the_wrong_crew_or_units(self):
        check = cases["check_private"]
        control = dict(local=4, receipt=cases["RECEIPT"], tiles=cases["TWELVE"])
        check("repaired", **control)
        for wrong in (("other-ford", cases["WEST"], "A", 0), ("ford", cases["NORTH"], "A", 0),
                      ("ford", cases["WEST"], "B", 0), ("ford", cases["WEST"], "A", 12),
                      cases["TWELVE"][1]):
            with self.subTest(wrong=wrong), self.assertRaises(AssertionError):
                check("repaired", **{**control, "tiles": (wrong,) + cases["TWELVE"][1:]})
        for change in (dict(tiles=cases["TWELVE"] * 2), dict(local=16),
                       dict(receipt={**control["receipt"], "tick": 6001}),
                       dict(receipt={**control["receipt"], "timely": 4})):
            with self.assertRaises(AssertionError):
                check("repaired", **{**control, **change})

    def test_full_hold_and_four_of_eight_are_distinct(self):
        check = cases["check_ready"]
        quote = dict(units=(12, 13, 14, 15), available=4, room=12, timely=16, demand8=(4, 4))
        check("returned", cases["WEST"], **quote)
        for state, actor in (("returned", cases["NORTH"]), ("rewound", cases["WEST"]),
                             ("revoked", cases["WEST"])):
            with self.assertRaises(AssertionError):
                check(state, actor, **quote)
        for change in (dict(units=(11, 13, 14, 15)), dict(available=16), dict(room=4),
                       dict(timely=4), dict(demand8=(8, 0))):
            with self.assertRaises(AssertionError):
                check("returned", cases["WEST"], **{**quote, **change})
        check("used", cases["WEST"], units=(), available=0, room=16, timely=16, demand8=(0, 8))
