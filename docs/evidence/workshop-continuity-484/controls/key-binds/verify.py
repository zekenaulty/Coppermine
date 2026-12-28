"""Offline verifier. Never touches a game profile."""
import json
from pathlib import Path
import sys

if not __debug__:
    raise RuntimeError("Run without -O to check the records")

ROCK = "minecraft:granite"
BELT = "coppermine:work_belt"
GRID = "key.coppermine.grid_fill"
STORE = "key.coppermine.belt_store"
NORMAL = ["key.keyboard.left.alt", "key.keyboard.left.control"]
MOVED = ["key.keyboard.insert", "key.keyboard.home"]


def item(count, slot):
    return dict(id=ROCK, count=count, Slot=slot)


def host(worn, grid, drawer):
    assert worn["BeltId"] == [484, 10, 250, 1] and worn["Pages"] == worn["BeltSocket"] == 1
    assert worn["BeltTable"].get("Items", []) == grid
    assert worn.get("Stock", []) == drawer


def check(row, placed, i, first):
    source = 37 if first else 72
    bag = {1: 8, 3: 8, 5: 8, 6: 7, 7: 7, 10: 8, 11: 8}.get(i, 0)
    index = source if i <= 3 else 72
    grid = {4: 8, 6: 1, 8: 7}.get(i, 0)
    drawer = {7: 1, 8: 1, 9: 8}.get(i, 0)
    lifted = 8 if i == 2 else 0
    assert row["live"] == lifted and bag + grid + drawer + lifted == 8
    assert row["cursor"] == (dict(id=ROCK, count=8) if lifted else None)
    assert row["bag"] == ([item(bag, 9 if index == 37 else 8)] if bag else [])
    squares = [item(grid, 0)] if grid else []
    stock = [dict(Slot=0, Type=dict(id=ROCK, count=1), Quantity=drawer)] if drawer else []
    host(row["worn"], [] if placed else squares, [] if placed else stock)
    assert row["placed"] == dict(grid=squares if placed else [], stock=stock if placed else [])
    visible = [[slot, ROCK, count] for slot, count in [(1, grid), (10, drawer), (index, bag)] if count]
    assert row["cells"] == ([] if i == 11 else visible)
    assert (row["menu"] is None) == (i == 11)


def run(folder):
    def read(name):
        return json.loads((folder / (name + ".json")).read_text())

    baseline = read("keys-initial")
    for name, pair in (("initial", NORMAL), ("grid-set", [MOVED[0], NORMAL[1]]), ("both-set", MOVED),
                       ("restarted", MOVED), ("grid-reset", [NORMAL[0], MOVED[1]]), ("both-reset", NORMAL),
                       ("after-done", NORMAL)):
        row = read("keys-" + name)
        assert row["label"] == name and row["live"] == pair
        # On this build both per-row resets took effect before the options screen saved changes.
        assert row["saved"] == (MOVED if name in ("grid-reset", "both-reset") else pair)
        assert row["total"] == 180
        assert row["changed"] == sorted(k for i, k in enumerate((GRID, STORE)) if pair[i] != NORMAL[i])
        for i, k in enumerate((GRID, STORE)):
            assert row["overlaps"][k] == (baseline["overlaps"][k] if pair[i] == NORMAL[i] else [])
    assert len(list(folder.glob("step-*.json"))) == 66
    last = 0
    for phase in "abc":
        for platform in ("worn", "placed"):
            for i in range(1, 12):
                label = f"{phase}-{platform}-{i:02}"
                row = read("step-" + label)
                try:
                    assert row["label"] == label
                    assert last <= row["ticks"][0] <= row["ticks"][1]
                    last = row["ticks"][1]
                    if i == 1:
                        menu = row["menu"]
                    elif i < 11:
                        assert row["menu"] == menu
                    check(row, platform == "placed", i, label.startswith("a-worn"))
                except AssertionError as exc:
                    raise AssertionError(label) from exc
    for phase, pair in (("a", MOVED), ("c", NORMAL)):
        end = read(phase + "-stopped")
        assert end["keys"] == pair and end["count"] == 180
        belt = end["worn"]
        assert belt["id"] == BELT and belt["count"] == 1
        host(belt["components"]["minecraft:custom_data"], [], [])
        assert end["bag"] == [item(8, 8)] and end["cursor"] is None
        assert end["block"] == "coppermine:project_table" and not end["grid"] and not end["stock"]
    print("66 settled records, seven key states and two clean saves agree. Eight granite.")


if __name__ == "__main__":
    run(Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("records"))
