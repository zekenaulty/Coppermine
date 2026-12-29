"""Additional K3 checks. Run only in an isolated tree with scripts/k3 present."""

from collections import Counter
import subprocess
import sys
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest import TestCase

from expectations import A, B, C, D, CASES, RACES, WEST
from scripts.k1.book import Refused
from scripts.k2.replay import snapshot, substitute
from scripts.k2.seal import Vault
from scripts.k3.contract import Request
from scripts.k3.trial import Trial


def claim(grant, revision=0):
    return Request(grant.request, grant.units, revision=revision, beneficiary=grant.holder)


# Stop without unwinding the transaction. No access to a game, shared caller
# state or expected answers. Select local publications by index since the
# witness can be written twice under the same name.
EXIT = """
import os, sys
from scripts.k1.book import RECEIVER
from scripts.k3.contract import Request
from scripts.k3.trial import Trial

path, stage, n = sys.argv[1:]
trial = Trial(path)
count = 0

def stop(name):
    global count
    if name.startswith("local:"):
        count += 1
    if name == stage or (int(n) and count == int(n)):
        os._exit(73)

if int(n) or stage in ("fencing", "fenced"):
    trial.recover(RECEIVER, cut=stop)
else:
    trial.submit(RECEIVER, Request("A", tuple(range(12))), cut=stop)
"""


