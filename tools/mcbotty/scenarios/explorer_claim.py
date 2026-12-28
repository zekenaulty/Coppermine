"""#232 Change a real FTB claim during a clipboard comparison without losing the buyer chunk.

Use the same two disposable clients, new world and observers as explorer_unload.py.
Leave default FTB protection enabled. Use players with fresh personal teams. The peer
creates a one-member party and claims just the buyer's chunk using player commands.
On ambiguous feedback stop and preserve the evidence. Never replay a transaction.
"""
import json
import time

from explorer_unload import (FIELDS, LEASE, PEER_IN, SCREEN, applied_at, apply_once, capture, click, connect,
                             fill_buyer, frame, free_slot, invariant, launch, observe, press, preview,
                             require, rows, sample, select, setup, tick, verify_fixture, verify_stock,
                             verify_trace, wait, watch)

PARTY = "Buyer232"
READ = ("Start", "Rule 2/3", "Supply")
WRITE = ("Edit", "Clipboard")
STAGES = ("baseline", "selected", "claimed", "refused", "read", "private", "visible", "restored",
          "saved", "blocked", "received")


def say(cmd, peer, log, step, command, expected):
    """One player action. Retain only the matching response, never the rest of the chat."""
    if step in ("claim", "release"):
        ownership(cmd, peer, step == "release")
        here = (f"execute in minecraft:overworld positioned {PEER_IN} if entity "
                f"@a[name={peer.name},gamemode=survival,distance=..0.4]")
        require(cmd(here).strip() == "Test passed, count: 1", "Peer is not at the buyer")
    before = tick(cmd)
    mark = peer.chat_mark()
    peer.act(step, "command", command)
    deadline = time.monotonic() + 12
    while not (matches := [line for line in peer.chat_since(mark) if line == expected]):
        require(time.monotonic() < deadline, f"Unconfirmed {step}. Inspect chat, do not repeat the command")
        time.sleep(.2)
    require(len(matches) == 1, f"Duplicate receipt for {step}")
    log.append(dict(step=step, before=before, after=tick(cmd), reply=matches[0]))


def policy(cmd, peer, log, step, mode, prop="interact"):
    key = f"ftbteams party settings ftbchunks:block_{prop}_mode"
    title = f"Block {prop.title()} Mode"
    say(cmd, peer, log, step, f"{key} {mode}", f"Set property {title} to {mode}")
    say(cmd, peer, log, "check-" + step, key, f"{title} = {mode}")


def ownership(cmd, peer, claimed):
    for x in (103, 159, 160):
        info = cmd(f"execute as {peer.name} in minecraft:overworld positioned {x} -59 102 run ftbchunks info").strip()
        if claimed and x == 160:
            require("minecraft:overworld [10, 6]" in info and f"Owner: {PARTY} / " in info
                    and "Force Loaded: false" in info, "Unexpected claim or forced load")
        else:
            require(info == "Chunk not claimed", f"Unexpected owner at x={x}")


def submit(cmd, server, writer, name, change=None):
    event = dict(before=tick(cmd))
    preview(writer, name + "-preview")
    event["preview"] = tick(cmd)
    if change:
        change()

    def guard():
        watch(server, target=True, tracked=True, ticking=True)
        require([r["phase"] for r in rows(writer.game_dir)] == ["load"], "Client buyer changed")
        event["attempt"] = tick(cmd)
        require(event["attempt"] - event["before"] < LEASE, "Expired preview")

    apply_once(writer, name, guard=guard)
    controls = wait(writer, "Back", absent=("Apply", "Cancel"), screen=SCREEN)
    event.update(after=tick(cmd), sent=applied_at(writer, name), received=writer.bridge.game_time())
    frame(writer, name + "-receipt")
    require(all((field in controls) == (change is None) for field in FIELDS), f"Unexpected {name} receipt")
    check_timing(event)
    press(writer, controls["Back"], "back")
    return event


def check_timing(e):
    require(e["before"] <= e["preview"] <= e["attempt"] <= e["after"] < e["before"] + LEASE
            and e["received"] is not None and 0 <= e["received"] - e["sent"] < 100,
            "Unconfirmed or expired Apply")


