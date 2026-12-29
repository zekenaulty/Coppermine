"""One simulated road crew. Only the consumer owns the effect and its outcome."""

from contextlib import closing
from dataclasses import asdict, dataclass
import json
import sqlite3

from scripts.k1.book import RECEIVER, Refused
from scripts.k2.seal import encode
from .contract import LOT, UNITS, Request, request

LIMIT = 32


class Sealed(Refused):
    """No evidence sufficient to expose inventory."""


def stage(cut, name):
    if cut:
        cut(name)


def validate(req):
    if (not isinstance(req, Request) or not isinstance(req.key, str) or not 0 < len(req.key) <= 64
            or not isinstance(req.units, tuple) or not 0 < len(req.units) <= len(UNITS)
            or any(type(u) is not int or u not in UNITS for u in req.units)
            or req.units != tuple(sorted(set(req.units)))
            or req.beneficiary != RECEIVER or req.lot != LOT or req.terminal != 1
            or any(type(i) is not int for i in (req.revision, req.access, req.terminal))
            or req.access <= 0 or req.access % 2 == 0):
        raise Refused("invalid request")


def connect(path):
    # A missing consumer is never silently recreated with an empty outcome history.
    return sqlite3.connect(path.resolve().as_uri() + "?mode=rw", uri=True, timeout=0)


def provision(path):
    with closing(sqlite3.connect(path)) as db:
        db.executescript("""
            CREATE TABLE site(id INTEGER PRIMARY KEY CHECK(id=1), access, terminal, attempts);
            INSERT INTO site VALUES(1, 1, 1, 0);
            CREATE TABLE attempts(seq INTEGER PRIMARY KEY, name TEXT UNIQUE, body BLOB, outcome TEXT);
            CREATE TABLE tiles(lot TEXT, unit INTEGER, beneficiary TEXT, terminal INTEGER, name TEXT,
                               PRIMARY KEY(lot, unit));
        """)


def tiles(db):
    return db.execute("SELECT lot,unit,beneficiary,terminal,name FROM tiles ORDER BY unit").fetchall()


def placements(req):
    return [(req.lot, u, req.beneficiary, req.terminal, req.key) for u in req.units]


@dataclass
class History:
    access: int
    attempts: dict
    grants: list
    pending: Request | None
    remaining: tuple

    @property
    def revision(self):
        return len(self.attempts)


def history(db):
    """Read a bounded consumer ledger and verify exact placements, not just counts."""
    row = db.execute("SELECT access,terminal,attempts FROM site WHERE id=1").fetchone()
    if not row or any(type(i) is not int for i in row):
        raise Sealed()
    access, terminal, count = row
    if access <= 0:
        raise Sealed()
    if access % 2 == 0:
        raise Refused("access denied")
    if terminal != 1 or not 0 <= count <= LIMIT:
        raise Sealed()
    attempts, grants, expected = {}, [], []
    pending = None
    used = set()
    last_access = 1
    for seq, name, body, outcome in db.execute("SELECT seq,name,body,outcome FROM attempts ORDER BY seq"):
        if (seq != len(attempts) or seq >= count or pending is not None or
                outcome not in ("pending", "granted", "fenced")):
            # A split outcome cannot be resolved by peeking at the test observer.
            raise Sealed()
        try:
            req = request(json.loads(body))
            validate(req)
            if (encode(asdict(req)) != body or req.key != name or req.revision != seq
                    or not last_access <= req.access <= access or used.intersection(req.units)):
                raise Sealed()
        except (ValueError, TypeError, KeyError, RecursionError):
            raise Sealed() from None
        attempts[name] = req, outcome
        last_access = req.access
        if outcome == "pending":
            pending = req
        elif outcome == "granted":
            grants.append(req)
            used.update(req.units)
            expected.extend(placements(req))
    if len(attempts) != count or sorted(expected) != tiles(db):
        raise Sealed()
    return History(access, attempts, grants, pending, tuple(u for u in UNITS if u not in used))


def prepare(db, req, cut):
    """Reserve this revision outside the local rewind. No tile has been laid yet."""
    with db:
        db.execute("INSERT INTO attempts VALUES(?,?,?, 'pending')",
                   (req.revision, req.key, encode(asdict(req))))
        db.execute("UPDATE site SET attempts=attempts+1")
    stage(cut, "intent")


def finish(db, req, grant, cut):
    """A late worker and the recovery fence compete on exactly the same pending row."""
    with db:
        changed = db.execute("""
            UPDATE attempts SET outcome=? WHERE seq=? AND name=? AND body=? AND outcome='pending'
        """, ("granted" if grant else "fenced", req.revision, req.key, encode(asdict(req))))
        if changed.rowcount != 1:
            raise Refused("attempt already decided")
        if grant:
            db.executemany("INSERT INTO tiles VALUES(?,?,?,?,?)", placements(req))
            stage(cut, "effect")
        else:
            stage(cut, "fencing")
    stage(cut, "committed" if grant else "fenced")
