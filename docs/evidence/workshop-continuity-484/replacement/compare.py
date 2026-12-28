"""Two Survival clients at the placed table used in ../concurrent-find. Marked loopback QA only."""
import json
import os
import time
from pathlib import Path

from pair import (s, b, r, OUT, WHO, PEER, T, CURSOR, view, frame, quiet, peer_open, peer_cell, enter,
                  away, cell, leave, close, cmd, data, inventory, peer_items, peer_cursor, require,
                  tick, upper, chord, raw, type_key, find_box, click, groups)
from search import test_cursor, entity, drops, hover, button

RELAY = Path(os.environ["RELAY"])
OLD, NEW, BLUE = ("Red28", 1, 6), ("Red29", 2, 5), ("Blue29", 3, 4)


def stack(triple, exemplar=False):
    name, case, n = triple
    return dict(id="minecraft:sand", count=1 if exemplar else n,
                components={"minecraft:custom_name": json.dumps(name), "minecraft:custom_data": {"Case": case}})


def setup():
    players = cmd("list")
    require(players.startswith("There are 2 of ") and WHO in players and PEER in players, players)
    require("[484]" in cmd("seed") and not s.screen_class() and not b.screen_class(), "pair not ready")
    require(cmd("execute if entity @a[gamemode=survival]") == "Test passed, count: 2", "Survival")
    require(not test_cursor("*") and not entity(CURSOR, True) and not peer_cursor() and not drops(), "prior carry")
    prior = data(cmd(f"data get block {T} TableDrawerGroups").split("has the following block data: ")[-1])
    require(prior == groups(True, 14), "expected stopped concurrent-find table with 27 matches")
    require(not any(OUT.glob("*.json")), "fresh evidence folder")
    cmd(f"curios clear {WHO}")
    cmd(f"clear {WHO}")
    cmd(f"clear {PEER}")
    cmd(f"tp {PEER} 6.5 -60 5.5 180 29.2")
    belt = 'coppermine:work_belt[minecraft:custom_data={BeltFormat:1,BeltId:[I;484,13,250,1],BeltSocket:1b,BeltTable:{},Pages:2,Stock:[{Slot:0,Quantity:1,Type:{id:"minecraft:gold_ingot",count:1}}]}]'
    require("Replaced" in cmd(f"item replace entity {WHO} hotbar.0 with {belt}"), "control belt")
    for i, (name, case, n) in enumerate((NEW, BLUE)):
        spec = 'minecraft:sand[minecraft:custom_name=\'"' + name + '"\',minecraft:custom_data={Case:' + str(case) + '}]'
        require("Replaced" in cmd(f"item replace entity {PEER} hotbar.{i} with {spec} {n}"), "B stack")
    old = '{Slot:53,Quantity:6,Type:{id:"minecraft:sand",count:1,components:{"minecraft:custom_name":\'"Red28"\',"minecraft:custom_data":{Case:1}}}}'
    require("Modified block data" in cmd(f"data modify block {T} TableDrawerGroups append value {old}"), "final slot")
    with quiet():
        s.act("empty", "key", "key.hotbar.2", "click")
        b.act("empty", "key", "key.hotbar.3", "click")
    time.sleep(.85)


def open_pair():
    enter(True)
    peer_open()
    away()


def search_last():
    upper()
    chord("control", "f")
    for key in "red":
        type_key(key)
    raw("enter")
    away()
    time.sleep(.65)
    require(view(s)["cells"] == [[108, 8, 90, "minecraft:sand", 6]], "prior group")


def point():
    box = find_box(s)
    return box["x"] + 9, box["y"] + 96


def delay(seconds):
    p = RELAY / "delay"
    if seconds == 5:
        p.touch(exist_ok=False)
    elif seconds == 0:
        p.unlink(missing_ok=True)
    else:
        raise ValueError(seconds)
    for _ in range(120):
        if (RELAY / "current").exists() and (RELAY / "current").read_text() == str(seconds):
            return
        time.sleep(.025)
    raise TimeoutError("QA relay")


def log(label, shot=False, peer=False):
    start = time.monotonic_ns()
    row = dict(label=label, a=view(s), b=view(b), **inventory(), other=peer_items(), otherCursor=peer_cursor())
    require(row["held"] == [{"Slot":0,"Quantity":1,"Type":{"id":"minecraft:gold_ingot","count":1}}] and row["belt"] == [484, 13, 250, 1], "belt changed")
    if shot:
        frame("a-" + label)
    if peer:
        with quiet():
            b.frame("b-" + label, 2)
    row.update(end=tick(), ns=[start, time.monotonic_ns()], delay=5 if (RELAY / "delay").exists() else 0)
    with (OUT / (label + ".json")).open("x") as f:
        json.dump(row, f)
        f.write("\n")
    print(label, row["ticks"], row["end"], len(row["a"]["cells"]), row["a"]["cells"][-1:],
          row["table"][-1]["Slot"], row["table"][-1]["Quantity"], row["live"],
          (row["otherCursor"] or {}).get("count", 0), flush=True)
    return row

