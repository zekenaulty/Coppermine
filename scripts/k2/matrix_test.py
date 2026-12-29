"""Apply Foldsmith's whole-file permutations to real K2 files without sharing logic."""

from pathlib import Path
import runpy
from tempfile import TemporaryDirectory
from unittest import TestCase

from scripts.k1.book import OWNER, RECEIVER, Refused
from scripts.k2.replay import PATH, Cut, command, interrupt, snapshot, substitute, trace
from scripts.k2.seal import Vault

CASES = runpy.run_path(str(Path(__file__).resolve().parents[2] / "docs/evidence/freight-recovery-819/cases.py"))


class IndependentSaves(TestCase):
    def test_both_ends_and_book_against_retained_command(self):
        with TemporaryDirectory() as temp:
            root = Path(temp)
            _, forward = trace(root / "forward", PATH)
            _, recall = trace(root / "recall", ("send", "recall", "release"))
            self.assertEqual(forward[:2], recall[:2])
            images = dict(zip((*CASES["COHERENT"], CASES["USED"], CASES["RECALLED"], CASES["RETURNED"]),
                              forward + recall[2:], strict=True))
            trial = root / "trial"
            cached = Vault.create(trial, "ford")
            counts = [0, 0]
            for name, files, expected in CASES["mixed_saves"](images):
                with self.subTest(name=name):
                    substitute(trial, files)
                    counts[expected is None] += 1
                    for vault in (cached, Vault(trial)):
                        view = vault.view(OWNER)
                        if expected is None:
                            self.assertEqual({"status": "sealed"}, view)
                            for actor, action in ((OWNER, "take"), (RECEIVER, "withdraw"), (RECEIVER, "spend")):
                                with self.assertRaises(Refused):
                                    vault.apply(actor, ("ford", 0), action)
                                with self.assertRaises(Refused):
                                    vault.repair(actor)
                        else:
                            self.assertEqual(view["status"], "ready")
                            self.assertEqual(CASES["Balance"](
                                view["stamps"], view["booked"], view["received"], view["room"],
                                view["spent"], view["home"] - 48, 16 if view["phase"] == "outbound" else 0,
                                view["confirmed"], view["local"], view["held"]
                            ), CASES["EXPECTED"][expected])
                    self.assertEqual(snapshot(trial), files)
            # Five edges leave one local file unchanged, so some masks produce identical files.
            self.assertEqual(counts, [26, 86])

    def test_previously_open_client_cannot_repeat_a_repaired_effect(self):
        with TemporaryDirectory() as temp:
            path = Path(temp) / "shipment"
            first = Vault.create(path, "ford")
            command(first, "send")
            command(first, "arrive")
            second = Vault(path)
            for action, amount in (("withdraw", 0), ("spend", 12)):
                request = second.view(RECEIVER)["token"]
                with self.assertRaises(Cut):
                    first.apply(RECEIVER, request, action, amount=amount, cut=interrupt(2))
                self.assertEqual(second.view(RECEIVER), {"status": "sealed"})
                Vault(path).repair(RECEIVER)
                before = snapshot(path)
                with self.assertRaises(Refused):
                    second.apply(RECEIVER, request, action, amount=amount)
                self.assertEqual(before, snapshot(path))
            self.assertEqual(second.view(RECEIVER)["available"], 4)
