"""Informed dual-refinery Fluids access comparison. Use only on the marked QA pair."""
import json
from pathlib import Path
import sys
import time

import mcbotty
from check import check
from belt_reach import inventory_key, shown

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "held"))
from replay import (WHO, WORN, CURSOR, BELT, OUT, s, r, test_cursor, entity, cmd, tick,
                    quiet, require, active, open_held, leave, named, button, click, drops, reconnect)

TANK = "create:fluid_tank"
MILL = "coppermine:advanced_compact_water_mill"


def group(slot, key, name, count):
    return ('{Slot:' + str(slot) + ',Quantity:' + str(count) +
            ',Type:{id:"' + key + '",count:1,components:{"minecraft:custom_name":\'"' + name + '"\'}}}')


def belt(held):
    if held:
        stock = group(0, TANK, "Held Reserve", 3)
    else:
        stock = ",".join([group(0, "minecraft:gold_ingot", "Worn Marker", 7),
                          group(133, MILL, "Worn Mill", 1), group(134, TANK, "Worn Tank", 2)])
    fixture = ('BeltSocket:1b,BeltRefinery:{Overflow:"STOP",CopperFluidTanks:' + ("1" if held else "2")
               + ',NoCobble:1b,NoDeepslate:1b,SharedTable:{StationModules:'
                 '[{id:"coppermine:toolmaking_module",count:1}]}}')
    return (BELT + '[minecraft:custom_data={BeltFormat:1,BeltId:[I;484,8,250,' + ("1" if held else "2") +
            '],Pages:' + ("1" if held else "5") + ',' + fixture + ',Stock:[' + stock + ']}]')


def setup():
    require(not s.screen_class() and s.status()["in_world"], "start in QA world")
    require(cmd("list").startswith("There are 1 of ") and "[484]" in cmd("seed"), "sole QA player")
    require(cmd(f"execute if entity @a[name={WHO},gamemode=survival]") == "Test passed, count: 1", "Survival")
    require(not test_cursor("*") and not entity(CURSOR, True) and not drops(), "unexpected prior stock")
    cmd(f"tp {WHO} 0.5 -60 0.5 0 -55")
    time.sleep(.6)
    cmd(f"curios clear {WHO}")
    cmd(f"clear {WHO}")
    require("Replaced slot" in cmd(f"curios replace belt 0 {WHO} with {belt(False)}"), "equip")
    require("Replaced" in cmd(f"item replace entity {WHO} hotbar.0 with {belt(True)}"), "hold")
    with quiet():
        s.act("hold", "key", "key.hotbar.1", "click")
    time.sleep(.65)


def station(item):
    tag = item["components"]["minecraft:custom_data"]
    plant = tag["BeltRefinery"]
    modules = plant["SharedTable"]["StationModules"]
    require(not plant.get("SharedTable",{}).get("Items"), "unexpected grid stock")
    require(not plant.get("SharedTable",{}).get("TableDrawerGroups"), "unexpected drawer")
    return dict(belt=tag["BeltId"], pages=tag["Pages"], groups=tag.get("Stock",[]),
                tanks=plant.get("CopperFluidTanks", 0), tankItems=plant.get("CopperFluidTankItems",[]),
                engines=plant.get("WaterEngines",{}).get("Mills",[]), modules=modules)


def ledger():
    begin = tick()
    items = entity("Inventory")
    h, = [i for i in items if i["Slot"] == 0]
    mirror, = [i for i in items if i["Slot"] == 94]
    w = entity(WORN)
    require(mirror == {**w, "Slot":94}, "inventory mirror differs")
    require(h["id"] == w["id"] == BELT and h["count"] == w["count"] == 1, "two belts")
    loose = [i for i in items if i["Slot"] not in (0, 94)]
    cur = entity(CURSOR, True)
    live = test_cursor("*")
    actual = [test_cursor(k) for k in (TANK, MILL)]
    require(sum(actual) == live == (cur["count"] if cur else 0), (cur,live,actual))
    require(not drops(), "ground")
    return dict(ticks=[begin,tick()], held=station(h), worn=station(w), loose=loose, cursor=cur,
                live=actual, drops=[])


