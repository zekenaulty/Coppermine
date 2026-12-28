"""#484 physical 9 and F. Only the marked f250s pair, replaces the one QA player's gear."""
import json
import time

from belt_reach import inventory_key, origin, slot_at
from search import (s, r, WHO, OUT, TABLE, CURSOR, BELT, test_cursor, drops, entity, cmd, data,
                    tick, quiet, require, click, leave, raw, away, hover, frame)
from replay import WORN

PLACE = "10 -60 -4"
POS = "10.5 -60 -5.5 0 29.2"


def meta(code):
    name = "Guide" if code >= 90 else "Reserve" if code in (11, 12) else "Lot"
    return ('"minecraft:custom_name":\'"' + name + '"\',"minecraft:custom_data":{Case:' + str(code) + '}')


def host_text(code):
    def group(slot, item, qty):
        return ('{Slot:' + str(slot) + ',Quantity:' + str(qty) +
                ',Type:{id:"minecraft:oak_log",count:1,components:{' + meta(item) + '}}}')
    plan = ('PinnedPlan:{Items:[{Slot:0b,id:"minecraft:oak_log",count:1,components:{' +
            meta(90 + code) + '}}]}')
    groups = '[' + group(0, code, 9 + 2 * code) + ',' + group(1, 10 + code, 64 + code) + ']'
    return plan, groups


def setup():
    require(not s.screen_class() and s.status()["in_world"], "start without screen")
    require(cmd("list").startswith("There are 1 of ") and "[484]" in cmd("seed"), "single QA")
    require(cmd(f"execute if entity @a[name={WHO},gamemode=survival]") == "Test passed, count: 1", "Survival")
    require(not test_cursor("*") and not entity(CURSOR, True) and not drops(), "cursor or ground")
    require(cmd(f"execute if block {PLACE} air").startswith("Test passed"), "need fresh air")
    require(not (OUT / "setup.json").exists(), "start once")
    mapping = s.bridge.call("GET", "/control/keymaps")[1]
    expected = {"key.hotbar." + i: "key.keyboard." + i for i in "789"}
    expected["key.swapOffhand"] = "key.keyboard.f"
    live = {k["name"]: k["bound_key"] for k in mapping["keymaps"] if k["name"] in expected}
    require(live == expected, "check physical keys")
    cmd(f"tp {WHO} {POS}")
    time.sleep(.8)
    cmd(f"curios clear {WHO}")
    cmd(f"clear {WHO}")
    plan, groups = host_text(1)
    cmd(f"setblock {PLACE} coppermine:project_table" + "{" + plan + ",TableDrawerGroups:" + groups + "}")
    require(cmd(f"execute if block {PLACE} coppermine:project_table").startswith("Test passed"), "place")
    plan, groups = host_text(2)
    belt = (BELT + "[minecraft:custom_data={BeltFormat:1,BeltId:[I;484,11,250,1],BeltSocket:1b,Pages:1," +
            "BeltTable:{" + plan + "},Stock:" + groups + "}]")
    require("Replaced slot" in cmd(f"curios replace belt 0 {WHO} with {belt}"), "wear")
    for where, code, qty in (("hotbar.6", 1, 3), ("hotbar.7", 2, 4), ("hotbar.8", 9, 5), ("weapon.offhand", 40, 7)):
        item = ("minecraft:oak_log[minecraft:custom_name='\"Lot\"',minecraft:custom_data={Case:" + str(code) + "}]")
        require("Replaced" in cmd(f"item replace entity {WHO} {where} with {item} {qty}"), where)
    require("Replaced" in cmd(f"item replace entity {WHO} inventory.0 with minecraft:quartz 3"), "marker")
    (OUT / "setup.json").write_text(json.dumps(live) + "\n")
    time.sleep(.75)


def open_host(placed):
    require(not s.screen_class(), "close before open")
    with quiet():
        if placed:
            cmd(f"tp {WHO} {POS}")
            time.sleep(.6)
            require(s.state()["crosshair"].get("type") == "block", "aim")
            s.act("use", "key", "key.use", "click")
            time.sleep(1.35)
        else:
            inventory_key(s)
    require(s.screen_class().endswith(TABLE), "Workbench")


def table():
    nbt = data(cmd(f"data get block {PLACE}").split("has the following block data: ")[-1])
    return dict(grid=nbt.get("Items", []), guide=nbt["PinnedPlan"]["Items"], stock=nbt["TableDrawerGroups"])


