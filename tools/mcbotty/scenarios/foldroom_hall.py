"""#396 · Fit the #683 unfolded Hall, connections and a player route inside one chunk.

Use only the hall396 disposable flat pair and the recorded Hall build. Console-supplied
enclosure and unformed equipment. Install the plate, form and order via the actual client.
"""
import argparse
from collections import Counter
import json
from pathlib import Path
import re
import sys
import time

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
from rcon import Rcon, properties  # noqa: E402
import ui  # noqa: E402
import world_files  # noqa: E402
from belt_reach import press, use  # noqa: E402
from industrial_capacity import number  # noqa: E402
from industrial_line import MILL, PLANT, SHAFT, put, read, require  # noqa: E402
from industrial_wheels import _stacks, _tick  # noqa: E402
from landfall_loft import release  # noqa: E402
from project_find_memory import close  # noqa: E402

SERVER, CLIENT = (Path("runs/qa-" + side + "-hall396") for side in ("server", "client"))
PLAYER = "HallKeeper"
CENTER, LEFT, RIGHT = "40 -59 38", "38 -59 38", "42 -59 38"
FEED, BOX = "39 -59 36", "41 -59 36"
PLATE = "coppermine:one_piece_bedplate"
PRODUCT = "coppermine:copperline_conduit"
BILL = {"create:copper_sheet": 14, "create:andesite_alloy": 8, "minecraft:redstone": 4,
        "create:shaft": 4, "create:fluid_pipe": 4}


def contents(text):
    groups = re.findall(r'\{[^{}]*Type: \{[^{}]*\}[^{}]*\}', text)
    require(len(groups) == text.count("Quantity:"), "unrecognized refinery drawer")
    stock = Counter()
    for group in groups:
        stock[re.search(r'id: "([^"]+)"', group)[1]] += int(number(group, "Quantity"))
    return stock


