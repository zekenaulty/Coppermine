"""Offline checks against closed-form limits plus narrow contention and restart probes."""
from collections import Counter
import csv
from dataclasses import asdict, replace
import json
import math
from pathlib import Path
import sys
import tempfile

from bench import cases, key
from controls import DATA, anchors, read_live, table
from line import sensitivity
from model import BATCH, OPEN, Face, Rule


def reload_face(face):
    """Exercise only this model's state, including both remainder cursors."""
    state = json.loads(json.dumps(asdict(face)))
    state["rules"] = [Rule(**r) for r in state["rules"]]
    for field in ("tiers", "labels", "rule_cursor", "sink_cursor"):
        state[field] = {int(k): v for k,v in state[field].items()}
    return Face(**state)


def transitions(domain):
    b = BATCH[domain]
    fe = domain == "energy"
    face = Face(domain, {0: 8}, [Rule(0)])
    assert face.pulse(0, 0)[3]["searches"] == 0
    assert face.pulse(1, b, reserve=b)[0] == 0
    assert face.pulse(2, 3*b, room={0:(0,0)})[0] == 0
    assert face.pulse(3, 3*b, reserve=b, room={0:(0,OPEN)})[1][0] == [0,2*b]
    assert face.pulse(4, 8*b, room={0:(b//4,0)})[0] == b//4
    # Silent full-then-free recovery never banks unused capacity.
    assert face.pulse(5, 12*b)[0] == 8*b
    if fe:
        try:
            Face(domain, {1: 8}, [Rule(1)])
        except ValueError:
            return
        raise AssertionError("colored FE accepted")

    face = Face(domain, {0: 8}, [Rule(0),Rule(1)])
    assert face.pulse(0, OPEN)[1] == {0:[7*b+b//2,0],1:[b//2,0]}
    face.labels[0] = face.labels[1] = "warehouse"
    face.rules[0] = replace(face.rules[0], target="north")
    assert face.pulse(1, OPEN)[1] == {0:[0,7*b+b//2],1:[0,b//2]}
    face.rules[0] = Rule(1)  # last rule leaves the upgraded channel
    assert face.pulse(2, OPEN)[0] == b and face.tiers == {0:8}
    face = reload_face(face)
    face.rules[0] = Rule(0)
    assert face.pulse(3, OPEN)[0] == 8*b
    assert face.pulse(4, OPEN, idle={0})[0] == b
    assert face.pulse(5, OPEN, room={0:(0,0)})[0] == b
    assert face.pulse(6, OPEN, idle={1})[0] == 8*b
    assert face.pulse(7, OPEN, priority=(0,5))[1][0] == [0,7*b+b//2]
    assert face.pulse(8, OPEN, rr=False)[1][0] == [7*b+b//2,0]

    bounded = Face(domain, {0:8}, [Rule(0, limit=b), Rule(1, matches=False), Rule(2, powered=False)])
    assert bounded.pulse(0, OPEN)[0] == b  # a lower setting remains a real limit
    bounded.rules[0] = Rule(0, limit=b//2, period=2)
    assert [bounded.pulse(i, OPEN)[0] for i in range(4)] == [b//2,0,b//2,0]
    assert bounded.pulse(0, OPEN)[3]["searches"] == 1

    # Two item fragments or tank portions still advance one successful receiver turn per channel.
    fragmented = Face(domain, {}, [Rule(0)])
    total = Counter()
    for step in range(20):
        debit, credits, _, work, _, _ = fragmented.pulse(step, OPEN, fragment=b//2)
        assert debit == b and work["commits"] == work["portions"] == 2
        total.update(dict(enumerate(credits[0])))
    assert total[0] == total[1] == 10*b

    # Split and retry the remaining allowance at B while A can accept only a quarter.
    partial = Face(domain, {}, [Rule(0)])
    assert partial.pulse(0, b, room={0:(b//4,OPEN)})[1][0] == [b//4,b-b//4]
    # Two real contacts take from one abundant ledger.
    left = Face(domain, {0:8}, [Rule(0)])
    right = Face(domain, {}, [Rule(0)])
    assert left.pulse(0, 10*b)[0] == 8*b and right.pulse(0, 2*b)[0] == b

    # Independent copies, unchanged after interrupts in the middle of an uneven allocation.
    def compete(reopen):
        f = Face(domain, {c:8 for c in range(3)}, [Rule(c) for c in (0,0,1,1,2,2)], 8)
        source, sink, trace = 0, 0, []
        for step in range(240):
            if reopen and step in (13, 47, 121, 207):
                f = reload_face(f)
                source, sink = json.loads(json.dumps([source,sink]))
            source += 1 if step < 120 else 12*b
            debit, credits, grants, _, _, _ = f.pulse(step, source)
            source -= debit
            sink += sum(map(sum,credits.values()))
            assert debit == (1 if step < 120 else 8*b)
            assert source + sink == min(120,step+1) + max(0,step-119)*12*b
            trace.append((credits,grants))
        return trace
    stream = compete(False)
    assert stream == compete(True)
    assert sum((r for _,r in stream[:120]),Counter()) == Counter({i:20 for i in range(6)})


def validate(folder):
    anchors()
    results = list(csv.DictReader((folder / "candidate.csv").open()))
    timing = list(csv.DictReader((folder / "cpu.csv").open()))
    specs = list(cases())
    assert len(set(specs)) == len(results) == len(timing) == len(specs)
    for case, row, stats in zip(specs, results, timing):
        assert all(row[k] == stats[k] == str(v) for k,v in key(case).items())
        assert float(stats["cpu_us_per20"]) > 0 and float(stats["p95_pulse_us"]) <= float(stats["peak_pulse_us"])
        by_id, a, b, bonus, rules = (list(map(float,row[k].split())) for k in
                                    ("by_channel20","by_A20","by_B20","paid_by_channel20","by_rule20"))
        width, count = case.width, case.faces
        assert len(by_id) == len(a) == len(b) == len(bonus) == width and len(rules) == width*case.copies
        unit = 4 * BATCH[case.domain]
        total = float(row["shipped20"])
        assert int(row["stock_start"]) + int(row["supplied"]) - int(row["stock_end"]) == int(row["credit"]) == int(row["debit"])
        assert abs(total - int(row["credit"]) * 20/int(row["measured_ticks"])) < .000001
        assert all(v == total for v in map(float,row["windows"].split()))
        assert abs(sum(by_id)-total) < .00002 and abs(sum(rules)-total) < .00002
        assert float(row["base20"]) <= count*unit
        assert abs(float(row["base20"]) + float(row["paid20"]) - total) < .000002
        assert abs(sum(bonus)-float(row["paid20"])) < .00002
        assert abs(sum(a)-float(row["A20"])) < .00002 and abs(sum(b)-float(row["B20"])) < .00002
        assert min(by_id + a + b + bonus + rules) >= 0
        for i, level in enumerate(case.levels()):
            assert abs(by_id[i]-a[i]-b[i]) < .000002 and bonus[i] <= count*unit*(level-1)
        # All saturation rows have enough supply, so the analytic envelope is exact.
        multiple = min(case.bound or math.inf, 1+sum(t-1 for t in case.levels()))
        capacity = count * unit * multiple
        if case.load in ("saturated","fragments","near-full"):
            assert total == capacity, row
            assert min(by_id) > 0 and min(rules) > 0 and int(row["max_missed_pulses"]) == 0
            assert float(row["polls20"]) == 4*count*len(rules)
            assert float(row["searches20"]) == (0 if case.domain=="energy" else 4*count*len(rules))
            assert float(row["base20"]) == count*unit
            if type(case.tier) is int:
                assert max(by_id)-min(by_id) < .000001
                assert max(rules)-min(rules) < .000001
            if case.load == "near-full":
                assert not sum(a)
            elif type(case.tier) is int:
                assert a == b
        elif case.load in ("idle","blocked"):
            assert total == 0 and float(row["searches20"]) == (0 if case.load=="idle" else 64)
        elif case.load.startswith("paid-"):
            assert not by_id[0] and not sum(bonus) and total == unit and min(by_id[1:]) > 0
        elif case.load.startswith("one-"):
            assert by_id[0] == total == min(case.bound or 8,8)*unit
        else:
            demand = float(row["input20"])
            assert total == min(demand,capacity)
            assert abs(float(row["backlog20"]) - (demand-total)) < .000001
            assert min(by_id) > 0
            if case.load == "scarce":
                assert total == 4 and len(set(by_id)) == 1 and int(row["max_missed_pulses"]) == 15
    print("Verified", len(specs), "candidate cases")
    return results


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Enable assertions")
    folder = Path(sys.argv[1]) if len(sys.argv) > 1 else DATA
    for domain in BATCH:
        transitions(domain)
    validate(folder)
    with tempfile.TemporaryDirectory() as temp:
        for fn, rows in (("lines.csv", sensitivity()), ("observed.csv", read_live(DATA))):
            target = Path(temp) / fn
            table(target, rows)
            assert target.read_bytes() == (DATA / fn).read_bytes(), fn
            print("Verified", len(rows), fn, "rows")
