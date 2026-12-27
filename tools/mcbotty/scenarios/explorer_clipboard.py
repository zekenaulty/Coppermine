"""#232 Select only Priority from a held Omni-Tool after a competing channel edit.

python3 -B tools/mcbotty/scenarios/explorer_clipboard.py --server-dir runs/qa-server-NAME \
  --writer runs/qa-client-A --peer runs/qa-client-B --evidence NEW_DIR

Use a fresh flat loopback QA server, seed 232, Peaceful, Normal industry and no operators.
Join only two English Survival clients at 960×720 and GUI scales 2 and 3 respectively.
Close all screens, empty hotbar slot 8 and offhand, remove copper and iron ingots and
leave other RCON readers idle. The Supply fixture builds a U and teleports both players.
RCON supplies both offhand clips. Test the local Copy control separately.
Inspect the preview and result frames for values and the stale warning. Never retry Apply.
"""
import argparse
import json
import re
from pathlib import Path

from explorer_supply import (click, disposable, enter, frame, mc, outside, rcon, require,
                             sample, setup, tick, ui, verify_fixture, wait)

SCREEN = "StationClipboardScreen"
FIELDS = ("Priority", "Routing", "Self-feed", "Control")
LEASE = 1200
# The barrel's north side sees the terminal's SOUTH arm. Rule 2/3 is the second
# visible entry, stored as Rule 3 (Items rule 4). The gold sample is a ghost.
CLIP = ('{scope:"face_domain",face:"south",domain:"item",ports:{item:{south:['
        '{Target:"north",Rule:0,Insert:1b,Extract:0b,InsertChannel:8b},'
        '{Target:"up",Rule:3,Insert:1b,Extract:1b,InsertChannel:5b,ExtractChannel:9b,'
        'Priority:31,Speed:2b,Control:"WITH_SIGNAL",SignalChannel:6b,SelfFeed:1b,RoundRobin:0b,'
        'InsertFilter:{Items:[{id:"minecraft:gold_ingot",count:1,Slot:0b}]}}]}}}')


def held(cmd, name):
    slot = ('{Slot:-106b,id:"coppermine:omni_tool",components:{"coppermine:conduit_clip":' + CLIP + '}}')
    require("Test passed" in cmd(f"execute if data entity {name} Inventory[{slot}]"),
            f"Missing or changed offhand clipboard on {name}")


