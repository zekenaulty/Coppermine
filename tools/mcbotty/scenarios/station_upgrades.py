"""#641 Compare two station orders, a cut link, real chunk unload and optional recovery after a clean stop.

Use an unused McBotty flat world, seed 641, Normal industry, Peaceful and no operators.
Join exactly two English Survival clients at 960×720, GUI scales 2 and 3 respectively.
Close all screens, clear hotbar slot 8 and offhand and leave one main slot free. The test
requires no prior stages or ingots, exclusive RCON and no other players. It teleports
both players, creates a new physical branch and gives each player 60 plain stages.

Supply --server-dir, --writer, --peer and a new --evidence directory. --stop-during-order
marks the world in command storage and stops the QA server during an order. Restart it,
rejoin both players and pass --resume with the same four paths. Include --cycle with
--resume to return all stages, install every active key once and return those 50 from
the other station. Both clients must keep the same session names and paths. Inspect
the preview and receipt frames to verify scope and skipped counts. Never retry a payment
after a failure. Inspect the server ledger and client frames before further work.
"""
import argparse
import json
import re
import secrets
import time
from contextlib import contextmanager
from concurrent.futures import ThreadPoolExecutor
from threading import Barrier
from pathlib import Path

from explorer_supply import CONDUIT, disposable, frame, guard, mc, mcbotty, rcon, require, tick, ui, wait

PART = "coppermine:mill_gear_stage"
TABLE, REFINERY = "103 -59 136", "105 -59 136"
HOSTS = {TABLE: "coppermine:project_table", REFINERY: "coppermine:advanced_refinery"}
LENGTH, GAP = 40, 20
# West arm of each named pipe. The first three rules contain one deliberate alias.
PULLS = {1: (3, 3, 11), **{i: tuple(range(12)) for i in (7, 15, 28, 39)}}
ACTIVE = tuple(f"{i}:{c}" for i, colors in PULLS.items() for c in dict.fromkeys(colors))
FIRST, DORMANT = "1:3", "39:14"
KEYS = frozenset((*ACTIVE, DORMANT))
ROOT = "{Ports:{item:{west:{Insert:1b,InsertChannel:15b},east:{Insert:1b,InsertChannel:15b}}}}"


def pipe(i):
    return f"104 -59 {136 - i}"


def barrel(i):
    return f"103 -59 {136 - i}"


def source(i):
    """Primary rule 0 and up to eleven rules on the barrel's east face, all enabled."""
    def pull(color):
        return f'Extract:1b,ExtractChannel:{color}b,Control:"ALWAYS"'

    first, *others = PULLS[i]
    faces = ['{Domain:"item",Arm:"west",Target:"east",Rule:' + str(n) + "," + pull(color) + "}"
             for n, color in enumerate(others, 1)]
    tag = "{Ports:{item:{west:{" + pull(first) + "}}},BlockFaces:[" + ",".join(faces) + "]"
    if i == LENGTH - 1:
        # One already-paid, unconfigured red item channel. No fluid or energy stages.
        counts = ",".join("1B" if n == 14 else "0B" for n in range(33))
        tag += ",ExtractionStages:{west:[B;" + counts + "]}"
    return CONDUIT + tag + "}"


def _block(cmd, pos, block):
    text = cmd(f"data get block {pos}").strip()
    prefix = pos.replace(" ", ", ") + " has the following block data: "
    require(text.startswith(prefix) and text.endswith("}") and f'id: "{block}"' in text,
            f"Missing, truncated or wrong {pos} {block}: {text[:120]}")
    return text[len(prefix):]


