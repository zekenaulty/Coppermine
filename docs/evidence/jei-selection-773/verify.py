"""Offline checks for the two disposable clients. No world or running game needed."""
from collections import Counter
import json
from pathlib import Path

root = Path(__file__).parent
if not __debug__:
    raise SystemExit("Assertions required")

rows = [json.loads(line) for line in (root / "trial.jsonl").read_text().splitlines()]
by = {r["stage"]: r for r in rows}
assert len(by) == len(rows)
gate = [json.loads(line) for line in (root / "timing.jsonl").read_text().splitlines()]
assert [r["stage"] for r in gate] == ["ready"] + ["gate closed", "first held buffer", "gate opened"] * 2 + ["done"]
a, b = "Delta587", "Echo587"
oak, stone, iron, dust, gold, piston = ["minecraft:" + k for k in
                                       ("oak_planks", "cobblestone", "iron_ingot", "redstone", "gold_ingot", "piston")]
recipe = [oak] * 3 + [stone, iron, stone, stone, dust, stone]
full = [[item, 1] for item in recipe]
for i, name in enumerate(("held", "swap")):
    start, withheld, end = gate[1 + 3*i:4 + 3*i]
    assert start["sent"] == withheld["sent"] == end["sent"] and withheld["withheld"] > 0
    withdraw, press, clicked = [by[name + "-" + step] for step in ("withdrawn", "press", "clicked")]
    assert start["mono_ns"] < withdraw["mono_ns"] < press["mono_ns"] < clicked["mono_ns"] < end["mono_ns"]
    assert withdraw["bag"] == {iron: 1} and withdraw["tick"] < press["tick"]
    assert press["button"]["state"] == "enabled"
    target, = press["button"]["matches"]
    assert target["context"]["recipe"] == piston
    print(name, round((end["mono_ns"] - start["mono_ns"]) / 1e9, 3), "s", press["tick"])

def stock(pairs):
    result = Counter()
    for item, count in pairs:
        result[item] += count
    return result

def check(stage, cells, first, second):
    row = by[stage]
    server = row["server"]
    assert server["cells"] == cells and server["grid"] == server["table"] == stock(c for c in cells if c)
    assert not any(server[k] for k in ("loose", "stored", "any_drop"))
    assert set(server["players"]) == {a, b}
    for player, bag in ((a, first), (b, second)):
        assert server["players"][player] == {"bag": Counter(bag), "cursor": {}}
        if stage not in ("before-reconnect", "reconnected", "finish"):
            view = row["views"][player]
            assert view["grid"] == cells and not view["storage"] and stock(view["bag"].values()) == Counter(bag)
            if cells == full:
                assert view["preview"] == [piston, 1]

for stage in ("control-result", "control-reopen", "retry-recovered", "retry-reopen"):
    check(stage, full, [piston], [])
bag = [piston, dust] + [oak]*3 + [stone]*4
for stage in ("held-result", "held-reopen"):
    check(stage, [None]*9, bag, [iron])
for stage in ("swap-result", "swap-reopen", "before-reconnect", "reconnected", "after-rejoin"):
    check(stage, [[gold, 1]] + [None]*8, bag, [iron])
for stage in ("fresh-success", "fresh-reopen", "finish"):
    check(stage, full, [piston], [gold])
saved = json.loads((root / "jei773-save.json").read_text())
assert saved["cells"] == [dict(Slot=i, count=1, id=item) for i, item in enumerate(recipe)]
assert saved["players"] == {a: [dict(Slot=8, count=1, id=piston)], b: [dict(Slot=9, count=1, id=gold)]}
assert not saved["loadedStock"]
print("Two refusals, controls, rejoin, fresh retry and stopped save agree.")