def press(session, widget, step):
    require(widget.get("active"), f"Disabled {step}")
    session.act(step, "mouse", "click", "--x", widget["x"] + widget["width"] // 2,
                "--y", widget["y"] + widget["height"] // 2)


def preview(session, label):
    wait(session, "Rule 2/3", "Clipboard")
    click(session, "Clipboard")
    controls = wait(session, *FIELDS, "Cancel", screen=SCREEN)
    require("Apply" in controls and not controls["Apply"].get("active"), "Expected no fields selected")
    press(session, controls["Priority"], "priority")
    wait(session, *FIELDS, "Apply", "Cancel", screen=SCREEN)
    frame(session, label)


def apply_once(session, label, screen=SCREEN, *, guard=None):
    button = wait(session, "Apply", screen=screen)["Apply"]
    if guard:
        guard()
    (session.bridge.evidence / (label + ".attempt")).touch(exist_ok=False)
    press(session, button, label + "-apply")


def applied_at(session, label):
    log = session.bridge.evidence / "actions.jsonl"
    rows = [json.loads(line) for line in log.read_text(encoding="utf-8").splitlines()]
    actions = [row for row in rows if row.get("step") == label + "-apply"]
    require(len(actions) == 1, "Expected a single Apply. Inspect the ledger and do not retry.")
    row = actions[0]
    reply, sent = row.get("reply") or {}, row.get("game_time_before")
    require(row.get("cmd") == "mouse" and row.get("status") == 200 and reply.get("action") == "click"
            and reply.get("handled") and (reply.get("screen") or "").endswith(SCREEN) and type(sent) is int,
            "Missing Apply click or timestamp. Inspect the ledger and do not retry.")
    return sent


def receipt(session, label, *, success=False, observe=None):
    controls = wait(session, "Back", absent=("Apply", "Cancel"), screen=SCREEN)
    if observe:
        observe()
    frame(session, label)
    # The success view keeps the comparison. All refusals hide it.
    require(all((field in controls) == success for field in FIELDS), f"Inspect the {label} result before continuing")
    press(session, controls["Back"], "back")
    wait(session, "Rule 2/3", "Clipboard")


def verify(before, row, channel, priority):
    rule = before["rule"].replace("InsertChannel: 3b", f"InsertChannel: {channel}b")
    rule = re.sub(r"Priority: 7(?=[,}])", f"Priority: {priority}", rule)
    require(row["rule"] == rule and all(row[k] == before[k] for k in ("ports", "exit", "supply", "receiver")),
            f"Unexpected settings or inventory at {row['stage']}. Inspect both clients before continuing.")


def check(cmd, writer, peer, out):
    setup(cmd, writer, peer)
    before = sample(cmd, out, "baseline")
    verify_fixture(before)
    require(len(re.findall(r"Priority: 7(?=[,}])", before["rule"])) == 1 and "SignalChannel:" not in before["rule"]
            and all(field in before["rule"] for field in ('Arm: "south"', 'Domain: "item"', 'Target: "up"',
                    'ExtractChannel: 11b', 'Speed: 3b', 'InsertFilter:', 'id: "minecraft:copper_ingot"')),
            "Expected the filtered south rule with priority 7")
    for session in (writer, peer):
        name = session.name
        cmd(f"execute unless data entity {name} Inventory[{{Slot:-106b}}] run item replace entity {name} "
            f"weapon.offhand with coppermine:omni_tool[coppermine:conduit_clip={CLIP}]")
        held(cmd, name)

    def checkpoint(name, channel=3, priority=7):
        verify(before, sample(cmd, out, name), channel, priority)
        for session in (writer, peer):
            held(cmd, session.name)
        outside(cmd, writer, peer)

    ui.together(lambda: enter(writer), lambda: enter(peer))
    preview(peer, "cancel-preview")
    press(peer, wait(peer, "Cancel", screen=SCREEN)["Cancel"], "cancel")
    wait(peer, "Rule 2/3", "Edit")
    checkpoint("cancelled")

    click(peer, "Edit")
    click(peer, "-")
    wait(peer, "Apply")
    frame(peer, "proposal")
    # Include the entire writer preview and response in the bracket. If it spans
    # the lease, expiry could explain the refusal even without a competing edit.
    opened = tick(cmd)

    def within_lease():
        require(opened <= tick(cmd) < opened + LEASE, "Inconclusive contest. Inspect settlement before continuing.")

    preview(writer, "contested-preview")
    verify(before, sample(cmd, out, "staged"), 3, 7)
    wait(writer, "Apply", screen=SCREEN)
    apply_once(peer, "channel", "StationExplorerScreen", guard=within_lease)
    wait(peer, "Rule 2/3", "Edit", absent=("Apply",))
    verify(before, sample(cmd, out, "channel"), 2, 7)
    apply_once(writer, "stale", guard=within_lease)

    def record_result():
        # A timed-out write can also show Back. Stop before a fresh preview if
        # the result took long enough to hit the client's 100-tick timeout.
        received, end = writer.bridge.game_time(), tick(cmd)
        # Polling for a button on a slow renderer can take seconds. McBotty already
        # records the clock immediately before sending the actual mouse action.
        sent = applied_at(writer, "stale")
        window = dict(server_before_preview=opened, server_after_response=end, lease=LEASE,
                      client_before_apply=sent, client_after_response=received)
        with (out / "contest.json").open("x", encoding="utf-8") as stream:
            json.dump(window, stream, indent=2)
        if not (opened <= end < opened + LEASE and received is not None and sent <= received < sent + 100):
            frame(writer, "uncertain")
            raise SystemExit("Ambiguous contest timing. Inspect the ledger and do not retry Apply.")

    receipt(writer, "refused", observe=record_result)
    checkpoint("refused", 2)

    preview(writer, "fresh-preview")
    apply_once(writer, "priority")
    receipt(writer, "saved", success=True)
    checkpoint("saved", 2, 31)
    print("Peer channel 2 retained. Only priority changed from 7 to 31. Inspect both previews and receipts.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("server-dir", "writer", "peer", "evidence"):
        parser.add_argument("--" + key, type=Path, required=True)
    args = parser.parse_args()
    server = disposable(args.server_dir, "server")
    clients = [disposable(p, "client") for p in (args.writer, args.peer)]
    users = [mc.client_user(p) for p in clients]
    require(all(n and re.fullmatch("[A-Za-z0-9_]{1,16}", n) for n in users)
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
        check(connection.command, *sessions, args.evidence)
    finally:
        connection.close()