def _hardware(i, raw):
    """Read every paid byte, rejecting unplanned arms, domains, malformed widths and invalid tiers."""
    if "ExtractionStages" not in raw:
        return {}
    match = re.search(r"\bExtractionStages:\s*\{west:\s*\[B;\s*([0-4][Bb](?:,\s*[0-4][Bb]){32})\]\}", raw)
    require(match and raw.count("ExtractionStages") == 1, f"Unexpected hardware on pipe {i}")
    stages = {f"{i}:{color}": int(value) for color, value in enumerate(re.findall(r"([0-4])[Bb]", match[1]))
              if value != "0"}
    require(stages and stages.keys() <= KEYS, f"Unknown or empty paid contact on pipe {i}: {stages}")
    return stages


def _settings(i, raw):
    # These fixtures have only flat item rules. RecentService may be an integer array.
    ports = re.search(r"\bPorts: (\{(?:[^{}]|\{(?:[^{}]|\{[^{}]*\})*\})*\})", raw)
    extra = re.search(r"\bBlockFaces: (\[(?:\{[^{}]*\}(?:, )?)*\])", raw)
    require(ports and bool(extra) == ("BlockFaces:" in raw), f"Unreadable settings on pipe {i}")
    if i == 0:
        root = re.fullmatch(r"\{item: \{(\w+): \{([^{}]+)\}, (\w+): \{([^{}]+)\}\}\}", ports[1])
        require(not extra and root and {root[1], root[3]} == {"east", "west"}
                and all({"InsertChannel: 15b", "Insert: 1b"} <= set(rule.split(", ")) for rule in (root[2], root[4])),
                "Missing station connections")
    elif i in PULLS:
        west = re.fullmatch(r"\{item: \{west: \{([^{}]+)\}\}\}", ports[1])
        require(west and extra, f"Missing extraction port on pipe {i}")
        rules = [west[1], *re.findall(r"\{([^{}]+)\}", extra[1])]
        require(len(rules) == len(PULLS[i]), f"Wrong rule count on pipe {i}")
        for n, (rule, color) in enumerate(zip(rules, PULLS[i])):
            fields = set(rule.split(", "))
            channel = re.search(r"\bExtractChannel: (\d+)b", rule)
            require({"Extract: 1b", 'Control: "ALWAYS"'} <= fields
                    and (int(channel[1]) if channel else 0) == color
                    and (not n or {'Arm: "west"', 'Domain: "item"', 'Target: "east"', f"Rule: {n}"} <= fields),
                    f"Wrong extraction settings on pipe {i} rule {n}")
    else:
        require(ports[1] == "{}" and not extra, f"Unexpected configuration on transit pipe {i}")
    return [ports[1], extra[1] if extra else "[]"]


def _inventory(cmd, name):
    data = cmd(f"data get entity {name} Inventory").strip()
    require("has the following entity data: [" in data and data.endswith("]"), f"Invalid inventory for {name}")
    return data


def _units(data):
    entries = [s for s in re.findall(r"\{([^{}]+)\}", data) if f'id: "{PART}"' in s]
    require(len(entries) == data.count(PART), "Unexpected nested or decorated stage")
    count = 0
    for s in entries:
        slot, amount = re.search(r"\bSlot: (\d+)b", s), re.search(r"\bcount: (\d+)\b", s)
        require(len(s.split(", ")) == 3 and slot and int(slot[1]) < 36 and amount and 1 <= int(amount[1]) <= 64,
                "Expected plain stages in main inventory or hotbar only")
        count += int(amount[1])
    return count


def _balance(cmd, name):
    n = _units(_inventory(cmd, name))
    # Same count-only check as the two-player refinery fixture, including the carried stack.
    text = cmd(f"clear {name} {PART} 0")
    total = re.search(r"Found (\d+)", text)
    require((int(total[1]) if total else 0 if "No items were found" in text else -1) == n,
            f"Carried stage, torn read or bad count on {name}: {text[:100]}")
    return n