def verify(trial):
    denied, saved = trial["denied"], trial["saved"]
    check_timing(denied)
    check_timing(saved)
    rows_by_stage = trial["stock"]
    require(tuple(r["stage"] for r in rows_by_stage) == STAGES, "Missing stock reading")
    require(all(a["tick"] <= a["end"] <= b["tick"] <= b["end"] for a, b in zip(rows_by_stage, rows_by_stage[1:])),
            "Inventory checkpoints out of order")
    stock = {row["stage"]: row for row in rows_by_stage}
    verify_fixture(stock["baseline"])
    for row in rows_by_stage[1:]:
        verify_stock(stock["baseline"], row, change_routing=False)
    log = trial["party"]
    expected = ["create", "use", "check-use", "edit", "check-edit", "claim", "hide",
                "check-hide", "show", "check-show", "release", "leave"]
    require([r["step"] for r in log] == expected
            and all(a["before"] <= a["after"] <= b["before"] <= b["after"] for a, b in zip(log, log[1:])),
            "Missing, duplicate or out-of-order party command")
    steps = {r["step"]: r for r in log}
    require(steps["check-edit"]["after"] <= stock["selected"]["tick"] <= stock["selected"]["end"] <= denied["before"]
            and steps["claim"]["reply"] == "Claimed chunks: 1" and steps["release"]["reply"] == "Unclaimed chunks: 1"
            and stock["received"]["end"] <= steps["leave"]["before"], "Unexpected claim lifetime")
    take, release = steps["claim"], steps["release"]
    require(denied["preview"] <= take["before"] <= take["after"] <= stock["claimed"]["tick"]
            <= stock["claimed"]["end"] <= denied["attempt"] <= denied["after"] <= stock["refused"]["tick"]
            and stock["visible"]["end"] <= release["before"] <= release["after"] <= stock["restored"]["tick"]
            <= stock["restored"]["end"] <= saved["before"] <= saved["after"] <= stock["saved"]["tick"],
            "Claim change outside comparison or missing fresh review")
    require(steps["check-use"]["reply"] == steps["check-show"]["reply"] == "Block Interact Mode = public"
            and steps["check-hide"]["reply"] == "Block Interact Mode = private"
            and steps["check-edit"]["reply"] == "Block Edit Mode = private"
            and stock["read"]["end"] <= steps["hide"]["before"] <= steps["check-hide"]["after"]
            <= stock["private"]["tick"] <= steps["show"]["before"] <= steps["check-show"]["after"]
            <= stock["visible"]["tick"], "Unconfirmed inspection controls")
    first, end = stock["selected"]["tick"], stock["received"]["end"]
    samples = verify_trace(trial["server"], trial["client"], first, end)
    require([r["phase"] for r in trial["client"]] == ["load"] and len(samples) == len(trial["server"])
            and all(all(r["state"][k] for k in ("online", "table", "pipe", "target", "tracked", "ticking"))
                    for r in samples), "Claim confounded with a chunk or tracking change")
    delivery = trial["delivery"]
    require(stock["blocked"]["end"] <= delivery["opened"] <= delivery["visible"] <= delivery["clicked"]
            <= delivery["arrived"] < delivery["opened"] + 100 <= delivery["checked"] <= stock["received"]["tick"],
            "Delivery outside reading")


def personal(cmd, player):
    require(f"{player.name} [player]" in cmd(f"execute as {player.name} run ftbteams info"),
            "Expected a fresh personal team")


