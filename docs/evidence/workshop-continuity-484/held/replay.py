"""Informed #484 replay. Isolated McBotty pair, one Survival player, no simulated menu events."""
import ast
from collections import Counter
import contextlib
import json
import os
from pathlib import Path
import re
import time

import rcon
import ui
from belt_reach import click, named, press, slot_at
from industrial_line import require
from project_find_memory import close

WHO = "QA_Conductor"
SAND = "minecraft:sand"
BELT = "coppermine:work_belt"
WORN = '"neoforge:attachments"."curios:inventory".Curios[].StacksHandler.Stacks.Items[{id:"coppermine:work_belt"}]'
CURSOR = '"neoforge:attachments"."coppermine:workshop_cursor"'
C, S, OUT = (Path(os.environ[k]) for k in ("C", "S", "OUT"))
require(C.name == "qa-client-f250s" and S.name == "qa-server-f250s", "wrong pair")
require(all((p / ".mcbotty-disposable").is_file() for p in (C, S)), "marked pair only")
require(not (C / "mods/refinerytrace.jar").exists(), "remove observer from launch")
props = rcon.properties(S)
require(props["server-ip"] == "127.0.0.1" and props["level-seed"] == "484", "private seed 484")
require(props["level-type"].replace(chr(92), "") == "minecraft:flat", "flat world")
ADDRESS = "127.0.0.1:" + props["server-port"]
OUT.mkdir(parents=True, exist_ok=True)
s = ui.Session(C, OUT, WHO)
r = rcon.Rcon.for_server(S)


def cmd(op):
    return r.command("execute in minecraft:overworld run " + op).strip()


def data(text):
    # Only the two known names and the plain QA fixture. Unknown data stops the run.
    text = re.sub(r"'(?:\\.|[^'\\])*'", lambda m: json.dumps(ast.literal_eval(m[0])), text)
    text = re.sub(r'\[[BIL];', '[', text)
    text = re.sub(r'([{,]\s*)([A-Za-z_][A-Za-z_0-9]*):', r'\1"\2":', text)
    text = re.sub(r'(-?\d+)[sfFLbdB](?=[\]},]|$)', r'\1', text)
    return json.loads(text)


def entity(path, optional=False):
    raw = cmd(f"data get entity {WHO} {path}")
    if optional and raw.startswith("Found no elements"):
        return None
    return data(raw.split("has the following entity data: ")[-1])


def tick():
    return int(cmd("time query gametime").split()[-1])


def group(slot, n, name):
    case = 1 if name == "Alpha" else 2
    return ('{Slot:' + str(slot) + ',Quantity:' + str(n) +
            ',Type:{id:"minecraft:sand",count:1,components:{"minecraft:custom_data":{Case:' +
            str(case) + '},"minecraft:custom_name":\'"' + name + '"\'}}}')


def belt(index, n, held):
    if held:
        parts = 'Pages:1,BeltSocket:1b,BeltTable:{},Stock:[' + group(0, 23, "Alpha") + ',' + group(1, 3, "Beta") + ']'
    else:
        parts = 'Pages:5,Stock:[' + group(134, n, "Alpha") + ',' + group(133, 7, "Beta") + ']'
    ident = f"[I;484,{index},250,{1 if held else 2}]"
    return 'coppermine:work_belt[minecraft:custom_data={BeltFormat:1,BeltId:' + ident + ',' + parts + '}]'


def test_cursor(item):
    text = cmd(f"execute if items entity {WHO} player.cursor {item}")
    if text == "Test failed":
        return 0
    require(text.startswith("Test passed, count: "), text)
    return int(text.split()[-1])


def drops():
    raw = cmd("execute positioned 0 -60 0 as @e[type=item,distance=..14] run data get entity @s Item")
    if not raw:
        return []
    require(raw.count("has the following entity data: ") == 1, ("unexpected ground stock", raw))
    return [data(raw.split("has the following entity data: ")[-1])]


@contextlib.contextmanager
def quiet():
    with (OUT / "bridge.log").open("a") as log, contextlib.redirect_stdout(log):
        yield


