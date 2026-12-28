"""Supplementary held-belt filter check, directly after moves.py on the same pair."""
import json
import time

from moves import (s, r, cmd, data, WHO, test_cursor, entity, CURSOR, drops, OUT, BELT, quiet,
                   require, WORN, table, key_at, pointer, tick, slot_at, hover, frame, away, leave)


def new_belt():
    require(not s.screen_class() and cmd("list").startswith("There are 1 of "), "solo")
    require(not test_cursor("*") and not entity(CURSOR, True) and not drops(), "not settled")
    require(cmd(f"execute if items entity {WHO} hotbar.0 *") == "Test failed", "first slot must be empty")
    require((OUT / "w28.json").is_file(), "finish both Workbenches first")
    belt = BELT + "[minecraft:custom_data={BeltFormat:1,BeltId:[I;484,11,250,2],Pages:1,Magnet:1,Pickup:0b,FilterMode:1}]"
    require("Replaced" in cmd(f"item replace entity {WHO} hotbar.0 with {belt}"), "held belt")
    time.sleep(.5)


def enter():
    require(not s.screen_class(), "close before opening")
    cmd(f"tp {WHO} 10.5 -60 -5.5 0 -60")
    with quiet():
        s.act("slot", "key", "key.hotbar.1", "click")
        time.sleep(.7)
        require(cmd(f"execute if items entity {WHO} weapon.mainhand {BELT}").startswith("Test passed")
                and s.state()["crosshair"].get("type") != "block", "aim")
        s.act("use", "key", "key.use", "click")
    time.sleep(1.25)
    require(s.screen_class().endswith("BeltScreen"), "held belt screen")


def settings():
    from belt_reach import press
    with quiet():
        require(press(s, "Belt", 62), "Belt task")
    time.sleep(.95)
    require(any(w.get("visible") and w.get("message") == "Allow list"
                for w in s.screen()["children"]), "collection filter")


def record(i):
    label = f"f{i:02}"
    time.sleep(.55)
    first = tick()
    worn = entity(WORN)
    # In the collection filter alone, SNBT prints the first slot's string key as a bare 0.
    inv = data(cmd(f"data get entity {WHO} Inventory").split("has the following entity data: ")[-1]
               .replace("Filter: {0:", 'Filter: {"0":'))
    mirror, = [v for v in inv if v["Slot"] == 94]
    require(mirror == {**worn, "Slot": 94}, "mirror")
    sc = s.screen()
    if i != 14:
        require(s.screen_class().endswith("BeltScreen") and sc["slots"][0]["active"], "filter open")
    cells = [[v["menu_index"], v["item"]["id"], v["item"]["count"]] for v in sc.get("slots", [])
             if v["active"] and not v["item"]["empty"]]
    p = s.state()["player"]
    require(not p["inventory_truncated"], "truncated")
    bag = [[v["slot"], v["id"], v["count"]] for v in p["inventory"] if not v["empty"]]
    bag.append([-106, p["offhand"]["id"], p["offhand"]["count"]])
    row = dict(label=label, menu=sc.get("container_id"), cells=cells, player=bag,
               bag=[v for v in inv if v["Slot"] != 94],
               worn=worn["components"]["minecraft:custom_data"], placed=table(),
               cursor=entity(CURSOR, True), live=test_cursor("*"), ground=drops(), ticks=[first, tick()])
    dest = OUT / (label + ".json")
    require(not dest.exists(), "fresh output")
    dest.write_text(json.dumps(row) + "\n")
    print(label, row["menu"], [(v[0], v[2]) for v in cells], "hand", bag[-1][-1], "cursor", row["live"],
          next(v for v in inv if v["Slot"] == 0)["components"]["minecraft:custom_data"].get("Filter"), flush=True)
    return row


def collect():
    record(1)
    pointer(62)
    require(record(2)["live"] == 5, "named logs")
    pointer(0)
    require(record(3)["live"] == 5, "sample consumed")
    pointer(62)
    require(record(4)["live"] == 0, "return")
    hover(*slot_at(s, 0))
    time.sleep(.7)
    frame("held-filter")
    away()


def check_keys():
    for i in (5, 8, 12):
        if i == 8:
            pointer(27)
            require(record(7)["live"] == 3, "quartz")
        if i == 12:
            pointer(27)
            require(record(10)["live"] == 0, "replace")
            leave()
            enter()
            settings()
            record(11)
        for j, key in enumerate(("9", "f"), i):
            key_at(0, key)
            require(record(j)["live"] == (3 if i == 8 else 0), "changed cursor")
    leave()
    record(14)


if __name__ == "__main__":
    try:
        new_belt()
        enter()
        settings()
        collect()
        check_keys()
    finally:
        r.close()
