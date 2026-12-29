"""External expectations for #812. Neither the runner nor the book reads these examples."""

from contextlib import closing
import json
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest import TestCase

from scripts.k1.book import Book, MINUTE, OWNER
from scripts.k1.replay import CROSSING, DEADLINES, forecast, run


class ReferenceTests(TestCase):
    def test_reference_traces_with_and_without_visits(self):
        expected = json.loads(Path(__file__).with_name("expected.json").read_text())
        for group, plans in (("crossing", CROSSING), ("deadlines", DEADLINES)):
            self.assertEqual(plans.keys(), expected[group].keys())
            for name, plan in plans.items():
                with self.subTest(name=name), TemporaryDirectory() as root:
                    path = Path(root) / "quiet"
                    with closing(Book(path, plan)) as quiet:
                        before = quiet.snapshot().encode()
                        view = forecast(quiet, OWNER)
                        self.assertEqual(before, quiet.snapshot().encode())
                        trace = run(quiet)
                        final = quiet.snapshot().encode()
                    with closing(Book(path)) as reopened:
                        self.assertEqual(final, reopened.snapshot().encode())
                    with closing(Book(Path(root) / "visited", plan)) as visited:
                        self.assertEqual(trace, run(visited, visits=True))
                        self.assertEqual(final, visited.snapshot().encode())
                    for field, value in expected[group][name].items():
                        self.assertEqual(value, trace[field], field)
                    self.assertEqual(trace["west"], view["projected_total"])
                    self.assertEqual(trace["shortfall"], view["shortfall"])
                    self.assertEqual(0, trace["booked"])

    def test_explain_first_miss(self):
        cases = [
            (CROSSING["wait"], 30, 16, "ford closed"),
            (CROSSING["room24"], 30, 24, "capacity"),
            (CROSSING["recall"], 30, 32, "recall"),
            (CROSSING["three"], 30, 16, "postage"),
            (DEADLINES["late"], 25, 16, "late receipt"),
            (DEADLINES["ten_shifts"], 85, 16, "shifts"),
            (DEADLINES["five_fees"], 85, 16, "postage"),
        ]
        for plan, due, missing, reason in cases:
            with self.subTest(name=plan.name), TemporaryDirectory() as root:
                with closing(Book(Path(root) / "order", plan)) as book:
                    gap = forecast(book, OWNER)["shortfall"]
                self.assertEqual((due, missing, reason), (gap["minute"], gap["missing"], gap["reason"]))
                self.assertTrue(gap["remedy"])

    def test_paid_expected_and_booked_are_one_commitment(self):
        with TemporaryDirectory() as root, closing(Book(Path(root) / "a", CROSSING["pass"])) as book:
            book.dispatch(OWNER, book.snapshot().quote(OWNER))
            book.advance(5 * MINUTE)
            book.advance(10 * MINUTE)
            book.dispatch(OWNER, book.snapshot().quote(OWNER))
            before = book.snapshot().encode()
            self.assertEqual(dict(tick=12000, confirmed=16, expected_paid=16, booked=16,
                                  projected_total=48, shortfall=None), forecast(book, OWNER))
            self.assertEqual(before, book.snapshot().encode())