class ConsumerCuts(TestCase):
    def setUp(self):
        scratch = TemporaryDirectory()
        self.addCleanup(scratch.cleanup)
        self.root = Path(scratch.name)

    def terminate(self, path, stage, index=0):
        result = subprocess.run([sys.executable, "-B", "-c", EXIT, str(path), stage, str(index)],
                                cwd=Path(__file__).resolve().parents[3], timeout=20)
        self.assertEqual(result.returncode, 73)

    def check_placements(self, trial, *grants):
        # Direct tile observations through a different database connection.
        # Count exact rows, including the request key. No set deduplication.
        expected = Counter(("ford", unit, WEST, 1, g.request) for g in grants for unit in g.units)
        self.assertEqual(Counter(trial.effects()), expected)

    def check_stock(self, trial, amount):
        local = Vault(trial.local).view(WEST)
        self.assertEqual((local["timely"], local["received"], local["available"], local["room"]),
                         (16, 16, amount, 16 - amount))
        view = trial.view(WEST)
        self.assertEqual((view["status"], view["available"], view["room"], view["timely"]),
                         ("ready", amount, 16 - amount, 16))
        self.assertEqual(tuple(view["units"]), tuple(range(16 - amount, 16)))

    def test_exit_on_each_side_of_consumer_commit(self):
        for stage in ("intent", "effect", "committed", "reply"):
            with self.subTest(stage=stage):
                path = self.root / stage
                cached = Trial.create(path)
                old = snapshot(cached.local)
                self.terminate(path, stage)
                substitute(cached.local, old)
                current = Trial(path)
                granted = stage in ("committed", "reply")
                expected = (A,) if granted else ()
                self.check_placements(current, *expected)
                self.assertEqual(cached.view(WEST), {"status": "sealed"})
                if granted:
                    self.assertEqual(current.submit(WEST, claim(A)), "cached")
                    self.assertEqual(snapshot(current.local), old)
                    self.check_placements(current, A)
                with self.assertRaises(Refused):
                    cached.submit(WEST, claim(B, 1))
                self.assertEqual(current.recover(WEST), "repaired" if granted else "fenced")
                self.check_placements(Trial(path), *expected)
                self.check_stock(current, 4 if granted else 16)
                if not granted:
                    with self.assertRaises(Refused):
                        cached.submit(WEST, claim(A))
                    self.check_placements(current)

    def test_consumer_survives_every_prefix_of_local_repair(self):
        # The K2 spend changes book and west with a witness on both sides.
        for index in range(1, 5):
            with self.subTest(local_publication=index):
                path = self.root / str(index)
                cached = Trial.create(path)
                old = snapshot(cached.local)
                self.terminate(path, "committed")
                substitute(cached.local, old)
                self.check_placements(Trial(path), A)
                self.terminate(path, "repair", index)
                current = Trial(path)
                self.check_placements(current, A)
                if index < 4:
                    self.assertEqual(current.view(WEST), {"status": "sealed"})
                    interrupted = snapshot(current.local)
                    for g in (B, C):
                        with self.assertRaises(Refused):
                            cached.submit(WEST, claim(g, 1))
                    self.assertEqual(snapshot(current.local), interrupted)
                    self.assertEqual(current.recover(WEST), "repaired")
                else:
                    self.assertEqual(current.recover(WEST), "current")
                self.check_stock(Trial(path), 4)
                self.check_placements(cached, A)

    def test_all_orders_of_delivery_fence_and_competitor(self):
        for order, (first, final) in RACES.items():
            with self.subTest(order=order):
                path = self.root / order
                delayed = Trial.create(path)
                self.terminate(path, "intent")
                # B names the current revision even while A remains pending.
                # A stale revision would mask a missing exclusion check.
                replies = []
                for event in order:
                    other = Trial(path)
                    try:
                        if event == "G":
                            reply = delayed.deliver(WEST, claim(A))
                        elif event == "F":
                            reply = other.recover(WEST)
                        else:
                            reply = other.submit(WEST, claim(B, 1))
                    except Refused:
                        reply = "refused"
                    replies.append(reply)
                    if event == "F" and reply == "fenced":
                        self.check_placements(other)
                        self.check_stock(other, 16)
                self.assertEqual(replies.count("granted"), int(first is not None))
                self.assertEqual(replies.count("fenced"), int(final == B))
                if first is not None:
                    self.check_placements(delayed, first)
                else:
                    self.check_placements(delayed)
                    self.assertEqual(Trial(path).submit(WEST, claim(B, 1)), "granted")
                with self.assertRaises(Refused):
                    delayed.deliver(WEST, claim(A))
                self.check_placements(Trial(path), final)
                self.check_stock(delayed, 4)

    def test_zero_effects_on_both_sides_of_fence_have_different_meanings(self):
        for stage in ("fencing", "fenced"):
            with self.subTest(stage=stage):
                path = self.root / stage
                delayed = Trial.create(path)
                original = snapshot(delayed.local)
                self.terminate(path, "intent")
                self.terminate(path, stage)
                current = Trial(path)
                self.assertEqual(snapshot(current.local), original)
                self.check_placements(current)
                if stage == "fencing":
                    self.assertEqual(current.view(WEST), {"status": "sealed"})
                    with self.assertRaises(Refused):
                        current.submit(WEST, claim(B, 1))
                    self.assertEqual(delayed.deliver(WEST, claim(A)), "granted")
                    self.check_placements(current, A)
                else:
                    self.check_stock(current, 16)
                    with self.assertRaises(Refused):
                        delayed.deliver(WEST, claim(A))
                    self.assertEqual(current.submit(WEST, claim(B, 1)), "granted")
                    self.check_placements(current, B)
                self.check_stock(current, 4)

    def test_no_opening_between_two_already_consumed_debits(self):
        path = self.root / "both"
        cached = Trial.create(path)
        old = snapshot(cached.local)
        self.assertEqual(cached.submit(WEST, claim(A)), "granted")
        self.assertEqual(cached.submit(WEST, claim(A)), "cached")
        self.check_placements(cached, A)
        first = snapshot(cached.local)
        with self.assertRaises(Refused):
            cached.submit(WEST, claim(D, 1))
        self.assertEqual(snapshot(cached.local), first)
        last = cached.quote(WEST, "C", 8)
        self.assertEqual(last, claim(C, 1))
        self.assertEqual(cached.submit(WEST, last), "granted")
        complete = snapshot(cached.local)
        self.check_placements(cached, A, C)

        substitute(cached.local, old)
        self.terminate(path, "repair", 4)  # first debit fully published
        reopened = Trial(path)
        self.assertEqual(snapshot(cached.local), first)
        self.assertEqual(Vault(cached.local).view(WEST)["available"], 4)
        for client in (cached, reopened):
            self.assertEqual(client.view(WEST), {"status": "sealed"})
            with self.assertRaises(Refused):
                client.quote(WEST, "another", 8)
            with self.assertRaises(Refused):
                client.submit(WEST, Request("another", C.units, revision=2))
            self.assertEqual(client.submit(WEST, last), "cached")
            self.check_placements(client, A, C)
            self.assertEqual(snapshot(client.local), first)
        self.assertEqual(reopened.recover(WEST), "repaired")
        self.assertEqual(snapshot(cached.local), complete)
        self.check_placements(cached, A, C)
        self.check_stock(cached, 0)

    def test_observer_inside_transaction_and_after_commit(self):
        # A second connection must see all twelve tiles or none. Try to act
        # from another handle while the original publication lock is held.
        path = self.root / "observer"
        holder = Trial.create(path)
        other = Trial(path)
        observed = []

        def probe(stage):
            if stage not in ("intent", "effect", "committed", "reply"):
                return
            observed.append(stage)
            if stage in ("intent", "effect"):
                self.check_placements(other)
            else:
                self.check_placements(other, A)
            for operation, args in ((other.deliver, (claim(A),)),
                                    (other.submit, (claim(B, 1),)),
                                    (other.recover, ())):
                with self.assertRaises(Refused):
                    operation(WEST, *args)

        self.assertEqual(holder.submit(WEST, claim(A), cut=probe), "granted")
        self.assertEqual(observed, ["intent", "effect", "committed", "reply"])
        self.check_placements(other, A)
        self.check_stock(other, 4)

    def test_ambiguous_split_cannot_be_fenced_as_a_non_grant(self):
        from scripts.k3.replay import split

        evidence = []
        for position in ("before", "after"):
            trial = Trial(self.root / position)
            observed = split(trial.path, position == "after")
            evidence.append((observed["local"], observed["evidence"]))
            self.assertEqual(observed["view"], {"status": "sealed"})
            self.assertEqual(observed["replies"], ["refused"] * 3)
            _, expected = CASES[f"split {position} effect"][-1]
            self.check_placements(trial, *expected.effects)
            with self.assertRaises(Refused):
                trial.deliver(WEST, claim(A))
            self.check_placements(trial, *expected.effects)
        self.assertEqual(*evidence)

    def test_missing_outcome_is_not_permission_to_repeat_or_cancel(self):
        trial = Trial.create(self.root / "missing")
        old = snapshot(trial.local)
        self.assertEqual(trial.submit(WEST, claim(A)), "granted")
        substitute(trial.local, old)
        away = self.root / "unavailable"
        trial.database.rename(away)
        self.assertEqual(trial.view(WEST), {"status": "sealed"})
        with self.assertRaises(Refused):
            trial.recover(WEST)
        for req in (claim(A), claim(B, 1)):
            with self.assertRaises(Refused):
                trial.submit(WEST, req)
        self.assertFalse(trial.database.exists())
        self.assertEqual(snapshot(trial.local), old)
        away.rename(trial.database)
        self.assertEqual(trial.recover(WEST), "repaired")
        _, expected = CASES["record unavailable"][-1]
        self.check_placements(trial, *expected.effects)
        self.check_stock(trial, expected.available)
