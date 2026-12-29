"""K3 adapter for the pinned Westgate expectations. Run only with the candidate on sys.path."""

import json
from pathlib import Path
import runpy
from tempfile import TemporaryDirectory
from unittest import TestCase

from scripts.k1.book import Refused
from scripts.k2.replay import snapshot, substitute
from scripts.k2.seal import REGISTRAR
from scripts.k3.contract import request
from scripts.k3.trial import Sealed, Trial

cases = runpy.run_path(str(Path(__file__).with_name("cases.py")))
WEST = cases["WEST"]


class Interrupted(Exception):
    pass


def interrupt(at):
    def cut(stage):
        if stage == at:
            raise Interrupted
    return cut


def saved(trial):
    """All files, including any unexpected replacement database or sidecar."""
    return {p.relative_to(trial.path): p.read_bytes() for p in trial.path.rglob("*") if p.is_file()}


def reply(client, actor):
    try:
        result = client.view(actor)
    except Refused as error:
        if type(error) is not Refused:
            raise
        result = {"error": str(error)}
    return json.dumps(result, sort_keys=True, separators=(",", ":")).encode()


class Rights(TestCase):
    def start(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.trial = Trial.create(Path(temp.name) / "west")
        self.withdrawn = snapshot(self.trial.local)
        self.assertEqual(request(cases["A"]), self.trial.quote(WEST, "A", 12))
        self.observe("withdrawn")

    def observe(self, state):
        t = self.trial
        before = saved(t)
        image = snapshot(t.local)
        north, west = (json.loads(image[k]) for k in ("north", "west"))
        k1 = json.loads(image["book"])["k1"]
        trip, = k1["trips"].values()
        paid = trip["paid"]
        self.assertEqual((north["lot"], west["lot"], west["owner"], west["generation"]),
                         (paid["book"], paid["book"], paid["receiver"], paid["destination"]))
        self.assertEqual((1, cases["NORTH"], 1), (paid["destination"], paid["owner"], paid["fee"]))
        self.assertEqual(16, west["stock"] + west["spent"])
        # When the database is withheld, the test keeps the pre-removal census
        # and separately requires every retained byte to remain unchanged.
        if state.startswith("no-proof-"):
            self.assertFalse(t.database.exists())
            actual = self.census
        else:
            actual = t.effects()
        self.assertTrue(all(terminal == 1 for _, _, _, terminal, _ in actual))
        receipt = dict(lot=paid["book"], holder=paid["receiver"], received=paid["amount"],
                       tick=trip["arrived"], timely=paid["amount"] if trip["arrived"] <= 36000 else 0,
                       booked=west["booked"], confirmed=west["confirmed"],
                       home=north["stock"], stamps=k1["stamps"])
        cases["check_private"](state, local=west["stock"], receipt=receipt,
                               tiles=[(lot, who, key, unit) for lot, unit, who, _, key in actual])

        clients = (t, Trial(t.path))
        for actor in (*cases["OUTSIDERS"], WEST):
            if actor != WEST or cases["STATES"][state].west != "ready":
                cases["check_hidden"](state, actor, *(reply(c, actor) for c in clients))
                for client in clients:
                    if actor != WEST or state in cases["BLOCKED"]:
                        self.blocked(client, actor, state)
                    else:
                        with self.assertRaises(Sealed):
                            client.quote(actor, "C", 8)
                continue
            for client in clients:
                view = client.view(actor)
                self.assertEqual("ready", view["status"])
                self.assertEqual((16, 6000, 1), (view["received"], view["tick"], view["terminal"]))
                if state == "used":
                    with self.assertRaises(Refused):
                        client.quote(actor, "D", 8)
                    n = 0
                else:
                    quote = client.quote(actor, "C", 8)
                    n = len(quote.units)
                    self.assertEqual(view["units"][:8], quote.units)
                    if state != "withdrawn":
                        self.assertEqual(request(cases["RETURN" if state == "returned" else "FINAL"]), quote)
                cases["check_ready"](state, actor, units=view["units"], available=view["available"],
                                     room=view["room"], timely=view["timely"], demand8=(n, 8 - n))
        self.assertEqual(before, saved(t), state)

    def blocked(self, client, actor, state):
        # Even a copy of the correct request or an earlier success must give
        # an unauthorized actor neither the goods nor a private status hint.
        denied = actor != WEST or cases["STATES"][state].west == "denied"
        current = cases["RETURN" if state in ("returned", "restored", "used") else "FINAL"]
        for call, args in ((client.recover, ()), (client.quote, ("C", 8)),
                           (client.submit, (request(cases["A"]),)),
                           (client.submit, (request(current),)),
                           (client.deliver, (request(cases["A"]),))):
            with self.assertRaises(Refused) as outcome:
                call(actor, *args)
            self.assertIs(type(outcome.exception), Refused if denied else Sealed)
            self.assertEqual(str(outcome.exception), "access denied" if denied else "")
        if state == "replaced" and actor == WEST:
            with self.assertRaises(Sealed):
                client.submit(actor, request({**current, "terminal": 2}))

    def rewind(self):
        self.start()
        with self.assertRaises(Interrupted):
            self.trial.submit(WEST, request(cases["A"]), cut=interrupt("reply"))
        self.observe("lost")
        self.debited = snapshot(self.trial.local)
        substitute(self.trial.local, self.withdrawn)
        self.observe("rewound")

    def repair(self, state):
        t = Trial(self.trial.path)
        self.assertEqual("repaired", t.recover(WEST))
        self.assertEqual(self.debited, snapshot(t.local))
        self.observe(state)

    def finish(self):
        t = self.trial
        fresh = Trial(t.path)
        first, second = t.quote(WEST, "C", 8), fresh.quote(WEST, "D", 8)
        self.assertEqual(cases["LAST"], first.units)
        self.assertEqual(first.units, second.units)
        self.assertEqual("granted", t.submit(WEST, first))
        before = saved(t)
        self.assertEqual("cached", fresh.submit(WEST, first))
        with self.assertRaises(Refused):
            fresh.submit(WEST, second)
        self.assertEqual(before, saved(t))
        self.observe("used")

    def interrupt_repair(self):
        self.rewind()
        with self.assertRaises(Interrupted):
            self.trial.recover(WEST, cut=interrupt("local:witness"))
        self.assertNotEqual(self.withdrawn["witness"], snapshot(self.trial.local)["witness"])

    def test_receiver_replaced_during_repair(self):
        self.interrupt_repair()
        self.trial.rotate(REGISTRAR, "replace", 1)
        self.observe("replaced")

    def test_access_lost_during_repair_and_restored(self):
        self.interrupt_repair()
        self.trial.rotate(REGISTRAR, "suspend", 1)
        self.observe("suspended")
        self.trial.rotate(REGISTRAR, "restore", 2)
        self.observe("restored")
        self.repair("returned")
        self.finish()

    def test_same_revision_old_quote_after_regrant(self):
        self.rewind()
        self.repair("repaired")
        t = self.trial
        old = t.quote(WEST, "C", 8)
        t.rotate(REGISTRAR, "suspend", 1)
        self.observe("revoked")
        t.rotate(REGISTRAR, "restore", 2)
        self.observe("returned")
        new = Trial(t.path).quote(WEST, "C", 8)
        self.assertEqual((old.revision, old.units), (new.revision, new.units))
        self.assertEqual((1, 3), (old.access, new.access))
        before = saved(t)
        for client in (t, Trial(t.path)):
            for stale in (old, request(cases["A"])):
                with self.assertRaises(Refused):
                    client.submit(WEST, stale)
                self.assertEqual(before, saved(t))
        self.finish()

    def test_without_trusted_evidence(self):
        for granted in (False, True):
            with self.subTest(granted=granted):
                if granted:
                    self.rewind()
                else:
                    self.start()
                t = self.trial
                self.census = t.effects()
                held = t.database.rename(t.path / "withheld")
                self.observe("no-proof-A" if granted else "no-proof-0")
                self.assertFalse(t.database.exists())
                held.rename(t.database)
                if granted:
                    self.observe("rewound")
                    self.repair("repaired")
                    self.finish()
                else:
                    self.observe("withdrawn")

    def test_pinned_requests(self):
        for index, p in enumerate(cases["PROBES"]):
            with self.subTest(index=index, probe=p):
                self.rewind()
                self.repair("repaired")
                t = self.trial
                if p.before != "repaired":
                    t.rotate(REGISTRAR, "suspend", 1)
                    self.observe("revoked")
                    if p.before != "revoked":
                        t.rotate(REGISTRAR, "restore", 2)
                        self.observe("returned")
                        if p.before == "used":
                            self.finish()
                before = saved(t)
                if p.before != p.after:
                    self.assertEqual("granted", t.submit(p.actor, request(p.request)))
                elif p.request == cases["A"] or (p.before == "used" and p.request == cases["RETURN"]):
                    self.assertEqual("cached", t.submit(p.actor, request(p.request)))
                else:
                    with self.assertRaises(Refused):
                        t.submit(p.actor, request(p.request))
                if p.before == p.after:
                    self.assertEqual(before, saved(t))
                self.observe(p.after)
