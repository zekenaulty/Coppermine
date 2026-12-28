"""#484 informed replay for the marked QA pair. Replaces that player's disposable inventory."""
import json
from pathlib import Path
import sys
import time

import mcbotty
from check import accounting, view
from project_find_memory import find_box
from belt_reach import shown

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "held"))
from replay import (WHO, BELT, CURSOR, C, OUT, s, r, cmd, entity, data, test_cursor, drops, tick,
                    quiet, require, open_held, leave, button, click, reconnect)

T = "6 -60 3"
TEMP = "8 -60 3"
TABLE = "ProjectTableScreen"
STOCK = 'Items[0].components."minecraft:custom_data".Stock'


def make(tag, quantity, item):
    return f'{{Slot:{tag},Quantity:{quantity},Type:{{id:"minecraft:{item}",count:1}}}}'


def stock(placed):
    yield make(0, 3 if placed else 5, "gold_ingot")
    for i in range(1, 29):
        slot = i if i < 28 else 53
        n = 1 if i < 28 else (6 if placed else 8)
        label = ("Red" if placed else "Ore") + str(i)
        yield (make(slot, n, "sand")[:-2] +
               ',components:{"minecraft:custom_name":\'"' + label + '"\'}}}')


def setup():
    require(not s.screen_class() and s.status()["in_world"], "start without a menu")
    require(cmd("list").startswith("There are 1 of ") and "[484]" in cmd("seed"), "solo QA")
    require(cmd(f"execute if entity @a[name={WHO},gamemode=survival]") == "Test passed, count: 1", "Survival")
    require(not test_cursor("*") and not entity(CURSOR, True) and not drops(), "prior cursor or drops")
    for pos in (T, TEMP):
        require(cmd(f"execute if block {pos} air").startswith("Test passed"), ("need air", pos))
    cmd(f"curios clear {WHO}")
    cmd(f"clear {WHO}")
    cmd(f"setblock {T} coppermine:project_table" +
        '{BarrelDrawerFittings:[{id:"coppermine:barrel_drawer",count:1}]}')
    cmd(f"setblock {TEMP} minecraft:barrel" +
        '{Items:[{Slot:0b,id:"coppermine:work_belt",count:1,components:{"minecraft:custom_data":' +
        '{BeltFormat:1,BeltId:[I;484,9,250,1],BeltSocket:1b,BeltTable:{},Pages:2}}}]}')
    for pos, path in ((T, "TableDrawerGroups"), (TEMP, STOCK)):
        for entry in stock(pos == T):
            reply = cmd(f"data modify block {pos} {path} append value {entry}")
            require("Modified block data" in reply, reply)
    require("Replaced" in cmd(f"item replace entity {WHO} hotbar.0 from block {TEMP} container.0"), "belt")
    cmd(f"data remove block {TEMP} Items")
    cmd(f"setblock {TEMP} air")
    with quiet():
        s.act("hold", "key", "key.hotbar.1", "click")
    time.sleep(.65)


def enter(placed):
    require(not s.screen_class(), "menu already open")
    cmd(f"tp {WHO} 6.5 -60 1.5 0 " + ("29.2" if placed else "-55"))
    time.sleep(.7)
    if placed:
        require(s.state()["crosshair"].get("type") == "block", "placed aim")
        with quiet():
            s.act("open", "key", "key.use", "click")
        time.sleep(1.3)
    else:
        open_held()
    require(s.screen_class().endswith(TABLE), s.screen_class())


def raw(key, state="click"):
    with quiet():
        s.act("key", "raw-key", "key.keyboard." + key, state)


def chord(mod, key):
    raw("left." + mod, "down")
    try:
        raw(key)
    finally:
        raw("left." + mod, "up")
    time.sleep(.3)


def type_key(key):
    raw(key, "down")
    try:
        require(s.screen_class().endswith(TABLE), ("unexpected binding", key))
        with quiet():
            s.act("char", "text", key)
    finally:
        raw(key, "up")
    time.sleep(.22)


def hover(x, y):
    with quiet():
        s.act("hover", "mouse", "move", "--x", x, "--y", y)
    time.sleep(.25)


def frame(label):
    with quiet():
        s.frame(label, 2)


def inventory():
    origin = tick()
    placed = data(cmd(f"data get block {T} TableDrawerGroups").split("has the following block data: ")[-1])
    items = entity("Inventory")
    held, = [i for i in items if i["Slot"] == 0]
    require(held["id"] == BELT and held["count"] == 1, "missing belt")
    tag = held["components"]["minecraft:custom_data"]
    require(tag["Pages"] == 2 and "BeltTable" in tag, "belt host")
    carried = entity(CURSOR, True)
    live = test_cursor("*")
    require(live == (carried["count"] if carried else 0), ("cursor", live, carried))
    require(not drops(), "ground")
    return dict(ticks=[origin, tick()], held=tag["Stock"], belt=tag["BeltId"], table=placed,
                loose=[i for i in items if i["Slot"] != 0], cursor=carried, live=live, drops=[])


