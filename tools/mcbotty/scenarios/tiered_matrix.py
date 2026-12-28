"""#480 · Fit, use, upgrade and refund a chest and barrel as a non-operator.

Start the isolated matrix480 server and English CopperSmith client at title, 1280x720.
Use fresh Minecraft flat seed 480, Survival, Peaceful, Normal industry, no operators.
Run once per GUI scale (2 and 3), with a fresh pair and evidence directory each time:
  python3 tools/mcbotty/scenarios/tiered_matrix.py run --scale 2 --evidence NEW_DIR
Wait for the server launcher to exit, then repeat with verify in place of run.
Optional cold read: restart the same pair without preparing or resetting anything.
Use restart --previous OLD_DIR with a fresh evidence directory, then verify that new directory.
Use --pair matrix480s3 on both commands for a separate second pair.
Inspect the captured depth labels, exact quantities, Find highlighting and refusal frames.
"""
import argparse
import json
import re
import sys
import time
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import coppermine_client as mc  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402
import world_files  # noqa: E402
from industrial_line import require  # noqa: E402
from server_storage import Scene, pick_up  # noqa: E402
from storage_slots import close, container_items, item, top_level_compounds  # noqa: E402
from two_players import Server  # noqa: E402

PLAYER = "CopperSmith"
CHEST, BARREL = "516 -60 392", "522 -60 392"
CU, GEM, AXE = "minecraft:copper_ingot", "minecraft:diamond", "minecraft:netherite_axe"
BASE, NEXT = "coppermine:storage_matrix", "coppermine:andesite_storage_matrix"
KIT, DROP = "coppermine:diamond_storage_upgrade", "coppermine:diamond_barrel"
FINAL = {CU: 192, GEM: 3, BASE: 1, NEXT: 1, KIT: 0, DROP: 1, AXE: 1}


def fixture(pair):
    server, client = mc.server_dir(pair), mc.client_dir(pair)
    for path in (server, client):
        require(path.resolve() == path and (path / mc.MARKER).is_file(), "need a disposable pair")
    props = rcon.properties(server)
    require(props["server-ip"] == "127.0.0.1" and props["level-name"] == "world"
            and props["level-type"].replace("\\", "") == "minecraft:flat" and props["level-seed"] == "480"
            and (server / "world").resolve() == server / "world", "wrong server or world")
    require(mc.client_user(client) == PLAYER and not json.loads((server / "ops.json").read_text()),
            "need CopperSmith and no operators")
    return server, client


