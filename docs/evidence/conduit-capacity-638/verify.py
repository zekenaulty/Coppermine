"""Verify the isolated throughput study and print the case ledger."""

import argparse
import csv
import math
import sys
from collections import defaultdict
from pathlib import Path


KEY = ("domain", "colors", "factor", "mode", "cap")
COUNTERS = ("out", "a", "b", "commits", "attempts", "probes", "walks", "visits")
BASE = dict(ITEM=64, FLUID=20000, ENERGY=327680)


def capacity_cases():
    for domain in ("ITEM", "FLUID"):
        for n in (1, 2, 4, 8, 16):
            for factor in (1, 2, 4, 8):
                for mode in ("whole", "placed"):
                    yield domain, n, factor, mode, 0
            yield domain, n, 8, "whole", 16
            if n >= 2:
                yield domain, n, 8, "mixed", 0
            if n in (1, 16):
                for mode in ("empty", "blocked", "ordinary", "copies"):
                    yield domain, n, 8, mode, 0
                if domain == "ITEM":
                    yield domain, n, 8, "fragmented", 0
    for factor in (1, 2, 4, 8):
        for mode in ("whole", "blocked", "empty"):
            yield "ENERGY", 1, factor, mode, 0


def fair_cases():
    for domain in ("ITEM", "FLUID"):
        for n in (2, 16):
            for mode in ("whole", "ceiling", "mixed", "outage", "little", "stock", "placed", "blend", "copies"):
                for policy in ("debit", "scaled", "turn"):
                    cap = (8 if n == 2 else 16) if mode in ("ceiling", "blend") else 0
                    yield domain, n, 8, policy + "_" + mode, cap


def refusal_cases(native):
    scenes = ("same", "varied", "last", "refill", "empty")
    if native:
        scenes += ("through",)
    for n in (1, 16):
        for factor in (1, 8):
            for mode in scenes:
                for variant in range(3):
                    yield "ITEM", n, factor, mode, variant


def require(test, message):
    if not test:
        raise ValueError(message)


def load(path, expected):
    result = defaultdict(list)
    with Path(path).open(newline="", encoding="utf-8") as stream:
        for row in csv.DictReader(stream):
            d, n, factor, mode, cap = (row[k] for k in KEY)
            key = (d, int(n), int(factor), mode, int(cap))
            x = {k: int(v) for k, v in row.items() if k not in (*KEY, "byColor", "nearByColor")}
            x["totals"], x["near"] = [tuple(map(int, row[k].split("/"))) for k in ("byColor", "nearByColor")]
            require(len(x["totals"]) == len(x["near"]) == int(n), f"Bad receipt {key}")
            require(x["out"] == x["a"] + x["b"] == sum(x["totals"]) and x["a"] == sum(x["near"]),
                    f"Debit mismatch {key}")
            require(all(0 <= a <= t for a, t in zip(x["near"], x["totals"])), f"Negative delivery {key}")
            result[key].append(x)
    require(set(expected) == result.keys(), f"Wrong cases {set(expected) ^ result.keys()}")
    return result


def p95(values):
    return sorted(values)[math.ceil(len(values) * .95) - 1]


def active_pulls(key, rows, samples, counters):
    require([r["tick"] for r in rows] == list(range(samples)), f"Wrong sample count {key}")
    require(all(r["time"] == rows[0]["time"] + r["tick"] for r in rows), f"Gap {key}")
    require(all(all(r[k] >= 0 for k in counters) for r in rows), f"Negative work {key}")
    active = [r for r in rows if r["probes"]]
    require(len(active) == samples // 5 and all(b["tick"] - a["tick"] == 5 for a, b in zip(active, active[1:])),
            f"Unexpected polling {key}")
    require(all(not any(r[k] for k in counters) for r in rows if not r["probes"]), f"Off-cycle {key}")
    return active


def limits(key, active, colors, extra, available):
    for r in active:
        require(not any(r["totals"][colors:]), f"Extra lane {key}")
        require(sum(max(0, x - bonus) for x, bonus in zip(r["totals"], extra)) <= BASE[key[0]], f"Free credit {key}")
        require(r["out"] <= available, f"Above ceiling {key}")


def timing(active, rows):
    return (round(p95([r["pullNs"] for r in active]) / 1e6, 5), p95([r["pullBytes"] for r in active]),
            round(p95([r["ns"] for r in rows]) / 1e6, 5))


def capacity(key, rows):
    d, n, factor, mode, cap = key
    base = BASE[d]
    colors = 1 if mode == "copies" else n
    extra = [0 if mode == "ordinary" or mode == "mixed" and i else (factor - 1) * base for i in range(colors)]
    available = base + sum(extra)
    if cap:
        available = min(available, cap * base)
    if d == "FLUID" and mode == "placed":
        available = min(available, 256000)
    if mode in ("empty", "blocked"):
        available = 0
    active = active_pulls(key, rows, 160, COUNTERS)
    limits(key, active, colors, extra, available)
    require(all(r["out"] == available for r in active), f"Missed fixture capacity {key}")
    require(mode != "empty" or not any(r["walks"] for r in active), f"Empty walks {key}")
    totals = [sum(x) for x in zip(*(r["totals"][:colors] for r in active))]
    near = [sum(x) for x in zip(*(r["near"][:colors] for r in active))]
    misses = sum(1 for t in totals if t == 0 and available > 0)
    vector = lambda values: "/".join(f"{value / 8:g}" for value in values)
    return [*key, available * 4, *[sum(r[k] for r in active) / 8 for k in COUNTERS],
            min(totals) / 8, max(totals) / 8, misses, max(abs(2 * a - t) for a, t in zip(near, totals)) / 8,
            *timing(active, rows), vector(totals), vector(near)]


