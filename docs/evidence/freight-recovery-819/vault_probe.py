"""Opt-in probe for an integrated #819 tree. No changes to the lead's files."""

import unittest
from concurrent.futures import ThreadPoolExecutor
from itertools import product
from pathlib import Path
from tempfile import TemporaryDirectory
from threading import Barrier

from cases import ARRIVED, EDGES, FILES, HOME, PAID, RECALLED, RETURNED, USED, WITHDRAWN
from scripts.k1.book import OWNER, RECEIVER, Refused
from scripts.k2.replay import Cut, command, interrupt, snapshot, substitute, trace
from scripts.k2.seal import Vault


class InterruptedRepair(unittest.TestCase):
    def check_seal(self, root, cached, tokens, actor, action):
        before = snapshot(root)
        other = RECEIVER if actor == OWNER else OWNER
        for client in (cached, Vault(root)):
            for who in (OWNER, RECEIVER):
                try:
                    view = client.view(who)
                except Refused:
                    continue
                self.assertEqual(view, {"status": "sealed"})
            with self.assertRaises(Refused):
                client.repair(other)
            for token in tokens:
                with self.assertRaises(Refused):
                    client.apply(actor, token, action, tick=6000 if action == "arrive" else 0,
                                 amount=12 if action == "spend" else 0)
                for who, attempt in ((OWNER, "take"), (RECEIVER, "withdraw"), (RECEIVER, "spend")):
                    with self.assertRaises(Refused):
                        client.apply(who, token, attempt, amount=1 if attempt == "spend" else 0)
        self.assertEqual(snapshot(root), before)

    def test_pending_witness_with_every_local_mask(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            _, delivery = trace(root / "delivery", ("send", "arrive", "withdraw", "spend"))
            _, recall = trace(root / "return", ("send", "recall", "release"))
            images = dict(zip((HOME, PAID, ARRIVED, WITHDRAWN, USED, RECALLED, RETURNED),
                              delivery + recall[2:], strict=True))
            path = root / "lot"
            cached = Vault.create(path, "ford")
            checked = pending_again = 0
            for edge in EDGES:
                actor = OWNER if edge.name in ("send", "recall", "release") else RECEIVER
                before, after = images[edge.before], images[edge.after]
                substitute(path, after)
                new_token = cached.view(actor)["token"]
                substitute(path, before)
                old_token = cached.view(actor)["token"]
                # Stop immediately after intent. Independently select each old or
                # new participant, including combinations outside normal order.
                with self.assertRaises(Cut):
                    command(cached, edge.name, cut=interrupt(1))
                intent = snapshot(path)["witness"]
                for bits in product((False, True), repeat=3):
                    with self.subTest(action=edge.name, mask=bits):
                        files = {k: (after if changed else before)[k]
                                 for k, changed in zip(FILES[:-1], bits, strict=True)}
                        substitute(path, dict(files, witness=intent))
                        self.check_seal(path, cached, (old_token, new_token), actor, edge.name)
                        still_missing = any(files[k] != after[k] for k in files)
                        with self.assertRaises(Cut):
                            Vault(path).repair(actor, reverse=True, cut=interrupt(1))
                        if still_missing:
                            pending_again += 1
                            self.check_seal(path, cached, (old_token, new_token), actor, edge.name)
                            Vault(path).repair(actor)
                        # With no missing participant the second cut lost only
                        # the reply. Either way, another repair must have no effect.
                        with self.assertRaises(Refused):
                            cached.repair(actor)
                        self.assertEqual(snapshot(path), after)
                        self.assertEqual(Vault(path).view(actor)["token"], new_token)
                        checked += 1
            self.assertEqual((checked, pending_again), (48, 37))

    def test_competing_repairs_and_delayed_retry_after_spend(self):
        with TemporaryDirectory() as tmp:
            path = Path(tmp) / "lot"
            cached = Vault.create(path, "ford")
            command(cached, "send")
            command(cached, "arrive")
            old = cached.view(RECEIVER)["token"]
            with self.assertRaises(Cut):
                cached.apply(RECEIVER, old, "withdraw", cut=interrupt(2))
            with self.assertRaises(Cut):
                Vault(path).repair(RECEIVER, cut=interrupt(1))
            self.assertEqual(cached.view(RECEIVER), {"status": "sealed"})
            ready = Barrier(2)

            def finish(client):
                ready.wait(timeout=10)
                try:
                    client.repair(RECEIVER)
                except Refused:
                    return False
                return True

            with ThreadPoolExecutor(max_workers=2) as pool:
                self.assertEqual(sum(pool.map(finish, (cached, Vault(path)))), 1)
            command(Vault(path), "spend", amount=12)
            after_spend = snapshot(path)
            with self.assertRaises(Refused):
                cached.repair(RECEIVER)
            with self.assertRaises(Refused):
                cached.apply(RECEIVER, old, "withdraw")
            self.assertEqual(snapshot(path), after_spend)
            view = Vault(path).view(RECEIVER)
            self.assertEqual((view["received"], view["available"], view["room"]), (16, 4, 12))