def fixture(index, n):
    require(not s.screen_class() and s.status()["in_world"], "start without a menu")
    require(cmd("list").startswith("There are 1 of ") and "[484]" in cmd("seed"), "solo QA")
    require(cmd(f"execute if entity @a[name={WHO},gamemode=survival]") == "Test passed, count: 1", "Survival")
    require(not test_cursor("*") and not entity(CURSOR, True), "prior cursor")
    cmd(f"tp {WHO} 0.5 -60 0.5 0 -55")
    time.sleep(.8)
    require(not drops(), "unexpected ground stock")
    cmd(f"curios clear {WHO}")
    cmd(f"clear {WHO}")
    require("Replaced slot" in cmd(f"curios replace belt 0 {WHO} with {belt(index,n,False)}"), "equip")
    require("Replaced" in cmd(f"item replace entity {WHO} hotbar.0 with {belt(index,n,True)}"), "hold")
    with quiet():
        s.act("hold", "key", "key.hotbar.1", "click")
    time.sleep(.65)


def open_held():
    require(not s.screen_class(), "already in a menu")
    require(entity("SelectedItem")["id"] == BELT and s.state()["crosshair"].get("type") != "block", "aim")
    with quiet():
        s.act("held", "key", "key.use", "click")
    time.sleep(1.15)
    require(s.screen_class().endswith("ProjectTableScreen"), s.screen_class())


def tap(slot):
    with quiet():
        click(s, *slot_at(s, slot))
    time.sleep(.28)


def button(title, width=None):
    with quiet():
        require(press(s, title, width), title)


def leave():
    with quiet():
        close(s)
    time.sleep(.4)


def active():
    return [[v["menu_index"], v["item"]["id"], v["item"]["count"]]
            for v in s.screen().get("slots", []) if v["active"] and not v["item"]["empty"]]


def exact(item):
    require(item["id"] == SAND, ("unexpected item", item))
    comp = item["components"]
    case = comp["minecraft:custom_data"]["Case"]
    label = {1: "Alpha", 2: "Beta"}[case]
    require(comp == {"minecraft:custom_data": {"Case": case},
                     "minecraft:custom_name": json.dumps(label)}, comp)
    return label


def counts(stack, index, held):
    require(stack["id"] == BELT and stack["count"] == 1, "missing belt")
    state = stack["components"]["minecraft:custom_data"]
    require(state["BeltId"] == [484, index, 250, 1 if held else 2], "belt identity")
    require(state["Pages"] == (1 if held else 5), "belt pages")
    require(("BeltTable" in state) == held, "table")
    if held:
        table = state["BeltTable"]
        require(not table.get("Items") and not table.get("TableDrawerGroups"), "extra table stock")
    result = Counter()
    for g in state["Stock"]:
        item = g["Type"]
        label = exact(item)
        require(item["count"] == 1 and g["Quantity"] > 0, "stock key")
        result[label] += g["Quantity"]
    return result


def snapshot(index, n, step):
    t = tick()
    items = entity("Inventory")
    held, = [i for i in items if i["Slot"] == 0]
    mirror, = [i for i in items if i["Slot"] == 94]
    worn = entity(WORN)
    require(mirror == {**worn, "Slot":94}, "inventory mirror differs")
    loose = [i for i in items if i["Slot"] not in (0,94)]
    pending = entity(CURSOR, True)
    live = test_cursor("*")
    marked = [test_cursor("minecraft:sand[minecraft:custom_data={Case:" + str(k) + "}]") for k in (1,2)]
    require(live == sum(marked) == (pending["count"] if pending else 0), ("cursor", live, marked, pending))
    if pending:
        require(exact(pending) == "Alpha" and marked[0] == live, "cursor identity")
    ground = drops()
    h, w = counts(held, index, True), counts(worn, index, False)
    total = h + w
    for item in loose + ground:
        total[exact(item)] += item["count"]
    total["Alpha"] += live
    require(total == Counter(Alpha=n+23, Beta=10), (step, total))
    end = tick()
    screen = s.screen()
    tag = lambda stack: stack["components"]["minecraft:custom_data"]
    return dict(step=step, ticks=[t,end], menu=screen.get("container_id"), active=active(),
                held=tag(held), worn=tag(worn), mirror=tag(mirror), loose=loose, ground=ground,
                cursor=live, componentCounts=marked, recovery=pending,
                split=[h["Alpha"],w["Alpha"],live,sum(a["count"] for a in loose),
                       sum(a["count"] for a in ground)], totals=total)


