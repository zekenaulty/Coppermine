"""Check the contact experiment and write its counters and timing summary to stdout."""

import csv
import math
import statistics
import sys
from collections import defaultdict
from pathlib import Path

KEY = ("domain", "nodes", "rules", "mode", "watches")
COUNTERS = ("out", "a", "b", "commits", "probes", "walks", "visits")


def require(ok, reason):
    if not ok:
        raise ValueError(reason)


def load(path):
    cases = defaultdict(list)
    with Path(path).open(newline="", encoding="utf-8") as stream:
        for row in csv.DictReader(stream):
            key = tuple(row[k] for k in KEY)
            values = {k: int(v) for k, v in row.items() if k not in KEY and k != "byRule"}
            turns = tuple(map(int, row["byRule"].split("/")))
            require(len(turns) == int(row["rules"]), f"Wrong rule count {key}")
            require(values["out"] == values["a"] + values["b"] == sum(turns), f"Imbalance {key}")
            require(min(*turns, values["a"], values["b"]) >= 0, f"Negative transfer {key}")
            values["turns"] = turns
            cases[key].append(values)
    return cases


def p95(samples):
    return sorted(samples)[math.ceil(len(samples) * .95) - 1]


def totals(rows):
    return [sum(r[k] for r in rows) for k in COUNTERS] + [tuple(map(sum, zip(*(r["turns"] for r in rows))))]


def active_counters(rows):
    # Different world start times can shift the first scheduled pull within a five-tick cycle.
    return [tuple(r[k] for k in (*COUNTERS, "turns")) for r in rows if r["probes"]]


def summary(key, rows):
    require([r["tick"] for r in rows] == list(range(200)), f"Bad sample length {key}")
    require(all(r["time"] == rows[0]["time"] + r["tick"] for r in rows), f"Tick gap {key}")
    active = [r for r in rows if r["probes"]]
    require(len(active) == 40, f"Unexpected poll frequency {key}")
    out, a, b, writes, probes, walks, visits, turns = totals(rows)
    require(a == b, f"Unequal receivers {key}")
    require(key[3] != "empty" or walks == 0, f"Idle discovery {key}")
    if key[3] in ("empty", "full"):
        require(out == 0, f"Unexpected transfer {key}")
    else:
        require(out > 0, f"Unexpected stall {key}")

    def metric(k, statistic=p95, group=active):
        return round(statistic([r[k] for r in group]) / 1e6, 4)

    return [*key, *[x / 10 for x in (out, a, b, writes, probes, walks, visits)],
            metric("pullNs"), metric("routeNs"), p95([r["pullBytes"] for r in active]),
            metric("pullNs", statistics.median), metric("ns", p95, rows), metric("ns", max, rows),
            "/".join(f"{x / 10:g}" for x in turns)]


def main(path):
    cases = load(path)
    expected = set()
    for nodes in ("12", "184"):
        for rules in ("1", "2", "4", "8", "16"):
            modes = ["whole"]
            if rules in ("1", "16"):
                modes += ["split", "empty", "full"]
            if rules == "16":
                modes.append("copies")
            for mode in modes:
                for domain in ("ITEM", "FLUID"):
                    expected.add((domain, nodes, rules, mode, "0"))
                if rules in ("1", "16") and mode != "copies":
                    for n in ("1", "16"):
                        expected.add(("ITEM", nodes, rules, mode, n))
    require(expected == cases.keys(), f"Missing or extra cases {expected ^ cases.keys()}")
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow([*KEY, "units20", "a20", "b20", "commits20", "probes20", "walks20", "visits20",
                     "pull95ms", "route95ms", "pull95bytes", "pull50ms", "tick95ms", "peakms", "byRule20"])
    for key, rows in cases.items():
        control = cases[(*key[:-1], "0")]
        require(totals(rows) == totals(control), f"Observation changed counters {key}")
        require(active_counters(rows) == active_counters(control), f"Observation changed pull order {key}")
        writer.writerow(summary(key, rows))


if __name__ == "__main__":
    main(sys.argv[1])
