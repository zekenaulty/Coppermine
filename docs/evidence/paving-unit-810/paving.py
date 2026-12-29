"""One fictional receipt authority, one separately restorable drawer. No game I/O."""

from contextlib import closing, contextmanager
from dataclasses import asdict, dataclass
import json
import sqlite3

RESERVE = 64
UNITS = ("D", "E", "F", "G")
INITIAL = RESERVE + len(UNITS)


@dataclass(frozen=True)
class Claim:
    owner: str = "Westgate"
    installation: str = "table-7"
    assignment: str = "plan-9"
    cell: str = "overworld:16,64,0"
    generation: int = 2
    unit: str = "D"
    attempt: str = "stationary-1"

    def key(self):
        return json.dumps(asdict(self), sort_keys=True)


JOB = Claim()


class Hold(Exception):
    """No permission to use the contested stock."""


def station(quantity):
    return json.dumps({"item": "stone_bricks", "slot": 0, "quantity": quantity,
                       "reserve": RESERVE, "owner": JOB.owner, "installation": JOB.installation,
                       "assignment": JOB.assignment}, sort_keys=True).encode()


def create(root):
    root.mkdir()
    (root / "drawer").write_bytes(station(INITIAL))
    with closing(sqlite3.connect(root / "site.db")) as db, db:
        db.executescript("""
            CREATE TABLE intent(binding TEXT, decision TEXT);
            CREATE TABLE placements(cell TEXT, paid_by TEXT, brick TEXT);
            CREATE TABLE takes(token TEXT PRIMARY KEY, brick TEXT UNIQUE);
        """)
        db.execute("INSERT INTO intent VALUES (?, 'pending')", (JOB.key(),))


@contextmanager
def exclusive(root):
    # All three clients must reach this authority. An outage cannot reinitialize it.
    try:
        uri = (root / "site.db").resolve().as_uri()
        with closing(sqlite3.connect(uri + "?mode=rw", uri=True, timeout=0)) as db, db:
            db.execute("BEGIN IMMEDIATE")
            yield db
    except (sqlite3.Error, OSError) as error:
        raise Hold("unavailable") from error


def resolve(root, claim, decision, cut=lambda _: None):
    """The original callback and the cancellation compete for one pending intent."""
    if claim.key() != JOB.key() or decision not in ("paid", "cancelled"):
        raise Hold("wrong claim")
    with exclusive(root) as db:
        changed = db.execute("UPDATE intent SET decision=? WHERE binding=? AND decision='pending'",
                             (decision, claim.key()))
        if changed.rowcount != 1 or db.execute("SELECT count(*) FROM intent").fetchone() != (1,):
            raise Hold("no outstanding attempt")
        if decision == "paid":
            if db.execute("SELECT 1 FROM placements WHERE cell=?", (claim.cell,)).fetchone():
                raise Hold("already paved")
            db.execute("INSERT INTO placements VALUES (?, 'station', ?)", (claim.cell, claim.unit))
        cut("deciding")
    cut("decided")


def entitlement(db):
    """Read the bound outcome, never the observer's placement history or payer."""
    rows = db.execute("SELECT binding, decision FROM intent").fetchall()
    if rows == [(JOB.key(), "paid")]:
        stock = UNITS[1:]
    elif rows == [(JOB.key(), "cancelled")]:
        stock = UNITS
    else:
        raise Hold("unproven")
    drawn = {r[0] for r in db.execute("SELECT brick FROM takes")}
    if not drawn.issubset(stock):
        raise Hold("conflicting uses")
    return tuple(u for u in stock if u not in drawn)


def reconcile(root, db, *, publish=False, cut=lambda _: None):
    stock = entitlement(db)
    target = RESERVE + len(stock)
    local = (root / "drawer").read_bytes()
    if local != station(target):
        # This tiny closed fixture has only a rollback to a larger prefix.
        # An unrelated quantity change cannot be explained on a real drawer.
        if not publish or local not in (station(n) for n in range(target + 1, INITIAL + 1)):
            raise Hold("unreconciled")
        temp = root / "drawer.next"
        temp.write_bytes(station(target))
        cut("staged")
        temp.replace(root / "drawer")
        cut("published")
    return stock


def repair(root, cut=lambda _: None):
    with exclusive(root) as db:
        return reconcile(root, db, publish=True, cut=cut)


def free(root):
    with exclusive(root) as db:
        return reconcile(root, db)


def take(root, token, brick, cut=lambda _: None):
    """Independent authorized drawer caller. It never runs builder or repair code."""
    with exclusive(root) as db:
        stock = reconcile(root, db)
        if brick not in stock:
            raise Hold("unavailable brick")
        db.execute("INSERT INTO takes VALUES (?, ?)", (token, brick))
        cut("taking")
    # Even if the read model is stale on return, the take itself survives.
    cut("taken")
    return brick
