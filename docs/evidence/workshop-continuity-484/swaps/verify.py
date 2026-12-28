"""Offline #484 ledger, including separated samples and the stopped save."""
from collections import Counter
import json
from pathlib import Path
import re
import sys

if not __debug__:
    raise RuntimeError("Run without -O to check the records")

LOG = "minecraft:oak_log"
BELT = "coppermine:work_belt"
QUARTZ = "minecraft:quartz"


def lot(code, n):
    name = "Guide" if code > 90 else "Reserve" if code in (11, 12) else "Lot"
    return dict(id=LOG, count=n, components={"minecraft:custom_name": json.dumps(name),
                                           "minecraft:custom_data": {"Case": code}})


def host(code, top, square):
    stock = [dict(Slot=1, Quantity=64 + code, Type=lot(10 + code, 1))]
    if top:
        stock.insert(0, dict(Slot=0, Quantity=top["count"], Type=lot(top["components"]["minecraft:custom_data"]["Case"], 1)))
    return dict(grid=[dict(square, Slot=0)] if square else [],
                guide=[dict(lot(code + 90, 1), Slot=0)], stock=stock)


def expected(kind, i):
    # p finishes before w begins. The additional held filter runs after both.
    group = {1: lot(1, 11), 2: lot(2, 13)}
    bag = {6: lot(1, 3), 7: lot(2, 4), 8: lot(9, 5), 9: dict(id=QUARTZ, count=3), -106: lot(40, 7)}
    grid = {1: None, 2: None}
    cursor = None
    for code, position in ((1, "p"), (2, "w")):
        if kind == position:
            if i in (2, 3, 5, 6):
                slot = 8 if i < 5 else -106
                group[code], bag[slot] = bag[slot], group[code]
            if i in (14, 16):
                grid[code] = bag.pop(8 if i == 14 else -106)
            if 18 <= i <= 22:
                cursor = bag.pop(9)
        if "pwf".index(kind) >= code or (kind == position and i >= 24):
            match = bag.pop(5 + code)
            group[code]["count"] += match["count"]
            if kind == position and i == 25:
                bag[5 + code], group[code] = group[code], None
    if kind == "f":
        held = dict(Pages=1, Pickup=0, Magnet=1, BeltFormat=1, BeltId=[484, 11, 250, 2], FilterMode=1)
        if i >= 3:
            held["Filter"] = {"0": LOG}
        bag[0] = dict(id=BELT, count=1, components={"minecraft:custom_data": held})
        if i in (2, 3):
            cursor = bag.pop(8)
        if 7 <= i <= 9:
            cursor = bag.pop(9)
    return bag, cursor, host(1, group[1], grid[1]), host(2, group[2], grid[2])


def account(row):
    total = Counter()
    def count(v, amount):
        if v["id"] == LOG:
            total[v["components"]["minecraft:custom_data"]["Case"]] += amount
        elif v["id"] == QUARTZ:
            total["quartz"] += amount
    for v in row["bag"] + ([row["cursor"]] if row["cursor"] else []):
        count(v, v["count"])
    for v in row["placed"]["grid"] + row["worn"]["BeltTable"].get("Items", []):
        count(v, v["count"])
    for group in row["placed"]["stock"] + row["worn"]["Stock"]:
        count(group["Type"], group["Quantity"])
    assert total == {1: 14, 2: 17, 9: 5, 40: 7, 11: 65, 12: 66, "quartz": 3}


def check(row, kind, i):
    bag, cursor, placed, worn = expected(kind, i)
    assert row["ground"] == [] and row["live"] == (cursor or {}).get("count", 0)
    assert row["cursor"] == cursor and row["placed"] == placed
    tag = row["worn"]
    assert tag["BeltId"] == [484, 11, 250, 1] and tag["Pages"] == tag["BeltSocket"] == tag["BeltFormat"] == 1
    assert tag["Stock"] == worn["stock"] and tag.get("Depth", 0) == 0
    table = tag["BeltTable"]
    assert table.get("Items", []) == worn["grid"] and table["PinnedPlan"]["Items"] == worn["guide"]
    assert not table.get("TableDrawerGroups")
    slots = sorted(bag, key=lambda k: k if k >= 0 else 40)
    assert row["bag"] == [dict(bag[k], Slot=k) for k in slots]
    assert row["player"] == [[k, bag[k]["id"], bag[k]["count"]] for k in slots]
    account(row)

    if i == (14 if kind == "f" else 28):
        assert row["menu"] is None and not row["cells"]
        return
    assert row["menu"] is not None
    cells = []
    if kind == "f":
        if i >= 3:
            cells.append([0, LOG, 1])
        offset = 54
    else:
        assert row["drawer"] is (i not in (10, 11, 12))
        current = placed if kind == "p" else worn
        cells += [[1, LOG, v["count"]] for v in current["grid"]]
        cells += [[10 + v["Slot"], LOG, min(64, v["Quantity"])] for v in current["stock"]]
        cells.append([73, LOG, 1])
        offset = 64
    cells += [[offset + (k if k < 9 else -27), v["id"], v["count"]] for k, v in bag.items() if k >= 0]
    assert row["cells"] == sorted(cells)


def run(folder):
    def read(label):
        return json.loads((folder / (label + ".json")).read_text())

    bindings = {"key.hotbar." + n: "key.keyboard." + n for n in "789"}
    bindings["key.swapOffhand"] = "key.keyboard.f"
    assert read("setup") == bindings
    end = read("stopped")
    last, visits, swaps = 0, [], []
    for kind in "pwf":
        for i in range(1, 15 if kind == "f" else 29):
            label = f"{kind}{i:02}"
            row = read(label)
            try:
                assert row["label"] == label and last <= row["ticks"][0] <= row["ticks"][1]
                last = row["ticks"][1]
                check(row, kind, i)
                menu = row["menu"]
                if i in ((1, 11) if kind == "f" else (1, 3, 6, 27)):
                    assert menu is not None and menu not in visits
                    visits.append(menu)
                elif menu is not None:
                    assert menu == visits[-1]
                if kind == "f":
                    if i in (5, 6, 12, 13):
                        swaps.append(("BeltMenu", menu, 8 if i in (5, 12) else 40, 0))
                else:
                    buttons = {2: 8, 4: 8, 5: 40, 7: 40, 8: 8, 9: 40, 14: 8, 15: 8, 16: 40, 17: 40}
                    if i in buttons:
                        slot = 11 if i in (8, 9) else 1 if i >= 14 else 10
                        swaps.append(("ProjectTableMenu", menu, buttons[i], slot))
                    if i in (24, 25, 26):
                        swaps.append(("ProjectTableMenu", menu, 6 if kind == "p" else 7, 10))
            except AssertionError as exc:
                raise AssertionError(label) from exc
    observed = []
    for trace in end["traces"]:
        if " SWAP " in trace:
            name, menu, button, slot = re.match(r"(\w+) menu=(\d+) SWAP button=(\d+) slot=(\d+) ", trace).groups()
            observed.append((name, int(menu), int(button), int(slot)))
    assert observed == swaps and len(swaps) == 30 and len(visits) == 10
    final = read("f14")
    assert end["cursor"] is None and end["bag"] == final["bag"]
    assert end["worn"] == dict(Slot=0, count=1, id=BELT, components={"minecraft:custom_data": final["worn"]})
    assert end["placed"] == final["placed"] and end["block"] == "coppermine:project_table"
    print("70 snapshots, 10 menus, 30 SWAP traces and stopped save agree. 174 oak logs by component and 3 quartz.")


if __name__ == "__main__":
    run(Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("records"))