def verify(before, after, actor, keys, delta=1):
    """Require exactly the named one-stage changes for one actor. Use [] for a refusal, -1 for refunds."""
    keys = list(keys)
    require(actor in ("writer", "peer") and delta in (-1, 1) and set(keys) <= KEYS and len(set(keys)) == len(keys),
            "Invalid expected stage changes")
    require(delta < 0 or DORMANT not in keys, "Dormant red cannot be purchased")
    expected = dict(before["paid"])
    for key in keys:
        tier = expected.get(key, 0) + delta
        require(0 <= tier <= 4, f"Illegal expected tier for {key}")
        if tier:
            expected[key] = tier
        else:
            del expected[key]
    require(after["paid"] == expected, f"Wrong paid keys: {after['paid']} vs {expected}")
    require(after["settings"] == before["settings"], "An extraction rule or station connection changed")
    for role in ("writer", "peer"):
        require(after[role] == before[role] - (len(keys) * delta if role == actor else 0),
                f"Unexpected {role} balance")


@contextmanager
def attach(server, writer, peer, *, client_dirs, seed=641, stock=(60, 60)):
    """Use the two existing ui.Session objects. Connection is exclusively owned by this context."""
    server = disposable(Path(server), "server")
    users = [mc.client_user(disposable(Path(p), "client")) for p in client_dirs]
    require(users == [writer.name, peer.name] and len(set(users)) == 2
            and all(n and re.fullmatch(r"[A-Za-z0-9_]{1,16}", n) for n in users), "Check the marked QA clients")
    ops = server / "ops.json"
    props = rcon.properties(server)
    require(ops.is_file() and json.loads(ops.read_text(encoding="utf-8")) == [], "No QA operators")
    require(props.get("level-type", "").replace("\\:", ":") == "minecraft:flat"
            and props.get("level-seed") == str(seed) and int(props.get("view-distance", 10)) >= 3,
            "Use the designated fresh flat world and view distance >= 3")
    require(len(stock) == 2 and all(type(n) is int and 0 <= n <= 64 for n in stock), "Expected two stack counts")
    connection = rcon.Rcon.for_server(server)
    try:
        fixture = _Fixture(connection.command, writer, peer, stock)
        fixture.reserve()
        yield fixture
    finally:
        connection.close()


