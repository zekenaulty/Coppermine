"""Check the independent cases and make sure broken traces fail the comparison."""

import unittest
from dataclasses import replace

from replay_cases import CASES, CREDIT, FORD, PAID, RECEIVED, REVOKED, STOP, verify


class ReplayTest(unittest.TestCase):
    def test_custody_at_every_step(self):
        for name, (room, steps) in CASES.items():
            initial = steps[0].expect
            last = {}
            for i, step in enumerate(steps):
                with self.subTest(case=name, index=i, event=step.event):
                    view = step.expect
                    self.assertEqual(view.stone(), initial.source)
                    self.assertGreaterEqual(view.source, 16)
                    self.assertGreaterEqual(view.wallet, 0)
                    self.assertEqual(view.wallet + sum(r.fee for r in view.records), initial.wallet)
                    self.assertEqual(view.booked, view.transit)
                    self.assertLessEqual(view.booked + view.west, room)
                    by_key = {r.key: r for r in view.records}
                    self.assertEqual(len(by_key), len(view.records))
                    self.assertTrue(last.keys() <= by_key.keys())
                    for state, amount in (("outbound", view.transit), ("held", view.recovery),
                                          ("received", view.west)):
                        self.assertEqual(amount, 16 * sum(r.state == state for r in view.records))
                    for key, lot in by_key.items():
                        self.assertEqual(lot.rights, "Westgate" if lot.state == "received" else "Northbank")
                        if lot.state == "received":
                            self.assertGreaterEqual(step.tick, lot.due)
                        if key in last:
                            previous = last[key]
                            if previous.state == "outbound":
                                self.assertEqual((lot.due, lot.fee), (previous.due, previous.fee))
                            else:
                                self.assertEqual(lot, previous)
                    last = by_key
                    if i:
                        self.assertGreaterEqual(step.tick, steps[i - 1].tick)
                        if step.event in ("restart", "visit"):
                            self.assertEqual(view, steps[i - 1].expect)
            verify(name, [(s.tick, s.expect) for s in steps])

    def test_balanced_replay_faults_fail(self):
        # Every mutant conserves 64 stone, including a double payment and a
        # fully funded duplicate load. Compare at the cut, even if it later heals.
        for name, index, tick, frame in (
            ("lost replies", 3, 0, replace(PAID, wallet=2)),
            ("lost replies", 3, 0, replace(PAID, source=32, wallet=2, booked=32, transit=32,
                                            records=(FORD, replace(FORD, key="a2")))),
            ("lost replies", 5, 0, replace(PAID, records=(replace(FORD, due=12_000),))),
            ("lost replies", 7, 6_000, RECEIVED),
            ("lost replies", 10, 6_000, replace(RECEIVED, booked=16)),
            ("lost replies", 12, 6_000, replace(RECEIVED, records=(replace(CREDIT, key="c"),))),
            ("revoke", 3, 5_999, replace(REVOKED, records=(replace(FORD, state="held", rights="Westgate"),))),
            ("revoke", 4, 6_000, replace(RECEIVED, grant=2)),
            ("stale grant", 6, 0, replace(PAID, grant=3)),
            ("recall at 12", 8, 24_000, replace(STOP, wallet=3)),
        ):
            with self.subTest(case=name, index=index, mutation=frame):
                self.assertEqual(frame.stone(), 64)
                trace = [(s.tick, s.expect) for s in CASES[name][1]]
                trace[index] = (tick, frame)
                with self.assertRaises(AssertionError):
                    verify(name, trace)

    def test_lost_or_extra_observations_fail(self):
        name = "24 room"
        trace = [(s.tick, s.expect) for s in CASES[name][1]]
        for altered in (trace[:-1], trace + trace[-1:]):
            with self.assertRaises(ValueError):
                verify(name, altered)
