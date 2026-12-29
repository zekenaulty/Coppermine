"""Sanity checks and deliberately wrong observations for the independent K2 oracle."""

from pathlib import Path
import runpy
import unittest


cases = runpy.run_path(str(Path(__file__).with_name("cases.py")))
expected = cases["EXPECTED"]
check_stock = cases["check_stock"]


class RightsControls(unittest.TestCase):
    def test_counts_and_space_have_separate_units(self):
        for phase, s in expected.items():
            with self.subTest(phase=phase):
                self.assertEqual(s.north + s.transit + s.intake + s.local + s.spent + s.held, 64)
                self.assertEqual(s.booked + s.intake + s.local + s.free, 16)
                self.assertEqual(s.received, s.intake + s.local + s.spent)
                self.assertEqual(s.stamps, 4 if phase == "start" else 3)
                check_stock(phase, **s._asdict())

    def test_timely_credit_survives_consumption(self):
        for phase in ("arrived", "local", "spent12", "spent16"):
            s = expected[phase]
            self.assertEqual((s.received, s.received_at), (16, 6000))
        self.assertEqual(expected["spent12"].free - expected["local"].free, 12)
        quote = cases["check_demand_eight"]
        quote(available=4, covered=4, missing=4)
        with self.assertRaises(AssertionError):
            quote(available=16, covered=8, missing=0)

    def test_misleading_totals(self):
        # These all account for 64 stone. Each still violates a separate obligation.
        for phase, change in (
            ("paid", dict(booked=0, free=16)),
            ("local", dict(free=16)),
            ("spent12", dict(received=4)),
            ("spent12", dict(received_at=6001)),
            ("spent12", dict(local=0, spent=16, free=16)),
            ("held", dict(held_for="Westgate")),
            ("released", dict(stamps=4)),
        ):
            with self.subTest(phase=phase, change=change):
                wrong = expected[phase]._replace(**change)
                with self.assertRaises(AssertionError):
                    check_stock(phase, **wrong._asdict())

    def test_rights_and_freshness_are_independent_of_stock(self):
        accepted = [p for p in cases["PROBES"] if p.before != p.after]
        self.assertEqual([(p.actor, p.action, p.amount) for p in accepted], [
            ("Westgate", "withdraw", 0), ("Westgate", "spend", 12),
            ("Westgate", "spend", 4), ("Northbank", "release", 0)])
        for p in cases["PROBES"]:
            self.assertIn(p.after, expected)
            if p.token_from != p.before:
                self.assertEqual(p.before, p.after)
        # A stale spend can conserve both stock and space while spending twice.
        with self.assertRaises(AssertionError):
            check_stock("spent12", **expected["spent16"]._asdict())
        with self.assertRaises(AssertionError):
            check_stock("arrived", **expected["local"]._asdict())

    def test_denial_must_match_a_fixed_public_reply(self):
        check = cases["check_denied"]
        denied = b'{"status":"denied"}'
        check(denied, denied, denied)
        for leak in (b'{"status":"denied","available":4}', b'{"token":"old"}', b'"full"'):
            with self.assertRaises(AssertionError):
                check(denied, denied, leak)
            with self.assertRaises(AssertionError):
                check(denied, leak, leak)  # Two identical leaks are still leaks.


if __name__ == "__main__":
    unittest.main()
