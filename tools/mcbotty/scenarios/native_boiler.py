"""#681 · Measure a water-fed Create press under stepped and ordinary ticking.

Use one English survival player in a NEW disposable Normal flat server, grass at Y=-61.
The fixture supplies three independent lines with one fuel cartridge and 8 buckets each.
It places only into air, moves the QA player, freezes briefly to read the line and leaves
the builds with fuel and feed switched off. No other tests on this server during the run.
See docs/steam-audit.md for commands, layouts, the JEI controls and interpretation.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client as mc  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402
from wand_modes import look  # noqa: E402


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def xyz(pos):
    return " ".join(map(str, pos))


def number(raw, key, default=None):
    match = re.search(rf"\b{key}: (-?\d+)(?:\.0f)?(?=[,}}\s])", raw)
    if match:
        return int(match[1])
    require(default is not None and not re.search(rf"\b{key}:", raw), f"Missing or nonintegral {key} in {raw}")
    return default


class Line:
    def __init__(self, command, x, z, twin=False):
        self.cmd, self.twin = command, twin
        self.core = x - 1, -60, z
        self.receiver = x, -60, z
        self.tank = x, -59, z
        self.source = x - 2, -59, z
        self.pipe = x - 1, -59, z
        self.rows = [z - 3, z + 4] if twin else [z - 3]

    def works(self):
        x, y, z = self.tank
        yield self.core, 'coppermine:compact_reactor[facing=north]{Slot0:{id:"coppermine:verdant_cartridge",count:1}}'
        yield self.receiver, 'coppermine:solar_heat_receiver{Cap:"kindled"}'
        width = 2 if self.twin else 1
        for dy in range(2 if self.twin else 4):
            for dx in range(width):
                for dz in range(width):
                    yield (x + dx, y + dy, z + dz), "create:fluid_tank"
        yield self.source, ('create:fluid_tank{Size:1,Height:1,Window:1b,'
                            'TankContent:{Fluid:{id:"minecraft:water",amount:8000}}}')
        yield self.pipe, 'coppermine:copperline_conduit{Ports:{fluid:{east:{Insert:1b},west:{Speed:0b}}}}'
        for row in self.rows:
            yield (x, -58, row), "create:shaft[axis=x]"
            yield (x + 1, -58, row), "create:stressometer[facing=up,axis_along_first=true]"
            yield (x + 2, -58, row), "create:mechanical_press[facing=east]"
            yield (x + 2, -60, row), "create:depot"

    def block(self, pos, expected):
        reply = self.cmd(f"execute if block {xyz(pos)} {expected}")
        require("Test passed" in reply, f"Expected {expected} at {xyz(pos)}")

    def wait_data(self, pos, expected):
        deadline = time.monotonic() + 20
        while True:
            data = self.data(pos)
            if all(number(data, key, 0) == value for key, value in expected.items()):
                return
            require(time.monotonic() < deadline, f"Expected {expected} at {pos}, got {data}")
            time.sleep(.2)

    def put(self, pos, state):
        reply = self.cmd(f"setblock {xyz(pos)} {state} keep")
        require("Changed" in reply, f"Cannot place {state} at {xyz(pos)}: {reply}")

    def data(self, pos):
        reply = self.cmd(f"data get block {xyz(pos)}")
        require("block data:" in reply, f"Unreadable {xyz(pos)}: {reply}")
        return reply

    def change(self, pos, tag):
        reply = self.cmd(f"data merge block {xyz(pos)} {tag}")
        require("Modified" in reply or "Nothing changed" in reply, f"Cannot update {xyz(pos)}: {reply}")

    def fuel(self, on):
        self.block(self.core, "coppermine:compact_reactor")
        self.change(self.core, "{Enabled:%db}" % on)

    def water(self, on):
        self.block(self.pipe, "coppermine:copperline_conduit")
        self.change(self.pipe, "{Ports:{fluid:{west:{Extract:%db,Speed:0b}}}}" % on)

    def assemble(self):
        x, _, z = self.tank
        self.block((x, -61, z), "minecraft:grass_block")
        # Keep the operator out of both shafts and away from all placements.
        reply = self.cmd(f"execute unless entity @a[x={x-2},y=-60,z={z-3},dx=4,dy=4,dz=7]")
        require("Test passed" in reply, "Move clear of the rig")
        for pos, _ in self.works():
            self.block(pos, "minecraft:air")
        for i, row in enumerate(self.rows):
            for dx, dy, dz in ((2, -59, 0), (0, -58, 1), (0, -58, 2)):
                self.block((x + dx, dy, row + (-dz if i else dz)), "minecraft:air")
        for pos, state in self.works():
            self.put(pos, state)
        self.wait_data(self.tank, {"Size": 2, "Height": 2} if self.twin else {"Size": 1, "Height": 4})
        for i, row in enumerate(self.rows):
            face = "south" if i else "north"
            self.put((x, -58, row + (-2 if i else 2)), f"create:steam_engine[face=wall,facing={face}]")
            self.block((x, -58, row), "create:powered_shaft")
            self.change((x + 2, -60, row),
                        '{HeldItem:{Item:{id:"minecraft:copper_ingot",count:1},Pos:0.5f,PrevPos:0.5f}}')
        self.wait_data(self.tank, {"Engines": len(self.rows)})

    def read(self):
        x, _, _ = self.tank
        core = self.data(self.core)
        tank = self.data(self.tank)
        water = number(self.data(self.source), "amount")
        require("TankContent: {}" in tank, "Unexpected stored fluid in active boiler")
        spent = self.cmd(f'execute if data block {xyz(self.core)} '
                         '{Slot2:{count:1,id:"coppermine:spent_verdant_cartridge"}}')
        require("Test passed" in spent and "Slot0:" not in core, "Expected one paid shell")
        lines = []
        for row in self.rows:
            gauge = self.data((x + 1, -58, row))
            press = self.data((x + 2, -58, row))
            depot = self.data((x + 2, -60, row))
            item = re.search(r'Item: \{[^}]*id: "(minecraft:copper_ingot|create:copper_sheet)"', depot)
            require(item and number(depot, "count") == 1 and "Items: []" in depot, f"Unexpected depot contents at Z={row}: {depot}")
            speed = number(gauge, "Speed")
            require(number(press, "Speed") == speed, "Press and meter speeds disagree")
            lines.append(dict(stored_rpm=speed, capacity=number(gauge, "Capacity", 0),
                              stress=number(gauge, "Stress", 0), stroke=number(press, "Ticks"),
                              product=item[1]))
        return dict(credit=number(core, "Credit"), water=water, heat=number(tank, "ActiveHeat"),
                    supply=number(tank, "Supply"), lines=lines)


def clock(cmd):
    return int(cmd("time query gametime").split()[-1])


def advance(cmd, ticks, stepped):
    start = clock(cmd)
    if stepped:
        cmd(f"tick step {ticks}")
    else:
        require("The game is running" in cmd("tick unfreeze"), "Cannot resume server")
    deadline = time.monotonic() + 45
    try:
        while clock(cmd) < start + ticks:
            require(time.monotonic() < deadline, "World failed to advance")
            time.sleep(.1)
    finally:
        if not stepped:
            require("frozen" in cmd("tick freeze"), "Cannot pause server")
    end = clock(cmd)
    require("frozen" in cmd("tick query").lower() and (not stepped or end == start + ticks),
            f"Unexpected clock state after {start} → {end}")
    return start, end


def measure(rig, label, high, session):
    ledger = []
    cmd = rig.cmd
    credit, water = 12_000_000, 8_000
    # In this revision a fluid extraction is due every five game ticks, offset by BlockPos.asLong().
    x, y, z = rig.pipe
    offset = (x << 38) + (z << 12) + (y & 4095)
    require(number(rig.data(rig.source), "amount") == water, "Wrong starting water stock")
    require("The game is running" in cmd("tick query"), "Use a normally ticking server")

    def sample(stage, ticks, heat, feed, rpm, stamped, stepped=False):
        nonlocal credit, water
        start, end = advance(cmd, ticks, stepped)
        row = rig.read()
        require(clock(cmd) == end, "Server advanced during snapshot")
        pulses = (end + offset) // 5 - (start + offset) // 5 if feed else 0
        paid = (end // 10 - start // 10) * (0, 4_500, 12_000)[heat]
        row.update(stage=stage, stepped=stepped, start=start, end=end,
                   paid=credit - row["credit"], delivered=water - row["water"])
        ledger.append(row)
        print(label, row, flush=True)
        require((row["heat"], row["paid"], row["delivered"]) == (heat, paid, pulses * 125),
                f"{label} {stage}: expected heat {heat}, {paid} J and {pulses * 125} mB")
        require(row["supply"] == (25 if feed else 0), f"{stage}: unexpected water sample")
        credit, water = row["credit"], row["water"]
        for i, line in enumerate(row["lines"]):
            expected = (rpm if i else -rpm, {0: 0, 48: 8192, 64: 16384}[rpm], 8 * rpm)
            require((line["stored_rpm"], line["capacity"], line["stress"]) == expected,
                    f"{label} {stage}: shaft {i} expected {expected}")
            if stepped:
                require(line["stroke"] == 0, "Press moved while frozen. Recheck the installed Create version")
            require(line["product"] == ("create:copper_sheet" if stamped else "minecraft:copper_ingot"),
                    f"{stage}: press output mismatch")
        if stage in ("stepped", "working", "both-engines"):
            session.frame(f"{label}-{stage}")

    # Freeze only between ordinary intervals. With tick step Create can record theoretical
    # shaft speed and spend inputs without ever allowing the depot to start a stroke.
    require("frozen" in cmd("tick freeze"), "Cannot pause server")
    try:
        if high:
            rig.change(rig.receiver, '{Cap:"seething"}')
        heat = 2 if high else 1
        rpm = 48 if rig.twin else 64
        rig.fuel(True)
        sample("dry", 40, heat, False, 0, False)
        rig.water(True)
        sample("stepped", 50, heat, True, rpm, False, True)
        sample("working", 70, heat, True, rpm, True)
        if rig.twin:
            rig.change(rig.receiver, '{Cap:"seething"}')
            heat = 2
            sample("both-engines", 40, heat, True, 64, True)
        rig.water(False)
        sample("dry-again", 110, heat, False, 0, True)
        rig.fuel(False)
        sample("off", 30, 0, False, 0, True)
    finally:
        try:
            try:
                rig.water(False)
            finally:
                rig.fuel(False)
        finally:
            require("The game is running" in cmd("tick unfreeze"), "Cannot resume server")
    return ledger


def run(client, server, evidence, z):
    require(all((p / mc.MARKER).is_file() for p in (client, server)), "Disposable McBotty runs only")
    name = mc.client_user(client)
    require(name, "Prepare the QA client with --user")
    require(rcon.properties(server).get("level-type", "").endswith(":flat"), "Use a flat world")
    require(not evidence.exists(), "Use a new evidence directory")
    evidence.mkdir(parents=True)
    session = ui.Session(client, evidence, name)
    remote = rcon.Rcon.for_server(server)
    cmd = remote.command
    try:
        require(session.state()["player"]["name"] == name and not session.screen_class()
                and re.search(rf"There are 1 .*: {re.escape(name)}\s*$", cmd("list")), "Expected one QA player, no screen")
        require("Industry • normal " in cmd("coppermine difficulty"), "Use Normal")
        require("Test passed" in cmd(f"execute if entity @a[name={name},gamemode=survival]"), "Use survival")
        require("The game is running" in cmd("tick query"), "Unfreeze before setup")
        ledgers = {}
        for x, label in ((5, "kindled"), (12, "seething"), (19, "twin")):
            stand = (x - 3.2, -60, z - 5.9)
            yaw, pitch = look(stand, (x + .3, -57.9, z - 1.2))
            require("Teleport" in cmd(f"tp {name} {xyz(stand)} {yaw} {pitch}"), "Cannot reach line")
            session.act("approach", "settle", 16)
            rig = Line(cmd, x, z, label == "twin")
            rig.assemble()
            session.act("view", "settle", 10)
            session.act("hide", "raw-key", "key.keyboard.f1", "click")
            try:
                ledgers[label] = measure(rig, label, label == "seething", session)
            finally:
                session.act("show", "raw-key", "key.keyboard.f1", "click")
        for label, rows in ledgers.items():
            (evidence / f"{label}.json").write_text(json.dumps(rows, indent=2) + "\n", encoding="utf-8")
    finally:
        remote.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for option in ("game-dir", "server", "evidence"):
        parser.add_argument("--" + option, type=Path, required=True)
    parser.add_argument("--z", type=int, default=9, choices=(9, 25, 41, 57, 73))
    args = parser.parse_args()
    run(args.game_dir, args.server, args.evidence, args.z)
