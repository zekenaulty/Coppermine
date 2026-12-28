"""#232 Withdraw a buyer during Clipboard review, then watch a real delivery into one freed slot.

Use the isolated cliptrace fixture, two non-op Survival clients (Delta232 at GUI 2 and
Echo232 at GUI 3, both 960x720) and a new flat 232 world. See fixtures/cliptrace/README.md.
Only this process may read RCON. On any ambiguous transaction, stop and inspect. Never
retry a click. Read the receipt and Supply frames separately from the recorded counts.
"""
import argparse
import json
import re
import time
from pathlib import Path

from explorer_supply import (CONDUIT, capture, click, disposable, frame, guard, mc, observe,
                             rcon, require, stacks, tick, ui, verify_fixture, wait)
from explorer_clipboard import (CLIP, FIELDS, LEASE, SCREEN, applied_at, apply_once,
                                held, press, preview, verify)

TABLE, EXIT = "103 -59 102", "104 -59 102"
PIPE, SUPPLY, BUYER = "159 -59 102", "159 -59 101", "160 -59 102"
EAST, CENTER, WEST = "112.14 -59 103.60", "103.5 -59 105.5", "95.86 -59 103.60"
PEER_IN, PEER_OUT = "161.5 -59 106.5", "93.5 -59 106.5"
CASES = ("untracked", "absent", "departure", "returned", "fresh")
CALLBACKS_BEFORE_APPLY = {"untracked": 1, "absent": 1, "returned": 2, "fresh": 0}


def move(cmd, player, pos):
    require("Teleported" in cmd(f"tp {player.name} {pos} 180 22"), f"Cannot move {player.name}")


def setup(cmd, writer, peer):
    require(cmd("list").strip().startswith("There are 2 ") and "peaceful" in cmd("difficulty").lower()
            and "normal" in cmd("coppermine difficulty").lower(), "Use only these two players on Peaceful / Normal")
    guard(writer, 2, cmd)
    guard(peer, 3, cmd)
    move(cmd, writer, CENTER)
    move(cmd, peer, PEER_IN)
    deadline = time.monotonic() + 40
    while "Test passed" not in cmd("execute if blocks 92 -60 99 162 -58 107 92 300 99 all"):
        require(time.monotonic() < deadline, "Need the entire empty, loaded site")
        time.sleep(.5)
    require("filled 639" in cmd("fill 92 -60 99 162 -60 107 minecraft:smooth_stone keep"), "Incomplete floor")
    move(cmd, writer, CENTER)
    move(cmd, peer, PEER_IN)
    for pos, block in ((TABLE, "coppermine:project_table[facing=south]"),
                       (SUPPLY, "minecraft:barrel"), (BUYER, "minecraft:barrel"),
                       (EXIT, CONDUIT + "{Ports:{item:{west:{Insert:1b,InsertChannel:12b}}}}")):
        require("Changed the block" in cmd(f"setblock {pos} {block} keep"), f"Blocked site at {pos}")
    require("filled 54" in cmd(f"fill 105 -59 102 158 -59 102 {CONDUIT} keep"), "Incomplete line")
    rules = ('{Ports:{item:{north:{Extract:1b,ExtractChannel:4b,RoundRobin:0b},east:{Insert:1b,InsertChannel:2b}}},'
             'BlockFaces:[{Arm:"east",Domain:"item",Target:"up",Rule:3,Insert:1b,InsertChannel:3b,Extract:1b,'
             'ExtractChannel:11b,Priority:7,Speed:3b,InsertFilter:{Items:[{id:"minecraft:copper_ingot",count:1,Slot:0b}]}}]}')
    require("Changed the block" in cmd(f"setblock {PIPE} {CONDUIT}{rules} keep"), "Missing terminal conduit")
    for slot, contents in enumerate(("copper_ingot 12", "iron_ingot 5")):
        require("Replaced a slot" in cmd(f"item replace block {SUPPLY} container.{slot} with minecraft:{contents}"),
                "Could not seed the new barrel")
    cmd(f"execute unless data entity {writer.name} Inventory[{{Slot:-106b}}] run item replace entity {writer.name} "
        f"weapon.offhand with coppermine:omni_tool[coppermine:conduit_clip={CLIP}]")
    held(cmd, writer.name)


