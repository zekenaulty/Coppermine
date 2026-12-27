"""#673. Compare one and four compact Advanced Refineries on a 64 RPM shaft.

python3 tools/mcbotty/scenarios/refinery_hall.py --game-dir runs/qa-client-NAME \
    --server runs/qa-server-NAME --evidence NEW_DIR [--player NAME]

Join a fresh loopback flat server, seed 673, Normal industry, as the only player.
Use a matching McBotty client, GUI scale 2 at 1280x720, free hotbar and bag space,
and no recipe stock. Leave other RCON readers idle. The site is x165–171, y99–101,
z144–163. Keep hall.jsonl on failure. Retry on a fresh platform with --height 108
and a new evidence folder, after checking the player inventory and cursor.

Conduits fill drawers. Survival clicks move that stock to the grid and pay Craft all
before shaft engagement. Tick steps measure feed while paused. Live server ticks measure
shaft work, excluding hand staging and initial connection. The last shared feed stays in
the four drawers. Rates cover a single staged batch.
"""
import argparse
from collections import Counter
from contextlib import contextmanager
import json
from pathlib import Path
import re
import sys
import time

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import coppermine_client  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402
from belt_reach import named, press, slot_at, use  # noqa: E402
from belt_two_players import tap  # noqa: E402
from industrial_capacity import number  # noqa: E402
from industrial_line import MILL, PLANT, SHAFT, put, read, require  # noqa: E402
from industrial_wheels import _stacks, _tick  # noqa: E402
from project_find_memory import close  # noqa: E402

LANES = (160, 155, 150, 145)  # Equal pulse phase for all Speed 7 extractors.
RPM = 64
SHEET, ALLOY = "create:copper_sheet", "create:andesite_alloy"
RESULT = "coppermine:copperline_conduit"
CELLS = {0: SHEET, 1: ALLOY, 2: SHEET, 9: "minecraft:redstone", 10: "create:shaft",
         11: "create:fluid_pipe", 18: SHEET, 19: ALLOY, 20: SHEET}
BILL = Counter({item: n * 4 for item, n in Counter(CELLS.values()).items()})


def drawer(text):
    # Type is a one-item key. Only Quantity is inventory.
    groups = re.findall(r'\{[^{}]*Type: \{[^{}]*\}[^{}]*\}', text)
    require(len(groups) == text.count("Quantity:"), f"unrecognized drawer: {text}")
    stock = Counter()
    for group in groups:
        stock[re.search(r'id: "([^"]+)"', group)[1]] += int(number(group, "Quantity"))
    return stock


def outputs(text, key):
    if key + ":" not in text:
        return 0
    prefix = r"\{[^{}]*Items: " if key == "CraftOut" else ""
    items = re.search(key + ": " + prefix + r"(\[[^\]]*\])", text)
    require(items, f"unreadable {key}: {text}")
    return _stacks(items[1], (RESULT,)).get(RESULT, 0)


