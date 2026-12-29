"""Single-writer return exercise. Only create private temporary fixtures."""
from contextlib import contextmanager
from dataclasses import dataclass
import json
from multiprocessing import get_context
import os
from pathlib import Path
import tempfile
from typing import NamedTuple
import uuid


# One maker split four. The recipient fitted one of the two gifts.
ARM = "overworld/810,102,332/west/item/3"
FITTED = dict(arm=ARM, revision=7, fitted=1)
EMPTY = dict(arm=ARM, revision=8, fitted=0)
BAGS = dict(generation=11, maker=2, buddy=1)
RETURNED = dict(generation=12, maker=2, buddy=2)
OPEN = dict(stage="plain gear", installation="A", quantity=1, source=FITTED,
            recipient="buddy", stock=BAGS)
DEBIT = dict(before=FITTED, after=EMPTY)
CREDIT = dict(before=BAGS, after=RETURNED, recipient="buddy")
ACK = dict(source=EMPTY, stock=RETURNED, outstanding=0)
EXPECTED = dict(intent=OPEN, debit=DEBIT, credit=CREDIT, ack=ACK)
CUTS = ("before_debit", "after_debit", "stock_only", "player_first",
        "before_ack", "redirect", "complete")


def save(path, data):
    # One file per independent write. Never replace a receipt.
    with path.open("xb") as out:
        out.write(data)
        out.flush()
        os.fsync(out.fileno())


def read(path):
    try:
        return path.read_bytes()
    except FileNotFoundError:
        return None


class Report(NamedTuple):
    verdict: str
    fitted: int | None
    maker: int | None
    buddy: int | None
    debit: int
    returned: int
    unmatched: int
    ack: int


@dataclass(frozen=True)
class Trial:
    world: Path
    log: Path
    epoch: str  # unique to this world + single operation, retained outside world restores

    def encode(self, key, value):
        return json.dumps([self.epoch, key, value], sort_keys=True).encode()

    def checkpoint(self, key, value):
        path = self.world / key
        pending = path.with_suffix(".new")
        save(pending, self.encode(key, value))
        pending.replace(path)

    def load(self, key):
        # Writer only. The cold reader compares canonical bytes, including types.
        return json.loads((self.world / key).read_bytes())[2]

    def hold(self, reason):
        if read(self.log / "hold") is None:
            save(self.log / "hold", reason.encode())
        return "HOLD"

    def replay(self, key, receipt):
        """Cold input may corroborate a receipt. It cannot supply a missing fact."""
        prior = read(self.log / key)
        if prior is None:
            return self.hold("late " + key)
        return "duplicate" if prior == receipt else self.hold("conflicting " + key)

    def record(self, key, receipt):
        """Live observer only, before interruption."""
        expected = self.encode(key, EXPECTED[key])
        if read(self.log / key) is not None:
            return self.replay(key, receipt)
        if receipt != expected:
            save(self.log / key, receipt)
            return self.hold("unexpected " + key)
        if key != "intent" and not self.matches("intent"):
            return self.hold("missing intent")
        if key == "ack" and not (self.matches("debit") and self.matches("credit")):
            return self.hold("early acknowledgment")
        save(self.log / key, receipt)
        return "recorded"

    def matches(self, key):
        return read(self.log / key) == self.encode(key, EXPECTED[key])

    def inspect(self):
        """Read stock without writing it. Only a sticky dispute can be appended."""
        source = read(self.world / "source")
        stock = read(self.world / "stock")
        fitted = {self.encode("source", state): state["fitted"] for state in (FITTED, EMPTY)}
        bags = {self.encode("stock", state): state for state in (BAGS, RETURNED)}
        counts = bags.get(stock, {})
        evidence = {key: self.matches(key) for key in EXPECTED}
        if fitted.get(source) != 0 or counts != RETURNED:
            self.hold("incomplete or unknown checkpoints")
        for key, valid in evidence.items():
            if not valid:
                self.hold("unverified " + key)
                break
        return Report(
            "HOLD" if read(self.log / "hold") is not None else "CONFIRMED",
            fitted.get(source), counts.get("maker"), counts.get("buddy"),
            int(evidence["debit"]), int(evidence["credit"]),
            int(evidence["debit"] and not evidence["credit"]), int(evidence["ack"]),
        )


def write_until(trial, cut):
    """Inject durable boundaries. No game or saves are involved."""
    def stop_at(point):
        if point == cut:
            os._exit(73)  # no graceful close, checkpoint or acknowledgment on the way out

    def debit():
        before = trial.load("source")
        trial.checkpoint("source", dict(before, revision=8, fitted=before["fitted"] - 1))
        observed = dict(before=before, after=trial.load("source"))
        trial.record("debit", trial.encode("debit", observed))

    def deliver():
        before = trial.load("stock")
        target = "maker" if cut == "redirect" else "buddy"
        after = dict(before, generation=12)
        after[target] += 1
        # The observer samples the actual changed bag before stacks can mix.
        recipient, = [who for who in ("maker", "buddy") if after[who] > before[who]]
        observed = dict(before=before, after=after, recipient=recipient)
        saved = after.copy()
        if cut == "redirect":  # an unrelated gift masks the misdirected return
            saved["maker"] -= 1
            saved["buddy"] += 1
        trial.checkpoint("stock", saved)
        stop_at("stock_only")
        trial.record("credit", trial.encode("credit", observed))

    trial.checkpoint("source", FITTED)
    trial.checkpoint("stock", BAGS)
    trial.record("intent", trial.encode("intent", OPEN))
    stop_at("before_debit")
    if cut in ("after_debit", "redirect"):  # synthetic source-first persistence
        debit()
        stop_at("after_debit")
        deliver()
        stop_at("redirect")
    else:  # player-first exchange
        deliver()
        stop_at("player_first")
        debit()
    stop_at("before_ack")
    closed = dict(source=trial.load("source"), stock=trial.load("stock"), outstanding=0)
    trial.record("ack", trial.encode("ack", closed))
    stop_at("complete")


@contextmanager
def interrupted(cut):
    if cut not in CUTS:
        raise ValueError(cut)
    with tempfile.TemporaryDirectory(prefix="return638-") as folder:
        trial = Trial(Path(folder) / "world", Path(folder) / "witness", uuid.uuid4().hex)
        trial.world.mkdir()
        trial.log.mkdir()
        worker = get_context("spawn").Process(target=write_until, args=(trial, cut))
        worker.start()
        worker.join()
        if worker.exitcode != 73:
            raise RuntimeError(f"writer did not reach {cut}")
        yield trial


if __name__ == "__main__":
    print("cut verdict fitted maker buddy debit returned unmatched ack")
    for point in CUTS:
        with interrupted(point) as fixture:
            print(point, *fixture.inspect())
