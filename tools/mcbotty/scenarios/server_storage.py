"""#392 and #379: storage upgrades and compressed fuel on a dedicated server, across a restart.

python scenarios/server_storage.py --client runs/qa-client-NAME --server runs/qa-server-NAME --digest DIGEST
                                   --evidence EVIDENCE_DIR
Needs a running flat-world server and a client prepared with --user, as for server_profile_jei.py. RCON builds the scene;
a survival player who isn't an operator does every upgrade by hand, with two kits in hand, so one must be left over:
  named     a named Copper chest facing north, holding a damaged, named sword, a potion, cobblestone and, in its last
            slot, diamonds, takes an Iron kit: the same block faces the same way and holds the same things
  wrong     the Iron kit left over, on that Iron chest: refused, nothing changes and the kit stays
  line      a Copper barrel in a running hopper line (chest, hopper, barrel, hopper, chest) takes an Iron kit while
            cobblestone passes through: none is lost or added, and the line keeps delivering afterwards
  full      a Gold chest with 64 cobblestone in all 81 slots takes a Diamond kit: all 5,184 stay
  double    a vanilla double chest refuses a Copper kit: nothing changes and both kits stay
  idle      a furnace burns one charcoal of a 1x Compressed Charcoal, then its input is taken out and the flame dies
  burning   a second furnace is part way through a burn when the server stops
Then the player leaves, the server restarts from disk and the player joins again:
  restart   every container and the idle furnace hold exactly what they held; the burning one lost no fuel
  resume    cobblestone in the idle furnace lights it from the reserve, which falls by one
  break     the player breaks the named chest with an axe and picks everything up: each stack is there once
  return    the idle furnace is broken: the charcoal picked up is what its reserve held
report.json holds every reading and verdict, and server-commands.jsonl every command.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client  # noqa: E402
import ui  # noqa: E402
from server_profile_jei import close, found, screen_name  # noqa: E402
from two_players import Server  # noqa: E402

IN = "execute in minecraft:overworld run "
NAMED, LINE, FULL, DOUBLE, IDLE, BURNING = "0 -60 3", "4 -60 3", "8 -60 3", "12 -60 3", "16 -60 3", "20 -60 3"
SOURCE, FEED, DRAIN, SINK = "4 -58 3", "4 -59 3", "4 -61 3", "5 -61 3"
SWORD = ("minecraft:diamond_sword[minecraft:custom_name='\"Keepsake\"',minecraft:damage=100,"
         "minecraft:enchantments={levels:{'minecraft:sharpness':3}}]")
POTION = 'minecraft:potion[minecraft:potion_contents={potion:"minecraft:swiftness"}]'
KEPT = (0, 20, 30, 44)
COBBLE = "minecraft:cobblestone"


class Scene:
    def __init__(self, server, session, player, report):
        self.server, self.session, self.player, self.report = server, session, player, report

    def rcon(self, step, command):
        return self.server.run(step, IN + command)

    def count(self, pos, item):
        """How many of item a container's first 54 slots hold, counted by the server. Vanilla's container.* slots stop
        there, so a deeper container needs deep()."""
        match = re.search(r"count: (\d+)", self.rcon("count", f"execute if items block {pos} container.* {item}"))
        return int(match.group(1)) if match else 0

    def deep(self, pos):
        """Occupied slots and total items of a container of any size, from its saved data."""
        counts = [int(n) for n in re.findall(r"count: (\d+), Slot: \d+b", self.data(pos, "Items") or "")]
        return [len(counts), sum(counts)]

    def is_block(self, pos, state):
        return self.rcon("block", f"execute if block {pos} {state}").startswith("Test passed")

    def data(self, pos, path):
        reply = self.rcon("data", f"data get block {pos} {path}".rstrip())  # a trailing space is a syntax error
        return reply.split("block data: ", 1)[1] if "block data: " in reply else None

    def named(self):
        return {"name": self.data(NAMED, "CustomName"),
                "slots": {slot: self.data(NAMED, f"Items[{{Slot:{slot}b}}]") for slot in KEPT}}

    def furnace(self, pos):
        text = self.data(pos, "") or ""
        burn, units = re.search(r"\bBurnTime: (\d+)", text), re.search(r"units: (\d+)L", text)
        base = re.search(r'base: "([^"]+)"', text)
        return {"burn": int(burn.group(1)) if burn else 0, "units": int(units.group(1)) if units else 0,
                "base": base.group(1) if base else None}

    def line(self):
        return {name: self.count(pos, COBBLE) for name, pos in
                (("source", SOURCE), ("feed", FEED), ("barrel", LINE), ("drain", DRAIN), ("sink", SINK))}

    def face(self, pos):
        x, y, z = map(int, pos.split())
        self.rcon("face", f"tp {self.player} {x}.5 {y} {z - 2}.5 0 29.2")
        time.sleep(1)

    def kit(self, pos, tier):
        """Use a fresh pair of kits on the container, and return how many are left."""
        item = f"coppermine:{tier}_storage_upgrade"
        self.server.run("kit", f"clear {self.player}")
        self.server.run("kit", f"item replace entity {self.player} hotbar.0 with {item} 2")
        self.session.act("kit", "key", "key.hotbar.1", "click")
        self.face(pos)
        self.session.act("kit", "key", "key.use", "click")
        time.sleep(1)
        return found(self.server, self.player, item)

    def verdict(self, step, ok, **facts):
        self.report[step] = {"pass": bool(ok), **facts}
        print(step, "PASS" if ok else "FAIL", json.dumps(facts))


def build(scene):
    r, player = scene.rcon, scene.player
    for command in ("difficulty peaceful", "gamerule doDaylightCycle false", "gamerule doMobSpawning false",
                    "gamerule doTileDrops true", "time set 6000", "weather clear", f"gamemode survival {player}",
                    f"clear {player}", f"tp {player} 10 -60 0"):
        r("setup", command)
    time.sleep(2)
    for command in ("fill -2 -60 -2 22 -56 6 minecraft:air", "fill -2 -61 -2 22 -61 6 minecraft:smooth_stone",
                    "kill @e[type=item]",
                    f"setblock {NAMED} coppermine:copper_chest[facing=north]",
                    f"data modify block {NAMED} CustomName set value '\"Named chest\"'",
                    f"setblock {FULL} coppermine:gold_chest[facing=north]",
                    f"setblock {DOUBLE} minecraft:chest[facing=north,type=left]",
                    "setblock 13 -60 3 minecraft:chest[facing=north,type=right]",
                    f"setblock {LINE} coppermine:copper_barrel[facing=north]",
                    f"setblock {SINK} minecraft:barrel", f"setblock {DRAIN} minecraft:hopper[facing=east]",
                    f"setblock {IDLE} minecraft:furnace[facing=north]",
                    f"setblock {BURNING} minecraft:furnace[facing=north]"):
        r("build", command)
    for slot, item, count in ((0, SWORD, 1), (20, POTION, 1), (30, COBBLE, 64), (44, "minecraft:diamond", 7)):
        r("stock", f"item replace block {NAMED} container.{slot} with {item} {count}")
    for slot in range(81):
        r("stock", f'data modify block {FULL} Items append value {{Slot:{slot}b,id:"{COBBLE}",count:64}}')
    r("stock", f"item replace block {DOUBLE} container.3 with minecraft:diamond 5")
    for pos in (IDLE, BURNING):
        r("stock", f"item replace block {pos} container.0 with {COBBLE} 64")
        r("stock", f"item replace block {pos} container.1 with coppermine:compressed_charcoal_1")


def upgrades(scene):
    session = scene.session
    before = scene.named()
    left = scene.kit(NAMED, "iron")
    after = scene.named()
    scene.verdict("named", left == 1 and after == before and all(before["slots"].values()) and before["name"]
                  and scene.is_block(NAMED, "coppermine:iron_chest[facing=north]"), kits_left=left, before=before, after=after)
    session.frame("named-upgraded", 2)

    left = scene.kit(NAMED, "iron")
    again = scene.named()
    scene.verdict("wrong", left == 2 and again == before
                  and scene.is_block(NAMED, "coppermine:iron_chest[facing=north]"), kits_left=left)
    session.frame("wrong-tier", 1)

    # Start the line only now, so the kit lands while cobblestone is on its way through.
    scene.rcon("line", f"setblock {FEED} minecraft:hopper[facing=down]")
    scene.rcon("line", f"setblock {SOURCE} minecraft:chest")
    for slot in range(4):
        scene.rcon("line", f"item replace block {SOURCE} container.{slot} with {COBBLE} 64")
    start = scene.line()
    left = scene.kit(LINE, "iron")
    upgraded = scene.is_block(LINE, "coppermine:iron_barrel[facing=north]")
    # Freeze the game so the five counts are of one moment.
    scene.rcon("line", "tick freeze")
    middle = scene.line()
    scene.rcon("line", "tick unfreeze")
    time.sleep(8)
    scene.rcon("line", "tick freeze")
    later = scene.line()
    scene.rcon("line", "tick unfreeze")
    scene.verdict("line", left == 1 and upgraded and sum(middle.values()) == sum(later.values()) == 256
                  and middle["source"] > 0 and later["sink"] > middle["sink"], kits_left=left, start=start,
                  after_upgrade=middle, eight_seconds_on=later)

    held = scene.deep(FULL)
    left = scene.kit(FULL, "diamond")
    now = scene.deep(FULL)
    scene.verdict("full", left == 1 and held == now == [81, 81 * 64]
                  and scene.is_block(FULL, "coppermine:diamond_chest[facing=north]"), kits_left=left, before=held, after=now)

    left = scene.kit(DOUBLE, "copper")
    scene.verdict("double", left == 2 and scene.count(DOUBLE, "minecraft:diamond") == 5
                  and scene.is_block(DOUBLE, "minecraft:chest[facing=north,type=left]")
                  and scene.is_block("13 -60 3", "minecraft:chest[facing=north,type=right]"), kits_left=left)
    session.frame("double-refused", 1)


def fuel(scene):
    """Take the idle furnace's input and let its flame run out, at five times the normal tick rate."""
    scene.rcon("fuel", "tick rate 100")
    scene.rcon("fuel", f"item replace block {IDLE} container.0 with minecraft:air")
    deadline = time.monotonic() + 90
    while scene.furnace(IDLE)["burn"] and time.monotonic() < deadline:
        time.sleep(1)
    scene.rcon("fuel", "tick rate 20")
    idle = scene.furnace(IDLE)
    scene.verdict("idle", idle["burn"] == 0 and idle["units"] > 0 and idle["base"] == "minecraft:charcoal", furnace=idle)


