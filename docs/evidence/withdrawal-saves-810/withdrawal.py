"""One closed table and one recipient. Run only in a fresh fixture from replay.py."""

from contextlib import contextmanager
import fcntl
import json
import os
from pathlib import Path
import sys

TABLE = Path("table")
RECIPIENT = Path("recipient")
# The installation, item, unit generation and destination are fixed for this test.
IDS = {name: f"T1/stone_bricks/D1/{name}/R1" for name in ("A", "B")}
FREE = {"quantity": 68, "take": None, "settled": False}


class Sealed(Exception):
    pass


def checkpoint(point, fault):
    if fault == point:
        os._exit(71)  # only this ephemeral writer, no exception unwinding
    if fault == "delay-" + point:
        print("staged", flush=True)
        if sys.stdin.readline() != "publish\n":
            raise Sealed


@contextmanager
def writer(side):
    # Stable local lock across replacement. Never hold both sides at once.
    fd = os.open(side, os.O_RDONLY | os.O_DIRECTORY)
    try:
        fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
        yield json.loads((side / "record").read_bytes()), fd
    finally:
        os.close(fd)


def publish(side, fd, record, name, fault):
    with (side / "staged").open("w") as out:
        json.dump(record, out, sort_keys=True)
        out.flush()
        os.fsync(out.fileno())
    checkpoint("before-" + name, fault)
    os.replace(side / "staged", side / "record")
    os.fsync(fd)
    checkpoint("after-" + name, fault)


def debit(key, fault):
    with writer(TABLE) as (t, fd):
        if t == FREE:
            publish(TABLE, fd, dict(quantity=67, take=key, settled=False), "debit", fault)
            return "pending"
        if t == dict(quantity=67, take=key, settled=False):
            return "pending"
        if t == dict(quantity=67, take=key, settled=True):
            return "settled"
        raise Sealed  # another take already owns D or the record disagrees


def validate(r):
    if not isinstance(r, dict) or set(r) != {"output", "received"}:
        raise Sealed
    seen = r["received"]
    if (not isinstance(seen, list) or any(item not in IDS.values() for item in seen)
            or len(set(seen)) != len(seen) or type(r["output"]) is not int
            or not 0 <= r["output"] <= len(seen)):
        raise Sealed


def receive(key, fault, continuity):
    with writer(RECIPIENT) as (r, fd):
        validate(r)
        if key in r["received"]:
            return  # the output can already be used
        if continuity != "stable":
            raise Sealed  # an empty prefix may have lost an acknowledged delivery
        r["received"].append(key)
        r["output"] += 1
        publish(RECIPIENT, fd, r, "delivery", fault)


def use(fault):
    with writer(RECIPIENT) as (r, fd):
        validate(r)
        if not r["output"]:
            raise Sealed
        r["output"] -= 1  # use removes the unit but retains its delivery ID
        publish(RECIPIENT, fd, r, "use", fault)
        return "used"


def finish(key, fault, *, control=False):
    with writer(TABLE) as (t, fd):
        done = dict(quantity=67, take=key, settled=True)
        if t != done:
            expected = FREE if control else dict(quantity=67, take=key, settled=False)
            if t != expected:
                raise Sealed
            publish(TABLE, fd, done, "settlement", fault)
    return "settled"


def transfer(key, fault, continuity):
    if continuity == "table-uncertain":
        raise Sealed
    if debit(key, fault) == "settled":
        return "settled"
    receive(key, fault, continuity)
    if fault == "lost-reply":
        return "no-reply"
    return finish(key, fault)


def output_first(key, fault):
    # Volatile draw, save output, only then save the table. Even keep receiver dedup.
    with writer(TABLE) as (t, _):
        if t == dict(quantity=67, take=key, settled=True):
            return "settled"
        if t != FREE:
            raise Sealed
    receive(key, fault, "stable")
    return finish(key, fault, control=True)


def main(action, token, fault, continuity):
    try:
        if action == "use":
            return use(fault)
        if action == "control":
            return output_first(IDS[token], fault)
        if action == "take":
            return transfer(IDS[token], fault, continuity)
        raise ValueError(action)
    except (Sealed, OSError, ValueError):
        return "sealed"


if __name__ == "__main__":
    print(main(*sys.argv[1:]))
