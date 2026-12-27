"""Read the disposable #639 trace, check each case and optionally compare two runs."""

import argparse
import csv
import math
import statistics
import sys
from collections import defaultdict
from pathlib import Path


KEY = ("domain", "nodes", "rules", "mode", "watches")
TRAFFIC = ("out", "a", "b", "commits", "probes")
COUNTS = (*TRAFFIC, "walks", "visits", "receivers", "captures", "packets", "edited",
          "feInvalid", "feMiss", "feVisits", "rsInvalid", "rsMiss", "rsVisits")
TIMINGS = ("pull50ms", "pull95ms", "route95ms", "pull95B", "tick95ms", "edit95ms",
           "edit95B", "index95ms", "index95B")


def require(ok, reason):
    if not ok:
        raise ValueError(reason)


def expected_cases():
    for nodes in ("12", "14", "184", "256"):
        for domain in ("ITEM", "FLUID"):
            for mode in ("whole", "full", "slow", "empty", "edit", "editfull"):
                yield domain, nodes, "16", mode, "0"
        yield "ITEM", nodes, "16", "clear", "0"
        for mode in ("copper", "clear", "watchedfull"):
            yield "ITEM", nodes, "16", mode, "1"


def load(path):
    cases = defaultdict(list)
    with path.open(newline="", encoding="utf-8") as stream:
        for row in csv.DictReader(stream):
            key = tuple(row[k] for k in KEY)
            values = {k: int(v) for k, v in row.items() if k not in KEY and k != "byRule"}
            turns = tuple(map(int, row["byRule"].split("/")))
            require(len(turns) == int(row["rules"]), f"Wrong rule count {key}")
            require(values["out"] == values["a"] + values["b"] == sum(turns), f"Imbalance {key}")
            require(min(*turns, *(values[k] for k in COUNTS)) >= 0, f"Negative counter {key}")
            values["turns"] = turns
            cases[key].append(values)
    require(set(expected_cases()) == cases.keys(), "Missing or extra cases")
    return cases


def p95(samples):
    return sorted(samples)[math.ceil(len(samples) * .95) - 1]


def verify(key, rows, shared):
    domain, nodes, rules, mode, watch = key
    require([r["tick"] for r in rows] == list(range(320)), f"Wrong sample length {key}")
    require(all(r["time"] == rows[0]["time"] + r["tick"] for r in rows), f"Tick gap {key}")
    active = [r for r in rows if r["probes"]]
    slow = mode == "slow"
    interval = 20 if slow and domain == "ITEM" else 5
    require(len(active) == 320 // interval, f"Wrong count of active pulls {key}")
    require(all(b["tick"] - a["tick"] == interval for a, b in zip(active, active[1:])), f"Cadence {key}")
    require(all(not any(r[k] for k in (*TRAFFIC, "walks", "visits", "receivers"))
                for r in rows if not r["probes"]), f"Off-cycle work {key}")

    blocked = mode in ("full", "editfull", "watchedfull")
    amount = (16 if slow else 64) if domain == "ITEM" else (2_000 if slow else 20_000)
    if blocked or mode == "empty":
        amount = 0
    walks = 16 if slow or (blocked and not shared) else 1
    if mode == "empty":
        walks = 0
    for r in active:
        require(r["out"] == amount, f"Wrong allowance {key}")
        require(r["walks"] == walks and r["visits"] == walks * min(int(nodes), 254), f"Walk count {key}")
        require(r["commits"] == (0 if not amount else 16 if slow else 1), f"Successful writes {key}")
        if slow:
            require(all(n == amount // 16 for n in r["turns"]), f"Slow rule missed {key}")
    credit = sum(r["a"] for r in rows)
    require(credit == sum(r["b"] for r in rows), f"Uneven receivers {key}")
    for i in range(int(rules)):
        total = sum(r["turns"][i] for r in active)
        require(total * 16 == amount * len(active), f"Uneven colors {key} {i}")
        if not slow:
            require(sum(r["a"] for r in active if r["turns"][i]) == total // 2, f"Receiver {key} {i}")
    require(all(r["packets"] == int(watch == "1" and r["out"] > 0) for r in rows), f"Packet count {key}")
    require(all(r["captures"] == (r["walks"] if watch == "1" else 0) for r in rows), f"Capture count {key}")
    edits = [r for r in rows if r["edited"]]
    require(len(edits) == (64 if mode.startswith("edit") else 0), f"Edit cadence {key}")
    # Pre reads the time before the server advances. These edits follow each due pull
    # by one tick. Account for the interval wrapping at the measurement boundary.
    if edits:
        require({r["tick"] for r in edits} == {(r["tick"] + 1) % 320 for r in active}, f"Edit phase {key}")
    for r in edits:
        for network in ("fe", "rs"):
            require(r[network + "Invalid"] >= 2 and r[network + "Miss"] == 1, f"Invalidation {key}")
    return active, edits


def summarize(key, rows, shared, control=None):
    active, edits = verify(key, rows, shared)
    if control is not None:
        # Different world start times can shift the absolute tick of the first active pull.
        def receipts(pulses):
            return [tuple(r[k] for k in (*TRAFFIC, "packets", "turns")) for r in pulses]

        require(receipts(active) == receipts(verify(key, control, False)[0]), f"Changed receipts {key}")

    def metric(k, group=active, statistic=p95):
        if not group:
            return 0
        scale = 1_000_000 if k.endswith("Ns") or k == "ns" else 1
        return round(statistic([r[k] for r in group]) / scale, 5)

    turns = [sum(x) for x in zip(*(r["turns"] for r in active))]
    return [*key, *[sum(r[k] for r in rows) / 16 for k in COUNTS],
            metric("pullNs", active, statistics.median), metric("pullNs"), metric("routeNs"), metric("pullBytes"),
            metric("ns", rows), metric("editNs", edits), metric("editB", edits),
            metric("indexNs", edits or active), metric("indexB", edits or active),
            "/".join(f"{x / 16:g}" for x in turns)]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("trace", type=Path)
    parser.add_argument("--compare", type=Path, help="baseline trace, required for the shared-walk variant")
    args = parser.parse_args()
    baseline = load(args.compare) if args.compare else {}
    cases = load(args.trace)
    rows = [summarize(k, cases[k], bool(baseline), baseline.get(k)) for k in expected_cases()]
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow([*KEY, *[c + "20" for c in COUNTS], *TIMINGS, "byRule20"])
    writer.writerows(rows)


if __name__ == "__main__":
    main()
