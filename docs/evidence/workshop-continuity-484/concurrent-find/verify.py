"""Reconcile the two independent views, exact names, player cursors and final save."""
import json
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "find"))
from check import BELT_ID, groups, stack

if not __debug__:
    raise RuntimeError("Use python3 without -O for checks")

RED28, RED29 = stack(True, 28, 6), stack(True, 29, 5)
BELT = "coppermine:work_belt"


def check_stock(n, row, mirror):
    original = groups(True, 0 if n < 8 else 14)
    if n in (4, 12, 16):
        original.insert(28, dict(Slot=28, Type=stack(True, 29), Quantity=5))
    assert row["table"] == original
    assert row["belt"] == BELT_ID and not row["drops"]
    assert row["cursor"] == {8: RED28, 17: RED29}.get(n)
    assert row["live"] == {8: 6, 17: 5}.get(n, 0)
    loose = []
    if n >= 9:
        loose.append({**RED28, "Slot": 1})
    if n >= 18:
        loose.append({**RED29, "Slot": 2})
    assert row["loose"] == loose
    assert row["otherCursor"] == (RED29 if n in (3, 5) else None)
    with_peer = n in (1, 2, 6, 7, 8, 9, 10, 11, 13, 14, 15)
    assert row["other"] == [{**RED29, "Slot": 0}] * with_peer + [mirror]
    total = sum(g["Quantity"] for g in row["table"] if g["Type"]["id"] == "minecraft:sand")
    total += sum(v["count"] for v in row["loose"] + row["other"] if v["id"] == "minecraft:sand")
    assert total + row["live"] + (row["otherCursor"] or {}).get("count", 0) == 38


def positions(row, cells):
    # Client enumerates in network slot order, not in physical screen order.
    by_slot = {g["Slot"]: g for g in row["table"]}
    result = []
    for i, k in enumerate(cells):
        g = by_slot.get(k - (10 if k <= 36 else 55))
        key, n = (g["Type"]["id"], g["Quantity"]) if g else ("", 0)
        result.append([k, 8 + 18 * (i % 9), 90 + 18 * (i // 9), key, n])
    return sorted(result)


def check_views(n, row):
    a, b = row["a"], row["b"]
    focus = n in (2, 3, 4, 5, 6, 11, 12, 13, 15, 16)
    assert a["field"] == [n != 1, focus] and (a["focus"] == "EditBox") == focus
    assert b["field"] == [False, False] and b["focus"] != "EditBox"
    assert b["arrows"] == [n not in (3, 5), False]
    assert b["cells"] == positions(row, range(82, 109))
    if n == 1:
        cells, arrows = range(10, 37), [False, True]
    elif n <= 9:
        cells, arrows = ([108] if n <= 3 else [108, 83]), [n != 8, False]
    elif n == 10:
        cells, arrows = [*range(11, 37), 82], []
    else:
        cells, arrows = ([] if n in (11, 15, 19) else [83]), []
    assert a["cells"] == positions(row, cells) and a["arrows"] == arrows


def verify(folder):
    files = sorted(folder.glob("[0-9][0-9]-*.json"))
    assert len(files) == 19
    last_tick = 0
    for n, path in enumerate(files, 1):
        row = json.loads(path.read_text())
        try:
            assert path.stem == row["name"] and path.stem.startswith(f"{n:02}-")
            if n == 1:
                mirror, = [v for v in row["other"] if v["Slot"] == 94]
                assert mirror["id"] == BELT and mirror["count"] == 1
                assert not mirror["components"]["minecraft:custom_data"].get("Stock")
            else:
                assert (row["a"]["menu"] != prev["a"]["menu"]) == (n in (10, 19))
                assert (row["b"]["menu"] != prev["b"]["menu"]) == (n == 19)
            assert last_tick <= row["ticks"][0] <= row["ticks"][1] <= row["end"]
            last_tick = row["end"]
            check_stock(n, row, mirror)
            check_views(n, row)
            prev = row
        except AssertionError as exc:
            raise AssertionError(path.name) from exc

    solo = json.loads((folder / "rejoin.json").read_text())
    for k in ("belt", "table", "loose", "live", "cursor", "drops"):
        assert solo[k] == row[k]
    assert solo["a"]["field"] == [False, False] and solo["a"]["arrows"] == [False, True]
    assert solo["a"]["cells"] == positions(solo, range(10, 37))
    saved = json.loads((folder / "stopped.json").read_text())
    assert saved["block"] == "coppermine:project_table" and not saved["grid"]
    assert saved["table"] == row["table"] and set(saved["players"]) == {"a", "b"}
    a, b = saved["players"]["a"], saved["players"]["b"]
    assert a["cursor"] is None and not a["worn"]
    assert b == dict(cursor=None, inventory=[], worn=[{**mirror, "Slot": 0}])
    belt, *loose = a["inventory"]
    assert loose == row["loose"] and (belt["id"], belt["Slot"], belt["count"]) == (BELT, 0, 1)
    tag = belt["components"]["minecraft:custom_data"]
    assert tag["BeltId"] == BELT_ID and tag["Stock"] == groups(False, 0)
    print("19 paired observations, solo rejoin and both saved players agree. 27 + 6 + 5 Red, 35 Ore, 8 gold.")


if __name__ == "__main__":
    verify(Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("records"))
