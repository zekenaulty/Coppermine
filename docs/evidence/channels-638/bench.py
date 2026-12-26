"""Run the #638 scheduling experiment. Wall/CPU measurements live apart from deterministic results."""
import argparse
from collections import Counter
from dataclasses import dataclass
from pathlib import Path
from time import thread_time_ns

from controls import anchors, quantile95, table
from model import BATCH, OPEN, Face, Rule

WIDTHS = (1, 2, 4, 8, 16)
SPEEDS = (1, 2, 4, 8)
BOUNDS = (None, 4, 8, 16)


@dataclass(frozen=True)
class Case:
    domain: str
    width: int
    tier: int | str
    bound: int | None
    load: str = "saturated"
    faces: int = 1
    copies: int = 1

    def levels(self):
        if self.tier == "mixed":
            return [SPEEDS[i % 4] for i in range(self.width)]
        if self.tier == "one-paid":
            return [8] + [1] * (self.width-1)
        return [self.tier] * self.width

    def face(self):
        rules = [Rule(i) for i in range(self.width) for _ in range(self.copies)]
        return Face(self.domain, dict(enumerate(self.levels())), rules, self.bound)

    def options(self):
        others = range(1, self.width)
        return {
            "idle": dict(idle=range(self.width)),
            "blocked": dict(room={i: (0, 0) for i in range(self.width)}),
            "one-active": dict(idle=others),
            "one-open": dict(room={i: (0, 0) for i in others}),
            "paid-idle": dict(idle={0}),
            "paid-blocked": dict(room={0: (0, 0)}),
            "near-full": dict(room={i: (0, OPEN) for i in range(self.width)}),
            "fragments": dict(fragment=BATCH[self.domain]//2),
        }.get(self.load, {})

    def supply(self, step):
        # Inputs per face, per five ticks. Product extraction fixtures use the measured #484 rates.
        if self.load == "preloaded":
            return 160
        if self.load == "pooled-four":
            return 640
        if self.load == "feed-limited":
            return 128 // self.faces
        if self.load == "battery-rate":
            return 5 * 50_000  # one Master Battery rate, sustained external input for the test
        if self.load == "scarce":
            return 1
        if self.load.startswith("staging"):
            return (4 if self.domain == "item" else 1000) * int(self.load[-1]) if step % 196 == 0 else 0
        return None


def cases():
    for domain in BATCH:
        widths = (1,) if domain == "energy" else WIDTHS
        for bound in BOUNDS:
            for n in widths:
                for tier in SPEEDS:
                    yield Case(domain, n, tier, bound)
                for tier in SPEEDS:
                    if tier in (1, 8):
                        yield Case(domain, n, tier, bound, faces=2)
                    if domain == "item":
                        for lines in (1, 4):
                            for load in ("preloaded", "feed-limited"):
                                yield Case(domain, n, tier, bound, load, lines)
                        yield Case(domain, n, tier, bound, "pooled-four")
                    if domain == "energy":
                        yield Case(domain, n, tier, bound, "battery-rate")
                    elif tier in (1, 8):
                        for load in ("staging1", "staging4"):
                            yield Case(domain, n, tier, bound, load)
                if n > 1:
                    yield Case(domain, n, "one-paid", bound)
                    yield Case(domain, n, "mixed", bound)
            if domain == "energy":
                continue
            for n in (1, 2, 4, 8):
                for tier in (1, 8):
                    yield Case(domain, n, tier, bound, copies=16//n)
            for load in ("idle", "blocked", "one-active", "one-open", "near-full", "scarce"):
                yield Case(domain, 16, 8, bound, load)
            for load in ("paid-idle", "paid-blocked"):
                yield Case(domain, 16, "one-paid", bound, load)
            yield Case(domain, 16, 8, bound, "fragments")


def key(case):
    return dict(domain=case.domain, load=case.load, faces=case.faces, channels=case.width,
                copies=case.copies, tier=case.tier, cap=case.bound or "none")


def normalized(units, steps):
    return round(4*units/steps, 6)


def vector(counter, count, steps):
    return " ".join(f"{normalized(counter[i], steps):.6f}".rstrip("0").rstrip(".") for i in range(count))


def simulate(case):
    # Each ordinary face has independent source and receiver ledgers. They face equal loads.
    faces = [case.face() for _ in range(case.faces)]
    opts = case.options()
    staging = case.load.startswith("staging")
    warm, length = (196*2, 196*16) if staging else (40, 80)
    steps = 3*length
    backlog = case.supply(0) is not None
    stocks = [0 if backlog else 10**11 for _ in faces]
    sinks = [[0, 0] for _ in faces]
    units, base, paid, near, far, rules, work = (Counter() for _ in range(7))
    peaks = Counter()
    cpu, active_cpu, windows = [], [], []
    pending = [0]*case.width
    max_wait = 0
    start_stock = start_at = delivered = supplied = 0
    initial = sum(stocks)
    added = 0
    for step in range(-warm, steps):
        if step == 0:
            start_stock = sum(stocks)
        if step % length == 0:
            start_at = sum(map(sum, sinks))
        supply = case.supply(step) or 0
        added += supply * case.faces
        pending_this_step = Counter()
        counters = Counter()
        elapsed = 0
        for i, face in enumerate(faces):
            stocks[i] += supply
            start = thread_time_ns()
            debit, credits, grants, operations, common, bonus = face.pulse(step, stocks[i], **opts)
            elapsed += thread_time_ns() - start
            stocks[i] -= debit
            assert stocks[i] >= 0
            for c, (a, z) in credits.items():
                sinks[i][0] += a
                sinks[i][1] += z
                if step >= 0:
                    near[c] += a
                    far[c] += z
                    units[c] += a + z
                    pending_this_step[c] += a + z
            if step >= 0:
                base.update(common)
                paid.update(bonus)
                rules.update(grants)
                counters.update(operations)
                supplied += supply
                delivered += debit
        assert initial + added == sum(stocks) + sum(map(sum, sinks))
        if step < 0:
            continue
        cpu.append(elapsed)
        if counters["offers"]:
            active_cpu.append(elapsed)
        work.update(counters)
        for name, count in counters.items():
            peaks[name] = max(peaks[name], count)
        if counters["offers"]:
            for c in range(case.width):
                if c in opts.get("idle", ()) or opts.get("room", {}).get(c) == (0, 0):
                    continue
                pending[c] = 0 if pending_this_step[c] else pending[c]+1
                max_wait = max(max_wait, pending[c])
        if (step+1) % length == 0:
            windows.append(normalized(sum(map(sum, sinks))-start_at, length))
    assert delivered == rules.total() == units.total() == base.total()+paid.total()
    assert start_stock + supplied - delivered == sum(stocks)
    assert windows == [normalized(delivered, steps)]*3
    fields = key(case)
    def rate(v):
        return normalized(v, steps)

    row = dict(fields, measured_ticks=steps*5, input20=rate(supplied) if backlog else "",
               shipped20=rate(delivered), backlog20=rate(supplied-delivered) if backlog else "",
               queued_end=sum(stocks) if backlog else "", base20=rate(base.total()), paid20=rate(paid.total()),
               A20=rate(near.total()), B20=rate(far.total()), windows=" ".join(map(str, windows)),
               polls20=rate(work["polls"]), searches20=rate(work["searches"]),
               commits20=rate(work["commits"]), portions20=rate(work["portions"]),
               attempts20=rate(work["attempts"]), peak_searches=peaks["searches"],
               peak_commits=peaks["commits"], max_missed_pulses=max_wait,
               by_channel20=vector(units, case.width, steps), by_A20=vector(near, case.width, steps),
               by_B20=vector(far, case.width, steps), by_rule20=vector(rules, len(faces[0].rules), steps),
               paid_by_channel20=vector(paid, case.width, steps), stock_start=start_stock,
               stock_end=sum(stocks), supplied=supplied, debit=delivered, credit=near.total()+far.total())
    timing = dict(fields, cpu_us_per20=round(sum(cpu)*4/steps/1000,3),
                  p95_pulse_us=round(quantile95(cpu)/1000,3), peak_pulse_us=round(max(cpu)/1000,3),
                  p95_offered_pulse_us=round(quantile95(active_cpu)/1000,3) if active_cpu else "")
    return row, timing


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("output", type=Path)
    p.add_argument("--bound", type=int, help="optional additional face limit as a multiple of base")
    p.add_argument("--tier", type=int, help="optional single-channel maximum multiple for an extra sweep")
    args = p.parse_args()
    if not __debug__:
        raise SystemExit("Enable assertions")
    anchors()
    chosen = list(cases())
    if args.tier or args.bound:
        chosen = [Case(d, n, args.tier or 8, args.bound) for d in BATCH
                  for n in ((1,) if d == "energy" else WIDTHS)]
    args.output.mkdir(exist_ok=True, parents=True)
    rows, times = zip(*(simulate(case) for case in chosen))
    table(args.output / "candidate.csv", rows)
    table(args.output / "cpu.csv", times)
    print(len(rows), "cases", sum(r["measured_ticks"] for r in rows), "modeled ticks after warm-up")


if __name__ == "__main__":
    main()
