"""#232 Change item and fluid receiver order after Follow, with real pulls during preview and a restart.

Two English Survival clients, GUI scales 2 and 3 at 960x720, on a new marked, loopback-only
flat server (seed 232, Peaceful, Normal industry, no operators). Reserve RCON, both clients,
the test site and server ticks. Start with empty hands, no ingots or buckets and no screens.
This fixture builds into air, teleports both players, briefly freezes and steps the server,
and stops it after disconnecting them. Restart, rejoin and repeat with --resume and the same
evidence path. Never retry an interrupted phase or Apply. Inspect the frames for both editors.
"""
import argparse
from contextlib import contextmanager
import json
from pathlib import Path
import re
import time

from explorer_clipboard import apply_once
from explorer_supply import CONDUIT, click, disposable, frame, guard, mc, outside, rcon, require, tick, ui, wait
from project_find_memory import close
from recovery_stop import stop_and_verify
from world_files import chunk

PIVOT = "39 -59 36"
TABLE = "40 -59 40"
BARREL, TANK = "minecraft:barrel", "create:fluid_tank"
LINES = {"item": (37, "south", 64), "fluid": (35, "north", 500)}
PIPES = (39, 44, 48)  # Source, near, far. Both receivers are behind the viewer after Follow.
ROTATING, NEAREST = "New · Round robin", "New · Nearest first"


def aim(cmd, writer, peer):
    for s, x in ((writer, "40.13"), (peer, "40.87")):
        require("Teleported" in cmd(f"tp {s.name} {x} -59 43.5 180 22"), "Cannot face the station")
    time.sleep(1.5)


def setup(cmd, writer, peer):
    aim(cmd, writer, peer)
    require("Test passed" in cmd("execute if blocks 37 -60 32 55 -58 46 37 300 32 all"), "Need a clear site")
    require("filled 285" in cmd("fill 37 -60 32 55 -60 46 minecraft:smooth_stone keep"), "Incomplete platform")
    aim(cmd, writer, peer)

    def place(pos, block):
        require("Changed the block" in cmd(f"setblock {pos} {block} keep"), f"Blocked site at {pos}")

    place(TABLE, "coppermine:project_table[facing=south]")
    for x in PIPES:
        place(f"{x} -59 37", BARREL)
        place(f"{x} -59 35", TANK + "{Size:1,Height:1,Window:1b}")
    # One station + 27 pipes + four receivers fill the first page. Follow from the last pipe.
    place("41 -59 40", CONDUIT + "{Ports:{item:{west:{Insert:1b,InsertChannel:12b}}}}")
    for span, n in (("42 -59 40 51 -59 40", 10), ("51 -59 39 51 -59 36", 4)):
        require(f"filled {n}" in cmd(f"fill {span} {CONDUIT} keep"), "Blocked route")
    for x in range(50, 39, -1):
        receive = "{Ports:{item:{south:{Insert:1b}},fluid:{north:{Insert:1b}}}}"
        place(f"{x} -59 36", CONDUIT + (receive if x in PIPES else ""))
    # The opposite direction on the item arm has an unused, independent color and priority.
    place(PIVOT, CONDUIT + "{Ports:{item:{south:{Insert:1b,InsertChannel:12b,Priority:7,Extract:1b,Speed:7b}},"
          "fluid:{north:{Extract:1b}}}}")
    time.sleep(1)


def stock(tile, domain):
    if domain == "item":
        stacks = tile["Items"]
        require(tile["id"] == BARREL and len({v["Slot"] for v in stacks}) == len(stacks)
                and all(set(v) == {"Slot", "id", "count"} and 0 <= v["Slot"] < 27 and 0 < v["count"] <= 64
                        and v["id"] == "minecraft:iron_ingot" for v in stacks), "Unexpected barrel contents")
        return sum(v["count"] for v in stacks)
    require(tile["id"] == TANK and (tile["Size"], tile["Height"]) == (1, 1)
            and "Controller" not in tile, "Expected standalone tank")
    contents = tile["TankContent"]
    if not contents:
        return 0
    fluid = contents["Fluid"]
    require(set(contents) == {"Fluid"} and fluid["id"] == "minecraft:water" and 0 < fluid["amount"] <= 8000,
            "Unexpected tank contents")
    return fluid["amount"]


