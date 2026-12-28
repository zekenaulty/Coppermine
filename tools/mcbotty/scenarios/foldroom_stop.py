"""#396 · Observe a paid Hall and three transfer paths while the door refuses pickup.

Use the dedicated disposable hall396 pair with fixtures/foldstop. Run pending and pause
on separate fresh worlds. Restart each stopped server and run resume on the same world.
"""
import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
from recovery_stop import stop_and_verify  # noqa: E402
import world_files  # noqa: E402
from foldroom_hall import (BILL, BOX, CENTER, FEED, PLATE, PLAYER, PRODUCT, SERVER, CLIENT,  # noqa: E402
                           Room, contents, press, put, read, require)
from industrial_line import gate  # noqa: E402
from industrial_wheels import _stacks, _tick  # noqa: E402


class Trial(Room):
    def __init__(self, evidence):
        require(all(p.resolve() == p.absolute() for p in (SERVER, CLIENT))
                and (SERVER / ".stopprobe").read_text().strip() == "hall396", "isolated probe required")
        super().__init__(evidence)

    def setup(self):
        require(not any(self.ev.iterdir()), "use a fresh evidence directory")
        self.r.wait_ready(timeout=900)
        require(self.s.status().get("input_isolation", {}).get("enabled"), "need isolated input")
        require(not any((SERVER / "world/playerdata").glob("*.dat"))
                and self.cmd("stopprobe") == "idle" and not (SERVER / "stop-trace.json").exists(), "fresh trial")
        self.cmd("gamerule doMobSpawning false")
        self.join()
        self.cmd("gamerule spawnChunkRadius 0")
        require(self.cmd("gamerule spawnChunkRadius").endswith(" 0"), "spawn retention")
        # Visit the landing before paying for work. Require a safe floor at both ends.
        self.cmd(f"tp {PLAYER} 392.5 -60 392.5 0 0")
        self.wait("landing", lambda: "Test passed" in self.cmd("execute if block 392 -61 392 grass_block"))
        self.s.act("landing-settle", "settle", 60)
        self.wait("old visit ended", lambda: "Test failed" in self.cmd("execute if loaded 40 -60 38"))
        self.cmd(f"tp {PLAYER} 31.5 -60 31.5 0 0")
        self.s.act("room-settle", "settle", 60)
        self.wait("room", lambda: "Test passed" in self.cmd("execute if loaded 40 -60 38"))
        # The initial spawn can leave livestock in the footprint even with new spawns disabled.
        area = "x=32,y=-63,z=32,dx=15,dy=12,dz=15"
        for animal in ("chicken", "pig", "cow", "sheep", "horse", "donkey"):
            self.cmd(f"tp @e[type=minecraft:{animal},{area}] 16.5 -60 16.5")
        require("Test failed" in self.cmd(f"execute if entity @e[type=!minecraft:player,{area}]"),
                "need a clear enclosure before placing the floor")
        self.enclosure()
        self.install()
        for z in (34, 38, 42):
            put(self.cmd, f"35 -59 {z}", "barrel")
            gate(self.cmd, f"34 -58 {z}", True)
            put(self.cmd, f"35 -58 {z}", "hopper[facing=down,enabled=false]")
        gate(self.cmd, "37 -58 42", True)
        put(self.cmd, "36 -58 42", "hopper[facing=west,enabled=false]")
        for pos, item in (("35 -58 34", "cobblestone"), ("35 -58 38", "granite"), ("36 -58 42", "diorite")):
            result = self.cmd(f"item replace block {pos} container.0 with {item} 64")
            require("Replaced a slot" in result, result)
        self.stand(39, 40, 65, 0)
        self.s.frame("controls", 12)
        require("Test failed" in self.cmd(f"execute if entity @e[type=minecraft:item,{area}]"), "setup drops")
        self.commission()

    def depart(self, mode):
        require(contents(read(self.cmd, CENTER)) == BILL and "HallDraw" not in read(self.cmd, CENTER), "bill")
        require(self.cmd("stopprobe " + mode) == mode, "not armed")
        require(press(self.s, "Draw 32"), "draw disabled")
        self.s.frame("paid", 2)

        def done():
            state = self.cmd("stopprobe")
            require(state in ("done", "armed"), state)
            return state == "done"

        self.wait("depart and unload", done, 300)
        self.s.frame("away", 12)
        require(self.cmd("stopprobe save") == "save", "no trace")
        data = json.loads((SERVER / "stop-trace.json").read_text())
        require(data["pause"] == (mode == "pause"), "wrong control")
        (self.ev / "trace.json").write_text(json.dumps(data, indent=2) + "\n")
        self.shutdown()
        check(data)
        self.saved_split(data, False)

    def shutdown(self):
        self.s.disconnect()
        self.wait("logout", lambda: self.cmd("list").startswith("There are 0 "))
        stop_and_verify(SERVER, self.r)

    def saved_split(self, data, finished, *, replay=False):
        world = SERVER / "world"
        chunk = world_files.chunk(world / "region", 2, 2)
        blocks = {(b["x"], b["y"], b["z"]): b for b in chunk["block_entities"]}
        center = blocks[40, -59, 38]
        plant = center["CopperlineRefiner"]
        draw = plant.get("HallDraw", {})
        lot = draw.get("Lot", {})
        require(not lot or lot["id"] == PRODUCT, "unknown lot")
        require(not plant["SharedTable"]["Items"], "unexpected grid stock")
        items = plant["SharedTable"].get("TableDrawerGroups", [])
        require(all(row["Type"]["id"] == PRODUCT for row in items), "unknown drawer stock")
        require(not center["RefineryHall"]["Repeat"] and center["RefineryHall"]["DryTurn"] == 1200,
                "formation lost")
        seated = blocks[38, -59, 38]["Bedplate"]
        require(seated["id"] == PLATE and seated["count"] == 1 and "Bedplate" not in blocks[42, -59, 38],
                "plate mismatch")
        owner, = (world / "playerdata").glob("*.dat")
        bag = world_files.read(owner)["Inventory"]
        require(not any(i["id"] == PLATE for i in bag), "carried plate")
        carried = sum(i["count"] for i in bag if i["id"] == PRODUCT)
        loose = world_files.chunk(world / "entities", 2, 2)
        require(not any(e["id"] == "minecraft:item" for e in (loose or {}).get("Entities", [])), "room drops")

        def stock(x, y, z, item):
            block = blocks[x, y, z]
            require(block["id"] == ("minecraft:barrel" if y == -59 else "minecraft:hopper"), "container")
            require(all(i["id"] == item for i in block["Items"]), "foreign stack")
            return sum(i["count"] for i in block["Items"])

        require(not stock(39, -59, 36, PRODUCT), "unpaid stock")
        split = dict(travel=draw.get("Travel", 0), lot=lot.get("count", 0), drawer=sum(i["Quantity"] for i in items),
                     box=stock(41, -59, 36, PRODUCT), free=stock(35, -58, 34, "minecraft:cobblestone"),
                     out=stock(35, -59, 34, "minecraft:cobblestone"), locked=stock(35, -58, 38, "minecraft:granite"),
                     under=stock(35, -59, 38, "minecraft:granite"), feeder=stock(36, -58, 42, "minecraft:diorite"),
                     receiver=stock(35, -58, 42, "minecraft:diorite"), below=stock(35, -59, 42, "minecraft:diorite"))
        wanted = dict(travel=0, lot=0, drawer=0, box=0, free=0, out=64, locked=64, under=0,
                      feeder=0, receiver=64, below=0) if finished else {k: data["atUnload"][k] for k in split}
        require(split == wanted and carried == (32 if finished else 0), f"stopped split {split}, held {carried}")
        row = dict(chunkTime=chunk["LastUpdate"], levelTime=world_files.read(world / "level.dat")["Data"]["Time"],
                   plate=1, drops=0, carried=carried, **split)
        name = "collected" if finished else "departed"
        path = self.ev / f"{name}.json"
        if replay:
            require(json.loads(path.read_text()) == row, "stopped save changed after the initial read")
        else:
            path.write_text(json.dumps(row, indent=2) + "\n")

    def resume(self):
        require((self.ev / "departed.json").is_file() and not (self.ev / "collected.json").exists(),
                "need one verified departure before return")
        require(self.s.status().get("input_isolation", {}).get("enabled"), "need isolated input")
        data = json.loads((self.ev / "trace.json").read_text())
        require(data == json.loads((SERVER / "stop-trace.json").read_text()), "wrong save")
        check(data)
        self.r.wait_ready(timeout=900)
        require(self.cmd("list").startswith("There are 0 ") and not self.s.status()["in_world"]
                and self.cmd("stopprobe") == "idle", "expected restarted server and disconnected client")
        self.s.join_server(self.address)
        self.s.wait_for("world clock", lambda v: v["in_world"] and self.s.bridge.game_time() is not None,
                        timeout=150)
        self.s.act("arrival", "settle", 45)
        require(self.cmd("list").endswith(": " + PLAYER), "unexpected player")
        self.stand(40, 42, 180, 17)
        if data["pause"]:
            paid = read(self.cmd, CENTER, "CopperlineRefiner.HallDraw")
            require("4672.0f" in paid and PRODUCT in paid and "count: 32" in paid, "lost paid job")
            start = _tick(self.cmd)
            self.s.frame("paused", 12)
            self.wait("powered hold", lambda: _tick(self.cmd) - start >= 100)
            require(read(self.cmd, CENTER, "CopperlineRefiner.HallDraw") == paid and not contents(read(self.cmd, CENTER))
                    and read(self.cmd, BOX, "Items") == "[]", "job moved")
            require(_stacks(read(self.cmd, "35 -58 42", "Items"), {"minecraft:diorite"})
                    == {"minecraft:diorite": data["before"]["receiver"]}, "receiver changed while stopped")
            self.record(step="resumed", first=start, last=_tick(self.cmd), paid=paid)
            gate(self.cmd, "40 -59 39", False)
            gate(self.cmd, "37 -58 42", False)
        self.wait("box", lambda: _stacks(read(self.cmd, BOX, "Items"), {PRODUCT}) == {PRODUCT: 32})
        self.verify(False)
        self.collect()
        self.wait("remaining transfers", lambda: all(read(self.cmd, pos, "Items") == "[]"
                  for pos in ("35 -58 34", "36 -58 42")), 180)
        self.verify(True)
        self.shutdown()
        self.saved_split(data, True)


