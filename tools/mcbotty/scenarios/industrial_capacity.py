"""#484. Compare one and four full-speed Advanced Refineries on a common shaft.

python3 tools/mcbotty/scenarios/industrial_capacity.py --server runs/qa-server-NAME --evidence PATH

Run once on a new, empty, loopback McBotty flat server, seed 484239. No clients or
other RCON readers. Keep the evidence and world on failure. Rows in capacity.jsonl
include the build commands, frozen inventories, server tick queries and drain.
The 32x drive and full matrix depth are the relevant upgrades for deterministic
iron finishing. Neither stone source runs. No FE generators, batteries or unrelated
crafting loads. SU measures stress, never FE. Sprint wall rates are not live TPS.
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
import coppermine_client  # noqa: E402
import rcon  # noqa: E402
from industrial_line import IRON, MILL, PLANT, RAW, SHAFT, WASHED, put, read, require, stocks, units  # noqa: E402

FEED, SINK = "806 100 332", "810 100 332"
LANES = (332, 330, 328, 326)
DRIVE = "808 100 334"
COUPLING = "808 100 333"
MILLS, MILL_SU, RPM = 60, 32768, 256
LOAD = 58 * 32 * RPM
MATRICES = (4, 4, 4, 4, 2, 2, 2, 2, 2)
CORES = (1, 1, 1, 3)
BATCH, PERIOD = 64, 5
WARMUP, WINDOW, REPEATS = 200, 400, 3
CHUNKS = tuple(f"808 {z}" for z in range(320, 400, 16))


def array(values):
    return "[I;" + ",".join(map(str, values)) + "]"


def number(text, field, default=None):
    match = re.search(rf'\b{field}: (-?\d+(?:\.\d+)?(?:[Ee][+-]?\d+)?)[fFLb]?(?=[,}}])', text)
    require(match or default is not None, f"missing {field}: {text[:240]}")
    return float(match[1]) if match else default


def check_array(text, field, values):
    found = re.search(rf"\b{field}: \[I;([\d, ]+)\]", text)
    require(found and tuple(map(int, found[1].split(","))) == values, f"wrong {field}: {text[:240]}")


def power(text, lanes):
    data = re.search(r"\bNetwork: (\{[^{}]*\})", text)
    require(data and abs(number(text, "Speed")) == RPM, f"missing speed/network: {text[-280:]}")
    net = {k: number(data[1], k) for k in ("Id", "Stress", "Capacity")}
    require(net["Stress"] == LOAD * lanes and net["Capacity"] == MILLS * MILL_SU
            and net["Stress"] <= net["Capacity"], f"wrong shaft load or capacity: {net}")
    return net


def plant(text, lanes, network):
    require(f'id: "{PLANT}"' in text and power(text, lanes) == network, "not on common shaft")
    check_array(text, "CogCores", CORES)
    check_array(text, "StorageMatrixCounts", MATRICES)
    for flag in ('Overflow: "STOP"', "NoCobble: 1b", "NoDeepslate: 1b", 'left: "input"', 'right: "products"'):
        require(flag in text, f"missing {flag}")
    require("NoRefining: 1b" not in text and "SourceCharges:" not in text, "wrong recipe mix")
    for fluid in ("water", "lava"):
        matches = re.findall(r'\{[^{}]*id: "minecraft:' + fluid + r'"[^{}]*\}', text)
        require(len(matches) == 1 and number(matches[0], "amount") == 1000, f"wrong {fluid} charge")
    # Count jobs as well as visible groups. Counted type samples are never inventory.
    total = stocks(text)
    paid = {}
    for key in ("WashProducts", "KilnBay", "HeatProducts"):
        pattern = r"(\{[^{}]*Items: \[[^\]]*\][^{}]*\})" if key == "KilnBay" else r"(\[[^\]]*\])"
        job = re.search(rf"\b{key}: " + pattern, text)
        require(job or key + ":" not in text, f"unreadable {key}")
        paid[key] = stocks(job[1]) if job else Counter()
    queued = sum(paid.values(), Counter())
    require(queued <= total, "job quantities exceed total iron")
    drawer = total - queued
    return dict(rpm=number(text, "Speed"), stock=total, drawer=drawer, in_flight=paid,
                wash=number(text, "WashWork", 0), heat=number(text, "HeatWork", 0),
                waiting_output=bool(paid["HeatProducts"] or
                                    paid["WashProducts"] and not number(text, "WashWork", 0)))


def ledger(feed, sink, machines, expected):
    require(not set(feed) - {RAW} and not set(sink) - {IRON}, "mixed stock in shared tables")
    total = sum((m["stock"] for m in machines), feed + sink)
    require(units(total) == expected, f"iron balance {total} accounts for {units(total)}, expected {expected}")
    return dict(feed=feed[RAW], delivered=sink[IRON], machines=machines, total=total,
                accounted=units(total), expected=expected)


def interval(first, last):
    ticks = last["tick"] - first["tick"]
    require(ticks > 0 and first["network"] == last["network"] and first["expected"] == last["expected"],
            "incomparable windows")
    paid = first["total"][RAW] - last["total"][RAW]
    feed = first["feed"] - last["feed"]
    made = last["total"][IRON] - first["total"][IRON]
    out = last["delivered"] - first["delivered"]
    queued = last["total"][WASHED] - first["total"][WASHED]
    require(min(feed, paid, made, out) >= 0 and 2 * paid == made + queued, "unbalanced processing window")
    cost = last["network"]["Stress"] * ticks
    return dict(ticks=ticks, input_piles=feed, washed_piles_paid=paid, washed_delta=queued,
                ingots_produced=made, ingots_delivered=out, delivery_backlog_delta=made-out,
                produced_per_20_ticks=20*made/ticks, delivered_per_20_ticks=20*out/ticks,
                stress_su_ticks=cost, su_ticks_per_produced=cost/made if made else None,
                su_ticks_per_delivered=cost/out if out else None, consumed_fe=0,
                processing_stalled=made == 0, delivery_stalled=out == 0,
                held_at_end=sum(m["waiting_output"] for m in last["machines"]))


def constraint(row, lanes, shared):
    """Use complete-window deltas. A backlog alone does not establish a saturated port."""
    packets = row["ticks"] / PERIOD
    full_in = abs(row["input_piles"] - BATCH * packets) < BATCH
    full_out = abs(row["ingots_delivered"] - BATCH * packets * lanes) < BATCH * lanes
    if full_out and row["delivery_backlog_delta"] > 0:
        return "product extraction"
    # A full intake can also mean the drawers are filling behind a stalled machine.
    if (shared and full_in and row["ingots_delivered"] > 0 and row["ingots_produced"] > 0
            and abs(row["input_piles"] - row["washed_piles_paid"]) <= BATCH * lanes
            and abs(2 * row["input_piles"] - row["ingots_delivered"]) <= BATCH * lanes
            and abs(row["delivery_backlog_delta"]) <= BATCH * lanes):
        return "shared feed"
    return "unresolved"


class Capacity:
    def __init__(self, command, log):
        self.command = command
        self.log = log
        self.expected = 0
        self.lanes = 0

    def note(self, phase, **data):
        print(json.dumps(dict(phase=phase, lanes=self.lanes, **data), separators=(",", ":")),
              file=self.log, flush=True)
        if phase != "edit":
            print(phase, self.lanes, data.get("tick", ""), data.get("delivered", ""), flush=True)

    def cmd(self, command):
        reply = self.command(command).strip()
        if command.startswith(("fill ", "setblock ", "data modify ", "forceload ")):
            self.note("edit", command=command, reply=reply)
        return reply

    def check(self, command, prefix):
        reply = self.cmd(command)
        require(reply.startswith(prefix), f"{command}: {reply[:300]}")
        return reply[len(prefix):].strip()

    def tick(self):
        return int(self.check("time query gametime", "The time is "))

    def empty(self):
        self.check("list", "There are 0 of a max of ")

    def advance(self, ticks):
        # Vanilla restores the prior frozen state once the scheduled sprint ends.
        start = self.tick()
        wall = time.monotonic()
        # The server advances once on exit before restoring the frozen state.
        reply = self.cmd(f"tick sprint {ticks-1}")
        require("sprinting" in reply, reply)
        while True:
            query = self.cmd("tick query")
            if "The game is frozen" in query:
                break
            require("sprinting" in query and time.monotonic() - wall < 180, f"sprint failed: {query}")
            time.sleep(.05)
        elapsed = time.monotonic() - wall
        end = self.tick()
        require(end - start == ticks, f"sprint requested {ticks}, got {end-start}")
        return dict(start=start, end=end, sprint_wall_seconds=round(elapsed, 4), query=query)

    def deploy(self):
        self.check("fill 800 98 320 815 99 335 stone keep", "Successfully filled 512 block(s)")
        self.check("fill 808 100 334 808 100 393 " + MILL + "[axis=z] keep", "Successfully filled 60 block(s)")
        put(self.cmd, COUPLING, SHAFT)
        for pos in (FEED, SINK):
            put(self.cmd, pos, "coppermine:project_table[facing=north]{StorageMatrixCounts:" + array(MATRICES) + "}")
        for x in (807, 809):
            self.check(f"fill {x} 100 326 {x} 100 332 coppermine:copperline_conduit keep",
                       "Successfully filled 7 block(s)")
        self.advance(100)

    def install(self, lanes):
        for z in LANES[self.lanes:lanes]:
            pos = f"808 100 {z}"
            put(self.cmd, f"808 99 {z}", "lava", "stone")
            tag = ('{CopperlineRefiner:{NoCobble:1b,NoDeepslate:1b,Overflow:"STOP",CogCores:' + array(CORES) +
                   ',FluidPool:[{id:"minecraft:water",amount:1000},{id:"minecraft:lava",amount:1000}],'
                   'SharedTable:{StorageMatrixCounts:' + array(MATRICES) +
                   ',TableItemSides:{left:"input",right:"products"}}}}')
            put(self.cmd, pos, PLANT + "[facing=north]" + tag)
            if z != LANES[0]:
                put(self.cmd, f"808 100 {z+1}", SHAFT)
            # The feed has one extracting face. Its equal-priority receivers take turns.
            # Every refinery has one product extractor into the same east storage table.
            pull = "west:{Extract:1b,Insert:0b,Speed:7b}"
            push = "east:{Insert:1b,Extract:0b}"
            for x, ports in ((807, push), (809, pull)):
                if z == LANES[0]:
                    ports = pull + "," + push
                self.check(f"data modify block {x} 100 {z} Ports set value {{item:{{{ports}}}}}", "Modified block")
        self.lanes = lanes
        timing = self.advance(120)
        for z in LANES[:lanes]:
            self.check(f"execute if block 808 99 {z} minecraft:lava", "Test passed")
        self.snapshot("idle", timing)

    def snapshot(self, phase, timing=None):
        self.empty()
        tick = self.tick()
        source = read(self.cmd, DRIVE)
        require("coppermine:compact_water_mill" in source and number(source, "MillGeneratedRpm") == RPM, "drive stopped")
        network = power(source, self.lanes)
        machines = [plant(read(self.cmd, f"808 100 {z}"), self.lanes, network) for z in LANES[:self.lanes]]
        tables = [read(self.cmd, pos) for pos in (FEED, SINK)]
        for data in tables:
            check_array(data, "StorageMatrixCounts", MATRICES)
        self.check("execute if entity @e[type=item,x=800,y=96,z=320,dx=15,dy=9,dz=79]", "Test failed")
        row = ledger(*map(stocks, tables), machines, self.expected)
        row.update(tick=tick, network=network, timing=timing)
        self.note(phase, **row)
        require(self.tick() == tick, "simulation advanced during inventory reads")
        return row

    def charge(self, shared, count):
        targets = [(FEED, "")] if shared else [
            (f"808 100 {z}", "CopperlineRefiner.SharedTable.") for z in LANES[:self.lanes]]
        for pos, path in targets:
            require(not stocks(read(self.cmd, pos)), f"refusing to overwrite {pos}")
            group = '[{Slot:0,Quantity:' + str(count) + ',Type:{id:"' + RAW + '",count:1}}]'
            self.check(f"data modify block {pos} {path}TableDrawerGroups set value {group}", "Modified block data")
            require(stocks(read(self.cmd, pos)) == {RAW: count}, "wrong starting stock")
            self.expected += 2 * count

    def trial(self, shared):
        label = "shared" if shared else "preloaded"
        duration = WARMUP + REPEATS * WINDOW + 100
        piles = duration * BATCH // PERIOD if shared else duration * 16
        # Seeding a rotating block with /data clears its connection to Create.
        # Uncouple first, seed stationary drawers, then engage the common shaft.
        if not shared:
            put(self.cmd, COUPLING, "air", SHAFT)
            self.advance(20)
        self.charge(shared, piles)
        if not shared:
            put(self.cmd, COUPLING, SHAFT)
        # Verify stock immediately, then require full network membership after warm-up.
        self.note(label + "_seed", tick=self.tick(), piles_per_target=piles, expected=self.expected)
        start = previous = self.snapshot(label + "_warm", self.advance(WARMUP))
        for index in range(REPEATS):
            end = self.snapshot(label + "_sample", self.advance(WINDOW))
            row = interval(previous, end)
            self.note(label + "_window", index=index+1, **row)
            previous = end
        total = interval(start, previous)
        self.note(label + "_steady", constraint=constraint(total, self.lanes, shared), **total)
        # Refuse a partial drain or a late replay, including already-paid work.
        for _ in range(12):
            if previous["delivered"] == self.expected:
                break
            previous = self.snapshot(label + "_drain", self.advance(400))
        require(previous["delivered"] == self.expected, f"drain failed: {previous}")
        tail = self.snapshot(label + "_settled", self.advance(80))
        require(tail["delivered"] == self.expected, "late change after settling")

    def run(self):
        self.empty()
        query = self.cmd("tick query")
        require("The game is running" in query and re.search(r"Target tick rate: 20(?:\.0+)? per second", query),
                f"need a running 20 TPS server: {query}")
        self.note("setup", query=query, warmup=WARMUP, window=WINDOW, repeats=REPEATS, positions=LANES,
                  feed=FEED, sink=SINK, reserved=CHUNKS, rpm=RPM, mills=MILLS, su_per_mill=MILL_SU,
                  cores=CORES, matrices=MATRICES, port_batch=BATCH, port_interval=PERIOD)
        acquired = []
        paused = False
        try:
            for pos in CHUNKS:
                self.check(f"forceload add {pos}", "Marked chunk ")
                acquired.append(pos)
            deadline = time.monotonic() + 90
            for pos in CHUNKS:
                x, z = pos.split()
                while "Test passed" not in self.cmd(f"execute if loaded {x} 100 {z}"):
                    require(time.monotonic() < deadline, f"chunk loading timeout: {pos}")
                    time.sleep(.25)
            self.check("tick freeze", "The game is frozen")
            paused = True
            self.deploy()
            for n in (1, 4):
                self.install(n)
                self.trial(False)
                self.trial(True)
        finally:
            if paused:
                if "sprinting" in self.cmd("tick query"):
                    self.cmd("tick sprint stop")
                self.cmd("tick unfreeze")
            for pos in reversed(acquired):
                self.check(f"forceload remove {pos}", "Unmarked chunk ")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--server", type=Path, required=True)
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    require(args.server.name.startswith("qa-server-") and (args.server / coppermine_client.MARKER).is_file(),
            "use a disposable McBotty server")
    props = rcon.properties(args.server)
    require(props.get("server-ip") == "127.0.0.1" and props.get("level-seed") == "484239"
            and props.get("level-type", "").endswith(":flat"), "need loopback flat QA seed 484239")
    args.evidence.mkdir(parents=True, exist_ok=True)
    server = rcon.Rcon.for_server(args.server, timeout=180)
    try:
        with (args.evidence / "capacity.jsonl").open("x", encoding="utf-8") as log:
            Capacity(server.command, log).run()
    finally:
        server.close()


if __name__ == "__main__":
    main()
