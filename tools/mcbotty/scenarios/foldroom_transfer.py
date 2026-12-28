"""#396 · Can an old offer survive a personal → party → personal claim transfer?

Run on one fresh, isolated transfer396 flat pair with fixtures/foldtransfer.
Wait for the server launcher to exit before running verify with the same evidence path.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
from industrial_line import require  # noqa: E402
from rcon import Rcon, properties  # noqa: E402
import ui  # noqa: E402
import world_files  # noqa: E402

SERVER, CLIENT = (Path("runs/qa-" + side + "-transfer396") for side in ("server", "client"))
PLAYER = "GateKeeper"
WORLD = SERVER / "world"
RIG = ((-58, "barrel"), (-59, "hopper"), (-60, "barrel"))


def fixture():
    require(all(p.resolve() == p.absolute() and (p / ".mcbotty-disposable").is_file()
                for p in (SERVER, CLIENT)), "disposable pair required")
    props = properties(SERVER)
    require((SERVER / ".transferprobe").read_text().strip() == "transfer396"
            and props["server-ip"] == "127.0.0.1" and props["level-name"] == "world"
            and props["level-seed"] == "396" and props["level-type"].replace("\\", "") == "minecraft:flat"
            and WORLD.resolve() == WORLD.absolute(), "require isolated transfer396")
    return "127.0.0.1:" + props["server-port"]


def verify_changes(edges):
    require(len(edges) == 4, "expected a callback and a post-tick at each team change")
    for start, old, new in ((0, "personal", "party"), (2, "party", "personal")):
        event, post = edges[start:start + 2]
        require(event["when"] == "change" and event["claim"] == old and not event["claimChanged"]
                and event["accepted"] == -1 and not event["preview"], "missed the split decision")
        require(post["when"] == "first-post" and post["tick"] == event["tick"] + 1
                and post["claim"] == new and post["claimChanged"] and post["member"]
                and post["accepted"] == 0 and not post["preview"], "first post-tick mismatch")
        for row in (event, post):
            live = row is event and new == "party"
            require(row["team"] == row["changeTo"] == new and row["effectiveChanged"]
                    and row["sameClaim"] and row["sameFlag"] and row["oldOwner"] and row["oldMember"]
                    and row["tickets"] == {"ticket": int(live), "foreign": 0, "plain": 0}
                    and row["ticking"] == live, "authority or ticket sequence changed")


class Trial:
    max_players = 1

    def __init__(self, evidence):
        self.address = fixture()
        self.ev = evidence
        evidence.mkdir(parents=True, exist_ok=False)
        self.r = Rcon.for_server(SERVER, timeout=120)
        self.s = ui.Session(CLIENT, evidence, PLAYER)

    def sample(self, step, action="now"):
        raw = self.r.command("transferprobe " + action).strip()
        require(raw.startswith("{"), f"missing probe response at {step}")
        v = json.loads(raw)
        with (self.ev / "events.jsonl").open("a") as log:
            print(json.dumps(dict(step=step, **v)), file=log)
        require(v["phase"] != "failed", f"probe failed at {step}")
        require(v["players"] <= self.max_players and not v["op"] and not v["foreign"] and not v["plain"]
                and v["ticket"] in (0, 1), f"unexpected actor or ticket at {step}")
        for x in ("24", "56"):
            counts = [v[x][k] for k in ("top", "hopper", "out")]
            require(counts == [-1, -1, -1] or min(counts) >= 0 and sum(counts) == 1024,
                    f"invalid rig at {step} x{x} {counts}")
        return v

    def wait(self, step, condition, timeout=180):
        deadline = time.monotonic() + timeout
        while True:
            v = self.sample(step)
            if condition(v):
                return v
            require(time.monotonic() < deadline, f"timeout at {step}")
            time.sleep(.5)

    def join(self):
        status = self.s.status()
        require(not status["in_world"] and status["input_isolation"]["enabled"], "start disconnected and isolated")
        self.s.join_server(self.address)
        self.s.wait_for("clock", lambda v: v["in_world"] and self.s.bridge.game_time() is not None, timeout=180)
        self.s.act("arrival", "settle", 40)
        require(self.s.state()["player"]["gamemode"] == "survival"
                and self.r.command("list").strip().endswith(": " + PLAYER), "one Survival player required")
        return self.sample("joined")

    def move(self, x):
        reply = self.r.command(f"tp {PLAYER} {x*16 + 8.5} -60 389.5 0 12")
        require("Teleported" in reply, "move failed")
        self.s.act("move", "settle", 35)
        self.wait(f"at-{x}", lambda v: v["chunk"] == x and v[str(x)]["ticking"])

    def place(self, x, y, block):
        reply = self.r.command(f"setblock {x} {y} 392 {block} keep")
        require("Changed the block" in reply, f"occupied at {x} {y}")

    def rig(self, x):
        self.move(x)
        a = x * 16 + 8
        stock = ",".join('{Slot:%db,id:"minecraft:cobblestone",count:64}' % i for i in range(16))
        self.place(a, -60, "barrel")
        self.place(a, -59, "hopper[facing=down]")
        self.place(a, -58, "barrel{Items:[" + stock + "]}")
        self.wait(f"working-{x}", lambda v: v[str(x)]["out"] > 0)

    def player_command(self, step, command):
        self.s.act(step, "command", command)
        self.s.frame(step, 18)
        return self.sample(step)

    def station(self, v, phase):
        team = "party" if phase == "party" else "personal"
        require(v["phase"] == phase and v["players"] == 1 and v["chunk"] == 56 and v["56"]["ticking"]
                and v["member"] and v["matched"] and v["mayEdit"] and v["mayInteract"]
                and not v["offline"] and v["team"] == v["claim"] == team
                and v["claims"] == v["flags"] == 1 and v["max"] == 25, f"unexpected authority in {phase}")
        require(v["stock"] == ([12, 4] if phase == "done" else [16, 0]), f"unexpected transfer in {phase}")

    def observe(self, phase):
        start = self.sample(phase + "-start")
        self.station(start, phase)

        def elapsed(v):
            self.station(v, phase)
            return v["tick"] >= start["tick"] + 80

        end = self.wait(phase + "-end", elapsed)
        ticks = end["tick"] - start["tick"]
        # A missing remote ticket after transfer is an observation, not a reason to revisit the rig.
        expected = ("24", "56") if phase in ("armed", "held") else ("56",)
        for x in expected:
            delta = end[x]["out"] - start[x]["out"]
            require(ticks // 8 <= delta <= (ticks + 7) // 8, f"hopper cadence at {x} in {phase}")
        return end

    def run(self):
        self.r.wait_ready(timeout=900)
        require(not json.loads((SERVER / "ops.json").read_text())
                and not any((WORLD / "playerdata").glob("*.dat")), "require fresh non-op world")
        initial = self.sample("fresh")
        require(initial["phase"] == "idle" and not initial["players"]
                and initial["claims"] == initial["flags"] == 0, "occupied fixture")
        for command in ("difficulty peaceful", "gamerule doMobSpawning false", "time set 6000",
                        "gamerule doDaylightCycle false", "weather clear"):
            self.r.command(command)
        self.join()
        self.rig(24)
        v = self.player_command("claim", "ftbchunks claim 0")
        require(v["claim"] == "personal" and v["claims"] == 1 and not v["flags"], "claim failed")
        v = self.player_command("load", "ftbchunks load 0")
        require(v["flags"] == v["ticket"] == 1, "missing native ticket")
        self.rig(56)
        self.place(902, -59, 'barrel{Items:[{Slot:0b,id:"minecraft:copper_ingot",count:16}]}')
        self.place(903, -59, "barrel")
        self.wait("station", lambda v: v["stock"] == [16, 0] and v["ticket"] == 1 and v["24"]["ticking"])
        self.station(self.sample("arm", "arm"), "armed")
        self.s.frame("armed", 3)
        self.observe("armed")

        self.player_command("create", "ftbteams party create CopperGate")
        self.wait("joined-party", lambda v: v["phase"] == "party" and v["claim"] == "party")
        self.observe("party")
        self.player_command("leave", "ftbteams party leave")
        self.wait("left-party", lambda v: v["phase"] == "returned" and v["claim"] == "personal")
        back = self.observe("returned")
        verify_changes(back["edges"])
        if not back["ticket"] or not back["ready"]:
            self.s.disconnect()
            self.wait("logout", lambda v: not v["players"])
            require(self.join()["chunk"] == 56, "return visited the remote site")
            self.s.frame("rejoined", 3)
        v = self.wait("ready", lambda v: v["ready"] and v["ticket"] == 1 and v["24"]["ticking"])
        self.station(v, "returned")
        self.station(self.sample("hold", "hold"), "held")
        self.s.frame("held", 3)
        self.observe("held")
        self.station(self.sample("finish", "finish"), "done")
        self.s.frame("done", 3)

        self.move(24)
        v = self.player_command("unload", "ftbchunks unload 0")
        require(v["claims"] == 1 and not v["flags"] and not v["ticket"], "failed to release ticket")
        v = self.player_command("unclaim", "ftbchunks unclaim 0")
        require(not v["claims"] and not v["flags"], "claim remains")
        self.s.disconnect()
        v = self.wait("departed", lambda v: not v["players"])
        require(v["phase"] == "done" and v["claims"] == v["flags"] == v["ticket"] == 0, "incomplete release")
        self.r.stop()


def stopped(evidence, check):
    last = json.loads((evidence / "events.jsonl").read_text().splitlines()[-1])
    require(last["step"] == "departed" and last["phase"] == "done" and not last["players"]
            and last["claims"] == last["flags"] == last["ticket"] == 0, "incomplete run")
    check(last["edges"])
    teams = list((WORLD / "ftbchunks").glob("*.snbt"))
    require(teams and all("chunks: { }" in [s.strip() for s in p.read_text().splitlines()] for p in teams),
            "expected empty saved claims")
    receipt = {"tick": world_files.read(WORLD / "level.dat")["Data"]["Time"]}
    require(receipt["tick"] >= last["tick"], "save precedes logout")
    for x in (24, 56):
        chunk = world_files.chunk(WORLD / "region", x, 24)
        require(chunk is not None and (chunk["xPos"], chunk["zPos"]) == (x, 24), f"wrong saved chunk at {x}")
        blocks = {(b["x"], b["y"], b["z"]): b for b in chunk["block_entities"]}
        require(len(blocks) == len(chunk["block_entities"]), f"duplicate block entity at {x}")
        counts = []
        for y, kind in RIG:
            block = blocks[x * 16 + 8, y, 392]
            items = block["Items"]
            slots = {i["Slot"] for i in items}
            require(len(slots) == len(items) and slots.issubset(range(5 if kind == "hopper" else 27)),
                    f"invalid {kind} slots at {x}")
            require(block["id"] == "minecraft:" + kind and all(i["id"] == "minecraft:cobblestone"
                    and 0 < i["count"] <= 64 for i in items), f"wrong rig at {x}")
            counts.append(sum(i["count"] for i in items))
        require(sum(counts) == 1024 and counts[2] > 0, f"missing stock at {x}")
        receipt[str(x)] = counts
        entities = world_files.chunk(WORLD / "entities", x, 24)
        if entities is not None:
            require(tuple(entities["Position"]) == (x, 24) and isinstance(entities["Entities"], list),
                    f"wrong entity record at {x}")
            require(not any(e["id"] == "minecraft:item" for e in entities["Entities"]), f"loose stack at {x}")
        if x == 56:
            for pos, n in ((902, 12), (903, 4)):
                barrel = blocks[pos, -59, 392]
                require(barrel["id"] == "minecraft:barrel" and barrel["Items"] == [
                    {"Slot": 0, "id": "minecraft:copper_ingot", "count": n}], f"wrong copper stock at {pos}")
            receipt["stock"] = [12, 4]
    path = evidence / "stopped.json"
    if path.exists():
        require(json.loads(path.read_text()) == receipt, "stopped receipt changed")
    else:
        path.write_text(json.dumps(receipt, indent=2) + "\n")
    print(json.dumps(receipt))


def verify(evidence, check=verify_changes):
    fixture()
    # RCON can close before the server finishes its last write. On Linux, also
    # refuse the read if Minecraft still holds its exclusive world lock.
    with (WORLD / "session.lock").open("rb") as lock:
        if sys.platform == "linux":
            import fcntl
            fcntl.lockf(lock, fcntl.LOCK_SH | fcntl.LOCK_NB)
        stopped(evidence, check)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("run", "verify"))
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    if args.mode == "run":
        Trial(args.evidence).run()
    else:
        verify(args.evidence)