def check(data):
    start, end = data["departed"], data["end"]
    before, pause = data["before"], data["pause"]
    require(start <= data["unavailable"] <= end and start <= data["unload"] <= end
            and data["producingBefore"] and data["unassigned"] == data["pending"] == end - start + 1, "incomplete waiting interval")
    changes = data["changes"]
    require(changes[0]["tick"] == start and changes[0]["ticking"] and not changes[-1]["ticking"]
            and [r["tick"] for r in changes] == sorted({r["tick"] for r in changes})
            and changes[-1]["tick"] <= end, "incomplete clock")
    require(before == dict(travel=4672, lot=32, drawer=0, box=0, free=63, out=1, locked=64, under=0,
                           feeder=63, receiver=1, below=0, pause=False, pushing=True), "wrong release phase")
    require(changes[0]["stock"] == dict(before, pause=pause, pushing=not pause), "departure changed stock")
    available = [r["stock"] for r in changes if "stock" in r]
    require(all(("stock" in r) == (r["tick"] < data["unavailable"]) for r in changes)
            and available[-1] == data["atUnload"], "unobserved split")
    for row in available:
        require(row["free"] + row["out"] == 64 and row["locked"] == 64 and row["under"] == 0
                and row["feeder"] + row["receiver"] == 64 and row["below"] == 0
                and row["lot"] + row["drawer"] + row["box"] == 32, "stock drift")
        require(row["pause"] == pause and row["pushing"] != pause, "lost control")
        if pause:
            require(row == dict(available[0], free=row["free"], out=row["out"]), "suspended job moved")
    last = data["atUnload"]
    require(last["out"] > before["out"], "no tick opportunity")
    if not pause:
        require(last["receiver"] > before["receiver"] and last["lot"] == 0 and last["travel"] == 0
                and any(r["travel"] == 4736 for r in available), "missing post-departure work")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("pending", "pause", "resume", "verify"))
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    trial = Trial(args.evidence)
    if args.mode == "verify":
        # Run only after the server launcher exits. RCON can close before the last world write.
        trace = json.loads((trial.ev / "trace.json").read_text())
        require(trace == json.loads((SERVER / "stop-trace.json").read_text()), "wrong save")
        check(trace)
        trial.saved_split(trace, (trial.ev / "collected.json").is_file(), replay=True)
    elif args.mode == "resume":
        trial.resume()
    else:
        trial.setup()
        trial.depart(args.mode)
