"""Disposable McBotty test for #250. Start in Survival on the named pair, see README."""
import contextlib
import json
import os
from pathlib import Path
import re
import time

import rcon
import ui
from belt_reach import named, press
from passive import JointWatch
from industrial_line import put, read, require
from cases import B, CASES, clicked, expected, inventory, station, visible

WHO = "QA_Conductor"
C = Path(os.environ["C"])
S = Path(os.environ["S"])
OUT = Path(os.environ["OUT"])
TRACE = Path(os.environ["TRACE"])
RELAY = Path(os.environ["RELAY"])
assert (C.name, S.name) == ("qa-client-f250s", "qa-server-f250s")
assert all((d / ".mcbotty-disposable").is_file() for d in (C, S))
props = rcon.properties(S)
assert props["level-seed"] == "484" and props["server-ip"] == "127.0.0.1"
assert props["level-type"].replace(chr(92), "") == "minecraft:flat"
assert (C / "mods/refinerytrace.jar").is_file() and TRACE.is_file()
OUT.mkdir(exist_ok=True, parents=True)
s = ui.Session(C, OUT, WHO)
r = rcon.Rcon.for_server(S)


def cmd(op):
    return r.command("execute in minecraft:overworld run " + op).strip()


def data(tag):
    tag = re.sub(r'\[[BIL];', '[', tag)
    tag = re.sub(r'([{,]\s*)([A-Za-z_][A-Za-z_0-9]*):', r'\1"\2":', tag)
    tag = re.sub(r'(-?\d+)[sfFLbdB](?=[\]},]|$)', r'\1', tag)
    return json.loads(tag)


def pos(x):
    return f"{x} -60 128"


def tick():
    return int(cmd('time query gametime').split()[-1])


def bag():
    return inventory(data(cmd(f"data get entity {WHO} Inventory").split("entity data: ")[-1]))


def empty_cursor():
    require(cmd(f"execute if items entity {WHO} player.cursor *") == "Test failed", "carried item")
    require(cmd(f'execute if data entity {WHO} "neoforge:attachments"."coppermine:workshop_cursor"')
            == "Test failed", "saved cursor")


def ledger(x):
    t = tick()
    a, b = [station(data(read(cmd, pos(i), "CopperlineRefiner"))) for i in (x, x+1)]
    stock = bag()
    empty_cursor()
    require(cmd(f"execute positioned {pos(x)} if entity @e[type=item,distance=..12]") == "Test failed", "drops")
    return dict(ticks=[t, tick()], a=a, b=b, bag=stock, cursor=None, drops=0)


def place(x, cells):
    tags = ["NoCobble:1b", "NoDeepslate:1b"]
    for slot, (item, count) in cells.items():
        i = int(slot)
        bank, j = ("TrayIn", i-75) if i >= 75 else ("Meshes", i)
        tags.append(f'{bank}:{{Items:[{{Slot:{j},id:"{item}",count:{count}}}]}}')
    put(cmd, f"{x} -60 127", "minecraft:redstone_block")
    put(cmd, pos(x), 'coppermine:advanced_refinery[facing=south]{CopperlineRefiner:{' + ",".join(tags) + "}}")


def fixture(x, view, move):
    require(not s.screen_class() and s.status()["in_world"], "unexpected menu")
    require("[484]" in cmd("seed") and cmd("list").startswith("There are 1 of "), "solo seed 484")
    require("Test passed" in cmd(f"execute if entity @a[name={WHO},gamemode=survival]"), "Survival")
    empty_cursor()
    require(not bag(), "unexpected prior stock")
    for op in ("gamerule doMobSpawning false", "difficulty peaceful", "weather clear",
               "gamerule doDaylightCycle false", "time set noon",
               f"tp {WHO} {x}.5 -60 131.5 180 21"):
        cmd(op)
    time.sleep(.65)
    for i in range(x-1, x+2):
        require(cmd(f"execute if block {i} -61 128 grass_block") == "Test passed", "fresh flat ground")
    a, supplied = expected(view, move, False)
    put(cmd, pos(x-1), "minecraft:chest[facing=south]")
    place(x, a)
    place(x+1, B)
    if supplied:
        item, count = supplied["36"]
        require("Replaced" in cmd(f"item replace entity {WHO} hotbar.2 with {item} {count}"), "prepare bag")
    require(cmd(f"execute if items entity {WHO} weapon.mainhand *") == "Test failed", "main hand")
    time.sleep(.6)


def send(route, **kwargs):
    status, answer = s.bridge.call("POST", "/control/" + route, kwargs)
    require(status == 200 and answer.get("ok"), (route, status, answer))
    return answer


def key(name, action="click"):
    send("key", mapping="key." + name, action=action, exact=False)


def raw(name, action="click"):
    send("raw-key", key="key.keyboard." + name, action=action)


def mouse(pt):
    answer = send("mouse", x=pt[0], y=pt[1], action="click", button=0)
    require(all(answer.get(k) for k in ("pressed", "released", "handled")), "mouse")


def look(x, offset):
    yaw = {0: 180, -1: 161.565, 1: -161.565}[offset]
    send("look", yaw=yaw, pitch=21, relative=False)
    for _ in range(50):
        hit = s.state().get("crosshair", {})
        if (hit.get("x"), hit.get("y"), hit.get("z")) == (x+offset, -60, 128):
            require(hit["id"] == ("minecraft:chest" if offset == -1 else "coppermine:advanced_refinery"), hit)
            return
        time.sleep(.08)
    raise ValueError(("aim", offset, hit))