class _Fixture:
    def __init__(self, cmd, writer, peer, stock):
        self.cmd = cmd
        self.players = {"writer": writer, "peer": peer}
        self.stock = stock
        self.total = sum(stock) + 1
        self.baseline = None

    def reserve(self):
        names = re.search(r"There are 2 .*: (.+)", self.cmd("list"))
        require(names and set(names[1].strip().split(", ")) == {s.name for s in self.players.values()},
                "Reserve exactly these two players")
        require("peaceful" in self.cmd("difficulty").lower() and "normal" in self.cmd("coppermine difficulty").lower(),
                "Use Peaceful and Normal industry")

    def aim(self, staging=False):
        for session, x in zip(self.players.values(), (103, 105)):
            target = "-60 141.5" if staging else "-59 139.5"
            require("Teleported" in self.cmd(f"tp {session.name} {x}.5 {target} 180 22"), "Teleport failed")

    def setup(self):
        """One-shot build on the flat test map. Require air and empty stage slots; never clear a player."""
        self.reserve()
        cmd = self.cmd
        for session, scale in zip(self.players.values(), (2, 3)):
            guard(session, scale, cmd)
            require(_balance(cmd, session.name) == 0, "Start with no gear stages")
        self.aim(staging=True)
        # x=101..107 stays in chunk 6. z=96..141 uses chunks 6..8. The players stand in chunk 8.
        deadline = time.monotonic() + 40
        while "Test passed" not in cmd("execute if blocks 101 -60 96 107 -58 140 101 300 96 all"):
            require(time.monotonic() < deadline, "Need a clear, loaded flat site. Do not overwrite an old fixture.")
            time.sleep(.5)
        require("filled 315" in cmd("fill 101 -60 96 107 -60 140 minecraft:smooth_stone keep"), "Incomplete floor")
        self.aim()

        def place(pos, spec):
            command = f"setblock {pos} {spec} keep"
            require(len(command.encode()) < 1400, "Oversized RCON setup command")
            require("Changed the block" in cmd(command), f"Blocked site at {pos}")

        for pos, block in HOSTS.items():
            place(pos, block + "[facing=south]")
        for i in PULLS:
            place(barrel(i), "minecraft:barrel")
        place(pipe(0), CONDUIT + ROOT)
        for i in range(1, LENGTH):
            place(pipe(i), source(i) if i in PULLS else CONDUIT)
        for session, amount in zip(self.players.values(), self.stock):
            if not amount:
                continue
            occupied = {int(n) for n in re.findall(r"Slot: (-?\d+)b", _inventory(cmd, session.name))}
            slot = next((i for i in range(9, 36) if i not in occupied), None)
            require(slot is not None, f"Need a free ordinary slot on {session.name}")
            cmd(f"item replace entity {session.name} inventory.{slot - 9} with {PART} {amount}")
            require(_balance(cmd, session.name) == amount, f"Incorrect initial stock on {session.name}")
        start = self.sample()
        require(start["paid"] == {DORMANT: 1} and (start["writer"], start["peer"]) == tuple(self.stock),
                "Wrong seed ledger")
        self.baseline = start
        return start

    def sample(self, *, split=False):
        """Take after settlement. Both sides remain tracked even when the middle link is absent."""
        self.reserve()
        cmd = self.cmd
        row = dict(tick=tick(cmd), split=split, paid={}, settings={})
        for role, session in self.players.items():
            row[role] = _balance(cmd, session.name)
        for i in range(LENGTH):
            if split and i == GAP:
                require("Test passed" in cmd(f"execute if block {pipe(i)} minecraft:air"), "Expected a split")
                continue
            raw = _block(cmd, pipe(i), CONDUIT)
            row["paid"].update(_hardware(i, raw))
            settings = _settings(i, raw)
            if i == 0 or i in PULLS:
                row["settings"][str(i)] = settings
        for i in PULLS:
            require("Items: []" in _block(cmd, barrel(i), "minecraft:barrel"), f"Unexpected stock at barrel {i}")
        for pos, block in HOSTS.items():
            require(PART not in _block(cmd, pos, block), "Stage in a station")
        selector = '@e[type=item,distance=..27,nbt={Item:{id:"' + PART + '"}}]'
        require(cmd("execute positioned 104 -59 117 if entity " + selector).strip() == "Test failed",
                "Loose gear stage or invalid entity response")
        for role, session in self.players.items():
            require(row[role] == _balance(cmd, session.name), f"{role} changed during sample. Wait for settlement.")
        row["end"] = tick(cmd)
        total = row["writer"] + row["peer"] + sum(row["paid"].values())
        require(total == self.total, f"Gear stages not conserved: {total} vs {self.total}")
        if self.baseline:
            require(row["settings"] == self.baseline["settings"], "Changed ports or rule state")
        return row

    def split(self):
        """Remove only the reserved unconfigured middle conduit. No drops, containers or stages."""
        require(self.baseline, "Confirm the intact baseline before splitting")
        at = pipe(GAP)
        raw = _block(self.cmd, at, CONDUIT)
        _settings(GAP, raw)
        require(not _hardware(GAP, raw) and not re.search("Facade|WorldFittings|RemotePeer|Cover|ShaftEnds", raw),
                "Refusing to cut a fitted link")
        reply = self.cmd(f"execute if block {at} {CONDUIT} unless data block {at} ExtractionStages "
                         f"run setblock {at} minecraft:air replace")
        require("Changed the block" in reply, "Link not removed")

    def restore(self):
        require(self.baseline and "Changed the block" in self.cmd(f"setblock {pipe(GAP)} {CONDUIT} keep"),
                "Link not restored into air")

    def interrupt(self, before, action, *, actor="writer", minimum=1, selected=len(ACTIVE), timeout=20, record=None):
        """Wait for an observed debit before injecting a failure. Reconcile against the next settled ledger."""
        require(0 < minimum < selected <= len(ACTIVE), "Need an in-flight install window")
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            spent = before[actor] - _units(_inventory(self.cmd, self.players[actor].name))
            if spent >= minimum:
                require(spent < selected, "Missed interruption window. Do not replay Apply.")
                observed = {"observed_spent": spent, "observed_tick": tick(self.cmd)}
                require(time.monotonic() < deadline, "Missed deadline. Check settlement before further work.")
                if record:
                    record(observed)  # Keep the observed debit even if the action disconnects the client.
                action()
                return observed
            time.sleep(.04)
        raise SystemExit("No confirmed payment. Check the server before another action.")


