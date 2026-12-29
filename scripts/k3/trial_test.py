"""Real exits in the synthetic protocol. Every child uses its own temporary fixture."""

from concurrent.futures import ThreadPoolExecutor
from contextlib import closing
from dataclasses import replace
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
from threading import Barrier
from unittest import TestCase

from scripts.k1.book import RECEIVER, Refused
from scripts.k2.replay import snapshot, substitute
from scripts.k2.seal import REGISTRAR
from scripts.k3 import consumer
from scripts.k3.contract import Request
from scripts.k3.replay import Cut, attempt, replay, stop_at
from scripts.k3.trial import Trial

A = Request("A", tuple(range(12)))
B = replace(A, key="B")
LOCAL = (("local:witness", 1), ("local:book", 1), ("local:west", 1), ("local:witness", 2), ("reply", 1))

CHILD = """
import os, sys
from scripts.k1.book import RECEIVER
from scripts.k3.trial import Trial
from scripts.k3.contract import Request
path, method, stage, count = sys.argv[1:]
remaining = int(count)
def cut(event):
    global remaining
    if event == stage:
        remaining -= 1
        if remaining == 0:
            os._exit(71)
t = Trial(path)
if method == 'submit':
    t.submit(RECEIVER, Request("A", tuple(range(12))), cut)
else:
    t.recover(RECEIVER, cut)
"""


def terminate(t, method, event, count=1):
    child = subprocess.run([sys.executable, "-B", "-c", CHILD, str(t.path), method, event, str(count)],
                           cwd=Path(__file__).resolve().parents[2], timeout=20)
    if child.returncode != 71:
        raise AssertionError((method, event, count, child.returncode))
    return Trial(t.path)