def select(view):
    for _ in range(50):
        screen = s.screen_class()
        if screen.endswith(("PlantScreen", "ProjectTableScreen")):
            break
        time.sleep(.10)
    else:
        raise ValueError(("open", screen))
    time.sleep(.36)
    active = {v["menu_index"] for v in s.screen()["slots"] if v.get("active")}
    if not screen.endswith("PlantScreen") or (1 if view == "Refine" else 75) not in active:
        with (OUT / "ui.log").open("a") as f, contextlib.redirect_stdout(f):
            require(press(s, view, 62), ("select", view))
        time.sleep(.4)
    require(s.screen_class().endswith("PlantScreen"), "expected refinery")
    send("mouse", x=15, y=85, action="move", button=0)
    time.sleep(.18)
    return screen.rsplit(".", 1)[-1]


def open_a(x, view):
    look(x, 0)
    key("use")
    select(view)


def leave():
    raw("escape")
    time.sleep(.5)
    require(not s.screen_class(), "still open")


def capture(x, view, move, step, second=False):
    snap = s.screen()
    cells = {str(v["menu_index"]): [v["item"]["id"], v["item"]["count"]]
             for v in snap["slots"] if v.get("active") and not v["item"]["empty"]}
    a, stock = expected(view, move, step != "start")
    live = ledger(x)
    require((live["a"], live["b"], live["bag"]) == (a, B, stock), (step, live, a, stock))
    require(cells == {**visible(view, B if second else a), **stock}, (step, "client", cells))
    return dict(step=step, menu=snap["container_id"], client=cells, **live)


def point(index):
    tab = named(s, "Inventory", 56)
    cell, = [v for v in s.screen()["slots"] if v.get("active") and v["menu_index"] == index]
    return tab["x"]-11+cell["x"]+8, tab["y"]-129+cell["y"]+8


def hold(delay):
    require(delay in (0, 100), "delay")
    (RELAY / "request").write_text(str(delay))
    time.sleep(.55)
    require((RELAY / "current").read_text() == str(delay), "relay hold")


def observed(start):
    with TRACE.open("rb") as f:
        f.seek(start)
        lines = f.read().decode(errors="replace").splitlines()
    require(not any("observer row limit" in x for x in lines), "row limit")
    return sorted([x.split("EXIT_OBS ")[-1] for x in lines if "EXIT_OBS " in x],
                  key=lambda row: int(row.split()[0]))


def exit_click(slot):
    pt = point(slot)
    raw("left.shift", "down")
    try:
        begin = time.monotonic_ns()
        mouse(pt)
        raw("escape")
        key("sneak", "down")
        try:
            key("use")
            time.sleep(.055)
        finally:
            key("sneak", "up")
    finally:
        raw("left.shift", "up")
    return begin


def store(x, stock):
    if not stock:
        return []
    look(x, -1)
    key("use")
    time.sleep(1.05)
    snap = s.screen()
    require(s.screen_class().endswith("ContainerScreen"), s.screen_class())
    cell, = [v for v in snap["slots"] if not v["item"]["empty"]]
    # Vanilla single chest, 176 x 168 GUI units.
    win = s.status()["window"]
    p = ((win["gui_width"] - 176)//2 + cell["x"] + 8,
         (win["gui_height"] - 168)//2 + cell["y"] + 8)
    raw("left.shift", "down")
    try:
        mouse(p)
    finally:
        raw("left.shift", "up")
    time.sleep(.75)
    leave()
    empty_cursor()
    receipt = data(read(cmd, pos(x-1), "Items"))
    require(not bag() and len(receipt) == 1, "receipt")
    item, = receipt
    require([item["id"], item["count"]] == next(iter(stock.values())), receipt)
    return [[item["id"], item["count"]]]


@contextlib.contextmanager
def watch(run):
    if run["index"] < 24:
        yield
        return
    # One X image for the whole group. Slot 35 stays empty in the menu.
    x, y = point(36)
    xy = [(x+dx, y+dy) for dx, dy in [(-18, 0), (-12, -168), (32, -168),
                                         (0, 0), (108, 0), (-26, -176)]]
    with JointWatch(s.status()["window"], xy, OUT / "pixels") as camera:
        yield
    zero = run["issuedNs"]
    run["reads"] = len(camera.samples)
    run["pixels"] = [[round((a-zero)/1e6, 2), round((b-zero)/1e6, 2), *pair]
                     for a, b, marker, *pair in camera.samples if marker == "e5e9199c5371"]


def trial(i, already_open=False, mark=None):
    path = OUT / f"trial-{i:02}.json"
    require(not path.exists(), "do not replay a completed input")
    x = 18 + i * 4
    view, move, second, delay = CASES[i]
    hold(delay)
    if not already_open:
        fixture(x, view, move)
        mark = TRACE.stat().st_size
        open_a(x, view)
    require(mark is not None, "log start")
    run = dict(index=i, x=x, view=view, move=move, second=second, oneWayMs=delay,
               states=[capture(x, view, move, "start")])

    def save():
        run["observer"] = observed(mark)
        path.write_text(json.dumps(run) + "\n")

    # Pre-aim while the menu is open, so no look RPC intervenes between Escape and use.
    look(x, int(second))
    save()
    with watch(run):
        run["issuedNs"] = exit_click(clicked(view, move))
        time.sleep(.55)
        run["after"] = ledger(x)
        save()
        run["opened"] = select(view)
        run["states"].append(capture(x, view, move, "next", second))
    save()
    leave()
    open_a(x, view)
    run["states"].append(capture(x, view, move, "reopened"))
    leave()
    run["closed"] = ledger(x)
    save()
    run["receipt"] = store(x, run["closed"]["bag"])
    run["end"] = ledger(x)
    save()
    print("checked", i, view, move, "B" if second else "A", delay, run["opened"], flush=True)


if __name__ == "__main__":
    try:
        for index in range(len(CASES)):
            trial(index)
    finally:
        r.close()