UPGRADES = "StationUpgradeScreen"


def _press(session, button, step="station"):
    session.act(step, "mouse", "click", "--x", button["x"] + button["width"] // 2,
                "--y", button["y"] + button["height"] // 2)


def _open(session, writer):
    require(not session.screen_class(), f"Close screens first on {session.name}")
    session.act("empty", "key", "key.hotbar.8", "click")
    session.act("aim", "settle", 8)
    block = HOSTS[TABLE if writer else REFINERY]
    require(session.state()["crosshair"].get("id") == block, f"{session.name} missed {block}")
    session.act("station", "key", "key.use", "click")
    for label in ("More…", "Item sides", "Right E" if writer else "Left W", "Explore"):
        _press(session, wait(session, label, screen="ProjectTableScreen")[label])
    wait(session, "Gear stages")


def _button(session, label):
    return wait(session, label, screen=UPGRADES)[label]


def _survey(session):
    # Only this fresh read can be retried. If the Explorer cursor expired under
    # client lag, a Back-only reply has no rows, no selection and no payment.
    for attempt in range(3):
        _press(session, wait(session, "Gear stages")["Gear stages"])
        deadline = time.monotonic() + 18
        while True:
            state = session.screen()
            buttons = {mcbotty.label_of(w): w for _, w in mcbotty.walk(state)
                       if w.get("visible") and w.get("width") and w.get("active")}
            if (state.get("class") or "").endswith(UPGRADES):
                if {"Install", "Recover"} <= buttons.keys():
                    return
                if time.monotonic() >= deadline:
                    require(buttons.keys() == {"Back"} and attempt < 2, "No fresh survey. Inspect the station.")
                    _press(session, buttons["Back"])
                    break
            require(time.monotonic() < deadline, "Station entry unavailable")
            time.sleep(.4)


def _first(session):
    _survey(session)
    # The first physical row is the same from either exit, including the duplicate rule.
    widgets = [w for w in session.widgets() if w.get("visible") and w.get("active")
               and w.get("width", 0) >= 300 and w.get("y") == 77]
    require(len(widgets) == 1, "Check the bounds of the first physical key")
    _press(session, widgets[0])


def _quote(session):
    old = _button(session, "Preview")
    # Aim inside Preview where neither Confirm nor Change will be. Clearing a
    # tooltip with another round trip can consume a short quote on slow clients.
    x = old["x"] + 5
    require(old["width"] > 5, "Preview is too narrow")
    session.act("preview", "mouse", "click", "--x", x, "--y", old["y"] + old["height"] // 2)
    controls = wait(session, "Confirm", "Change", screen=UPGRADES)
    new = controls["Confirm"]
    require(new["x"] + new["width"] <= old["x"] and x < controls["Change"]["x"],
            "Unexpected preview button bounds")
    return new


def _confirm(session, widget, label):
    # If a transport fails after this marker, inspect inventory and hardware. Never retry a payment.
    (session.bridge.evidence / f"{label}.attempt").touch(exist_ok=False)
    _press(session, widget, "confirm")


def _finish(session, label):
    wait(session, "Back", absent=("Stop", "Preview", "Confirm"), screen=UPGRADES)
    frame(session, label)
    _press(session, _button(session, "Back"))
    wait(session, "Gear stages")


def _save(folder, name, value):
    with (folder / f"{name}.json").open("x", encoding="utf-8") as stream:
        json.dump(value, stream, indent=2, ensure_ascii=False)
        stream.write("\n")


def _load(folder, name):
    return json.loads((folder / f"{name}.json").read_text(encoding="utf-8"))


def _ticks(cmd, count, timeout=90):
    deadline = time.monotonic() + timeout
    start = tick(cmd)
    while time.monotonic() < deadline:
        now = tick(cmd)
        require(now >= start, "Server clock went backwards")
        if now >= start + count:
            return
        time.sleep(.5)
    raise SystemExit(f"Server did not advance {count} ticks")


def _interrupt_order(pool, rig, before, action, out, label, confirm):
    # The server may accept Confirm even if the click reply is lost. Join the worker
    # before releasing RCON, record the outcome and never resend Confirm.
    def record(note):
        _save(out, label + "-interrupt", note)

    pending = pool.submit(rig.interrupt, before, action, record=record)
    try:
        _confirm(rig.players["writer"], confirm, label)
    finally:
        observed = pending.result()
        _save(out, label + "-action", {"completed": True})
    return observed["observed_spent"]


def _quote_frame(rig, session, name):
    # The normal frame helper waits for several render passes. Keep the server's
    # short quote valid even on software rendering. No RCON worker is running yet.
    before = tick(rig.cmd)
    status, data = session.bridge.call("GET", "/control/frame", raw=True, timeout=30)
    after = tick(rig.cmd)
    require(status == 200 and data.startswith(b"\x89PNG\r\n\x1a\n"), "Payment preview unavailable")
    with (session.bridge.evidence / (name + ".png")).open("xb") as image:
        image.write(data)
    _save(session.bridge.evidence, name, {"game_time_before": before, "game_time_after": after,
                                         "clock": "server", "step": name, "image": name + ".png"})


def _race(writer, peer, pool, out):
    for task in [pool.submit(_first, s) for s in (writer, peer)]:
        task.result()
    latch = Barrier(2, timeout=25)

    def submit(s):
        confirm = _quote(s)
        latch.wait()
        start = time.monotonic_ns()
        _confirm(s, confirm, "race")
        return start, time.monotonic_ns()

    windows = list(pool.map(submit, (writer, peer)))
    _save(out, "windows", windows)
    for task in [pool.submit(_finish, s, "race") for s in (writer, peer)]:
        task.result()
    return max(t[0] for t in windows) < min(t[1] for t in windows)


def _prefix(before, after):
    """Paid contacts precede bare colors in each physical arm. Require one exact successful prefix."""
    order = []
    for index in PULLS:
        here = [k for k in ACTIVE if k.startswith(f"{index}:")]
        order.extend(sorted((k for k in here if k in before["paid"]), key=lambda k: int(k.split(":")[1])))
        order.extend(k for k in here if k not in before["paid"])
    spent = before["writer"] - after["writer"]
    require(0 < spent < len(order), f"Interruption missed the payment window ({spent} debits)")
    verify(before, after, "writer", order[:spent])
    return spent


def _chunks(cmd, loaded):
    deadline = time.monotonic() + 120
    while time.monotonic() < deadline:
        states = [cmd(f"execute if loaded {pipe(i)}").strip() for i in (0, GAP, LENGTH - 1)]
        if all("Test passed" in state if loaded else state == "Test failed" for state in states):
            return tick(cmd)
        time.sleep(1.5)
    raise SystemExit(f"Expected loaded={loaded} at the three chunks, got {states}")


def _run(rig, pool, server, out, stop):
    writer, peer = rig.players.values()

    def sample(name, split=False):
        data = rig.sample(split=split)
        _save(out, name, data)
        return data

    def interrupt(before, label, action):
        require(before["writer"] >= len(ACTIVE), "Need 50 plain stages. Keep the ledger and inspect prior receipts.")
        _survey(writer)
        _press(writer, _button(writer, "Network"))
        frame(writer, label + "-selection")
        confirm = _quote(writer)
        _quote_frame(rig, writer, label + "-preview")
        return _interrupt_order(pool, rig, before, action, out, label, confirm)

    initial = rig.setup()
    _save(out, "baseline", initial)
    if stop:
        _world(rig.cmd, out, create=True)
    for task in [pool.submit(_open, writer, True), pool.submit(_open, peer, False)]:
        task.result()

    def expire(s):
        frame(s, "scene")
        _survey(s)
        frame(s, "survey")
        if s is peer:
            _press(s, _button(s, "Recover"))
        _press(s, _button(s, "Scene" if s is writer else "Network"))
        widget = _quote(s)
        frame(s, "preview")
        _press(s, _button(s, "Totals"))
        _button(s, "Keys")
        frame(s, "totals")
        _press(s, _button(s, "Keys"))
        _button(s, "Totals")
        return widget

    quotes = list(pool.map(expire, (writer, peer)))
    _ticks(rig.cmd, 205)
    for session, widget in zip((writer, peer), quotes):
        _confirm(session, widget, "expired")
        _finish(session, "expired")
    verify(initial, sample("expired"), "writer", [])

    _survey(peer)
    _press(peer, _button(peer, "Recover"))
    _press(peer, _button(peer, "Network"))
    _confirm(peer, _quote(peer), "return")
    _finish(peer, "returned")
    refund = sample("returned")
    verify(initial, refund, "peer", [DORMANT], -1)

    overlap = _race(writer, peer, pool, out)
    raced = sample("race")
    actor = "writer" if raced["writer"] < refund["writer"] else "peer"
    verify(refund, raced, actor, [FIRST])
    require(overlap, "Both payments reconciled but client calls did not overlap. Timing is inconclusive.")

    observed = interrupt(raced, "split", rig.split)
    _finish(writer, "split")
    split = sample("split", True)
    require(_prefix(raced, split) >= observed, "Lost a payment seen before splitting")
    rig.restore()
    restored = sample("restored")
    verify(split, restored, "writer", [])

    def leave():
        for n, s in enumerate((writer, peer)):
            require("Teleported" in rig.cmd(f"tp {s.name} {435 + n}.5 -60 434.5 180 20"), "Departure failed")

    observed = interrupt(restored, "departure", leave)
    unloaded = _chunks(rig.cmd, False)
    rig.aim()
    _save(out, "chunks", {"unloaded": unloaded, "reloaded": _chunks(rig.cmd, True)})
    after = sample("departure")
    require(_prefix(restored, after) >= observed, "Lost a payment seen before departure")
    if not stop:
        return

    _open(writer, True)
    rig.reserve()
    control = rcon.Rcon.for_server(server, timeout=120)
    try:
        control.command("list")  # Establish the control connection before the first debit.
        interrupt(after, "cold", control.stop)
    finally:
        control.close()
    print("Restart the same marked QA server and rejoin both clients. Use --resume with the original evidence path.")


def _session(server, folders):
    return {"locations": [str(p.resolve()) for p in (server, *folders)],
            "names": [mc.client_user(p) for p in folders]}


def _world(cmd, out, *, create=False):
    """Distinguish different saves launched in the same QA server folder."""
    storage = "mcbotty:station_upgrades"
    if create:
        marker = secrets.token_hex(16)
        _save(out, "world", marker)
        cmd(f'execute unless data storage {storage} session run data modify storage {storage} session set value "{marker}"')
    else:
        marker = _load(out, "world")
    require(isinstance(marker, str) and re.fullmatch("[0-9a-f]{32}", marker), "Invalid world marker")
    require("Test passed" in cmd(f'execute if data storage {storage} {{session:"{marker}"}}'),
            "Wrong QA world or missing station replay marker")


def _resume(rig, out):
    _world(rig.cmd, out)
    for session, scale in zip(rig.players.values(), (2, 3)):
        guard(session, scale, rig.cmd)
    _chunks(rig.cmd, True)
    require(_load(out, "cold-action").get("completed") is True, "Missing successful stop record")
    before = _load(out, "departure")
    note = _load(out, "cold-interrupt")
    settled = rig.sample()
    require(settled["tick"] >= note["observed_tick"] >= before["end"], "Wrong world time after restart")
    _save(out, "resumed", settled)
    require(_prefix(before, settled) >= note["observed_spent"], "Lost a payment recorded before stop")
    _ticks(rig.cmd, 100)
    idle = rig.sample()
    _save(out, "idle", idle)
    verify(settled, idle, "writer", [])
    return idle


def _close(session):
    # Explorer sits above a placed station, which may have its own back step.
    for _ in range(5):
        screen = session.screen_class().split(".")[-1]
        if not screen:
            return
        require(screen in ("StationExplorerScreen", "ProjectTableScreen"), f"Unexpected screen {screen}")
        session.act("dismiss", "raw-key", "key.keyboard.escape", "click")
        time.sleep(1.5)
    require(not session.screen_class(), "Station did not close")


def _cycle(rig, out, before):
    def exchange(role, name, refund):
        nonlocal before
        user = rig.players[role]
        _survey(user)
        if refund:
            _press(user, _button(user, "Recover"))
        _press(user, _button(user, "Network"))
        confirm = _quote(user)
        _quote_frame(rig, user, name + "-preview")
        _confirm(user, confirm, name)
        _finish(user, name)
        after = rig.sample()
        _save(out, name, after)
        verify(before, after, role, list(before["paid"]) if refund else ACTIVE, -1 if refund else 1)
        before = after

    _open(rig.players["peer"], False)
    for i in range(max(before["paid"].values(), default=0)):
        exchange("peer", f"refund{i + 1}", True)
    require(not before["paid"] and before["peer"] >= len(ACTIVE), "Cannot start a full install")
    exchange("peer", "full50", False)
    _open(rig.players["writer"], True)
    exchange("writer", "return50", True)
    for session in rig.players.values():
        _close(session)
    final = rig.sample()
    _save(out, "final", final)
    verify(before, final, "writer", [])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("server-dir", "writer", "peer", "evidence"):
        parser.add_argument("--" + key, type=Path, required=True)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--stop-during-order", action="store_true", help="Stop this disposable server during a new order")
    mode.add_argument("--resume", action="store_true", help="Read the ledger after restart without sending another order")
    parser.add_argument("--cycle", action="store_true", help="Follow --resume with a full return/install/return cycle")
    args = parser.parse_args()
    if args.cycle and not args.resume:
        parser.error("--cycle requires --resume")
    server = disposable(args.server_dir, "server")
    folders = [disposable(p, "client") for p in (args.writer, args.peer)]
    identity = _session(server, folders)
    if args.resume:
        require(_load(args.evidence, "session") == identity, "Wrong QA session")
    else:
        args.evidence.mkdir(parents=True, exist_ok=False)
        _save(args.evidence, "session", identity)
    sessions = [ui.Session(p, args.evidence / role, mc.client_user(p))
                for p, role in zip(folders, ("writer", "peer"))]
    with attach(server, *sessions, client_dirs=folders) as rig, ThreadPoolExecutor(max_workers=2) as pool:
        if args.resume:
            settled = _resume(rig, args.evidence)
            if args.cycle:
                _cycle(rig, args.evidence, settled)
        else:
            _run(rig, pool, server, args.evidence, args.stop_during_order)
    print("Sampled stages reconciled. Manually verify each 50-key preview, coverage and interruption receipt.")
