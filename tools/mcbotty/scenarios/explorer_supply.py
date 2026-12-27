"""#232 Machine 33 · Compare a channel mismatch and a full extraction budget with two viewers.

python3 tools/mcbotty/scenarios/explorer_supply.py --server-dir runs/qa-server-NAME \
    --writer runs/qa-client-A --peer runs/qa-client-B --evidence NEW_DIR

Use a fresh McBotty flat server, seed 232, Peaceful, Industry normal, with only the named English
clients joined in Survival and no operators. Use 960x720, writer at GUI 2, peer at GUI 3. Close all screens and
empty hotbar slot 8 and the offhand. The fixture teleports both players and builds into air.
It leaves the assembly intact and restores the peer to Survival. Leave other RCON readers idle.

Inspect the saved frames for the actual colors, warnings and drawn readings. Expect zero here
on mismatched channels, then 320 items over 100 ticks, 5/5 full pulls and zero elsewhere.
With --check-shared the script then adds a duplicate extraction rule by command and leaves it
installed. Inspect Source 2/2 for five deferred pulls, no allowance and no stock or route claims.
The two displays can start on different ticks. Never add their counts or use frame time as TPS.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client as mc  # noqa: E402
import mcbotty  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402
from explorer_edit import click, frame, require, stacks, verify_fixture, verify_settings  # noqa: E402

SUPPLY, RECEIVER, PIPE = "40 -59 35", "40 -59 37", "40 -59 36"
CONDUIT = "coppermine:copperline_conduit"
# The unmodified north port schedules one 64-item pull each (gameTime + BlockPos.asLong()) % 20 == 0.
PHASE = ((40 << 38) | (36 << 12) | (-59 & 4095)) % 20


def disposable(path, kind):
    folder = path.resolve()
    require(folder.parent.name == "runs" and re.fullmatch(rf"qa-{kind}-[a-z0-9-]+", folder.name)
            and (folder / mc.MARKER).is_file(), f"Need a marked McBotty {kind} folder")
    return folder


def guard(s, scale, cmd):
    status = s.status()
    window = status["window"]
    require(status.get("in_world") and not s.screen_class() and s.state()["player"]["name"] == s.name,
            "Join with both named clients and close their screens first")
    require((window["width"], window["height"], window["gui_scale"]) == (960, 720, scale),
            f"{s.name} needs 960x720 at GUI scale {scale}")
    require("Test passed" in cmd(f"execute if entity @a[name={s.name},gamemode=survival]")
            and "minecraft:overworld" in cmd(f"data get entity {s.name} Dimension"), "Need Survival in the Overworld")
    bag = cmd(f"data get entity {s.name} Inventory")
    require("following entity data" in bag and not re.search(r"Slot: (7|-106)b|copper_ingot|iron_ingot", bag),
            f"Empty hotbar slot 8, offhand and ingots on {s.name}")


def setup(cmd, writer, peer):
    names = re.search(r"There are 2 .*: (.+)", cmd("list"))
    require(names and set(names[1].strip().split(", ")) == {writer.name, peer.name}, "Reserve exactly two QA players")
    require("peaceful" in cmd("difficulty").lower() and "normal" in cmd("coppermine difficulty").lower(),
            "Use Peaceful and the Normal industry profile")
    guard(writer, 2, cmd)
    guard(peer, 3, cmd)

    def aim():
        for s, x in ((writer, "40.13"), (peer, "40.87")):
            cmd(f"tp {s.name} {x} -59 43.5 180 22")

    aim()
    time.sleep(2)
    require("Test passed" in cmd("execute if blocks 37 -60 32 55 -58 46 37 300 32 all"),
            "Need a clear, loaded site on the new flat world")
    require("filled 285" in cmd("fill 37 -60 32 55 -60 46 minecraft:smooth_stone keep"), "Incomplete platform")
    aim()
    # The U has 30 conduits. The north barrel fits the first 32 nodes. Its south peer needs Follow.
    for pos, block in (("40 -59 40", "coppermine:project_table[facing=south]"),
                       (SUPPLY, "minecraft:barrel"), (RECEIVER, "minecraft:barrel"),
                       ("41 -59 40", CONDUIT + "{Ports:{item:{west:{Insert:1b,InsertChannel:12b}}}}")):
        require("Changed the block" in cmd(f"setblock {pos} {block} keep"), f"Blocked site at {pos}")
    for span, size in (("42 -59 40 53 -59 40", 12), ("53 -59 39 53 -59 36", 4), ("52 -59 36 41 -59 36", 12)):
        require(f"filled {size}" in cmd(f"fill {span} {CONDUIT} keep"), f"Blocked route at {span}")
    rules = ('{Ports:{item:{north:{Extract:1b,ExtractChannel:4b,RoundRobin:0b},south:{Insert:1b,InsertChannel:2b}}},'
             'BlockFaces:[{Arm:"south",Domain:"item",Target:"up",Rule:3,Insert:1b,InsertChannel:3b,Extract:1b,'
             'ExtractChannel:11b,Priority:7,Speed:3b,InsertFilter:{Items:[{id:"minecraft:copper_ingot",count:1,Slot:0b}]}}]}')
    require("Changed the block" in cmd(f"setblock {PIPE} {CONDUIT}{rules} keep"), "Missing terminal conduit")
    for slot, contents in enumerate(("copper_ingot 12", "iron_ingot 5")):
        require("Replaced a slot" in cmd(f"item replace block {SUPPLY} container.{slot} with minecraft:{contents}"),
                "Could not seed the new barrel")


def tick(cmd):
    return int(cmd("time query gametime").strip().split()[-1])


def outside(cmd, writer, peer):
    for s in (writer, peer):
        bag = cmd(f"data get entity {s.name} Inventory")
        require("following entity data" in bag and not re.search("copper_ingot|iron_ingot", bag),
                f"Check the inventory on {s.name}")
    table = cmd("data get block 40 -59 40")
    require("coppermine:project_table" in table and not re.search("copper_ingot|iron_ingot", table),
            "Check for stray stock in the station")
    for metal in ("copper_ingot", "iron_ingot"):
        selector = '@e[type=item,distance=..18,nbt={Item:{id:"minecraft:' + metal + '"}}]'
        require(cmd("execute positioned 46 -59 39 if entity " + selector).strip() == "Test failed",
                f"Loose {metal} or unexpected entity response")


def sample(cmd, out, label):
    def read(pos, tag):
        reply = cmd(f"data get block {pos} {tag}").strip()
        prefix = pos.replace(" ", ", ") + " has the following block data: "
        require(reply.startswith(prefix), f"Unexpected {pos} {tag} read")
        return reply[len(prefix):]

    # Reject torn reads. Read both barrels and all settings between scheduled pulls.
    deadline = time.monotonic() + 45
    while time.monotonic() < deadline:
        start = tick(cmd)
        if 2 <= (start + PHASE) % 20 <= 10:
            row = dict(stage=label, tick=start, supply=read(SUPPLY, "Items"), receiver=read(RECEIVER, "Items"),
                       ports=read(PIPE, "Ports"), rule=read(PIPE, "BlockFaces"), exit=read("41 -59 40", "Ports"),
                       end=tick(cmd))
            if (start + PHASE) % 20 + row["end"] - start < 19:
                with (out / f"{label}.json").open("x", encoding="utf-8") as f:
                    json.dump(row, f, indent=2)
                print("Sample", label, start, row["end"])
                return row
        time.sleep(.15)
    raise SystemExit("Could not sample between scheduled pulls")


def verify(before, row, deliveries, extra=0):
    verify_settings(before, row, changed=deliveries > 0)
    if not deliveries:
        require(row["supply"] == before["supply"] and row["receiver"] == before["receiver"],
                "Barrel contents changed before Apply")
    moved = 12 + (deliveries - 1) * 64 if deliveries else 0
    supply = stacks(row["supply"])
    receiver = stacks(row["receiver"])
    expected = 12 + extra * 64 - moved
    require([(item, n) for item, n in supply if item != "copper_ingot"] == [("iron_ingot", 5)]
            and all(item == "copper_ingot" for item, _ in receiver)
            and sum(n for item, n in supply if item == "copper_ingot") == expected
            and sum(n for _, n in receiver) == moved, f"Inventory mismatch at {row['stage']}")


def wait(s, *active, absent=(), screen="StationExplorerScreen"):
    deadline = time.monotonic() + 50
    while time.monotonic() < deadline:
        state = s.screen()
        labels = {mcbotty.label_of(w): w for _, w in mcbotty.walk(state) if w.get("visible") and w.get("width")}
        if ((state.get("class") or "").endswith(screen) and all(labels.get(k, {}).get("active") for k in active)
                and not any(k in labels for k in absent)):
            return labels
        time.sleep(.45)
    raise SystemExit(f"{s.name} expected active {active}, absent {absent}, found {list(labels)[:32]}")


def enter(s):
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
    click(s, "<")  # Previous from the pivot wraps to the south barrel.
    wait(s, "Rule 1/3")
    click(s, "Rule 1/3")
    wait(s, "Rule 2/3", "Edit", "Supply")
    frame(s, "receiver")


def observe(cmd, both, stage, out, sources=1):
    def open_panel(s):
        click(s, "Supply")
        buttons = wait(s, "Counts", "Again", "Settings", absent=("Edit", "Apply"))
        require(f"Source 1/{sources}" in buttons, f"Expected {sources} source rules")

    start = tick(cmd)
    both(open_panel)
    ready = tick(cmd)
    deadline = time.monotonic() + 90
    while (end := tick(cmd)) < ready + 130:
        require(time.monotonic() < deadline, "Server did not advance the observation window")
        time.sleep(.5)
    with (out / f"{stage}-window.json").open("x", encoding="utf-8") as f:
        json.dump(dict(before_clicks=start, both_showing_sources=ready, before_frames=end), f, indent=2)
    print(stage, "both reports started by tick", ready)


def capture(s, stage):
    frame(s, stage)
    click(s, "Counts")
    wait(s, "Summary")
    frame(s, stage + "-counts")
    click(s, "Settings")
    wait(s, "Rule 2/3", "Supply")


def verify_copy(drained, copied):
    require(all(drained[k] == copied[k] for k in ("ports", "exit", "supply", "receiver")),
            "Stock or primary settings changed while adding the duplicate")
    # The serializer may place north before or after south. Match the whole original rule,
    # including its nested item filter, then check the second, flat rule field by field.
    old = re.escape(drained["rule"][1:-1])
    match = re.fullmatch(r"\[(?:" + old + r", (\{[^{}]*\})|(\{[^{}]*\}), " + old + r")\]", copied["rule"])
    require(match, "Expected the original rule and one new copy")
    fields = (match[1] or match[2])[1:-1].split(", ")
    require(sorted(fields) == sorted(['Arm: "north"', 'Domain: "item"', 'Target: "south"', "Rule: 1", "Extract: 1b",
                                      "Insert: 0b", "ExtractChannel: 4b", "RoundRobin: 0b"]), "Wrong duplicate rule")


def shared_arm(cmd, both, out, drained):
    duplicate = ('{Arm:"north",Domain:"item",Target:"south",Rule:1,'
                 'Extract:1b,ExtractChannel:4b,RoundRobin:0b}')
    require("Modified block data" in cmd(f"data modify block {PIPE} BlockFaces append value {duplicate}"),
            "Could not add a second extraction rule")
    start = sample(cmd, out, "copy")
    verify_copy(drained, start)
    # A changed rule set invalidates the old page. Allow two normal refresh periods.
    deadline = time.monotonic() + 45
    while tick(cmd) < start["end"] + 40:
        require(time.monotonic() < deadline, "No refresh after adding the duplicate")
        time.sleep(.5)
    both(lambda s: wait(s, "Edit", "Supply", "Rule 2/3"))
    observe(cmd, both, "shared", out, sources=2)

    def inspect(s):
        frame(s, "primary")
        click(s, "Source 1/2")
        wait(s, "Source 2/2", "Counts")
        capture(s, "deferred")

    both(inspect)
    verify_copy(drained, sample(cmd, out, "aftercopy"))
    print("Inventories and settings preserved. Check both copies for five deferrals and no offers.")


def peer_mode(cmd, name, mode):
    cmd(f"gamemode {mode} {name}")
    require("Test passed" in cmd(f"execute if entity @a[name={name},gamemode={mode}]"),
            f"Server did not confirm {mode} for {name}")
    print("Server confirmed peer mode", mode)


def check(cmd, writer, peer, out, check_shared=False):
    def both(action):
        ui.together(lambda: action(writer), lambda: action(peer))

    setup(cmd, writer, peer)
    before = sample(cmd, out, "baseline")
    verify_fixture(before)
    outside(cmd, writer, peer)
    both(enter)
    try:
        peer_mode(cmd, peer.name, "adventure")
        wait(peer, "Supply", "Rule 2/3", absent=("Edit", "Apply"))
        observe(cmd, both, "mismatch", out)
        both(lambda s: capture(s, "mismatch"))
        click(writer, "Edit")
        require(not wait(writer, "Cancel")["Apply"]["active"], "No-op Apply enabled")
        click(writer, "+")
        wait(writer, "Apply")
        frame(writer, "proposal")
        verify(before, sample(cmd, out, "staged"), 0)
        click(writer, "Apply")  # One write. Never retry if the reply is uncertain.
        wait(writer, "Supply", "Edit", "Rule 2/3", absent=("Apply",))
        wait(peer, "Supply", "Rule 2/3", absent=("Edit", "Apply"))
        # Widget labels on a read-only peer can already match before the writer commits.
        # Wait for the server transfer first. Give the peer two refresh periods and retain
        # the frames for a visual check of the displayed channel on each client.
        deadline = time.monotonic() + 45
        while stacks(cmd(f"data get block {RECEIVER} Items")) != [("copper_ingot", 12)]:
            require(time.monotonic() < deadline, "No confirmed transfer. Do not retry Apply.")
            time.sleep(.5)
        ready = tick(cmd) + 40
        while tick(cmd) < ready:
            require(time.monotonic() < deadline, "Server did not advance after Apply")
            time.sleep(.5)
        both(lambda s: frame(s, "saved"))
        saved = sample(cmd, out, "saved")
        verify(before, saved, 1)
        require("Slot: 1b" in saved["supply"] and saved["supply"].count("Slot:") == 1, "Reserve the iron slot")

        # Only fill the now-empty slots in the source. The receiver has room for all 1,676 copper.
        for slot in (0, *range(2, 27)):
            require("Replaced a slot" in cmd(f"item replace block {SUPPLY} container.{slot} with minecraft:copper_ingot 64"),
                    f"Could not restock slot {slot}")
        start = sample(cmd, out, "loaded")
        batches = 26 - sum(1 for item, _ in stacks(start["supply"]) if item == "copper_ingot")
        verify(before, start, 1 + batches, 26)
        observe(cmd, both, "budget", out)
        end = sample(cmd, out, "observed")
        pulls = (end["tick"] + PHASE) // 20 - (start["tick"] + PHASE) // 20
        both(lambda s: capture(s, "budget"))
        require(5 <= pulls < 26 - batches, "Observation bracket exhausted stock. Inspect frames before drawing conclusions.")
        verify(before, end, 1 + batches + pulls, 26)
        print(f"All {pulls} scheduled pulls in the bracket moved 64 items. Check both 100-tick panels for 320.")
    finally:
        peer_mode(cmd, peer.name, "survival")
    wait(peer, "Edit", "Supply")
    deadline = time.monotonic() + 60
    while "copper_ingot" in cmd(f"data get block {SUPPLY} Items"):
        require(time.monotonic() < deadline, "Surplus did not drain")
        time.sleep(1)
    drained = sample(cmd, out, "drained")
    verify(before, drained, 27, 26)
    if check_shared:
        shared_arm(cmd, both, out, drained)
    outside(cmd, writer, peer)
    print("One channel changed. 1,676 copper delivered and five iron retained. Inspect both sets of frames.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("server-dir", "writer", "peer", "evidence"):
        parser.add_argument("--" + key, type=Path, required=True)
    parser.add_argument("--check-shared", action="store_true",
                        help="After drain, add a duplicate north rule and capture both sources")
    args = parser.parse_args()
    server = disposable(args.server_dir, "server")
    folders = [disposable(p, "client") for p in (args.writer, args.peer)]
    users = [mc.client_user(p) for p in folders]
    require(all(users) and users[0] != users[1], "Prepare two distinct named clients")
    ops = server / "ops.json"
    require(ops.is_file() and json.loads(ops.read_text(encoding="utf-8")) == [], "Use a QA server without operators")
    props = rcon.properties(server)
    require(props.get("level-type", "").replace("\\:", ":") == "minecraft:flat" and props.get("level-seed") == "232",
            "Use a fresh flat QA server with seed 232")
    args.evidence.mkdir(parents=True, exist_ok=False)
    sessions = [ui.Session(p, args.evidence / role, user)
                for p, role, user in zip(folders, ("writer", "peer"), users)]
    connection = rcon.Rcon.for_server(server)
    try:
        check(connection.command, *sessions, args.evidence, args.check_shared)
    finally:
        connection.close()
