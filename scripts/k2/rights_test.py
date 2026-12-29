"""Issues Worker's independent rights probes over actual saved files and public replies."""

import json
from pathlib import Path
import runpy
from tempfile import TemporaryDirectory
from unittest import TestCase
from unittest.mock import patch

from scripts.k1.book import OWNER, RECEIVER, Refused
from scripts.k2.replay import PATH, Cut, command, interrupt, snapshot, substitute, trace
from scripts.k2.seal import LOCAL, REGISTRAR, Vault, encode

RIGHTS = runpy.run_path(str(Path(__file__).resolve().parents[2] / "docs/evidence/freight-rights-819/cases.py"))
DENIAL = b'{"error":"access denied"}'


def verify_stock(path, phase):
    """Inspect the private saved records independently of the client view."""
    files = snapshot(path)
    north, book, west = [json.loads(files[k]) for k in LOCAL]
    s = book["k1"]
    trip = s["trips"].get("load-0")
    inbound = trip and trip["arrived"] is None and not trip["held"]
    held = trip and trip["held"] and not book["released"]
    credited = trip and trip["arrived"] is not None
    RIGHTS["check_stock"](
        phase, north=north["stock"], stamps=s["stamps"], transit=trip["paid"]["amount"] if inbound else 0,
        booked=west["booked"], intake=west["confirmed"], local=west["stock"], spent=west["spent"],
        held=trip["paid"]["amount"] if held else 0,
        held_for=trip["paid"]["owner"].removesuffix(" guild") if held else None,
        received=trip["paid"]["amount"] if credited else 0, received_at=trip["arrived"] if credited else None,
        free=s["plan"]["room"] - west["booked"] - west["confirmed"] - west["stock"])


def reply(vault, actor):
    try:
        return encode(vault.view(actor))
    except Refused as error:
        return encode({"error": str(error)})


class Rights(TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        root = Path(temp.name)
        self.path = root / "trial"
        self.client = Vault.create(self.path, "ford")
        _, files = trace(root / "accepted", PATH)
        self.checkpoints = dict(zip(("start", "paid", "arrived", "local", "spent12"), files, strict=True))
        substitute(self.path, files[-1])
        command(self.client, "spend", amount=4)
        self.checkpoints["spent16"] = snapshot(self.path)
        _, recalls = trace(root / "return", ("send", "recall", "release"))
        self.checkpoints.update(held=recalls[-2], released=recalls[-1])

    def test_saved_tokens_and_effects(self):
        tokens = {}
        for phase, files in self.checkpoints.items():
            substitute(self.path, files)
            verify_stock(self.path, phase)
            actor = OWNER if phase in ("held", "released") else RECEIVER
            tokens[phase] = self.client.view(actor)["token"]
            if phase == "spent12":
                for vault in (self.client, Vault(self.path)):
                    RIGHTS["check_demand_eight"](**vault.demand(RECEIVER, 8))
            self.assertEqual(files, snapshot(self.path))
        other = Vault.create(self.path.parent / "other", "different-lot")
        command(other, "send")
        command(other, "arrive")
        tokens["other_lot"] = other.view(RECEIVER)["token"]
        replies = 0
        for probe in RIGHTS["PROBES"]:
            with self.subTest(probe=probe):
                substitute(self.path, self.checkpoints[probe.before])
                vault = Vault(self.path)
                actor = {"Northbank": OWNER, "Westgate": RECEIVER}.get(probe.actor, probe.actor)
                verify_stock(self.path, probe.before)
                try:
                    vault.apply(actor, tokens[probe.token_from], probe.action, amount=probe.amount)
                except Refused:
                    self.assertEqual(probe.before, probe.after)
                else:
                    self.assertNotEqual(probe.before, probe.after)
                    replies += 1
                self.assertEqual(self.checkpoints[probe.after], snapshot(self.path))
                self.assertEqual("ready", Vault(self.path).view(OWNER)["status"])
                verify_stock(self.path, probe.after)
        self.assertEqual((len(RIGHTS["PROBES"]), replies), (15, 4))

    def test_distinct_terminal_generation_even_with_same_address_and_owner(self):
        for phase, site, actor, operation in (("paid", "west", RECEIVER, "arrive"),
                                              ("held", "north", OWNER, "release")):
            files = self.checkpoints[phase]
            substitute(self.path, files)
            token = self.client.view(actor)["token"]
            self.client.rotate(REGISTRAR, site, 1, "replace")
            changed = snapshot(self.path)
            self.assertTrue(all(changed[k] == files[k] for k in LOCAL))
            for v in (self.client, Vault(self.path)):
                self.assertEqual({"status": "sealed"}, v.view(actor))
                with self.assertRaises(Refused):
                    v.apply(actor, token, operation, tick=6000 if site == "west" else 0)
                with self.assertRaises(Refused):
                    v.apply(RECEIVER, token, "withdraw")
                with self.assertRaises(Refused):
                    v.repair(actor)
            self.assertEqual(changed, snapshot(self.path))

    def test_no_view_or_old_withdrawal_across_access_rotation(self):
        replies = []
        for phase in ("paid", "arrived", "spent12", "held"):
            substitute(self.path, self.checkpoints[phase])
            if phase != "held":
                token = self.client.view(RECEIVER)["token"]
            with self.assertRaises(Refused):
                self.client.rotate(OWNER, "access", 1, "suspend")
            self.client.rotate(REGISTRAR, "access", 1, "suspend")
            hidden = snapshot(self.path)
            for v in (self.client, Vault(self.path)):
                for actor in (RECEIVER, "stranger"):
                    with patch.object(v, "_decision", side_effect=AssertionError("replayed private balances")):
                        replies.append(reply(v, actor))
                    self.assertEqual(hidden, snapshot(self.path))
                with self.assertRaises(Refused):
                    v.demand(RECEIVER, 8)
            self.client.rotate(REGISTRAR, "access", 2, "restore")
            if phase == "arrived":
                with self.assertRaises(Refused):
                    self.client.apply(RECEIVER, token, "withdraw")
                with self.assertRaises(Refused):
                    command(self.client, "recall")
                command(Vault(self.path), "withdraw")
                verify_stock(self.path, "local")
            elif phase == "held":
                replies.append(reply(self.client, RECEIVER))
                verify_stock(self.path, "held")
        RIGHTS["check_denied"](DENIAL, *replies)

    def test_replacement_during_repair_blocks_completion(self):
        substitute(self.path, self.checkpoints["held"])
        with self.assertRaises(Cut):
            command(self.client, "release", cut=interrupt(2))
        self.client.rotate(REGISTRAR, "north", 1, "replace")
        before = snapshot(self.path)
        with self.assertRaises(Refused):
            Vault(self.path).repair(OWNER)
        self.assertEqual(before, snapshot(self.path))
        self.assertEqual({"status": "sealed"}, self.client.view(OWNER))
