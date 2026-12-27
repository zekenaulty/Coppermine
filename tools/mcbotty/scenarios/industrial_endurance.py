"""Dedicated McBotty factory exercise for #484 and #239. See the runbook before staging.

Use a new, local, marked, flat QA server with seed 484239. The two named disposable
clients are cleared during setup. Keep the server directory and report across restart.
Never re-run a partial charge. Failed assertions preserve the fixture for inspection.
"""
import argparse
from contextlib import contextmanager
import json
from pathlib import Path
import re
import sys
from threading import Barrier
import time

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import coppermine_client
import rcon
import recovery_save
import world_files
import ui
from belt_reach import slot_at, use
from belt_two_players import tap
from project_find_memory import close
from refinery_two_players import Refinery
import industrial_line as line
from industrial_line import RAW, IRON, LANES, require
import industrial_wheels as wheels
import industrial_portable as portable

HOME = ("100.5 100 98.5 0 29.2", "100.5 100 101.6 180 34")
SHAFT_POS = "100 100 105"


class Factory(Refinery):
    def __init__(self, args):
        for path in (args.alpha, args.bravo, args.server):
            require(path.name.startswith("qa-") and (path / coppermine_client.MARKER).is_file(),
                    "use marked disposable McBotty directories")
        props = rcon.properties(args.server)
        require(props.get("server-ip") == "127.0.0.1" and props.get("level-seed") == "484239"
                and props.get("level-type", "").endswith(":flat"), "need loopback flat QA seed 484239")
        super().__init__(args)
        self.rtt = 0
        self.world = args.server / "world"
        self.log = self.out / "factory.jsonl"
        self.last_wheel = None
        self.names = [s.name for s in self.players]
        require(len(set(self.names)) == 2 and all(re.fullmatch(r"\w{1,16}", n) for n in self.names),
                "need two different QA profiles")

    def cmd(self, *lines):
        return super().cmd(*lines).strip()

    def note(self, label, data):
        row = dict(phase=label, **data)
        with self.log.open("a", encoding="utf-8") as file:
            print(json.dumps(row, separators=(",", ":")), file=file)
        print(label, row.get("tick", ""), row.get("delivered", ""), flush=True)

    def tick(self):
        return wheels._tick(self.cmd)

    def wait(self, ticks):
        end = time.monotonic() + ticks / 5 + 20
        target = self.tick() + ticks
        while self.tick() < target:
            require(time.monotonic() < end, "server tick timeout")
            time.sleep(.25)

    @contextmanager
    def frozen(self):
        require("The game is running" in self.cmd("tick query"), "unexpected tick state")
        require("frozen" in self.cmd("tick freeze"), "cannot pause server")
        try:
            yield
        finally:
            require("The game is running" in self.cmd("tick unfreeze"), "cannot resume server")

    def online(self, names):
        roster = self.cmd("list").split("online:")[-1].strip()
        require(set(roster.split(", ") if roster else []) == set(names), f"unexpected players: {roster}")

    def player(self, name):
        inv = self.cmd(f"data get entity {name} Inventory")
        require("following entity data" in inv, f"missing {name}")
        bag = line.stocks(inv)
        cursor = {}
        for item in line.TYPES:
            reply = self.cmd(f"clear {name} {item} 0")
            count = re.search(r"Found (\d+)", reply)
            require(count or "No items were found" in reply, reply)
            diff = (int(count[1]) if count else 0) - bag[item]
            require(diff >= 0, f"inconsistent held count for {name}")
            if diff:
                cursor[item] = diff
        return dict(bag=bag, cursor=cursor)

    def ledger(self, phase, expected, people=(), wheel=None):
        self.online(people)
        tick = self.tick()
        row = line.scan(self.cmd)
        players = {name: self.player(name) for name in people}
        units = row["units"] + sum(line.units(part) for p in players.values() for part in p.values())
        if wheel:
            bank = line.read(self.cmd, "99 102 100")
            energy = re.search(r"StoredEnergy: (\d+)", bank)
            row["bank"] = int(energy[1]) if energy else 0
            row["wheel"] = wheels.snap(self.cmd, wheel)
        row.update(tick=tick, players=players, accounted=units, expected=expected,
                   delivered=sum(s[IRON] for s in row["sinks"]))
        self.note(phase, row)
        require(tick == self.tick() and units == expected, f"{phase}: expected {expected}, got {units}")
        if wheel:
            if self.last_wheel:
                wheels.check_progress(self.last_wheel, row["wheel"])
            self.last_wheel = row["wheel"]
        return row

    def sample(self, *args):
        self.note(args[0] + "_timing", dict(tick=self.tick(), query=self.cmd("tick query")))
        with self.frozen():
            return self.ledger(*args)

    def bench(self, label, ticks):
        start = self.tick()
        wall = time.monotonic()
        self.wait(ticks)
        end = self.tick()
        elapsed = time.monotonic() - wall
        self.note(label, dict(tick=start, end=end, seconds=round(elapsed, 3),
                              tps=round((end - start) / elapsed, 2), query=self.cmd("tick query")))

    def build(self):
        self.online([])
        require(not self.log.exists(), "use a new evidence directory")
        self.cmd("gamerule sendCommandFeedback false", "gamerule doMobSpawning false", "difficulty peaceful",
                 "gamerule doFireTick false", "gamerule doDaylightCycle false", "time set noon",
                 "gamerule doWeatherCycle false", "weather clear")
        require("Marked chunk" in self.cmd("forceload add 100 100"), "need a fresh QA chunk")
        self.wait(80)
        require("filled 512" in self.cmd("fill 96 98 96 111 99 111 stone keep"), "platform occupied")
        line.setup(self.cmd, self.wait)
        self.note("installation", wheels.setup(self.cmd, self.wait))
        self.bench("idle", 200)
        self.sample("empty", 0)

    def baseline(self, previous):
        with self.frozen():
            line.feed(self.cmd, 100, 32)
            self.ledger("single_start", previous+64)
        self.bench("single", 360)
        self.wait(200)
        row = self.sample("single_end", previous+64)
        require(row["delivered"] == previous+64, "single lane stalled")


    def faults(self, previous):
        total = previous + 640
        with self.frozen():
            line.blockers(self.cmd, True)
            for z in LANES:
                line.feed(self.cmd, z, 160)
            self.ledger("blocked_start", total)
        self.wait(126)
        on = self.sample("shaft_on", total)
        line.put(self.cmd, SHAFT_POS, "air", line.SHAFT)
        self.wait(40)
        a = self.sample("cut", total)
        self.bench("cut_window", 120)
        b = self.sample("cut_end", total)
        line.put(self.cmd, SHAFT_POS, line.SHAFT)
        self.wait(120)
        after = self.sample("shaft_restored", total)
        check_cut(on, a, b, after)
        # The top of the refinery is closed to FE. Branch up from the west intake.
        line.put(self.cmd, "99 102 100", "coppermine:industrial_battery")
        line.put(self.cmd, "99 101 100", "coppermine:copperline_conduit")
        with self.frozen():
            wheel = wheels.start(self.cmd, 384)
            self.note("sand", wheel)
        self.wait(1120)
        self.sample("blocked_running", total, (), wheel)
        self.wait(540)
        self.release(total, (), wheel)
        return wheel

    def release(self, total, people, wheel):
        a = self.sample("storage_full", total, people, wheel)
        self.bench("backpressure", 160)
        b = self.sample("storage_hold", total, people, wheel)
        check_full(a, b)
        with self.frozen():
            line.blockers(self.cmd, False)
            self.ledger("released", total, people, wheel)
        self.wait(180)
        c = self.sample("flow", total, people, wheel)
        require(c["delivered"] > b["delivered"] and c["bank"] > b["bank"], "iron or FE stalled")
        self.wait(1700)
        row = self.sample("exhausted", total, people, wheel)
        require(row["delivered"] == total, "iron remained undelivered")
        self.wait(120)
        require(self.sample("empty_hold", total, people, wheel)["delivered"] == total, "stock changed")


    def join_pair(self):
        for s in self.players:
            s.join_server(self.address, timeout=860)
            require(s.state()["player"]["name"] == s.name, f"{s.name}: wrong launch profile")
        self.online(self.names)

    def arrival(self, fresh=False):
        self.join_pair()
        for s, stand in zip(self.players, HOME):
            name = s.name
            inv = self.cmd(f"data get entity {name} Inventory")
            require("following entity data" in inv and not any(item in inv for item in line.TYPES),
                    "fresh inventories only")
            if s is self.bravo or fresh:
                self.cmd(f"clear {name}", f"gamemode survival {name}")
            else:
                require(inv.endswith("[]"), "park the recovered Belt first")
            require("Teleported" in self.cmd(f"tp {name} {stand}"), "cannot reach factory")
            belt = "coppermine:work_belt[minecraft:custom_data={BeltFormat:1,Pages:1}]"
            require("Replaced slot belt" in self.cmd(f"curios replace belt 0 {name} with {belt}"), "starter belt")
        self.wait(120)
        self.cmd("forceload remove 100 100")
        require("not marked" in self.cmd("forceload query 100 100"), "cannot release chunk ticket")
        self.wait(120)
        self.both(lambda s: s.frame("arrival"))

    def equipment(self):
        s = self.alpha
        s.join_server(self.address, timeout=860)
        self.online([s.name])
        require(s.state()["player"]["name"] == s.name, "wrong first profile")
        self.cmd(f"clear {s.name}", f"gamemode survival {s.name}", f"tp {s.name} {HOME[0]}")
        self.wait(80)
        finished = portable.run(self.cmd, s.name, self.note, s)
        self.cmd(f"tp {s.name} 119.5 100 81.5 0 29.2")
        line.put(self.cmd, "119 100 83", "barrel")
        s.act("stow", "key", "key.swapOffhand", "click")
        self.wait(20)
        s.act("empty", "key", "key.hotbar.8", "click")
        self.wait(20)
        use(s)
        s.wait_for("storage", lambda state: (state.get("screen") or {}).get("class", "").endswith("ContainerScreen"))
        screen = s.screen()
        require(len(screen["slots"]) == 63, "expected single barrel")
        slot, = [v for v in screen["slots"] if v["item"].get("id") == portable.BELT and v["menu_index"] >= 27]
        # The vanilla three-row container is 176 x 166 GUI units.
        tap(s, (screen["gui_width"]-176)//2 + slot["x"]+8,
            (screen["gui_height"]-166)//2 + slot["y"]+8, 0, "left.shift")
        self.wait(20)
        s.frame("parked")
        close(s)
        require(self.cmd(f"data get entity {s.name} Inventory").endswith("[]"), "belt still carried")
        tag = line.read(self.cmd, "119 100 83", 'Items[0].components."minecraft:custom_data"')
        stored = portable._sample(tag, True)
        require(stored == finished["belt"], "Belt contents changed during stow")
        self.note("parked", {"tick": self.tick(), "belt": stored})
        self.cmd(f"tp {s.name} {HOME[0]}")


    def charge(self, previous, wheel):
        total = previous + 4 * 576
        self.bench("pair_idle", 300)
        with self.frozen():
            for z in LANES:
                line.feed(self.cmd, z, 576)
            self.ledger("soak_start", total, self.names, wheel)
        self.bench("steady", 1400)
        row = self.sample("soak_flow", total, self.names, wheel)
        require(row["delivered"] > previous and all(x[RAW] for x in row["feeds"]), "no flow")
        require(row["machines"][0]["stock"][RAW] >= 128, "need two stacks at the refinery")
        return total

    def race(self, total, wheel):
        self.both(self.open)
        self.wait(40)
        before = self.sample("race_before", total, self.names, wheel)
        points = []
        for s in self.players:
            cells = [slot["menu_index"] for slot in s.screen()["slots"] if slot.get("active")
                     and 10 <= slot["menu_index"] <= 36 and slot["item"].get("id") == RAW]
            require(cells == [10], f"{s.name} expected first drawer of fines, got {cells}")
            points.append(slot_at(s, cells[0]))
        barrier = Barrier(2, timeout=30)
        start = time.monotonic()

        def click(s, point):
            barrier.wait()
            a = time.monotonic()
            status, reply = s.bridge.call("POST", "/control/mouse", dict(action="click", button=0,
                                                                         x=point[0], y=point[1]))
            b = time.monotonic()
            require(status == 200 and all(reply.get(k) for k in ("handled", "pressed", "released")), s.name)
            return [round(1000*(v-start), 3) for v in (a, b)]

        windows = ui.together(*(lambda s=s, p=p: click(s, p) for s, p in zip(self.players, points)))
        self.note("clicks", dict(windows_ms=dict(zip(self.names, windows)), slot=10))
        self.wait(100)
        self.both(lambda s: s.frame("carrying"))
        after = self.sample("race_after", total, self.names, wheel)
        require(all(v["cursor"] == {RAW: 64} for v in after["players"].values()), "did not take two stacks")
        require(max(w[0] for w in windows) < min(w[1] for w in windows), "click windows did not overlap")
        require(before["feeds"][0][RAW] > after["feeds"][0][RAW] and before["delivered"] < after["delivered"],
                "automation did not move in the contention window")

    def connected(self):
        self.online(self.names)
        for client in self.players:
            require(client.status().get("in_world")
                    and (client.state().get("player") or {}).get("name") == client.name,
                    f"{client.name}: client disconnected during checkpoint")

    def save_ledger(self, phase, row, wheel=None, *, flush=False):
        """Only the interrupted-world comparisons need a synchronous chunk flush."""
        self.connected()
        if flush:
            recovery_save.require_quiet(self.world, self.tick, row["tick"],
                                        lambda sample: self.note(phase + "_guard", sample))
            self.connected()
        require(self.tick() == row["tick"], f"{phase}: tick changed before save")
        command = "save-all flush" if flush else "save-all"
        start = time.monotonic()
        try:
            reply = self.cmd(command)
        except OSError as error:
            self.note(phase + "_failed", dict(command=command, seconds=round(time.monotonic() - start, 3),
                                              error=type(error).__name__))
            raise
        elapsed = time.monotonic() - start
        self.note(phase + "_reply", dict(command=command, seconds=round(elapsed, 3), result=reply))
        require("Saved the game" in reply and self.tick() == row["tick"], f"save failed: {reply}")
        self.connected()
        saved = world_files.read(self.world / "level.dat")["Data"]["Time"]
        require(saved == row["tick"], f"{phase}: level saved at {saved}, expected {row['tick']}")
        require(self.ledger(phase + "_after", row["expected"], self.names, wheel) == row, f"{phase}: live ledger changed")
        self.note(phase + "_saved", dict(tick=saved, command=command, result=reply))

    def shutdown(self, total, wheel):
        for s in self.players:
            require(s.screen_class().endswith("ProjectTableScreen"), "lost shared screen")
        with self.frozen():
            row = self.ledger("checkpoint", total, self.names, wheel)
            require(all(v["cursor"] == {RAW: 64} for v in row["players"].values()), "lost carry")
            require(all(m["heat"] or m["wash"] for m in row["machines"]), "not mid-production")
            self.save_ledger("checkpoint", row, wheel)
        require(self.rcon.stop(), "server did not stop")


    def bottleneck(self, previous, wheel):
        total = previous + 384
        gates = ("101 101 102", "103 101 102")
        with self.frozen():
            for pos in gates:
                line.gate(self.cmd, pos, True)
            for z in LANES:
                line.feed(self.cmd, z, 96)
            self.ledger("gated", total, (), wheel)
        self.bench("gated_load", 1300)
        a = self.sample("backlog", total, (), wheel)
        require(a["delivered"] == previous and a["shared"][IRON] == 256 and any(a["buffers"]),
                "expected a saturated shared drawer and backed-up buffers")
        line.gate(self.cmd, gates[0], False)
        self.bench("one_exit", 440)
        b = self.sample("one_arm", total, (), wheel)
        require(b["sinks"][0][IRON] > a["sinks"][0][IRON] and b["sinks"][1] == a["sinks"][1],
                "gate leakage or stalled exit")
        line.gate(self.cmd, gates[1], False)
        self.bench("both_exits", 480)
        c = self.sample("two_arms", total, (), wheel)
        require(all(x[IRON] > y[IRON] for x, y in zip(c["sinks"], b["sinks"])), "stalled exit")
        self.wait(450)
        require(self.sample("caught_up", total, (), wheel)["delivered"] == total, "backlog persisted")
        return total


    def depart(self, total, wheel):
        self.join_pair()
        self.wait(80)
        after = self.sample("restart", total, self.names, wheel)
        require(all(p["bag"] == {RAW: 64} and not p["cursor"] for p in after["players"].values()),
                "expected both carried stacks returned to bags")
        self.travel_checks(total, wheel, after)

    def travel_checks(self, total, wheel, after):
        self.alpha.disconnect()
        self.online([self.bravo.name])
        self.bench("one_player", 220)
        self.alpha.join_server(self.address)
        self.wait(80)
        back = self.sample("rejoined", total, self.names, wheel)
        require(back["players"] == after["players"] and back["delivered"] > after["delivered"],
                "rejoin inventory or throughput")

        def travel(s, dimension, stand):
            reply = self.cmd(f"execute in minecraft:{dimension} run tp {s.name} {stand}")
            require("Teleported" in reply, reply)
            dest = self.cmd(f"data get entity {s.name} Dimension")
            require(f'"minecraft:{dimension}"' in dest, dest)
            self.note("travel", dict(tick=self.tick(), player=s.name, dimension=dimension))

        travel(self.alpha, "the_nether", "0.5 129 0.5")
        self.wait(180)
        away = self.sample("split", total, self.names, wheel)
        require(away["delivered"] > back["delivered"], "no production with one local player")
        travel(self.bravo, "the_nether", "3.5 129 0.5")
        for _ in range(30):
            if self.cmd("execute if loaded " + line.TABLE).startswith("Test failed"):
                break
            self.wait(40)
        else:
            raise RuntimeError("factory chunk stayed loaded")
        self.bench("unloaded", 400)
        require(self.cmd("execute if loaded " + line.TABLE).startswith("Test failed"), "chunk reloaded early")
        for s, stand in zip(self.players, HOME):
            travel(s, "overworld", stand)
        self.wait(100)
        loaded = self.sample("returned", total, self.names, wheel)
        self.bench("after_reload", 360)
        flow = self.sample("resumed", total, self.names, wheel)
        require(flow["delivered"] > loaded["delivered"] and flow["players"] == after["players"],
                "post-reload progress or bag mismatch")

    def finish(self, total, wheel):
        target = total - 256  # Two 64-pile withdrawals.
        for i in range(13):
            row = self.sample(f"soak_{i}", total, self.names, wheel)
            if row["delivered"] == target:
                break
            require(i < 12, "still waiting for sinks")
            self.bench(f"production_{i}", 720)
        self.note("wheel_end", wheels.drain(self.cmd, self.wait, wheel))
        self.wait(120)
        end = self.sample("finished", total, self.names, wheel)
        require(end["delivered"] == target and all(p["bag"] == {RAW: 64} and not p["cursor"]
                for p in end["players"].values()), "final hand or sink mismatch")


def check_cut(on, a, b, after):
    first, last = (x["machines"][1] for x in (a, b))
    require(on["machines"][1]["rpm"] == after["machines"][1]["rpm"] == 128, "drive failed")
    require(first["rpm"] == last["rpm"] == 0 and first["wash"] + first["heat"] > 0
            and all(first[k] == last[k] for k in ("wash", "heat", "bay"))
            and first["stock"].get(IRON, 0) == last["stock"].get(IRON, 0)
            and b["machines"][0]["stock"].get(IRON, 0) > a["machines"][0]["stock"].get(IRON, 0)
            and after["machines"][1]["stock"].get(IRON, 0) > last["stock"].get(IRON, 0), "shaft cut or resume")


def check_full(a, b):
    require(a["delivered"] == b["delivered"] and all(m["held"] and m["stock"][IRON] >= 256
            for m in b["machines"]) and all(u["stock"] == v["stock"] for u, v in zip(a["machines"], b["machines"])),
            "did not hold paid work behind full outputs")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for path in ("alpha", "bravo", "server", "evidence"):
        parser.add_argument("--" + path, required=True, type=Path)
    parser.add_argument("stage", choices=("plant", "portable", "pair", "recover", "restart-only"))
    args = parser.parse_args()
    f = Factory(args)
    f.rcon.wait_ready()
    if args.stage == "restart-only":
        f.build()
        line.put(f.cmd, "99 102 100", "coppermine:industrial_battery")
        line.put(f.cmd, "99 101 100", "coppermine:copperline_conduit")
        with f.frozen():
            wheel = wheels.start(f.cmd, 384)
            f.note("sand", wheel)
        f.arrival(fresh=True)
        total = f.charge(0, wheel)
        f.race(total, wheel)
        f.shutdown(total, wheel)
        return
    if args.stage == "plant":
        f.build()
        for i in range(3):
            f.baseline(i * 64)
        wheel = f.faults(192)
        f.bottleneck(832, wheel)
        f.note("plant_pass", {"tick": f.tick()})
        return
    rows = [json.loads(v) for v in f.log.read_text(encoding="utf-8").splitlines()]
    # Older restart evidence ended at the synchronous flush.
    prior = {"portable": ("plant_pass",), "pair": ("portable_pass",), "recover": ("checkpoint_saved", "flush")}
    require(rows[-1]["phase"] in prior[args.stage], "check report before proceeding")
    wheel = next(row for row in rows if row["phase"] == "sand")
    f.last_wheel = next((v["wheel"] for v in reversed(rows) if "wheel" in v), None)
    if args.stage == "pair":
        f.arrival()
        total = f.charge(next(r["accounted"] for r in rows if r["phase"] == "caught_up"), wheel)
        f.race(total, wheel)
        f.shutdown(total, wheel)
    elif args.stage == "recover":
        total = next(row["accounted"] for row in rows if row["phase"] == "checkpoint")
        f.depart(total, wheel)
        f.finish(total, wheel)
    else:
        f.equipment()
        f.note("portable_pass", {"tick": f.tick()})


if __name__ == "__main__":
    main()
