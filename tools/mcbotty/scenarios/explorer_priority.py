"""#232 Compare buyer priority, two editors and fallback on a full preferred barrel.

Use two English McBotty clients at 960x720, scales 2 and 3, empty hands,
in a new disposable flat world on Peaceful with the Normal industry profile.
Reserve both clients and RCON. See docs/evidence/explorer-priority-232/.
"""
import argparse
import json
import re
import time
from pathlib import Path

from explorer_clipboard import apply_once
from explorer_supply import (CONDUIT, PIPE, RECEIVER, SUPPLY, click, disposable, enter, frame, guard,
                             mc, outside, rcon, require, stacks, tick, ui, wait)

OTHER, EXIT = "40 -58 36", "41 -59 40"
FILTER = '{Items:[{id:"minecraft:copper_ingot",count:1,Slot:0b}]}'


def stock(cmd, pos, slot, contents):
    require("Replaced a slot" in cmd(f"execute unless data block {pos} Items[{{Slot:{slot}b}}] run "
                                    f"item replace block {pos} container.{slot} with minecraft:{contents}"),
            f"Stock change unconfirmed at {pos} slot {slot}. Do not retry.")


def setup(cmd, writer, peer):
    require(cmd("list").strip().startswith("There are 2 ") and "peaceful" in cmd("difficulty").lower()
            and "normal" in cmd("coppermine difficulty").lower(), "Reserve two players on Peaceful / Normal")
    guard(writer, 2, cmd)
    guard(peer, 3, cmd)

    def aim():
        for s, x in ((writer, "40.13"), (peer, "40.87")):
            require("Teleported" in cmd(f"tp {s.name} {x} -59 43.5 180 22"), "Cannot face the station")

    aim()
    time.sleep(2)
    require("Test passed" in cmd("execute if blocks 37 -60 32 55 -58 46 37 300 32 all"),
            "Need a clear, loaded site on the new flat world")
    require("filled 285" in cmd("fill 37 -60 32 55 -60 46 minecraft:smooth_stone keep"), "Incomplete platform")
    aim()
    # The Machine 33 branch, with the second buyer above the terminal.
    for pos, block in (("40 -59 40", "coppermine:project_table[facing=south]"),
                       (SUPPLY, "minecraft:barrel"), (RECEIVER, "minecraft:barrel"), (OTHER, "minecraft:barrel"),
                       (EXIT, CONDUIT + "{Ports:{item:{west:{Insert:1b,InsertChannel:12b}}}}")):
        require("Changed the block" in cmd(f"setblock {pos} {block} keep"), f"Blocked site at {pos}")
    for span, size in (("42 -59 40 53 -59 40", 12), ("53 -59 39 53 -59 36", 4), ("52 -59 36 41 -59 36", 12)):
        require(f"filled {size}" in cmd(f"fill {span} {CONDUIT} keep"), f"Blocked route at {span}")
    rules = ('{Ports:{item:{north:{Extract:1b,ExtractChannel:4b,RoundRobin:0b},'
             'up:{Insert:1b,InsertChannel:4b,InsertFilter:' + FILTER + '},south:{Insert:1b,InsertChannel:2b}}},'
             'BlockFaces:[{Arm:"south",Domain:"item",Target:"up",Rule:3,Insert:1b,InsertChannel:4b,Extract:1b,'
             'ExtractChannel:11b,Priority:-1,Speed:3b,InsertFilter:' + FILTER + '}]}')
    require("Changed the block" in cmd(f"setblock {PIPE} {CONDUIT}{rules} keep"), "Missing terminal conduit")
    stock(cmd, SUPPLY, 1, "iron_ingot 5")


