"""Run the K2 rollback, a transactional consumer and an intentionally split effect."""

from contextlib import closing
from dataclasses import replace
import json
from pathlib import Path
from tempfile import TemporaryDirectory

from scripts.k1.book import RECEIVER, Refused
from scripts.k2.replay import snapshot, substitute
from . import consumer
from .contract import Request
from .trial import Trial


class Cut(Exception):
    """Injected exception at a named stage."""


def stop_at(name, occurrence=1):
    def hook(stage):
        nonlocal occurrence
        if stage == name:
            occurrence -= 1
            if not occurrence:
                raise Cut(stage)
    return hook


def attempt(method, *args):
    try:
        return method(*args)
    except Refused:
        return "refused"
    except Cut:
        return "lost"


def id_only(path):
    """Negative control. Each distinct successful ID extends the road independently."""
    trial = Trial.create(path)
    before = snapshot(trial.local)
    a = trial.quote(RECEIVER, "A", 12)
    with closing(consumer.connect(trial.database)) as db:
        # Deliberately omit uniqueness by lot and unit. Only the request ID is deduplicated.
        db.executescript("""
            DROP TABLE tiles;
            CREATE TABLE tiles(lot,unit,beneficiary,terminal,name);
            CREATE TABLE successes(name TEXT PRIMARY KEY);
        """)

        def unguarded(req, cut=None):
            if db.execute("SELECT 1 FROM successes WHERE name=?", (req.key,)).fetchone():
                return "cached"
            token = trial.vault.view(RECEIVER)["token"]
            trial.vault.apply(RECEIVER, token, "spend", amount=len(req.units))
            with db:
                db.execute("INSERT INTO successes VALUES(?)", (req.key,))
                db.executemany("INSERT INTO tiles VALUES(?,?,?,?,?)", consumer.placements(req))
            consumer.stage(cut, "reply")
            return "granted"

        lost = attempt(unguarded, a, stop_at("reply"))
        substitute(trial.local, before)
        retry = unguarded(a)
        b = unguarded(replace(a, key="B"))
    return dict(replies=[lost, retry, b], displayed=trial.vault.view(RECEIVER)["available"],
                effects=trial.effects())


def split_start(path, apply_effect):
    """Negative control. The observer can see a tile which recovery cannot establish."""
    trial = Trial.create(path)
    a = trial.quote(RECEIVER, "A", 12)
    with closing(consumer.connect(trial.database)) as db:
        consumer.prepare(db, a, None)
        with db:
            db.execute("UPDATE attempts SET outcome='uncertain'")
        if apply_effect:
            with db:
                db.executemany("INSERT INTO tiles VALUES(?,?,?,?,?)", consumer.placements(a))
        evidence = (db.execute("SELECT * FROM site").fetchall(),
                    db.execute("SELECT seq,name,body,outcome FROM attempts").fetchall())
    return trial, a, evidence


def split(path, apply_effect):
    trial, a, evidence = split_start(path, apply_effect)
    return dict(local=snapshot(trial.local), evidence=evidence, effects=trial.effects(),
                view=trial.view(RECEIVER), replies=[attempt(trial.recover, RECEIVER),
                    attempt(trial.submit, RECEIVER, a), attempt(trial.submit, RECEIVER, replace(a, key="B"))])


def protected(path):
    t = Trial.create(path)
    before = snapshot(t.local)
    a = t.quote(RECEIVER, "A", 12)
    first = attempt(t.submit, RECEIVER, a, stop_at("reply"))
    after = snapshot(t.local)
    substitute(t.local, before)
    t = Trial(path)
    closed = t.view(RECEIVER)
    retry = attempt(t.submit, RECEIVER, a)
    b = attempt(t.submit, RECEIVER, replace(a, key="B"))
    cut = attempt(t.recover, RECEIVER, stop_at("local:book"))
    reopened = Trial(path)
    while_repairing = reopened.view(RECEIVER)
    repair = reopened.recover(RECEIVER)
    identical = snapshot(t.local) == after
    remainder = reopened.view(RECEIVER)
    last = t.quote(RECEIVER, "C", 8)
    overlap = attempt(t.submit, RECEIVER, replace(last, key="D", units=(10, 11, 12, 13)))
    paid = t.submit(RECEIVER, last)
    cached = Trial(path).submit(RECEIVER, last)
    return dict(first=first, rewind=closed, retry=retry, B=b, interrupted=cut, during=while_repairing,
                repair=repair, identical=identical, remainder=remainder, overlap=overlap,
                demand=8, last=last.units, replies=[paid, cached], effects=t.effects(), final=t.view(RECEIVER))


def non_grant(path):
    trial = Trial.create(path)
    a = trial.quote(RECEIVER, "A", 12)
    cut = attempt(trial.submit, RECEIVER, a, stop_at("intent"))
    held = trial.view(RECEIVER)
    fence = Trial(path).recover(RECEIVER)
    late = attempt(trial.deliver, RECEIVER, a)
    fresh = trial.quote(RECEIVER, "B", 12)
    result = trial.submit(RECEIVER, fresh)
    return dict(first=cut, before_fence=held, recovery=fence, late=late, new=result,
                effects=trial.effects(), final=trial.view(RECEIVER))


def replay():
    with TemporaryDirectory() as temp:
        root = Path(temp)
        left, right = (split(root / str(x), x) for x in (False, True))
        same = [left.pop(key) for key in ("local", "evidence")] == [right.pop(key) for key in ("local", "evidence")]
        return dict(id_only=id_only(root / "control"), protected=protected(root / "protected"),
                    non_grant=non_grant(root / "negative"), identical_split_evidence=same,
                    split_before=left, split_after=right)


if __name__ == "__main__":
    print(json.dumps(replay(), sort_keys=True, indent=2))