class Trial(Scene):
    def join(self, scale, restarting):
        s = self.session
        status = s.status()
        window = status["window"]
        require(status["input_isolation"]["enabled"] and not status["in_world"]
                and (window["width"], window["height"], window["gui_scale"]) == (1280, 720, scale),
                "start at the isolated title screen with the requested scale")
        cmd = self.server.run
        require(len(list((self.server.dir / "world/playerdata").glob("*.dat"))) == int(restarting)
                and cmd("players", "list").startswith("There are 0 ")
                and "peaceful" in cmd("settings", "difficulty").lower()
                and "normal" in cmd("settings", "coppermine difficulty").lower(), "wrong server settings")
        if not restarting:
            cmd("fixture", "gamerule doMobSpawning false")
        s.join_server(self.server.address)
        s.wait_for("clock", lambda v: v["in_world"] and s.bridge.game_time() is not None)
        s.act("join", "settle", 40)
        require(cmd("roster", "list").strip().endswith(": " + PLAYER)
                and s.state()["player"]["gamemode"] == "survival"
                and "minecraft:overworld" in cmd("dimension", f"data get entity {PLAYER} Dimension"),
                "need one Survival player in the Overworld")
        self.face(CHEST)
        s.act("site", "settle", 40)

    def setup(self, scale):
        self.join(scale, False)
        cmd = self.server.run
        for pos, kind, stacks in ((CHEST, "chest", 18), (BARREL, "barrel", 2)):
            entries = [item(i, CU, 64) for i in range(stacks)] + [item(80, GEM, 3)]
            block = f"coppermine:gold_{kind}[facing=north]" + "{Items:[" + ",".join(entries) + "]}"
            require("Changed the block" in self.rcon("fixture", f"setblock {pos} {block} keep"), "site occupied")
        cmd("fixture", f"clear {PLAYER}")
        for slot, (key, count) in enumerate(((BASE, 5), (NEXT, 1), (KIT, 2), (AXE, 1))):
            cmd("fixture", f"item replace entity {PLAYER} hotbar.{slot} with {key} {count}")
            self.has(key, count)

    def has(self, key, count):
        reply = self.server.run("count", f"clear {PLAYER} {key} 0").strip()
        match = re.fullmatch(rf"Found (\d+) matching item\(s\) on player {PLAYER}", reply)
        require(match or reply == f"No items were found on player {PLAYER}", f"unexpected count reply {reply!r}")
        actual = int(match[1]) if match else 0
        require(actual == count, f"{key} expected {count}, held {actual}")
        return actual

    def check(self, step, grades, expected):
        # A cell's Item is a prototype. Only its outer Count represents stock.
        raw = self.data(self.pos, "TieredMatrix.Cells") or ""
        cells = []
        for cell in top_level_compounds(raw):
            slot = int(re.search(r"\bSlot: (\d+)", cell)[1])
            key = re.search(r'id: "([^"]+)"', cell)[1]
            count = int(re.search(r"\bCount: (\d+)L", cell)[1])
            cells.append((slot, key, count))
        matrix = self.data(self.pos, "TieredMatrix.Matrices") or ""
        sockets = [int(n) for n in re.findall(r"\d+", matrix)]
        require(raw.startswith("[") and raw.rstrip().endswith("]") and cells == expected
                and sockets == list(grades) + [0] * 7, f"{step} got {cells}, {sockets}")
        self.report[self.kind + "-" + step] = {"cells": cells, "sockets": sockets}

    def aim(self):
        target = tuple(map(int, self.pos.split()))
        for _ in range(12):
            hair = self.session.state().get("crosshair") or {}
            if tuple(hair.get(k) for k in "xyz") == target:
                return
            time.sleep(.3)
        raise RuntimeError(f"expected crosshair on {target}, got {hair}")

    def hand(self, slot, action="use", crouch=False):
        s = self.session
        require(not s.screen_class(), "close the screen before hand use")
        s.act(action, "key", f"key.hotbar.{slot}", "click")
        try:
            if crouch:
                s.act(action, "key", "key.sneak", "down")
            s.act(action, "settle", 8)
            self.aim()
            if action == "attack":
                s.act(action, "key", "key.attack", "down")
                s.act(action, "settle", 19)
            else:
                s.act(action, "key", "key.use", "click")
        finally:
            if action == "attack":
                s.act(action, "key", "key.attack", "up")
            if crouch:
                s.act(action, "key", "key.sneak", "up")
        s.act(action, "settle", 10)

    def open(self):
        self.hand(5)
        s = self.session
        s.wait_for("open", lambda _: s.screen_class().endswith("TieredStorageScreen"), timeout=15)
        s.act("menu", "settle", 6)
        self.sort = next(w for w in s.widgets() if w.get("message") == "Sort")
        require(any(w.get("message") == "Eject" and w.get("visible", True) for w in s.widgets()),
                "fitted controls missing")

    def slot(self, index, button=0, shift=False, hover=False):
        s = self.session
        cell = next(i for i in s.screen()["slots"] if i["menu_index"] == index)
        # Sort is at (138, 4) relative to this panel. Slot coordinates are also panel-relative.
        xy = ("--x", self.sort["x"] - 138 + cell["x"] + 8, "--y", self.sort["y"] - 4 + cell["y"] + 8)
        s.act("slot", "mouse", "move", *xy)
        if hover:
            return
        try:
            if shift:
                s.act("shift", "raw-key", "key.keyboard.left.shift", "down")
            s.act("move", "mouse", "click", *xy, "--button", button)
        finally:
            if shift:
                s.act("shift", "raw-key", "key.keyboard.left.shift", "up")
        s.act("move", "settle", 10)

    def exercise(self, pos):
        s = self.session
        chest = pos == CHEST
        self.kind, self.pos = ("chest" if chest else "barrel"), pos
        stacks = 18 if chest else 2
        grades = (4, 1) if chest else (1, 0)
        raw = [(i, CU, 64) for i in range(stacks)] + [(80, GEM, 3)]
        self.face(pos)
        self.hand(1, crouch=True)
        self.has(BASE, int(chest))
        if chest:
            self.hand(2, crouch=True)
            self.has(NEXT, 0)
        self.check("paid", grades, raw)
        self.hand(3)
        self.has(KIT, int(chest))
        block = f"coppermine:diamond_{self.kind}[facing=north]"
        require(self.is_block(pos, block), "kit failed")
        self.check("upgraded", grades, raw)
        self.open()
        require(not any(key == GEM for _, key, _ in container_items(s.screen())), "diamond already visible")
        s.click("find", "Find")
        s.act("find", "text", "diamond")
        s.act("find", "settle", 12)
        require(container_items(s.screen()) == [(26, GEM, 3)], "Find missed original gold slot 80")
        s.frame(self.kind + "-find", 2)
        s.click("sort", "Sort")
        s.act("sort", "settle", 8)
        units = stacks * 64

        def merged(step, count):
            self.check(step, grades, ([(0, CU, count)] if count else []) + [(1, GEM, 3)])

        merged("sorted", units)
        close(s)
        self.hand(4, "attack")
        s.frame(self.kind + "-break-refused", 1)
        require(self.is_block(pos, block), "loaded store broke")
        merged("break-refused", units)
        self.open()
        require(container_items(s.screen()) == [(0, CU, 64), (1, GEM, 3)], "ordinary stack previews")
        self.slot(0, hover=True)
        s.frame(self.kind + "-depth", 6)
        mark = s.chat_mark()
        s.click("refuse", "Eject")
        s.frame(self.kind + "-eject-refused", 8)
        expected = "Take items out of slot 1" if chest else "Empty the storage"
        require(any(expected in line for line in s.chat_since(mark)), "missing refund refusal")
        merged("eject-refused", units)
        self.has(NEXT if chest else BASE, 0)
        self.slot(0, button=1)
        merged("half", units - 32)
        self.slot(0)
        merged("returned", units)
        self.slot(0, shift=True)
        merged("shift", units - 64)
        if chest:
            bag = next(i["menu_index"] for i in s.screen()["slots"]
                       if i["menu_index"] >= 54 and i["item"].get("id") == CU)
            self.slot(bag, shift=True)
            merged("shift-back", units)
            self.slot(0, shift=True)
            merged("at-limit", 1088)
        else:
            self.slot(0, shift=True)
            merged("last-item", 0)
            self.slot(1, shift=True)
            self.check("empty", grades, [])
        s.click("refund", "Eject")
        s.frame(self.kind + "-refund", 8)
        self.has(NEXT if chest else BASE, 1)
        if chest:
            self.check("refunded", (4, 0), [(0, CU, 1088), (1, GEM, 3)])
            close(s)
        else:
            require(not s.screen_class() and self.is_block(pos, block), "last refund did not close the menu")
            self.hand(4, "attack")
            require(self.is_block(pos, "minecraft:air"), "same axe could not break the empty unfitted barrel")
            pick_up(self, pos)
            self.has(DROP, 1)

    def run(self, args):
        self.setup(args.scale)
        self.exercise(CHEST)
        self.exercise(BARREL)
        self.finish(args)

    def restart(self, args):
        prior = json.loads((args.previous / "live.json").read_text())
        stopped = json.loads((args.previous / "stopped.json").read_text())
        require((prior["pair"], prior["scale"], prior["bag"]) == (args.pair, args.scale, FINAL)
                and stopped["bag"] == {k: n for k, n in FINAL.items() if n}, "wrong prior run")
        self.join(args.scale, True)
        self.kind, self.pos = "chest", CHEST
        require(self.is_block(CHEST, "coppermine:diamond_chest[facing=north]")
                and self.is_block(BARREL, "minecraft:air"), "blocks changed after restart")
        expected = [(0, CU, 1088), (1, GEM, 3)]
        self.check("loaded", (4, 0), expected)
        for key, count in FINAL.items():
            self.has(key, count)
        self.open()
        require(container_items(self.session.screen()) == [(0, CU, 64), (1, GEM, 3)], "wrong reopened previews")
        self.slot(0, hover=True)
        self.session.frame("reopened", 6)
        self.slot(0)
        self.check("taken", (4, 0), [(0, CU, 1024), (1, GEM, 3)])
        self.slot(0)
        self.check("restored", (4, 0), expected)
        close(self.session)
        self.finish(args)

    def finish(self, args):
        bag = {key: self.has(key, count) for key, count in FINAL.items()}
        require(self.server.passed("drops", "execute unless entity @e[type=item,x=512,y=-64,z=384,dx=15,dy=16,dz=15]"),
                "loose items in the fixture")
        self.session.frame("finished", 3)
        self.session.disconnect()
        require(self.server.run("logout", "list").startswith("There are 0 "), "player still connected")
        self.server.rcon.stop()
        self.report.update(pair=args.pair, scale=args.scale, bag=bag)
        (args.evidence / "live.json").write_text(json.dumps(self.report, indent=2) + "\n")


