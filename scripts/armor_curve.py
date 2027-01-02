#!/usr/bin/env python3
"""Compare Clockwork armor investment curves by net metal spent (#1007).

A simulation of the default prices and Minecraft 1.21.1's armor formula. The GameTests measure the real thing.
Run: python3 scripts/armor_curve.py
"""
from bisect import bisect_left
from itertools import accumulate
from math import ceil, floor

ARMOR = {"copper": .05, "iron": .25, "diamond": .2, "netherite": .25}
TOUGH = {"steel": .2, "diamond": .1, "netherite": .25}
PACE = {"diamond": 2, "netherite": 3}  # the core tier, at least 1
BASE, SPENDS = 12, [("block", 9), ("I", 81), ("II", 729), ("III", 6561), ("IV", 59049), ("V", 531441)]
COSTS = list(accumulate((ceil(1 + .5 * n) for n in range(6000)), initial=0))
STAGES = [(0, 0), (4, .08), (16, .44), (52, 1.88), (160, 8.36), (484, 11.6)]


def steps(spend):
    n = bisect_left(COSTS, spend + 1) - 1
    return n


def current(n, pace=1):
    return (1 - .8 ** n) / .2


def staged(n, pace=1):
    n *= pace
    for (a, x), (b, y) in zip(STAGES, STAGES[1:]):
        if n <= b:
            return x + (y - x) * (n - a) / (b - a)
    return STAGES[-1][1]


def smooth(n, pace=1):
    n *= pace
    return 11.6 * n * n / (n * n + 80 * 80)


def proportional(n, pace=1):
    """Equal reward for every ingot up to one tier III block, then nothing."""
    return 8.36 * min(1, COSTS[min(n * pace, 5999)] / 6560)


CURVES = {"current": (current, 2, 2), "staged": (staged, 3.75, 3), "smooth": (smooth, 3.75, 3),
          "proportional": (proportional, 3.75, 3)}


def taken(raw, armor, tough):
    """CombatRules.getDamageAfterAbsorb, with the attribute limits and the floored armor value."""
    armor, tough = min(30, floor(armor + 1e-9)), min(20, tough)
    return raw * (1 - min(20, max(armor * .2, armor - raw / (2 + tough / 4))) / 25)


def piece(curve, spend, rank=12, laminate=0, core=0):
    """Armor and toughness bonus for one piece. spend maps metal to net loose units."""
    fn, cap, tcap = CURVES[curve]
    armor = sum(ARMOR.get(m, 0) * fn(steps(s), PACE.get(m, 1)) for m, s in spend.items())
    tough = sum(TOUGH.get(m, 0) * fn(steps(s), PACE.get(m, 1)) for m, s in spend.items())
    return min(cap, armor + rank * .05 + laminate * .25), min(tcap, tough + core * .4)


def suit(curve, spend, **kw):
    a, t = piece(curve, spend, **kw)
    return BASE + 4 * a, 4 * t


BUILDS = [
    ("starter, rank 0", {}, dict(rank=0)),
    ("one iron block a piece", {"iron": 9}, dict(rank=2, core=1)),
    ("tier I iron", {"iron": 81}, dict(rank=5, core=1)),
    ("screenshot-like", {"iron": 624, "copper": 1520}, dict(rank=5, core=1)),
    ("tier II iron, copper, steel", {"iron": 729, "copper": 729, "steel": 729}, dict(rank=8, core=1, laminate=1)),
    ("tier III iron", {"iron": 6561}, dict(core=1, laminate=2)),
    ("tier III iron, steel", {"iron": 6561, "steel": 6561}, dict(core=1, laminate=2)),
    ("endgame", {"iron": 6561, "steel": 6561, "copper": 6561, "diamond": 81, "netherite": 81}, dict(core=3, laminate=3)),
    ("saturated", {m: 531441 for m in ("iron", "steel", "copper", "diamond", "netherite")}, dict(core=3, laminate=3)),
]


def main():
    print("## Iron armor on one piece, before rank and fittings\n")
    print("| Net iron | Steps | " + " | ".join(CURVES) + " |\n| ---: | ---: |" + " ---: |" * len(CURVES))
    for name, s in SPENDS:
        n = steps(s)
        print(f"| {s:,} ({name}) | {n} | " + " | ".join(f"{.25 * f(n):.3f}" for f, _, _ in CURVES.values()) + " |")
    print("\n## Marginal armor per step and per 1,000 iron\n")
    print("| From → to | " + " | ".join(CURVES) + " |\n| --- |" + " ---: |" * len(CURVES))
    last = 0
    for name, s in SPENDS:
        a, b = steps(last), steps(s)
        print(f"| {last:,} → {s:,} | " + " | ".join(
            f"{.25 * (f(b) - f(a)) / (b - a):.4f} / {250 * (f(b) - f(a)) / (COSTS[b] - COSTS[a]):.4f}"
            for f, _, _ in CURVES.values()) + " |")
        last = s
    print("\n## One metal or several for the same total (tier III, one rank 12 piece)\n")
    print("| Spend | " + " | ".join(CURVES) + " |\n| --- |" + " ---: |" * len(CURVES))
    for name, mix in [("6,561 iron", {"iron": 6561}), ("6,561 copper", {"copper": 6561}),
                      ("3,280 iron + 3,280 copper", {"iron": 3280, "copper": 3280}),
                      ("6,480 iron + 81 diamond", {"iron": 6480, "diamond": 81}),
                      ("6,537 iron + 24 netherite", {"iron": 6537, "netherite": 24})]:
        print(f"| {name} | " + " | ".join("%.2f / %.2f" % piece(c, mix) for c in CURVES) + " |")
    hits = (4, 10, 20, 30, 50)
    for curve in ("current", "staged", "smooth"):
        print(f"\n## Suits, {curve}: damage taken from one raw hit, no enchantments or guards\n")
        print("| Build, each piece | Armor | Toughness | " + " | ".join(map(str, hits)) + " |\n| --- | ---: | ---: |" + " ---: |" * len(hits))
        for name, spend, kw in BUILDS:
            a, t = suit(curve, spend, **kw)
            print(f"| {name} | {a:.2f} | {t:.2f} | " + " | ".join(f"{taken(h, a, t):.2f}" for h in hits) + " |")


if __name__ == "__main__":
    main()
