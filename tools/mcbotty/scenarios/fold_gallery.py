"""#478 empty-shell gate on a disposable, already running superflat QA server.

python tools/mcbotty/scenarios/fold_gallery.py --evidence /path/to/new-folder [--phase roundtrip]
Defaults to runs/qa-server-visit478 and runs/qa-client-visit478. Add --bravo runs/qa-client-visit478b
for a second visitor. The server prepares a platform, an empty barrel and a known Survival inventory.
Only the clients request visits, accept and leave. No barrel stock is inspected. Use a fresh evidence
folder per run. Repeat --phase to select checks. The default runs roundtrip, blocked, removed, revoked, denied,
logout and (with --bravo) pair. Use residency to verify a solo visit without independent chunk loading. The historical unload phase targets the pre-ticket build only. Optional protected checks a denied inventory screen and remote journal.
For restart recovery, use --phase park, stop the server promptly while the client stays inside, restart
it with the same build, then run --phase recover against the same evidence folder and client(s).
"""
import argparse
import json
import math
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
from recovery_save import require_clients, save_records  # noqa: E402
from two_players import Pair, aim  # noqa: E402

WORLD = "minecraft:overworld"
GALLERY = "coppermine:fold_gallery"
RECEIPT = "NeoForgeData.coppermine_gallery_return"
BARREL = (264, 80, 264)
BLOCK = "264 80 264"
STANDS = {"alpha": (264.5, 80, 261.5), "bravo": (264.5, 80, 267.5)}
SOLO = ("roundtrip", "blocked", "removed", "revoked", "denied", "logout")


def require(ok, message):
    if not ok:
        raise AssertionError(message)


