"""Offline accounting and navigation checks for the 28 recorded observations."""
import json
from pathlib import Path
import sys

if not __debug__:
    raise RuntimeError("Run without -O for evidence checks")

TANK = "create:fluid_tank"
MILL = "coppermine:advanced_compact_water_mill"
BELT = "coppermine:work_belt"
GOLD = "minecraft:gold_ingot"


def item(key, label=None):
    stack = dict(id=key, count=1)
    if label:
        stack["components"] = {"minecraft:custom_name": json.dumps(label)}
    return stack


def group(slot, count, kind):
    return dict(Slot=slot, Quantity=count, Type=kind)


tank = item(TANK, "Worn Tank")
mill = item(MILL, "Worn Mill")
modules = [item("coppermine:toolmaking_module")]


def check(n, row):
    assert row["step"].startswith(f"{n:02}-")
    fitted = 14 <= n <= 18 or n >= 23
    on_bar = 19 <= n <= 21
    lifted = n in (11, 12, 13, 22)
    wrong = n in (8, 9)
    carrying = lifted or wrong
    groups = [group(0, 7, item(GOLD, "Worn Marker"))]
    if not wrong:
        groups.append(group(133, 1, mill))
    groups.append(group(134, 2 if n < 11 else 1, tank))

    h, w = row["held"], row["worn"]
    assert h == dict(belt=[484, 8, 250, 1], pages=1, modules=modules, engines=[],
                     groups=[group(0, 3, item(TANK, "Held Reserve"))],
                     tanks=1 + fitted, tankItems=[item(TANK), tank] if fitted else [])
    assert w == dict(belt=[484, 8, 250, 2], pages=5, modules=modules, engines=[],
                     groups=groups, tanks=2, tankItems=[])
    assert row["cursor"] == (mill if wrong else tank if lifted else None)
    assert row["live"] == [int(lifted), int(wrong)]
    assert row["loose"] == [{**tank, "Slot": 1}] * on_bar and not row["drops"]
    assert (h["tanks"] + w["tanks"] + h["groups"][0]["Quantity"] + w["groups"][-1]["Quantity"]
            + row["live"][0] + len(row["loose"])) == 8

    bench = n in (1, 3, 24, 27)
    smelt = n in (4, 17, 20)
    page1 = n in (6, 26)
    page5 = 7 <= n <= 23 and n != 12
    b = row["buttons"]
    if bench:
        assert row["screen"] == "ProjectTableScreen" and not b["Workbench"]
        assert ("Belt" in b) == (n != 1)
        slots = [[10, GOLD, 7] if n == 1 else [10, TANK, 3], [64, BELT, 1]]
    else:
        assert row["screen"].endswith("$PlantScreen")
        assert b["Belt"] == (not (page1 or page5))
        slots = [[34, BELT, 1]]
        if on_bar:
            slots.append([35, TANK, 1])
        if page1:
            assert not b["‹"] and b["›"]
            slots.append([94, GOLD, 1])
        if page5:
            assert b["‹"] == (not carrying) and not b["›"]
            if not wrong:
                slots.append([227, MILL, 1])
            slots.append([228, TANK, 1])
        if smelt:
            assert not b["Station"] and not b["Smelt"] and b["Fluids"]
        elif n == 15:
            assert not b["Engines"] and b["Fluids"]
        else:
            assert not b["Fluids"] and b["+Tank"] == lifted
            assert b["-Tank"] == b["Station"] == b["Engines"] == (not carrying)
    assert b["Inventory"] == (page1 or page5) and row["active"] == slots


def main(folder):
    files = sorted(folder.glob("[0-9][0-9]-*.json"))
    assert len(files) == 28
    last_tick = 0
    for n, path in enumerate(files, 1):
        row = json.loads(path.read_text())
        try:
            assert path.stem == row["step"]
            assert last_tick <= row["ticks"][0] <= row["ticks"][1]
            last_tick = row["ticks"][1]
            if n in (1, 2, 3, 4, 24, 25, 27, 28):
                if n not in (1, 27):
                    assert row["menu"] != menu
                menu = row["menu"]
            assert menu is not None and row["menu"] == menu
            check(n, row)
        except AssertionError as exc:
            raise AssertionError(path.name) from exc

    saved = json.loads((folder / "stopped.json").read_text())
    assert saved["mirrors"] == 0 and not saved["loose"] and saved["recovery"] is None
    for side in ("held", "worn"):
        tag, end = saved[side], row[side]
        assert (tag["BeltId"], tag["Pages"], tag["Stock"]) == (end["belt"], end["pages"], end["groups"])
        plant = tag["BeltRefinery"]
        assert plant["CopperFluidTanks"] == end["tanks"]
        assert plant.get("CopperFluidTankItems", []) == end["tankItems"]
        assert plant["SharedTable"]["StationModules"] == modules
        assert not plant["SharedTable"].get("Items") and not plant.get("WaterEngines")
    print("28 checkpoints and stopped save agree. Eight tanks, seven gold, one mill.")


if __name__ == "__main__":
    main(Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("records"))
