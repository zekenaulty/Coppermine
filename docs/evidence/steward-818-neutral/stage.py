"""Operator only. Run from the pinned checkout at a fresh McBotty title screen."""
import argparse
import contextlib
from pathlib import Path
import re
import sys
import time

TOOLS = Path.cwd() / "tools/mcbotty"
sys.path[:0] = [str(TOOLS), str(TOOLS / "scenarios")]
import construction_golem as construction
from coppermine_client import MARKER, client_dir
from industrial_line import require
from ui import Session

LEDGER = construction.LEDGER.replace(construction.PLAYER, "@s")
HOME, RECEIVER = "41 80 129", "47 80 129"
WEST, SOUTH, EAST = "40 80 129", "41 80 130", "42 80 129"
LINK = "coppermine.omni_golem_link"


def note(message):
    print(message, file=sys.stderr, flush=True)


def stage(s):
    def act(*args):
        s.act("setup", *args)

    def wait(ticks=4):
        act("settle", ticks)

    def run(*commands):
        for command in commands:
            act("command", command)
            wait(2)

    def read(command):
        mark = s.chat_mark()
        run(command)
        for _ in range(10):
            for line in s.chat_since(mark):
                if " has the following " in line and " data: " in line:
                    return line.split(" data: ", 1)[1]
                if line in ("Test passed", "Test passed, count: 1", "Test failed") or line.startswith("Found no elements matching "):
                    return line
            wait(2)
        raise RuntimeError(f"No usable reply for {command}")

    def key(mapping):
        act("key", "key." + mapping, "click")
        wait()

    def aim(x, z, pitch=20.5):
        run(f"tp @s {x + .5} 80 {z - 2.5} 0 {pitch}")
        wait(5)
        hit = s.state().get("crosshair") or {}
        require((hit.get("x"), hit.get("y"), hit.get("z")) == (x, 80, z), f"Aim at {x} 80 {z}")

    def leave():
        if s.screen_class():
            act("raw-key", "key.keyboard.escape", "click")
            time.sleep(.5)

    def board(action):
        aim(36, 128)
        construction.use(s, "board")
        s.click("commission", action)
        wait(8)
        leave()

    def anchor(x):
        slots = [int(i["slot"]) for i in s.state()["player"]["inventory"]
                 if i.get("id") == "coppermine:construction_blueprint"]
        require(len(slots) == 1 and 0 <= slots[0] < 9, "Expected one hotbar blueprint")
        key(f"hotbar.{slots[0] + 1}")
        aim(x, 133)
        construction.use(s, "anchor")
        wait(10)

    note("Creating new Superflat world")
    s.create_world("818")
    wait(25)
    run("gamerule doMobSpawning false", "gamerule doDaylightCycle false", "time set noon",
        "difficulty peaceful", "weather clear", "tp @s 36.5 85 125.5 0 20.5")
    wait(24)
    run("fill 15 79 112 52 79 146 stone", "tp @s 36.5 80 125.5 0 20.5", "clear @s",
        "setblock 34 80 128 bell", "setblock 36 80 128 coppermine:village_noticeboard",
        'summon villager 35.5 80 128.5 {NoAI:1b,VillagerData:{type:"minecraft:plains",profession:"minecraft:farmer",level:1}}',
        "setblock 38 80 128 coppermine:schematic_table", "setblock 28 84 130 stone")
    for x, gap in ((38, 35), (30, 26)):
        run(f"fill {x-4} 80 133 {x} 80 135 stone_bricks", f"fill {gap} 80 134 {gap+3} 80 134 air")
        for end in (x-4, x):
            for z in (133, 135):
                run(f"setblock {end} 81 {z} oak_fence", f"setblock {end} 82 {z} lantern")
    run("gamemode survival")
    board("Accept")
    anchor(38)
    run("fill 35 80 134 38 80 134 stone_bricks")
    wait(30)
    require(read(LEDGER + ".ActiveProject.Built") == "1b", "Commission incomplete")
    board("Inspect")
    require(read(LEDGER + ".Schematics.walk") == "1b" and "WALK: 1b" in read(LEDGER + ".Paid"),
            "Inspection did not award the design and commission receipt")
    note("Inspected commission and design verified")
    run("clear @s", "give @s paper", "give @s ink_sac")
    aim(38, 128)
    construction.use(s, "schematic")
    s.click("shelf", "Blueprints")
    time.sleep(.9)
    s.click("copy", "Print copy")
    time.sleep(.9)
    leave()
    anchor(30)

    run('setblock 41 80 129 coppermine:project_table[facing=north]{StationModules:[{id:"coppermine:workshop_coordinator",count:1}]}',
        'data merge block 41 80 129 {SupplyReserves:[{Item:{id:"minecraft:stone_bricks",count:1},Stacks:1}],'
        'TableDrawerGroups:[{Slot:0,Type:{id:"minecraft:stone_bricks",count:1},Quantity:64}]}',
        "setblock 40 80 129 coppermine:artisan_golem[facing=east]",
        "setblock 39 80 129 create:creative_motor[facing=east]",
        "setblock 47 80 129 coppermine:project_table[facing=north]",
        "setblock 42 80 129 coppermine:artisan_golem[facing=east]")
    run('data modify block 42 80 129 Mobility set value {Mode:"DELIVER",Phase:"DOCKED",Enabled:0b,'
        'Sample:{id:"minecraft:stone_bricks",count:1}}',
        'data modify block 42 80 129 Mobility.Fittings set value {Size:2,Items:[{Slot:0,id:"coppermine:spring_cell",'
        'count:1,components:{"minecraft:custom_data":{DriveCharge:24000}}}]}')
    key("hotbar.8")
    run("item replace entity @s weapon.mainhand with paper", "item replace entity @s weapon.offhand with brick")
    aim(40, 129, 25)
    construction.use(s, "assign")
    run("item replace entity @s weapon.offhand with air",
        "setblock 40 80 128 lever[face=floor,facing=north,powered=false]",
        "setblock 41 80 130 coppermine:artisan_golem[facing=north]",
        "setblock 41 80 131 create:creative_motor[facing=north]",
        'data modify block 41 80 129 Coordinator set value {Id:[I;818,1,1,1],Next:2L,Orders:[{Station:[I;818,1,1,1],'
        'Order:1L,Version:1L,Target:{id:"minecraft:stone_bricks",count:1},Recipe:"minecraft:stone_bricks",Keep:1b,Quantity:68}]}')
    key("hotbar.3")
    run("item replace entity @s weapon.mainhand with coppermine:omni_tool")
    aim(42, 129, 25)
    # A new Omni-Tool needs its server-issued ID before the key can bind a worker.
    for _ in range(8):
        if '"coppermine:omni_id"' in read("data get entity @s SelectedItem"):
            break
        wait(6)
    else:
        raise RuntimeError("Omni-Tool did not initialize")
    # Binding the same dock is idempotent. Registering a port toggles it, so do that only once.
    for _ in range(3):
        wait(10)
        key(LINK)
        wait(8)
        if "Dock: 11544872620112L" in read("data get entity @s SelectedItem"):
            break
    else:
        raise RuntimeError("Omni-Tool did not bind to the courier")
    aim(47, 129)
    wait(8)
    key(LINK)
    wait(10)
    key("hotbar.7")
    wait(30)
    preflight(read)
    aim(41, 129)
    construction.use(s, "table")
    screen = s.screen()
    require(s.screen_class().endswith("ProjectTableScreen") and (screen["gui_width"], screen["gui_height"]) == (640, 360),
            "Expected the Project Table at GUI size 640 by 360")
    act("mouse", "click", "--x", 385, "--y", 49)
    wait(10)
    require(s.screen_class().endswith("CoordinatorScreen"), "Workshop menu missing")
    s.click("tab", "Trip")
    act("mouse", "move", "--x", 90, "--y", 183)
    wait(12)
    note("Preflight passed. Check the visible figures before handing over the client.")


