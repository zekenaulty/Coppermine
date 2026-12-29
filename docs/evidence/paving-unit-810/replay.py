"""Run from this directory. Only the driver and observer know who placed X."""

from contextlib import closing
import json
import sqlite3
from pathlib import Path
from tempfile import TemporaryDirectory

from paving import JOB, INITIAL, create, exclusive, free, Hold, repair, resolve, station, take


def interrupted(root, payer):
    create(root)
    if payer == "station":
        # Ordinary order is debit, then successful placement. Lose just the debit.
        (root / "drawer").write_bytes(station(INITIAL - 1))
        resolve(root, JOB, "paid")
        (root / "drawer").write_bytes(station(INITIAL))
    elif payer == "helper":
        with exclusive(root) as db:
            db.execute("INSERT INTO placements VALUES (?, 'helper', 'personal-1')", (JOB.cell,))
    else:
        raise ValueError(payer)
    (root / "site.db").rename(root / "offline")


def observe(root, store="site.db"):
    """Actual effects through a fresh connection, independent of returns and intent."""
    uri = (root / store).resolve().as_uri()
    with closing(sqlite3.connect(uri + "?mode=ro", uri=True)) as db:
        return dict(placements=db.execute("SELECT * FROM placements").fetchall(),
                    withdrawals=db.execute("SELECT * FROM takes ORDER BY token").fetchall())


def attempt(fn, *args):
    try:
        return fn(*args)
    except Hold:
        return "held"


def trial(root, payer):
    interrupted(root, payer)
    before = json.loads((root / "drawer").read_bytes())
    placed = observe(root, "offline")["placements"]
    before.update(cell=JOB.cell, block="stone_bricks" if any(p[0] == JOB.cell for p in placed) else "air",
                  other_gap=True)
    unknown = [attempt(repair, root), attempt(take, root, "early", "D"),
               attempt(resolve, root, JOB, "paid")]
    (root / "offline").rename(root / "site.db")
    if payer == "helper":
        # Seeing a helper brick is not a refusal. Fence the pending worker first.
        resolve(root, JOB, "cancelled")
    available = repair(root)
    before_draw = json.loads((root / "drawer").read_bytes())["quantity"]
    drawn = take(root, "one", available[0])
    late = attempt(resolve, root, JOB, "paid")
    repair(root)
    return dict(restart=before, unknown=unknown, quantity=before_draw, free=available,
                drawn=drawn, late=late, after=free(root), **observe(root))


def replay():
    with TemporaryDirectory() as tmp:
        return {payer: trial(Path(tmp) / payer, payer) for payer in ("station", "helper")}


if __name__ == "__main__":
    print(json.dumps(replay(), sort_keys=True, indent=2))