def saved(world, stage, when):
    cells = {(t["x"], t["y"], t["z"]): t for x in (2, 3)
             for t in chunk(world / "region", x, 2)["block_entities"]}
    row = {"stage": stage, "tick": when}
    for domain, (z, arm, _) in LINES.items():
        pipes = [cells[x, -59, 36] for x in PIPES]
        require(all(p["id"] == CONDUIT and not p.get("BlockFaces") for p in pipes), "Unexpected route")
        row[domain] = {"stocks": [stock(cells[x, -59, z], domain) for x in PIPES],
                       "ports": [p["Ports"][domain][arm] for p in pipes]}
    return row


# Expected state in whole pulls. Read the receiving barrels and tanks independently of the configuration.
STAGES = {
    # Source, near, far, saved cursor, rotating (items, fluids)
    "fresh": (0, 0, 0, 0, True, True),
    "cancelled": (0, 0, 0, 0, True, True),
    "proposals": (0, 0, 0, 0, True, True),
    "paid": (0, 1, 0, 1, True, True),
    "item-nearest": (0, 1, 0, 1, False, True),
    "nearest": (0, 1, 0, 1, False, False),
    "nearest-load": (2, 1, 0, 1, False, False),
    "nearest-1": (1, 2, 0, 1, False, False),
    "nearest-2": (0, 3, 0, 1, False, False),
    "cold": (0, 3, 0, 1, False, False),
    "restored": (0, 3, 0, 1, False, False),
    "item-rotating": (0, 3, 0, 1, True, False),
    "rotating": (0, 3, 0, 1, True, True),
    "resume-load": (3, 3, 0, 1, True, True),
    "resume-1": (2, 3, 1, 2, True, True),
    "resume-2": (1, 4, 1, 3, True, True),
    "resume-3": (0, 4, 2, 4, True, True),
    "stopped": (0, 4, 2, 4, True, True),
}


def verify_trial(rows, *, partial=False):
    steps = list(STAGES)
    require((partial or len(rows) == len(steps)) and [r["stage"] for r in rows] == steps[:len(rows)],
            "Missing, repeated or out-of-order observations")
    previous = None
    for row in rows:
        label, when = row["stage"], row["tick"]
        if label in ("cold", "stopped"):
            require(when is None, "Stopped reading needs the released world")
        else:
            require(type(when) is int and when >= 0 and (previous is None or when >= previous), "Time went backwards")
            if label in ("paid", "nearest-1", "nearest-2", "resume-1", "resume-2", "resume-3"):
                require(when == previous + 5, f"Expected a single interval at {label}")
            previous = when
        a, b, c, cursor, *modes = STAGES[label]
        for (domain, (_, _, batch)), mode in zip(LINES.items(), modes, strict=True):
            line = row[domain]
            require(line["stocks"] == [n * batch for n in (a, b, c)], f"{label} {domain}: {line['stocks']}")
            port = {"Extract": 1, "Insert": 0}
            if domain == "item":
                port.update(Insert=1, InsertChannel=12, Priority=7, Speed=7)
            if cursor:
                port["Cursor"] = cursor
            if not mode:
                port["RoundRobin"] = 0
            require(line["ports"] == [port, {"Insert": 1, "Extract": 0}, {"Insert": 1, "Extract": 0}],
                    f"{label} {domain} unexpected settings or turn: {line['ports']}")


@contextmanager
def paused(cmd):
    try:
        require("frozen" in cmd("tick freeze"), "Could not freeze the disposable server")
        yield
    finally:
        require("running" in cmd("tick unfreeze"), "Verify the disposable server resumed")


def advance(cmd):
    end = tick(cmd) + 5
    cmd("tick step 5")
    limit = time.monotonic() + 18
    while tick(cmd) < end and time.monotonic() < limit:
        time.sleep(.05)
    require(tick(cmd) == end, "Expected exactly five server ticks")


