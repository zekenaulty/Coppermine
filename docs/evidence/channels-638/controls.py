"""Validate the #638 dedicated trace and the published industrial and FE demand anchors offline."""
import csv
import gzip
import json
import math
from pathlib import Path

HERE = Path(__file__).resolve().parent
DATA = HERE / "data"


def quantile95(times):
    return sorted(times)[math.ceil(.95 * len(times)) - 1]


def table(path, rows):
    with path.open("w", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=rows[0], lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)


def anchors():
    runs = [json.loads(s) for s in (HERE.parent / "factory-limits-484/capacity.jsonl").read_text().splitlines()]
    fixture = runs[0]
    assert (fixture["warmup"], fixture["repeats"], fixture["window"], fixture["rpm"]) == (200, 3, 400, 256)
    for supply, lines, made, shipped in (("preloaded", 1, 640, 256), ("preloaded", 4, 2560, 1024),
                                         ("shared", 1, 512, 256), ("shared", 4, 512, 512)):
        matched = [r for r in runs if r["phase"] == supply + "_window" and r["lanes"] == lines]
        assert len(matched) == 3
        for r in matched:
            assert r["ticks"] == 400 and r["consumed_fe"] == 0
            assert r["produced_per_20_ticks"] == made and r["delivered_per_20_ticks"] == shipped
            assert r["delivery_backlog_delta"] == (made-shipped)*20
            assert r["input_piles"] == (5120 if supply == "shared" else 0)
    with (HERE.parent / "industrial-foundry-613/timing.csv").open() as f:
        pour = list(csv.DictReader(f))
    assert (pour[0]["iron"], pour[0]["water"], pour[-1]["plate"], pour[-1]["phase"]) == ("4","1000","1","IDLE")
    assert int(pour[-1]["tick_before"]) - int(pour[1]["tick_before"]) <= 980
    assert int(pour[-1]["tick_after"]) - int(pour[0]["tick_before"]) >= 980
    with (HERE.parent / "conduit-discovery-637/comparison.csv").open() as f:
        controls = [r for r in csv.DictReader(f) if r["build"] == "after" and r["nodes"] == "184"]
    for domain, rules, rate in (("ENERGY", 1, 1310720), ("ITEM", 16, 4096), ("FLUID", 16, 1280000)):
        active = next(r for r in controls if r["domain"] == domain and int(r["rules"]) == rules
                      and r["load"] == "active" and r["distinct"] == str(int(rules > 1)))
        assert int(active["receiverA"]) + int(active["receiverB"]) == int(active["sourceLoss"]) == rate * 15


def read_live(directory):
    index = [json.loads(line) for line in (directory / "live.jsonl").read_text().splitlines()]
    expected = [("distinct", n) for n in (1,2,4,8,16)] + [
        ("copies", 16), ("contacts", 2), ("idle", 16), ("blocked", 16)]
    assert [(r["domain"],r["mode"],r["rules"]) for r in index] == [
        (d, mode, n) for d in ("item","fluid") for mode,n in expected]
    assert all(a["ticks"][-1] == b["ticks"][0] for a,b in zip(index, index[1:]))
    first = index[0]["ticks"][0]
    with gzip.open(directory / "live.tsv.gz", "rt") as f:
        trace = [line.split() for line in f]
    assert len(trace) == 2520 and all(int(row[0]) == first+i+1 for i,row in enumerate(trace))
    result = []
    for case in index:
        ticks, stocks = case["ticks"], case["stocks"]
        n, domain, mode = case["rules"], case["domain"], case["mode"]
        assert [b-a for a,b in zip(ticks,ticks[1:])] == [20,40,40,40]
        assert len(stocks) == 5 and len(case["cursors"]) == 4
        active = mode not in ("idle","blocked")
        batch = (64 if domain == "item" else 20000) if active else 0
        last = stocks[0]
        measured = []
        for w,(lo,hi) in enumerate(zip(ticks,ticks[1:])):
            polls = lookups = extras = 0
            for t, ns, s, a, b, *events in trace[lo-first:hi-first]:
                debit = near = far = 0
                sides = []
                for event in events:
                    target,*raw = event.split(",")
                    ca,cb,read,sim,taken,got_a,got_b,commits = map(int,raw)
                    if not any(map(int,raw)):  # capability resolution for arm refresh
                        extras += 1
                        continue
                    assert read == 1 and ca == cb == int(mode != "idle"), (t,event)
                    assert sim == int(domain == "fluid" and mode != "idle")
                    assert taken == got_a + got_b == batch and commits == int(active)
                    debit += taken
                    near += got_a
                    far += got_b
                    sides.append(target)
                    polls += 1
                    lookups += ca + cb
                due = []
                for i in range(n):
                    other = mode == "contacts" and i == 1
                    x,z = (8,7) if other else (7,8)
                    if (int(t) + (x<<38) + (z<<12) + (-60 & 4095)) % 5 == 0:
                        due.append(domain[0] + ("N" if other else "W"))
                assert sides == due, (domain,mode,t,sides,due)
                state = list(map(int,(s,a,b)))
                assert state == [last[0]-debit,last[1]+near,last[2]+far]
                last = state
                if w:
                    measured.append(int(ns))
            assert last == stocks[w+1] and polls == n*(hi-lo)//5
            assert last[1]-stocks[w][1] == last[2]-stocks[w][2] == polls*batch//2
            progress = case["cursors"][w]
            if active:
                assert progress == [(hi-ticks[0])//5]*n
            else:
                assert not any(progress)
            if w:
                result.append(dict(domain=domain,mode=mode,rules=n,window=w,from_exclusive=lo,through=hi,
                                   delivered20=(stocks[w][0]-last[0])//2,near20=(last[1]-stocks[w][1])//2,
                                   far20=(last[2]-stocks[w][2])//2,polls20=polls//2,lookups20=lookups//2,
                                   other_resolutions=extras,p95_tick_ms=round(quantile95(measured[-40:])/1e6,3),
                                   peak_tick_ms=round(max(measured[-40:])/1e6,3)))
        print(domain,mode,n,result[-1]["delivered20"],round(quantile95(measured)/1e6,3),round(max(measured)/1e6,3))
    return result


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Enable assertions")
    anchors()
    table(DATA / "observed.csv", read_live(DATA))