def sample(cmd, stage):
    def read(pos, path):
        reply = cmd(f"data get block {pos} {path}").strip()
        prefix = pos.replace(" ", ", ") + " has the following block data: "
        require(reply.startswith(prefix), f"Unexpected {pos} {path} read")
        return reply[len(prefix):]

    # Sample only at rest after the copper has cleared the source.
    return dict(stage=stage, tick=tick(cmd), supply=read(SUPPLY, "Items"), selected=read(RECEIVER, "Items"),
                other=read(OTHER, "Items"), ports=read(PIPE, "Ports"), rule=read(PIPE, "BlockFaces"),
                exit=read(EXIT, "Ports"), end=tick(cmd))


def pulse(cmd):
    require(stacks(cmd(f"data get block {SUPPLY} Items")) == [("iron_ingot", 5)]
            and "Test failed" == cmd(f"execute if data block {SUPPLY} Items[{{Slot:0b}}]").strip(),
            "Source is not ready for a pulse")
    start = tick(cmd)
    stock(cmd, SUPPLY, 0, "copper_ingot 64")
    deadline = time.monotonic() + 30
    while "copper_ingot" in cmd(f"data get block {SUPPLY} Items"):
        require(time.monotonic() < deadline, "Pulse still in flight")
        time.sleep(.25)
    return start


def fill(cmd):
    require(stacks(cmd(f"data get block {RECEIVER} Items")) == [("copper_ingot", 64)]
            and "Slot: 0b" in cmd(f"data get block {RECEIVER} Items"), "Expected a single full stack in slot 0")
    for slot in range(1, 27):
        stock(cmd, RECEIVER, slot, "cobblestone 1")


# Expected complete 64-item stacks after each step. No items are consumed.
STEPS = {"initial": (0, 0), "low": (0, 1), "cancelled": (0, 1), "drafts": (0, 1), "changed": (0, 1),
         "high": (1, 1), "full": (1, 1), "fallback": (1, 2)}
PULSES = ("low", "high", "fallback")


def verify(before, row):
    stage = row["stage"]
    selected, other = STEPS[stage]
    copper = [("copper_ingot", 64)]
    filler = [("cobblestone", 1)] * (26 if stage in ("full", "fallback") else 0)
    require(stacks(row["selected"]) == filler + copper * selected and stacks(row["other"]) == copper * other
            and stacks(row["supply"]) == [("iron_ingot", 5)], f"Lost, duplicated or misdirected stock at {stage}")
    expected = before["rule"]
    if stage in ("changed", "high", "full", "fallback"):
        expected = expected.replace("Priority: -1,", "Priority: 1,")
    require(row["rule"] == expected and row["ports"] == before["ports"] and row["exit"] == before["exit"],
            f"Unexpected setting, sibling or cursor at {stage}")


def verify_trial(rows, control=False):
    stages = [k for k in STEPS if not control or k not in ("cancelled", "drafts")]
    require([r["stage"] for r in rows] == stages, "Need exactly one of each settlement in order")
    first = rows[0]
    source = re.search(r"\bnorth: \{([^{}]*)\}", first["ports"])
    require(source and {"ExtractChannel: 4b", "RoundRobin: 0b", "Extract: 1b"}.issubset(source[1].split(", "))
            and first["ports"].count("InsertChannel: 4b") == 1 and "up: {InsertFilter:" in first["ports"]
            and "Priority:" not in first["ports"] and "InsertChannel: 2b" in first["ports"],
            "Need the fixed-order source and second buyer at priority zero")
    require(all(field in first["rule"] for field in ('Arm: "south"', 'Domain: "item"', 'Target: "up"',
                'InsertChannel: 4b', 'Insert: 1b', 'Rule: 3,', 'ExtractChannel: 11b', 'Speed: 3b', 'Priority: -1,'))
            and first["rule"].count("Rule:") == 1
            and all(s.count('id: "minecraft:copper_ingot"') == 1 for s in (first["ports"], first["rule"])),
            "Need the two copper buyers and selected rule 4")
    end = 0
    for row in rows:
        require(("stock" in row) == (row["stage"] in PULSES)
                and end <= row.get("stock", row["tick"]) <= row["tick"] <= row["end"],
                "Missing or overlapping pulse or reading")
        verify(first, row)
        end = row["end"]