def feed(cmd, pulls):
    iron = ",".join(f'{{Slot:{i}b,id:"minecraft:iron_ingot",count:32}}' for i in range(pulls * 2))
    water = '{Fluid:{id:"minecraft:water",amount:' + str(500 * pulls) + '}}'
    for z, block, path, value in ((37, BARREL, "Items[0]", f"Items set value [{iron}]"),
                                  (35, TANK + "{Size:1,Height:1}", "TankContent.Fluid", "TankContent set value " + water)):
        pos = f"39 -59 {z}"
        reply = cmd(f"execute if block {pos} {block} unless data block {pos} {path} run data modify block {pos} {value}")
        require("Modified block data" in reply, f"Could not confirm loading {pos}. Inspect first, do not retry.")


def enter(s, domain):
    s.act("empty", "key", "key.hotbar.8", "click")
    s.act("aim", "settle", 8)
    require(s.state()["crosshair"].get("id") == "coppermine:project_table", f"{s.name} missed the table")
    s.act("station", "key", "key.use", "click")
    for label in ("More…", "Item sides", "Right E", "Explore"):
        w = wait(s, label, screen="ProjectTableScreen")[label]
        s.act("open", "mouse", "click", "--x", w["x"] + w["width"] // 2, "--y", w["y"] + w["height"] // 2)
    wait(s, "Follow", absent=("Start",))
    frame(s, "first")
    click(s, "Follow")
    wait(s, "Start", absent=("Follow",))
    # The shared pivot is first. The north tank follows it, the south barrel is last.
    click(s, "<" if domain == "item" else ">")
    wait(s, "Edit")
    frame(s, "source")


def open_mode(s, mode, switch=False):
    # A slow save can expire the page while the live view is being renewed.
    wait(s, "Edit", absent=("Cancel", "Apply"))
    click(s, "Edit")
    wait(s, "Routing")
    if switch:
        click(s, "+")
        wait(s, "Apply")
    click(s, "Routing")
    require(not wait(s, mode, "Cancel")["Apply"]["active"], "Unchanged mode enabled Apply")


def propose(s, before, after, frame_name="proposal"):
    open_mode(s, before)
    click(s, before)
    wait(s, after, "Apply")
    frame(s, frame_name)


def apply(s, label, after):
    wait(s, after, "Apply")
    apply_once(s, label, screen="StationExplorerScreen")
    wait(s, "Edit", absent=("Cancel", "Apply"))
    frame(s, "receipt")


def start(cmd, writer, peer, observe):
    ui.together(lambda: enter(writer, "item"), lambda: enter(peer, "fluid"))
    open_mode(writer, ROTATING, switch=True)
    click(writer, ROTATING)
    wait(writer, NEAREST, "Apply")
    click(writer, "Priority")
    require(not wait(writer, "Cancel")["Apply"]["active"], "Routing draft leaked to Priority")
    click(writer, "Routing")
    wait(writer, ROTATING)
    click(writer, ROTATING)
    wait(writer, NEAREST, "Apply")
    click(writer, "Cancel")
    wait(writer, "Edit", absent=("Cancel", "Apply"))
    with paused(cmd):
        observe("cancelled")
    ui.together(lambda: propose(writer, ROTATING, NEAREST), lambda: propose(peer, ROTATING, NEAREST))
    with paused(cmd):
        observe("proposals")
        feed(cmd, 1)
        advance(cmd)
        observe("paid")
    wait(peer, NEAREST, "Apply")
    apply(writer, "items", NEAREST)
    wait(peer, "Edit", absent=("Cancel", "Apply"))
    frame(peer, "invalidate")
    with paused(cmd):
        observe("item-nearest")
    propose(peer, ROTATING, NEAREST, "renewed")
    apply(peer, "fluids", NEAREST)


def resume(writer, peer, observe, cmd):
    ui.together(lambda: enter(writer, "item"), lambda: enter(peer, "fluid"))
    propose(writer, NEAREST, ROTATING)
    apply(writer, "items", ROTATING)
    with paused(cmd):
        observe("item-rotating")
    propose(peer, NEAREST, ROTATING)
    apply(peer, "fluids", ROTATING)


def check(server, cmd, writer, peer, out, rows, restart):
    online = re.search(r"There are 2 .*: (.+)", cmd("list"))
    require(online and set(online[1].strip().split(", ")) == {writer.name, peer.name}
            and "peaceful" in cmd("difficulty").lower() and "normal" in cmd("coppermine difficulty").lower(),
            "Use exactly two Survival players on Peaceful and Normal industry")
    guard(writer, 2, cmd)
    guard(peer, 3, cmd)
    world = server / "world"

    def observe(stage, cold=False):
        when = None
        if not cold:
            when = tick(cmd)
            require("Saved the game" in cmd("save-all flush") and tick(cmd) == when, "Expected a frozen save")
        row = saved(world, stage, when)
        with (out / f"{stage}.json").open("x", encoding="utf-8") as f:
            json.dump(row, f, indent=2)
        rows.append(row)
        print(stage, when, [(k, row[k]["stocks"]) for k in LINES], flush=True)
        verify_trial(rows, partial=True)

    if restart:
        aim(cmd, writer, peer)
        with paused(cmd):
            observe("restored")
        resume(writer, peer, observe, cmd)
    else:
        setup(cmd, writer, peer)
        with paused(cmd):
            observe("fresh")
        start(cmd, writer, peer, observe)
    after = ROTATING if restart else NEAREST

    def readback(s):
        open_mode(s, after)
        frame(s, "saved")
        click(s, "Cancel")
        close(s)
        require(not s.screen_class(), "Close the menu before the next pulls")

    ui.together(lambda: readback(writer), lambda: readback(peer))
    outside(cmd, writer, peer)
    label, count = ("resume", 3) if restart else ("nearest", 2)
    with paused(cmd):
        observe("rotating" if restart else "nearest")
        feed(cmd, count)
        observe(label + "-load")
        for i in range(count):
            advance(cmd)
            observe(f"{label}-{i+1}")
    outside(cmd, writer, peer)
    ui.together(writer.disconnect, peer.disconnect)
    require(cmd("list").startswith("There are 0 "), "Check both departures before shutdown")
    return observe


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("server-dir", "writer", "peer", "evidence"):
        parser.add_argument("--" + key, type=Path, required=True)
    parser.add_argument("--resume", action="store_true", help="After a clean restart of the same disposable world")
    args = parser.parse_args()
    server = disposable(args.server_dir, "server")
    clients = [disposable(p, "client") for p in (args.writer, args.peer)]
    users = [mc.client_user(p) for p in clients]
    require(all(n and re.fullmatch("[A-Za-z0-9_]{3,16}", n) for n in users)
            and users[0] != users[1], "Need two distinct named clients")
    props = rcon.properties(server)
    require(props.get("level-type", "").replace("\\:", ":") == "minecraft:flat" and props.get("level-seed") == "232"
            and props.get("server-ip") == "127.0.0.1" and props.get("level-name", "world") == "world"
            and json.loads((server / "ops.json").read_text(encoding="utf-8")) == [], "Need a marked flat loopback server")
    base = args.evidence
    rows = []
    if args.resume:
        rows = json.loads((base / "before.json").read_text(encoding="utf-8"))
        verify_trial(rows, partial=True)
        require(rows and rows[-1]["stage"] == "cold", "Expected a clean stop")
    else:
        base.mkdir(parents=True, exist_ok=False)
    out = base / ("restart" if args.resume else "initial")
    out.mkdir(exist_ok=False)
    sessions = [ui.Session(p, out / label, user) for p, label, user in zip(clients, ("item", "fluid"), users)]
    remote = rcon.Rcon.for_server(server, timeout=135)
    try:
        observe = check(server, remote.command, *sessions, out, rows, args.resume)
        require(stop_and_verify(server, remote), "Verify shutdown before reading the save")
        observe("stopped" if args.resume else "cold", cold=True)
    finally:
        remote.close()
    verify_trial(rows, partial=not args.resume)
    with (base / ("trial.json" if args.resume else "before.json")).open("x", encoding="utf-8") as f:
        json.dump(rows, f, indent=2)
    print("Compare both editors and inspect receipts." if args.resume else "Restart, rejoin and run with --resume.")


if __name__ == "__main__":
    main()