def sample(label):
    time.sleep(.56)
    first = tick()
    tag = entity(WORN)
    inventory = entity("Inventory")
    mirror, = [v for v in inventory if v["Slot"] == 94]
    require(mirror == {**tag, "Slot": 94} and tag["id"] == BELT and tag["count"] == 1, "belt")
    player = s.state()["player"]
    require(not player["inventory_truncated"], "partial player view")
    screen = s.screen()
    slots = {v["menu_index"]: v for v in screen.get("slots", [])}
    if screen["open"]:
        require(s.screen_class().endswith(TABLE) and all(i in slots for i in range(74)), "workbench")
    seen = [[i, v["item"]["id"], v["item"]["count"]] for i, v in slots.items()
            if 0 <= i <= 73 and not v["item"]["empty"]]
    bag = [[v["slot"], v["id"], v["count"]] for v in player["inventory"] if not v["empty"]]
    off = player["offhand"]
    if not off["empty"]:
        bag.append([-106, off["id"], off["count"]])
    row = dict(label=label, menu=screen.get("container_id"), cells=seen, player=bag,
               drawer=slots[10]["active"] if slots else None,
               bag=[v for v in inventory if v["Slot"] != 94],
               worn=tag["components"]["minecraft:custom_data"], placed=table(),
               cursor=entity(CURSOR, True), live=test_cursor("*"), ground=drops(), ticks=[first, tick()])
    dest = OUT / (label + ".json")
    require(not dest.exists(), "fresh checkpoint")
    dest.write_text(json.dumps(row) + "\n")
    print(label, row["menu"], row["drawer"], [(v[0], v[2]) for v in seen if v[0] <= 11],
          "player", [(v[0], v[2]) for v in bag], "cursor", row["live"], flush=True)
    return row


def key_at(index, key):
    hover(*slot_at(s, index))
    raw(key)
    away()


def pointer(index):
    x, y = slot_at(s, index)
    hover(x, y)
    with quiet():
        s.press("pointer", x, y, 0)
    away()


def reopen(placed):
    leave()
    open_host(placed)


def overlay():
    left, top = origin(s)
    with quiet():
        click(s, left + 117, top + 81)
    time.sleep(.45)
    away()


def guide(prefix):
    hover(*slot_at(s, 1))
    time.sleep(.6)
    frame(prefix + "-guide")
    away()


def finish(placed):
    prefix = "p" if placed else "w"
    for i, slot in enumerate((10, 10, 1, 1), 19):
        key_at(slot, "9" if i % 2 else "f")
        row = sample(prefix + str(i))
        require(row["live"] == 3 and row["cursor"] == dict(id="minecraft:quartz", count=3), "cursor")
    frame(("placed" if placed else "worn") + "-cursor")
    pointer(37)
    require(sample(prefix + "23")["live"] == 0, "replace marker")
    for i in (24, 25, 26):
        key_at(10, "7" if placed else "8")
        sample(prefix + str(i))
    reopen(placed)
    sample(prefix + "27")
    leave()
    sample(prefix + "28")


def visit(placed):
    prefix, title = ("p", "placed") if placed else ("w", "worn")
    open_host(placed)
    guide(title)

    def take(i):
        return sample(f"{prefix}{i:02}")

    def swap(i, index, key):
        key_at(index, key)
        return take(i)

    take(1)
    for i, key in ((2, "9"), (5, "f")):
        swap(i, 10, key)
        if key == "f":
            frame(title + "-hand")
        reopen(placed)
        take(i + 1)
        swap(i + 2, 10, key)
    swap(8, 11, "9")
    swap(9, 11, "f")
    overlay()
    require(take(10)["drawer"] is False, "should be covered")
    hover(*slot_at(s, 10))
    time.sleep(.7)
    frame(title + "-cover")
    swap(11, 10, "9")
    swap(12, 10, "f")
    raw("escape")
    require(take(13)["drawer"] is True, "uncovered")
    for i, key in enumerate(("9", "9", "f", "f"), 14):
        swap(i, 1, key)
        if i == 16:
            frame(title + "-filled")
    pointer(37)
    require(take(18)["live"] == 3, "quartz")
    finish(placed)


if __name__ == "__main__":
    try:
        setup()
        visit(True)
        visit(False)
    finally:
        r.close()