def propose(s, *signs):
    click(s, "Edit")
    click(s, "Priority")
    require(not wait(s, "Cancel")["Apply"]["active"], "Unchanged priority should not be applicable")
    for sign in signs:
        click(s, sign)
    wait(s, "Apply")
    frame(s, "proposal")


def edit(writer, peer, checkpoint):
    ui.together(lambda: enter(writer), lambda: enter(peer))
    # A changed channel draft is discarded on switching fields. Cancel never writes.
    click(peer, "Edit")
    click(peer, "+")
    wait(peer, "Apply")
    click(peer, "Priority")
    require(not wait(peer, "Cancel")["Apply"]["active"], "Carried a color into Priority")
    click(peer, "-")
    click(peer, "Cancel")
    wait(peer, "Edit", absent=("Apply", "Cancel"))
    checkpoint("cancelled")
    ui.together(lambda: propose(writer, "+", "+"), lambda: propose(peer, "-"))

    def competing():
        checkpoint("drafts")
        wait(peer, "Apply")

    apply_once(writer, "priority", screen="StationExplorerScreen", guard=competing)

    def refreshed(s):
        wait(s, "Rule 2/3", "Edit", absent=("Apply", "Cancel"))
        frame(s, "receipt")

    ui.together(lambda: refreshed(writer), lambda: refreshed(peer))


def check(cmd, writer, peer, out, control):
    setup(cmd, writer, peer)
    rows = []

    def checkpoint(stage):
        start = pulse(cmd) if stage in PULSES else None
        row = sample(cmd, stage)
        if start is not None:
            row["stock"] = start
        rows.append(row)
        with (out / f"{stage}.json").open("x", encoding="utf-8") as f:
            json.dump(row, f, indent=2)
        verify(rows[0], row)
        outside(cmd, writer, peer)

    checkpoint("initial")
    checkpoint("low")
    if control:
        require("Modified block data" in cmd(f"data modify block {PIPE} BlockFaces[0].Priority set value 1"),
                "Unconfirmed control change")
    else:
        edit(writer, peer, checkpoint)
    checkpoint("changed")
    checkpoint("high")
    fill(cmd)
    checkpoint("full")
    checkpoint("fallback")
    verify_trial(rows, control)
    if not control:
        for s in (writer, peer):
            click(s, "Edit")
            click(s, "Priority")
            require(not wait(s, "Cancel")["Apply"]["active"], "Reopened as an unsaved edit")
            frame(s, "saved")
            click(s, "Cancel")
    with (out / ("control.json" if control else "trial.json")).open("x", encoding="utf-8") as f:
        json.dump(rows, f, indent=2)
    print("192 copper settled.", "Fixture control only." if control else "Inspect both proposals, receipts and readbacks.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("server-dir", "writer", "peer", "evidence"):
        parser.add_argument("--" + key, type=Path, required=True)
    parser.add_argument("--control", action="store_true", help="Set priority by fixture command on the baseline build")
    args = parser.parse_args()
    server = disposable(args.server_dir, "server")
    clients = [disposable(p, "client") for p in (args.writer, args.peer)]
    users = [mc.client_user(p) for p in clients]
    require(all(n and re.fullmatch("[A-Za-z0-9_]{3,16}", n) for n in users)
            and users[0] != users[1], "Need two distinct named clients")
    ops = server / "ops.json"
    require(ops.is_file() and json.loads(ops.read_text(encoding="utf-8")) == [], "No QA operators")
    props = rcon.properties(server)
    require(props.get("level-type", "").replace("\\:", ":") == "minecraft:flat" and props.get("level-seed") == "232",
            "Use a fresh flat QA server with seed 232")
    args.evidence.mkdir(parents=True, exist_ok=False)
    sessions = [ui.Session(p, args.evidence / role, user)
                for p, role, user in zip(clients, ("writer", "peer"), users)]
    connection = rcon.Rcon.for_server(server)
    try:
        check(connection.command, *sessions, args.evidence, args.control)
    finally:
        connection.close()
