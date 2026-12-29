"""Guard a withdrawn K2 lot with one separately retained, transactional consumer."""

from contextlib import closing, contextmanager
from pathlib import Path
import sqlite3

from scripts.k1.book import RECEIVER, Refused
from scripts.k2.replay import command
from scripts.k2.seal import REGISTRAR, Vault, encode
from . import consumer
from .consumer import Sealed, stage
from .contract import LOT, Request

START = [["send", 0, 0], ["arrive", 0, 6000], ["withdraw", 0, 0]]


class Trial:
    def __init__(self, path):
        self.path = Path(path)
        self.local = self.path / "k2"
        self.database = self.path / "road.sqlite"
        self.vault = Vault(self.local)

    @classmethod
    def create(cls, path):
        trial = cls(path)
        trial.path.mkdir()
        vault = Vault.create(trial.local, LOT)
        for action, _, _ in START:
            command(vault, action)
        consumer.provision(trial.database)
        return trial

    def effects(self):
        """Trusted test observer. Read actual tiles through a separate connection."""
        with closing(consumer.connect(self.database)) as db:
            return consumer.tiles(db)

    @contextmanager
    def _locked(self, actor, *, registrar=False):
        if actor != (REGISTRAR if registrar else RECEIVER):
            raise Refused("access denied")
        try:
            # Share the K2 lock across both stores, including each recovery publication.
            with self.vault._lock(actor, registrar=registrar) as fd, closing(consumer.connect(self.database)) as db:
                yield db, fd
        except (sqlite3.Error, OSError) as error:
            raise Sealed() from error

    def rotate(self, actor, operation, expected):
        """Change consumer authority outside the four-file rewind."""
        with self._locked(actor, registrar=True) as (db, _), db:
            row = db.execute("SELECT access,terminal FROM site WHERE id=1").fetchone()
            if not row or any(type(i) is not int or i <= 0 for i in row):
                raise Sealed()
            access, site = row
            if type(expected) is not int:
                raise Refused("invalid generation")
            if operation == "replace" and site == expected:
                db.execute("UPDATE site SET terminal=terminal+1")
            elif access == expected and operation == ("suspend" if access % 2 else "restore"):
                db.execute("UPDATE site SET access=access+1")
            else:
                raise Refused("invalid rotation")

    def _prefix(self, history):
        """Only exact prefixes of accepted debits can be safely completed."""
        checked = self.vault._check(RECEIVER)
        if checked is None:
            raise Sealed()
        record, state, actual = checked
        events = START + [["spend", len(g.units), 0] for g in history.grants]
        done = len(record["events"])
        if (record["lot"] != LOT or record["directory"] != {"north": 1, "west": 1, "access": 1}
                or done < len(START) or events[:done] != record["events"]
                or record["pending"] is not None and events[done:done+1] != [record["pending"]]):
            raise Sealed()
        return record, state, actual, events[done:]

    def view(self, actor):
        try:
            with self._locked(actor) as (db, _):
                history = consumer.history(db)
                _, shipment, _, missing = self._prefix(history)
                if missing or history.pending or (history.revision >= consumer.LIMIT and history.remaining):
                    raise Sealed()
                balances = shipment.balances()
                balances["shipping_grant"] = balances.pop("grant")
                return dict(status="ready", units=history.remaining, revision=history.revision,
                            access=history.access, terminal=1, **balances)
        except Refused as error:
            if not isinstance(error, Sealed) and str(error) != "sealed":
                raise
            return {"status": "sealed"}

    def demand(self, actor, quantity):
        view = self.view(actor)
        if view["status"] != "ready":
            raise Sealed()
        if type(quantity) is not int or quantity <= 0:
            raise Refused("invalid demand")
        covered = min(quantity, len(view["units"]))
        return covered, quantity - covered

    def quote(self, actor, key, demand):
        view = self.view(actor)
        if view["status"] != "ready":
            raise Sealed()
        if type(demand) is not int or demand <= 0 or not view["units"]:
            raise Refused("no demand or stock")
        req = Request(key, view["units"][:demand], view["revision"], view["access"])
        consumer.validate(req)
        return req

    def _debit(self, db, fd, cut):
        """Replay missing local accounting only. Never call the effect here."""
        history = consumer.history(db)
        record, shipment, actual, missing = self._prefix(history)
        if history.pending:
            raise Sealed()

        def published(name):
            stage(cut, "local:" + name)

        for event in missing:
            if record["pending"] is None:
                shipment.change(*event)
                record["pending"] = event
                self.vault._write(fd, "witness", encode(record), published)
            self.vault._finish(fd, record, shipment, actual, False, published)
            actual = shipment.images()
        return len(missing)

    def submit(self, actor, req, cut=None):
        with self._locked(actor) as (db, fd):
            history = consumer.history(db)
            consumer.validate(req)
            _, _, _, missing = self._prefix(history)
            if req.access != history.access:
                raise Refused("stale grant")
            if history.pending:
                raise Sealed()
            previous = history.attempts.get(req.key)
            if previous == (req, "granted"):
                return "cached"
            if missing:
                raise Sealed()
            if (previous or req.revision != history.revision or history.revision >= consumer.LIMIT
                    or not set(req.units).issubset(history.remaining)):
                raise Refused("stale or overlapping claim")
            consumer.prepare(db, req, cut)
            consumer.finish(db, req, True, cut)
            self._debit(db, fd, cut)
            stage(cut, "reply")
            return "granted"

    def deliver(self, actor, req, cut=None):
        """A delayed consumer callback may finish only its exact, still-current intent."""
        with self._locked(actor) as (db, fd):
            history = consumer.history(db)
            consumer.validate(req)
            _, _, _, missing = self._prefix(history)
            if missing or history.pending != req or history.access != req.access:
                raise Refused("no active claim")
            consumer.finish(db, req, True, cut)
            self._debit(db, fd, cut)
            stage(cut, "reply")
            return "granted"

    def fence(self, actor, req, cut=None):
        """Conditionally cancel this attempt. A grant that won the race is never undone."""
        with self._locked(actor) as (db, _):
            history = consumer.history(db)
            consumer.validate(req)
            self._prefix(history)
            if history.pending != req or history.access != req.access:
                raise Refused("no active claim")
            consumer.finish(db, req, False, cut)
            return "fenced"

    def recover(self, actor, cut=None):
        with self._locked(actor) as (db, fd):
            history = consumer.history(db)
            self._prefix(history)
            if history.pending:
                consumer.finish(db, history.pending, False, cut)
            count = self._debit(db, fd, cut)
            stage(cut, "reply")
            return "repaired" if count else "fenced" if history.pending else "current"