def sample(cmd, label):
    def read(pos, tag):
        reply = cmd(f"data get block {pos} {tag}").strip()
        prefix = pos.replace(" ", ", ") + " has the following block data: "
        require(reply.startswith(prefix), f"Unexpected {pos} {tag} read")
        return reply[len(prefix):]
    # Read only at rest, with no matching route, no free buyer slot or no copper left.
    return dict(stage=label, tick=tick(cmd), supply=read(SUPPLY, "Items"), receiver=read(BUYER, "Items"),
                ports=read(PIPE, "Ports"), rule=read(PIPE, "BlockFaces"), exit=read(EXIT, "Ports"), end=tick(cmd))


def reach(cmd, s):
    s.act("empty", "key", "key.hotbar.8", "click")
    s.act("aim", "settle", 8)
    require(s.state()["crosshair"].get("id") == "coppermine:project_table", "Aim at the station")
    s.act("station", "key", "key.use", "click")
    for label in ("More…", "Item sides", "Right E"):
        press(s, wait(s, label, screen="ProjectTableScreen")[label], "open")
    wait(s, "Explore", screen="ProjectTableScreen")
    move(cmd, s, EAST)


def rows(folder):
    with (Path(folder) / "cliptrace232.jsonl").open(encoding="utf-8") as stream:
        data = [json.loads(line) for line in stream if line.endswith("\n")]
    require(not data or data[-1]["phase"] != "limit", "Trace truncated")
    return data


def client_event(writer, phase, start, screen=None):
    deadline = time.monotonic() + 12
    while time.monotonic() < deadline:
        stream = rows(writer.game_dir)
        if len(stream) > start and stream[-1]["phase"] == phase:
            require(not screen or stream[-1]["screen"] == screen, f"Unexpected screen at client {phase}")
            return len(stream)
        time.sleep(.2)
    raise SystemExit(f"Missing client {phase} after event {start}")


def watch(srv, **expected):
    deadline = time.monotonic() + 32
    while time.monotonic() < deadline:
        data = rows(srv)
        if data and "state" in data[-1]:
            row = data[-1]
            state = row["state"]
            if state["table"] and state["online"] and all(state[k] == v for k, v in expected.items()):
                print(row)
                return row["tick"]
        time.sleep(.18)
    raise SystemExit(f"Unconfirmed {expected}. Last observations {data[-3:]}")


def select(cmd, srv, s, label):
    reach(cmd, s)
    watch(srv, target=True, tracked=True)
    client_event(s, "load", 0)
    press(s, wait(s, "Explore", screen="ProjectTableScreen")["Explore"], "open")
    wait(s, "Follow", absent=("Start",))
    click(s, "Follow")
    wait(s, "Start", absent=("Follow",))
    # Previous from the pivot wraps to the last conduit, then its east barrel.
    click(s, "<")
    click(s, "<")
    wait(s, "Rule 1/3")
    click(s, "Rule 1/3")
    wait(s, "Rule 2/3", "Clipboard")
    frame(s, label)


def invariant(cmd, writer, peer):
    held(cmd, writer.name)
    for query, expected in [(f"entity {p.name}", "following entity data") for p in (writer, peer)] + [
            (f"block {TABLE}", "coppermine:project_table")]:
        visible = cmd("data get " + query + (" Inventory" if query.startswith("entity ") else ""))
        require(expected in visible and not re.search("copper_ingot|iron_ingot", visible), "Unexpected stock")
    for metal in ("copper_ingot", "iron_ingot"):
        check = cmd('execute positioned 130 -59 102 if entity @e[type=item,distance=..38,nbt={Item:{id:"minecraft:'
                    + metal + '"}}]')
        require(check.strip() == "Test failed", "Loose ingot or ambiguous entity read")


def absent(cmd):
    require(cmd(f"execute if block {BUYER} minecraft:barrel").strip() == "That position is not loaded"
            and cmd(f"execute if block {PIPE} {CONDUIT}").strip() == "Test passed", "Unconfirmed boundary")


