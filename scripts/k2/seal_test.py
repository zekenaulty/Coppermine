"""Fixture-level checks. Every trial owns a fresh directory and never opens a game save."""

from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from itertools import product
import json
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
from threading import Barrier
from unittest import TestCase
from unittest.mock import patch

from scripts.k1.book import OWNER, RECEIVER, Refused
from scripts.k2.replay import BRANCHES, KEYS, PATH, Cut, command, interrupt, replay, snapshot, substitute, trace
from scripts.k2.seal import ACTIONS, LOCAL, Vault, encode

EXPECTED = json.loads(Path(__file__).with_name("expected.json").read_text())


class Seals(TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.path = self.root / "vault"
        self.vault = Vault.create(self.path, "ford")

    def rejected(self, function, *args, **kwargs):
        before = snapshot(self.path)
        with self.assertRaises(Refused):
            function(*args, **kwargs)
        self.assertEqual(before, snapshot(self.path))

    def test_reference_observations(self):
        result = replay()
        matrix = result["original"]
        self.assertEqual(len(matrix), 16)
        bad = [r for r in matrix if r["status"] == "sealed"]
        expected = EXPECTED["original"]
        self.assertEqual([r["image"] for r in matrix if r["status"] == "ready"], expected["ready"])
        self.assertEqual([r["image"] for r in bad if r["total"] == 64], expected["balanced_holds"])
        self.assertEqual(Counter(str(r["total"]) for r in bad), expected["held_totals"])
        self.assertEqual(result["independent"], {"ready": 5, "sealed": 245})
        self.assertEqual(result["interruptions"], dict(interrupted_then_repaired=50,
                                                       committed_without_reply=16, second_repair=34))
        self.assertTrue(result["all_files_rolled_back"]["accepted_again"])
        self.assertEqual(result["demand_eight"], {"usable": 4, "short": 4})

    def test_spend_and_release_match_separate_answers(self):
        def project(row):
            return [row[key] for key in EXPECTED["fields"]]

        history, images = trace(self.root / "proof", PATH)
        substitute(self.path, images[-1])
        command(self.vault, "spend", amount=4)
        history.append(Vault(self.path).view(RECEIVER))
        self.assertEqual([project(r) for r in history], EXPECTED["sequence"])
        self.rejected(command, self.vault, "spend", amount=1)
        for stop in ("recall", "revoke"):
            history, _ = trace(self.root / stop, ("send", stop, "release", "take"))
            self.assertEqual([project(r) for r in history[2:]], EXPECTED["recovery"])
            self.assertEqual(history[2]["grant"], 2 if stop == "revoke" else 1)

    def test_grant_visibility_and_finality(self):
        vault = self.vault
        self.rejected(vault.view, "stranger")
        self.rejected(vault.apply, RECEIVER, ("ford", 0, 1), "send")
        command(vault, "send")
        paid = vault.view(RECEIVER)
        self.assertEqual(16, paid["booked"])
        command(vault, "revoke")
        self.rejected(vault.apply, RECEIVER, paid["token"], "arrive", tick=6000)
        original = snapshot(self.path)
        for changed in (original["west"], b"no reading"):
            substitute(self.path, {"west": changed})
            reads = []
            read = vault._read
            with patch.object(vault, "_read", side_effect=lambda key: reads.append(key) or read(key)):
                with self.assertRaisesRegex(Refused, "^access denied$"):
                    vault.view(RECEIVER)
            self.assertEqual(reads, ["witness"])
            self.rejected(vault.view, RECEIVER)
        substitute(self.path, original)
        self.rejected(vault.apply, RECEIVER, vault.view(OWNER)["token"], "release")
        command(vault, "release")
        self.rejected(command, vault, "release")
        self.rejected(command, vault, "send")

        other = self.root / "accepted"
        trace(other, ("send", "arrive"))
        accepted = Vault(other)
        old = accepted.view(RECEIVER)["token"]
        with self.assertRaises(Refused):
            command(accepted, "recall")
        command(accepted, "revoke")
        with self.assertRaises(Refused):
            accepted.view(OWNER)
        with self.assertRaises(Refused):
            accepted.apply(RECEIVER, old, "withdraw")
        command(accepted, "withdraw")
        command(accepted, "spend")
        self.assertEqual(4, accepted.view(RECEIVER)["available"])

    def test_clock_identity_and_stale_withdrawals(self):
        v = self.vault
        self.rejected(v.apply, OWNER, ("other", 0, 1), "send")
        self.rejected(v.apply, OWNER, ("ford", False, 1), "send")
        command(v, "send")
        self.rejected(command, v, "arrive", tick=5999)
        self.rejected(command, v, "withdraw")
        command(v, "arrive", tick=36001)
        view = Vault(self.path).view(RECEIVER)
        self.assertEqual((view["tick"], view["timely"], view["available"]), (36001, 0, 16))
        self.rejected(v.apply, OWNER, view["token"], "withdraw")
        self.rejected(command, v, "spend")
        command(v, "withdraw")
        self.rejected(v.apply, RECEIVER, view["token"], "withdraw")
        self.rejected(command, v, "withdraw")
        token = v.view(RECEIVER)["token"]
        for amount in (-1, 0, 17, True, 0.5):
            self.rejected(v.apply, RECEIVER, token, "spend", amount=amount)
        command(v, "spend")
        self.rejected(v.apply, RECEIVER, token, "spend", amount=4)
        self.rejected(command, v, "spend", amount=5)
        self.assertEqual(4, v.view(RECEIVER)["available"])

    def test_missing_replaced_or_conflicting_evidence(self):
        for action in PATH:
            command(self.vault, action)
        clean = snapshot(self.path)
        for key in KEYS:
            with self.subTest(key=key):
                file = self.path / (key + ".json")
                file.unlink()
                self.assertEqual({"status": "sealed"}, Vault(self.path).view(RECEIVER))
                with self.assertRaises(Refused):
                    self.vault.repair(RECEIVER)
                self.assertFalse(file.exists())
                for bad in (b"{", b"null", b"{}", b'{"lot":"other"}'):
                    file.write_bytes(bad)
                    self.assertEqual({"status": "sealed"}, self.vault.view(OWNER))
                    self.rejected(self.vault.repair, OWNER)
                file.write_bytes(clean[key])
        for key, field, replacement in (
            ("north", "generation", 2), ("west", "generation", 2), ("west", "owner", "successor"),
            ("north", "owner", "successor"), ("west", "lot", "other"), ("west", "booked", 16),
            ("west", "spent", 0), ("west", "stock", 16), ("book", "spent", 0)
        ):
            substitute(self.path, {key: encode({**json.loads(clean[key]), field: replacement})})
            for _ in range(2):
                reopened = Vault(self.path)
                self.assertEqual({"status": "sealed"}, reopened.view(RECEIVER))
                self.rejected(reopened.apply, RECEIVER, ("ford", 4, 1), "spend", amount=4)
                self.rejected(reopened.repair, RECEIVER)
            substitute(self.path, clean)
            self.assertEqual(4, self.vault.view(RECEIVER)["available"])

    def test_pending_intent_requires_holder_and_exact_images(self):
        for action in PATH:
            actor = ACTIONS[action]
            other = OWNER if actor == RECEIVER else RECEIVER
            with self.assertRaises(Cut):
                command(self.vault, action, cut=interrupt(2))
            self.rejected(self.vault.repair, other)
            self.rejected(self.vault.repair, "successor")
            sealed = snapshot(self.path)
            for key in LOCAL:
                substitute(self.path, {key: b"foreign"})
                self.rejected(self.vault.repair, actor)
                self.assertEqual({"status": "sealed"}, self.vault.view(actor))
                substitute(self.path, sealed)
            Vault(self.path).repair(actor)
            self.rejected(self.vault.repair, actor)

    def test_competing_clients_have_no_access_inside_publication(self):
        other = Vault(self.path)
        for action in PATH:
            token = self.vault.view(OWNER)["token"]

            def probe(_):
                for actor in (OWNER, RECEIVER):
                    self.rejected(other.view, actor)
                    self.rejected(other.repair, actor)
                self.rejected(other.apply, OWNER, token, "take")
                self.rejected(other.apply, RECEIVER, token, "withdraw")
                self.rejected(other.apply, RECEIVER, token, "spend", amount=1)

            command(self.vault, action, cut=probe)

    def test_one_winner_for_the_last_lot(self):
        def race(first, second):
            barrier = Barrier(2)
            token = self.vault.view(OWNER)["token"]

            def compete(action):
                other = Vault(self.path)
                barrier.wait(timeout=5)
                try:
                    other.apply(ACTIONS[action], token, action, amount=12 if action == "spend" else 0)
                except Refused:
                    return None
                return action

            with ThreadPoolExecutor(max_workers=2) as pool:
                winners = list(pool.map(compete, (first, second)))
            self.assertEqual(1, winners.count(None))
            return next(w for w in winners if w is not None)

        initial = snapshot(self.path)
        winner = race("take", "send")
        won = self.vault.view(OWNER)
        self.assertEqual((won["home"], won["taken"], won["booked"], won["stamps"]),
                         (48, 16, 0, 4) if winner == "take" else (48, 0, 16, 3))
        substitute(self.path, initial)
        race("send", "send")
        command(self.vault, "arrive")
        race("withdraw", "withdraw")
        race("spend", "spend")
        self.assertEqual(4, self.vault.view(RECEIVER)["available"])

    def test_maximum_history_still_reopens(self):
        publications = []
        for action in ("send", "arrive", "withdraw", "revoke", *(["spend"] * 16)):
            command(self.vault, action, amount=int(action == "spend"), cut=publications.append)
        report = Vault(self.path).view(RECEIVER)
        self.assertEqual(report["token"], ("ford", 20, 1))
        self.assertEqual((report["timely"], report["available"], report["room"], report["spent"]),
                         (16, 0, 16, 16))
        self.assertEqual(len(publications), 81)
        self.rejected(command, self.vault, "spend", amount=1)

    def test_process_exit_and_restart_during_repair(self):
        child = """
import os, sys
from scripts.k2.replay import command
from scripts.k2.seal import ACTIONS, Vault
path, action, edge, reverse, mode = sys.argv[1:]
v = Vault(path)
remaining = int(edge)
def stop_inside_lock(key):
    global remaining
    remaining -= 1
    if remaining == 0:
        os._exit(71)
options = dict(reverse=reverse=="True", cut=stop_inside_lock)
if mode == "write":
    command(v, action, **options)
else:
    v.repair(ACTIONS[action], **options)
"""
        def terminate(action, edge, reverse, mode):
            result = subprocess.run([sys.executable, "-B", "-c", child, str(self.path), action, str(edge),
                                     str(reverse), mode], cwd=Path(__file__).resolve().parents[2], timeout=20)
            self.assertEqual(71, result.returncode)

        seen = set()
        trials = 0
        for branch in BRANCHES:
            _, images = trace(self.root / "-".join(branch), branch)
            for index, action in enumerate(branch):
                if action in seen:
                    continue
                seen.add(action)
                before, after = images[index:index + 2]
                writes = 2 + sum(before[key] != after[key] for key in LOCAL)
                for reverse, edge in product((False, True), range(1, writes + 1)):
                    with self.subTest(action=action, reverse=reverse, edge=edge):
                        substitute(self.path, before)
                        actor = ACTIONS[action]
                        old_token = self.vault.view(actor)["token"]
                        terminate(action, edge, reverse, "write")
                        trials += 1
                        if edge < writes:
                            self.assertEqual({"status": "sealed"}, Vault(self.path).view(actor))
                            terminate(action, 1, not reverse, "repair")
                            trials += 1
                            if edge < writes - 1:
                                self.assertEqual({"status": "sealed"}, Vault(self.path).view(actor))
                                Vault(self.path).repair(actor)
                        self.assertEqual(after, snapshot(self.path))
                        self.rejected(self.vault.apply, actor, old_token, action,
                                      amount=12 if action == "spend" else 0, tick=6000 if action == "arrive" else 0)
        self.assertEqual(trials, 116)