def capture(label, shot=False):
    time.sleep(.5)
    path = OUT / (label + ".json")
    require(not path.exists(), "fresh data")
    sc = s.screen()
    box = find_box(s)
    focus = (sc.get("focused_class") or "").split(".")[-1]
    slots = [[v["menu_index"], v["x"], v["y"], v["item"]["id"], v["item"]["count"]]
             for v in sc.get("slots", []) if v["active"] and 90 <= v["y"] <= 126 and 8 <= v["x"] <= 152]
    arrows = [v["active"] for v in shown(s) if mcbotty.label_of(v) in
              ("Previous drawer page", "Next drawer page")]
    row = dict(step=label, screen=(sc.get("class") or "").split(".")[-1], focus=focus,
               field=[box["visible"], box["focused"]] if box else [],
               menu=sc.get("container_id"), arrows=arrows, cells=slots, **inventory())
    path.write_text(json.dumps(row) + "\n")
    accounting(row, label[0] == "p", int(label[1:]))
    view(row, label[0] == "p", int(label[1:]))
    print(label, row["screen"], row["menu"], focus, row["field"], arrows, len(slots),
          [(k[0], k[-1]) for k in slots[-2:]], row["live"], flush=True)
    if shot:
        frame("view-" + label)
    return row


def upper():
    box = find_box(s)
    hover(box["x"] + 6, box["y"] + 96)


def over_jei():
    hover(s.screen()["gui_width"] - 32, 53)


def cell(index, right=False):
    box = find_box(s)
    slot, = [v for v in s.screen()["slots"] if v["active"] and v["menu_index"] == index]
    with quiet():
        click(s, box["x"] - 7 + slot["x"] + 8, box["y"] - 2 + slot["y"] + 8, int(right))
    hover(22, 112)


def away():
    hover(22, 112)


def exercise(host, query):
    placed = host == "p"
    enter(placed)
    capture(host + "01", not placed)
    button("Next drawer page")
    away()
    capture(host + "02", True)
    button("Find")
    over_jei()
    capture(host + "03", True)
    for key in query:
        type_key(key)
        if key == "r":
            capture(host + "04", True)
    away()
    capture(host + "05", True)
    type_key("q")
    capture(host + "06", True)
    upper()
    chord("control", "f")
    away()
    capture(host + "07", True)
    for key in query:
        type_key(key)
    capture(host + "08", True)
    raw("enter")
    capture(host + "09", True)
    chord("shift", "enter")
    capture(host + "10")
    chord("shift", "enter")
    capture(host + "11")

    cell(108, True)
    capture(host + "12", True)
    cell(65)
    capture(host + "13")
    cell(108)
    capture(host + "14", True)
    cell(66)
    capture(host + "15", True)
    cell(65)
    capture(host + "16")
    cell(108)
    capture(host + "17", True)
    cell(66)
    cell(108)
    capture(host + "18", True)

    over_jei()
    frame("target" if placed else "held-target")
    raw("r")
    time.sleep(.75)
    away()
    capture(host + "19", True)
    require(s.screen_class().endswith("RecipesGui"), "recipe")
    raw("escape")
    capture(host + "20", True)
    raw("e")
    time.sleep(.7)
    capture(host + "21")
    enter(placed)
    away()
    capture(host + "22", True)


def selection(host, start):
    upper()
    chord("control", "f")
    raw("right")
    chord("shift", "left")
    away()
    capture(host + str(start), True)
    raw("escape")
    capture(host + str(start + 1), True)
    over_jei()
    raw("r")
    time.sleep(.75)
    require(s.screen_class().endswith("RecipesGui"), "recipe after blur")
    capture(host + str(start + 2))
    away()
    raw("escape")
    capture(host + str(start + 3), True)
    leave()


def run():
    require(not any(OUT.glob("[pb][0-9][0-9].json")), "use fresh output")
    setup()
    exercise("p", "red")
    leave()
    exercise("b", "ore")
    selection("b", 23)
    enter(True)
    away()
    capture("p23", True)
    selection("p", 24)
    with quiet():
        s.disconnect()
    time.sleep(1)
    reconnect()
    for placed, label in ((True, "p28"), (False, "b27")):
        enter(placed)
        away()
        capture(label, True)
        leave()
    inventory()


if __name__ == "__main__":
    try:
        run()
    finally:
        r.close()