def fair(key, rows):
    d, n, factor, mode, cap = key
    base = BASE[d]
    policy, scene = mode.split("_")
    colors = 1 if scene == "copies" else 2 if scene == "outage" else n
    equal = scene in ("whole", "ceiling", "placed", "copies")
    extra = [base * (7 if equal or i == 0 or scene == "blend" and i % 2 == 0 else 1 if scene == "blend" else 0)
             for i in range(colors)]
    available = base + sum(extra)
    if cap:
        available = min(available, cap * base)
    if d == "FLUID" and scene == "placed":
        available = min(available, 256000)
    if scene in ("little", "stock"):
        available = 1
    active = active_pulls(key, rows, 640, COUNTERS)
    limits(key, active, colors, extra, available)
    rates = [r["out"] for r in active]
    if scene == "stock":
        require(all(a + b == 1 for a, b in zip(rates, rates[1:])), f"Alternation {key}")
    require(all(a == available for a in rates) or scene == "stock", f"Missed capacity {key} {min(rates)}")
    productive = [r for r in active if r["out"]]
    totals = [sum(x) for x in zip(*(r["totals"][:colors] for r in active))]
    near = [sum(x) for x in zip(*(r["near"][:colors] for r in active))]

    def longest_miss(i):
        indices = [-1, *(j for j, r in enumerate(productive) if r["totals"][i]), len(productive)]
        return max(b - a - 1 for a, b in zip(indices, indices[1:]))

    if policy == "turn":
        require(min(totals) > 0, f"Starvation {key}")
        if scene in ("little", "stock"):
            require(len(set(totals)) == 1 and max(map(longest_miss, range(colors))) < colors,
                    f"Productive turn missed {key}")
        if scene in ("mixed", "outage"):
            shared = len(active) * base // colors
            require(totals == [shared + len(active) * bonus for bonus in extra], f"Unfair share {key}")

    vector = lambda values: "/".join(f"{value / 32:g}" for value in values)
    return [*key, *[sum(r[k] for r in active) / 32 for k in COUNTERS],
            min(totals) / 32, max(totals) / 32, totals.count(0), max(map(longest_miss, range(colors))),
            max(abs(2 * a - v) for a, v in zip(near, totals)) / 32,
            *timing(active, rows), vector(totals), vector(near)]


def refusals(key, rows, counters, native):
    d, n, factor, mode, cap = key
    active = active_pulls(key, rows, 320, counters)
    count = sum(r["out"] for r in active)
    require(mode == "through" or all(r["out"] == r["a"] and 0 <= r["out"] <= 1 for r in active), f"Rejected items {key}")
    if mode == "last":
        if not native and cap == 2:
            require(0 < count < 64, f"Expected a lossy control {key}: {count}")
        else:
            require(count == 64, f"Last slot {key}: {count}")
    elif mode == "through":
        require(all(r["out"] == (1 + n * (factor - 1)) * 64 for r in active), f"Throughput {key}: {count}")
    elif mode == "refill":
        require(count == 16, f"Occasional refill {key}: {count}")
    else:
        require(count == 0, f"Unexpected acceptance {key}: {count}")
    require(mode != "empty" or not any(r["walks"] for r in active), f"Empty walks {key}")
    require(not native or all(0 <= r["tests"] <= r["attempts"] and r["scans"] >= 0 for r in active), f"Impossible totals {key}")
    if native and mode in ("same", "varied") and cap:
        require(all(r["tests"] == 2 * n and r["scans"] == 252 * n for r in active), f"Scan count {key}")
    totals = [sum(x) for x in zip(*(r["totals"] for r in active))]
    return [*key, count, *[sum(r[k] for r in active) / 16 for k in counters],
            *timing(active, rows), "/".join(map(str, totals))]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("trial", choices=("capacity", "refusal", "fair", "native"))
    parser.add_argument("trace", type=Path)
    args = parser.parse_args()
    native = args.trial == "native"
    counters = (*COUNTERS, "tests", "scans") if native else COUNTERS
    work = [k + "20" for k in counters]
    times = ["pull95ms", "pull95B", "tick95ms"]
    if args.trial in ("capacity", "fair"):
        initial = args.trial == "capacity"
        expected = list(capacity_cases() if initial else fair_cases())
        header = [*KEY, *(["supplyBound20"] if initial else []), *work, "min20", "max20", "starved",
                  *([] if initial else ["longestProductiveMiss"]), "maxReceiverGap20", *times,
                  "byColor20", "nearByColor20"]
        summarize = capacity if initial else fair
    else:
        expected = list(refusal_cases(native))
        header = [*KEY, "out320", *work, *times, "byColor320"]

        def summarize(key, rows):
            return refusals(key, rows, counters, native)

    cases = load(args.trace, expected)
    lines = [summarize(key, cases[key]) for key in expected]
    if native:
        def receipts(seq):
            return [tuple(r[k] for k in (*COUNTERS, "totals", "near")) for r in seq if r["probes"]]

        for key, values in cases.items():
            require(receipts(values) == receipts(cases[(*key[:-1], 0)]), f"Changed acceptance {key}")
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow(header)
    writer.writerows(lines)


if __name__ == "__main__":
    main()