def settle(cmd, srv, writer, peer, case):
    # Writer stays inside the table's normal menu reach while crossing chunk boundaries.
    events = dict(case=case, before=tick(cmd))
    if case == "fresh":
        click(writer, "Clipboard")
        controls = wait(writer, "Routing", "Self-feed", "Control", "Cancel", screen=SCREEN)
        require(not controls["Apply"]["active"] and not controls["Priority"]["active"], "Expected saved priority")
        press(writer, controls["Routing"], "routing")
        wait(writer, "Apply", "Cancel", screen=SCREEN)
        frame(writer, case + "-preview")
    else:
        preview(writer, case + "-preview")
    events["preview"] = tick(cmd)
    events["clientStart"] = client_event(writer, "load", 0)
    if case != "fresh":
        move(cmd, writer, CENTER if case == "untracked" else WEST)
        if case != "untracked":
            move(cmd, peer, PEER_OUT)
        watch(srv, target=case == "untracked", tracked=False)
        events["clientDrop"] = client_event(writer, "unload", events["clientStart"], SCREEN)
        if case != "untracked":
            absent(cmd)
        events["changed"] = tick(cmd)
        if case == "returned":
            move(cmd, writer, EAST)
            move(cmd, peer, PEER_IN)
            watch(srv, target=True, tracked=True)
            client_event(writer, "load", events["clientDrop"], SCREEN)
            events["reload"] = tick(cmd)

    def guard_lease():
        events["clientApply"] = len(rows(writer.game_dir))
        expected = events["clientStart"] + CALLBACKS_BEFORE_APPLY[case]
        require(events["clientApply"] == expected, "Unexpected callback before Apply")
        events["attempt"] = tick(cmd)
        require(events["before"] <= events["attempt"] < events["before"] + LEASE, "Expired trial")

    apply_once(writer, case, guard=guard_lease)
    controls = wait(writer, "Back", absent=("Apply", "Cancel"), screen=SCREEN)
    events.update(after=tick(cmd), sent=applied_at(writer, case), received=writer.bridge.game_time())
    print(events)
    frame(writer, case + "-receipt")
    require(all((field in controls) == (case in ("fresh", "returned")) for field in FIELDS), "Unexpected receipt")
    require(events["after"] < events["before"] + LEASE and events["received"] is not None
            and 0 <= events["received"] - events["sent"] < 100, "Review timing and receipt. No retries")
    if case == "absent":
        absent(cmd)
    events["hold"] = tick(cmd)
    events["clientHold"] = len(rows(writer.game_dir))
    require(events["clientHold"] == events["clientApply"], "Unexpected client callback during Apply")
    if case in ("absent", "untracked"):
        watch(srv, target=case == "untracked", tracked=False)
        move(cmd, writer, EAST)
        if case == "absent":
            move(cmd, peer, PEER_IN)
        watch(srv, target=True, tracked=True)
        client_event(writer, "load", events["clientDrop"], SCREEN)
    press(writer, controls["Back"], "back")
    wait(writer, "Rule 2/3", "Clipboard")
    events["back"] = tick(cmd)
    return events


def depart(cmd, srv, writer, peer):
    events = dict(case="departure", before=tick(cmd))
    preview(writer, "departure-preview")
    events["preview"] = tick(cmd)
    move(cmd, writer, "480.5 -59 106.5")
    move(cmd, peer, "482.5 -59 106.5")
    deadline = time.monotonic() + 70
    while time.monotonic() < deadline:
        data = rows(srv)
        if (any(row["tick"] >= events["preview"] and row["phase"] == "unload" for row in data)
                and "state" in data[-1] and not data[-1]["state"]["target"] and not writer.screen_class()):
            break
        time.sleep(.5)
    else:
        raise SystemExit(f"Unconfirmed unload or open menu {writer.screen_class()} {data[-2:]}")
    events["gone"] = tick(cmd)
    print(events)
    require(cmd(f"execute if block {BUYER} minecraft:barrel").strip() == "That position is not loaded",
            "Expected buyer to remain unavailable")
    writer.frame("away", settle=3)
    events["hold"] = tick(cmd)
    move(cmd, writer, CENTER)
    move(cmd, peer, PEER_IN)
    watch(srv, target=True, tracked=False)
    events["back"] = tick(cmd)
    return events


