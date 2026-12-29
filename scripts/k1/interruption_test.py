"""Run Foldsmith's independent event sequences against real committed fixture images."""

from dataclasses import replace
from pathlib import Path
import runpy
from tempfile import TemporaryDirectory
from unittest import TestCase

from scripts.k1.book import Book, OWNER, RECEIVER, Plan, Quote, Refused
from scripts.k1.replay import forecast

ORACLE = runpy.run_path(str(Path(__file__).resolve().parents[2] / "docs/evidence/freight-replay-812/replay_cases.py"))
KEYS = {"a": "load-0", "b": "load-1", "c": "second-0"}


def observe(state):
    names = {value: key for key, value in KEYS.items()}
    records = []
    for key, trip in state.trips.items():
        q = trip.paid
        if q.amount != 16 or q.owner != OWNER or q.receiver != RECEIVER:
            raise AssertionError("changed amount or rights")
        phase = "outbound" if trip.pending else "held" if trip.held else "received"
        rights = q.receiver if trip.arrived is not None else q.owner
        records.append(ORACLE["Lot"](names[key], q.due, q.fee, phase, rights.removesuffix(" guild")))
    transit = sum(t.paid.amount for t in state.trips.values() if t.pending)
    return state.now, ORACLE["Frame"](state.home, state.stamps, state.booked(), transit,
                                     state.received, state.held, tuple(records), state.grant)


class InterruptionTests(TestCase):
    def test_against_independent_observations(self):
        total = 0
        for name, (room, steps) in ORACLE["CASES"].items():
            with self.subTest(case=name), TemporaryDirectory() as directory:
                plan = Plan(name, room=room, whole_loads=True, second_order=True,
                            stock=32 if name.startswith("last ") else 64,
                            stamps=1 if name == "one stamp for pass" else 4)
                path = Path(directory) / "order.sqlite"
                book = Book(path, plan)
                offers, observations = {}, []
                try:
                    for step in steps:
                        if book.snapshot().now != step.tick:
                            book.advance(step.tick, service=False)
                        event, _, key = step.event.rpartition(" ")
                        before = path.read_bytes()
                        unchanged = False
                        try:
                            if event in ("quote", "fresh"):
                                offers[key] = book.snapshot().quote(OWNER, second=key == "c")
                                if event == "fresh":
                                    book.dispatch(OWNER, offers[key])
                                else:
                                    unchanged = True
                            elif event == "send":
                                book.dispatch(OWNER, offers[key])
                            elif event == "change payload":
                                book.dispatch(OWNER, replace(offers[key], amount=8))
                                self.fail("accepted altered retry")
                            elif event == "due":
                                # Even an unknown callback addresses its own key, never the next due load.
                                original = offers.get(key) or Quote(name, 0, 1, 1, 1, 1, OWNER, RECEIVER,
                                                                    KEYS[key], "ford", 16, 1, 0, 6000)
                                book.receive(RECEIVER, original)
                            elif event == "recall":
                                book.stop(OWNER, book.snapshot().revision, "recall")
                            elif key == "revoke":
                                book.stop(OWNER, book.snapshot().revision, "revoked")
                            elif key == "restore":
                                book.restore(OWNER, book.snapshot().revision)
                            elif key == "restart":
                                book.close()
                                book = Book(path)
                                unchanged = True
                            elif key == "visit":
                                forecast(book, OWNER)
                                unchanged = True
                            else:
                                self.fail(f"unhandled event {step.event}")
                        except Refused:
                            unchanged = True
                        if unchanged:
                            self.assertEqual(before, path.read_bytes(), step.event)
                        observations.append(observe(book.snapshot()))
                finally:
                    book.close()
                ORACLE["verify"](name, observations)
                total += len(observations)
        self.assertEqual(total, 90)
