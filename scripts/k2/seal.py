"""One K1 lot across three independent saves and a separately retained decision record."""

from contextlib import contextmanager
from dataclasses import dataclass
import fcntl
import json
import os
from pathlib import Path

from scripts.k1.book import MINUTE, OWNER, RECEIVER, Plan, Refused, State

LOCAL = ("north", "book", "west")
REGISTRAR = "Fixture registrar"
MAX_EVENTS = 20  # send, arrive, withdraw, up to 16 single spends and one revocation
ACTIONS = {
    "send": OWNER, "take": OWNER, "recall": OWNER, "revoke": OWNER, "release": OWNER,
    "arrive": RECEIVER, "withdraw": RECEIVER, "spend": RECEIVER,
}


def encode(record):
    return json.dumps(record, sort_keys=True, separators=(",", ":"), allow_nan=False).encode()


@dataclass
class Shipment:
    """K1 retains the historical receipt. Only this wrapper decides current custody."""

    state: State
    withdrawn: bool = False
    spent: int = 0
    released: bool = False
    taken: int = 0

    @classmethod
    def start(cls, lot):
        if not isinstance(lot, str) or not 0 < len(lot) <= 100:
            raise ValueError("invalid lot")
        return cls(State.start(Plan(lot, room=16, whole_loads=True)))

    @property
    def token(self):
        return self.state.plan.name, self.state.revision

    @property
    def home(self):
        return self.state.home + self.released * 16 - self.taken

    @property
    def west(self):
        return self.state.received - self.spent

    @property
    def held(self):
        return self.state.held - self.released * 16

    @property
    def room(self):
        return self.state.plan.room - self.state.booked() - self.west

    @property
    def phase(self):
        if self.taken:
            return "taken"
        if self.released:
            return "released"
        if self.held:
            return "held"
        if self.withdrawn:
            return "collected"
        if self.state.received:
            return "confirmed"
        return "outbound" if self.state.booked() else "none"

    def change(self, action, amount=0, tick=0):
        s = self.state
        if (type(amount) is not int or type(tick) is not int or tick < 0
                or (action != "spend" and amount) or (action != "arrive" and tick)):
            raise Refused("invalid arguments")
        if action == "send" and self.phase == "none":
            s.dispatch(OWNER, s.quote(OWNER))
        elif action == "take" and self.phase in ("none", "released"):
            # A competing local consumer takes this exact source lot.
            self.taken = 16
        elif action == "arrive" and self.phase == "outbound":
            if tick < s.trips["load-0"].paid.due:
                raise Refused("too early")
            s.advance(tick)
        elif action == "withdraw" and self.phase == "confirmed":
            self.withdrawn = True
        elif action == "spend" and self.withdrawn and 0 < amount <= self.west:
            self.spent += amount
        elif action == "recall" and self.phase == "outbound":
            s.stop(OWNER, s.revision, "recall")
        elif action == "revoke" and not s.stopped and not self.taken:
            # Shipping authority may end. It cannot transfer an already accepted load back.
            s.stop(OWNER, s.revision, "revoked")
        elif action == "release" and self.held:
            self.released = True
        else:
            raise Refused("invalid transition")
        s.revision += 1
        s.audit()
        if (min(self.room, self.held, self.west, self.home - 16) < 0 or
                self.home + self.taken + s.booked() + self.west + self.spent + self.held != s.plan.stock):
            raise ValueError("unbalanced shipment")

    def balances(self):
        s = self.state
        trip = s.trips.get("load-0")
        timely = s.received if trip and trip.arrived is not None and trip.arrived <= 30 * MINUTE else 0
        return dict(phase=self.phase, home=self.home, taken=self.taken, stamps=s.stamps,
                    booked=s.booked(), received=s.received, timely=timely, held=self.held,
                    confirmed=self.west if not self.withdrawn else 0,
                    local=self.west if self.withdrawn else 0, available=self.west,
                    spent=self.spent, room=self.room, grant=s.grant, tick=s.now)

    def images(self):
        s = self.state
        lot = s.plan.name
        north = dict(lot=lot, site="Northbank", generation=s.source, owner=OWNER,
                     stock=self.home, taken=self.taken, released=self.released)
        west = dict(lot=lot, site="Westgate", generation=s.destination, owner=RECEIVER,
                    booked=s.booked(), confirmed=0 if self.withdrawn else self.west,
                    stock=self.west if self.withdrawn else 0, spent=self.spent,
                    withdrawn=self.withdrawn, grant=s.grant)
        book = dict(k1=json.loads(s.encode()), phase=self.phase, spent=self.spent, released=self.released)
        return dict(north=encode(north), book=encode(book), west=encode(west))