class Room:
    def __init__(self, evidence):
        require(all((p / ".mcbotty-disposable").is_file() for p in (SERVER, CLIENT)), "prepare disposable pair")
        props = properties(SERVER)
        require(props["level-name"] == "world" and props["level-seed"] == "673"
                and props["level-type"].replace("\\", "") == "minecraft:flat"
                and props["server-ip"] == "127.0.0.1", "expected hall396 loopback test world")
        self.address = "127.0.0.1:" + props["server-port"]
        self.r = Rcon.for_server(SERVER, timeout=120)
        self.ev = evidence
        self.ev.mkdir(parents=True, exist_ok=True)
        self.s = ui.Session(CLIENT, evidence, PLAYER)

    def record(self, **row):
        with (self.ev / "observations.jsonl").open("a", encoding="utf-8") as out:
            out.write(json.dumps(row) + "\n")

    def cmd(self, command):
        reply = self.r.command(command).strip()
        self.record(command=command, reply=reply)
        return reply

    def wait(self, step, test, seconds=90):
        deadline = time.monotonic() + seconds
        while True:
            result = test()
            if result:
                return result
            require(time.monotonic() < deadline, f"timeout at {step}")
            time.sleep(.4)

    def stand(self, x, z, yaw, pitch):
        require("Teleported" in self.cmd(f"tp {PLAYER} {x+.5} -59 {z+.5} {yaw} {pitch}"), "missed stance")
        self.s.act("settle", "settle", 12)
        self.wait("stance", lambda: self.at(x, z))

    def at(self, x, z):
        p = self.s.state()["player"]
        return abs(p["x"] - x - .5) < .1 and abs(p["z"] - z - .5) < .1 and abs(p["y"] + 59) < .1

    def join(self):
        self.r.wait_ready(timeout=900)
        require(not any((SERVER / "world/playerdata").glob("*.dat")), "new world required")
        require(self.cmd("list").startswith("There are 0 ") and not self.s.status()["in_world"], "start disconnected")
        self.s.join_server(self.address)
        self.s.act("arrival", "settle", 45)
        require(self.cmd("list").endswith(": " + PLAYER), "unexpected player")
        for cmd in ("difficulty peaceful", "time set 6000", "gamerule doDaylightCycle false",
                    "gamerule doMobSpawning false", "weather clear", f"gamemode survival {PLAYER}"):
            self.cmd(cmd)
        self.cmd(f"tp {PLAYER} 31.5 -60 31.5 0 0")
        self.wait("chunk", lambda: "Test passed" in self.cmd("execute if loaded 40 -60 38"))
        require(self.s.state()["player"]["gamemode"] == "survival", "Survival required")

    def enclosure(self):
        # x 34..46, y -61..-54, z 33..43 are editable. Include floor, walls, divider and both landing rows.
        for row in ("33 -62 32 47 -53 47 glass hollow", "34 -61 33 46 -60 46 polished_andesite",
                    "37 -60 35 43 -60 41 cut_copper", "34 -59 44 46 -54 44 glass",
                    "40 -59 44 41 -57 44 air", "40 -60 44 41 -60 46 sea_lantern"):
            require("Successfully filled" in self.cmd("fill " + row), f"failed enclosure {row}")
        for x in (34, 46):
            for z in (34, 42):
                require("Test passed" in self.cmd(f"execute if loaded {x} -59 {z}"), "corner not loaded")
        self.stand(40, 45, 180, 16)
        self.s.frame("empty", 95)

    def route(self, pos, side, config):
        put(self.cmd, pos, PRODUCT)
        ports = "{item:{" + side + ":{" + config + "}}}"
        require("Modified block data" in self.cmd(f"data modify block {pos} Ports set value {ports}"), pos)

    def install(self):
        put(self.cmd, "40 -60 38", "coppermine:solar_hearth", "cut_copper")
        put(self.cmd, CENTER, PLANT + '[facing=south]{CopperlineRefiner:{SharedTable:'
            '{TableItemSides:{right:"input",left:"products"}}}}')
        for pos in (LEFT, RIGHT):
            put(self.cmd, pos, "coppermine:foundry_support")
        put(self.cmd, "40 -59 36", MILL + "[axis=z]{MillOutputRpm:64}")
        put(self.cmd, "40 -59 37", SHAFT)
        for pos in (FEED, BOX):
            put(self.cmd, pos, "barrel")
        self.route("39 -59 37", "north", "Extract:1b,Insert:0b,Speed:7b")
        self.route("39 -59 38", "east", "Extract:0b,Insert:1b")
        sample = '{Slot:0b,id:"' + PRODUCT + '",count:'
        self.route("41 -59 38", "west", "Extract:1b,Insert:0b,Speed:7b,ExtractFilter:{Items:[" + sample + "1}]}")
        self.route("41 -59 37", "north", "Extract:0b,Insert:1b,InsertFilter:{Limit:1b,Items:[" + sample + "32}]}")
        for i, (item, count) in enumerate(BILL.items()):
            result = self.cmd(f"item replace block {FEED} container.{i} with {item} {count}")
            require("Replaced a slot" in result, result)
        self.wait("one bill", lambda: contents(read(self.cmd, CENTER)) == BILL)
        require(read(self.cmd, FEED, "Items") == read(self.cmd, BOX, "Items") == "[]", "unexpected barrel stock")
        self.stand(40, 42, 180, 17)
        self.s.frame("front", 45)

    def commission(self):
        self.stand(37, 38, -90, 48)
        self.s.act("free-hand", "key", "key.hotbar.8", "click")
        self.s.act("equipped", "settle", 8)
        inventory = self.cmd(f"data get entity {PLAYER} Inventory")
        require("Slot: 7b" not in inventory and PLATE not in inventory and PRODUCT not in inventory, "clear slot needed")
        self.cmd(f"item replace entity {PLAYER} weapon.mainhand with {PLATE}")
        self.s.frame("seat", 10)
        use(self.s)
        self.wait("seated", lambda: PLATE in read(self.cmd, LEFT), 20)
        require(PLATE not in self.cmd(f"data get entity {PLAYER} Inventory"), "duplicate plate")
        self.stand(43, 38, 90, 48)
        self.s.frame("right", 8)
        use(self.s)
        self.wait("right-hand panel", lambda: self.s.screen_class().endswith("RefineryHallScreen"), 20)
        self.s.frame("form", 12)
        require(press(self.s, "Form"), "cannot form")
        self.wait("dry turn", lambda: number(read(self.cmd, CENTER), "DryTurn", 0) == 1200)
        self.s.frame("ready", 10)

    def order(self):
        before = read(self.cmd, CENTER)
        require(contents(before) == BILL and "HallDraw" not in before and 'Front: "south"' in before, "bad dry turn")
        start = _tick(self.cmd)
        require(press(self.s, "Draw 32"), "draw disabled")
        self.wait("paid", lambda: not contents(read(self.cmd, CENTER)))
        self.s.frame("paid", 5)
        self.wait("box", lambda: _stacks(read(self.cmd, BOX, "Items"), {PRODUCT}) == {PRODUCT: 32})
        end = _tick(self.cmd)
        close(self.s)
        self.record(step="order", start=start, end=end, bill=BILL, delivered=32)
        self.verify(False)
        self.stand(40, 42, 180, 17)
        self.s.frame("formed", 16)

    def verify(self, collected):
        center = read(self.cmd, CENTER)
        require(not contents(center) and "HallDraw" not in center and 'Repeat: 0b' in center
                and number(center, "DryTurn") == 1200, "check Hall payment, formation and stock")
        require(read(self.cmd, LEFT).count(PLATE) == 1 and PLATE not in read(self.cmd, RIGHT), "lost plate")
        require(read(self.cmd, FEED, "Items") == "[]", "check input barrel")
        box = _stacks(read(self.cmd, BOX, "Items"), {PRODUCT})
        pack = self.cmd(f"data get entity {PLAYER} Inventory")
        stacks = [row for row in re.findall(r"\{[^{}]*\}", pack) if PRODUCT in row]
        require(PLATE not in pack and len(stacks) == int(collected) and pack.count(PRODUCT) == len(stacks),
                "unexpected carried items")
        held = sum(int(number(row, "count")) for row in stacks)
        require(box == ({} if collected else {PRODUCT: 32}) and held == (32 if collected else 0), "lost conduit")
        require("Test failed" in self.cmd("execute if entity @e[type=item,x=33,y=-62,z=32,dx=14,dy=9,dz=15]"),
                "unexpected drop")
        self.record(step="account", delivered=box.get(PRODUCT, 0), carried=held, seated=1)

    def walk(self):
        # Hold forward along clear lanes. Each wall stops the player without precision key timing.
        s = self.s
        self.stand(40, 42, 0, 16)
        for label, yaw, x, z in (("landing", 0, 40.5, 46.7), ("west-aisle", 180, 37.5, 33.3),
                                 ("rear-aisle", -90, 46.7, 33.3), ("east-aisle", 0, 46.7, 43.7),
                                 ("front-aisle", 90, 34.3, 43.7)):
            if label == "west-aisle":
                self.stand(37, 42, 180, 16)
            s.act(label, "look", yaw, 16)
            deadline = time.monotonic() + 60
            tick = None
            try:
                s.act(label, "key", "key.forward", "down")
                while time.monotonic() < deadline:
                    state = s.state()
                    tick = state["world"]["game_time"]
                    p = state["player"]
                    self.record(step=label, tick=tick, feet=[p[k] for k in "xyz"])
                    require(p["gamemode"] == "survival" and p["health"] == 20 and abs(p["y"] + 59) < .02,
                            f"unsafe floor {label}")
                    if abs(p["x"] - x) < .04 and abs(p["z"] - z) < .04:
                        break
                    time.sleep(.15)
                else:
                    raise RuntimeError(f"blocked at {label}")
            finally:
                release(s.bridge, label, tick)
            s.act("inward", "look", 180 if label == "landing" else yaw + 135, 17)
            s.frame(label, 7)

    def collect(self):
        s = self.s
        self.stand(41, 34, 0, 28)
        s.frame("service", 10)
        use(s)
        self.wait("barrel", lambda: s.screen_class().endswith("ContainerScreen"), 20)
        s.frame("box", 12)
        screen = s.screen()
        require(len(screen["slots"]) == 63, "expected a barrel")
        slot, = [v for v in screen["slots"] if v["menu_index"] < 27 and v["item"].get("id") == PRODUCT]
        require(slot["item"]["count"] == 32, "missing delivery")
        s.act("shift", "raw-key", "key.keyboard.left.shift", "down")
        try:
            s.press("take", (screen["gui_width"] - 176) // 2 + slot["x"] + 8,
                    (screen["gui_height"] - 168) // 2 + slot["y"] + 8)
        finally:
            s.act("release", "raw-key", "key.keyboard.left.shift", "up")
        s.frame("taken", 12)
        close(s)
        self.verify(True)

    def service(self):
        # Exercise the two service ends with the delivered order still in the pack.
        s = self.s
        s.act("empty-hand", "key", "key.hotbar.7", "click")
        self.stand(43, 38, 90, 48)
        use(s)
        self.wait("service panel", lambda: s.screen_class().endswith("RefineryHallScreen"), 20)
        require(press(s, "Release"), "cannot release")
        self.wait("released", lambda: "RefineryHall" not in read(self.cmd, CENTER))
        close(s)
        self.stand(37, 38, -90, 48)
        use(s)
        self.wait("loose plate", lambda: PLATE not in read(self.cmd, LEFT), 20)
        held = self.cmd(f"data get entity {PLAYER} SelectedItem")
        require(PLATE in held and number(held, "count") == 1, "plate not in hand")
        self.s.frame("lifted", 10)
        use(s)
        self.wait("re-seated", lambda: PLATE in read(self.cmd, LEFT), 20)
        self.stand(43, 38, 90, 48)
        use(s)
        self.wait("reopen", lambda: s.screen_class().endswith("RefineryHallScreen"), 20)
        require(press(s, "Form"), "cannot reform")
        self.wait("second dry turn", lambda: number(read(self.cmd, CENTER), "DryTurn", 0) == 1200)
        close(s)
        self.verify(True)
        self.stand(38, 43, -157, 13)
        s.frame("serviced", 15)

    def stop(self):
        self.s.disconnect()
        self.wait("logout", lambda: self.cmd("list").startswith("There are 0 "))
        require("Saved the game" in self.cmd("save-all flush"), "save failed")
        self.r.stop()
        self.saved()

    def saved(self):
        world = SERVER / "world"
        owner, = (world / "playerdata").glob("*.dat")
        bag = world_files.read(owner)["Inventory"]
        chunk = world_files.chunk(world / "region", 2, 2)
        blocks = {(b["x"], b["y"], b["z"]): b for b in chunk["block_entities"]}
        center = blocks[40, -59, 38]
        tank = center["CopperlineRefiner"]
        require(not tank["SharedTable"]["Items"] and "HallDraw" not in str(center)
                and center["RefineryHall"]["DryTurn"] == 1200 and not center["RefineryHall"]["Repeat"],
                "expected a finished, idle Hall")
        for x in (39, 41):
            barrel = blocks[x, -59, 36]
            require(barrel["id"] == "minecraft:barrel" and not barrel["Items"], "barrel changed")
        seated = blocks[38, -59, 38]["Bedplate"]
        require(seated["id"] == PLATE and seated["count"] == 1 and "Bedplate" not in blocks[42, -59, 38],
                "check seated plate")
        held = sum(i["count"] for i in bag if i["id"] == PRODUCT)
        entities = world_files.chunk(world / "entities", 2, 2)
        drops = sum(e["id"] == "minecraft:item" for e in (entities or {}).get("Entities", []))
        require(held == 32 and not drops and all(i["id"] != PLATE for i in bag), "check final player and drops")
        row = dict(chunkTime=chunk["LastUpdate"], levelTime=world_files.read(world / "level.dat")["Data"]["Time"],
                   speed=center["Speed"], stress=center["Network"]["Stress"], capacity=center["Network"]["Capacity"],
                   plate=seated["count"], carried=held, barrelItems=0, drawerItems=0, drops=drops)
        (self.ev / "stopped.json").write_text(json.dumps(row, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--evidence", type=Path, required=True)
    room = Room(parser.parse_args().evidence)
    room.join()
    room.enclosure()
    room.install()
    room.commission()
    room.order()
    room.walk()
    room.collect()
    room.service()
    room.stop()
