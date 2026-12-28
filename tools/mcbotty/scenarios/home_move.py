"""#285: move a whole Wilds base with /coppermine rtp home move, then bring it back, on a dedicated server.

python scenarios/home_move.py --alpha runs/qa-client-alpha --bravo runs/qa-client-bravo --server runs/qa-server-NAME
                              --digest DIGEST --evidence EVIDENCE_DIR [--heap 3G] [--phase all|PHASE ...]
Needs a fresh Hub-preset server running from DIGEST and two launched clients with their own --user and --port. Alpha is
the operator, Bravo an ordinary teammate. Read both 48 x 49 x 48 sites only at a guarded checkpoint.
Compare them with the undo snapshot. Phases, in order:
  base    Alpha founds a Wilds home and Bravo joins the party. The base gets storage, a loaded furnace, four large
          water wheels on a flume, a linked pair of remote conduits, a frame, an armor stand, a named cow, both
          players' respawns, and claims
  refuse  the move stops, changing nothing, for a force-loaded claim
  move    Alpha stands in the base while it moves. Bravo's respawn is inside it.
  after   both sites, claims, loose items, entities, respawns and the wheels; then a verified restart and a return home
  mate    Bravo checks the respawn, the way home and the chest, then logs off inside the moved base
  blocked the revert refuses while an old column is claimed, and while a conduit links outside the base
  revert  it then works, and both sites are compared again
  mate_back  where Bravo logs in after the undo, and the way home

Use --phase all for two online players during both move and undo. For the offline control use the same
evidence path throughout. Run base with both clients. Disconnect Bravo, run refuse move after without --bravo,
then disconnect Alpha. Run mate with --bravo, blocked revert without --bravo, then disconnect Alpha and run
mate_back with --bravo. Keep --alpha on every invocation. Only base needs both clients running in this control.
Check report.json before retrying any failed phase. If an undo result is missing, leave the claim or link in place
until you verify the server state.
"""
import argparse
import json
import re
import shutil
import struct
import sys
import time
import uuid
from collections import Counter
from contextlib import ExitStack, contextmanager
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import world_files  # noqa: E402
from recovery_save import read_live, require_clients, save_records  # noqa: E402
from recovery_stop import stop_and_verify  # noqa: E402
from two_players import WILDS, Pair, everyone, found_wilds, join_party, say  # noqa: E402

PHASES = ("base", "refuse", "move", "after", "mate", "blocked", "revert", "mate_back")
BRAVO_ONLY = ("mate", "mate_back")
MOVE = "coppermine rtp home move"
LOW, HIGH = (-24, -24, -24), (23, 24, 23)  # HomeClone's default area around the base's origin
# From the origin. The flume and wheels are wheel_preview.py's.
WHEEL, FLOOR = (-20, 3, -12), 1
CHEST, BARREL, FURNACE, BED = (4, FLOOR, -8), (6, FLOOR, -8), (8, FLOOR, -8), (10, FLOOR, -8)
LINKS = ((4, FLOOR, -12), (12, FLOOR, -12))
FRAME, STAND, COW = (6, FLOOR, -10), (8, FLOOR, -10), (10, FLOOR, -11)
OUTSIDE = (30, FLOOR, -12)  # beyond the area, for a link that has to block the revert
ENTITIES = ("frame", "stand", "cow")
KINETIC = {"Network", "Source", "Speed", "NeedsSpeedUpdate"}  # Create gives a pasted machine a new network


def add(a, b):
    return tuple(x + y for x, y in zip(a, b))


def spot(pos):
    return "%d %d %d" % tuple(pos)


def packed(pos):
    """BlockPos.asLong."""
    value = (pos[0] & 0x3FFFFFF) << 38 | (pos[2] & 0x3FFFFFF) << 12 | pos[1] & 0xFFF
    return value - (1 << 64) if value >= 1 << 63 else value


def unpacked(value):
    def signed(number, bits):
        return number - (1 << bits) if number >> (bits - 1) & 1 else number
    return signed(value >> 38 & 0x3FFFFFF, 26), signed(value & 0xFFF, 12), signed(value >> 12 & 0x3FFFFFF, 26)


