"""#396. Measure an inherited pair of QA tickets, real FTB claims and hopper transfers.

Requires the isolated nest396 fixture. Coordinates denote dedicated Overworld stand-ins.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from rcon import Rcon, properties  # noqa: E402
import ui  # noqa: E402
import world_files  # noqa: E402

SERVER = Path("runs/qa-server-nest396")
CLIENT = Path("runs/qa-client-nest396")
PLAYER = "SeatKeeper"
ROOT = 24
SPARE = 25
A = 56
B = 88
SITES = {"A": A, "B": B, "eastA": A + 1, "eastB": B + 1}
STOCK = 320


def require(ok, message):
    if not ok:
        raise RuntimeError(message)


class Probe:
    def __init__(self, evidence):
        require(all((folder / ".mcbotty-disposable").is_file() for folder in (SERVER, CLIENT)),
                "prepare the disposable pair")
        self.props = props = properties(SERVER)
        require((SERVER / ".foldprobe").read_text().strip() == "nest396"
                and props["server-ip"] == "127.0.0.1" and props["level-name"] == "world"
                and props["level-seed"] == "396" and props["level-type"].replace("\\", "") == "minecraft:flat",
                "expected isolated nest396 flat fixture")
        self.r = Rcon.for_server(SERVER, timeout=120)
        self.ev = evidence
        self.ev.mkdir(exist_ok=True, parents=True)
        self.s = ui.Session(CLIENT, evidence, PLAYER)

    def record(self, row):
        with (self.ev / "events.jsonl").open("a", encoding="utf-8") as log:
            log.write(json.dumps(row) + "\n")

    def cmd(self, command):
        reply = self.r.command(command).strip()
        self.record({"command": command, "reply": reply})
        return reply

    def sample(self, step):
        raw = self.r.command("foldprobe").strip()
        if step == "startup":
            # RCON can answer before the mod's commands or first frame are available.
            for _ in range(30):
                if raw.startswith('{"tick"'):
                    break
                time.sleep(1)
                raw = self.r.command("foldprobe").strip()
        require(raw.startswith('{"tick"'), f"missing probe response at {step}: {raw[:120]}")
        status = json.loads(raw)
        self.record({"step": step, **status})
        if "native" in status:
            require(status["matched"] and status["interiorFlags"] == 0, f"{step} bad native state {status}")
            require(status["charges"] + status["native"] <= status["limit"], f"{step} over quota {status}")
        require([a - b for a, b in zip(status["adds"], status["removes"])]
                == [int(r >= 0) for r in status["radii"]], f"{step} unmatched tickets {status}")
        for key in SITES:
            present, ticking, left, moved = status[key]
            if left >= 0 or moved >= 0:
                require(min(left, moved) >= 0 and left + moved == STOCK, f"{step} {key} contents {status}")
        return status

    def wait(self, step, condition, timeout=120):
        deadline = time.monotonic() + timeout
        while True:
            status = self.sample(step)
            if condition(status):
                return status
            require(time.monotonic() < deadline, f"{step} timed out {status}")
            time.sleep(.5)

    def mode(self, name):
        require(self.cmd(f"foldprobe {name}") == "mode " + name, "fixture is unavailable")
        return self.wait(name, lambda x: x["mode"] == name)

    def claim(self, chunk, verb):
        return self.cmd(f"execute as {PLAYER} in minecraft:overworld positioned {16 * chunk + 8} -60 392 "
                        f"run ftbchunks {verb} 0")

    def move(self, chunk):
        return self.cmd(f"tp {PLAYER} {16 * chunk + 8.5} -60 389.5 0 10")

    def join(self):
        require(self.cmd("list").startswith("There are 0 ") and not self.s.status()["in_world"],
                "start disconnected")
        self.s.join_server("127.0.0.1:" + self.props["server-port"])
        self.s.act("joined", "settle", 30)
        require(self.cmd("list").endswith(": " + PLAYER), "unexpected player")

    def pair(self, chunk):
        # One full hopper over an empty chest in each test chunk and its east neighbor.
        self.move(chunk)
        label = "A" if chunk == A else "B"
        self.wait("arrive-" + label, lambda x: x[label][1] and x["east" + label][1])
        items = ",".join('{Slot:%db,id:"minecraft:cobblestone",count:64}' % j for j in range(5))
        for pos in (chunk, chunk + 1):
            x = pos * 16 + 8
            require("Changed the block" in self.cmd(f"setblock {x} -60 392 chest keep"), "not a fresh pad")
            require("Changed the block" in self.cmd(
                f"setblock {x} -59 392 hopper[facing=down]{{Items:[{items}]}} keep"), "hopper refused")
        self.wait("working-" + label, lambda x: x[label][3] > 0 and x["east" + label][3] > 0)
        self.s.frame("installed-" + label, 95)

    def dormant(self, step, sites=("A", "B")):
        return self.wait(step, lambda v: all(v[k][:2] == [0, 0] for k in sites), timeout=240)

    def interval(self, step, working, quiet=(), ticks=40):
        """Observe natural rates. Do not equate residency or even a planner decision with hopper work."""
        start = self.sample(step + "-start")
        for k in (*working, *quiet):
            require(start[k][2] > 0 and start[k][3] >= 0, f"{step} no measurable stock in {k}: {start}")
        end = self.wait(step + "-end", lambda x: x["tick"] - start["tick"] >= ticks)
        elapsed = end["tick"] - start["tick"]
        require(end["adds"] == start["adds"] and end["removes"] == start["removes"],
                f"{step} churned tickets")
        for k in working:
            delta = end[k][3] - start[k][3]
            require(elapsed // 8 <= delta <= (elapsed + 7) // 8, f"{step} {k} moved {delta} in {elapsed}")
        for k in quiet:
            require(start[k] == end[k], f"{step} {k} leaked work")
        return start, end

    def claims(self):
        self.move(ROOT)
        for chunk in (ROOT, SPARE, A, B):
            self.claim(chunk, "claim")
        status = self.wait("claimed", lambda v: v.get("claims") == 4)
        require(status["native"] == 0 and status["owner"] and status["limit"] == 3, "wrong allowance or owner")
        for target in (A, B):
            reply = self.claim(target, "load")
            require("Forceloaded chunks: 0" in reply, "direct interior load succeeded")
            last = self.sample("denied-interior")
            current = self.wait("verified-denial", lambda v: v["tick"] > last["tick"])
            require(current["native"] == 0 and current["interiorFlags"] == 0, "direct reservation appeared")
        self.claim(ROOT, "load")
        self.wait("root-ticking", lambda v: v["native"] == 1 and v["ticket"] and v["rootTick"])
        self.move(-12)
        self.wait("away", lambda v: v["online"] and v["ticket"] and v["rootTick"])

    def begin(self):
        self.r.wait_ready(timeout=900)
        require(not (self.ev / "online-only.json").exists(), "use a fresh evidence directory")
        require(not any((SERVER / "world/playerdata").glob("*.dat")), "start with a new world")
        require(self.sample("startup")["mode"] == "idle", "unexpected probe")
        self.join()
        for cmd in ("difficulty peaceful", "gamerule doMobSpawning false", "gamerule doDaylightCycle false",
                    "time set 6000", "weather clear", f"gamemode survival {PLAYER}"):
            self.cmd(cmd)
        self.claims()

    def install(self):
        self.pair(A)
        self.pair(B)
        self.move(-12)
        self.dormant("before-inheritance")

    def inherited(self):
        self.mode("run")
        x = self.wait("working-both", lambda v: v["producing"] == [True, True] and v["B"][3] >= 0)
        require(x["radii"] == [1, 1] and x["visits"] == 0 and x["native"] == 1
                and x["charges"] == 2 and "NOT_CHILD" in x["stops"], f"sponsorship {x}")
        return x

    def withdraw(self, visit=False):
        self.claim(ROOT, "unload")
        self.wait("withdraw", lambda v: v["native"] == 0 and not v["ticket"] and v["charges"] == 0
                  and v["radii"] == [-1, 1 if visit else -1] and v["producing"] == [False, visit])
        return self.dormant("withdrawn", ("A",) if visit else ("A", "B"))

    def restore(self):
        self.claim(ROOT, "load")
        return self.inherited()

    def veto_extra(self):
        reply = self.claim(SPARE, "load")
        require("Forceloaded chunks: 0" in reply, "additional native reservation succeeded")
        status = self.wait("full", lambda v: v["charges"] == 2)
        require(status["native"] == 1 and status["limit"] == 3, "quota bypassed")

    def arm(self):
        require(self.cmd("foldprobe arm") == "armed", "release trace not ready")
        self.wait("armed", lambda x: x.get("pickup") == "none")

    def trace(self, name, carried):
        report = json.loads(self.cmd("foldprobe trace"))
        path = self.ev / f"{name}-trace.json"
        path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        sites = report["sites"]
        for site, last in sites.items():
            source = sites[site[-1]]
            require(source["removed"] == source["lastHeld"] + 1 and source["lastWork"] >= 0,
                    f"{name} incomplete source trace {source}")
            require(not last["reloaded"] and not last["accountingGap"] and last["in"] + last["out"] == STOCK,
                    f"{name} missing inventory or reloaded {last}")
            require(min(last["unload"], last["vanished"], last["stoppedTicking"]) >= source["removed"],
                    f"{name} missing release {last}")
            if carried:
                require(report["requested"] == source["removed"]
                        and max(last["unload"], last["vanished"], last["lastWork"]) < report["carried"]
                        and 0 < report["carried"] - report["requested"] < 200, f"premature carry {report}")
        if not carried:
            require(report["pickup"] == "occupied" and report["carried"] == -1
                    and 0 <= report["requested"] < sites["B"]["removed"], "unexpected pickup")
            if name == "occupied":
                require(report["requested"] < sites["A"]["removed"], "exterior was released before request")
            else:
                require(sites["A"]["removed"] <= report["requested"], "expected only the child to be held")
        return sites

    def pickup(self):
        require(self.cmd("foldprobe pickup") == "requested", "request failed")
        result = self.wait("carry", lambda v: v.get("pickup") not in ("none", "waiting"))
        require(result["mode"] == "transit" and result["pickup"] == "carried", f"pickup refused {result}")
        end = self.wait("held", lambda v: v["tick"] >= result["tick"] + 80)
        require(end["settled"] and end["radii"] == [-1, -1] and "BINDING" in end["stops"],
                f"transit resumed production {end}")
        sites = self.trace("pickup", True)
        self.mode("idle")
        self.mode("resident")
        cold = self.wait("after-carry", lambda v: all(v[k][2] >= 0 for k in ("A", "B")))
        for key in ("A", "B"):
            require(cold[key][2:] == [sites[key]["in"], sites[key]["out"]], "transit inventory changed")
        self.mode("idle")
        self.dormant("after-carry-cold", SITES)

    def one_root(self):
        self.inherited()
        self.veto_extra()
        self.interval("inherited", ("A", "B"), ("eastA", "eastB"))
        self.withdraw()
        self.restore()
        self.arm()
        self.interval("resumed", ("A", "B"), ("eastA", "eastB"))
        self.pickup()

    def pressure(self):
        require(self.sample("pre-pressure")["radii"] == [-1, -1], "release prior tickets")
        self.claim(SPARE, "load")
        self.wait("second-native", lambda v: v["native"] == 2)
        self.mode("run")
        status = self.wait("cap", lambda v: v["charges"] == 1 and v["producing"] == [True, False]
                           and v["A"][3] >= 0 and "QUOTA" in v["stops"])
        require(status["radii"] == [1, -1] and status["B"][0] == 0, "charged excess work")
        self.interval("pressure", ("A",), ("eastA",))
        self.claim(SPARE, "unload")
        self.inherited()
        self.mode("revoked")
        self.dormant("revoked-withdrawn")

    def second_source(self):
        self.inherited()
        self.move(B)
        self.wait("arrived", lambda x: x["eastB"][1] == 1 and x["charges"] == 2 and x["visits"] == 0)
        self.s.frame("visited-B", 95)
        self.arm()
        start, _ = self.interval("two-sources", ("A", "B", "eastB"), ("eastA",))
        self.withdraw(visit=True)
        status = self.wait("child-only", lambda v: v["visits"] == 1 and "NOT_CHILD" in v["stops"])
        require(status["A"][0] == 0 and status["B"][1] == 1, "visit kept an ancestor")
        require(self.cmd("foldprobe pickup") == "requested", "missing pickup request")
        blocked = self.wait("visitor", lambda v: v.get("pickup") == "occupied")
        require(blocked["visits"] == 1 and blocked["radii"] == [-1, 1]
                and all(blocked[field][1] == start[field][1] for field in ("adds", "removes")),
                f"visitor lost the child ticket {blocked}")
        self.interval("visit", ("B", "eastB"))
        self.move(-12)
        self.wait("left", lambda v: v["visits"] == 0 and v["radii"] == [-1, -1])
        self.dormant("no-source")
        self.wait("unloads", lambda v: v["settled"])
        self.trace("departure", False)
        self.residual("departure")
        self.mode("idle")
        self.restore()
        self.interval("restored", ("A", "B"), ("eastA", "eastB"))

    def logout(self):
        self.s.disconnect()
        self.wait("offline", lambda x: not x["online"])
        require(self.cmd("list").startswith("There are 0 "), "player still present")

    def online_only(self):
        status = self.inherited()
        require(status["online"] and not status["offline"], "expected online-only policy")
        self.logout()
        state = self.wait("suspended", lambda x: x["flag"] and not x["ticket"]
                          and x["charges"] == 0 and x["radii"] == [-1, -1])
        require(state["native"] == 1, "offline reservation was forgotten")
        self.dormant("offline-dormant")
        self.join()
        self.inherited()
        self.interval("rejoined", ("A", "B"), ("eastA", "eastB"))
        self.logout()
        self.dormant("offline-again")

    def residual(self, name):
        report = json.loads(self.cmd("foldprobe residual"))
        require(report["overflow"] == 0, "incomplete release trace")
        for change in report["transfers"]:
            require(change["after"] - change["before"] == 1 and change["mode"] not in ("resident", "transit"),
                    f"unexpected change {change}")
        (self.ev / f"{name}-residual.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(name, "post-release movements observed", len(report["transfers"]))
        return report["transfers"]

    def stop(self, name):
        require(self.cmd("list").startswith("There are 0 "), "disconnect before stopping")
        tail = self.sample("pre-stop")
        require(tail["radii"] == [-1, -1] and tail["adds"] == tail["removes"], "outstanding ticket")
        self.residual(name)
        require("Saved the game" in self.cmd("save-all flush"), "save failed")
        self.r.stop()
        self.read_saved(name)

    def read_saved(self, name):
        world = SERVER / "world"
        receipt = {"name": name, "tick": world_files.read(world / "level.dat")["Data"]["Time"]}
        for key, cx in SITES.items():
            chunk = world_files.chunk(world / "region", cx, 24)
            blocks = {(b["x"], b["y"], b["z"]): b for b in chunk["block_entities"]}
            counts = []
            for y, kind in ((-59, "hopper"), (-60, "chest")):
                block = blocks[(cx * 16 + 8, y, 392)]
                require(block["id"] == "minecraft:" + kind, f"{key} wrong block")
                items = block.get("Items", [])
                require(all(i["id"] == "minecraft:cobblestone" and 0 < i["count"] <= 64 for i in items),
                        f"{key} unexpected stock")
                counts.append(sum(i["count"] for i in items))
            entities = world_files.chunk(world / "entities", cx, 24)
            require(not any(e["id"] == "minecraft:item" for e in (entities or {}).get("Entities", [])),
                    f"{key} item drop")
            require(sum(counts) == STOCK, f"{key} accounting failed {counts}")
            receipt[key] = counts
        (self.ev / f"{name}.json").write_text(json.dumps(receipt, indent=2) + "\n", encoding="utf-8")
        return receipt

    def offline_allowed(self):
        original = json.loads((self.ev / "online-only.json").read_text(encoding="utf-8"))
        self.join()
        self.wait("verified-owner", lambda v: v.get("owner") and v["online"] and v["offline"] and v["flag"])
        self.mode("resident")
        before = self.wait("cold-read", lambda v: all(v[k][2] >= 0 for k in ("A", "B")))
        for site in ("A", "B"):
            require(before[site][2:] == original[site], f"cold {site} inventory changed")
        self.mode("idle")
        self.dormant("cold-release")
        self.inherited()
        start, _ = self.interval("after-restart", ("A", "B"), ("eastA", "eastB"))
        for site in ("eastA", "eastB"):
            require(start[site][2:] == original[site], f"cold {site} inventory changed")
        self.logout()
        state = self.wait("eligible-offline", lambda v: not v["online"] and v["offline"] and v["ticket"]
                          and v["native"] == 1 and v["charges"] == 2 and all(v["producing"]))
        require(state["visits"] == 0, "phantom visitor")
        self.interval("unattended", ("A", "B"), ("eastA", "eastB"), ticks=80)
        self.mode("revoked")
        self.dormant("revoked-offline")
        self.mode("idle")
        self.stop("always")

    def resident(self):
        self.mode("resident")
        self.wait("residency", lambda v: all(v[k][2] >= 0 for k in ("A", "B")))
        self.interval("resident-only", (), ("A", "B"))
        self.mode("idle")
        self.dormant("post-resident")

    def occupied(self):
        # Isolate occupancy. Keep the exterior fully eligible, both requests paid and both sites working.
        saved = json.loads((self.ev / "always.json").read_text(encoding="utf-8"))
        self.join()
        self.mode("resident")
        cold = self.wait("prior-stock", lambda v: all(v[k][2] >= 0 for k in ("A", "B")))
        for site in ("A", "B"):
            require(cold[site][2:] == saved[site] and cold[site][2] >= 48, "check prior split or supply")
        self.mode("idle")
        self.dormant("prior-release")
        self.inherited()
        self.move(B)
        self.wait("entered", lambda v: v["eastB"][1] and v["charges"] == 2)
        self.s.act("child", "settle", 12)
        player = self.s.state()["player"]
        require(player["name"] == PLAYER and int(player["x"] // 16) == B and int(player["z"] // 16) == 24,
                "player did not reach the child")
        self.arm()
        start, _ = self.interval("before-occupied", ("A", "B", "eastB"), ("eastA",))
        require(self.cmd("foldprobe pickup") == "requested", "request failed")
        blocked = self.wait("refused", lambda v: v.get("pickup") != "none")
        require(blocked.get("pickup") == "occupied" and blocked["mode"] == "run"
                and blocked["owner"] and blocked["ticket"] and blocked["rootTick"] and blocked["online"]
                and blocked["native"] == 1 and blocked["charges"] == 2 and all(blocked["producing"]),
                f"expected occupancy alone to block pickup {blocked}")
        self.interval("while-occupied", ("A", "B", "eastB"), ("eastA",))
        self.move(-12)
        self.wait("left-sponsored", lambda v: v["eastB"][1] == 0)
        _, after = self.interval("after-occupied", ("A", "B"), ("eastA", "eastB"))
        require(after["pickup"] == "occupied" and all(start[k] == after[k] for k in ("adds", "removes")),
                "exit caused pickup or churned sponsorship")
        self.withdraw()
        self.wait("all-unloaded", lambda v: v["settled"])
        sites = self.trace("occupied", False)
        self.mode("idle")
        self.logout()
        self.stop("occupied")
        final = json.loads((self.ev / "occupied.json").read_text(encoding="utf-8"))
        for key, site in sites.items():
            require(final[key] == [site["in"], site["out"]], f"{key} changed after unload")

    def before_login(self, phase):
        prior = "always" if phase == "occupied" else "online-only"
        require((self.ev / f"{prior}.json").exists() and not (self.ev / f"{phase}.json").exists(),
                "restart the preceding phase with the same evidence directory")
        self.r.wait_ready(timeout=900)
        require(self.sample("startup")["mode"] == "idle" and self.cmd("list").startswith("There are 0 "),
                "restart with no players")
        self.mode("run")
        status = self.wait("before-authentication", lambda v: "native" in v and v["native"] == 1)
        require(not status["owner"] and status["charges"] == 0 and status["radii"] == [-1, -1],
                "unverified restart was allowed to work")
        self.mode("idle")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("phase", choices=("online-only", "always", "occupied"))
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    probe = Probe(args.evidence)
    if args.phase == "online-only":
        probe.begin()
        probe.install()
        probe.resident()
        probe.one_root()
        probe.mode("idle")
        probe.pressure()
        probe.second_source()
        probe.mode("idle")
        probe.online_only()
        probe.mode("idle")
        probe.stop("online-only")
    else:
        probe.before_login(args.phase)
        if args.phase == "always":
            probe.offline_allowed()
        else:
            probe.occupied()