class Vault:
    """All participants must use the same Linux directory lock and access gate."""

    def __init__(self, path):
        self.root = Path(path)

    @classmethod
    def create(cls, path, lot):
        shipment = Shipment.start(lot)
        vault = cls(path)
        vault.root.mkdir()
        with vault._lock(OWNER) as fd:
            for key, data in shipment.images().items():
                vault._write(fd, key, data)
            vault._write(fd, "witness", encode(dict(
                lot=lot, events=[], pending=None, directory={"north": 1, "west": 1, "access": 1})))
        return vault

    @contextmanager
    def _lock(self, actor, *, registrar=False):
        if actor not in ((REGISTRAR,) if registrar else (OWNER, RECEIVER)):
            raise Refused("access denied")
        fd = os.open(self.root, os.O_RDONLY | os.O_DIRECTORY)
        try:
            try:
                fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
            except BlockingIOError:
                raise Refused("sealed") from None
            yield fd
        finally:
            os.close(fd)

    def _write(self, fd, key, data, cut=None):
        # A partial private write is ignored on reopen. Only the published name is read.
        pending = self.root / ".pending"
        with pending.open("wb") as stream:
            stream.write(data)
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(pending, self.root / (key + ".json"))
        os.fsync(fd)
        if cut:
            cut(key)

    def _read(self, key):
        try:
            return (self.root / (key + ".json")).read_bytes()
        except (FileNotFoundError, IsADirectoryError, PermissionError):
            return None

    def _record(self):
        """Read the authority and event envelope before looking at inventory."""
        raw = self._read("witness")
        if raw is None:
            return None
        try:
            record = json.loads(raw)
            if (not isinstance(record, dict) or set(record) != {"lot", "events", "pending", "directory"}
                    or encode(record) != raw or not isinstance(record["events"], list)
                    or len(record["events"]) > MAX_EVENTS):
                return None
            directory = record["directory"]
            if (not isinstance(directory, dict) or set(directory) != {"north", "west", "access"}
                    or any(type(n) is not int or n < 1 for n in directory.values())):
                return None
            events = record["events"].copy()
            if record["pending"] is not None:
                events.append(record["pending"])
            if len(events) > MAX_EVENTS or any(
                    not isinstance(e, list) or len(e) != 3 or e[0] not in ACTIONS for e in events):
                return None
            return record
        except (ValueError, TypeError, RecursionError):
            return None

    @staticmethod
    def _decision(record):
        """Reconstruct custody from accepted commands only after authorization."""
        try:
            current = Shipment.start(record["lot"])
            for event in record["events"]:
                current.change(*event)
            before = None
            if record["pending"] is not None:
                before = current.images()
                current.change(*record["pending"])
            return current, before
        except (ValueError, TypeError):
            return None

    def rotate(self, actor, key, expected, operation):
        """Fixture authority changes a live grant or replaces a site without rewriting the lot."""
        with self._lock(actor, registrar=True) as fd:
            record = self._record()
            if record is None or self._decision(record) is None:
                raise Refused("sealed")
            directory = record["directory"]
            allowed = "replace"
            if key == "access":
                allowed = "suspend" if directory[key] % 2 else "restore"
            if type(expected) is not int or directory.get(key) != expected or operation != allowed:
                raise Refused("stale or invalid rotation")
            directory[key] += 1
            self._write(fd, "witness", encode(record))

    def _check(self, actor, *, repairing=False):
        record = self._record()
        if record is None:
            return None
        directory = record["directory"]
        actions = {event[0] for event in record["events"]}
        pending = record["pending"]
        if pending is not None:
            actions.add(pending[0])
        stopped = actions.intersection(("revoke", "recall"))
        if actor == RECEIVER and (directory["access"] % 2 == 0 or (stopped and "arrive" not in actions)):
            raise Refused("access denied")
        if actor == OWNER and stopped and "arrive" in actions:
            if not repairing or not pending or pending[0] != "revoke":
                raise Refused("access denied")
        decision = self._decision(record)
        if decision is None:
            return None
        target, before = decision
        if directory["north"] != target.state.source or directory["west"] != target.state.destination:
            return None
        after = target.images()
        actual = {k: self._read(k) for k in LOCAL}
        for key in LOCAL:
            if actual[key] != after[key] and (before is None or actual[key] != before[key]):
                return None
        return record, target, actual

    def view(self, actor):
        """The two named participants share a fixture report while the grant is valid."""
        with self._lock(actor):
            result = self._check(actor)
            if result is None or result[0]["pending"] is not None:
                return {"status": "sealed"}
            record, current, _ = result
            token = (*current.token, record["directory"]["access"])
            return dict(status="ready", token=token, **current.balances())

    def demand(self, actor, quantity):
        if type(quantity) is not int or quantity <= 0:
            raise Refused("invalid demand")
        view = self.view(actor)
        if view["status"] != "ready":
            raise Refused("sealed")
        covered = min(view["available"], quantity)
        return dict(available=view["available"], covered=covered, missing=quantity - covered)

    def apply(self, actor, token, action, *, amount=0, tick=0, reverse=False, cut=None):
        with self._lock(actor) as fd:
            if ACTIONS.get(action) != actor:
                raise Refused("access denied")
            result = self._check(actor)
            if result is None or result[0]["pending"] is not None:
                raise Refused("sealed")
            record, target, actual = result
            if (not isinstance(token, tuple) or len(token) != 3 or any(type(n) is not int for n in token[1:])
                    or token != (*target.token, record["directory"]["access"])):
                raise Refused("stale request")
            target.change(action, amount, tick)
            record["pending"] = [action, amount, tick]
            self._write(fd, "witness", encode(record), cut)
            self._finish(fd, record, target, actual, reverse, cut)

    def repair(self, actor, *, reverse=False, cut=None):
        with self._lock(actor) as fd:
            result = self._check(actor, repairing=True)
            if result is None:
                raise Refused("sealed")
            record, target, actual = result
            pending = record["pending"]
            if pending is None or ACTIONS[pending[0]] != actor:
                raise Refused("no authorized repair")
            self._finish(fd, record, target, actual, reverse, cut)

    def _finish(self, fd, record, target, actual, reverse, cut):
        after = target.images()
        for key in reversed(LOCAL) if reverse else LOCAL:
            if after[key] != actual[key]:
                self._write(fd, key, after[key], cut)
        record["events"].append(record["pending"])
        record["pending"] = None
        self._write(fd, "witness", encode(record), cut)