def preflight(read):
    def block(pos, field=""):
        return read(f"data get block {pos} {field}".rstrip())

    def same(left, left_key, right, right_key):
        def identity(value, key):
            found = re.search(r"\b" + key + r": (\[I;[^\]]+\])", value)
            require(found, "Missing " + key)
            return found[1]
        require(identity(left, left_key) == identity(right, right_key), "Mismatch for " + left_key)

    def check(value, *fields):
        for field in fields:
            require(re.search(re.escape(field) + r"(?![0-9])", value), "Expected " + field)

    def test(condition):
        require(read("execute if " + condition).startswith("Test passed"), "Expected " + condition)

    test("entity @s[gamemode=survival]")
    test(f"block {HOME} coppermine:project_table")
    test(f"block {RECEIVER} coppermine:project_table")
    home, receiver = block(HOME), block(RECEIVER)
    plot = read(LEDGER + ".PersonalPlot")
    job = block(WEST, "ConstructionJob")
    check(plot, 'Design: "walk"', 'Facing: "south"', "Ground: 8246337753168L")
    check(job, "Masonry: 1b", "Mobile: 0b", "Position: 11269994713168L")
    same(job, "ConstructionAssignment", plot, "ConstructionAssignment")
    same(job, "Copy", plot, "Copy")
    same(job, "ConstructionStation", home, "ConstructionStation")
    for x in range(26, 30):
        test(f"block {x} 80 134 air")
    test("block 40 80 128 lever[powered=false]")
    note("Printed copy, assignment, station and four gaps verified")

    for pos, facing in [(WEST, "east"), (SOUTH, "north"), (EAST, "east")]:
        test(f"block {pos} coppermine:artisan_golem[facing={facing}]")
        worker = block(pos)
        check(worker, "Batches: 0L", 'LeaseState: "ACQUIRED"', "LeasedWorkstation: 11269994713168L",
              "Remaining: 0.0f", "Total: 0.0f")
        if pos == WEST:
            check(worker, 'ArtisanState: "Construction · 4 left')
        if pos == SOUTH:
            check(worker, "Supply 4 × Stone")
        require(not any(k in worker for k in ("ArtisanCommitted:", "ArtisanProducts:", "StationJob:")),
                "Pending or committed work")
        if pos != EAST:
            speed = float(block(pos, "Speed").removesuffix("f"))
            require(abs(speed) == 16, f"Unexpected speed at {pos}")
        if pos != WEST:
            require("ConstructionJob:" not in worker, "Unexpected assignment")
    note("Two powered workers at 16 RPM and three idle batch counters verified")

    route = block(EAST, "Mobility")
    check(route, 'Phase: "DOCKED"', 'Mode: "DELIVER"', "Enabled: 0b", 'PortDimension: "minecraft:overworld"',
          'id: "coppermine:spring_cell"', "DriveCharge: 24000", 'id: "minecraft:stone_bricks"')
    require(not re.search(r"\b(Cargo|Trip|VillageOrder|SingleDelivery|Destination):", route), "Active trip or cargo")
    ports = block(EAST, "Mobility.Ports")
    check(ports, 'Face: "north"', 'Pos: 12919262154832L')
    require(ports.count("Pos:") == 1, "Expected a single linked table")
    same(ports, "Receiver", receiver, "CoppermineDeliveryReceiver")
    require(block(RECEIVER, "TableDrawerGroups") == "Found no elements matching TableDrawerGroups",
            "Receiver not empty")
    note("Docked, unladen courier with 24000 DU and one matching receiver verified")

    check(receiver, "Items: []")
    check(home, 'id: "coppermine:workshop_coordinator"', "Items: []")
    orders = block(HOME, "Coordinator")
    check(orders, 'Recipe: "minecraft:stone_bricks"', 'id: "minecraft:stone_bricks"', "Keep: 1b",
          "Quantity: 68", "Paused: 0b")
    require(orders.count("Order:") == 1 and "NextBatch:" not in orders, "Unexpected order or preference")
    reserve, stock = block(HOME, "SupplyReserves"), block(HOME, "TableDrawerGroups")
    check(reserve, 'id: "minecraft:stone_bricks"', "Stacks: 1")
    check(stock, 'id: "minecraft:stone_bricks"', "Slot: 0", "Quantity: 64")
    require(stock.count("Quantity:") == reserve.count("Stacks:") == 1, "Unexpected extra supply or reserve")
    note("Active order, one protected stack and no inputs verified")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("name", help="fresh disposable client name from prepare")
    args = parser.parse_args()
    game = client_dir(args.name)
    require((game / MARKER).is_file() and not any((game / "saves").glob("*")), "Need a new disposable client")
    session = Session(game, game / "qa-818")
    session.wait_for("title", lambda status: (status.get("screen") or {}).get("class", "").endswith("TitleScreen"),
                     timeout=300, retry_transport=True)
    with (game / "qa-818/operator.log").open("x") as log, contextlib.redirect_stdout(log):
        stage(session)