def fill_buyer(cmd, peer):
    move(cmd, peer, "160.5 -59 106.5")
    peer.act("empty", "key", "key.hotbar.8", "click")
    peer.act("aim", "settle", 10)
    cross = peer.state()["crosshair"]
    require(cross.get("id") == "minecraft:barrel" and [cross[k] for k in "xyz"] == [160, -59, 102],
            "Aim the peer at the buyer")
    require("cobblestone" not in cmd(f"data get entity {peer.name} Inventory"), "Empty the peer of cobblestone")
    require(cmd(f"data get block {BUYER} Items").strip().endswith("data: []"), "Need the empty buyer")
    for i in range(27):
        require("Replaced a slot" in cmd(f"item replace block {BUYER} container.{i} with minecraft:cobblestone 1"),
                "Unexpected filler response")
    peer.act("barrel", "key", "key.use", "click")
    wait(peer, screen="ContainerScreen")
    frame(peer, "full")


def connect(s):
    click(s, "Edit")
    click(s, "+")
    wait(s, "Apply")
    frame(s, "proposal")
    apply_once(s, "channel", "StationExplorerScreen")
    wait(s, "Rule 2/3", "Edit", "Supply", absent=("Apply",))
    frame(s, "channel")


def free_slot(cmd, writer, peer):
    screen = peer.screen()
    slot = screen["slots"][0]
    require(screen["class"].endswith(".ContainerScreen") and len(screen["slots"]) == 63
            and slot["menu_index"] == 0 and slot["active"] and slot["item"]["id"] == "minecraft:cobblestone"
            and slot["item"]["count"] == 1, "Expected the first blocked buyer slot")
    x = (screen["gui_width"] - 176) // 2 + slot["x"] + 8
    y = (screen["gui_height"] - 168) // 2 + slot["y"] + 8
    before = tick(cmd)
    click(writer, "Supply")
    require("Source 1/1" in wait(writer, "Counts", "Settings", "Again"), "Expected one source")
    visible = tick(cmd)
    try:
        peer.act("shift", "raw-key", "key.keyboard.left.shift", "down")
        peer.act("free", "mouse", "click", "--x", x, "--y", y)
    finally:
        peer.act("release", "raw-key", "key.keyboard.left.shift", "up")
    moved = tick(cmd)
    require(before <= visible <= moved < before + 100, "Click outside the Supply reading")
    test = 'Items[{Slot:0b,id:"minecraft:copper_ingot",count:12}]'
    while "Test passed" not in cmd(f"execute if data block {BUYER} {test}"):
        require(tick(cmd) < before + 100, "No delivery inside the Supply reading")
        time.sleep(.1)
    arrived = tick(cmd)
    require(arrived < before + 100, "Cannot place delivery inside the Supply reading")
    deadline = time.monotonic() + 45
    while tick(cmd) < visible + 130:
        require(time.monotonic() < deadline, "Stalled window")
        time.sleep(.5)
    frame(peer, "arrived")
    return dict(opened=before, visible=visible, clicked=moved, arrived=arrived, checked=tick(cmd))


def verify_trace(server, client, start, end):
    samples = [r for r in server if "state" in r]
    require(samples and samples[0]["tick"] <= start and samples[-1]["tick"] >= end,
            "Missing trace coverage")
    require(all(r["phase"] != "limit" for r in server + client), "Trace truncated")
    # This fresh world starts at tick zero. Check sample counters independently
    # of the periodic heartbeats and the changes in tracking state.
    for row in samples:
        state = row["state"]
        pre = row["phase"] == "pre"
        require(row["phase"] in ("pre", "post") and row["samples"] == 2 * row["tick"] + int(pre)
                and row["serverTick"] == row["tick"] + int(pre)
                and state["tracked"] == (state["inView"] and not state["pending"]), "Invalid state sample")
    for a, b in zip(samples, samples[1:]):
        require(0 < b["samples"] - a["samples"] <= 80 and a["tick"] <= b["tick"]
                and b["samples"] // 80 - a["samples"] // 80 == int(b["samples"] % 80 == 0),
                "Missing or unordered heartbeat")
    return samples