def reconnect():
    with quiet():
        s.wait_for("left", lambda st: not st.get("in_world"), 60)
        require("0 of " in cmd("list"), "expected empty server")
        s.join_server(ADDRESS, timeout=180)
    time.sleep(1.4)
    require(not s.screen_class(), "unexpected screen on join")


def page_five():
    button("Belt", 30)
    for _ in range(4):
        if named(s, "›", 12)["active"]:
            button("›", 12)
    require(not named(s, "›", 12)["active"] and named(s,"‹",12)["active"], "page 5")


def frame(label):
    with quiet():
        s.act("away", "mouse", "move", "--x", 27, "--y", 202)
        s.frame(label, 2)


CASES = [
    (254, "held", "escape"),
    (220, "worn", "escape"), (256, "worn", "escape"), (254, "worn", "escape"),
    (220, "worn", "disconnect"), (256, "worn", "disconnect"), (254, "worn", "disconnect")
]


def save(run, step):
    row = snapshot(run["index"], run["n"], step)
    run["rows"].append(row)
    (OUT / f'case-{run["index"]}.json').write_text(json.dumps(run) + "\n")
    print(run["index"], step, row["split"], row["menu"], flush=True)
    return row


def trial(index, ready=False):
    n, target, how = CASES[index-1]
    require(not (OUT/f"case-{index}.json").exists(), "fresh case")
    if not ready:
        fixture(index,n)
        open_held()
    run = dict(index=index, n=n, target=target, how=how, rows=[])
    initial = save(run, "open")
    require(initial["split"] == [23,n,0,0,0], "initial stock")
    tap(64)
    require(save(run, "locked")["split"] == [23,n,0,0,0], "host moved")
    if target == "worn":
        page_five()
        save(run, "both")
    tap(10)
    require(save(run, "lift")["split"] == [0,n,23,0,0], "wrong pickup")
    if index == 4:
        frame("lift")
    button("+ Belt")
    moved = 0 if target == "held" else min(23,256-n)
    rest = 0 if target == "held" else 23-moved
    result = [23 if target == "held" else 0, n+moved, rest, 0, 0]
    require(save(run, "offered")["split"] == result, "wrong deposit")
    if rest:
        button("+ Belt")
        require(save(run, "retry")["split"] == result, "second attempt")
        if index in (3,4):
            frame("partial" if index == 4 else "refused")
        # Leave the worn target visible on disconnect. On Escape test a tab reversal mid-carry.
        if how == "escape":
            button("Inventory", 56)
            require(save(run, "reverse")["split"] == result, "tab reversal")
            tap(64)
            require(save(run, "guard")["split"] == result, "locked host")
    finish(run)


def finish(run):
    index, n, target, how = (run[k] for k in ("index","n","target","how"))
    if how == "escape":
        leave()
    else:
        require(cmd("list").startswith("There are 1 of "), "expected sole QA player")
        cmd(f"kick {WHO} QA interrupted carry")
        with quiet():
            s.wait_for("left", lambda st: not st.get("in_world"), 60)
        require("0 of " in cmd("list"), "not disconnected")
        run["offlineDrops"] = drops()
        reconnect()
    row = save(run, "return")
    if row["ground"]:
        require(len(row["ground"]) == 1, "ambiguous drop")
        time.sleep(2)
        cmd(f"execute positioned 0 -60 0 at @e[type=item,distance=..14,limit=1] run tp {WHO} ~ ~ ~")
        time.sleep(1.1)
        row = save(run, "collected")
        require(not row["ground"], "unrecovered drop")
    open_held()
    page_five()
    save(run, "reopen")
    if index in (4,7):
        frame("restored" if index == 4 else "rejoined")
    leave()
    save(run, "closed")
    if how == "disconnect":
        with quiet():
            s.disconnect()
        time.sleep(1)
        reconnect()
        save(run, "second-login")


if __name__ == "__main__":
    try:
        for i in range(1,len(CASES)+1):
            trial(i)
    finally:
        r.close()
