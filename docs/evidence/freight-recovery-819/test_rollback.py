"""A real K1 negative control. What would a rollback hide from the local book?"""

import runpy
import unittest
from contextlib import closing
from pathlib import Path
from tempfile import TemporaryDirectory


k1 = runpy.run_path(str(Path(__file__).resolve().parents[3] / "scripts/k1/book.py"))
Book, Plan, Refused, OWNER = (k1[k] for k in ("Book", "Plan", "Refused", "OWNER"))


class RollbackControl(unittest.TestCase):
    def test_two_valid_receipts_in_disagreeing_histories(self):
        # Keep the entire first receipt outside the rollback set. Only K1
        # fixture files in this test's private temporary directory participate.
        with TemporaryDirectory() as tmp:
            current, previous = (Path(tmp) / name for name in ("current", "previous"))
            plan = Plan("one remaining", stock=32, room=16, whole_loads=True, second_order=True)
            with closing(Book(current, plan)) as book:
                first = book.snapshot().quote(OWNER)
                other = book.snapshot().quote(OWNER, second=True)
            previous.write_bytes(current.read_bytes())

            with closing(Book(current)) as book:
                book.dispatch(OWNER, first)
                with self.assertRaises(Refused):
                    book.dispatch(OWNER, other)
                book.advance(6_000)
                acknowledgment = book.snapshot()

            # Reopen the earlier complete copy. All its local checks pass.
            # Unlike K2, K1 never consults the independently retained receipt.
            with closing(Book(previous)) as stale:
                self.assertEqual(stale.snapshot().quote(OWNER, second=True), other)
                stale.dispatch(OWNER, other)
                stale.advance(6_000)
            with closing(Book(previous)) as reopened:
                later = reopened.snapshot()
            for view, request in ((acknowledgment, first), (later, other)):
                view.audit()
                self.assertEqual((view.home, view.stamps, view.booked(), view.received), (16, 3, 0, 16))
                self.assertEqual(set(view.trips), {request.trip})
                self.assertEqual(view.trips[request.trip].arrived, 6_000)
            self.assertNotEqual(first.trip, other.trip)
            self.assertEqual(acknowledgment.received + later.received, 32)
            self.assertEqual(plan.stock - 16, 16)