def verify_cases(cases, server, client):
    """Reject a cache miss without a live preview, an intervening load or a recording gap."""
    require(tuple(e["case"] for e in cases) == CASES and all(a["back"] <= b["before"] for a, b in zip(cases, cases[1:])),
            "Incomplete trial")
    samples = verify_trace(server, client, cases[0]["before"], cases[-1]["hold"])
    for e in cases:
        name = e["case"]
        begin, hold = e["preview"], e["hold"]
        require(e["before"] <= begin <= hold <= e["back"], "Reversed observation")
        changes = [r for r in server if "state" not in r and begin <= r["tick"] <= e["back"]]
        if name == "departure":
            require([r["phase"] for r in changes] == ["unload", "load"]
                    and changes[0]["tick"] <= e["gone"] <= hold <= changes[1]["tick"], "Expected eviction and return")
            continue
        require(not changes and begin <= e["attempt"] <= e["after"] <= hold < e["back"]
                and e["after"] - e["before"] < LEASE and 0 <= e["received"] - e["sent"] < 100,
                "Unconfirmed Apply or unexpected eviction")
        require(all(s["target"] and s["tracked"] for s in states_between(samples, e["before"], begin)),
                "Buyer already absent before preview")
        expected = e["clientStart"] + CALLBACKS_BEFORE_APPLY[name]
        require(0 < e["clientStart"] <= expected <= len(client) and e["clientApply"] == e["clientHold"] == expected
                and client[e["clientStart"] - 1]["phase"] == "load", "Unexpected client callback before receipt")
        if name != "fresh":
            drop = e["clientDrop"]
            require(begin <= e["changed"] <= e["attempt"] and drop == e["clientStart"] + 1 and drop < len(client)
                    and [r["phase"] for r in client[drop-2:drop+1]] == ["load", "unload", "load"]
                    and client[drop-1]["screen"] == client[drop]["screen"] == SCREEN,
                    "Missing client drop or restored view during preview")
        # A post-tick change at the deliberate return boundary may share its clock with the move.
        start = e.get("changed", e["attempt"])
        states = list(states_between(samples, start, hold))
        require(all(s["online"] and s["table"] and s["pipe"] for s in states), "Lost station or terminal")
        if name in ("absent", "untracked"):
            require(all(not s["tracked"] and s["target"] == (name == "untracked") for s in states),
                    "Receiver returned before deliberate reentry")
            if name == "untracked":
                require(all(s["ticking"] for s in states), "Peer did not keep the buyer ticking")
        else:
            if name == "returned":
                require(any(begin <= r["tick"] <= e["changed"] and not r["state"]["target"] for r in samples)
                        and e["changed"] <= e["reload"] <= e["attempt"], "Receiver never disappeared")
            require(all(s["target"] and s["tracked"] for s in states_between(samples, e["attempt"], hold)),
                    "Expected a tracked, readable target")


def states_between(samples, first, end):
    yield next(r["state"] for r in reversed(samples) if r["tick"] <= first)
    yield from (r["state"] for r in samples if first < r["tick"] < end)


def verify_stock(before, row, *, change_routing=True):
    stage = row["stage"]
    routed = stage in ("fresh", "blocked", "received")
    changed = stage in ("blocked", "received")
    rule = row["rule"]
    if change_routing and routed:
        require(rule.count("RoundRobin: 0b") == 1, "Missing or duplicate Routing change")
        rule = rule.replace("RoundRobin: 0b, ", "")
    checked = dict(row, rule=rule, supply=before["supply"], receiver=before["receiver"])
    verify(before, checked, 4 if changed else 3, 31 if routed or stage in ("returned", "saved") else 7)
    delivered = stage == "received"
    expected = [("iron_ingot", 5)] if delivered else [("copper_ingot", 12), ("iron_ingot", 5)]
    buyer = [("cobblestone", 1)] * 27 if changed else []
    if delivered:
        buyer[-1] = ("copper_ingot", 12)
    require(stacks(row["supply"]) == expected and stacks(row["receiver"]) == buyer,
            f"Inventory mismatch at {stage}")