class Outcomes(TestCase):
    def setUp(self):
        root = TemporaryDirectory()
        self.addCleanup(root.cleanup)
        self.root = Path(root.name)

    def test_reference_replay(self):
        result = replay()
        unsafe = result["id_only"]
        self.assertEqual(unsafe["replies"], ["lost", "cached", "granted"])
        self.assertEqual(unsafe["displayed"], 4)
        self.assertCountEqual(unsafe["effects"], [("ford", i, RECEIVER, 1, k) for k in "AB" for i in range(12)])
        safe = result["protected"]
        self.assertEqual((safe["first"], safe["retry"], safe["B"], safe["overlap"]),
                         ("lost", "cached", "refused", "refused"))
        self.assertTrue(safe["identical"])
        self.assertEqual(safe["last"], (12, 13, 14, 15))
        self.assertEqual(safe["replies"], ["granted", "cached"])
        self.assertEqual(safe["effects"], [("ford", i, RECEIVER, 1, "A" if i < 12 else "C") for i in range(16)])
        self.assertTrue(result["identical_split_evidence"])
        for name, count in (("split_before", 0), ("split_after", 12)):
            split = result[name]
            self.assertEqual(split["view"], {"status": "sealed"})
            self.assertEqual(len(split["effects"]), count)
            self.assertEqual(split["replies"], ["refused"] * 3)

    def test_exit_on_intent_effect_commit_each_local_write_and_reply(self):
        for index, edge in enumerate((("intent", 1), ("effect", 1), ("committed", 1), *LOCAL)):
            with self.subTest(edge=edge):
                t = terminate(Trial.create(self.root / str(index)), "submit", *edge)
                granted = index >= 2
                self.assertEqual(len(t.effects()), 12 if granted else 0)
                if index < 6:
                    self.assertEqual(t.view(RECEIVER), {"status": "sealed"})
                else:
                    self.assertEqual(t.view(RECEIVER)["available"], 4)
                self.assertEqual(attempt(t.submit, RECEIVER, B), "refused")
                t.recover(RECEIVER)
                self.assertEqual(attempt(t.deliver, RECEIVER, A), "refused")
                if not granted:
                    self.assertEqual((t.view(RECEIVER)["available"], t.effects()), (16, []))
                    self.assertEqual(attempt(t.submit, RECEIVER, A), "refused")
                    self.assertEqual(t.submit(RECEIVER, t.quote(RECEIVER, "B", 12)), "granted")
                self.assertEqual(t.view(RECEIVER)["available"], 4)
                self.assertEqual(len(t.effects()), 12)

    def test_exit_in_fence_disallows_premature_reuse(self):
        for stage in ("fencing", "fenced"):
            t = Trial.create(self.root / stage)
            with self.assertRaises(Cut):
                t.submit(RECEIVER, A, stop_at("intent"))
            t = terminate(t, "recover", stage)
            if stage == "fencing":
                self.assertEqual(t.view(RECEIVER), {"status": "sealed"})
                self.assertEqual(t.recover(RECEIVER), "fenced")
            self.assertEqual(t.view(RECEIVER)["available"], 16)
            self.assertEqual(attempt(t.deliver, RECEIVER, A), "refused")
            self.assertEqual(t.effects(), [])

    def test_second_process_exit_repairing_a_rewound_grant(self):
        for index, edge in enumerate(LOCAL):
            with self.subTest(edge=edge):
                t = Trial.create(self.root / str(index))
                before = snapshot(t.local)
                t = terminate(t, "submit", "reply")
                after = snapshot(t.local)
                self.assertEqual(len(t.effects()), 12)
                substitute(t.local, before)
                t = terminate(t, "recover", *edge)
                if index < 3:
                    self.assertEqual(t.view(RECEIVER), {"status": "sealed"})
                t.recover(RECEIVER)
                self.assertEqual(snapshot(t.local), after)
                self.assertEqual(t.effects(), [("ford", i, RECEIVER, 1, "A") for i in range(12)])
                t.submit(RECEIVER, t.quote(RECEIVER, "C", 8))
                self.assertEqual((len(t.effects()), t.view(RECEIVER)["available"]), (16, 0))

    def test_two_grants_repair_only_missing_debits(self):
        t = Trial.create(self.root / "multiple")
        initial = snapshot(t.local)
        t.submit(RECEIVER, Request("odd", tuple(range(1, 16, 2))))
        middle = snapshot(t.local)
        self.assertEqual(t.quote(RECEIVER, "even", 8).units, tuple(range(0, 16, 2)))
        t.submit(RECEIVER, t.quote(RECEIVER, "even", 8))
        done = snapshot(t.local)
        for prefix in (initial, middle):
            substitute(t.local, prefix)
            with self.assertRaises(Cut):
                t.recover(RECEIVER, stop_at("local:west"))
            Trial(t.path).recover(RECEIVER)
            self.assertEqual(done, snapshot(t.local))
            self.assertEqual(len(t.effects()), 16)

    def test_disagreement_or_missing_tile_never_proves_a_non_grant(self):
        for index, sql in enumerate((
            "UPDATE attempts SET outcome='fenced'",
            "UPDATE attempts SET outcome='pending'",
            "UPDATE attempts SET name='other'",
            "DELETE FROM attempts",
            "DELETE FROM tiles WHERE unit=10",
            "UPDATE tiles SET unit=14 WHERE unit=10",
            "UPDATE tiles SET beneficiary='other'",
            "UPDATE tiles SET name='B'",
            "UPDATE tiles SET terminal=2",
            "UPDATE tiles SET lot='other'",
        )):
            with self.subTest(sql=sql):
                t = Trial.create(self.root / str(index))
                before = snapshot(t.local)
                t.submit(RECEIVER, A)
                substitute(t.local, before)
                with closing(consumer.connect(t.database)) as db, db:
                    db.execute(sql)
                self.assertEqual(t.view(RECEIVER), {"status": "sealed"})
                for fn, args in ((t.recover, ()), (t.submit, (B,)), (t.deliver, (A,))):
                    self.assertEqual(attempt(fn, RECEIVER, *args), "refused")
                self.assertEqual(before, snapshot(t.local))

    def test_local_evidence_must_be_an_exact_prefix(self):
        t = Trial.create(self.root / "unknown")
        t.submit(RECEIVER, A)
        wrong = Trial.create(self.root / "other")
        wrong.submit(RECEIVER, wrong.quote(RECEIVER, "X", 10))
        incoming = snapshot(wrong.local)
        substitute(t.local, incoming)
        self.assertEqual(t.view(RECEIVER), {"status": "sealed"})
        self.assertEqual(attempt(t.recover, RECEIVER), "refused")
        self.assertEqual(snapshot(t.local), incoming)

    def test_api_lock_covers_tile_and_local_repair(self):
        t = Trial.create(self.root / "lock")
        second = Trial(t.path)

        def compete(_):
            self.assertEqual(second.view(RECEIVER), {"status": "sealed"})
            self.assertEqual(attempt(second.submit, RECEIVER, B), "refused")
            self.assertEqual(attempt(second.recover, RECEIVER), "refused")
            self.assertEqual(attempt(second.rotate, REGISTRAR, "replace", 1), "refused")

        t.submit(RECEIVER, A, compete)
        self.assertEqual(len(t.effects()), 12)

    def test_simultaneous_grants_and_late_callback_against_fence(self):
        def race(*actions):
            barrier = Barrier(len(actions))

            def run(action):
                barrier.wait(timeout=5)
                return attempt(*action)

            with ThreadPoolExecutor(max_workers=len(actions)) as pool:
                return list(pool.map(run, actions))

        t = Trial.create(self.root / "first")
        results = race((t.submit, RECEIVER, A), (Trial(t.path).submit, RECEIVER, B))
        self.assertCountEqual(results, ("granted", "refused"))
        self.assertEqual(len(t.effects()), 12)
        t = Trial.create(self.root / "second")
        with self.assertRaises(Cut):
            t.submit(RECEIVER, A, stop_at("intent"))
        results = race((t.deliver, RECEIVER, A), (Trial(t.path).fence, RECEIVER, A))
        self.assertIn(results, (["granted", "refused"], ["refused", "fenced"]))
        self.assertEqual(len(t.effects()), 12 if results[0] == "granted" else 0)

    def test_sixteen_grants_and_sixteen_fences_repair_in_one_pass(self):
        t = Trial.create(self.root / "bound")
        initial = snapshot(t.local)
        for index in range(16):
            req = t.quote(RECEIVER, f"stalled-{index}", 1)
            self.assertEqual(attempt(t.submit, RECEIVER, req, stop_at("intent")), "lost")
            t.recover(RECEIVER)
            self.assertEqual(t.submit(RECEIVER, t.quote(RECEIVER, f"built-{index}", 1)), "granted")
        self.assertEqual(t.view(RECEIVER)["revision"], 32)
        complete = snapshot(t.local)
        substitute(t.local, initial)
        stages = []
        t.recover(RECEIVER, stages.append)
        self.assertEqual(len([s for s in stages if s.startswith("local:")]), 64)
        self.assertEqual(complete, snapshot(t.local))
        self.assertEqual(len(t.effects()), 16)

    def test_budget_exhaustion_never_offers_unusable_units(self):
        t = Trial.create(self.root / "exhausted")
        for index in range(32):
            req = t.quote(RECEIVER, f"discard-{index}", 1)
            self.assertEqual(attempt(t.submit, RECEIVER, req, stop_at("intent")), "lost")
            t.recover(RECEIVER)
        self.assertEqual(t.view(RECEIVER), {"status": "sealed"})
        self.assertEqual(t.effects(), [])
        self.assertEqual(attempt(t.quote, RECEIVER, "beyond", 1), "refused")

    def test_reject_changed_payload_and_invalid_units(self):
        t = Trial.create(self.root / "typed")
        for units in ((0, 0), (3, 2), (), (-1,), (16,), (True,), (0.0,)):
            self.assertEqual(attempt(t.submit, RECEIVER, replace(A, units=units)), "refused")
        t.submit(RECEIVER, A)
        self.assertEqual(attempt(t.submit, RECEIVER, replace(A, units=(12,), revision=1)), "refused")
        self.assertEqual(attempt(t.submit, RECEIVER, replace(A, revision=False)), "refused")
        self.assertEqual(len(t.effects()), 12)

    def test_delay_cannot_override_suspension_or_replacement(self):
        for operation in ("suspend", "replace"):
            t = Trial.create(self.root / operation)
            attempt(t.submit, RECEIVER, A, stop_at("intent"))
            t.rotate(REGISTRAR, operation, 1)
            for command in (t.deliver, t.submit, t.fence):
                self.assertEqual(attempt(command, RECEIVER, A), "refused")
            self.assertEqual(attempt(t.recover, RECEIVER), "refused")
            self.assertEqual(t.effects(), [])
            if operation == "suspend":
                t.rotate(REGISTRAR, "restore", 2)
                self.assertEqual(attempt(t.deliver, RECEIVER, A), "refused")
                self.assertEqual(attempt(t.fence, RECEIVER, A), "refused")
                self.assertEqual(t.recover(RECEIVER), "fenced")
                self.assertEqual(t.submit(RECEIVER, replace(A, revision=1, access=3, key="B")), "granted")
