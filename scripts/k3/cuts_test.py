"""Feed real K3 observations to Foldsmith's independent cases and conditional races."""

from collections import defaultdict
from contextlib import closing
from dataclasses import replace
import json
from pathlib import Path
import runpy
from tempfile import TemporaryDirectory
from unittest import TestCase

from scripts.k1.book import RECEIVER
from scripts.k2.replay import snapshot, substitute
from scripts.k3 import consumer
from scripts.k3.contract import Request
from scripts.k3.replay import attempt, split_start, stop_at
from scripts.k3.trial import Trial

ORACLE = runpy.run_path(str(Path(__file__).resolve().parents[2] / "docs/evidence/consumer-cuts-824/expectations.py"))
A = Request("A", tuple(range(12)))
B = replace(A, key="B")


def benefits(path):
    """Use an observer connection, even while the consumer is unavailable to the client."""
    grouped = defaultdict(list)
    with closing(consumer.connect(path)) as db:
        for lot, unit, beneficiary, terminal, key in consumer.tiles(db):
            if lot != "ford" or terminal != 1:
                raise AssertionError("wrong lot or terminal")
            grouped[key, beneficiary].append(unit)
    return tuple(ORACLE["Benefit"](key, holder, tuple(units)) for (key, holder), units in grouped.items())


class Cuts(TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)

    def test_actual_effect_at_every_step(self):
        observations = 0
        for case, steps in ORACLE["CASES"].items():
            path = self.root / case
            withheld = self.root / "withheld.sqlite"
            if case.startswith("split"):
                trial, _, _ = split_start(path, case == "split after effect")
            else:
                trial = Trial.create(path)
            local = snapshot(trial.local)
            if case == "commit wins":
                attempt(trial.submit, RECEIVER, A, stop_at("intent"))
            for event, expected in steps:
                with self.subTest(case=case, event=event):
                    t = Trial(path)
                    if event in ("withdraw", "intent survives, outcome unknown"):
                        pass
                    elif event in ("commit A, drop reply, rewind locals", "consumer granted A, no readable outcome"):
                        self.assertEqual("lost", attempt(t.submit, RECEIVER, A, stop_at("reply")))
                        substitute(t.local, local)
                        if case == "record unavailable":
                            t.database.rename(withheld)
                    elif event == "interrupt local repair, reopen again":
                        self.assertEqual("lost", attempt(t.recover, RECEIVER, stop_at("local:book")))
                    elif event in ("competing B during incomplete repair", "B after restart",
                                   "B while A unresolved", "submit B"):
                        self.assertEqual("refused", attempt(t.submit, RECEIVER, B))
                    elif event == "finish local debit only":
                        self.assertEqual("repaired", t.recover(RECEIVER))
                    elif event == "retry A":
                        self.assertEqual("cached", t.submit(RECEIVER, A))
                    elif event == "submit D":
                        self.assertEqual("refused", attempt(t.submit, RECEIVER, Request("D", (10, 11, 12, 13), 1)))
                    elif event == "satisfy four of eight with C":
                        last = t.quote(RECEIVER, "C", 8)
                        self.assertEqual("granted", t.submit(RECEIVER, last))
                    elif event == "late repair and retry C":
                        self.assertEqual("current", t.recover(RECEIVER))
                        self.assertEqual("cached", t.submit(RECEIVER, last))
                    elif event == "A still able to commit":
                        self.assertEqual("lost", attempt(t.submit, RECEIVER, A, stop_at("intent")))
                    elif event == "definite non-grant, exclude A permanently, reconcile":
                        self.assertEqual("fenced", t.recover(RECEIVER))
                    elif event in ("old A arrives before B", "old A arrives again"):
                        self.assertEqual("refused", attempt(t.deliver, RECEIVER, A))
                    elif event == "fresh B":
                        self.assertEqual("granted", t.submit(RECEIVER, t.quote(RECEIVER, "B", 12)))
                    elif event == "A commits before cancellation, reply lost":
                        self.assertEqual("lost", attempt(t.deliver, RECEIVER, A, stop_at("committed")))
                    elif event == "cancel cannot prove non-grant":
                        self.assertEqual("refused", attempt(t.fence, RECEIVER, A))
                    elif event == "repair and retry B":
                        t.recover(RECEIVER)
                        self.assertEqual("refused", attempt(t.submit, RECEIVER, replace(B, revision=1)))
                    elif event == "retry A and try B":
                        for req in (A, B):
                            self.assertEqual("refused", attempt(t.submit, RECEIVER, req))
                    elif event == "authoritative grant restored, reconcile":
                        withheld.rename(t.database)
                        self.assertEqual("repaired", t.recover(RECEIVER))
                    else:
                        self.fail(event)
                    view = Trial(path).view(RECEIVER)
                    ledger = json.loads(snapshot(t.local)["book"])["k1"]
                    receipt = ledger["trips"]["load-0"]
                    timely = receipt["paid"]["amount"] if receipt["arrived"] <= 36000 else 0
                    effects = benefits(withheld if withheld.exists() else t.database)
                    covers = t.demand(RECEIVER, 8)[0] if view["status"] == "ready" else None
                    ORACLE["check"](expected, effects, view.get("available"), view.get("room"), covers, timely)
                    observations += 1
        self.assertEqual(observations, 26)

    def test_all_six_callback_fence_competitor_orders(self):
        for order, (before_retry, winner) in ORACLE["RACES"].items():
            with self.subTest(order=order):
                t = Trial.create(self.root / order)
                self.assertEqual("lost", attempt(t.submit, RECEIVER, A, stop_at("intent")))

                def compete():
                    revision = t.view(RECEIVER).get("revision", 0)
                    return attempt(t.submit, RECEIVER, replace(B, revision=revision))

                for op in order:
                    if op == "G":
                        attempt(t.deliver, RECEIVER, A)
                    elif op == "F":
                        attempt(t.fence, RECEIVER, A)
                    else:
                        compete()
                self.assertEqual(benefits(t.database), (before_retry,) if before_retry else ())
                compete()
                self.assertEqual(benefits(t.database), (winner,))
                self.assertEqual(t.view(RECEIVER)["units"], (12, 13, 14, 15))