def verify_trial(trial):
    cases, stock, delivery = trial["cases"], trial["stock"], trial["delivery"]
    verify_cases(cases, trial["server"], trial["client"])
    require(tuple(s["stage"] for s in stock) == ("baseline", *CASES, "blocked", "received"),
            "Missing inventory checkpoint")
    baseline = stock[0]
    verify_fixture(baseline)
    for row in stock[1:]:
        verify_stock(baseline, row)
    for event, prior, row in zip(cases, stock, stock[1:]):
        require(prior["end"] <= event["before"] <= event["back"] <= row["tick"], "Misplaced inventory check")
    require(stock[-2]["end"] <= delivery["opened"] <= delivery["visible"] <= delivery["clicked"]
            <= delivery["arrived"] < delivery["opened"] + 100
            <= delivery["checked"] <= stock[-1]["tick"], "Delivery outside observation window")


def run(cmd, server, writer, peer, out):
    setup(cmd, writer, peer)
    baseline = sample(cmd, "baseline")
    verify_fixture(baseline)
    require('Arm: "east"' in baseline["rule"] and "Priority: 7," in baseline["rule"], "Wrong terminal rule")
    cases, stock = [], [baseline]

    def record(name):
        row = sample(cmd, name)
        verify_stock(baseline, row)
        invariant(cmd, writer, peer)
        stock.append(row)
        (out / (name + ".json")).write_text(json.dumps(row, indent=2) + "\n", encoding="utf-8")

    select(cmd, server, writer, "buyer")
    for case in CASES:
        if case == "departure":
            cases.append(depart(cmd, server, writer, peer))
        else:
            cases.append(settle(cmd, server, writer, peer, case))
        record(case)
        if case == "departure":
            select(cmd, server, writer, "reopened")

    fill_buyer(cmd, peer)
    connect(writer)
    observe(cmd, lambda action: action(writer), "full", out)
    capture(writer, "blocked")
    record("blocked")
    delivery = free_slot(cmd, writer, peer)
    capture(writer, "received")
    record("received")
    require("Found 1 matching item(s)" in cmd(f"clear {peer.name} minecraft:cobblestone 0"), "Missing filler")

    trace = [r for r in rows(server) if cases[0]["before"] - 45 <= r["tick"] <= delivery["checked"]]
    client = rows(writer.game_dir)
    results = dict(cases=cases, server=trace, client=client, stock=stock, delivery=delivery)
    (out / "trial.json").write_text(json.dumps(results, indent=2) + "\n", encoding="utf-8")
    verify_trial(results)
    print("Checked access, eviction, two single-field writes and 12 copper. Inspect receipt and Supply frames.")


def launch(scenario, description):
    parser = argparse.ArgumentParser(description=description)
    for name in ("server-dir", "writer", "peer", "evidence"):
        parser.add_argument("--" + name, type=Path, required=True)
    args = parser.parse_args()
    server = disposable(args.server_dir, "server")
    paths = [disposable(p, "client") for p in (args.writer, args.peer)]
    names = [mc.client_user(p) for p in paths]
    props = rcon.properties(server)
    require(server.name in ("qa-server-unload232", "qa-server-ul232b") and paths[0].name == "qa-client-ul232a"
            and names == ["Delta232", "Echo232"], "Use the cliptrace server and named clients")
    for folder in (server, paths[0]):
        marker, trace = folder / ".cliptrace232", folder / "cliptrace232.jsonl"
        require(marker.is_file() and not marker.is_symlink() and marker.read_text(encoding="utf-8").strip() == "cliptrace232"
                and trace.is_file() and not trace.is_symlink(), "Missing observer or invalid marker")
    require(props["level-type"].replace("\\:", ":") == "minecraft:flat" and props["level-seed"] == "232"
            and props["view-distance"] == props["simulation-distance"] == "2"
            and json.loads((server / "ops.json").read_text(encoding="utf-8")) == [], "Use the isolated 232 fixture")
    args.evidence.mkdir(parents=True, exist_ok=False)
    sessions = [ui.Session(p, args.evidence / role, name)
                for p, name, role in zip(paths, names, ("writer", "peer"))]
    rc = rcon.Rcon.for_server(server)
    try:
        scenario(rc.command, server, *sessions, args.evidence)
    finally:
        rc.close()


if __name__ == "__main__":
    launch(run, __doc__)
