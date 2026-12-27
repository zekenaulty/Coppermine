"""#396 · Can a player change a full output barrel and walk out with both orders?

Use a new hall396 disposable flat pair only. Console supplies the same rig as foldroom_hall
and two exact bills. Both orders and the whole service visit use ordinary Survival controls.
"""
import argparse
import json
from pathlib import Path
import re
import sys
import time

sys.path.insert(0, str(Path(__file__).resolve().parent))
from foldroom_hall import (  # noqa: E402
    BILL, BOX, CENTER, CLIENT, FEED, LEFT, PLATE, PLAYER, PRODUCT, RIGHT, SERVER, Room, _stacks, _tick,
    close, contents, number, press, read, release, require, use, world_files,
)

BARREL = "minecraft:barrel"
AXE = "minecraft:iron_axe"
IRON = "minecraft:iron_ingot"
PIPE = "41 -59 37"
ZONE = "@e[type=item,x=33,y=-62,z=32,dx=14,dy=9,dz=15]"


class Service(Room):
    def setup(self):
        require(all(p.resolve() == p.absolute() for p in (SERVER, CLIENT)), "unexpected run path")
        require(self.s.status()["input_isolation"]["enabled"], "expected isolated input")
        self.join()
        self.cmd("gamerule spawnChunkRadius 0")
        self.cmd("clear " + PLAYER)
        self.cmd("curios clear " + PLAYER)
        self.cmd(f"item replace entity {PLAYER} hotbar.3 with {IRON} 13")
        self.cmd(f"item replace entity {PLAYER} hotbar.5 with {AXE}")
        self.enclosure()
        self.install()
        self.commission()
        self.order()

    def second(self):
        self.verify(False)
        for i, (item, count) in enumerate(BILL.items()):
            result = self.cmd(f"item replace block {FEED} container.{i} with {item} {count}")
            require("Replaced a slot" in result, result)
        self.wait("second bill", lambda: contents(read(self.cmd, CENTER)) == BILL)
        require(read(self.cmd, FEED, "Items") == "[]", "feed not empty")
        self.stand(43, 38, 90, 48)
        use(self.s)
        self.wait("panel", lambda: self.s.screen_class().endswith("RefineryHallScreen"), 25)
        self.s.frame("second-bill", 8)
        self.record(step="second-bill", bill=BILL)
        require(press(self.s, "Draw 32"), "second draw disabled")
        self.wait("retained output", lambda: contents(read(self.cmd, CENTER)) == {PRODUCT: 32})
        self.s.frame("blocked", 10)
        close(self.s)
        start = self.account("blocked", 32, 32, 0)
        self.wait("blocked at least 40 ticks", lambda: _tick(self.cmd) >= start + 40)
        self.account("still-blocked", 32, 32, 0)

    def carried(self, item):
        pack = self.cmd(f"data get entity {PLAYER} Inventory")
        require(pack.endswith("]") and pack.count("{") == pack.count("}"), "incomplete inventory")
        entries = [row for row in re.findall(r"\{[^{}]*\}", pack) if f'id: "{item}"' in row]
        require(len(entries) == pack.count(f'id: "{item}"'), "unexpected components")
        return sum(int(number(row, "count")) for row in entries)

    def account(self, label, drawer, box, pack, lifted=0):
        tick = _tick(self.cmd)
        refiner = read(self.cmd, CENTER)
        require(number(refiner, "DryTurn") == 1200 and "HallDraw" not in refiner and "Repeat: 0b" in refiner
                and contents(refiner) == ({PRODUCT: drawer} if drawer else {}), "drawer or paid order")
        require(read(self.cmd, CENTER, "CopperlineRefiner.SharedTable.Items") == "[]", "stock on grid")
        require(read(self.cmd, LEFT).count(PLATE) == 1 and PLATE not in read(self.cmd, RIGHT), "plate moved")
        require(read(self.cmd, FEED, "Items") == "[]", "feed changed")
        if lifted:
            require("Test passed" in self.cmd(f"execute if block {BOX} air"), "barrel still present")
        else:
            items = _stacks(read(self.cmd, BOX, "Items"), {PRODUCT})
            require(items == ({PRODUCT: box} if box else {}), "wrong collection barrel")
        require(self.carried(PRODUCT) == pack and self.carried(BARREL) == lifted
                and not self.carried(PLATE) and self.carried(IRON) == 13 and drawer + box + pack == 64,
                "check products, recovered barrel, plate and iron")
        require("Test failed" in self.cmd(f"execute if entity {ZONE}"), "loose items in workshop")
        for pos in (PIPE, "41 -59 38", "39 -59 37", "39 -59 38"):
            require("Test passed" in self.cmd(f"execute if block {pos} {PRODUCT}"), "line changed")
        route = read(self.cmd, PIPE, "Ports.item.north.InsertFilter")
        require("Limit: 1b" in route and PRODUCT in route and "count: 32" in route, "limit changed")
        self.record(step=label, tick=tick, drawer=drawer, barrel=box, carried=pack, loose=0,
                    recoveredBarrel=lifted, plate=1, installedConduits=4, limit=32)
        return tick

    def move(self, label, yaw, done):
        self.s.act(label, "look", yaw, 12)
        tick = None
        deadline = time.monotonic() + 60
        try:
            self.s.act(label, "key", "key.forward", "down")
            while time.monotonic() < deadline:
                state = self.s.state()
                tick = state["world"]["game_time"]
                p = state["player"]
                self.record(step=label, tick=tick, feet=[p[k] for k in "xyz"])
                require(p["gamemode"] == "survival" and p["health"] == 20 and abs(p["y"] + 59) < .02,
                        f"unsafe service route {label}")
                if done(p["x"], p["z"]):
                    return
                time.sleep(.15)
            raise RuntimeError(f"blocked at {label}")
        finally:
            release(self.s.bridge, label, tick)

    def target(self, y, face):
        cross = self.s.state().get("crosshair") or {}
        actual = tuple(cross.get(k) for k in ("x", "y", "z", "face"))
        require(actual == (41, y, 36, face), f"check aim {actual}")

    def lift(self):
        # Last teleport. The pickup, refit, collection and return are all on foot.
        self.stand(41, 34, 0, 37)
        s = self.s
        s.act("axe", "key", "key.hotbar.6", "click")
        s.frame("lift", 9)
        self.target(-59, "north")
        require(AXE in self.cmd(f"data get entity {PLAYER} SelectedItem.id"), "equip axe")
        try:
            s.act("break", "key", "key.attack", "down")
            self.wait("lift full barrel", lambda: "Test passed" in self.cmd(f"execute if block {BOX} air"), 12)
        finally:
            s.act("stop", "key", "key.attack", "up")
        s.frame("removed", 8)
        self.move("pickup", 0, lambda x, z: 36.3 <= z < 37.6)
        self.wait("picked up", lambda: self.carried(BARREL) == 1 and self.carried(PRODUCT) == 32, 15)
        self.account("lifted", 32, 0, 32, 1)
        self.move("step-back", 180, lambda x, z: abs(z - 33.3) < .04)
        s.act("look", "look", 0, 27)
        s.frame("waiting", 12)
        self.account("still-lifted", 32, 0, 32, 1)

    def refit(self):
        s = self.s
        self.target(-60, "up")
        slot, = [v["slot"] for v in s.state()["player"]["inventory"]
                 if v.get("id") == BARREL and v["count"] == 1]
        require(0 <= slot < 9, "recovered barrel outside hotbar")
        s.act("select", "key", f"key.hotbar.{slot + 1}", "click")
        s.frame("deck", 9)
        self.target(-60, "up")
        require(BARREL in self.cmd(f"data get entity {PLAYER} SelectedItem.id"), "need recovered barrel")
        use(s)
        self.wait("restored", lambda: "Test passed" in self.cmd(f"execute if block {BOX} barrel"))
        self.wait("second box", lambda: _stacks(read(self.cmd, BOX, "Items"), {PRODUCT}) == {PRODUCT: 32})
        self.account("reseated", 0, 32, 32)
        s.frame("reseated", 12)

    def unload(self):
        s = self.s
        s.act("free-hand", "key", "key.hotbar.8", "click")
        s.act("look", "look", 0, 20)
        s.act("settle", "settle", 8)
        self.target(-59, "north")
        use(s)
        self.wait("barrel", lambda: s.screen_class().endswith("ContainerScreen"), 25)
        s.frame("both", 10)
        screen = s.screen()
        require(len(screen["slots"]) == 63, "wrong menu")
        slot, = [v for v in screen["slots"] if v["menu_index"] < 27 and v["item"].get("id") == PRODUCT]
        require(slot["item"]["count"] == 32, "missing delivery")
        s.act("shift", "raw-key", "key.keyboard.left.shift", "down")
        try:
            s.press("take", (screen["gui_width"] - 176) // 2 + slot["x"] + 8,
                    (screen["gui_height"] - 168) // 2 + slot["y"] + 8)
        finally:
            s.act("release", "raw-key", "key.keyboard.left.shift", "up")
        s.frame("collected", 10)
        close(s)
        self.account("both-orders", 0, 0, 64)

    def depart(self):
        self.move("rear", -90, lambda x, z: abs(x - 46.7) < .04)
        self.move("east", 0, lambda x, z: abs(z - 43.7) < .04)
        # Walk against the divider. The wall ends at x42, guiding the player into the opening.
        self.s.act("exit", "look", 78, 15)
        self.s.frame("route", 10)
        self.move("divider", 19, lambda x, z: z >= 45.4)
        self.center_landing()

    def cross_again(self):
        self.move("inbound", 180, lambda x, z: z <= 42.6)
        self.move("east-wall", -90, lambda x, z: abs(x - 46.7) < .04)
        self.move("approach", 0, lambda x, z: abs(z - 43.7) < .04)
        self.move("outbound", 19, lambda x, z: z >= 45.4)
        self.center_landing("repeat")

    def center_landing(self, label="return"):
        # At the south wall the player can slide sideways between samples. Recenter separately.
        p = self.s.state()["player"]
        require(p["z"] >= 45.3, "not on the landing")
        if abs(p["z"] - 46.7) >= .04:
            self.move("south-wall", 0, lambda x, z: abs(z - 46.7) < .04)
        x = self.s.state()["player"]["x"]
        if abs(x - 41) > .35:
            self.move("center", -4 if x < 41 else 4, lambda x, z: abs(x - 41) < .3)
        p = self.s.state()["player"]
        require(abs(p["x"] - 41) <= .7 and abs(p["z"] - 46.7) < .04, "off the lit strip")
        self.s.act("turn", "look", 180, 12)
        self.s.frame(label, 10)
        self.account("landing", 0, 0, 64)

    def saved(self):
        world = SERVER / "world"
        owner, = (world / "playerdata").glob("*.dat")
        player = world_files.read(owner)
        x, y, z = player["Pos"]
        require(40.29 <= x <= 41.71 and abs(y + 59) < .02 and abs(z - 46.7) < .04 and player["Health"] == 20,
                "expected a safe landing")
        inventory = {}
        for stack in player["Inventory"]:
            item = stack["id"]
            inventory[item] = inventory.get(item, 0) + stack["count"]
        require(inventory == {PRODUCT: 64, AXE: 1, IRON: 13}, f"unaccounted inventory {inventory}")
        chunk = world_files.chunk(world / "region", 2, 2)
        blocks = {(b["x"], b["y"], b["z"]): b for b in chunk["block_entities"]}
        center = blocks[40, -59, 38]
        table = center["CopperlineRefiner"]["SharedTable"]
        require(not table["Items"] and not table.get("TableDrawerGroups") and "HallDraw" not in str(center)
                and center["RefineryHall"]["DryTurn"] == 1200 and not center["RefineryHall"]["Repeat"],
                "check grid, counted drawer, lot and formation")
        for x in (39, 41):
            barrel = blocks[x, -59, 36]
            require(barrel["id"] == BARREL and not barrel["Items"], "check barrel")
            for z in (37, 38):
                require(blocks[x, -59, z]["Ports"], "missing line")
        limit = blocks[41, -59, 37]["Ports"]["item"]["north"]["InsertFilter"]
        sample, = limit["Items"]
        require(limit["Limit"] and sample["id"] == PRODUCT and sample["count"] == 32, "limit changed")
        plate = blocks[38, -59, 38]["Bedplate"]
        require(plate["id"] == PLATE and plate["count"] == 1 and "Bedplate" not in blocks[42, -59, 38],
                "expected one bedplate")
        entities = world_files.chunk(world / "entities", 2, 2)
        require(not any(e["id"] == "minecraft:item" for e in (entities or {}).get("Entities", [])), "loose item")
        row = dict(chunk=chunk["LastUpdate"], level=world_files.read(world / "level.dat")["Data"]["Time"],
                   landing=player["Pos"], inventory=player["Inventory"], filter=limit, seated=plate,
                   barrels=2, barrelItems=0, drawerItems=0, grid=0, drops=0, installedConduits=4)
        saved = self.ev / "stopped.json"
        if saved.exists():
            require(json.loads(saved.read_text()) == row, "stopped save changed")
        else:
            with saved.open("x") as f:
                print(json.dumps(row, indent=2), file=f)
        print("Stopped save", row["level"], row["chunk"], inventory)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("phase", choices=("play", "finished"))
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    if args.phase == "finished":
        require((args.evidence / "stopped.json").is_file(), "need completed run")
        Service(args.evidence).saved()
    else:
        require(not args.evidence.exists(), "use fresh evidence")
        trial = Service(args.evidence)
        trial.setup()
        trial.second()
        trial.lift()
        trial.refit()
        trial.unload()
        trial.depart()
        trial.cross_again()
        trial.stop()