class Hall:
    def plant(self, z):
        return f"168 {self.y} {z}"

    def __init__(self, session, server, log, height):
        self.y = height
        self.s, self.server, self.log = session, server, log

    def note(self, event, **row):
        print(json.dumps(dict(event=event, **row), separators=(",", ":")), file=self.log, flush=True)
        if event in ("feed", "production", "complete"):
            print(event, row, flush=True)

    def cmd(self, command):
        reply = self.server.command(command).strip()
        if not command.startswith(("time query ", "execute if ")):
            self.note("rcon", command=command, reply=reply)
        return reply

    @contextmanager
    def frozen(self):
        require("The game is running" in self.cmd("tick query"), "unexpected tick state")
        require("frozen" in self.cmd("tick freeze"), "cannot freeze")
        try:
            yield
        finally:
            require("running" in self.cmd("tick unfreeze"), "cannot resume")

    def step(self, n):
        target = _tick(self.cmd) + n
        self.cmd(f"tick step {n}")
        deadline = time.monotonic() + 15
        while (now := _tick(self.cmd)) < target:
            require(time.monotonic() < deadline, "tick step timed out")
            time.sleep(.05)
        require(now == target, f"tick step overran {target} to {now}")
        return now

    def install(self, z):
        # Never edit a turning block. Preserve Create's own installed block data.
        pos = self.plant(z)
        put(self.cmd, pos, PLANT + "[facing=north]")
        bare = read(self.cmd, pos)
        require('CopperlineRefiner: {Overflow: "EXCESS"}' in bare and "Network:" not in bare,
                f"expected a disconnected, factory-empty refinery at {pos}")
        module = '{id:"coppermine:mechanical_crafting_module",count:1}'
        tag = ('{CopperlineRefiner:{Crafters:9,SharedTable:{StationModules:[' + module +
               '],TableItemSides:{left:"input",right:"products"}}}}')
        require("Modified block" in self.cmd(f"data merge block {pos} {tag}"), "cannot fit crafters")
        fitted = read(self.cmd, pos)
        require(number(fitted, "Crafters") == 9 and "mechanical_crafting_module" in fitted, "missing grid")
        put(self.cmd, f"166 {self.y} {z}", "minecraft:barrel")
        put(self.cmd, f"167 {self.y} {z}", RESULT)
        limits = ",".join(f'{{Slot:{i}b,id:"{item}",count:{n}}}' for i, (item, n) in enumerate(BILL.items()))
        ports = ('{item:{west:{Extract:1b,Insert:0b,Speed:7b},east:{Insert:1b,Extract:0b,'
                 'InsertFilter:{Limit:1b,Items:[' + limits + ']}}}}')
        require("Modified block" in self.cmd(f"data modify block 167 {self.y} {z} Ports set value {ports}"),
                "cannot configure feed")

    def feed(self, lanes, shared=False):
        sources = [f"166 {self.y} {z}" for z in lanes]
        expected = Counter({item: n * len(lanes) for item, n in BILL.items()})
        with self.frozen():
            for z, source in zip(lanes, sources):
                require(read(self.cmd, source, "Items") == "[]" and not drawer(read(self.cmd, self.plant(z))),
                        "refusing to overwrite supplies")
            # Same starting phase for every trial. Extraction pulses every five ticks.
            offset = -_tick(self.cmd) % 5
            if offset:
                self.step(offset)
            for source in sources[:1] if shared else sources:
                for i, (item, n) in enumerate((expected if shared else BILL).items()):
                    reply = self.cmd(f"item replace block {source} container.{i} with {item} {n}")
                    require("Replaced a slot" in reply, reply)
            start = now = _tick(self.cmd)
            while True:
                barrels = [Counter(_stacks(read(self.cmd, p, "Items"), BILL)) for p in sources]
                drawers = [drawer(read(self.cmd, self.plant(z))) for z in lanes]
                self.note("supply", tick=now, barrels=barrels, drawers=drawers)
                require(sum(barrels + drawers, Counter()) == expected, "unbalanced feed")
                if not any(barrels):
                    require(all(d == BILL for d in drawers), "uneven drawer split")
                    break
                require(now - start < 30, "feed stalled")
                now = self.step(5 if any(drawers) else 1)
            self.note("feed", lanes=len(lanes), shared=shared, items=sum(expected.values()),
                      start=start, end=now, ticks=now-start)

    def stage(self, z, label):
        s = self.s
        start = _tick(self.cmd)
        close(s)
        self.cmd(f"tp {s.name} 168.5 {self.y+1} {z+.5} 0 90")
        time.sleep(.6)
        use(s)
        s.wait_for("workbench", lambda st: (st.get("screen") or {}).get("class", "").endswith("ProjectTableScreen"), 15)
        if not any(v["menu_index"] == 1 and v.get("active") for v in s.screen()["slots"]):
            require(press(s, "Workbench"), "select Workbench")
        cells = [v for v in s.screen()["slots"] if v.get("active") and 10 <= v["menu_index"] <= 36
                 and not v["item"]["empty"]]
        require({v["item"]["id"]: v["item"]["count"] for v in cells} == BILL, "wrong workbench stock")
        for v in cells:
            tap(s, *slot_at(s, v["menu_index"]), 0, "left.shift")
        require(press(s, "Craft grid", 62), "missing Craft grid")
        s.wait_for("grid", lambda st: (st.get("screen") or {}).get("class", "").endswith("GridScreen"), 15)
        button = named(s, "Craft all")
        slots = {v["menu_index"]: v for v in s.screen()["slots"] if v.get("active")}
        bag = {v["item"]["id"]: i for i, v in slots.items() if 85 <= i < 121 and not v["item"]["empty"]}
        require(BILL.keys() <= bag.keys(), "drawer withdrawal failed")

        def move(src, dst, split=False):
            for i, mouse in ((src, int(split)), (dst, 0)):
                tap(s, button["x"] - 178 + slots[i]["x"] + 8, button["y"] - 36 + slots[i]["y"] + 8, mouse)

        move(bag[SHEET], 0)
        move(0, 20, True)
        move(0, 2, True)
        move(20, 18, True)
        move(bag[ALLOY], 1)
        move(1, 19, True)
        for i in (9, 10, 11):
            move(bag[CELLS[i]], i)
        grid = {v["menu_index"]: (v["item"]["id"], v["item"]["count"]) for v in s.screen()["slots"]
                if v.get("active") and v["menu_index"] < 81}
        require(grid == {i: (item, 4) for i, item in CELLS.items()}, f"wrong mechanical grid {grid}")
        s.frame(f"{label}-{z}-grid")
        require(press(s, "Craft all"), "Craft all unavailable")
        paid = read(self.cmd, self.plant(z))
        require(not drawer(paid) and number(paid, "CraftRuns") == 4 and number(paid, "CraftWork") == 4032
                and outputs(paid, "CraftProducts") == 32, "wrong payment or shaft turned early")
        self.note("staging", z=z, start=start, end=_tick(self.cmd))

    def production(self, lanes):
        for z in lanes:
            self.stage(z, f"compact-{len(lanes)}")
        with self.frozen():
            initial = [read(self.cmd, self.plant(z)) for z in lanes]
            before = [outputs(block, "CraftOut") for block in initial]
            put(self.cmd, self.plant(161), SHAFT)
            # Create 6.0.10 reports zero effective speed while the game is frozen,
            # even during /tick step. Use those ticks only to settle the connection.
            self.step(8)
            stress = len(lanes) * RPM * (58 + 9 * 2)
            drive = read(self.cmd, self.plant(162))
            require(number(drive, "MillGeneratedRpm") == RPM, "mill stopped")
            for z in lanes:
                block = read(self.cmd, self.plant(z))
                require(abs(number(block, "Speed")) == RPM and number(block, "Stress") == stress
                        and number(block, "Capacity") >= stress and number(block, "Id") == number(drive, "Id"),
                        "unexpected drive")
                require(number(block, "CraftWork") == 4032, "work spent before unfreeze")
            start = _tick(self.cmd)

        # Bracket each observation with game time. Bound the last delivery across all lanes.
        prior, pending, first_done = start, start, None
        while True:
            blocks = [read(self.cmd, self.plant(z)) for z in lanes]
            now = _tick(self.cmd)
            work = [number(block, "CraftWork", 0) for block in blocks]
            self.note("shaft", before=prior, after=now, work=work)
            require(now-start < 140, "shaft stalled")
            for left in work:
                elapsed = (4032-left)/RPM
                require(elapsed.is_integer() and elapsed <= now-start+1, "unexpected work rate")
            if not all(work) and first_done is None:
                first_done = now
            if not any(work):
                break
            pending = prior
            prior = now
        for i, block in enumerate(blocks):
            require(number(block, "GridCrafts") == number(initial[i], "GridCrafts", 0) + 4
                    and outputs(block, "CraftOut") == before[i] + 32 and not outputs(block, "CraftProducts"),
                    "incorrect output")
        self.note("production", lanes=len(lanes), start=start, first_seen=first_done,
                  completion_bounds=[pending-start, now-start], stress_su=stress,
                  output=32*len(lanes), rpm=RPM)
        put(self.cmd, self.plant(161), "air", SHAFT)
        self.s.frame(f"compact-{len(lanes)}-result", settle=4)
        close(self.s)

    def run(self):
        s = self.s
        require(s.status().get("in_world") and s.state()["player"]["name"] == s.name, "join as the QA player")
        require(self.cmd("list").split("online:")[-1].strip() == s.name, "expected one QA player")
        profile = self.cmd("coppermine difficulty")
        require("Industry • normal" in profile and "After restart" not in profile, profile)
        query = self.cmd("tick query")
        require("The game is running" in query and re.search(r"Target tick rate: 20(?:\.0+)? per second", query),
                "need running 20 TPS")
        close(s)
        bag = [v for v in s.state()["player"]["inventory"] if not v["empty"]]
        require(not any(v["id"] in BILL or v["id"] == RESULT for v in bag), "remove recipe stock first")
        key = next(i+1 for i in range(9) if i not in {v["slot"] for v in bag})
        s.act("empty", "key", f"key.hotbar.{key}", "click")
        self.cmd("difficulty peaceful")
        self.cmd(f"gamemode survival {s.name}")
        self.cmd(f"tp {s.name} 168.5 -59 160.5")
        time.sleep(2)
        require("filled 140" in self.cmd(f"fill 165 {self.y-1} 144 171 {self.y-1} 163 stone keep"), "need empty QA platform")
        self.cmd(f"tp {s.name} 170.5 {self.y} 160.5 90 25")
        put(self.cmd, self.plant(162), MILL + "[axis=z]{MillOutputRpm:64}")
        self.install(LANES[0])
        self.feed(LANES[:1])
        self.production(LANES[:1])
        for z in LANES[1:]:
            self.install(z)
        gaps = [z for z in range(min(LANES)+1, max(LANES)) if z not in LANES]
        for z in gaps:
            put(self.cmd, self.plant(z), SHAFT)
        self.feed(LANES)
        self.production(LANES)
        for z in gaps:
            put(self.cmd, f"167 {self.y} {z}", RESULT)
        self.feed(LANES, shared=True)
        self.note("complete", compact_output=160, stocked_drawers=4)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--game-dir", type=Path, required=True)
    parser.add_argument("--server", "--server-dir", type=Path, required=True)
    parser.add_argument("--evidence", type=Path, required=True)
    parser.add_argument("--player")
    parser.add_argument("--height", type=int, choices=range(100, 181, 8), default=100)
    args = parser.parse_args()
    for path, prefix in ((args.game_dir, "qa-client-"), (args.server, "qa-server-")):
        require(path.name.startswith(prefix) and (path / coppermine_client.MARKER).is_file(),
                "use marked disposable McBotty instances")
    props = rcon.properties(args.server)
    require(props.get("server-ip") == "127.0.0.1" and props.get("level-seed") == "673"
            and props.get("level-type", "").endswith(":flat"), "need loopback flat QA seed 673")
    player = args.player or coppermine_client.client_user(args.game_dir)
    require(player and re.fullmatch(r"[a-zA-Z0-9_]{1,16}", player), "specify --player NAME")
    args.evidence.mkdir(parents=True, exist_ok=False)
    session = ui.Session(args.game_dir, args.evidence, player)
    server = rcon.Rcon.for_server(args.server)
    try:
        with (args.evidence / "hall.jsonl").open("x", encoding="utf-8") as log:
            Hall(session, server, log, args.height).run()
    finally:
        server.close()


if __name__ == "__main__":
    main()
