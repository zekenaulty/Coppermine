"""#775 comparison from the original #484 replacement trial's stopped, marked pair."""
from compare import (os, Path, time, json, s, b, r, T, WHO, PEER, OUT, require, view, inventory, peer_items, peer_cursor,
                     open_pair, search_last, log, cmd, groups, stack, OLD, BLUE, hover, point, delay, tick,
                     find_box, quiet, click, cell, peer_cell, leave, close, button, upper, raw, chord, type_key, finish)
from pair import rest_peer
import recovery_save
import world_files

S = Path(os.environ["S"])
Z = Path(os.environ["Z"])
FLAG = S / ".pickup775-veto"
CASE = ("Red28", 4, 6)
NAME = ("Red29", 1, 6)
THREE = ("Red28", 1, 3)
BAG = (CASE, BLUE, NAME)
REPLACEMENT = {"baseline": CASE, "case": CASE, "name": NAME, "outside": BLUE}
TRIALS = ("baseline", "ordinary", "count", "case", "name", "outside")


def traces():
    return [line.split("PICKUP775 ")[1] for line in (Z / "server.log").read_text(errors="replace").splitlines()
            if "PICKUP775 " in line]


def setup():
    roster = cmd("list")
    require(roster.startswith("There are 2 of ") and WHO in roster and PEER in roster, roster)
    require("[484]" in cmd("seed") and not s.screen_class() and not b.screen_class(), "pair not ready")
    require(cmd("execute if entity @a[gamemode=survival]") == "Test passed, count: 2", "Survival")
    a = inventory()
    require(a["table"] == groups(True, 14) and not a["live"] and not peer_cursor(), "expected previous table")
    require(a["loose"] == [dict(stack(BLUE), Slot=1)] and a["belt"] == [484,13,250,1], "previous outcome")
    require(traces() == ["ready"] and not FLAG.exists() and not list(OUT.glob("*.json")), "fresh run")
    require("Replaced" in cmd(f"item replace entity {WHO} hotbar.1 with minecraft:air"), "A empty")
    cmd(f"clear {PEER}")
    cmd(f"tp {PEER} 6.5 -60 5.5 180 29.2")
    for i, (name, case, n) in enumerate(BAG):
        spec = 'minecraft:sand[minecraft:custom_name=\'"' + name + '"\',minecraft:custom_data={Case:' + str(case) + '}]'
        require("Replaced" in cmd(f"item replace entity {PEER} hotbar.{i} with {spec} {n}"), "B stack")
    old = '{Slot:53,Quantity:6,Type:{id:"minecraft:sand",count:1,components:{"minecraft:custom_name":\'"Red28"\',"minecraft:custom_data":{Case:1}}}}'
    require("Modified block data" in cmd(f"data modify block {T} TableDrawerGroups append value {old}"), "original 53")
    with quiet():
        s.act("empty", "key", "key.hotbar.2", "click")
        b.act("empty", "key", "key.hotbar.4", "click")
    time.sleep(.85)
    open_pair()
    search_last()
    log("initial", True, True)


def write(label, value):
    with (OUT / (label + ".json")).open("x") as f:
        json.dump(value, f)
        f.write("\n")


def saved(label):
    recovery_save.save_records(r.command)
    players = {}
    for p in (S / "world" / "playerdata").glob("*.dat"):
        user = world_files.read(p)
        inventory = user["Inventory"]
        name = "a" if any(v["id"] == "coppermine:work_belt" for v in inventory) else "b"
        require(name not in players, "ambiguous players")
        tags = user["neoforge:attachments"]
        worn = [v for rack in tags["curios:inventory"]["Curios"]
                for v in rack["StacksHandler"]["Stacks"].get("Items", [])]
        players[name] = dict(inventory=inventory, cursor=tags.get("coppermine:workshop_cursor"), worn=worn)
    write(label + "-saved", dict(players=players, tick=tick()))


def split():
    box = find_box(b)
    slot, = [v for v in b.screen()["slots"] if v["active"] and v["menu_index"] == 108]
    with quiet():
        click(b, box["x"] + 1 + slot["x"], box["y"] + 6 + slot["y"], 1)
    rest_peer()


