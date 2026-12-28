"""Validate the two #587 reproductions offline. Run with Python 3, assertions on."""
import json
from collections import Counter
from pathlib import Path

if not __debug__:
    raise RuntimeError("enable assertions")
HERE = Path(__file__).resolve().parent
A, B = "Delta587", "Echo587"
iron, gold, oak, rock, redstone, piston = ["minecraft:" + item for item in
    ("iron_ingot", "gold_ingot", "oak_planks", "cobblestone", "redstone", "piston")]
recipe = [oak, oak, oak, rock, iron, rock, rock, redstone, rock]
wrong = recipe.copy()
wrong[4] = gold
empty = [None] * 9
partial = [iron] + [None] * 8


def rows(path):
    return [json.loads(line) for line in path.read_text().splitlines()]


def check_trial(folder, traced):
    trial = rows(folder / "trial.jsonl")
    index = {t["stage"]: t for t in trial}
    assert len(index) == len(trial) == (47 if traced else 12)
    assert all(a["mono_ns"] < b["mono_ns"] for a, b in zip(trial, trial[1:]))
    checks = 0
    for name, row in index.items():
        if "server" not in row:
            continue
        checks += 1
        board = row["server"]
        replacement = name.startswith("swap-") and name != "swap-original"
        filled = (name.startswith(("control-", "retry-"))
                  and name.endswith(("result", "recovered", "closed", "reopen")))
        swapped = replacement and name.endswith(("result", "closed", "reopen", "finish"))
        missing = name.startswith(("held-", "settled-")) and name.endswith(("result", "closed", "reopen"))
        cells = (wrong if swapped else recipe if filled else
                 partial if name.endswith(("partial", "restored", "checked")) else empty)
        items = [[item, 1] if item else None for item in cells]
        assert board["cells"] == items, name
        assert board["grid"] == board["table"] == Counter(x for x in cells if x)
        assert not any(board[k] for k in ("stored", "loose", "any_drop"))
        assert all(not p["cursor"] for p in board["players"].values())
        total = Counter(recipe + [piston] + ([gold] if replacement else []))
        other = Counter([iron] if missing or swapped else [gold] if replacement else [])
        assert board["players"][B]["bag"] == other
        assert board["players"][A]["bag"] == total - other - Counter(board["grid"])
        assert total == sum((Counter(v["bag"]) for v in board["players"].values()), Counter(board["grid"]))
        closed = name.endswith(("-closed", "-finish", "-original"))
        assert set(row["views"]) == (set() if closed else {A, B})
        for who, v in row["views"].items():
            assert v["grid"] == items and not v["storage"]
            assert v["preview"] == ([piston, 1] if filled else
                                    ["minecraft:iron_nugget", 9] if cells == partial else None)
            actual = Counter()
            for item, count in v["bag"].values():
                actual[item] += count
            assert actual == board["players"][who]["bag"]
    assert checks == (28 if traced else 7)
    clicks = rows(folder / "delta/clicks.jsonl")
    for case in (["control", "settled", "held", "retry", "swap"] if traced else ["swap"]):
        ready, press, clicked = [index[case + "-" + s] for s in ("ready", "press", "clicked")]
        if case in ("settled", "held", "swap"):
            taken = index[case + "-withdrawn"]
            assert ready["tick"] < taken["tick"] < press["tick"]
            assert taken["bag"] == {iron: 1} and taken["view"]["bag"] == {"37": [iron, 1]}
            assert taken["view"]["grid"] == ([[gold, 1]] if case == "swap" else [None]) + [None]*8
            if case == "swap":
                assert taken["grid"].strip().endswith('[{count: 1, Slot: 0b, id: "minecraft:gold_ingot"}]')
            else:
                assert "Found no elements matching CopperlineRefiner.SharedTable" in taken["grid"]
        transfer, = press["button"]["matches"]
        assert ready["button"]["state"] == "enabled"
        assert transfer["context"]["recipe"] == piston
        assert transfer["active"] == (case != "settled")
        assert press["button"]["state"] == ("disabled" if case == "settled" else "enabled")
        assert clicked["screen"].endswith("RecipesGui" if case == "settled" else "ProjectTableScreen")
        assert clicked["trace_rows"] - press["trace_rows"] == (2 if traced and case != "settled" else 0)
        events = [c["reply"]["action"] for c in clicks if c["step"] == case+"-press" and c["cmd"] == "mouse"]
        assert events == ["move", "hold", "up"], events
    gates = rows(folder / "timing.jsonl")
    assert [g["stage"] for g in gates] == (["ready"] + ["gate closed", "first held buffer", "gate opened"]
                                           * (2 if traced else 1) + ["done"])
    for i, case in enumerate(["held", "swap"] if traced else ["swap"]):
        start, buffer, end = gates[1+i*3:4+i*3]
        assert start["sent"] == buffer["sent"] == end["sent"] and buffer["withheld"] > 0
        assert start["mono_ns"] < index[case+"-withdrawn"]["mono_ns"] < index[case+"-press"]["mono_ns"]
        assert index[case+"-press"]["mono_ns"] < index[case+"-clicked"]["mono_ns"] < end["mono_ns"]
        print(folder.name, case, round((end["mono_ns"]-start["mono_ns"])*1e-9, 3), "seconds held")
    save = json.loads((folder / "save.json").read_text())
    assert not save["loadedStock"]
    assert save["cells"] == [dict(Slot=i, id=item, count=1) for i, item in enumerate(wrong)]
    assert save["players"] == {A: [dict(Slot=8, id=piston, count=1)], B: [dict(Slot=9, id=iron, count=1)]}
    print(folder.name, checks, "inventory audits", "saved chunk", save.pop("lastUpdate"))
    return index, save


def verify():
    observed, saved = check_trial(HERE / "observed", True)
    _, plain = check_trial(HERE / "plain", False)
    assert saved == plain
    trace = rows(HERE / "observed/jeitrace587.jsonl")
    assert len(trace) == 8
    for i, (case, item) in enumerate(zip(["control", "held", "retry", "swap"], [iron, None, iron, gold])):
        before, after = trace[i*2:i*2+2]
        assert before["phase"] == "entry" and after["phase"] == "return"
        assert before["id"] == after["id"] == i+1 and before["tick"] == after["tick"]
        assert before["player"] == after["player"] == A
        assert observed[case+"-press"]["tick"] <= before["tick"] <= observed[case+"-clicked"]["tick"]
        assert not before["cursor"] and not after["cursor"]
        assert len(before["operations"]) == 9 and before["complete"] and not before["maximum"]
        op, = [v for v in before["operations"] if v["to"] == 5]
        assert op["from"] == 1 and op["count"] == 1
        assert op["source"] == ([item, 1] if item else None)
        assert after["accepted"] == (item is not None)
        assert after["preview"] == ([piston, 1] if item == iron else None)
        assert [after["grid"][str(n)] for n in range(1,10)] == observed[case+"-reopen"]["server"]["cells"]
        print(case, before["tick"], item, after["accepted"])


if __name__ == "__main__":
    verify()
