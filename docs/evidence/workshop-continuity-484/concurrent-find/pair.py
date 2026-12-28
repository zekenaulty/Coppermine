"""Focused Find on the existing f250s disposable pair and a second isolated Survival client."""
import json
import os
from pathlib import Path
import time

import mcbotty
import ui
from belt_reach import press, shown
from check import groups
from project_find_memory import close
from search import (OUT, WHO, T, CURSOR, TABLE, s, r, tick, cmd, data, inventory, quiet, require, find_box,
                    raw, type_key, chord, away, upper, click, cell, enter, leave, frame)

PEER = "QA_CopperPeer"
PC = Path(os.environ["PC"])
require(PC.name == "qa-client-c484b" and (PC / ".mcbotty-disposable").is_file(), "peer profile")
b = ui.Session(PC, OUT / "peer", PEER)


def peer_items():
    text = cmd(f"data get entity {PEER} Inventory")
    return data(text.split("has the following entity data: ")[-1])


def peer_cursor():
    text = cmd(f"execute if items entity {PEER} player.cursor *")
    recovered = cmd(f"data get entity {PEER} {CURSOR}")
    item = None if recovered.startswith("Found no elements") else data(recovered.split("entity data: ")[-1])
    require(text == ("Test failed" if not item else "Test passed, count: " + str(item["count"])), text)
    return item


def setup():
    players = cmd("list")
    require(players.startswith("There are 2 of ") and WHO in players and PEER in players, players)
    require("[484]" in cmd("seed") and not s.screen_class() and not b.screen_class(), "pair not ready")
    require(cmd("execute if entity @a[gamemode=survival]") == "Test passed, count: 2", "Survival")
    require(not peer_cursor(), "peer cursor")
    a = inventory()
    require(a["table"] == groups(True, 0) and a["held"] == groups(False, 0)
            and not a["loose"] and not a["live"], "expected prior stopped Find fixture")
    cmd(f"tp {PEER} 6.5 -60 5.5 180 29.2")
    cmd(f"clear {PEER}")
    result = cmd(f"item replace entity {PEER} hotbar.0 with " +
                 'minecraft:sand[minecraft:custom_name=\'"Red29"\'] 5')
    require("Replaced" in result, result)
    with quiet():
        b.act("empty", "key", "key.hotbar.2", "click")
    time.sleep(.85)


def peer_open():
    require(not b.screen_class() and b.state()["crosshair"].get("type") == "block", "peer aim")
    with quiet():
        b.act("open", "key", "key.use", "click")
        time.sleep(1.3)
        require(b.screen_class().endswith(TABLE), b.screen_class())
        require(press(b, "Next drawer page"), "peer second page")
    rest_peer()


def rest_peer():
    with quiet():
        b.act("away", "mouse", "move", "--x", 22, "--y", 112)
    time.sleep(.25)


def peer_cell(index):
    box = find_box(b)
    slot, = [v for v in b.screen()["slots"] if v["active"] and v["menu_index"] == index]
    with quiet():
        click(b, box["x"] - 7 + slot["x"] + 8, box["y"] - 2 + slot["y"] + 8)
    rest_peer()


def view(client):
    sc = client.screen()
    box = find_box(client)
    require(sc["class"].endswith(TABLE) and box, "expected two Project Tables")
    cells = [[v["menu_index"], v["x"], v["y"], v["item"]["id"], v["item"]["count"]]
             for v in sc["slots"] if v["active"] and 90 <= v["y"] <= 126 and 8 <= v["x"] <= 152]
    arrows = [v["active"] for v in shown(client) if mcbotty.label_of(v) in
              ("Previous drawer page", "Next drawer page")]
    return dict(menu=sc["container_id"], field=[box["visible"], box["focused"]],
                focus=(sc.get("focused_class") or "").split(".")[-1], cells=cells, arrows=arrows)


def sample(name, proof=False, peer_frame=False):
    path = OUT / (name + ".json")
    require(not path.exists(), "fresh reading only")
    time.sleep(.65)
    row = dict(name=name, a=view(s), b=view(b), **inventory(),
               other=peer_items(), otherCursor=peer_cursor(), end=tick())
    require(row["held"] == groups(False, 0), "held stock changed")
    # The unchanged held workshop is fully represented by its belt ID and comparison above.
    del row["held"]
    path.write_text(json.dumps(row) + "\n")
    print(name, [(v["menu"], v["field"], v["arrows"], len(v["cells"]),
                  [(i, n) for i, _, _, _, n in v["cells"] if i in (83, 108)]) for v in [row["a"], row["b"]]],
          len(row["table"]), row["live"], bool(row["otherCursor"]), flush=True)
    if proof:
        frame("a-" + name)
    if peer_frame:
        with quiet():
            b.frame("b-" + name, 2)
    return row


def run():
    require(not any(OUT.glob("[0-9][0-9]-*.json")), "fresh output required")
    setup()
    enter(True)
    peer_open()
    away()
    sample("01-open")
    upper()
    chord("control", "f")
    for key in "red":
        type_key(key)
    chord("control", "f")
    raw("right")
    chord("shift", "left")
    raw("enter")
    away()
    sample("02-focused", True, True)

    peer_cell(64)
    sample("03-peer-lift")
    peer_cell(83)
    sample("04-added", True, True)
    peer_cell(83)
    sample("05-removed")
    peer_cell(64)
    sample("06-empty", True, True)

    cell(83)
    t = sample("07-miss")
    require(not t["live"], "empty resulted in pickup")
    cell(108)
    sample("08-lift", True)

    cell(65)
    sample("09-park", True, True)
    leave()
    enter(True)
    away()
    sample("10-reopen", True)

    upper()
    chord("control", "f")
    for key in "red29":
        type_key(key)
    chord("control", "f")
    away()
    sample("11-none", True)
    peer_cell(64)
    peer_cell(83)
    sample("12-single", True, True)
    peer_cell(83)
    peer_cell(64)
    sample("13-none", True, True)

    cell(83)
    t = sample("14-miss")
    require(not t["live"], "empty single pickup")
    upper()
    chord("control", "f")
    raw("right")
    away()
    sample("15-caret", True)
    peer_cell(64)
    peer_cell(83)
    sample("16-again", True)
    cell(83)
    sample("17-real", True)

    cell(66)
    sample("18-bag", True, True)

    leave()
    with quiet():
        close(b)
    time.sleep(.6)
    enter(True)
    away()
    peer_open()
    sample("19-new", True, True)

    leave()
    with quiet():
        close(b)
    require(not inventory()["live"] and not peer_cursor(), "empty cursors before disconnect")

    with quiet():
        b.disconnect()
    time.sleep(1.5)
    require("1 of " in cmd("list") and WHO in cmd("list"), "A alone")
    with quiet():
        if b.screen_class().endswith("JoinMultiplayerScreen"):
            b.act("back", "raw-key", "key.keyboard.escape", "click")
            time.sleep(1)
        if b.screen_class().endswith("TitleScreen"):
            b.click("quit", "Quit Game")

    from search import reconnect
    with quiet():
        s.disconnect()
    time.sleep(1)
    reconnect()
    enter(True)
    away()
    single = dict(a=view(s), **inventory())
    require(single["held"] == groups(False, 0), "held changed")
    del single["held"]
    (OUT / "rejoin.json").write_text(json.dumps(single) + "\n")
    print(single["a"]["menu"], single["a"]["field"], single["a"]["arrows"], single["loose"])
    frame("rejoin-a")
    leave()


if __name__ == "__main__":
    try:
        run()
    finally:
        r.close()
