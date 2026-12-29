"""Read the disposable player, drawer and timing records offline. Run without -O."""
from collections import Counter
import json
from pathlib import Path

if not __debug__:
    raise SystemExit("Assertions required")

SAND = "minecraft:sand"
GOLD = "minecraft:gold_ingot"
RED = ("Red28", 1, 6)
BLUE = ("Blue29", 3, 4)
HALF = ("Red28", 1, 3)
ALT = ("Red28", 4, 6)


def stack(triple):
    name, variant, count = triple
    return dict(id=SAND, count=count,
                components={"minecraft:custom_name": json.dumps(name), "minecraft:custom_data": {"Case": variant}})


def identity(item):
    return item["id"], json.dumps(item.get("components"), sort_keys=True)


def stock(row):
    total = Counter()
    for group in row["table"]:
        assert group["Type"]["count"] == 1
        total[identity(group["Type"])] += group["Quantity"]
    for k in ("a", "b"):
        mirror, = [item for item in row[k]["bag"] if item["Slot"] == 94]
        assert mirror["id"] == "coppermine:work_belt"
        assert set(mirror["components"]["minecraft:custom_data"]) == {"Pages", "BeltId", "BeltFormat"}
        for item in row[k]["bag"] + [row[k]["cursor"]]:
            if item and item is not mirror:
                total[identity(item)] += item["count"]
    return total


def verify(folder):
    root = Path(__file__).parent / folder
    before = folder == "before"
    rows = [json.loads(line) for line in (root / "trial.jsonl").read_text().splitlines()]
    by = {r["label"]: r for r in rows}
    assert len(rows) == len(by)
    timing = [json.loads(line) for line in (root / "timing.jsonl").read_text().splitlines()]
    assert timing.pop(0)["stage"] == "ready" and timing.pop()["stage"] == "done"
    cases = ["outside"] if before else ["ordinary", "count", "component", "outside"]
    for case in cases:
        def step(label):
            return by[case + "-" + label]

        initial = step("ready")
        assert initial["a"]["view"]["cells"] == [[108, 8, 90, SAND, 6]]
        assert initial["table"][-1] == dict(Slot=53, Type=dict(stack(RED), count=1), Quantity=6)
        assert not initial["a"]["cursor"]
        expected = {"ordinary": RED, "count": HALF, "component": ALT, "outside": BLUE}[case]
        totals = stock(initial)
        assert sum(n for (kind, _), n in totals.items() if kind == GOLD) == 4
        assert sum(n for (kind, _), n in totals.items() if kind == SAND) == 33 + (expected[2] if case in ("component", "outside") else 0)
        for row in rows:
            if row["label"].startswith(case + "-") and "table" in row:
                assert stock(row) == totals, row["label"]
        first = step("first")
        if case != "ordinary":
            mid = step("exchanged")
            start, held, end = timing[:3]
            del timing[:3]
            assert [x["stage"] for x in (start, held, end)] == ["gate closed", "first held buffer", "gate opened"]
            assert start["sent"] == held["sent"] == end["sent"] and held["withheld"] > 0
            assert start["mono_ns"] < mid["mono_ns"] < step("input")["mono_ns"] < end["mono_ns"] < first["mono_ns"]
            assert mid["table"][-1] == dict(Slot=53, Type=dict(stack(expected), count=1), Quantity=expected[2])
            assert mid["a"]["view"]["cells"] == initial["a"]["view"]["cells"] and not mid["a"]["cursor"]
            assert first["b"]["cursor"] == mid["b"]["cursor"] == stack(HALF if case == "count" else RED)
            print(folder, case, step("input")["tick"], round((end["mono_ns"] - start["mono_ns"]) / 1e9, 3), "s")
        if not before and case in ("component", "outside"):
            assert first["table"] == mid["table"] and first["a"]["bag"] == mid["a"]["bag"]
            assert not first["a"]["cursor"]
            if case == "outside":
                assert step("input")["mono_ns"] < step("queue")["mono_ns"] < end["mono_ns"]
                assert len(first["a"]["view"]["cells"]) == 27
            assert step("updated")["a"]["view"]["cells"] == [[108, 8, 90, SAND, expected[2]]]
            paid = step("retry")
        else:
            paid = first
        assert paid["a"]["cursor"] == stack(expected) and paid["table"] == initial["table"][:-1]
        closed = step("closed")
        assert not closed["a"]["cursor"] and not closed["b"]["cursor"]
        assert dict(stack(expected), Slot=1) in closed["a"]["bag"]
        if case == "outside":
            for key in ("a", "b", "table"):
                assert step("reconnected")[key] == closed[key]
            assert dict(stack(RED), Slot=1) in closed["b"]["bag"]
    assert not timing
    saved = json.loads((root / "stopped.json").read_text())
    assert saved["block"] == "coppermine:project_table" and not saved["grid"]
    assert saved["table"] == closed["table"] == step("reopened")["table"]
    for k in ("a", "b"):
        player = saved["players"][k]
        worn, = player["worn"]
        assert not player["cursor"]
        assert player["inventory"] + [dict(worn, Slot=94)] == closed[k]["bag"] == step("reopened")[k]["bag"]
    print(folder, sum("table" in r for r in rows), "paired reads and stopped stock agree")


if __name__ == "__main__":
    verify("before")
    verify("after")
