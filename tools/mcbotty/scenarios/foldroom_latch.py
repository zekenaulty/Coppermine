"""#396 · An inert barrel, two Survival clients and delayed workshop save acknowledgments.

Only the isolated latch396 fixture. The guest actually walks in and out. Work, unload,
save and claim signals are synthetic. A successful dry run must still leave the barrel.
"""
import argparse
import json
from pathlib import Path
import sys
import time

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
from rcon import Rcon, properties  # noqa: E402
from industrial_line import read, require  # noqa: E402
import ui  # noqa: E402
import world_files  # noqa: E402

SERVER = Path("runs/qa-server-latch396")
KEEPER = Path("runs/qa-client-latchkeeper396")
GUEST = Path("runs/qa-client-latchguest396")
DOOR = "40 -60 40"


class Trial:
    def __init__(self, evidence):
        require(all((path / ".mcbotty-disposable").is_file() for path in (SERVER, KEEPER, GUEST)),
                "prepare a disposable server and both clients")
        props = properties(SERVER)
        require((SERVER / ".latchprobe").read_text().strip() == "latch396"
                and props["server-ip"] == "127.0.0.1" and props["level-name"] == "world"
                and props["level-seed"] == "396" and props["level-type"].replace("\\", "") == "minecraft:flat",
                "expected isolated flat latch396")
        self.address = "127.0.0.1:" + props["server-port"]
        self.r = Rcon.for_server(SERVER, timeout=120)
        self.ev = evidence
        self.ev.mkdir(exist_ok=True, parents=True)
        self.a = ui.Session(KEEPER, evidence / "keeper", "LatchKeeper")
        self.b = ui.Session(GUEST, evidence / "guest", "LatchGuest")

    def record(self, **row):
        with (self.ev / "events.jsonl").open("a", encoding="utf-8") as log:
            log.write(json.dumps(row) + "\n")

    def cmd(self, command):
        reply = self.r.command(command).strip()
        self.record(command=command, reply=reply)
        return reply

    def sample(self, label):
        raw = self.r.command("latchprobe").strip()
        require(raw.startswith("{"), f"probe missing at {label}: {raw[:100]}")
        state = json.loads(raw)
        self.record(step=label, **state)
        require(state["attempts"] == 0 or state["door"], "lost the original physical entrance")
        return state

    def wait(self, label, test, timeout=120):
        deadline = time.monotonic() + timeout
        while True:
            v = self.sample(label)
            if test(v):
                return v
            require(time.monotonic() < deadline, f"timeout at {label}: {v}")
            time.sleep(.5)

    def signal(self, action):
        require(self.cmd(f"latchprobe {action}") == action, f"signal refused {action}")

    def join(self):
        self.r.wait_ready(timeout=900)
        require(not any((SERVER / "world/playerdata").glob("*.dat")), "start with a fresh world")
        require(self.cmd("list").startswith("There are 0 "), "start disconnected")
        # RCON can become available just before the first server tick sets the probe level.
        deadline = time.monotonic() + 30
        while not self.r.command("latchprobe").strip():
            require(time.monotonic() < deadline, "no probe before first tick")
            time.sleep(.5)
        require(self.sample("start")["status"] == "idle", "trial already started")
        require(all(not s.status()["in_world"] for s in (self.a, self.b)), "clients already connected")
        require(all(s.status().get("input_isolation", {}).get("enabled") for s in (self.a, self.b)),
                "both clients need isolated bridge input")
        for s in (self.a, self.b):
            s.join_server(self.address)
            s.wait_for("world clock", lambda v: v["in_world"] and s.bridge.game_time() is not None,
                       timeout=150)
            s.act("joined", "settle", 30)
            self.cmd(f"gamemode survival {s.name}")
        players = self.cmd("list")
        require(players.startswith("There are 2 ") and all(s.name in players for s in (self.a, self.b)),
                "expected two clients")

    def scene(self):
        for command in ("difficulty peaceful", "gamerule doMobSpawning false", "time set 6000",
                        "gamerule doDaylightCycle false", "weather clear", "tp LatchKeeper 36.5 -60 34.5 0 0",
                        "tp LatchGuest 37.5 -60 34.5 0 0"):
            self.cmd(command)
        # A real open passage beside a barrel. Neither movement path depends on an active latch.
        for row in ("37 -61 35 46 -61 46 polished_andesite", "38 -61 41 45 -61 45 cut_copper",
                    "42 -61 36 42 -61 45 sea_lantern", "37 -60 35 46 -58 35 glass",
                    "37 -60 46 46 -58 46 glass", "37 -60 40 41 -58 40 waxed_cut_copper",
                    "44 -60 40 46 -58 40 waxed_cut_copper", "42 -58 40 43 -58 40 waxed_cut_copper"):
            require("Successfully filled" in self.cmd("fill " + row), f"failed enclosure {row}")
        for row in (DOOR + " barrel[facing=north]", "40 -59 40 copper_bulb[lit=true]",
                    "41 -58 40 sea_lantern", "44 -58 40 sea_lantern"):
            require("Changed the block" in self.cmd("setblock " + row), row)
        require(read(self.cmd, DOOR, "Items") == "[]", "empty barrel required")
        for s, where in ((self.a, "40.5 -60 37.5 0 20"), (self.b, "42.5 -60 37.5 0 8")):
            self.cmd(f"tp {s.name} {where}")
            s.act("empty", "key", "key.hotbar.7", "click")
            s.act("position", "settle", 15)
            state = s.state()["player"]
            require(state["gamemode"] == "survival" and state["name"] == s.name, "unexpected player")
        self.a.frame("placed", 20)

    def click(self, label, expected, cancel=False):
        start = self.sample(label + "-before")
        try:
            if cancel:
                self.a.act(label, "key", "key.sneak", "down")
                self.a.act(label, "settle", 5)
            self.a.act(label, "key", "key.use", "click")
            end = self.wait(label, lambda v: v["uses"] > start["uses"], 30)
        finally:
            if cancel:
                self.a.act(label, "key", "key.sneak", "up")
        require(end["uses"] == start["uses"] + 1 and end["status"] == expected, f"{label}: {end}")
        return end

    def save_request(self, label):
        self.signal("stop")
        old = self.sample(label + "-stopped")
        still = self.wait(label + "-waiting", lambda v: v["tick"] > old["tick"])
        require(still["status"] == "STOPPING" and not still["requested"], "saved without unload")
        self.signal("unload")
        return self.wait(label + "-saving", lambda v: v["status"] == "SAVING" and v["requested"])

    def late(self, label, expected):
        before = self.sample(label + "-before")
        self.signal("late")
        after = self.wait(label, lambda v: v["tick"] > before["tick"] and v["late"] > before["late"])
        require(after["status"] == expected and all(before[k] == after[k] for k in
                ("attempts", "start", "active", "requested", "previews")), f"late acknowledgment changed {after}")

    def walk(self, entering):
        label = "return" if entering else "exit"
        s = self.b
        key = "key.forward" if entering else "key.back"
        try:
            s.act(label, "key", key, "down")
            self.wait(label, lambda v: v["occupied"] == entering, 60)
        finally:
            s.act(label, "key", key, "up")
        s.act(label, "settle", 8)
        player = s.state()["player"]
        self.record(walk=label, feet=[player[k] for k in "xyz"])
        require(self.sample(label + "-after")["occupied"] == entering, "guest crossed back")

    def guest_use(self):
        # A second player cannot take over a live owner's attempt.
        before = self.sample("owner-pending")
        try:
            self.b.act("look", "look", 33.69, 17.3)
            self.b.act("target", "settle", 6)
            self.b.act("guest-use", "key", "key.use", "click")
            result = self.wait("nonowner", lambda v: v["guests"] > before["guests"], 30)
            require(all(result[key] == before[key] for key in ("attempts", "uses", "start", "status", "previews")),
                    "guest affected owner attempt")
        finally:
            self.b.act("restore", "look", 0, 8)

    def cancellation(self):
        self.click("begin", "STOPPING")
        self.a.frame("stopping", 8)
        self.guest_use()
        self.save_request("first")
        self.signal("hold")
        self.a.frame("saving", 8)
        self.click("cancel", "CANCELLED", cancel=True)
        self.late("late-cancelled", "CANCELLED")
        self.a.frame("cancelled", 8)

    def visitor(self):
        self.click("retry", "STOPPING")
        self.save_request("retry")
        self.late("late-retry", "SAVING")
        self.signal("hold")
        self.signal("ack")
        self.wait("confirm", lambda v: v["status"] == "CONFIRM")
        self.a.frame("confirm", 8)
        self.walk(True)
        state = self.wait("blocked", lambda v: v["status"] == "VISITOR")
        require(not state["active"] and state["previews"] == 0, "guest did not cancel handoff")
        self.a.frame("visitor", 8)
        self.b.frame("inside", 8)
        self.click("occupied", "VISITOR")
        self.walk(False)
        self.late("late-exit", "VISITOR")
        self.b.frame("outside", 8)

    def timeout(self):
        busy = self.click("busy", "STOPPING")
        done = self.wait("timeout", lambda v: v["status"] == "TIMEOUT", 210)
        require(done["tick"] - busy["start"] >= 800 and not done["active"] and done["previews"] == 0,
                "delay allowed pickup")
        self.a.frame("timeout", 8)

    def authority(self):
        self.click("claim", "STOPPING")
        self.save_request("claim")
        self.signal("ack")
        self.wait("ready", lambda v: v["status"] == "CONFIRM")
        self.signal("deny")
        end = self.wait("denied", lambda v: v["status"] == "DENIED")
        require(not end["active"] and end["previews"] == 0, "permission loss ignored")
        self.a.frame("denied", 8)
        self.signal("allow")

    def held_use(self):
        self.click("repeat", "STOPPING")
        self.save_request("repeat")
        start = self.sample("repeat-start")
        try:
            self.a.act("hold-use", "key", "key.use", "down")
            self.wait("held-use", lambda v: v["uses"] > start["uses"], 30)
            self.signal("ack")
            ready = self.wait("held-after-ack", lambda v: v["status"] == "CONFIRM"
                              or v["previews"] > 0 or not v["active"], 30)
            end = self.wait("held-after-ack", lambda v: v["previews"] > 0
                            or v["tick"] >= ready["tick"] + 40, 45)
        finally:
            self.a.act("release-use", "key", "key.use", "up")
        self.a.act("released", "settle", 8)
        require(ready["status"] == end["status"] == "CONFIRM" and end["previews"] == 0
                and end["uses"] > ready["uses"] and end["start"] == start["start"]
                and end["attempts"] == start["attempts"],
                f"held use confirmed or did not repeat: {end}")
        self.click("stop-repeat", "CANCELLED", cancel=True)

    def link(self, label, line):
        s = self.a
        s.act(label, "key", "key.chat", "click")
        s.wait_for("chat", lambda v: v["screen"].get("class", "").endswith("ChatScreen"), timeout=30)
        s.frame(label, 5)
        # 1280 x 720, GUI 2, full chat scale. First 16 characters form the link.
        s.act(label, "mouse", "click", "--x", 32, "--y", 315 - 9 * line)
        s.act("wait", "settle", 6)
        if s.screen_class().endswith("ChatScreen"):
            s.act(label, "raw-key", "key.keyboard.escape", "click")

    def finish(self):
        self.click("final", "STOPPING")
        self.save_request("final")
        self.signal("hold")
        self.signal("ack")
        self.wait("ready", lambda v: v["status"] == "CONFIRM")
        before = self.sample("final-prompt")
        self.link("old-link", 1)
        old = self.wait("expired", lambda v: v["expired"] > before["expired"], 30)
        require(old["status"] == "CONFIRM" and old["previews"] == 0 and old["start"] == before["start"],
                "a cancelled link approved another attempt")
        self.link("current-link", 0)
        end = self.wait("confirmed", lambda v: v["status"] == "WOULD_MOVE", 30)
        require(end["previews"] == 1 and not end["active"], "missing one-shot preview")
        self.link("used-link", 0)
        duplicate = self.wait("consumed", lambda v: v["expired"] > end["expired"], 30)
        require(duplicate["status"] == "WOULD_MOVE" and duplicate["previews"] == 1
                and not duplicate["active"], "accepted an already consumed approval")
        self.late("late-final", "WOULD_MOVE")
        self.a.frame("preview", 8)
        for session in (self.a, self.b):
            bag = self.cmd(f"data get entity {session.name} Inventory")
            require("minecraft:barrel" not in bag, "portable barrel")
        require(read(self.cmd, DOOR, "Items") == "[]" and self.sample("done")["previews"] == 1,
                "affected door or repeated handoff")

    def stop(self):
        for s in (self.b, self.a):
            s.disconnect()
        self.wait("empty", lambda _: self.cmd("list").startswith("There are 0 "))
        require("Saved the game" in self.cmd("save-all flush"), "save failed")
        self.r.stop()
        self.saved()

    def saved(self):
        root = SERVER / "world"
        files = list((root / "playerdata").glob("*.dat"))
        require(len(files) == 2, "missing player file")
        for path in files:
            require(not any(i["id"] == "minecraft:barrel" for i in world_files.read(path)["Inventory"]),
                    "barrel in saved player")
        chunk = world_files.chunk(root / "region", 2, 2)
        barrels = [b for b in chunk["block_entities"] if b["id"] == "minecraft:barrel"]
        require(len(barrels) == 1 and not barrels[0]["Items"]
                and [barrels[0][k] for k in "xyz"] == [40, -60, 40], "saved door mismatch")
        drops = world_files.chunk(root / "entities", 2, 2)
        require(not any(e["id"] == "minecraft:item" for e in (drops or {}).get("Entities", [])), "loose item")
        self.record(stopped=world_files.read(root / "level.dat")["Data"]["Time"],
                    chunkTime=chunk["LastUpdate"], players=2, placed=1, carried=0, drops=0)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--evidence", type=Path, required=True)
    target = parser.parse_args().evidence
    require(not target.exists(), "use a new evidence directory")
    trial = Trial(target)
    trial.join()
    trial.scene()
    trial.cancellation()
    trial.visitor()
    trial.timeout()
    trial.authority()
    trial.held_use()
    trial.finish()
    trial.stop()
