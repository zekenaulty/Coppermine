"""The parent observes actual output changes. It never shares those counts with a worker."""

from contextlib import contextmanager
import csv
import json
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory

WORKER = Path(__file__).resolve().with_name("withdrawal.py")
TABLE, RECIPIENT = "table/record", "recipient/record"
CUTS = [f"{edge}-{write}" for write in ("debit", "delivery", "settlement", "use")
        for edge in ("before", "after")]


class Trial:
    def __init__(self, root):
        self.root = root
        self.delivered = self.used = self.last = 0
        # The helper paid from elsewhere. D is available alongside E, F, G above 64.
        for path, state in [(TABLE, dict(quantity=68, take=None, settled=False)),
                            (RECIPIENT, dict(output=0, received=[]))]:
            (root / path).parent.mkdir()
            (root / path).write_text(json.dumps(state, sort_keys=True))

    def pair(self):
        return tuple((self.root / p).read_bytes() for p in (TABLE, RECIPIENT))

    def inspect(self):
        t, r = map(json.loads, self.pair())
        winner = t["take"].split("/")[-2] if t["take"] else "-"
        state = "settled" if t["settled"] else "pending" if t["take"] else "free"
        return dict(table=t["quantity"], owner=winner, status=state, output=r["output"],
                    ids="".join(i.split("/")[-2] for i in r["received"]) or "-")

    def observe(self):
        # One worker step can either publish a brick or use one, never both.
        # Observe only the real output field, even for a writer that never replied.
        now = json.loads((self.root / RECIPIENT).read_bytes())["output"]
        self.delivered += max(0, now - self.last)
        self.used += max(0, self.last - now)
        self.last = now

    def start(self, action, token, fault, continuity):
        return subprocess.Popen([sys.executable, "-I", "-B", str(WORKER), action, token, fault, continuity],
                                cwd=self.root, text=True, stdin=subprocess.PIPE, stdout=subprocess.PIPE)

    def finish(self, worker, resume=None):
        out, _ = worker.communicate(resume)
        self.observe()
        if worker.returncode == 71:
            return "exit"
        if worker.returncode:
            raise RuntimeError(f"unexpected worker failure {worker.returncode}")
        return out.strip()

    def run(self, token="A", fault="", action="take", continuity="stable"):
        return self.finish(self.start(action, token, fault, continuity))

    @contextmanager
    def delayed(self, target):
        action = "use" if target == "use" else "take"
        worker = self.start(action, "A", "delay-before-" + target, "stable")
        try:
            if worker.stdout.readline() != "staged\n":
                raise RuntimeError("writer did not stage")
            self.observe()
            yield
        finally:
            if self.finish(worker, "publish\n") not in ("settled", "used"):
                raise RuntimeError("delayed write never completed")

    def evidence(self, case, at_cut, attempts):
        return dict(case=case, at_cut=at_cut, attempts=" ".join(attempts), **self.inspect(),
                    delivered=self.delivered, used=self.used)

    def snapshot(self):
        state = self.inspect()
        return "/".join(str(state[k]) for k in ("table", "owner", "status", "ids", "output"))


@contextmanager
def fresh():
    with TemporaryDirectory(prefix="withdrawal-810-") as root:
        yield Trial(Path(root))


def interrupted(cut, order, action="take"):
    with fresh() as t:
        if cut.endswith("-use"):
            if t.run(fault="lost-reply") != "no-reply":
                raise RuntimeError("missing unsettled delivery")
            result = t.run(action="use", fault=cut)
        else:
            result = t.run(action=action, fault=cut)
        if result != "exit":
            raise RuntimeError(f"missed {cut}")
        before = t.snapshot()
        attempts = [f"{key}=" + t.run(key, action=action) for key in order]
        return t.evidence(f"{action}:{cut}:{order}", before, attempts)


def lost(consume):
    with fresh() as t:
        attempts = [t.run(fault="lost-reply")]
        if consume:
            attempts.append(t.run(action="use"))
        before = t.snapshot()
        attempts += [f"{key}=" + t.run(key) for key in "BAA"]
        return t.evidence("reply:used" if consume else "reply:available", before, attempts)


def delay(target):
    with fresh() as t:
        if target == "use" and t.run(fault="lost-reply") != "no-reply":
            raise RuntimeError("missing unsettled delivery")
        with t.delayed(target):
            before = t.snapshot()
            attempts = [f"{key}=" + t.run(key) for key in "AB"]
        attempts += [f"{key}=" + t.run(key) for key in "AB"]
        return t.evidence("delay:" + target, before, attempts)


def evidence_returned(side):
    # A fault is declared, never inferred from the shape of an old save.
    with fresh() as t:
        path = t.root / side
        original = path.read_bytes()
        if t.run(fault="lost-reply") != "no-reply" or t.run(action="use") != "used":
            raise RuntimeError("expected a real use")
        retained = path.read_bytes()
        path.write_bytes(original)
        before = t.snapshot()
        label = Path(side).parent.name
        attempts = [f"{key}=" + t.run(key, continuity=label + "-uncertain") for key in "BA"]
        yield t.evidence("missing:" + label, before, attempts)
        # Model access to the actual latest record again. Recovery has no backup.
        path.write_bytes(retained)
        before = t.snapshot()
        attempts = [f"{key}=" + t.run(key) for key in "BA"]
        yield t.evidence("returned:" + label, before, attempts)


def ambiguity():
    # Histories differ before restart. Compare the entire recovery input byte for byte.
    with fresh() as unseen, fresh() as spent:
        original = spent.pair()[1]
        if unseen.run(fault="after-debit") != "exit":
            raise RuntimeError("missed debit")
        if spent.run(fault="lost-reply") != "no-reply" or spent.run(action="use") != "used":
            raise RuntimeError("expected a real use")
        (spent.root / RECIPIENT).write_bytes(original)  # synthetic loss, outside the contract
        if unseen.pair() != spent.pair():
            raise RuntimeError("the histories are distinguishable")
        rows = []
        for case, t in (("unsent", unseen), ("spent-then-rewound", spent)):
            before = t.snapshot()
            attempts = [f"{key}=" + t.run(key, continuity="recipient-uncertain") for key in "AB"]
            rows.append(t.evidence("uncertain:" + case, before, attempts))
            # Deliberately give BOTH histories the same continuity premise. False on the second.
            attempts = [f"{key}=" + t.run(key) for key in "AB"]
            rows.append(t.evidence("trust:" + case, before, attempts))
        return rows


def cases():
    for action in ("control", "take"):
        for cut in CUTS:
            if action == "control" and cut.endswith(("-debit", "-use")):
                continue
            for order in ("AB", "BA"):
                yield interrupted(cut, order, action)
    for consume in (False, True):
        yield lost(consume)
    for target in ("debit", "delivery", "settlement", "use"):
        yield delay(target)
    for side in (TABLE, RECIPIENT):
        yield from evidence_returned(side)
    yield from ambiguity()


def report(file):
    rows = list(cases())
    writer = csv.DictWriter(file, fieldnames=rows[0].keys(), delimiter="\t", lineterminator="\n")
    writer.writeheader()
    writer.writerows(rows)


if __name__ == "__main__":
    report(sys.stdout)
