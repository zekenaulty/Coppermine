"""#396 · Native rollback, identical live data, block substitution and cold reads.

Only the disposable witness396 pair. Use the setup in fixtures/foldwitness. Run place,
restart the same server, then reopen. No access is granted by the QA instrument.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import world_files  # noqa: E402
import ui  # noqa: E402
from rcon import Rcon, properties  # noqa: E402
from foldroom_placement import PLAYER, ITEM, SOURCE, check, read_save, require  # noqa: E402

SERVER = Path("runs/qa-server-witness396")
CLIENT = Path("runs/qa-client-witness396")


def check_stock(data, evidence, placed=True):
    """Account separately for the witnessed Workshop dividend. Never change the save."""
    stock = data["stock"]
    if placed:
        if data["label"] == "closed":
            paid = stock
        else:
            paid = json.loads((evidence / "closed.json").read_text())["stock"]
            require(stock == paid, "post-placement inventory changed")
        award = {"Slot": 1, "id": "minecraft:cobblestone", "count": 4}
        if paid[:1] == [award]:
            player, = [world_files.read(f) for f in (SERVER / "world/playerdata").glob("*.dat")]
            building = player["NeoForgeData"]["PlayerPersisted"]["CoppermineCopperline"]["Building"]
            require(building.get("Found") == 1 and building["Dry"] == 0 and player["XpTotal"] == 6,
                    "missing Workshop dividend evidence")
            stock = stock[1:]
    check(dict(data, stock=stock, label="placed" if placed else "issued"))


class Witness:
    def __init__(self, evidence):
        require(all((p / ".mcbotty-disposable").is_file() and p.resolve() == p.absolute()
                    for p in (SERVER, CLIENT)), "use only disposable witness396")
        props = properties(SERVER)
        require((SERVER / ".doorprobe").read_text().strip() == "witness396"
                and props["server-ip"] == "127.0.0.1" and props["level-name"] == "world"
                and props["level-seed"] == "396" and props["level-type"].replace("\\", "") == "minecraft:flat",
                "expected isolated flat witness396")
        self.world = SERVER / "world"
        self.ev = evidence
        self.ev.mkdir(parents=True, exist_ok=True)
        self.r = Rcon.for_server(SERVER, timeout=120)
        self.s = ui.Session(CLIENT, evidence / "client", PLAYER)
        self.address = "127.0.0.1:" + props["server-port"]

    def cmd(self, line):
        result = self.r.command(line).strip()
        with (self.ev / "console.jsonl").open("a") as f:
            print(json.dumps([line, result]), file=f)
        return result

    def sample(self, label):
        raw = self.r.command("doorprobe").strip()
        require(raw.startswith("{"), f"missing instrument at {label}: {raw[:110]}")
        state = json.loads(raw)
        with (self.ev / "trace.jsonl").open("a") as f:
            print(json.dumps(dict(label=label, **state)), file=f)
        return state

    def wait(self, label, check, timeout=120):
        deadline = time.monotonic() + timeout
        while True:
            state = self.sample(label)
            if check(state):
                return state
            require(time.monotonic() < deadline, f"{label}: {state}")
            time.sleep(.5)

    def control(self, action):
        require(self.cmd(f"doorprobe {action}") == action, f"declined control {action}")

    def join(self, fresh):
        self.r.wait_ready(timeout=900)
        require(not self.s.status()["in_world"] and self.cmd("list").startswith("There are 0 "),
                "start with the client disconnected")
        require(self.s.status().get("input_isolation", {}).get("enabled"), "need isolated bridge")
        require(bool(list((self.world / "playerdata").glob("*.dat"))) != fresh, "wrong phase")
        deadline = time.monotonic() + 30
        while not self.r.command("doorprobe").strip():
            require(time.monotonic() < deadline, "waiting for first tick")
            time.sleep(.5)
        first = self.sample("startup")
        require(first["mode"] == "idle" and first["uses"] == first["places"] == 0, "instrument already used")
        self.s.join_server(self.address)
        self.s.wait_for("world clock", lambda v: v["in_world"] and self.s.bridge.game_time() is not None,
                        timeout=150)
        self.s.act("join", "settle", 20)
        require(self.cmd("list").endswith(": " + PLAYER) and self.s.state()["player"]["name"] == PLAYER,
                "wrong player")

    def setup(self):
        for key, stat in (("nativeUse", "used"), ("nativeBreak", "mined")):
            require("Created new objective" in self.cmd(f"scoreboard objectives add {key} minecraft.{stat}:{ITEM.replace(':', '.')}"),
                    "fresh world required")
        for command in ("difficulty peaceful", "gamerule doMobSpawning false", "gamerule doDaylightCycle false",
                        "gamerule spawnChunkRadius 0", "time set 6000", "weather clear",
                        "tp DoorKeeper 40.5 -60 37.5 0 29", "gamemode survival DoorKeeper",
                        "clear DoorKeeper", "curios clear DoorKeeper", "fill 37 -61 34 47 -61 43 polished_andesite",
                        "fill 37 -60 34 47 -56 43 air",
                        'item replace entity DoorKeeper hotbar.0 with coppermine:copper_barrel[minecraft:custom_data={Seat:"QA396",Serial:71,Generation:1}]',
                        "item replace entity DoorKeeper hotbar.3 with minecraft:iron_ingot 13",
                        "item replace entity DoorKeeper hotbar.5 with minecraft:iron_axe"):
            self.cmd(command)
        self.s.act("select", "key", "key.hotbar.1", "click")
        self.s.frame("key", 15)
        target = self.s.state()["crosshair"]
        require(self.s.state()["player"]["gamemode"] == "survival"
                and (target["x"], target["y"], target["z"], target["face"]) == (40, -61, 40, "up"),
                "survival player must aim at the support")

    def save(self, label, stop=False):
        if stop:
            self.s.disconnect()
            self.wait("leave", lambda _: self.cmd("list").startswith("There are 0 "))
        require("Saved the game" in self.cmd("save-all flush"), "failed flush")
        if stop:
            self.r.stop()
        data = read_save(self.world, label)
        with (self.ev / (label + ".json")).open("x", encoding="utf-8") as record:
            record.write(json.dumps(data, indent=2) + "\n")
        return data

    def hand(self, label):
        # Client prediction can disagree with the settled action. Only record it.
        p = self.s.state()["player"]
        slot = p["selected_slot"]
        stack = next((i for i in p["inventory"] if i["slot"] == slot and not i["empty"]), None)
        server = self.cmd("data get entity DoorKeeper SelectedItem.id")
        with (self.ev / "hand.jsonl").open("a") as f:
            print(json.dumps(dict(label=label, slot=slot, client=stack["id"] if stack else None,
                                  count=stack["count"] if stack else 0, server=server)), file=f)

    def place(self, action):
        previous = self.sample(action + "-before")
        self.control(action)
        self.s.act(action, "key", "key.use", "click")
        result = self.wait(action, lambda v: v["uses"] > previous["uses"] and v["mode"] == "idle", 40)
        self.s.frame(action, 16)
        self.hand(action)
        require(not result["priorVeto"] and result["stampedAtEvent"]
                and 0 <= result["eventTick"] <= result["settledTick"] <= result["tick"],
                f"missing matched event for {action}: {result}")
        return result

    def ordinary(self):
        require("Items" in self.cmd("data get block " + SOURCE), "missing placed barrel")
        self.s.act("empty", "key", "key.hotbar.7", "click")
        self.s.act("settle", "settle", 8)
        self.s.act("open", "key", "key.use", "click")
        self.s.wait_for("menu", lambda t: (t.get("screen") or {}).get("present"), timeout=30)
        self.s.frame("open", 6)
        menu = self.s.screen_class()
        self.s.act("close", "raw-key", "key.keyboard.escape", "click")
        self.s.wait_for("close", lambda t: not (t.get("screen") or {}).get("present"), timeout=30)
        self.s.frame("closed", 12)
        return menu, self.sample("closed")

    def away(self):
        base = self.sample("before-departure")
        self.cmd("tp DoorKeeper 904.5 -60 392.5 0 20")
        gone = self.wait("absence", lambda v: not v["loaded"] and v["unloads"] > base["unloads"], 300)
        self.cmd("tp DoorKeeper 40.5 -60 37.5 0 20")
        back = self.wait("back", lambda v: v["loaded"] and v["stamped"])
        self.s.frame("back", 20)
        return gone, back

    def physical(self, state, installed):
        require(state["stamped"] and state["equalImage"] and state["loaded"]
                and state["same"] == installed and state["removed"] != installed,
                f"unexpected carrier: {state}")
        require(state["places"] == state["uses"] == state["destroyed"] == 2 and state["denied"] == 1,
                "the place events changed")

    def faults(self):
        ref = self.sample("before-cycle")
        self.physical(ref, True)
        self.control("cycle")
        restored = self.sample("cycled")
        self.physical(restored, True)
        require(restored["cycles"] == 1 and restored["life"] == ref["life"]
                and restored["invalidations"] == ref["invalidations"], "component control changed")
        self.control("reload")
        reloaded = self.sample("reloaded")
        self.physical(reloaded, True)
        require(reloaded["reloads"] == 1 and reloaded["life"] == ref["life"] + 1
                and reloaded["invalidations"] == restored["invalidations"],
                "reloading the same image missed lifetime")
        self.control("replace")
        replaced = self.sample("replaced")
        self.physical(replaced, False)
        require(replaced["invalidations"] > reloaded["invalidations"], "missed direct replacement")
        self.s.frame("replacement", 10)

    def check_placement(self):
        self.join(True)
        self.setup()
        self.checkpoint("issued", False)
        self.follow_issued()

    def follow_issued(self):
        self.hand("issued")
        rolled = self.place("cancel")
        require(rolled["uses"] == rolled["places"] == rolled["destroyed"] == rolled["denied"] == 1
                and rolled["outcome"] == "rolled-back" and not rolled["stamped"] and rolled["handMatches"]
                and rolled["eventCount"] == rolled["finalCount"] == 1, "missing native rollback")
        self.checkpoint("cancelled", False)
        self.hand("before-use")
        paid = self.sample("before-use").get("playerSave")
        require(paid and paid["inFile"] == 1 and paid["diskUses"] == paid["liveUses"] == 0,
                "missing unspent player save")
        success = self.place("allow")
        self.physical(success, True)
        require(success["outcome"] == "observed" and success["handMatches"] and success["eventCount"] == 1
                and success["finalCount"] == 0 and success["life"] == success["originalLife"] >= 0,
                "missing end-of-tick placement evidence")
        menu, closed = self.ordinary()
        self.physical(closed, True)
        require(menu.endswith("TieredStorageScreen") and closed["life"] == success["life"],
                "opening changed the placement")
        self.checkpoint("closed", True)
        after = self.sample("after-flush")
        self.physical(after, True)
        require(after["life"] == success["life"], "flush changed the lifetime")
        observed = after.get("playerSave")
        require(observed and observed["sequence"] > paid["sequence"] and observed["inFile"] == 0
                and observed["liveUses"] == 1 and observed["diskUses"] in (0, 1),
                "missing spent player save")
        self.faults()
        self.checkpoint("replacement", True)
        gone, back = self.away()
        require(gone["unloadMatches"] and gone["replacementAtUnload"] and not gone["sameOnUnload"],
                "missing unload image")
        self.physical(back, False)
        self.checkpoint("stopped", True, stop=True)

    def checkpoint(self, label, placed, stop=False):
        data = self.save(label, stop)
        check_stock(data, self.ev, placed)
        if not stop:
            if label == "issued" and self.cmd("list").startswith("There are 0 "):
                self.rejoin_issued()
            require(self.cmd("list").endswith(": " + PLAYER) and self.s.status()["in_world"],
                    "disconnected after flush")

    def rejoin_issued(self):
        # A slow first flush may time out the client. No native action has happened yet.
        check(read_save(self.world, "issued"))
        self.join(False)
        self.s.wait_for("support", lambda _: self.aimed(), timeout=90)
        require(self.s.state()["player"]["gamemode"] == "survival"
                and self.s.state()["player"]["selected_slot"] == 0, "lost the original setup")
        self.s.frame("issued-again", 10)

    def aimed(self):
        target = self.s.state().get("crosshair") or {}
        return all(target.get(k) == v for k, v in
                   {"x": 40, "y": -61, "z": 40, "face": "up"}.items())

    def reopen(self):
        previous = json.loads((self.ev / "stopped.json").read_text())
        require(previous["label"] == "stopped", "wrong stopped record")
        check_stock(previous, self.ev)
        self.join(False)
        self.s.frame("reopened", 12)
        cold = self.sample("cold")
        require(cold["stamped"] and cold["loaded"] and not cold["same"] and cold["outcome"] == "none"
                and cold["places"] == 0 and cold["originalLife"] == -1, "restored an event across startup")
        self.checkpoint("reopened", True, stop=True)


def after_exit(path, label):
    """Run after confirming the relevant server process has exited."""
    previous = json.loads((path / (label + ".json")).read_text())
    check_stock(previous, path)
    data = read_save(SERVER / "world", label)
    check_stock(data, path)
    require(data == previous, "stopped image changed after port closed")
    print(label, data["world"], data["chunk"], "one native use, one installed barrel")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("phase", choices=("place", "stopped", "reopen", "finished"))
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    if args.phase in ("stopped", "finished"):
        after_exit(args.evidence, "stopped" if args.phase == "stopped" else "reopened")
    elif args.phase == "place":
        require(not args.evidence.exists(), "choose a fresh folder")
        Witness(args.evidence).check_placement()
    else:
        require((args.evidence / "stopped.json").exists() and not (args.evidence / "reopened.json").exists(),
                "restart the server after the first stop")
        Witness(args.evidence).reopen()
