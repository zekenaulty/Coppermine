"""Informed #484 key remap via the Controls UI on the marked f250s QA pair."""
import json
import time

from belt_reach import inventory_key, slot_at
from search import (s, r, C, WHO, OUT, TABLE, CURSOR, BELT, test_cursor, drops, entity, cmd,
                    data, tick, quiet, require, click, leave, raw, chord, away, hover, frame)
from replay import WORN

GRID = "key.coppermine.grid_fill"
STORE = "key.coppermine.belt_store"
ROCK = "minecraft:granite"
PLACE = "10 -60 3"


def live_keys():
    snapshot = s.bridge.call("GET", "/control/keymaps")[1]
    require(not snapshot["truncated"], "need complete key list")
    return {v["name"]: v["bound_key"] for v in snapshot["keymaps"]}


def saved_keys():
    lines = (C / "options.txt").read_text().splitlines()
    return dict(line[4:].split(":", 1) for line in lines if line.startswith("key_"))


def keys(label):
    live, saved = live_keys(), saved_keys()
    base = OUT / "first-live.json"
    if label == "initial":
        require(not base.exists(), "fresh output only")
        base.write_text(json.dumps(live, sort_keys=True) + "\n")
    old = json.loads(base.read_text())
    require(live.keys() == old.keys(), "changed key set")
    which = (GRID, STORE)
    row = dict(label=label, total=len(live), live=[live[k] for k in which],
               saved=[saved.get(k) for k in which],
               changed=sorted(k for k in live if old[k] != live[k]),
               overlaps={k: sorted(v for v in live if v != k and live[v] == live[k]) for k in which})
    print(row)
    path = OUT / ("keys-" + label + ".json")
    require(not path.exists(), "new keys record only")
    path.write_text(json.dumps(row) + "\n")


def pause():
    raw("escape")
    time.sleep(.65)


def widget(prefix):
    with quiet():
        s.click("settings", prefix)
    time.sleep(.25)


def point(x, y):
    with quiet():
        click(s, x, y)


def text(value):
    with quiet():
        s.act("filter", "text", value)
    time.sleep(.5)

def open_controls():
    pause()
    widget("Options")
    widget("Controls")
    require(s.screen_class().endswith("ControlsScreen"), "Controls")
    point(292, 47)
    require(s.screen_class().endswith("NewKeyBindsScreen"), "Controlling at 1280x800 scale 3")
    point(125, 30)
    text("crafting grid")
    away()


def storage_row():
    point(125, 30)
    chord("control", "a")
    text("belt storage")
    away()


def done():
    for _ in range(3):
        widget("Done")
    widget("Back to Game")
    require(not s.screen_class(), "leave pause menu")


def remap():
    keys("initial")
    require(not any(k in ("key.keyboard.insert", "key.keyboard.home") for k in live_keys().values()),
            "choose an isolated profile with both keys free")
    open_controls()
    frame("grid-default")
    point(289, 60)
    raw("insert")
    away()
    frame("grid-set")
    keys("grid-set")
    storage_row()
    frame("store-default")
    point(289, 60)
    raw("home")
    away()
    frame("store-set")
    keys("both-set")
    done()


def setup():
    require(not s.screen_class() and s.status()["in_world"], "start without a menu")
    require(cmd("list").startswith("There are 1 of ") and "[484]" in cmd("seed"), "solo QA")
    require(cmd(f"execute if entity @a[name={WHO},gamemode=survival]") == "Test passed, count: 1", "Survival")
    require(not test_cursor("*") and not entity(CURSOR, True) and not drops(), "cursor or ground")
    require(cmd(f"execute if block {PLACE} air").startswith("Test passed"), "need air")
    cmd(f"tp {WHO} 10.5 -60 1.5 0 29.2")
    time.sleep(.6)
    cmd(f"curios clear {WHO}")
    cmd(f"clear {WHO}")
    cmd(f"setblock {PLACE} coppermine:project_table")
    belt = BELT + "[minecraft:custom_data={BeltFormat:1,BeltId:[I;484,10,250,1],BeltSocket:1b,BeltTable:{},Pages:1}]"
    require("Replaced slot" in cmd(f"curios replace belt 0 {WHO} with {belt}"), "worn table")
    require("Replaced" in cmd(f"item replace entity {WHO} inventory.0 with {ROCK} 8"), "granite")
    time.sleep(.5)


