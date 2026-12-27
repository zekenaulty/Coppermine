"""Verify #638 industrial_capacity snapshots and summarize three consecutive windows per case."""

from collections import Counter, defaultdict
import csv
import json
from pathlib import Path
import re
import sys


RAW = "coppermine:iron_fines_pile"
WASHED = "coppermine:washed_iron_grain_pile"
IRON = "minecraft:iron_ingot"


def check(ok, label):
    if not ok:
        raise ValueError(label)


def cases():
    for n in (1, 4):
        for mode in ("preloaded", "shared"):
            yield f"{n}-{mode}-1-1-ordinary"
            if mode == "preloaded":
                yield f"{n}-{mode}-1-8-budget"
                for out in (2, 3, 4):
                    yield f"{n}-{mode}-1-{out}-repeat"
            else:
                yield f"{n}-{mode}-8-8-budget"
                for feed, out in ((1, 3), (2, 2), (2, 3)):
                    yield f"{n}-{mode}-{feed}-{out}-repeat"
            yield f"{n}-{mode}-1-1-parallel"
            if n == 4 and mode == "shared":
                for feed, out in ((4, 3), (5, 3), (8, 3), (8, 4)):
                    yield f"{n}-{mode}-{feed}-{out}-repeat"


def validate_stock(snapshot, expected):
    tag = snapshot["trial"], snapshot["phase"], snapshot["tick"]
    machines = snapshot["machines"]
    check(len(machines) == snapshot["lanes"], tag)
    stock = Counter({RAW: snapshot["feed"], IRON: snapshot["delivered"]})
    for m in machines:
        check(m["rpm"] == 256, tag)
        contents = Counter(m["drawer"])
        for group in m["in_flight"].values():
            contents.update(group)
        check(contents == Counter(m["stock"]) and min(contents.values(), default=0) >= 0, tag)
        stock.update(contents)
    check(stock == Counter(snapshot["total"]) and not stock.keys() - {RAW, WASHED, IRON}, tag)
    check(2 * stock[RAW] + stock[WASHED] + stock[IRON] == snapshot["accounted"] == expected == snapshot["expected"], tag)
    check(snapshot["network"]["Stress"] == snapshot["lanes"] * 475136, tag)


def report(trial, seq, expected):
    def phase(name):
        return [r for r in seq if r["phase"] == name]

    def one(name):
        subset = phase(name)
        check(len(subset) == 1, (trial, name))
        return subset[0]

    count, supply, incoming, outgoing, policy = trial.split("-")
    n = int(count)
    setup, seed = one("config"), one("seed")
    check((setup["lanes"], setup["incoming"], setup["outgoing"], setup["policy"]) ==
          (n, int(incoming), int(outgoing), policy), trial)
    taps = 2 if policy == "parallel" else int(incoming) if policy == "repeat" else 1
    charge = 24000 if supply == "preloaded" else taps * 19200
    expected += 2 * charge * (n if supply == "preloaded" else 1)
    check(seed["piles_per_target"] == charge and seed["expected"] == expected, trial)
    start, end, steady = one("warm"), one("settled"), one("steady")
    samples, windows = phase("sample"), phase("window")
    check(len(samples) == len(windows) == 3 and start["tick"] - seed["tick"] == 200, trial)
    p95, ms = [], []
    for r in [start, *samples, *phase("drain"), end]:
        validate_stock(r, expected)
        check(r["timing"]["end"] == r["tick"], trial)
    check(end["delivered"] == expected and end["timing"]["end"] - end["timing"]["start"] == 80, trial)
    prev = start
    for s, w in zip(samples, windows):
        t = s["timing"]
        check(s["tick"] - prev["tick"] == w["ticks"] == 400 and t["start"] == prev["tick"], trial)
        before, after = Counter(prev["total"]), Counter(s["total"])
        feed = prev["feed"] - s["feed"]
        paid = before[RAW] - after[RAW]
        made = after[IRON] - before[IRON]
        sent = s["delivered"] - prev["delivered"]
        check(2 * paid == made + after[WASHED] - before[WASHED], trial)
        check([feed, paid, made, sent, made - sent] ==
              [w[k] for k in ("input_piles", "washed_piles_paid", "ingots_produced",
                              "ingots_delivered", "delivery_backlog_delta")], trial)
        check(w["stress_su_ticks"] == 400 * n * 475136 and w["consumed_fe"] == 0, trial)
        p95.append(float(re.search(r"P95: ([.0-9]+)ms", t["query"])[1]))
        ms.append(round(t["sprint_wall_seconds"] * 1000 / 400, 4))
        prev = s
    fields = ("input_piles", "washed_piles_paid", "ingots_produced", "ingots_delivered", "delivery_backlog_delta")
    check(all(sum(w[k] for w in windows) == steady[k] for k in fields), trial)
    rates = [steady[k] / 60 for k in fields]
    check(steady["ticks"] == 1200, trial)
    fmt = lambda values: "/".join(str(v) for v in values)
    return [trial, *rates, fmt(w["ingots_delivered"] / 20 for w in windows), fmt(p95), fmt(ms),
            end["tick"] - samples[-1]["tick"] - 80, expected], expected


def main(path):
    rows = [json.loads(s) for s in Path(path).read_text(encoding="utf-8").splitlines()]
    check(rows[0]["phase"] == "setup" and rows[-1]["phase"] == "done", "incomplete trial")
    grouped = defaultdict(list)
    for row in rows:
        if row["phase"] not in ("edit", "setup", "done", "idle"):
            grouped[row["trial"]].append(row)
    check(list(grouped) == list(cases()), "wrong trial order")
    totals = []
    expected = 0
    for name, seq in grouped.items():
        line, expected = report(name, seq, expected)
        totals.append(line)
    check(rows[-1]["expected"] == expected, "final total")
    tickets = [r["command"] for r in rows if r["phase"] == "edit" and r["command"].startswith("forceload")]
    check(len(tickets) == 10 and tickets[:5] == [s.replace("remove", "add") for s in reversed(tickets[5:])], "tickets")
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow(["trial", "feed20", "paid20", "made20", "shipped20", "backlog20", "shipWindows20",
                     "last100TickP95ms", "sprintMsPerTick", "drainTicks", "settledTotal"])
    writer.writerows(totals)


if __name__ == "__main__":
    main(sys.argv[1])
