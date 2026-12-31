"""Check only the directed fixture's selected JSON. No game or network access."""
import json
from pathlib import Path
import re
from uuid import UUID

def read(name):
    return json.loads(Path(__file__).with_name(name + ".json").read_text())

def flour(items):
    return sum(int(count) for count in re.findall(r'count: (\d+), Slot: \d+b?, id: "create:wheat_flour"', items))

def stamp(site):
    return re.search(r"Stamp: (\[I; [^\]]+\])", site["NeoForgeData.VillageProduction"])[1]

source = "98730000-0000-4000-9000-000000000873"
before, pair, boot, up, end = (read("save-873" + s) for s in ("before", "pair", "boot", "up", "end"))
assert set(before) == {source} and before[source]["Stage"] == 2
assert pair == boot and up == end
assert len(pair) == 2 and pair[source] == up[source] == before[source]
copy, = set(pair) - {source}
assert set(up) == set(pair) and UUID(source) != UUID(copy)
assert pair[copy]["Commissioned"] == 0 and pair[copy]["Stage"] == 2
assert pair[copy]["Branch"] == "water"
assert up[copy] == dict(pair[copy], Stage=3, Branch="automatic")
for key in ("Ground", "Drive", "Entrance", "Min", "Max", "BuildingId"):
    assert pair[copy][key] != pair[source][key]

pending, both, restart, milling, upgraded, after, extra = (
    read("observe-" + s) for s in ("pending", "pair", "restart", "boot", "up", "end", "extra"))
assert "Willow · r2" in pending["active"] and "matching Facade" in pending["43"]["cover"]
assert both == restart and upgraded == after
for phase in (pending, both, restart, milling, upgraded, after, extra):
    assert "Willow · r3" in phase["shelf"]
    for item in ("paper", "ink_sac"):
        assert "Found 2 matching" in phase[item]
    if phase is not pending:
        assert "Found no elements" in phase["active"] and "No items" in phase["oak_planks"]
    for x, rpm in (("31", 16), ("43", 8)):
        mill = phase[x]
        assert mill["hub"].strip().endswith(f": {rpm}")
        assert mill["Speed"].strip().endswith(f": {-2*rpm}.0f")
        assert mill["side"].strip() == mill["copper"].strip() == "Test passed"
        if x == "31" or phase is not pending:
            assert "minecraft:oak_planks" in mill["cover"]
        assert mill["InputInventory.Items"].strip().endswith("[]")
        if phase in (pending, both, restart):
            assert mill["OutputInventory.Items"].strip().endswith("[]")
            assert "Found no elements" in mill["NeoForgeData.VillageProduction"]
        else:
            expected = 2 if phase is extra and x == "43" else 1
            assert f"grinding: {expected}L" in mill["NeoForgeData.VillageProduction"]
            assert stamp(mill) == stamp(milling[x])
assert stamp(milling["31"]) != stamp(milling["43"])
assert milling["31"] == upgraded["31"] == extra["31"]
assert flour(milling["31"]["OutputInventory.Items"]) > 0
produced = flour(milling["43"]["OutputInventory.Items"])
assert produced > 0 and produced == flour(upgraded["barrel"])
assert flour(extra["barrel"]) > produced
assert upgraded["43"]["OutputInventory.Items"].strip().endswith("[]")
assert extra["43"]["OutputInventory.Items"].strip().endswith("[]")
assert read("save-873last") == end and read("observe-final") == extra
last = read("observe-last")
assert last == dict(extra, shelf=extra["shelf"].replace("r3", "r4"),
                   paper=extra["paper"].replace("Found 2", "Found 1"),
                   ink_sac=extra["ink_sac"].replace("Found 2", "Found 1"))
print("OK", source, copy, "II/II -> II/III, separate counters 1/1 -> 1/2, copy flour", produced, "->", flour(extra["barrel"]))