def withdrawn(case):
    return REPLACEMENT.get(case, THREE if case == "count" else OLD)


def settled(case):
    amount = withdrawn(case)
    require(inventory()["cursor"] == stack(amount), "A withdrawal")
    cell(65)
    if case != "ordinary":
        peer_cell(67)
    parked = log(case + "-parked")
    require(not parked["live"] and not parked["otherCursor"], "still carrying")
    leave()
    with quiet():
        close(b)
    open_pair()
    row = log(case + "-reopen", True, True)
    require(row["loose"] == [dict(stack(amount), Slot=1)] and row["table"] == groups(True, 14), "reopen")
    saved(case)


def restore(case):
    button("×")
    button("Next drawer page")
    cell(65)
    cell(108)
    if case != "ordinary":
        peer_cell(67)
        peer_cell(108)
        if case in REPLACEMENT:
            peer_cell(64 + BAG.index(REPLACEMENT[case]))
    row = log(case + "-reset")
    require(not row["live"] and not row["otherCursor"] and row["table"][-1] ==
            dict(Slot=53, Type=stack(OLD, True), Quantity=6), "restore")
    search_last()

def pickup(case):
    require(case in TRIALS and FLAG.is_file() == (case != "baseline"), "mode")
    first = len(traces())
    changed = case != "ordinary"
    veto = case in ("case", "name", "outside")
    if case in REPLACEMENT:
        peer_cell(64 + BAG.index(REPLACEMENT[case]))
    hover(*point())
    ready = log(case + "-ready", True)
    require(not ready["live"] and ready["a"]["cells"] == [[108, 8, 90, "minecraft:sand", 6]], "original six")
    events = []

    def act(kind, fun, *args):
        start = time.monotonic_ns()
        before = tick()
        fun(*args)
        events.append(dict(action=kind, ticks=[before, tick()], ns=[start, time.monotonic_ns()]))

    if changed:
        act("delay", delay, 5)
    try:
        if changed:
            if case == "count":
                act("B", split)
            else:
                act("B", peer_cell, 108)
            mid = log(case + "-intervened", True)
            replacement = withdrawn(case)
            require(mid["table"][-1] == dict(Slot=53, Type=stack(replacement, True), Quantity=replacement[2])
                    and not mid["live"] and mid["a"]["cells"] == ready["a"]["cells"], "wrong order")
        act("A", cell, 108)
        if changed:
            pending = log(case + "-pending", case in ("count", "outside"))
            require(not pending["live"] and pending["table"] == mid["table"], "A already paid")
    finally:
        if changed:
            act("direct", delay, 0)
    write(case + "-order", events)
    time.sleep(6.6 if changed else .9)
    wire = traces()[first:]
    for line in wire:
        print(line)
    expected = "refuse" if veto else "baseline" if case == "baseline" else "continue"
    require(len(wire) == 1 + int(changed) and wire[-1].startswith("A ")
            and wire[-1].endswith("decision=" + expected), "inspect trace before continuing")
    after = log(case + "-first", True, veto)
    if veto:
        require(not after["live"] and after["table"] == mid["table"] and
                after["otherCursor"] == mid["otherCursor"], "refusal changed custody")
        if case == "outside":
            require(len(after["a"]["cells"]) == 27 and not after["a"]["arrows"], "nonmatch visible")
            upper()
            chord("control", "f")
            for key in "blue":
                type_key(key)
            time.sleep(.6)
        hover(*point())
        shown = log(case + "-visible", True)
        require(shown["a"]["cells"] == [[108, 8, 90, "minecraft:sand", replacement[2]]], "retry target")
        cell(108)
        time.sleep(.65)
        after = log(case + "-retry", True)
        require(traces()[-1].endswith("decision=continue"), "second click")
    require(after["cursor"] == stack(withdrawn(case)) and after["table"] == groups(True, 14), "verify before close")


def comparison():
    setup()
    for case in TRIALS:
        if case == "ordinary":
            FLAG.touch(exist_ok=False)
        pickup(case)
        settled(case)
        if case != "outside":
            restore(case)
    finish()


if __name__ == "__main__":
    try:
        comparison()
    finally:
        r.close()