class Move:
    def __init__(self, pair, report):
        self.pair, self.report, self.server = pair, report, pair.server
        self.a, self.b = pair.alpha.name, pair.bravo.name if pair.bravo else None
        self.world = self.server.dir / "world"
        self.record = pair.evidence / "undo.dat"  # a copy: the revert deletes the server's own

    @property
    def origin(self):
        return tuple(self.report["origin"])

    @property
    def shift(self):
        return tuple(self.report["shift"])

    @property
    def owner(self):
        return uuid.UUID(bytes=struct.pack(">4i", *map(int, self.report["owner"].split(","))))

    def wilds(self, step, command):
        return self.server.run(step, f"execute in {WILDS} run {command}")

    def home(self):
        """The party's Wilds address, from the saved registry: (arrival, origin)."""
        save_records(lambda cmd: self.server.run("registry", cmd))
        homes = world_files.read(self.world / "data/coppermine_homes.dat")["data"]["Homes"]
        owner = self.report.get("owner")
        return {",".join(map(str, e["Owner"])): (unpacked(e["Pos"]), unpacked(e["Origin"])) for e in homes
                if e["Home"].lower() == "wilds" and (not owner or ",".join(map(str, e["Owner"])) == owner)}

    def area(self, low):
        high = add(low, add(HIGH, (24, 24, 24)))
        region = self.world / "dimensions/coppermine/wilds/region"
        return read_live(self.world, lambda cmd: self.server.run("region", cmd), self.pair.players.values(),
                         lambda: world_files.area(region, low, high))

    def snapshot(self, key):
        """A site from the undo file, keyed by offset from its corner."""
        site = world_files.read(self.record)[key]
        palette = [world_files.state(entry) for entry in site["Palette"]]
        offsets = [(x, y, z) for y in range(49) for z in range(48) for x in range(48)]
        return ({o: palette[i] for o, i in zip(offsets, site["Blocks"], strict=True)},
                {offsets[e["I"]]: e["D"] for e in site["Data"]})

    def compare(self, key, low, shift=(0, 0, 0)):
        """The live site with its corner at low, against the undo file's copy of it moved by shift."""
        states, data = self.area(low)
        states = {tuple(p - c for p, c in zip(pos, low)): v for pos, v in states.items()}
        data = {tuple(p - c for p, c in zip(pos, low)): v for pos, v in data.items()}
        old_states, old_data = self.snapshot(key)
        blocks = [f"{o}: {old_states[o]} -> {states[o]}" for o in old_states if states[o] != old_states[o]]
        changed, kinetic = [], 0
        for o in sorted(set(data) | set(old_data)):
            was, now = dict(old_data.get(o, {})), dict(data.get(o, {}))
            if "RemotePeer" in was:
                was["RemotePeer"] = packed(add(unpacked(was["RemotePeer"]), shift))
            keys = {k for k in set(was) | set(now) if was.get(k) != now.get(k)}
            kinetic += bool(keys & KINETIC)
            if keys - KINETIC or not was or not now:
                changed.append({"at": o, "id": was.get("id") or now.get("id"),
                                "keys": {k: [str(was.get(k))[:200], str(now.get(k))[:200]] for k in sorted(keys - KINETIC)}})
        kinds = Counter(f"{old_states[o].split('[')[0]} -> {states[o].split('[')[0]}" for o in old_states if states[o] != old_states[o])
        return {"kinds_of_change": dict(kinds.most_common()), "blocks": len(old_states), "block_data": len(old_data), "changed_blocks": len(blocks),
                "changed_block_sample": blocks[:40], "changed_data": changed[:40], "new_kinetic_state": kinetic}

    def claim_at(self, pos):
        text = self.server.run("claims", f"execute as {self.a} in {WILDS} positioned {spot(pos)} run ftbchunks info")
        if text.strip() == "Chunk not claimed" or text.strip().lower() == "wilderness":
            return "wilderness"
        return " ".join(text.split())[:160]

    @staticmethod
    def columns(origin):
        """One interior block per intersected chunk, including both partial edges."""
        low, high = add(origin, LOW), add(origin, HIGH)
        return [(max(low[0], x * 16), origin[1], max(low[2], z * 16))
                for x in range(low[0] // 16, high[0] // 16 + 1)
                for z in range(low[2] // 16, high[2] // 16 + 1)]

    def claims(self, origin):
        return {f"{x // 16},{z // 16}": self.claim_at((x, y, z)) for x, y, z in self.columns(origin)}

    def look(self, origin):
        """Everything a player would check by hand, at the site around origin."""
        low, size = add(origin, LOW), "dx=47,dy=48,dz=47"
        box = f"x={low[0]},y={low[1]},z={low[2]},{size}"
        at = lambda name, pos, path="": self.wilds(name, f"data get block {spot(add(origin, pos))} {path}".rstrip())[-600:]
        found = {"chest": at("chest", CHEST, "Items"), "barrel": at("barrel", BARREL, "Items"), "furnace": at("furnace", FURNACE),
                 "links": [at("links", pos, "RemotePeer") for pos in LINKS],
                 "wheels": [re.sub(r".*data: ", "", at("wheels", add(WHEEL, (i, 0, 0)), "Speed")).strip() for i in range(4)]}
        for tag in ENTITIES:
            found[tag] = {"here": self.wilds(tag, f"execute if entity @e[tag=mb_{tag},{box}]").strip(),
                          "anywhere": self.wilds(tag, f"execute if entity @e[tag=mb_{tag}]").strip()}
        found["frame_item"] = self.wilds("frame", "data get entity @e[tag=mb_frame,limit=1] Item").strip()[-160:]
        found["loose_items"] = self.wilds("items", f"execute if entity @e[type=item,{box}]").strip()
        found["players"] = {p: {"dimension": self.server.dimension(p), "pos": self.server.pos(p),
                                "respawn": [self.server.run("respawn", f"data get entity {p} Spawn{axis}").split()[-1] for axis in "XYZ"]}
                            for p in self.online()}
        return found

    def loose(self, origin):
        low = add(origin, LOW)
        text = self.wilds("items", f"execute as @e[type=item,x={low[0]},y={low[1]},z={low[2]},dx=47,dy=48,dz=47] run data get entity @s Item")
        return re.findall(r'\{[^{}]*id: "[^"]+"[^{}]*\}', text)

    def online(self):
        listed = self.server.run("list", "list").split(":", 1)[-1]
        return [p for p in (self.a, self.b) if p and re.search(rf"\b{p}\b", listed)]

    def frame(self, name, origin):
        """The base from above, through Alpha's client."""
        before = self.server.pos(self.a)
        self.server.run("view", f"gamemode spectator {self.a}")
        x, y, z = add(origin, (16, 14, 14))
        self.wilds("view", f"tp {self.a} {x} {y} {z} facing {spot(add(origin, (-4, 0, -8)))}")
        time.sleep(8)
        self.pair.alpha.frame(name, 5)
        self.wilds("view", f"tp {self.a} {before[0]} {before[1]} {before[2]}")
        self.server.run("view", f"gamemode creative {self.a}")

    # ------------------------------------------------------------------------------------------------------- phases
    def base(self):
        everyone(self.pair, "setup", f"op {self.a}", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
                 "gamerule doMobSpawning false", "gamerule randomTickSpeed 0", "time set 6000", "weather clear",
                 "gamerule sendCommandFeedback true", "effect give @a minecraft:resistance infinite 4 true",
                 "effect give @a minecraft:saturation infinite 0 true")
        self.pair.alpha.act("backend", "command", "flywheel backend flywheel:instancing")
        join_party(self.pair, self.report.setdefault("party", {}))
        found_wilds(self.pair, "alpha", self.report)
        homes = self.home()
        if len(homes) != 1:
            raise RuntimeError("expected one Wilds home on the fresh server")
        self.report["owner"], (arrival, origin) = next(iter(homes.items()))
        self.report["arrival"], self.report["origin"] = arrival, origin
        x, y, z = arrival
        self.wilds("bravo", f"tp {self.b} {x + 0.5} {y} {z + 0.5}")
        for player in (self.a, self.b):
            self.server.run("mode", f"gamemode creative {player}")
        o = lambda pos: spot(add(origin, pos))
        hub, bed = WHEEL, add(WHEEL, (0, -3, -3))
        items = ('{Items:[{Slot:0b,id:"minecraft:diamond",count:37},{Slot:13b,id:"minecraft:netherite_sword",count:1,components:'
                 '{"minecraft:custom_name":\'"Move Witness"\',"minecraft:damage":100}},{Slot:26b,id:"minecraft:cobblestone",count:64}]}')
        links = [add(origin, pos) for pos in LINKS]
        build = [
            f"fill {o((3, FLOOR, -13))} {o((14, 6, -6))} minecraft:air", f"fill {o((3, FLOOR - 1, -13))} {o((14, FLOOR - 1, -6))} minecraft:stone_bricks",
            f"setblock {o(CHEST)} minecraft:chest{items}",
            f'setblock {o(BARREL)} minecraft:barrel{{Items:[{{Slot:5b,id:"create:brass_ingot",count:21}}]}}',
            f'setblock {o(FURNACE)} minecraft:furnace{{Items:[{{Slot:0b,id:"minecraft:raw_iron",count:9}}]}}',
            f"setblock {o(BED)} minecraft:red_bed[part=foot,facing=east]", f"setblock {o(add(BED, (1, 0, 0)))} minecraft:red_bed[part=head,facing=east]",
            *(f"setblock {spot(end)} coppermine:remote_conduit" for end in links),
            *(f"data merge block {spot(end)} {{RemotePeer:{packed(other)}L}}" for end, other in (links, links[::-1])),
            f'summon minecraft:item_frame {o(FRAME)} {{Facing:1b,Tags:["mb_frame"],Item:{{id:"minecraft:clock",count:1}}}}',
            f'summon minecraft:armor_stand {o(STAND)} {{Tags:["mb_stand"],ArmorItems:[{{}},{{}},{{id:"minecraft:iron_chestplate",count:1}},{{}}]}}',
            f'summon minecraft:cow {o(COW)} {{Tags:["mb_cow"],NoAI:1b,CustomName:\'"Bessemer"\'}}',
            f"fill {o((-22, -1, -17))} {o((-15, 8, -6))} minecraft:air", f"fill {o((-22, -1, -17))} {o((-15, -1, -6))} minecraft:stone",
            f"fill {o(add(bed, (-1, 0, -1)))} {o(add(bed, (4, 1, 7)))} minecraft:stone_bricks",
            f"fill {o(add(bed, (0, 1, 0)))} {o(add(bed, (3, 1, 6)))} minecraft:air",
            *(f"setblock {o(add(hub, (i, 0, 0)))} create:large_water_wheel[axis=x]" for i in range(4)),
            f"fill {o(add(bed, (0, 1, 0)))} {o(add(bed, (3, 1, 0)))} minecraft:water",
            f"spawnpoint {self.a} {spot(arrival)}", f"spawnpoint {self.b} {o((9, FLOOR, -9))}", "kill @e[type=item]"]
        self.report["build"] = [[c[:90], self.wilds("build", c).strip()[:200]] for c in build]
        self.report["claim"] = self.server.run("claims", f"execute as {self.a} in {WILDS} positioned {o((0, 0, 0))} run ftbchunks claim 32")
        time.sleep(8)
        self.report["base_claims"] = self.claims(origin)
        self.report["base_look"] = self.look(origin)
        self.frame("1-base", origin)

    def request(self, name, ends, command=MOVE, limit=600):
        alpha, mark, started = self.pair.alpha, self.pair.alpha.chat_mark(), time.monotonic()
        alpha.act(name, "command", command)
        label = "[Move base]" if command == MOVE else "[Undo move]"
        prompt = f"{label}  Nothing changes until you click this or run /{command} confirm within a minute."
        confirmed = False
        lines = []
        while time.monotonic() - started < limit:
            lines = [line for line in alpha.chat_since(mark) if line == prompt or line.startswith("Coppermine  ")]
            if any(line.startswith("Coppermine  ") and any(end in line for end in ends) for line in lines):
                break
            if not confirmed and prompt in lines:
                if name == "refuse":  # A force-loaded claim must block even the prompt.
                    break
                alpha.act(name, "command", command + " confirm")
                confirmed = True
            time.sleep(2)
        return {"seconds": round(time.monotonic() - started), "chat": lines}

    def undo(self, key, expected):
        result = self.report[key] = self.request("revert", REVERT_ENDS, "coppermine rtp home revert", 200)
        if not any(expected in line for line in result["chat"]):
            raise RuntimeError(f"{key}: unexpected undo result, inspect both sites before continuing")

    def stand(self, origin):
        x, y, z = self.report["arrival"]
        dx, dy, dz = (b - a for a, b in zip(self.origin, origin))
        self.wilds("stand", f"tp {self.a} {x + dx + 0.5} {y + dy} {z + dz + 0.5}")
        if self.b in self.online():
            self.wilds("stand", f"tp {self.b} {x + dx + 2.5} {y + dy} {z + dz + 0.5}")

    def refuse(self):
        self.stand(self.origin)
        load = f"execute as {self.a} in {WILDS} positioned {spot(self.origin)} run ftbchunks"
        before = self.claim_at(self.origin)
        if self.owner.hex not in before or "Force Loaded: false" not in before:
            raise RuntimeError("expected an unforced party claim")
        self.report["refuse_load"] = self.server.run("force", f"{load} load")
        if self.report["refuse_load"].strip() != "Forceloaded chunks: 1":
            raise RuntimeError("did not acquire the force-loaded claim")
        try:
            result = self.report["refuse_move"] = self.request("refuse", MOVE_ENDS)
            if not any("turn off force loading" in line for line in result["chat"]):
                raise RuntimeError("expected a refusal for the force-loaded claim")
            self.report["refuse_home"] = self.home()
            self.report["refuse_look"] = self.look(self.origin)
        finally:
            self.report["refuse_unload"] = self.server.run("force", f"{load} unload")
            if self.claim_at(self.origin) != before:
                raise RuntimeError("could not restore the unforced party claim")

    def positions(self):
        # Record the actual arrival before the next phase can reposition either player.
        return {s.name: {"dimension": self.server.dimension(s.name), "pos": self.server.pos(s.name)}
                for s in self.pair.players.values()}

    def move(self):
        self.stand(self.origin)
        self.report["before_move"] = self.positions()
        tried = self.request("move", MOVE_ENDS)
        self.report.setdefault("moves", []).append(tried)
        if not any("Your base moved to" in line for line in tried["chat"]):
            raise SystemExit("move not confirmed, inspect both sites, players and undo record before retrying")
        self.report["after_move"] = self.positions()
        arrival, moved = next(iter(self.home().values()))
        self.report["moved_home"] = {"arrival": arrival, "origin": moved}
        self.report["shift"] = [b - a for a, b in zip(self.origin, moved)]
        shutil.copyfile(self.world / "data/coppermine_home_moves" / f"{self.owner}.dat", self.record)

    def roster(self, clients):
        require_clients(lambda cmd: self.server.run("roster", cmd), clients)

    def join_phase(self, phase, online):
        if phase in BRAVO_ONLY:
            # The split run logs Bravo out inside the moved base. In the online
            # control Bravo also took part in undo, so explicitly log out here.
            if phase == "mate_back" and online:
                self.roster(self.pair.players.values())
                self.pair.bravo.disconnect()
            self.pair.bravo.join_server(self.server.address)
            self.roster(self.pair.players.values() if online else [self.pair.bravo])
        else:
            self.pair.join()
            self.roster(self.pair.players.values())

    def restart(self):
        """Require a clean stop and released world before relaunching. Never end a hung process."""
        for session in self.pair.players.values():
            session.disconnect()
        for _ in range(10):
            if self.server.run("restart", "list").startswith("There are 0 "):
                break
            time.sleep(1)
        else:
            raise RuntimeError("players still online before restart")
        if not stop_and_verify(self.server.dir, self.server.rcon):
            raise RuntimeError("restart requires a verified shutdown")
        self.server.launch()
        self.pair.join()
        self.roster(self.pair.players.values())

    def after(self):
        moved = add(self.origin, self.shift)
        self.stand(moved)
        time.sleep(5)
        self.report["moved_look"] = self.look(moved)
        self.frame("2-moved", moved)
        self.report["moved_claims"] = {"new": self.claims(moved), "old": self.claims(self.origin)}
        self.report["moved_site"] = self.compare("Source", add(moved, LOW), self.shift)
        with self.hold(self.origin):
            self.report["old_site"] = self.compare("Target", add(self.origin, LOW))
            self.report["old_items"] = self.loose(self.origin)
        self.restart()
        self.report["restart_verified"] = True
        for session in self.pair.players.values():
            self.server.run("away", f"execute in minecraft:overworld run tp {session.name} 0 66 0")
            time.sleep(3)
            say(session, "home", "coppermine home wilds")
        time.sleep(10)
        self.report["restarted_look"] = self.look(moved)
        self.report["restarted_home"] = self.home()

    def mate(self):
        """Bravo, after the move: the respawn, the way home, the chest, and logging off inside the base in survival."""
        moved, bravo = add(self.origin, self.shift), self.pair.bravo
        found = self.report["mate"] = {"login": self.where()}
        self.server.run("mate", f"execute in minecraft:overworld run tp {self.b} 0 66 0")
        time.sleep(3)
        found["home_chat"] = say(bravo, "home", "coppermine home wilds")
        time.sleep(8)
        found["home"] = self.where()
        found["chest_opens"] = self.open_chest(moved)
        x, y, z = add(moved, (9, FLOOR, -9))
        self.server.run("mate", f"gamemode survival {self.b}")
        self.wilds("mate", f"tp {self.b} {x + 0.5} {y} {z + 0.5}")
        time.sleep(4)
        found["logoff"] = self.where()
        bravo.disconnect()

    def mate_back(self):
        """Bravo, after the revert: logs in where the base no longer is."""
        found = self.report["mate_back"] = {"login": []}
        for wait in (0, 5, 15):
            time.sleep(wait)
            found["login"].append({"after": wait, **self.where()})
        self.pair.bravo.frame("bravo-login", 5)
        found["home_chat"] = say(self.pair.bravo, "home", "coppermine home wilds")
        time.sleep(8)
        found["home"] = self.where()
        found["chest_opens"] = self.open_chest(self.origin)

    def where(self):
        return {"pos": self.server.pos(self.b), "dimension": self.server.dimension(self.b),
                "health": self.server.run("health", f"data get entity {self.b} Health").split()[-1],
                "respawn": [self.server.run("respawn", f"data get entity {self.b} Spawn{axis}").split()[-1] for axis in "XYZ"]}

    def open_chest(self, origin):
        """Whether Bravo's own client can open the base's chest, as a teammate without operator rights."""
        x, y, z = add(origin, add(CHEST, (0, 0, 2)))
        self.wilds("chest", f"tp {self.b} {x + 0.5} {y} {z + 0.5} facing {x + 0.5} {y - 1.12} {z - 1.5}")  # aimed from the feet, seen from the eyes
        self.server.run("chest", f"item replace entity {self.b} weapon.mainhand with minecraft:air")
        time.sleep(3)
        self.pair.bravo.act("chest", "key", "key.use", "click")
        time.sleep(2)
        opened = self.pair.bravo.screen_class()
        if opened:
            self.pair.bravo.frame(f"chest-{origin[0]}", 2)
            self.pair.bravo.act("chest", "raw-key", "key.keyboard.escape", "click")
        return opened

    @contextmanager
    def hold(self, origin):
        """Only the already generated, vacated site. Never remove a pre-existing ticket."""
        columns = self.columns(origin)

        def clear(x, z):
            return "is not marked for force loading" in self.wilds("hold", f"forceload query {x} {z}")

        def release(x, z):
            self.wilds("hold", f"forceload remove {x} {z}")
            if not clear(x, z):
                raise RuntimeError(f"cannot verify release at {x} {z}")

        if not all(clear(x, z) for x, _, z in columns):
            raise RuntimeError("unexpected force-loaded chunk or unknown ticket state")
        with ExitStack() as tickets:
            for x, _, z in columns:
                if not self.wilds("hold", f"forceload add {x} {z}").startswith("Marked chunk "):
                    raise RuntimeError(f"cannot confirm ticket at {x} {z}")
                tickets.callback(release, x, z)
            deadline = time.monotonic() + 60
            while not all(self.wilds("hold", f"execute if loaded {spot(p)}").startswith("Test passed")
                          for p in columns):
                if time.monotonic() >= deadline:
                    raise TimeoutError("vacated site did not load")
                time.sleep(1)
            yield

    def blocked(self):
        moved = add(self.origin, self.shift)
        self.stand(moved)
        old = f"execute as {self.a} in {WILDS} positioned {spot(self.origin)} run ftbchunks"
        if self.claim_at(self.origin) != "wilderness":
            raise RuntimeError("the old column is occupied or its claim is unknown")
        self.report["block_claim"] = self.server.run("block", f"{old} claim")
        if self.report["block_claim"].strip() != "Claimed chunks: 1":
            raise RuntimeError("failed to claim the old column")
        # Do not lift the blocker while an undo could still be pending.
        self.undo("revert_while_claimed", "was not moved back: the destination includes claimed land")
        self.report["block_unclaim"] = self.server.run("block", f"{old} unclaim")
        if self.claim_at(self.origin) != "wilderness":
            raise RuntimeError("failed to release the old column")
        self.link_refusal(moved)

    def link_refusal(self, moved):
        inside, partner, outside = (add(moved, pos) for pos in (*LINKS, OUTSIDE))

        def verify(a, b):
            peer = self.wilds("link", f"data get block {spot(a)} RemotePeer")
            if not peer.strip().endswith(f" {packed(b)}L"):
                raise RuntimeError(f"unexpected link at {spot(a)}")

        def link(a, b):
            self.wilds("link", f"data merge block {spot(a)} {{RemotePeer:{packed(b)}L}}")
            verify(a, b)

        def empty():
            if not self.wilds("link", f"execute if block {spot(outside)} minecraft:air").startswith("Test passed"):
                raise RuntimeError("expected air at the temporary link position")

        def remove():
            self.wilds("link", f"setblock {spot(outside)} minecraft:air")
            empty()

        verify(inside, partner)
        verify(partner, inside)
        empty()
        with ExitStack() as cleanup:
            placed = self.wilds("link", f"setblock {spot(outside)} coppermine:remote_conduit keep")
            if not placed.startswith("Changed the block at "):
                raise RuntimeError("could not confirm temporary conduit placement")
            cleanup.callback(remove)
            cleanup.callback(link, inside, partner)
            link(outside, inside)
            link(inside, outside)
            # An unconfirmed outcome leaves both blockers intact for inspection.
            pending = cleanup.pop_all()
            self.undo("revert_while_linked", "was not moved back: unlink the remote end")
            with pending:
                self.report["linked_look"] = self.look(moved)
        verify(partner, inside)

    def revert(self):
        moved = add(self.origin, self.shift)
        self.stand(moved)
        # Documented: anything changed since the move goes back to the snapshot.
        self.report["late_edit"] = self.wilds("edit", f"item replace block {spot(add(moved, CHEST))} container.1 with minecraft:emerald 5")
        self.report["before_revert"] = self.positions()
        self.undo("revert", "Your base is back where it was.")
        self.report["after_revert"] = self.positions()
        time.sleep(8)
        self.report["reverted_home"] = self.home()
        self.report["reverted_look"] = self.look(self.origin)
        self.frame("3-reverted", self.origin)
        self.report["reverted_site"] = self.compare("Source", add(self.origin, LOW))
        self.report["reverted_claims"] = {"old": self.claims(self.origin), "new": self.claims(moved)}
        with self.hold(moved):
            self.report["restored_ground"] = self.compare("Target", add(moved, LOW))
            self.report["ground_items"] = self.loose(moved)
        self.report["record_left"] = [p.name for p in (self.world / "data/coppermine_home_moves").glob("*")]


MOVE_ENDS = ("Your base moved to", "move not started", "timed out", "cancelled", "No safe", "Stand within",
             "stopped", "Wilds search failed", "Wilds search needs", "already running", "no base move",
             "home or team has changed", "needs a home", "finish moving back", "volume exceeds", "home set inside")
REVERT_ENDS = ("is back where it was", "was not moved back", "failed", "stopped", "no base move", "no undo",
               "could not be read", "already moving back", "Wait for the current Wilds search")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    for name in ("--alpha", "--server", "--digest", "--evidence"):
        parser.add_argument(name, required=True)
    parser.add_argument("--bravo", help="needed for base, mate and mate_back")
    parser.add_argument("--heap", default="3G")
    parser.add_argument("--phase", nargs="+", default=["all"], choices=("all", *PHASES))
    args = parser.parse_args()
    phases = PHASES if args.phase == ["all"] else args.phase
    if "all" in phases or (not args.bravo and any(p in ("base", *BRAVO_ONLY) for p in phases)):
        parser.error("run all alone with --bravo, or pass --bravo for base, mate and mate_back")
    pair = Pair(args)
    out = pair.evidence / "report.json"
    report = json.loads(out.read_text(encoding="utf-8")) if out.exists() else {}
    run = Move(pair, report)
    for phase in phases:
        print("phase", phase, flush=True)
        try:
            run.join_phase(phase, args.phase == ["all"])
            getattr(run, phase)()
        finally:
            out.write_text(json.dumps(report, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
