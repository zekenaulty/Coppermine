"""#430: the Netherite Mesh as a player meets it, on a dedicated server.

python scenarios/netherite_mesh.py --client runs/qa-client-NAME --server runs/qa-server-NAME --digest DIGEST
                                   --evidence EVIDENCE_DIR [--only cards|jei|sift|quarry|plant]
Needs a server from `prepare-server NAME --level-type minecraft:flat` already running from DIGEST, and one launched
client whose player is not an operator. The console builds each scene; the player does the rest.
  cards   the seven mesh cards in Quarry Works, opened in order, each once the one before it is complete
  jei     R over the mesh, Ancient Debris and Netherite Scrap, and U over the fleck
  sift    64 gravel rinsed by hand through the mesh in flowing water, at five times normal speed
  quarry  the mesh fitted to a Quarry Refinery, and the block's own mesh state
  plant   the mesh used on an Advanced Refinery, its Plant screen, and 19 flecks from a hopper turned to scrap
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(HERE), str(HERE / "scenarios")]
import coppermine_client  # noqa: E402
import ui  # noqa: E402
from server_profile_jei import close, open_inventory, point, screen_name  # noqa: E402
from two_players import Server  # noqa: E402

BOOK = HERE.parents[1] / "coppermine/overrides/config/ftbquests/quests/chapters/quarryworks.snbt"
TIERS = ["fiber", "iron", "copper", "brass", "gold", "diamond", "netherite"]
MESH = "coppermine:netherite_mesh"
CASES = ["cards", "jei", "sift", "quarry", "plant"]
F = -60  # the first air layer in a Superflat world


class Run:
    def __init__(self, a):
        self.evidence = Path(a.evidence)
        self.evidence.mkdir(parents=True, exist_ok=True)
        self.server = Server(a.server, self.evidence, a.digest, a.heap)
        self.user = coppermine_client.client_user(Path(a.client))
        self.client = ui.Session(Path(a.client), self.evidence / "client", self.user)
        self.report = {}

    def cmd(self, step, *commands):
        for c in commands:
            reply = self.server.run(step, f"execute in minecraft:overworld run {c}")
        return reply

    def count(self, item):
        found = re.search(r"Found (\d+)", self.server.run("count", f"clear {self.user} {item} 0"))
        return int(found.group(1)) if found else 0

    def stand(self, step, where):
        close(self.client)
        self.cmd(step, f"tp {self.user} {where}")
        time.sleep(1)

    def setup(self):
        if not self.client.status().get("world", {}).get("present", False) and self.client.screen_class():
            self.client.join_server(self.server.address)
            time.sleep(5)
        self.cmd("setup", "difficulty peaceful", "time set noon", "gamerule doDaylightCycle false", "weather clear",
                 "gamerule doMobSpawning false", f"gamemode survival {self.user}",
                 f"curios replace belt 0 {self.user} with minecraft:air", f"clear {self.user}")

    def cards(self):
        text = BOOK.read_text(encoding="utf-8")
        ids = {}
        for tier in TIERS:
            found = re.search(r'"id": "([0-9A-F]{16})",\s+"x": [^,]+,\s+"y": [^,]+,(?:\s+"[a-z_]+": [^{,]+,)*\s+"icon": \{\s+'
                              rf'"id": "coppermine:{tier}_mesh"', text)
            ids[tier] = found.group(1)
        self.server.run("cards", f"ftbquests change_progress {self.user} reset-all")
        for tier in TIERS:
            self.server.run("cards", f"execute as {self.user} run ftbquests open_book {ids[tier]}")
            time.sleep(2)
            self.client.frame(f"card-{tier}", 5)
            if tier == "netherite":
                window = self.client.status()["window"]
                self.client.act("scroll", "mouse", "scroll", "--x", window["gui_width"] // 2,
                                "--y", int(window["gui_height"] * 0.7), "--scroll", "-20")
                time.sleep(0.6)
                self.client.frame("card-netherite-end", 3)
            close(self.client)
            self.server.run("cards", f"ftbquests change_progress {self.user} complete {ids[tier]}")
            time.sleep(0.5)
        self.report["cards"] = ids

    def jei(self):
        out = self.report["jei"] = {}
        for i, (item, key) in enumerate(((MESH, "r"), ("minecraft:ancient_debris", "r"), ("minecraft:netherite_scrap", "r"),
                                         ("coppermine:netherite_fleck", "u"))):
            self.cmd("jei", f"item replace entity {self.user} hotbar.{i} with {item}")
            time.sleep(0.6)
            open_inventory(self.client, "jei")
            x, y = point(self.client, 36 + i)
            name = item.split(":")[1]
            self.client.act(name, "mouse", "move", "--x", x, "--y", y)
            time.sleep(0.6)
            self.client.frame(f"jei-{name}-tooltip", 2)
            self.client.act(name, "raw-key", f"key.keyboard.{key}", "click")
            time.sleep(1.5)
            out[name] = {"key": key.upper(), "opened": screen_name(self.client)}
            self.client.act(name, "mouse", "move", "--x", 4, "--y", 4)
            self.client.frame(f"jei-{name}", 3)
            close(self.client)

    def sift(self):
        self.cmd("sift", f"clear {self.user}", f"fill 18 {F - 1} -2 26 {F - 1} 4 stone", f"fill 19 {F - 1} 1 25 {F - 1} 1 air",
                 f"fill 19 {F - 2} 1 25 {F - 2} 1 stone", f"setblock 19 {F - 1} 1 water")
        self.stand("sift", f"22.5 {F} -0.5 0 42")
        time.sleep(3)
        self.cmd("sift", f"item replace entity {self.user} hotbar.0 with {MESH}", f"item replace entity {self.user} weapon.offhand with gravel 64")
        self.client.act("sift", "raw-key", "key.keyboard.1", "click")
        time.sleep(0.6)
        self.client.frame("sift-before", 3)
        self.cmd("sift", "tick rate 100")
        rinses = 0
        while self.count("minecraft:gravel") and rinses < 30:
            self.client.act("sift", "key", "key.use", "click")
            rinses += 1
            time.sleep(0.7)
        self.cmd("sift", "tick rate 20")
        time.sleep(1)
        self.client.frame("sift-after", 3)
        held = {}
        inventory = self.server.run("sift", f"data get entity {self.user} Inventory")
        for n, item in re.findall(r'count: (\d+), Slot: -?\d+b, id: "([^"]+)"', inventory):
            held[item] = held.get(item, 0) + int(n)
        self.report["sift"] = {"clicks": rinses, "gravel_left": self.count("minecraft:gravel"), "holds": held, "raw": inventory[:1500]}

    def quarry(self):
        self.cmd("quarry", f"clear {self.user}", f"setblock 40 {F} 3 coppermine:quarry_refinery[facing=north]",
                 f"setblock 42 {F} 3 coppermine:quarry_refinery[facing=north,mesh=diamond]",
                 f"item replace entity {self.user} hotbar.0 with {MESH}")
        self.stand("quarry", f"40.5 {F} 0.5 0 22")
        self.client.act("quarry", "raw-key", "key.keyboard.1", "click")
        time.sleep(0.5)
        self.client.act("quarry", "key", "key.use", "click")
        time.sleep(1.5)
        screen = screen_name(self.client)
        self.stand("quarry", f"41.5 {F} 1 0 35")
        self.client.frame("quarry", 5)
        self.report["quarry"] = {"screen": screen, "mesh_left_in_hand": self.count(MESH),
            "block_shows_netherite": self.server.passed("quarry", f"execute if block 40 {F} 3 coppermine:quarry_refinery[mesh=netherite]")}

    def plant(self):
        y = F + 1
        self.cmd("plant", f"clear {self.user}", f"setblock 60 {F} 3 coppermine:solar_hearth", f"setblock 60 {y} 3 coppermine:advanced_refinery",
                 f"setblock 59 {y} 3 create:creative_motor[facing=east]", f"data merge block 59 {y} 3 {{ScrollValue:128}}",
                 f"item replace entity {self.user} hotbar.0 with water_bucket", f"item replace entity {self.user} hotbar.1 with lava_bucket",
                 f"item replace entity {self.user} hotbar.2 with {MESH}")
        self.stand("plant", f"60.5 {F} 0.7 0 -5")
        self.report["plant"] = out = {"aims_at": (self.client.state().get("target") or self.client.state()).get("block")}
        for n in (1, 2, 3):
            self.client.act("plant", "raw-key", f"key.keyboard.{n}", "click")
            time.sleep(0.5)
            self.client.act("plant", "key", "key.use", "click")
            time.sleep(1)
            if n < 3:
                close(self.client)
        out["screen"] = screen_name(self.client)
        self.client.frame("plant-screen", 5)
        slots = self.client.screen().get("slots") or []
        slot = next((s for s in slots if s["item"].get("id") == MESH), None)
        out["mesh_slot"] = slot and slot["menu_index"]
        close(self.client)
        out["mesh_left_in_hand"] = self.count(MESH)
        self.cmd("plant", f"setblock 60 {y + 1} 3 hopper", f"item replace block 60 {y + 1} 3 container.0 with coppermine:netherite_fleck 19", "tick rate 100")
        for _ in range(30):
            time.sleep(1.5)
            data = self.server.run("plant", f"data get block 60 {y} 3")
            if len(re.findall("netherite_scrap", data)) and not re.search("ancient_debris", data):
                break
        self.cmd("plant", "tick rate 20")
        out["block_data"] = [data[max(0, m.start() - 60):m.end() + 40] for m in re.finditer("netherite_scrap|netherite_fleck|ancient_debris", data)]
        self.client.act("plant", "raw-key", "key.keyboard.9", "click")
        time.sleep(0.5)
        self.client.act("plant", "key", "key.use", "click")
        time.sleep(1.5)
        self.client.frame("plant-scrap", 5)
        close(self.client)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    for name in ("client", "server", "digest", "evidence"):
        p.add_argument("--" + name, required=True)
    p.add_argument("--heap")
    p.add_argument("--only", nargs="*", choices=CASES, default=CASES)
    args = p.parse_args()
    run = Run(args)
    run.setup()
    for case in args.only:
        try:
            getattr(run, case)()
        finally:
            (run.evidence / f"{case}.json").write_text(json.dumps(run.report.get(case), indent=1) + "\n", encoding="utf-8")
        print("CASE", case, json.dumps(run.report[case])[:1800], flush=True)


if __name__ == "__main__":
    main()
