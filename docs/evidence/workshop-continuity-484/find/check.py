"""Offline #484 checks. Query spelling and highlighting are read from frames, not the bridge."""
import json
from pathlib import Path
import sys

if not __debug__:
    raise RuntimeError("Run checks without -O")

SAND = "minecraft:sand"
GOLD = "minecraft:gold_ingot"
BELT_ID = [484, 9, 250, 1]


def stack(placed, i, count=1):
    label = ("Red" if placed else "Ore") + str(i)
    return dict(id=SAND, count=count, components={"minecraft:custom_name": json.dumps(label)})


def groups(placed, step):
    gold = dict(id=GOLD, count=1)
    result = [dict(Slot=0, Type=gold, Quantity=3 if placed else 5)]
    result.extend(dict(Slot=i, Type=stack(placed, i), Quantity=1) for i in range(1, 28))
    if step not in (14, 15, 16):
        count = (3 if placed else 4) * (1 if step in (12, 13, 17) else 2)
        result.append(dict(Slot=53, Type=stack(placed, 28), Quantity=count))
    return result


def accounting(row, placed, n):
    assert row["belt"] == BELT_ID and not row["drops"]
    assert row["held"] == groups(False, 0 if placed else n)
    assert row["table"] == groups(True, n if placed else 0)
    half = 3 if placed else 4
    item = stack(placed, 28, half)
    carrying = n in (12, 14, 16)
    assert row["live"] == (half if carrying else 0)
    assert row["cursor"] == (item if carrying else None)
    loose = []
    if n in (13, 14, 15):
        loose.append({**item, "Slot": 1})
    if n in (15, 16, 17):
        loose.append({**item, "Slot": 2})
    assert row["loose"] == loose
    sand = sum(g["Quantity"] for key in ("held", "table") for g in row[key] if g["Type"]["id"] == SAND)
    assert sand + row["live"] + sum(i["count"] for i in loose) == 68


def view(row, placed, n):
    selected = 24 if placed else 23
    rejoin = 28 if placed else 27
    if n in (19, 21, selected + 2):
        assert row["screen"] == ("" if n == 21 else "RecipesGui")
        assert row["menu"] is None and not row["field"] and not row["cells"] and not row["arrows"]
        return
    assert row["screen"] == "ProjectTableScreen" and row["menu"] is not None
    focus = 3 <= n <= 11 or n == selected
    assert row["field"] == [n not in (1, 2, rejoin), focus]
    assert (row["focus"] == "EditBox") == focus

    if n in (6, 7):
        assert not row["arrows"] and not row["cells"]
        return
    second = n in (2, 3, 9) or 11 <= n <= 18
    arrows = [second, not second] if not row["live"] else [False, False]
    assert row["arrows"] == arrows
    # Stable menu ordinal 108 moves from cell 27 unfiltered to cell 1 filtered.
    if n in (2, 3):
        indices = list(range(82, 109))
    elif second:
        indices = [108]
    elif n in (1, rejoin) or (placed and n == 4):
        indices = list(range(10, 37))
    else:
        indices = list(range(11, 37)) + [82]
    positions = []
    stock = {g["Slot"]: g for g in groups(placed, n)}
    for i, index in enumerate(indices):
        group = stock.get(index - (10 if index < 37 else 55))
        key, count = (group["Type"]["id"], group["Quantity"]) if group else ("", 0)
        positions.append([index, 8 + 18 * (i % 9), 90 + 18 * (i // 9), key, count])
    assert row["cells"] == positions


def verify(folder):
    order = ([f"p{i:02}" for i in range(1, 23)] + [f"b{i:02}" for i in range(1, 27)]
             + [f"p{i:02}" for i in range(23, 29)] + ["b27"])
    assert {p.stem for p in folder.glob("[pb][0-9][0-9].json")} == set(order)
    tick = 0
    menu = None
    for name in order:
        row = json.loads((folder / (name + ".json")).read_text())
        try:
            assert row["step"] == name
            assert tick <= row["ticks"][0] <= row["ticks"][1]
            tick = row["ticks"][1]
            placed, n = name[0] == "p", int(name[1:])
            accounting(row, placed, n)
            view(row, placed, n)
            if name in ("p01", "p22", "b01", "b22", "p23", "p28", "b27"):
                assert menu != row["menu"]
                menu = row["menu"]
            elif row["menu"] is not None:
                assert row["menu"] == menu
        except AssertionError as exc:
            raise AssertionError(name) from exc
    saved = json.loads((folder / "stopped.json").read_text())
    assert saved == dict(table=groups(True, 0), held=groups(False, 0), belt=BELT_ID,
                         block="coppermine:project_table", grid=[], cursor=None)
    print("55 checkpoints, 4 JEI returns and stopped save agree. 68 sand, 8 gold.")


if __name__ == "__main__":
    verify(Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("records"))