def snapshot(scene):
    return {"named": scene.named(), "full": scene.deep(FULL), "double": scene.count(DOUBLE, "minecraft:diamond"),
            "line_total": sum(scene.line().values()), "idle": scene.furnace(IDLE)}


def pick_up(scene, pos):
    x, y, z = pos.split()
    for _ in range(3):
        scene.rcon("pick-up", f"tp {scene.player} {x}.5 {y} {z}.5 0 29.2")
        time.sleep(1.5)


def mine(scene, pos, tool, seconds):
    scene.server.run("mine", f"clear {scene.player}")
    scene.server.run("mine", f"item replace entity {scene.player} hotbar.0 with {tool}")
    scene.session.act("mine", "key", "key.hotbar.1", "click")
    scene.face(pos)
    scene.session.act("mine", "key", "key.attack", "down")
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline and not scene.is_block(pos, "minecraft:air"):
        time.sleep(0.3)
    scene.session.act("mine", "key", "key.attack", "up")
    return scene.is_block(pos, "minecraft:air")


def after_restart(scene, before, burning):
    session, server, player = scene.session, scene.server, scene.player
    now, hot = snapshot(scene), scene.furnace(BURNING)
    whole = lambda f: f["units"] * 1600 + f["burn"]  # noqa: E731 - fuel left, in ticks; charcoal burns 1,600
    used = whole(burning) - whole(hot)
    scene.verdict("restart", now == before and before["idle"]["units"] > 0 and whole(burning) > 0
                  and 0 <= used < 1600, before=before, after=now, burning_before=burning,
                  burning_after=hot, burning_ticks_used=used)
    scene.server.run("open", f"clear {player}")
    scene.face(NAMED)
    session.act("open", "key", "key.use", "click")
    time.sleep(1.5)
    scene.report["restart"]["screen"] = screen_name(session)
    session.frame("named-after-restart", 2)
    close(session)

    idle = scene.furnace(IDLE)
    scene.rcon("resume", f"item replace block {IDLE} container.0 with {COBBLE} 1")
    time.sleep(12)
    lit, smelted = scene.furnace(IDLE), scene.count(IDLE, "minecraft:stone")
    scene.verdict("resume", lit["units"] == idle["units"] - 1 and lit["burn"] > 0 and smelted > 0, before=idle, after=lit,
                  stone=smelted)

    broken = mine(scene, NAMED, "minecraft:netherite_axe", 15)
    pick_up(scene, NAMED)
    session.frame("picked-up", 2)
    got = {item: found(server, player, item) for item in (SWORD, POTION, COBBLE, "minecraft:diamond",
                                                          "coppermine:iron_chest", "minecraft:diamond_sword")}
    scene.verdict("break", broken and list(got.values()) == [1, 1, 64, 7, 1, 1], broken=broken, picked_up=got)

    units = scene.furnace(IDLE)["units"]
    broken = mine(scene, IDLE, "minecraft:netherite_pickaxe", 15)
    pick_up(scene, IDLE)
    got = found(server, player, "minecraft:charcoal")
    scene.verdict("return", broken and got == units, units=units, charcoal=got)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    for name in ("--client", "--server", "--digest", "--evidence"):
        parser.add_argument(name, required=True)
    parser.add_argument("--heap", default=coppermine_client.SERVER_HEAP)
    args = parser.parse_args()
    evidence = Path(args.evidence)
    evidence.mkdir(parents=True, exist_ok=True)
    player = coppermine_client.client_user(args.client)
    server = Server(args.server, evidence, args.digest, args.heap)
    session = ui.Session(args.client, evidence / "client", player)
    report = {}
    scene = Scene(server, session, player, report)
    session.join_server(server.address)
    try:
        close(session)
        build(scene)
        upgrades(scene)
        fuel(scene)
        time.sleep(3)
        before, burning = snapshot(scene), scene.furnace(BURNING)
        session.disconnect()
        report["hang"] = server.stop("restart")
        time.sleep(10)  # let the old server's Gradle run finish and release the world
        server.launch()
        session.join_server(server.address)
        time.sleep(5)
        after_restart(scene, before, burning)
    finally:
        steps = [v["pass"] for v in report.values() if isinstance(v, dict) and "pass" in v]
        report["pass"] = len(steps) == 10 and all(steps)
        (evidence / "report.json").write_text(json.dumps(report, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    print("RESULT", "PASS" if report["pass"] else "FAIL")


if __name__ == "__main__":
    main()
