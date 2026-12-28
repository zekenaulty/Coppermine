"""#396 · Compare real FTB map and command loads with existing flags after a cold login.

Only the disposable map396 pair and server probe in fixtures/foldmap. Release the operator's
keys on interruption. No server config edits or operator permission for MapKeeper.
"""
import argparse
import hashlib
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
from rcon import Rcon, properties  # noqa: E402
from industrial_line import require  # noqa: E402
import ui  # noqa: E402
from recovery_stop import stop_and_verify  # noqa: E402
import world_files  # noqa: E402

SERVER, CLIENT = (Path("runs/qa-" + side + "-map396") for side in ("server", "client"))
PLAYER = "MapKeeper"
SITES = ("24", "26", "56", "88")
SHIFT = "key.keyboard.left.shift"


class Trial:
    def __init__(self, evidence):
        require(all(p.resolve() == p.absolute() and (p / ".mcbotty-disposable").is_file()
                    for p in (SERVER, CLIENT)), "disposable pair required")
        props = properties(SERVER)
        require((SERVER / ".mapprobe").read_text().strip() == "map396"
                and props["server-ip"] == "127.0.0.1" and props["level-name"] == "world"
                and props["level-seed"] == "396" and props["level-type"].replace("\\", "") == "minecraft:flat",
                "require isolated map396")
        self.address = "127.0.0.1:" + props["server-port"]
        self.ev = evidence
        self.ev.mkdir(parents=True, exist_ok=True)
        self.s = ui.Session(CLIENT, evidence, PLAYER)
        self.r = Rcon.for_server(SERVER, timeout=120)

    def record(self, **row):
        with (self.ev / "events.jsonl").open("a") as log:
            print(json.dumps(row), file=log)

    def cmd(self, command):
        result = self.r.command(command).strip()
        self.record(command=command, reply=result)
        return result

    def sample(self, step, which="now"):
        raw = self.r.command(f"mapprobe {which}").strip()
        require(raw.startswith("{"), f"probe not ready for {step}")
        data = json.loads(raw)
        self.record(step=step, **data)
        require(data["ready"] and data["players"] <= 1 and not data.get("op")
                and data["otherSources"] == 0, f"unexpected authority at {step}")
        for site in SITES:
            row = data[site]
            require(row["otherTicket"] == row["plainTicket"] == 0 and row["ownTicket"] in (0, 1),
                    f"extra ticket on {site}")
            counts = [row[k] for k in ("top", "hopper", "out")]
            require(counts == [-1, -1, -1] or min(counts) >= 0 and sum(counts) == 1024,
                    f"{step} stock {site} {counts}")
        return data

    def wait(self, label, test, timeout=180):
        deadline = time.monotonic() + timeout
        while True:
            row = self.sample(label)
            if test(row):
                return row
            require(time.monotonic() < deadline, f"timeout at {label}")
            time.sleep(.6)

    def startup(self, new):
        self.r.wait_ready(timeout=900)
        require(not self.s.status()["in_world"] and self.s.status()["input_isolation"]["enabled"],
                "start disconnected with input isolation")
        require(not json.loads((SERVER / "ops.json").read_text()), "no operators allowed")
        require(bool(list((SERVER / "world/playerdata").glob("*.dat"))) != new, "wrong save")
        deadline = time.monotonic() + 120
        while not self.r.command("mapprobe settled").strip().startswith("{"):
            require(time.monotonic() < deadline, "no startup snapshot")
            time.sleep(1)
        self.policy(new)
        for which in ("first", "settled", "now"):
            v = self.sample(("new-" if new else "cold-") + which, which)
            require(not v["seenPlayer"] and not v["players"] and not v["before"] and not v["after"],
                    "unexpected visit or load request")
            if new:
                require(v["claims"] == v["flags"] == 0, "preexisting claim")
            else:
                self.cold(v)
        if new:
            for cmd in ("difficulty peaceful", "gamerule doMobSpawning false", "time set 6000",
                        "gamerule doDaylightCycle false", "weather clear"):
                self.cmd(cmd)

    def policy(self, new=False):
        config = SERVER / "config/ftbchunks-world.snbt"
        digest = hashlib.sha256(config.read_bytes()).hexdigest()
        path = self.ev / "ftb-world.sha256"
        if new:
            path.write_text(digest + "\n")
        require(path.read_text().strip() == digest, "changed world policy")

    def join(self):
        self.s.join_server(self.address)
        self.s.wait_for("clock", lambda v: v["in_world"] and self.s.bridge.game_time() is not None, timeout=180)
        self.s.act("arrived", "settle", 40)
        require(self.s.state()["player"]["gamemode"] == "survival" and self.cmd("list").endswith(": " + PLAYER),
                "one Survival player required")
        return self.sample("joined")

    def move(self, x):
        require("Teleported" in self.cmd(f"tp {PLAYER} {x*16 + 8.5} -60 389.5 0 12"), "move failed")
        self.s.act("move", "settle", 35)
        self.wait(f"at-{x}", lambda v: v["chunk"] == [x, 24] and
                  (str(x) not in SITES or v[str(x)]["ticking"]))

    def rig(self, x):
        self.move(x)
        a = x * 16 + 8
        stock = ",".join('{Slot:%db,id:"minecraft:cobblestone",count:64}' % i for i in range(16))
        for y, block in ((-60, "barrel"), (-59, "hopper[facing=down]"), (-58, "barrel{Items:[" + stock + "]}")):
            reply = self.cmd(f"setblock {a} {y} 392 {block} keep")
            require("Changed the block" in reply, f"occupied rig {x} at {y}")
        self.wait(f"working-{x}", lambda v: v[str(x)]["out"] > 0)

    def open_map(self):
        self.s.act("shift", "raw-key", SHIFT, "down")
        try:
            self.s.act("open", "raw-key", "key.keyboard.m", "click")
        finally:
            self.s.act("unshift", "raw-key", SHIFT, "up")
        self.s.act("map", "settle", 12)
        require(self.s.screen_class().endswith("ScreenWrapper"), "need FTB claim map")

    def click(self, label, shift=False, right=False):
        require(self.s.screen_class().endswith("ScreenWrapper"), "map closed")
        if shift:
            self.s.act("shift", "raw-key", SHIFT, "down")
        try:
            self.s.press(label, 320, 179, 1 if right else 0)
        finally:
            if shift:
                self.s.act("unshift", "raw-key", SHIFT, "up")
        self.s.act(label, "settle", 15)
        self.s.frame(label, 3)
        return self.sample(label)

    def close_map(self):
        self.s.act("close", "raw-key", "key.keyboard.escape", "click")
        self.s.act("closed", "settle", 10)
        require(not self.s.screen_class(), "map stayed open")

    def ftb(self, label, action):
        require(action in ("claim", "load", "unload", "unclaim"), "bad action")
        self.s.act(label, "command", "ftbchunks " + action + " 0")
        self.s.act(label, "settle", 15)
        self.s.frame(label, 3)
        return self.sample(label)

    def owned(self, v, online=True):
        contract = json.loads((self.ev / "owner.json").read_text())
        require(v["valid"] and v["id"] == contract["id"] == contract["actor"]
                and v["owner"] == contract["owner"] == "00000000-0000-0000-0000-000000000000"
                and v["players"] == int(online) and v["member"] == online
                and (not online or v["actor"] == contract["actor"]), "owner mismatch")
        require((v["maxFlags"], v["maxClaims"], v["offline"]) == (25, 500, False), "changed FTB policy")
        require(v["flags"] == v["reservations"] <= v["maxFlags"] and v["claims"] <= v["maxClaims"],
                "quota mismatch")

    def retained(self, v, online):
        self.owned(v, online)
        require(v["claims"] == 3 and v["flags"] == 2, "lost claim or reservation")
        for x in SITES:
            row = v[x]
            reserved = x in ("24", "56")
            require(row["sameTeam"] == (x != "26") and row["flagged"] == reserved, f"unexpected claim at {x}")
            require(row["ownTicket"] == int(reserved and (online or v["offline"])), f"wrong ticket at {x}")

    def cold(self, v):
        self.retained(v, False)
        recorded = json.loads((self.ev / "reservations.json").read_text())
        require(not any(v[k]["present"] or v[k]["ticking"] for k in SITES), "unexpected pre-login residency")
        for k in ("24", "56"):
            require(v[k]["since"] == recorded[k] and not v[k]["expired"] and not v[k]["ownTicket"],
                    "stale flag or early ticket")

    def verify_motion(self, label):
        def remote(v):
            return (v["chunk"] == [152, 24] and all(v[k]["ticking"] and v[k]["out"] >= 0
                    for k in ("24", "56")) and not v["88"]["present"] and v["26"]["present"] and v["26"]["out"] >= 0
                    and not v["26"]["ticking"])

        start = self.wait(label + "-start", remote, 300)
        self.retained(start, True)
        end = self.wait(label + "-end", lambda v: v["tick"] >= start["tick"] + 80)
        self.retained(end, True)
        require(remote(end), "remote status changed")
        for k in ("24", "56"):
            delta = end[k]["out"] - start[k]["out"]
            elapsed = end["tick"] - start["tick"]
            require(elapsed // 8 <= delta <= (elapsed + 7) // 8, f"{k} transfer cadence")
        require(start["26"]["out"] == end["26"]["out"], "neighbor moved")
        return end

    def stop(self, label):
        require(not self.s.status()["in_world"] and self.cmd("list").startswith("There are 0 "), "logout first")
        before = self.sample(label + "-pre-stop")
        stop_and_verify(SERVER, self.r)
        self.record(step=label + "-stopped", **before)

    def saved(self, label):
        self.policy()
        rows = [json.loads(line) for line in (self.ev / "events.jsonl").read_text().splitlines()]
        final = label == "final-stop"
        last = rows[-1]
        expected = "released-stopped" if final else "reservations-stopped"
        require(last.get("step") == expected and not last["players"] and not any(
            last[k]["present"] or last[k]["ticking"] or last[k]["ownTicket"] for k in SITES),
            "wrong phase or incomplete shutdown")
        if final:
            team, = (SERVER / "world/ftbchunks").glob("*.snbt")
            require("chunks: { }" in [line.strip() for line in team.read_text().splitlines()], "claims on disk")
            require(last["claims"] == last["flags"] == 0, "claims remain")
        else:
            self.cold(last)
        world = SERVER / "world"
        receipt = {"tick": world_files.read(world / "level.dat")["Data"]["Time"]}
        for key in SITES:
            x = int(key)
            chunk = world_files.chunk(world / "region", x, 24)
            blocks = {(b["x"], b["y"], b["z"]): b for b in chunk["block_entities"]}
            counts = []
            for y, kind in ((-58, "barrel"), (-59, "hopper"), (-60, "barrel")):
                block = blocks[x * 16 + 8, y, 392]
                items = block.get("Items", [])
                require(block["id"] == "minecraft:" + kind and all(i["id"] == "minecraft:cobblestone"
                        and 0 < i["count"] <= 64 for i in items), f"unexpected stock at {key}")
                counts.append(sum(i["count"] for i in items))
            require(sum(counts) == 1024, f"inventory drift at {key}")
            entities = world_files.chunk(world / "entities", x, 24)
            require(not any(e["id"] == "minecraft:item" for e in (entities or {}).get("Entities", [])),
                    f"loose item at {key}")
            receipt[key] = counts
        require(receipt["tick"] >= last["tick"], "save precedes stop check")
        if final:
            old = json.loads((self.ev / "first-stop.json").read_text())
            require(receipt["tick"] > old["tick"] and all(receipt[k][2] > old[k][2] for k in ("24", "56")),
                    "no progress after restart")
        path = self.ev / f"{label}.json"
        if path.exists():
            require(json.loads(path.read_text()) == receipt, f"changed {label}")
        else:
            path.write_text(json.dumps(receipt, indent=2) + "\n")
        return receipt

    def remember(self, row):
        require(row["claims"] == row["flags"] == 1 and row["24"]["ownTicket"] == 1 and row["24"]["sameTeam"]
                and row["before"] == row["after"] == {"24": 1}, "missed map load")
        contract = {k: row[k] for k in ("id", "actor", "owner")}
        (self.ev / "owner.json").write_text(json.dumps(contract))
        self.owned(row)

    def entries(self):
        self.close_map()
        self.move(56)
        v = self.ftb("command-claim", "claim")
        self.owned(v)
        require(v["claims"] == 2 and v["flags"] == 1 and v["56"]["sameTeam"], "command claim")
        v = self.ftb("command-load", "load")
        self.owned(v)
        require(v["claims"] == v["flags"] == 2 and v["56"]["ownTicket"] == 1
                and v["before"] == v["after"] == {"24": 1, "56": 1}, "command load")

    def guard(self):
        self.move(88)
        self.open_map()
        v = self.click("room-claim")
        self.retained(v, True)
        require(not v["rejected"], "unexpected refusal")
        v = self.click("room-map", shift=True)
        self.retained(v, True)
        require(v["rejected"] == 1 and "88" not in v["after"], "missing map refusal")
        self.close_map()
        v = self.ftb("room-command", "load")
        self.retained(v, True)
        require(v["rejected"] == 2 and "88" not in v["after"], "missing command refusal")
        (self.ev / "reservations.json").write_text(json.dumps({k: v[k]["since"] for k in ("24", "56")}))

    def first_stop(self):
        # Seed only once all map input is finished so first-pass transfers have known headroom.
        for x in (88, 26, 24, 56):
            self.rig(x)
        self.move(152)
        self.verify_motion("away")
        self.s.disconnect()
        logged = self.wait("logout", lambda v: not v["players"])
        self.retained(logged, False)
        require(not logged["offline"], "requires the default online-only player")
        self.wait("dormant", lambda v: not any(v[k]["present"] or v[k]["ticking"] for k in SITES), 300)
        self.stop("reservations")

    def first_run(self):
        self.startup(True)
        self.join()
        self.move(24)
        self.open_map()
        self.s.frame("open", 15)
        v = self.click("map-claim")
        require(v["claims"] == 1 and not v["flags"] and v["24"]["sameTeam"], "missed map claim")
        self.remember(self.click("map-load", shift=True))
        self.entries()
        self.guard()
        self.first_stop()

    def restore(self):
        retained = json.loads((self.ev / "reservations.json").read_text())
        prior = json.loads((self.ev / "first-stop.json").read_text())
        joined = self.join()
        self.retained(joined, True)
        require(joined["chunk"] == [152, 24], "visit would contaminate ticket restoration")
        result = self.verify_motion("restored")
        require(not result["before"] and not result["after"] and not result["rejected"],
                "restoration re-entered a request hook")
        for key in ("24", "56"):
            require(result[key]["since"] == retained[key] and result[key]["out"] > prior[key][2],
                    "expected the original reservation and real production")
        require(result["26"]["out"] == prior["26"][2], "neighbor moved across restart")

    def clear(self):
        self.move(88)
        row = self.ftb("room-retry", "load")
        self.retained(row, True)
        require(row["before"] == {"88": 1} and row["rejected"] == 1 and not row["after"], "guard missing")
        row = self.ftb("room-release", "unclaim")
        require(row["claims"] == 2 and not row["88"]["sameTeam"], "room still claimed")
        self.move(56)
        row = self.ftb("command-unload", "unload")
        self.owned(row)
        require(row["flags"] == 1 and row["24"]["ownTicket"] == 1 and not row["56"]["ownTicket"]
                and row["56"]["sameTeam"] and not row["56"]["flagged"], "command unload")
        row = self.ftb("command-release", "unclaim")
        require(row["claims"] == 1 and not row["56"]["sameTeam"], "command claim remains")
        self.move(24)
        self.open_map()
        row = self.click("map-unload", shift=True, right=True)
        self.owned(row)
        require(not row["flags"] and not row["24"]["ownTicket"] and row["24"]["sameTeam"], "map unload")
        row = self.click("map-release", right=True)
        require(row["claims"] == row["flags"] == 0, "map claim remains")
        self.close_map()
        self.move(152)
        clear = self.wait("cleared", lambda v: not any(v[x]["present"] or v[x]["ticking"] for x in SITES), 300)
        require(not any(clear[k]["ownTicket"] for k in SITES), "ticket leak")
        self.s.disconnect()
        self.wait("departed", lambda v: v["players"] == 0)
        self.stop("released")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("entries", "first-stop", "reopen", "final-stop"))
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    if args.mode == "entries":
        require(not args.evidence.exists(), "start with fresh evidence")
    trial = Trial(args.evidence)
    if args.mode == "entries":
        trial.first_run()
    elif args.mode == "reopen":
        trial.startup(False)
        trial.restore()
        trial.clear()
    else:
        trial.saved(args.mode)