def try_move(label, mode, replacement=NEW):
    index = 64 if replacement == NEW else 65
    peer_cell(index)
    hover(*point())
    start = log(label + "-ready", True)
    require(start["otherCursor"] == stack(replacement) and not start["live"], "before exchange")
    events = []

    def action(name, fun, *args):
        begin = time.monotonic_ns()
        before = tick()
        fun(*args)
        events.append(dict(action=name, ticks=[before, tick()], ns=[begin, time.monotonic_ns()]))

    def take():
        require(view(s)["cells"] == [[108, 8, 90, "minecraft:sand", replacement[2] if mode == "settled" else 6]],
                "unexpected displayed stack")
        cell(108)

    if mode != "settled":
        action("delay", delay, 5)
    try:
        if mode == "inflight":
            action("A", take)
            waiting = log(label + "-waiting", True)
            require(not waiting["live"] and waiting["table"][-1]["Type"] == stack(OLD, True), "A too soon")
        action("B", peer_cell, 108)
        if mode == "settled":
            time.sleep(.9)
        mid = log(label + "-swapped", mode != "inflight", True)
        require(mid["table"][-1] == dict(Slot=53, Type=stack(replacement, True), Quantity=replacement[2])
                and mid["otherCursor"] == stack(OLD) and not mid["live"], "missing server order")
        if mode != "inflight":
            action("A", take)
        if mode == "stale":
            trial = log(label + "-pending", True)
            require(not trial["live"] and trial["table"] == mid["table"], "delay elapsed")
    finally:
        if mode != "settled":
            action("direct", delay, 0)
    with (OUT / (label + "-order.json")).open("x") as f:
        json.dump(dict(mode=mode, events=events), f)
        f.write("\n")
    time.sleep(6.3 if mode != "settled" else .65)
    row = log(label + "-paid", True)
    require(row["cursor"] == stack(replacement) and row["otherCursor"] == stack(OLD)
            and row["table"] == groups(True, 14), "check result before continuing")
    cell(65)
    peer_cell(66)
    parked = log(label + "-parked")
    require(not parked["live"] and not parked["otherCursor"], "still carrying")
    leave()
    with quiet():
        close(b)
    open_pair()
    row = log(label + "-reopen", True, True)
    require(row["loose"] == [dict(stack(replacement), Slot=1)] and not row["live"] and
            not row["otherCursor"] and row["table"] == groups(True, 14), "reopen")


def reset(label, replacement=NEW):
    button("×")
    button("Next drawer page")
    cell(65)
    cell(108)
    peer_cell(66)
    peer_cell(108)
    peer_cell(64 if replacement == NEW else 65)
    row = log(label + "-reset")
    require(not row["live"] and not row["otherCursor"] and not row["loose"], "restore by hand")
    search_last()

def blue_control():
    peer_cell(65)
    hover(*point())
    log("blue-ready", True)
    peer_cell(108)
    time.sleep(1.25)
    mid = log("blue-hidden", True, True)
    require(len(mid["a"]["cells"]) == 27 and not any(c[0] == 108 for c in mid["a"]["cells"]),
            "replacement not hidden")
    require(not mid["live"] and mid["otherCursor"] == stack(OLD) and
            mid["table"][-1] == dict(Slot=53, Type=stack(BLUE, True), Quantity=4), "swap")
    peer_cell(108)
    peer_cell(65)
    away()
    time.sleep(.75)
    log("blue-back")
    search_last()


def names():
    for client, index in ((s, 65), (b, 66)):
        box = find_box(client)
        slot, = [v for v in client.screen()["slots"] if v["active"] and v["menu_index"] == index]
        with quiet():
            client.act("name", "mouse", "move", "--x", box["x"] + 1 + slot["x"], "--y", box["y"] + 6 + slot["y"])
    time.sleep(.7)
    log("names", True, True)


def finish():
    import recovery_stop
    require(not inventory()["live"] and not peer_cursor(), "still carrying")
    leave()
    with quiet():
        close(b)
    require(not s.screen_class() and not b.screen_class(), "close menus")
    require(not inventory()["live"] and not peer_cursor(), "carry on close")
    for client in (b, s):
        with quiet():
            client.disconnect()
            client.wait_for("left", lambda st: not st.get("in_world"), 60)
        time.sleep(1.1)
        if client.screen_class().endswith("JoinMultiplayerScreen"):
            with quiet():
                client.act("back", "raw-key", "key.keyboard.escape", "click")
            time.sleep(1)
        require(client.screen_class().endswith("TitleScreen"), client.screen_class())
        with quiet():
            client.click("quit", "Quit Game")
    require(cmd("list").startswith("There are 0 of "), "expected empty server")
    print("Zero online. Both clients quit.")
    (RELAY / "stop").touch()
    require(recovery_stop.stop_and_verify(Path(os.environ["S"]), r), "expected clean stop")
    print("Saved, stopped, world lock released.")


if __name__ == "__main__":
    try:
        setup()
        open_pair()
        search_last()
        log("initial", True, True)
        for label, mode in (("settled", "settled"), ("stale", "stale"), ("flight", "inflight")):
            try_move(label, mode)
            reset(label)
        blue_control()
        try_move("outside", "stale", BLUE)
        names()
        finish()
    finally:
        r.close()