def controls():
    want = {"Inventory", "Belt", "‹", "›", "Workbench", "Smelt", "Refine", "Station", "Engines", "Fluids",
            "+Tank", "-Tank", "Install", "+ Belt"}
    return {mcbotty.label_of(v): v["active"] for v in shown(s)
            if mcbotty.label_of(v) in want and (mcbotty.label_of(v) != 'Belt' or v["width"] == 30)}


def hover(x, y):
    with quiet():
        s.act("hover", "mouse", "move", "--x", x, "--y", y)
    time.sleep(.4)


def frame(label, away=True):
    if away:
        hover(24, 118)
    with quiet():
        s.frame(label, 2)


def sample(step):
    path = OUT / (step + ".json")
    require(not path.exists(), "new reading only")
    row = dict(step=step, screen=s.screen_class().split(".")[-1], menu=s.screen().get("container_id"),
               active=active(), buttons=controls(), **ledger())
    path.write_text(json.dumps(row) + "\n")
    check(int(step[:2]), row)
    print(step, row["screen"], row["menu"], row["live"], row["held"]["tanks"], row["worn"]["tanks"],
          [k for k,v in row["buttons"].items() if not v], flush=True)
    return row


def lower(tank=True, right=False):
    tab = named(s, "Belt", 30)
    with quiet():
        click(s, tab["x"] + (96 if tank else 78), tab["y"] + 57, int(right))
    time.sleep(.45)


def blocked(name):
    w = named(s, name)
    require(w and not w["active"], name)
    with quiet():
        click(s, w["x"] + w["width"]/2, w["y"] + w["height"]/2)
    time.sleep(.3)


def run():
    require(not any(OUT.glob("[0-9][0-9]-*.json")), "use fresh output")
    setup()
    ledger()
    with quiet():
        inventory_key(s)
    sample("01-worn")
    tab = named(s, "Inventory", 56)
    hover(tab["x"] + 72, tab["y"] + 6)
    frame("above", False)
    button("Fluids")
    sample("02-worn-fluid")
    frame("worn-station")
    leave()
    open_held()
    sample("03-held")
    frame("held-workbench")

    button("Smelt", 62)
    sample("04-smelt")
    button("Fluids")
    sample("05-fluids")
    frame("held-fluids")
    button("Belt", 30)
    sample("06-page1")
    for _ in range(4):
        button("›", 12)
    sample("07-page5")
    frame("two-parts")

    lower(False)
    sample("08-mill")
    frame("wrong")
    blocked("+Tank")
    sample("09-negative")

    lower(False)
    sample("10-put-back")

    lower(right=True)
    sample("11-lift")
    frame("lift")
    button("Inventory", 56)
    sample("12-carry")
    button("Belt", 30)
    sample("13-return")

    button("+Tank")
    time.sleep(.35)
    sample("14-fitted")
    frame("fitted")

    button("Engines")
    sample("15-engines")
    button("Fluids")
    sample("16-back")
    frame("back")
    button("Station")
    sample("17-station")
    frame("station")
    button("Fluids")
    sample("18-pool")
    button("-Tank")
    time.sleep(.35)
    sample("19-recovered")
    frame("recovered")

    button("Station")
    sample("20-staged")
    button("Fluids")
    sample("21-revisit")
    tab = named(s, "Inventory", 56)
    cell, = [v for v in s.screen()["slots"] if v["menu_index"] == 35 and v["item"]["id"] == TANK]
    with quiet():
        click(s, tab["x"] - 11 + cell["x"] + 8, tab["y"] - 129 + cell["y"] + 8)
    time.sleep(.45)
    sample("22-from-bar")
    button("+Tank")
    time.sleep(.35)
    sample("23-refit")
    leave()
    open_held()
    sample("24-reopen")
    button("Fluids")
    sample("25-reopen-pool")
    frame("reopen")
    button("Belt", 30)
    sample("26-reopen-belt")
    frame("reopen-belt")

    leave()
    with quiet():
        s.disconnect()
    time.sleep(1)
    reconnect()
    open_held()
    sample("27-rejoin")
    button("Fluids")
    sample("28-rejoin-pool")
    frame("rejoined")
    leave()
    require(not ledger()["loose"], "unexpected loose stock")


if __name__ == "__main__":
    try:
        run()
    finally:
        r.close()
