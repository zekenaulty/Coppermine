"""#638 isolated integer model. One call per scheduled five-tick opportunity. No game hooks."""
from collections import Counter
from dataclasses import dataclass, field

BATCH = {"item": 64, "fluid": 20_000, "energy": 327_680}
OPEN = 10**12


def divide(amount, requests, cursor):
    """Max-min allocation. Return unused shares to the pool, rotate integer remainders."""
    order = sorted((c for c in requests if requests[c] > 0), key=lambda c: (c - cursor) % 16)
    shares = Counter()
    while order and amount:
        part, remainder = divmod(amount, len(order))
        if not part:
            for c in order[:remainder]:
                shares[c] += 1
                cursor = (c + 1) % 16
            break
        for c in order:
            got = min(part, requests[c] - shares[c])
            shares[c] += got
            amount -= got
        order = [c for c in order if shares[c] < requests[c]]
    return shares, cursor


@dataclass(frozen=True)
class Rule:
    channel: int
    # None means the operator explicitly selects the highest setting available in this experiment.
    limit: int | None = None
    period: int = 1
    matches: bool = True
    powered: bool = True
    target: str = "west"


@dataclass
class Face:
    domain: str
    tiers: dict[int, int]
    rules: list[Rule]
    ceiling: int | None = None  # multiples of one face's base, including the base itself
    base_cursor: int = 0
    paid_cursor: int = 0
    rule_cursor: dict[int, int] = field(default_factory=dict)
    sink_cursor: dict[int, int] = field(default_factory=dict)
    labels: dict[int, str] = field(default_factory=dict)

    def __post_init__(self):
        if not self.rules or self.ceiling is not None and self.ceiling < 1:
            raise ValueError("empty fixture or invalid ceiling")
        ids = set(self.tiers) | {r.channel for r in self.rules}
        if not ids <= set(range(1 if self.domain == "energy" else 16)):
            raise ValueError("invalid channel for transport")
        if min(self.tiers.values(), default=1) < 1 or any(r.period < 1 or (r.limit is not None and r.limit < 0) for r in self.rules):
            raise ValueError("invalid tier or period")

    def pulse(self, step, stock, *, room=None, idle=(), reserve=0, priority=(0, 0), rr=True, fragment=None):
        """Return actual source debit and independent receiver credits. All rooms are per-pulse limits."""
        b = BATCH[self.domain]
        available = max(0, stock - reserve)
        room = room or {}
        work, eligible = Counter(), {}
        for i, r in enumerate(self.rules):
            if not r.powered or step % r.period:
                continue
            work["polls"] += 1
            if not available or not r.matches or r.channel in idle:
                continue
            # One probe per scheduled rule. Extra copies can have different filters/targets.
            work["offers"] += 1
            if self.domain != "energy":
                work["searches"] += 1
            c = r.channel
            limit = b * self.tiers.get(c, 1)
            if r.limit is not None:
                limit = min(limit, r.limit)
            if limit and sum(room.get(c, (OPEN, OPEN))):
                eligible.setdefault(c, []).append((i, limit))

        # One turn per ready channel. Compatible copies share turns, including target aliases.
        chosen = {}
        for c, options in eligible.items():
            start = self.rule_cursor.get(c, 0)
            chosen[c] = next((o for o in options if o[0] >= start), options[0])
        needs = {c: min(limit, sum(room.get(c, (OPEN, OPEN)))) for c, (_, limit) in chosen.items()}
        base, self.base_cursor = divide(min(available, b), needs, self.base_cursor)
        extra = {c: min((self.tiers.get(c, 1) - 1) * b, needs[c] - base[c]) for c in needs}
        bound = b * self.ceiling if self.ceiling else b + sum(extra.values())
        paid, self.paid_cursor = divide(min(available, bound) - base.total(), extra, self.paid_cursor)

        credits, by_rule = {}, Counter()
        debit = 0
        for c, (i, limit) in chosen.items():
            grant = base[c] + paid[c]
            if not grant:
                continue
            slots = room.get(c, (OPEN, OPEN))
            first = self.sink_cursor.get(c, 0) if rr and priority[0] == priority[1] else int(priority[1] > priority[0])
            if self.domain == "energy":
                # FeNetwork.share uses consumer sharing, not the item/fluid color cursor.
                split, _ = divide(grant, dict(enumerate(slots)), 0)
                credit = [split[0], split[1]]
                work["commits"] += sum(v > 0 for v in credit)
            else:
                # Abstract fresh source portions, one ordered route list. Keep a partially
                # accepted portion at source until another sink accepts the remainder.
                packet = fragment or (64 if self.domain == "item" else OPEN)
                assert packet > 0
                credit = [0, 0]
                remaining = grant
                while remaining:
                    portion = min(remaining, packet)
                    work["portions"] += 1
                    for dest in (first, 1-first):
                        work["attempts"] += 1
                        sent = min(portion, slots[dest] - credit[dest])
                        if sent:
                            work["commits"] += 1
                            credit[dest] += sent
                            remaining -= sent
                            portion -= sent
                        if portion == 0:
                            break
                    assert portion == 0
            taken = sum(credit)
            assert taken == grant <= limit and paid[c] <= (self.tiers.get(c, 1)-1)*b
            assert all(0 <= v <= space for v, space in zip(credit, slots))
            debit += taken
            by_rule[i] += taken
            credits[c] = credit
            self.rule_cursor[c] = (i + 1) % len(self.rules)
            if rr and priority[0] == priority[1] and self.domain != "energy":
                self.sink_cursor[c] = 1-first if credit[first] else first
        assert debit <= min(available, bound) and base.total() <= b
        assert debit == by_rule.total() == sum(map(sum, credits.values())) == base.total() + paid.total()
        return debit, credits, by_rule, work, base, paid
