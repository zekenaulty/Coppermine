"""#638 test-only comparison. Run from the separate prepared archive. One RCON reader."""
import json
from pathlib import Path
import sys

sys.path.insert(0, str(Path("tools/mcbotty/scenarios").resolve()))
import industrial_capacity as lab
from industrial_capacity import BATCH, COUPLING, LANES, PLANT, PERIOD, SHAFT, WARMUP, REPEATS, WINDOW, interval, put, require
from rcon import Rcon, server_process, properties

BLOCKS = {1: "stone", 2: "coal_block", 3: "iron_block", 4: "gold_block", 5: "emerald_block", 8: "diamond_block"}
PIPE = "coppermine:copperline_conduit"


class Comparison(lab.Capacity):
    name = "initial"
    markers = ["air"] * 3
    parallel = False

    def cmd(self, cmd):
        if cmd.startswith("setblock ") and PLANT in cmd:
            cmd = cmd.replace('right:"products"', 'right:"products",top:"products"')
        return super().cmd(cmd)

    def note(self, phase, **data):
        super().note(phase, trial=self.name, **data)

    def install(self, lanes):
        before = self.lanes
        if self.parallel:
            self.change_ports(False)
        super().install(lanes)
        if not before:
            put(self.cmd, "806 100 331", PIPE)
        for z in LANES[before:lanes]:
            put(self.cmd, f"808 101 {z}", PIPE)
            put(self.cmd, f"809 101 {z}", PIPE)
            state = lab.read(self.cmd, f"808 100 {z}")
            require('top: "products"' in state, "top role missing")
        self.advance(40)

    def change_ports(self, parallel):
        if self.parallel == parallel:
            return
        positions = [("806 100 331", "south")] + [(f"808 101 {z}", "down") for z in LANES[:self.lanes]]
        for pos, face in positions:
            data = "{item:{" + face + ":{Extract:" + ("1b" if parallel else "0b") + ",Insert:0b,Speed:7b}}}"
            self.check(f"data modify block {pos} Ports set value {data}", "Modified block")
            if parallel:
                require("Extract: 1b" in lab.read(self.cmd, pos), "extra port missing")
        self.parallel = parallel

    def configure(self, incoming, outgoing, policy):
        choices = (BLOCKS[incoming], BLOCKS[outgoing], "obsidian" if policy == "repeat" else "stone")
        for i, current in enumerate(choices):
            pos = f"{800 + i} 101 320"
            if current != self.markers[i]:
                put(self.cmd, pos, current, self.markers[i])
                self.markers[i] = current
            self.check(f"execute if block {pos} minecraft:{current}", "Test passed")
        self.change_ports(policy == "parallel")
        self.note("config", incoming=incoming, outgoing=outgoing, policy=policy)
        self.advance(20)

    def trial(self, shared):
        if shared:
            cases = [(1,1,"ordinary"), (8,8,"budget"), (1,3,"repeat"), (2,2,"repeat"),
                     (2,3,"repeat"), (1,1,"parallel")]
            if self.lanes == 4:
                cases.extend([(4,3,"repeat"), (5,3,"repeat"), (8,3,"repeat"), (8,4,"repeat")])
        else:
            cases = [(1,1,"ordinary"), (1,8,"budget"), (1,2,"repeat"), (1,3,"repeat"),
                     (1,4,"repeat"), (1,1,"parallel")]
        for incoming,outgoing,policy in cases:
            stage = "shared" if shared else "preloaded"
            self.name = f"{self.lanes}-{stage}-{incoming}-{outgoing}-{policy}"
            self.configure(incoming, outgoing, policy)
            taps = 2 if policy == "parallel" else incoming if policy == "repeat" else 1
            self.measure(shared, taps)
        self.change_ports(False)

    def measure(self, shared, taps):
        duration = WARMUP + REPEATS * WINDOW + 100
        piles = duration * BATCH * taps // PERIOD if shared else duration * 16
        if not shared:
            put(self.cmd, COUPLING, "air", SHAFT)
            self.advance(20)
        self.charge(shared, piles)
        if not shared:
            put(self.cmd, COUPLING, SHAFT)
        self.note("seed", tick=self.tick(), piles_per_target=piles, expected=self.expected)
        start = previous = self.snapshot("warm", self.advance(WARMUP))
        for index in range(REPEATS):
            end = self.snapshot("sample", self.advance(WINDOW))
            self.note("window", index=index+1, **interval(previous, end))
            previous = end
        self.note("steady", **interval(start, previous))
        for _ in range(25):
            if previous["delivered"] == self.expected:
                break
            previous = self.snapshot("drain", self.advance(400))
        require(previous["delivered"] == self.expected, f"drain failed: {self.name}")
        tail = self.snapshot("settled", self.advance(80))
        require(tail["delivered"] == self.expected, "late change after settling")


def main():
    p = Path("runs/coppermine-qa-server")
    props = properties(p)
    require((p/"line-disposable-ok").is_file() and (p/".mcbotty-disposable").is_file(), "markers")
    require(props.get("server-ip") == "127.0.0.1" and props.get("level-seed") == "484239"
            and props.get("level-type", "").endswith(":flat"), "need loopback flat QA seed 484239")
    server = Rcon.for_server(p, timeout=180)
    server.wait_ready(240)
    pid = server_process(p)
    require(pid and Path("/proc", str(pid), "cwd").resolve() == p.resolve(), "wrong working directory")
    require(server.command("list").startswith("There are 0 of a max of "), "not empty")
    with Path("refinery.jsonl").open("x", encoding="utf-8") as log:
        trial = Comparison(server.command, log)
        trial.empty()
        trial.cmd("difficulty peaceful")
        trial.cmd("gamerule doMobSpawning false")
        trial.cmd("gamerule randomTickSpeed 0")
        trial.cmd("gamerule doWeatherCycle false")
        trial.run()
        trial.empty()
        trial.note("done", tick=trial.tick(), expected=trial.expected)
        server.stop()


if __name__ == "__main__":
    main()
