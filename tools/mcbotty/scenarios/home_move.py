"""#285: move a whole Wilds base with /coppermine rtp home move, then bring it back, on a dedicated server.

python scenarios/home_move.py --alpha runs/qa-client-alpha --bravo runs/qa-client-bravo --server runs/qa-server-NAME
                              --digest DIGEST --evidence EVIDENCE_DIR [--heap 3G] [--phase all|PHASE ...]
Needs a fresh Hub-preset server running from DIGEST and two launched clients with their own --user and --port. Alpha is
the operator, Bravo an ordinary teammate. Every block of both 48 x 49 x 48 sites is read from the flushed region files
and compared with the undo snapshot. Phases, in order:
  base    Alpha founds a Wilds home and Bravo joins the party. The base gets storage, a loaded furnace, four large
          water wheels on a flume, a linked pair of remote conduits, a frame, an armor stand, a named cow, both
          players' respawns, and claims
  refuse  the move stops, changing nothing, for a force-loaded claim
  move    Alpha stands in the base while it moves; Bravo is offline, with a respawn inside it
  after   both sites, claims, loose items, entities, respawns and the wheels; then a restart, and both go home
  blocked the revert refuses while an old column is claimed, and while a conduit links outside the base
  revert  it then works, and both sites are compared again
mate and mate_back need Bravo's client only, and base needs both. The rest need only Alpha's: leave --bravo out. Two
clients, a server and a Wilds search do not fit in 16 GB, so close one client before launching the other.
  mate       after `after`: Bravo's respawn, the way home and the chest, then logs off inside the moved base
  mate_back  after `revert`: where Bravo logs in, and the way home
report.json holds every result.
"""
import argparse
import json
import re
import shutil
import sys
import time
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import world_files  # noqa: E402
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

    def wilds(self, step, command):
        return self.server.run(step, f"execute in {WILDS} run {command}")

    def home(self):
        """The party's Wilds address, from the saved registry: (arrival, origin)."""
        self.server.run("flush", "save-all flush")
        time.sleep(3)
        homes = world_files.read(self.world / "data/coppermine_homes.dat")["data"]["Homes"]
        owner = self.report.get("owner")
        return {",".join(map(str, e["Owner"])): (unpacked(e["Pos"]), unpacked(e["Origin"])) for e in homes
                if e["Home"].lower() == "wilds" and (not owner or ",".join(map(str, e["Owner"])) == owner)}

    def area(self, low):
        self.server.run("flush", "save-all flush")
        time.sleep(4)
        return world_files.area(self.world / "dimensions/coppermine/wilds/region", low, add(low, add(HIGH, (24, 24, 24))))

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
        return "wilderness" if "ilderness" in text else re.sub(r"\s+", " ", text)[:160]

    def claims(self, origin):
        return {f"{dx},{dz}": self.claim_at(add(origin, (dx, 0, dz))) for dx in (-24, 0, 23) for dz in (-24, 0, 23)}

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
        if command == MOVE:  # it asks first, unless something blocks it
            time.sleep(3)
            if any("Move your whole base?" in line for line in alpha.chat_since(mark)):
                alpha.act(name, "command", MOVE + " confirm")
        while time.monotonic() - started < limit:
            lines = alpha.chat_since(mark)
            if any(end in line for line in lines for end in ends):
                break
            time.sleep(2)
        lines = [line for line in alpha.chat_since(mark) if "Coppermine" in line]
        return {"seconds": round(time.monotonic() - started), "chat": [lines[0], *lines[-2:]] if len(lines) > 3 else lines}

    def stand(self, origin):
        x, y, z = self.report["arrival"]
        dx, dy, dz = (b - a for a, b in zip(self.origin, origin))
        self.wilds("stand", f"tp {self.a} {x + dx + 0.5} {y + dy} {z + dz + 0.5}")
        if self.b in self.online():
            self.wilds("stand", f"tp {self.b} {x + dx + 2.5} {y + dy} {z + dz + 0.5}")

    def refuse(self):
        self.stand(self.origin)
        load = f"execute as {self.a} in {WILDS} positioned {spot(self.origin)} run ftbchunks"
        self.report["refuse_load"] = self.server.run("force", f"{load} load")
        self.report["refuse_move"] = self.request("refuse", MOVE_ENDS)
        self.report["refuse_home"] = self.home()
        self.report["refuse_look"] = self.look(self.origin)
        self.report["refuse_unload"] = self.server.run("force", f"{load} unload")

    def move(self):
        self.stand(self.origin)
        for _ in range(3):
            tried = self.request("move", MOVE_ENDS)
            self.report.setdefault("moves", []).append(tried)
            if any("Your base moved to" in line for line in tried["chat"]):
                break
        else:
            raise SystemExit("the base did not move")
        arrival, moved = next(iter(self.home().values()))
        self.report["moved_home"] = {"arrival": arrival, "origin": moved}
        self.report["shift"] = [b - a for a, b in zip(self.origin, moved)]
        shutil.copyfile(next((self.world / "data/coppermine_home_moves").glob("*.dat")), self.record)

    def after(self):
        moved = add(self.origin, self.shift)
        self.stand(moved)
        time.sleep(5)
        self.report["moved_look"] = self.look(moved)
        self.frame("2-moved", moved)
        self.report["moved_claims"] = {"new": self.claims(moved), "old": self.claims(self.origin)}
        self.report["moved_site"] = self.compare("Source", add(moved, LOW), self.shift)
        self.hold(self.origin, "add")
        self.report["old_site"] = self.compare("Target", add(self.origin, LOW))
        self.report["old_items"] = self.loose(self.origin)
        self.hold(self.origin, "remove")
        self.report["restart_hang"] = self.pair.restart("restart")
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

    def hold(self, origin, verb):
        a, b = add(origin, LOW), add(origin, HIGH)
        self.wilds("hold", f"forceload {verb} {a[0]} {a[2]} {b[0]} {b[2]}")
        time.sleep(5)

    def blocked(self):
        moved = add(self.origin, self.shift)
        self.stand(moved)
        old = f"execute as {self.a} in {WILDS} positioned {spot(self.origin)} run ftbchunks"
        self.report["block_claim"] = self.server.run("block", f"{old} claim")
        self.report["revert_while_claimed"] = self.request("revert", REVERT_ENDS, "coppermine rtp home revert", 200)
        self.report["block_unclaim"] = self.server.run("block", f"{old} unclaim")
        inside, partner, outside = (add(moved, pos) for pos in (*LINKS, OUTSIDE))
        link = lambda a, b: self.wilds("link", f"data merge block {spot(a)} {{RemotePeer:{packed(b)}L}}")
        self.wilds("link", f"setblock {spot(outside)} coppermine:remote_conduit")
        link(inside, outside), link(outside, inside)
        self.report["revert_while_linked"] = self.request("revert", REVERT_ENDS, "coppermine rtp home revert", 200)
        self.report["linked_look"] = self.look(moved)
        link(inside, partner)
        self.wilds("link", f"setblock {spot(outside)} minecraft:air")

    def revert(self):
        moved = add(self.origin, self.shift)
        self.stand(moved)
        # Documented: anything changed since the move goes back to the snapshot.
        self.report["late_edit"] = self.wilds("edit", f"item replace block {spot(add(moved, CHEST))} container.1 with minecraft:emerald 5")
        self.report["revert"] = self.request("revert", REVERT_ENDS, "coppermine rtp home revert", 200)
        time.sleep(8)
        self.report["reverted_home"] = self.home()
        self.report["reverted_look"] = self.look(self.origin)
        self.frame("3-reverted", self.origin)
        self.report["reverted_site"] = self.compare("Source", add(self.origin, LOW))
        self.report["reverted_claims"] = {"old": self.claims(self.origin), "new": self.claims(moved)}
        self.hold(moved, "add")
        self.report["restored_ground"] = self.compare("Target", add(moved, LOW))
        self.report["ground_items"] = self.loose(moved)
        self.hold(moved, "remove")
        self.report["record_left"] = [p.name for p in (self.world / "data/coppermine_home_moves").glob("*")]


MOVE_ENDS = ("Your base moved to", "move not started", "move stopped", "timed out", "cancelled", "No safe", "Stand within", "stopped")
REVERT_ENDS = ("is back where it was", "was not moved back", "failed", "stopped", "no base move")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    for name in ("--alpha", "--server", "--digest", "--evidence"):
        parser.add_argument(name, required=True)
    parser.add_argument("--bravo", help="needed for base, mate and mate_back")
    parser.add_argument("--heap", default="3G")
    parser.add_argument("--phase", nargs="+", default=["all"], choices=("all", *PHASES))
    args = parser.parse_args()
    pair = Pair(args)
    out = pair.evidence / "report.json"
    report = json.loads(out.read_text(encoding="utf-8")) if out.exists() else {}
    run = Move(pair, report)
    for phase in PHASES if args.phase == ["all"] else args.phase:
        print("phase", phase, flush=True)
        try:
            if phase in BRAVO_ONLY:
                pair.bravo.join_server(pair.server.address)
            else:
                pair.join()  # a player already in the world stays there
            getattr(run, phase)()
        finally:
            out.write_text(json.dumps(report, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