class Gallery:
    def __init__(self, args):
        self.pair = Pair(args)
        self.server = self.pair.server
        self.players = self.pair.players
        self.report = self.pair.evidence / "report.json"
        self.log = {"digest": args.digest, "players": {k: p.name for k, p in self.players.items()}, "events": []}
        self.baseline = {}
        self.phase = "setup"
        self.receipts = set()
        self.pinned = False
        if args.phase == ["recover"]:
            saved = json.loads(self.report.read_text(encoding="utf-8"))
            require(saved.get("parked") and saved["players"] == self.log["players"], "wrong parked visit")
            if args.digest and saved.get("digest"):
                require(args.digest == saved["digest"], "parked visit belongs to a different build")
            self.log = saved
            self.baseline = saved["parked"]
            self.phase = "recover"
            self.pinned = True

    def record(self, step, **details):
        event = {"phase": self.phase, "step": step, "wall": time.strftime("%Y-%m-%dT%H:%M:%S"), **details}
        self.log["events"].append(event)
        temp = self.report.with_suffix(".tmp")
        temp.write_text(json.dumps(self.log, indent=2) + "\n", encoding="utf-8")
        temp.replace(self.report)
        print(self.phase, step, details, flush=True)

    def run(self, command):
        return self.server.run(self.phase, command)

    def check(self, condition):
        return self.server.passed(self.phase, f"execute {condition}")

    def roster(self, offline=None):
        deadline = time.monotonic() + 30
        while True:
            listed = self.run("list").split(":", 1)[-1]
            online = {p.name for p in self.players.values() if re.search(rf"\b{re.escape(p.name)}\b", listed)}
            expected = {p.name for p in self.players.values() if p.name != offline}
            if online == expected:
                self.record("roster", online=sorted(online))
                return
            require(time.monotonic() < deadline, f"expected {sorted(expected)} on the QA server, got {listed}")
            time.sleep(.5)

    def world(self, name, expected, timeout=60):
        deadline = time.monotonic() + timeout
        while True:
            reply = self.run(f"data get entity {name} Dimension")
            if f'"{expected}"' in reply:
                return
            require(time.monotonic() < deadline, f"{name} failed to reach {expected}. Last reply {reply}")
            time.sleep(.4)

    def snapshot(self, key, step):
        name = self.players[key].name
        state = {field: self.run(f"data get entity {name} {field}") for field in
                 ("UUID", "Inventory", "XpTotal", "XpLevel", "XpP", "SelectedItemSlot")}
        self.record(step, player=name, state=state)
        require("minecraft:clay_ball" in state["Inventory"] and "minecraft:iron_pickaxe" in state["Inventory"],
                f"{name} missing control items")
        if key in self.baseline:
            changed = [f for f in state if state[f] != self.baseline[key][f]]
            require(not changed, f"{name} changed {changed} at {step}")
        else:
            self.baseline[key] = state

    def frame(self, key, step):
        client = self.players[key]
        client.wait_for(step, lambda s: s.get("in_world") and not (s.get("screen") or {}).get("present"), timeout=90)
        file = client.frame(f"{self.phase}-{step}", 6)
        self.record(step, player=client.name, frame=str(file))

    def setup(self):
        for player in self.players.values():
            self.world(player.name, WORLD)
            require(not self.check(f"if data entity {player.name} {RECEIPT}"), "unexpected old return receipt")
        for command in ("difficulty peaceful", "gamerule doMobSpawning false", "time set noon", "weather clear",
                        "gamerule doDaylightCycle false", "forceload add 264 264"):
            self.run(command)
        self.pinned = True
        deadline = time.monotonic() + 140
        while not self.check(f"if loaded {BLOCK}"):
            require(time.monotonic() < deadline, "fixture chunk did not load")
            time.sleep(.5)
        self.run("fill 257 79 257 271 79 271 minecraft:stone")
        self.run("fill 257 80 257 271 84 271 minecraft:air")
        self.place()
        for key, player in self.players.items():
            name = player.name
            for command in (f"gamemode survival {name}", f"effect clear {name}", f"clear {name}",
                            f"item replace entity {name} inventory.0 with minecraft:clay_ball 17",
                            f"item replace entity {name} inventory.1 with minecraft:iron_pickaxe"):
                self.run(command)
            aim(self.server, name, STANDS[key], BARREL)
            self.snapshot(key, "before")

    def place(self):
        self.run(f"setblock {BLOCK} coppermine:copper_barrel[facing=north]")
        require(self.check(f"if block {BLOCK} coppermine:copper_barrel"), "missing fixture barrel")

    arrival_frame = "empty-aisle"

    def enter(self, key="alpha"):
        s = self.players[key]
        self.world(s.name, WORLD)
        aim(self.server, s.name, STANDS[key], BARREL)
        for _ in range(10):
            hair = s.state().get("crosshair") or {}
            if tuple(hair.get(k) for k in "xyz") == BARREL:
                break
            time.sleep(.6)
        self.record("aim", player=s.name, crosshair=hair)
        require(tuple(hair.get(k) for k in "xyz") == BARREL, "barrel not under crosshair")
        if self.phase == "roundtrip":
            self.frame(key, "outside")
        self.roster()
        mark = s.chat_mark()
        try:
            s.act(self.phase, "key", "key.sneak", "down")
            time.sleep(.4)
            s.act(self.phase, "key", "key.use", "click")
        finally:
            s.act(self.phase, "key", "key.sneak", "up")
        # The 15-second offer runs on server time. Do not wait for a frame or a client settle before accepting.
        time.sleep(.35)
        self.world(s.name, WORLD, timeout=0)
        s.act(self.phase, "command", "coppermine fold")
        if self.phase == "denied":
            time.sleep(1)
            self.world(s.name, WORLD, timeout=0)
            require(not self.check(f"if data entity {s.name} {RECEIPT}"), "receipt for a denied visit")
            self.record("denied", player=s.name, chat=s.chat_since(mark))
            return
        try:
            self.world(s.name, GALLERY)
        finally:
            self.record("invitation", player=s.name, chat=s.chat_since(mark))
        pos = self.server.pos(s.name)
        require(pos in [(8.5 + 2048 * i, 80, 7.5) for i in range(4)], f"unexpected landing {pos}")
        require(self.check(f"if data entity {s.name} {RECEIPT}.Visit"), "missing return receipt")
        receipt = self.run(f"data get entity {s.name} {RECEIPT}")
        visit = self.run(f"data get entity {s.name} {RECEIPT}.Visit").partition("[I;")[2]
        self.record("inside", player=s.name, position=pos, receipt=receipt)
        require(WORLD in receipt, "receipt has the wrong return world")
        require(visit and visit not in self.receipts, "missing or reused visit identifier")
        self.receipts.add(visit)
        self.last_visit = visit
        self.snapshot(key, "inside-ledger")
        self.frame(key, self.arrival_frame)
        return pos

    def exit(self, key="alpha"):
        self.world(self.players[key].name, GALLERY, timeout=0)
        self.players[key].act(self.phase, "command", "coppermine unfold")

    def returned(self, key="alpha", blocked=False):
        name = self.players[key].name
        self.world(name, WORLD)
        pos = self.server.pos(name)
        origin = STANDS[key]
        self.record("returned", player=name, position=pos, origin=origin)
        require(not self.check(f"if data entity {name} {RECEIPT}"), f"{name} retained a return receipt")
        if blocked:
            require(0 < math.dist(pos, origin) <= 7, f"expected a nearby landing, got {pos}")
            x, y, z = map(math.floor, pos)
            require(self.check(f"if block {x} {y - 1} {z} minecraft:stone if block {x} {y} {z} minecraft:air "
                               f"if block {x} {y + 1} {z} minecraft:air"), "unsafe fallback")
        else:
            require(pos == origin, f"{name} returned to {pos} instead of {origin}")
        self.snapshot(key, "after")
        self.frame(key, "back")

    def solo(self):
        s = self.pair.alpha
        if self.phase == "denied":
            self.run(f'data merge block {BLOCK} {{Lock:"closed-for-visit"}}')
            require(self.check(f'if data block {BLOCK} {{Lock:"closed-for-visit"}}'), "barrel did not lock")
        self.enter()
        if self.phase == "residency":
            self.run("forceload remove 264 264")
            # The initial build returned in 1.87 s after release. Wait beyond the vanilla unload delay.
            def now():
                return int(re.search(r"\d+", self.run("time query gametime")).group())
            start = now()
            deadline = time.monotonic() + 80
            while now() - start < 380:
                require(time.monotonic() < deadline, "server did not reach the residency check")
                self.world(s.name, GALLERY, timeout=0)
                time.sleep(1)
            self.world(s.name, GALLERY, timeout=0)
            self.record("solo-resident", ticks=now() - start)
            self.exit()
            self.run("forceload add 264 264")
        elif self.phase == "unload":
            start = time.monotonic()
            self.run("forceload remove 264 264")
            self.world(s.name, WORLD, timeout=60)
            self.record("source-released", seconds=round(time.monotonic() - start, 2))
            self.run("forceload add 264 264")
        elif self.phase == "roundtrip":
            self.exit()
        elif self.phase == "protected":
            s.act(self.phase, "key", "key.inventory", "click")
            time.sleep(.5)
            screen = s.status().get("screen") or {}
            self.record("inventory-request", screen=screen)
            require(not screen.get("present"), "opened a container inside the gallery")
            s.act(self.phase, "command", "coppermine journal")
            time.sleep(.5)
            self.snapshot("alpha", "journal-request")
            self.exit()
        elif self.phase == "removed":
            self.run(f"setblock {BLOCK} minecraft:air")
            require(self.check(f"if block {BLOCK} minecraft:air"), "source was not removed")
        elif self.phase == "revoked":
            self.run(f'data merge block {BLOCK} {{Lock:"closed-for-visit"}}')
        elif self.phase == "blocked":
            self.run("fill 264 80 261 264 83 261 minecraft:stone")
            self.exit()
        elif self.phase == "logout":
            s.disconnect()
            self.roster(offline=s.name)
            self.record("disconnected", player=s.name)
            s.join_server(self.server.address)
            self.roster()
        self.returned(blocked=self.phase == "blocked")
        if self.phase == "roundtrip":
            s.act("spent-offer", "command", "coppermine fold")
            time.sleep(1)
            self.world(s.name, WORLD, timeout=0)
            require(not self.check(f"if data entity {s.name} {RECEIPT}"), "stale invitation accepted")
            self.record("spent-offer-rejected")
        elif self.phase == "blocked":
            self.run("fill 264 80 261 264 83 261 minecraft:air")
        elif self.phase in ("removed", "revoked", "denied"):
            self.run(f"setblock {BLOCK} minecraft:air")
            self.place()

    def paired(self):
        first = self.enter()
        other = self.enter("bravo")
        self.world(self.pair.alpha.name, GALLERY, timeout=0)
        require(math.dist(first, other) >= 2048, "both visitors were sent to the same cell")
        self.record("separate-cells", alpha=first, bravo=other)
        self.exit()
        self.returned()
        self.world(self.pair.bravo.name, GALLERY, timeout=0)
        require(self.server.pos(self.pair.bravo.name) == other, "first exit moved the second visitor")
        self.exit("bravo")
        self.returned("bravo")

    def execute(self, phases):
        self.pair.join()
        self.roster()
        if phases == ["recover"]:
            self.returned()
            self.log.pop("parked")
            self.record("recovered")
        else:
            self.setup()
            for phase in phases:
                self.phase = phase
                self.record("start")
                if phase == "park":
                    self.enter()
                    save_records(self.run)
                    name = self.players["alpha"].name
                    self.world(name, GALLERY, timeout=0)
                    current = self.run(f"data get entity {name} {RECEIPT}.Visit").partition("[I;")[2]
                    require(current == self.last_visit, "visit changed during save")
                    require_clients(self.run, self.players.values())
                    self.log["parked"] = self.baseline
                    self.record("saved-inside")
                    return
                if phase == "pair":
                    self.paired()
                else:
                    self.solo()
                self.record("passed")
        self.record("complete")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--alpha", default="runs/qa-client-visit478")
    parser.add_argument("--bravo", help="second running QA client, e.g. runs/qa-client-visit478b")
    parser.add_argument("--server", default="runs/qa-server-visit478")
    parser.add_argument("--digest", help="revision under test, recorded with the evidence")
    parser.add_argument("--evidence", type=Path, required=True)
    parser.add_argument("--phase", action="append", choices=(*SOLO, "protected", "unload", "residency", "pair", "park", "recover"))
    args = parser.parse_args()
    args.heap = None  # Pair connects to the running loopback server. The operator owns its lifetime.
    phases = args.phase or [*SOLO, *(["pair"] if args.bravo else [])]
    if not Path(args.server).name.startswith("qa-server-"):
        parser.error("use a disposable qa-server folder")
    if len(set(phases)) != len(phases):
        parser.error("use separate evidence folders to repeat the same phase")
    if "pair" in phases and not args.bravo:
        parser.error("--phase pair needs --bravo")
    if ("recover" in phases and len(phases) != 1) or "park" in phases[:-1]:
        parser.error("park must be last and recover must run alone")
    if (args.evidence / "report.json").exists() != (phases == ["recover"]):
        parser.error("use fresh evidence for new visits and the parked folder for recover")
    gallery = Gallery(args)
    try:
        gallery.execute(phases)
    except (Exception, SystemExit) as error:
        gallery.record("failed", error=str(error))
        raise
    finally:
        try:
            if gallery.pinned and "parked" not in gallery.log:
                gallery.run("forceload remove 264 264")
        finally:
            gallery.server.rcon.close()


if __name__ == "__main__":
    main()
