"""Adversarial checks at the one-file boundary. Never open an installation or world."""

from concurrent.futures import ThreadPoolExecutor
from contextlib import closing
from dataclasses import replace
from pathlib import Path
import sqlite3
import subprocess
import sys
from tempfile import TemporaryDirectory
from threading import Barrier
from unittest import TestCase
from unittest.mock import patch

from scripts.k1.book import Book, MINUTE, OWNER, RECEIVER, Plan, Refused, State
from scripts.k1.replay import CROSSING, DEADLINES, forecast, run


class LedgerTests(TestCase):
    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)

    def create(self, plan=CROSSING["pass"]):
        book = Book(self.root / plan.name, plan)
        self.addCleanup(book.close)
        return book

    def rejected(self, book, command, *args, **kwargs):
        before = book.snapshot().encode()
        with self.assertRaises(Refused):
            command(*args, **kwargs)
        self.assertEqual(before, book.snapshot().encode())

    def test_access_identity_and_stale_offer(self):
        book = self.create()
        first = book.snapshot().quote(OWNER)
        self.rejected(book, forecast, book, "stranger")
        self.rejected(book, book.dispatch, "stranger", first)
        for field, bad in dict(source=2, destination=2, order=2, grant=2, book="other", fee=0, amount=32,
                               route="pass", trip="other", owner="thief", receiver="stranger", due=0).items():
            self.rejected(book, book.dispatch, OWNER, replace(first, **{field: bad}))
        book.advance(10 * MINUTE)
        self.rejected(book, book.dispatch, OWNER, first)
        self.rejected(book, book.stop, OWNER, first.revision, "recall")
        self.rejected(book, book.stop, "stranger", book.snapshot().revision, "revoked")
        book.dispatch(OWNER, book.snapshot().quote(OWNER))
        self.assertEqual(48, book.snapshot().home)
        self.assertEqual(2, book.snapshot().stamps)

    def test_terminal_replacement_or_order_edit_before_commit(self):
        for reason in ("source replaced", "replaced", "unsigned", "foreign"):
            with self.subTest(reason=reason):
                book = self.create(Plan(reason))
                before = book.snapshot()
                offer = before.quote(OWNER)
                book.stop(OWNER, before.revision, reason)
                self.rejected(book, book.dispatch, OWNER, offer)
                state = book.snapshot()
                self.assertNotEqual((offer.source, offer.destination), (state.source, state.destination))
                self.assertEqual((64, 4, 0, {}), (state.home, state.stamps, state.booked(), state.trips))
        book = self.create()
        quote = book.snapshot().quote(OWNER)
        book.revise(OWNER, quote.revision)
        fresh = book.snapshot().quote(OWNER)
        self.rejected(book, book.dispatch, OWNER, quote)
        self.rejected(book, book.dispatch, OWNER, replace(fresh, order=quote.order))
        book.dispatch(OWNER, fresh)

    def test_denial_never_returns_a_previous_reading_or_loads_balances(self):
        for room in (0, 48):
            book = self.create(Plan(f"visible-{room}", room=room))
            if room:
                book.dispatch(OWNER, book.snapshot().quote(OWNER))
                book.advance(5 * MINUTE)
            allowed = forecast(book, OWNER)
            self.assertEqual(16 if room else 0, allowed["confirmed"])
            if not room:
                self.assertEqual("capacity", allowed["shortfall"]["reason"])
            book.stop(OWNER, book.snapshot().revision, "revoked")
            before = book.snapshot().encode()
            with patch.object(State, "decode", side_effect=AssertionError("read private payload")):
                for actor in (OWNER, "stranger"):
                    with self.assertRaisesRegex(Refused, "^access denied$"):
                        forecast(book, actor)
            self.assertEqual(before, book.snapshot().encode())
        cold = self.create(Plan("cold", observed=False))
        self.assertEqual({"status": "unknown"}, forecast(cold, OWNER))
        self.assertEqual(48, run(cold)["west"])  # A missing reading does not stop the service.

    def test_booking_is_exclusive_and_released_once(self):
        book = self.create(Plan("one", room=16))
        offer = book.snapshot().quote(OWNER)
        self.rejected(book, book.receive, RECEIVER, offer)
        book.dispatch(OWNER, offer)
        self.rejected(book, book.dispatch, OWNER, offer)
        self.rejected(book, book.receive, RECEIVER, offer)
        book.advance(5 * MINUTE, service=False)
        self.rejected(book, book.receive, "thief", offer)
        self.rejected(book, book.receive, RECEIVER, replace(offer, destination=42))
        book.advance(10 * MINUTE, budget=0)
        self.assertEqual((0, 16), (book.snapshot().received, book.snapshot().booked()))
        self.rejected(book, book.receive, RECEIVER, offer)
        with self.assertRaisesRegex(Refused, "capacity"):
            book.snapshot().quote(OWNER)
        book.advance(10 * MINUTE + 1)
        self.assertEqual(10 * MINUTE + 1, book.snapshot().trips[offer.trip].arrived)
        self.assertEqual((16, 0), (book.snapshot().received, book.snapshot().booked()))
        self.rejected(book, book.receive, RECEIVER, offer)
        book.advance(20 * MINUTE)
        with self.assertRaisesRegex(Refused, "capacity"):
            book.snapshot().quote(OWNER)

    def test_no_room_or_no_postage_and_missed_departure(self):
        for plan, error in [(Plan("empty", room=0), "capacity"), (Plan("free", stamps=0), "postage")]:
            book = self.create(plan)
            with self.assertRaisesRegex(Refused, error):
                book.snapshot().quote(OWNER)
            self.assertEqual((64, plan.stamps, {}), (book.snapshot().home, book.snapshot().stamps, book.snapshot().trips))
        missed = self.create()
        missed.advance(1)
        with self.assertRaisesRegex(Refused, "missed"):
            missed.snapshot().quote(OWNER)
        result = run(missed)
        self.assertEqual((32, 3), (result["west"], result["spent"]))
        self.assertEqual("missed departure", result["shortfall"]["reason"])

    def test_missed_departure_leaves_nothing_to_recall(self):
        book = self.create(CROSSING["recall"])
        book.dispatch(OWNER, book.snapshot().quote(OWNER))
        book.advance(11 * MINUTE)
        before = book.snapshot().encode()
        view = forecast(book, OWNER)
        self.assertEqual(before, book.snapshot().encode())
        self.assertEqual((32, "missed departure"), (view["projected_total"], view["shortfall"]["reason"]))
        report = run(book)
        self.assertEqual((32, 0, 2), (report["west"], report["held"], report["spent"]))

    def test_revocation_replacement_denial_and_recall_retain_original_rights(self):
        for reason in ("revoked", "replaced", "source replaced", "denied", "disputed", "recall"):
            with self.subTest(reason=reason):
                book = self.create(Plan(reason))
                paid = book.snapshot().quote(OWNER)
                book.dispatch(OWNER, paid)
                rev = book.snapshot().revision
                book.stop(OWNER, rev, reason)
                self.rejected(book, book.stop, OWNER, rev, reason)
                book.advance(5 * MINUTE)
                self.rejected(book, book.receive, RECEIVER, paid)
                self.rejected(book, book.dispatch, OWNER, paid)
                if reason in ("replaced", "source replaced"):
                    self.assertEqual({"status": "replaced"}, forecast(book, OWNER))
                elif reason != "recall":
                    self.rejected(book, forecast, book, OWNER)
                with closing(Book(self.root / reason)) as second:
                    self.rejected(second, second.receive, RECEIVER, paid)
                    state = second.snapshot()
                    self.assertEqual((48, 3, 16, 0, 0), (state.home, state.stamps, state.held,
                                                            state.received, state.booked()))
                    self.assertEqual(paid, state.trips[paid.trip].paid)
                    self.assertEqual(reason, state.trips[paid.trip].held)

    def test_grant_renewal_never_revives_old_cargo_or_offers(self):
        book = self.create()
        original = book.snapshot().quote(OWNER)
        book.dispatch(OWNER, original)
        book.stop(OWNER, book.snapshot().revision, "revoked")
        rev = book.snapshot().revision
        self.rejected(book, book.restore, OWNER, rev - 1)
        self.rejected(book, book.restore, "stranger", rev)
        book.restore(OWNER, rev)
        book.advance(10 * MINUTE)
        self.rejected(book, book.receive, RECEIVER, original)
        current = book.snapshot().quote(OWNER)
        self.assertEqual(3, current.grant)
        self.rejected(book, book.dispatch, OWNER, replace(current, grant=1))
        book.dispatch(OWNER, current)
        book.advance(20 * MINUTE)
        self.assertEqual((16, 16, 32), (book.snapshot().held, book.snapshot().received, book.snapshot().home))

    def test_last_load_serializes_two_independent_writers(self):
        plan = Plan("last", stock=32, second_order=True)
        book = self.create(plan)
        barrier = Barrier(2)

        def try_last_load(second):
            with closing(Book(self.root / plan.name)) as other:
                offer = other.snapshot().quote(OWNER, second=second)
                barrier.wait(timeout=10)
                try:
                    other.dispatch(OWNER, offer)
                except Refused:
                    with self.assertRaisesRegex(Refused, "reserve"):
                        other.snapshot().quote(OWNER, second=second)
                    return None
                return offer.trip

        with ThreadPoolExecutor(max_workers=2) as writers:
            results = list(writers.map(try_last_load, (False, True)))
        self.assertEqual(1, results.count(None))
        pending = book.snapshot()
        self.assertEqual(set(results) - {None}, pending.trips.keys())
        self.assertEqual((16, 3, 16, 0), (pending.home, pending.stamps, pending.booked(), pending.received))
        book.advance(5 * MINUTE)
        self.assertEqual((16, 16, 0), (book.snapshot().home, book.snapshot().received, book.snapshot().booked()))

    def test_tick_budget_is_not_a_catchup_or_a_visit(self):
        book = self.create(DEADLINES["late"])
        # Force three paid final legs to wait at one due tick.
        for minute in (0, 30, 60):
            if minute:
                book.advance(minute * MINUTE)
            book.dispatch(OWNER, book.snapshot().quote(OWNER))
            for offset in (5, 8, 11, 14, 17):
                book.advance((minute + offset) * MINUTE)
            book.dispatch(OWNER, book.snapshot().quote(OWNER, outbound=True))
        book.advance(90 * MINUTE, budget=1)
        self.assertEqual((16, 32), (book.snapshot().received, book.snapshot().booked()))
        before = book.snapshot().encode()
        with closing(Book(self.root / "late")) as reopened:
            with patch("time.time", return_value=10**12):
                for _ in range(3):
                    forecast(reopened, OWNER)
            self.assertEqual(before, reopened.snapshot().encode())
        self.rejected(book, book.advance, 90 * MINUTE)
        self.rejected(book, book.advance, 90 * MINUTE - 1)
        self.rejected(book, book.advance, 90 * MINUTE + 1, budget=4)
        for tick, count in ((108001, 32), (108002, 48)):
            book.advance(tick, budget=1)
            self.assertEqual(count, book.snapshot().received)

    def test_late_mason_never_earns_elapsed_shifts(self):
        book = self.create(DEADLINES["continuous"])
        book.dispatch(OWNER, book.snapshot().quote(OWNER))
        book.advance(60 * MINUTE)
        self.assertEqual((16, 0), (book.snapshot().stone, book.snapshot().worked))
        book.advance(90 * MINUTE)
        self.assertEqual((12, 4, 1), (book.snapshot().stone, book.snapshot().bricks, book.snapshot().worked))
        state = book.snapshot()
        book.stop(OWNER, state.revision, "revoked")
        book.advance(100 * MINUTE)
        self.assertEqual((12, 4, 1), (book.snapshot().stone, book.snapshot().bricks, book.snapshot().worked))

    def test_interruption_between_debit_and_booking_is_invisible(self):
        book = self.create()
        offer = book.snapshot().quote(OWNER)
        before = book.snapshot().encode()
        with patch("scripts.k1.book.Trip", side_effect=InterruptedError):
            with self.assertRaises(InterruptedError):
                book.dispatch(OWNER, offer)
        self.assertEqual(before, book.snapshot().encode())
        with closing(Book(self.root / "pass")) as reopened:
            self.assertEqual(before, reopened.snapshot().encode())
            reopened.dispatch(OWNER, offer)
        self.assertEqual((48, 3, 16), (book.snapshot().home, book.snapshot().stamps, book.snapshot().booked()))

    def test_process_exit_at_sql_write_and_after_commit(self):
        # Terminate just after SQLite has changed its row but before it can commit.
        # A second child exits immediately *after* commit, without acknowledging the caller.
        child = """
import os, sys
from scripts.k1.book import Book, MINUTE, OWNER
b = Book(sys.argv[1])
if sys.argv[2] == "before":
    b.db.create_function("cut_power", 0, lambda: os._exit(71))
    b.db.execute("CREATE TEMP TRIGGER cut AFTER UPDATE ON ledger BEGIN SELECT cut_power(); END")
if sys.argv[3] == "dispatch":
    b.dispatch(OWNER, b.snapshot().quote(OWNER))
else:
    b.advance(5 * MINUTE)
os._exit(72)
"""
        path = self.root / "pass"
        with closing(Book(path, CROSSING["pass"])) as book:
            offer = book.snapshot().quote(OWNER)
        for command in ("dispatch", "receipt"):
            with closing(Book(path)) as book:
                before = book.snapshot().encode()
            for cut, code in (("before", 71), ("after", 72)):
                child_run = subprocess.run([sys.executable, "-c", child, str(path), cut, command],
                                           cwd=Path(__file__).resolve().parents[2], timeout=20)
                self.assertEqual(code, child_run.returncode)
                with closing(Book(path)) as reopened:
                    state = reopened.snapshot()
                    if cut == "before":
                        self.assertEqual(before, state.encode())
                    else:
                        self.rejected(reopened, reopened.dispatch, OWNER, offer)
                        self.rejected(reopened, reopened.receive, RECEIVER, offer)
                        self.assertEqual((48, 3, 1), (state.home, state.stamps, len(state.trips)))
                        self.assertEqual((16, 0) if command == "dispatch" else (0, 16),
                                         (state.booked(), state.received))

    def test_unbalanced_storage_fails_closed(self):
        book = self.create()
        book.db.execute("""UPDATE ledger SET payload=replace(payload, '"home": 64', '"home": 80')""")
        with self.assertRaisesRegex(ValueError, "unbalanced"):
            book.advance(1)
        with self.assertRaises(sqlite3.OperationalError):
            Book(self.root / "pass", Plan("replacement"))