def run(cmd, server, writer, peer, out):
    for player in (writer, peer):
        personal(cmd, player)
    setup(cmd, writer, peer)
    ownership(cmd, peer, False)
    require(cmd("execute if block 160 -59 102 #ftbchunks:interact_whitelist").strip() == "Test failed",
            "Whitelisted buyer")
    baseline = sample(cmd, "baseline")
    verify_fixture(baseline)
    require('Arm: "east"' in baseline["rule"] and "Priority: 7," in baseline["rule"], "Wrong terminal rule")
    stock, log = [baseline], []

    def record(stage):
        row = sample(cmd, stage)
        verify_stock(baseline, row, change_routing=False)
        invariant(cmd, writer, peer)
        stock.append(row)
        with (out / (stage + ".json")).open("x", encoding="utf-8") as f:
            json.dump(row, f, indent=2)

    say(cmd, peer, log, "create", f"ftbteams party create {PARTY}", f"<System @{PARTY}> {peer.name} has joined your party!")
    policy(cmd, peer, log, "use", "public")
    policy(cmd, peer, log, "edit", "private", prop="edit")
    select(cmd, server, writer, "buyer")
    watch(server, tracked=True, target=True, ticking=True)
    record("selected")

    def take():
        say(cmd, peer, log, "claim", "ftbchunks claim 0", "Claimed chunks: 1")
        ownership(cmd, peer, True)
        record("claimed")

    denied = submit(cmd, server, writer, "claim", take)
    wait(writer, *READ, absent=WRITE)
    frame(writer, "read-only")
    ownership(cmd, peer, True)
    record("refused")
    observe(cmd, lambda act: act(writer), "read", out)
    capture(writer, "read")
    wait(writer, *READ, absent=WRITE)
    record("read")

    # Private interaction removes the receiver. The continuation falls back to its
    # pivot, and the previous card now wraps to the terminal conduit.
    policy(cmd, peer, log, "hide", "private")
    hidden = (*WRITE, "Supply", "Rule 1/3", "Rule 2/3", "Rule 3/3")
    wait(writer, "Start", "E", absent=hidden)
    click(writer, "<")
    click(writer, "E")
    wait(writer, "Start", absent=hidden)
    frame(writer, "boundary")
    ownership(cmd, peer, True)
    record("private")

    policy(cmd, peer, log, "show", "public")
    wait(writer, "Start", "Rule 1/3", "Supply", absent=WRITE)
    click(writer, "<")
    wait(writer, "Rule 1/3", "Supply", absent=WRITE)
    click(writer, "Rule 1/3")
    wait(writer, *READ, absent=WRITE)
    frame(writer, "visible")
    ownership(cmd, peer, True)
    record("visible")

    say(cmd, peer, log, "release", "ftbchunks unclaim 0", "Unclaimed chunks: 1")
    ownership(cmd, peer, False)
    wait(writer, *READ, *WRITE)
    frame(writer, "restored")
    record("restored")
    saved = submit(cmd, server, writer, "fresh")
    wait(writer, *READ, *WRITE)
    record("saved")
    fill_buyer(cmd, peer)
    connect(writer)
    observe(cmd, lambda act: act(writer), "full", out)
    capture(writer, "blocked")
    record("blocked")
    delivery = free_slot(cmd, writer, peer)
    capture(writer, "received")
    record("received")
    require("Found 1 matching item(s)" in cmd(f"clear {peer.name} minecraft:cobblestone 0"), "Missing filler")
    require(peer.screen_class().endswith("ContainerScreen"), "Check peer screen before leaving party")
    peer.act("shut-barrel", "raw-key", "key.keyboard.escape", "click")
    time.sleep(1)
    require(not peer.screen_class(), "Unexpected peer menu")
    ownership(cmd, peer, False)
    say(cmd, peer, log, "leave", "ftbteams party leave", f"<System @{PARTY}> Player {peer.name} left your party!")

    personal(cmd, peer)

    # Include a heartbeat on either side so that a quiet trace is distinguishable
    # from an observer that stopped before the final receipt.
    deadline = time.monotonic() + 15
    while (trace := rows(server))[-1]["tick"] < stock[-1]["end"]:
        require(time.monotonic() < deadline, "No final heartbeat")
        time.sleep(.25)
    trial = dict(denied=denied, saved=saved, stock=stock, party=log, delivery=delivery,
                 server=[r for r in trace if r["tick"] >= stock[1]["tick"] - 40], client=rows(writer.game_dir))
    with (out / "trial.json").open("x", encoding="utf-8") as f:
        json.dump(trial, f, indent=2)
    verify(trial)
    print("Verified claim boundaries and delivery. Check the rendered receipts, private boundary and Supply readings.")


if __name__ == "__main__":
    launch(run, __doc__)