def verify(args, world):
    live = json.loads((args.evidence / "live.json").read_text())
    require((live["pair"], live["scale"], live["bag"]) == (args.pair, args.scale, FINAL), "wrong live result")
    # A closed RCON socket can precede the launcher's final write. Run after process exit.
    with (world / "session.lock").open("rb") as lock:
        if sys.platform == "linux":
            import fcntl
            fcntl.lockf(lock, fcntl.LOCK_SH | fcntl.LOCK_NB)
        region = world / "region"
        start, end = (516, -60, 392), (522, -60, 392)
        states, blocks = world_files.area(region, start, end)
        require(states[start].startswith("coppermine:diamond_chest[facing=north")
                and states[end] == "minecraft:air" and set(blocks) == {start}, "wrong stopped blocks")
        stock = blocks[start]
        require("Items" not in stock and "LootTable" not in stock and stock["id"] == "coppermine:tiered_chest",
                "missing fitted store or second inventory")
        matrix = stock["TieredMatrix"]
        expected = live["chest-restored" if "chest-loaded" in live else "chest-refunded"]
        require(matrix["Size"] == 108 and matrix["Version"] == 1 and matrix["Matrices"] == expected["sockets"]
                and [[c["Slot"], c["Item"]["id"], c["Count"]] for c in matrix["Cells"]] == expected["cells"]
                and all(c["Item"].get("count", 1) == 1 for c in matrix["Cells"]), "stopped stock changed")
        owner, = (world / "playerdata").glob("*.dat")
        saved = world_files.read(owner)["Inventory"]
        require(len({s["Slot"] for s in saved}) == len(saved), "duplicate saved slot")
        bag = Counter()
        for stack in saved:
            count = stack.get("count", 1)
            require(0 <= stack["Slot"] < 36 and 0 < count <= 64, "invalid saved slot or stack size")
            if stack["id"] == DROP:
                components = stack.get("components", {})
                require(not components.get("minecraft:container") and not components.get("minecraft:block_entity_data"),
                        "recovered barrel still carries block data or contents")
            bag[stack["id"]] += count
        require(bag == {k: n for k, n in live["bag"].items() if n}, f"saved player mismatch {bag}")
        entities = world_files.chunk(world / "entities", 32, 24)
        require(not any(e["id"] == "minecraft:item" for e in (entities or {}).get("Entities", [])), "saved drops")
        chunk = world_files.chunk(region, 32, 24)
        receipt = dict(bag=bag, matrix=matrix, chunkTime=chunk["LastUpdate"],
                       levelTime=world_files.read(world / "level.dat")["Data"]["Time"])
        path = args.evidence / "stopped.json"
        if path.exists():
            require(json.loads(path.read_text()) == receipt, "stopped receipt changed")
        else:
            path.write_text(json.dumps(receipt, indent=2) + "\n")
        print(json.dumps(receipt))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("run", "restart", "verify"))
    parser.add_argument("--previous", type=Path)
    parser.add_argument("--scale", type=int, choices=(2, 3), required=True)
    parser.add_argument("--pair", choices=("matrix480", "matrix480s3"), default="matrix480")
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    server, client = fixture(args.pair)
    if (args.previous is not None) != (args.mode == "restart"):
        parser.error("only restart requires --previous")
    if args.mode != "verify":
        args.evidence.mkdir(parents=True, exist_ok=False)
        scene = Trial(Server(server, args.evidence, None, None), ui.Session(client, args.evidence, PLAYER), PLAYER, {})
        if args.mode == "restart":
            scene.restart(args)
        else:
            scene.run(args)
    else:
        verify(args, server / "world")