def start(placed):
    require(not s.screen_class(), "menu already open")
    with quiet():
        if placed:
            if abs(entity("Rotation")[1] - 29.2) > 1 or abs(entity("Rotation")[0]) > 1:
                require(entity("Pos") == [10.5, -60.0, 1.5], "position changed")
                cmd(f"tp {WHO} 10.5 -60 1.5 0 29.2")
                time.sleep(.6)
            s.act("placed", "key", "key.use", "click")
            time.sleep(1.25)
        else:
            inventory_key(s)
    require(s.screen_class().endswith(TABLE), s.screen_class())


def finger(index, keys=(), right=False, picture=None):
    x, y = slot_at(s, index)
    hover(x, y)
    try:
        for k in keys:
            raw(k, "down")
        time.sleep(.18)
        if picture:
            time.sleep(.48)
            frame(picture)
        else:
            with quiet():
                s.press("slot", x, y, int(right))
    finally:
        for k in reversed(keys):
            raw(k, "up")
    away()


def table():
    result = cmd(f"data get block {PLACE}")
    tag = data(result.split("has the following block data: ")[-1])
    return dict(grid=tag.get("Items", []), stock=tag.get("TableDrawerGroups", []))


def checkpoint(label):
    time.sleep(.5)
    first = tick()
    worn = entity(WORN)
    tag = worn["components"]["minecraft:custom_data"]
    inv = entity("Inventory")
    mirror, = [v for v in inv if v["Slot"] == 94]
    require(mirror == {**worn, "Slot": 94}, "different worn mirror")
    cur = entity(CURSOR, True)
    actual = test_cursor("*")
    require(not drops(), "nearby drops")
    sc = s.screen()
    cells = [[v["menu_index"], v["item"]["id"], v["item"]["count"]] for v in sc.get("slots", [])
             if v["active"] and not v["item"]["empty"] and v["menu_index"] in range(1, 73)]
    row = dict(label=label, menu=sc.get("container_id"), cells=cells, worn=tag, placed=table(),
               bag=[v for v in inv if v["Slot"] != 94], cursor=cur, live=actual, ticks=[first, tick()])
    path = OUT / ("step-" + label + ".json")
    require(not path.exists(), "new data only")
    path.write_text(json.dumps(row) + "\n")
    print(label, row["menu"], cells, "cursor", actual, "bag", [(i["Slot"], i["count"]) for i in row["bag"]],
          "worn", tag["BeltTable"].get("Items", []), [g["Quantity"] for g in tag.get("Stock", [])],
          "table", row["placed"]["grid"], [g["Quantity"] for g in row["placed"]["stock"]], flush=True)
    return row


def trial(phase, placed, reset=False):
    mark = phase + ("-placed" if placed else "-worn")
    grid, old_grid = ("left.alt", "insert") if reset else ("insert", "left.alt")
    store, old_store = ("left.control", "home") if reset else ("home", "left.control")
    shift = "left.shift"

    def sample(n):
        return checkpoint(f"{mark}-{n:02}")

    start(placed)
    before = sample(1)
    source, = [i for i, key, n in before["cells"] if key == ROCK and n == 8]
    finger(source, [shift], picture=mark + "-in")
    finger(source, [old_grid])
    require(sample(2)["live"] == 8, "old grid chord")
    finger(source)
    sample(3)
    finger(source, [grid])
    sample(4)
    finger(1, [shift], picture=mark + "-out")
    finger(1, [old_store, shift])
    sample(5)
    finger(72, [grid], right=True)
    sample(6)
    finger(1, [store, shift])
    sample(7)
    finger(72, [grid])
    sample(8)
    finger(1, [store, shift])
    sample(9)
    finger(10, [shift])
    sample(10)
    leave()
    sample(11)


def reset_rows():
    open_controls()
    frame("grid-restart")
    point(357, 60)
    away()
    frame("grid-reset")
    keys("grid-reset")
    storage_row()
    frame("store-restart")
    point(357, 60)
    away()
    frame("store-reset")
    keys("both-reset")
    done()


def phase(mark):
    require(mark in ("a", "b", "c"), "expect remap, restart or reset")
    if mark == "a":
        remap()
        setup()
    elif mark == "b":
        keys("restarted")
    else:
        reset_rows()
    expect = ("key.keyboard.left.alt", "key.keyboard.left.control") if mark == "c" else (
        "key.keyboard.insert", "key.keyboard.home")
    current = live_keys()
    require((current[GRID], current[STORE]) == expect, "unexpected binding pair")
    trial(mark, False, mark == "c")
    trial(mark, True, mark == "c")
    if mark == "c":
        keys("after-done")


if __name__ == "__main__":
    import sys
    try:
        phase(sys.argv[1])
    finally:
        r.close()
