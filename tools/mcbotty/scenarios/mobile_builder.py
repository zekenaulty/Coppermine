"""#807 · Survey and print a gabled cabin, fit and assign the worker, then watch it from the ridge.

Use a new, solo McBotty flat seed 807 server and one English Ridge807 client at 1280x720, GUI 2.
The survey source, markers, terrain, powered bench and inputs are staged on the disposable server.
"""
import argparse
from collections import Counter
import json
from pathlib import Path
import sys
import time

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import rcon
import ui
from construction_golem import require, use, wait_for

PLAYER = "Ridge807"
TABLE = "35 -60 131"
DOCK = "35 -60 130"
KILN = "35 -61 131"
LEDGER = f"data get entity {PLAYER} NeoForgeData.PlayerPersisted.CoppermineCopperline.VillageCommissions"
BODY = "@e[type=coppermine:mobile_golem,limit=1]"


def cabin():
    blocks = {}
    for x in range(1, 6):
        for z in range(1, 6):
            if x not in (1, 5) and z not in (1, 5):
                continue
            for y in range(3):
                if (x, z) == (3, 1) and y < 2:
                    continue
                if y == 1 and (x, z) in {(1, 3), (5, 3), (3, 5)}:
                    continue
                blocks[x, y, z] = "stone_bricks" if not y else "oak_planks"
    for x in range(7):
        rise = min(x, 6-x)
        for z in range(7):
            blocks[x, 3+rise, z] = "acacia_planks"
        for z in (1, 5):
            for y in range(3, 3+rise):
                blocks[x, y, z] = "oak_planks"
    return blocks


def aim(cmd, stand, look):
    require("Teleported" in cmd(f"tp {PLAYER} {stand} {look}"), "aim")
    time.sleep(1)


def position(x, z):
    return (x << 38) | (z << 12) | (-60 & 4095)


def stage(cmd):
    require("[807]" in cmd("seed") and "1 of " in cmd("list"), "expected fresh solo seed 807")
    require("Test passed" in cmd(f"execute if entity @a[name={PLAYER},gamemode=survival]"), "Survival")
    aim(cmd, "22.5 -60 120.5", "0 30")
    for pos in (TABLE, DOCK, "21 -60 123"):
        require("Test passed" in cmd(f"execute if block {pos} air"), "use a new fixture")
    for op in ("gamerule doMobSpawning false", "gamerule doDaylightCycle false", "time set 3200",
               "difficulty peaceful", "weather clear", f"clear {PLAYER}",
               f"setblock {TABLE} coppermine:project_table[facing=south]",
               f"setblock {DOCK} coppermine:artisan_golem[facing=north]",
               "fill 32 -61 128 38 -61 132 stone_bricks", "setblock 35 -61 130 create:creative_motor[facing=up]{ScrollValue:128}",
               f'setblock {KILN} coppermine:integrated_kiln{{HeatMode:"FUEL_ONLY"}}',
               "fill 38 -61 129 40 -61 129 dirt_path", "fill 33 -61 126 36 -61 127 coarse_dirt",
               "fill 42 -61 126 44 -61 127 dirt_path", "fill 43 -61 128 43 -61 131 spruce_planks",
               "fill 42 -61 130 44 -61 132 spruce_planks", "setblock 39 -60 132 poppy",
               "setblock 45 -60 127 dandelion", "setblock 37 -60 128 dandelion"):
        cmd(op)
    for i in range(5):
        cmd(f"fill {26+i} {-60+i} 109 {39-i} {-60+i} {122-i} grass_block")
    for x, z, n in ((31, 134, 5), (48, 139, 6), (51, 128, 5), (38, 143, 5), (30, 140, 6), (53, 135, 5)):
        cmd(f"fill {x-2} {n-62} {z-2} {x+2} {n-61} {z+2} oak_leaves[persistent=true]")
        cmd(f"fill {x-1} {n-60} {z-1} {x+1} {n-59} {z+1} oak_leaves[persistent=true]")
        cmd(f"fill {x} -60 {z} {x} {n-61} {z} oak_log")
    for (x, y, z), block in cabin().items():
        cmd(f"setblock {22+x} {-60+y} {124+z} {block}")
    for x in (21, 29):
        for z in (123, 131):
            cmd(f'setblock {x} -60 {z} coppermine:survey_marker{{Links:[{position(50-x,z)}L,{position(x,254-z)}L],'
                'Name:"ridge_cottage",Down:0,Height:7,Auto:0b}')
    cmd(f"setblock 22 -60 123 coppermine:schematic_table{{Anchor:{position(21,123)}L}}")
    stock_table(cmd)


def stock_table(cmd):
    stock = Counter(cabin().values())
    stock["stone_bricks"] -= 4
    stock.update(cobblestone=4, coal=1)
    groups = ",".join(f'{{Slot:{i},Type:{{id:"minecraft:{item}",count:1}},Quantity:{n}}}'
                      for i, (item, n) in enumerate(stock.items()))
    require("Modified block data" in cmd(f"data modify block {TABLE} TableDrawerGroups set value [{groups}]"), "stock")
    print("Staged", dict(stock), flush=True)


def close(s):
    s.act("close", "raw-key", "key.keyboard.escape", "click")
    time.sleep(.6)


def survey(s, cmd, reprint=False):
    aim(cmd, "22.5 -60 120.5", "0 21")
    cmd(f"give {PLAYER} paper")
    cmd(f"give {PLAYER} ink_sac")
    use(s, "survey")
    buttons = ["Blueprints", "Print copy"] if reprint else ["Blueprints", "Save survey", "Save / replace?", "Print copy"]
    for step in buttons:
        s.click("survey", step)
        time.sleep(.5)
    s.frame("survey", 4)
    close(s)
    if s.screen_class():
        close(s)
    aim(cmd, "40.5 -60 125.5", "0 28.3")
    s.act("plan", "key", "key.hotbar.3", "click")
    time.sleep(.5)
    require("construction_blueprint" in cmd(f"data get entity {PLAYER} SelectedItem"), "hold print")
    use(s, "anchor")
    require("PersonalPlot" in cmd(LEDGER), "anchor")
    s.frame("anchored", 4)


def outfit(s, cmd):
    aim(cmd, "33.5 -60 130.5", "-90 36")
    cmd(f"item replace entity {PLAYER} hotbar.0 with coppermine:spring_cell")
    use(s, "artisan")
    s.click("order", "Order")
    s.click("power", "Power and routes")
    for x, y in [(247, 284), (255, 103)]:
        s.act("cell", "mouse", "click", "--x", x, "--y", y)
        time.sleep(.4)
    time.sleep(2)
    s.frame("cell", 4)
    close(s)
    require("spring_cell" in cmd(f"data get block {DOCK} Mobility"), "fit Spring Cell")
    cmd(f"item replace entity {PLAYER} weapon.mainhand with coppermine:companion_rotor")
    time.sleep(.6)
    use(s, "fit")
    require("companion_rotor" in cmd(f"data get block {DOCK} BuilderRotor"), "fit rotor")
    cmd(f"item replace entity {PLAYER} weapon.mainhand with paper")


def observe(s, cmd, evidence):
    # Remove the survey source and give the spectator a hillside outside the target.
    for line in (
            "fill 21 -60 123 29 -54 131 air",
            "fill 32 -60 119 36 -56 121 grass_block",
            "fill 30 -60 143 53 -59 152 grass_block",
            "fill 35 -58 145 49 -56 150 grass_block",
            "fill 39 -55 147 46 -54 149 grass_block",
            "fill 32 -60 137 43 -60 137 oak_fence",
            "fill 45 -60 137 50 -60 137 oak_fence",
            "fill 50 -60 131 50 -60 137 oak_fence",
            "setblock 45 -59 137 lantern",
            "setblock 43 -59 137 lantern",
            "setblock 36 -60 134 dandelion",
            "setblock 39 -60 135 short_grass",
            "setblock 40 -60 135 poppy",
            "setblock 49 -60 132 poppy",
            "setblock 47 -60 131 short_grass",
            "setblock 37 -60 126 short_grass",
            "setblock 38 -60 126 short_grass",
            "setblock 38 -60 124 dandelion",
            "setblock 44 -60 125 poppy",
    ):
        cmd(line)
    aim(cmd, "33.5 -60 130.5", "-90 36")
    cmd(f"item replace entity {PLAYER} weapon.mainhand with paper")
    time.sleep(.6)
    old = cmd("data get block " + DOCK + " Batches")
    batches = int(old.split()[-1].rstrip("L")) if "block data" in old else 0
    s.act("assign", "key", "key.use", "click")
    wait_for(lambda: "Test passed" in cmd("execute if entity " + BODY), "worker missing", 12)
    require("Modified" in cmd("data merge entity " + BODY + " {NoAI:1b}"), "freeze")
    initial = cmd("data get block " + DOCK + " BuilderLoad")
    require("count: 11" in initial and "stone_bricks" in initial, "first trip")
    at = cmd("data get entity " + BODY + " Pos")
    aim(cmd, "34.5 -55 121.5", "-25 20")
    s.act("hillside", "raw-key", "key.keyboard.f1", "click")
    s.frame("frozen", 4)
    time.sleep(6)
    require(at == cmd("data get entity " + BODY + " Pos") and "Test passed" in cmd("execute if block 41 -60 130 air")
            and initial == cmd("data get block " + DOCK + " BuilderLoad"), "frozen builder placed or moved")
    cmd("data get entity " + BODY + " TripTicks")
    # Confine the moving worker at the dock, well outside the valid, empty target.
    cage = ("33 -60 127 37 -57 127", "33 -60 133 37 -57 133", "33 -60 128 33 -57 132",
            "37 -60 128 37 -57 132", "34 -57 128 36 -57 132")
    for bounds in cage:
        cmd("fill " + bounds + " glass")
    cmd("data merge entity " + BODY + " {NoAI:0b}")
    wait_for(lambda: "No route" in cmd("data get block " + DOCK + " ArtisanState"), "route blocker")
    require("Test passed" in cmd("execute if block 41 -60 130 air")
            and "Quantity: 11" in cmd("data get block " + TABLE + " TableDrawerGroups")
            and "Found no elements" in cmd("data get block " + DOCK + " BuilderLoad"), "return paid load")
    s.frame("blocked", 3)
    for bounds in cage:
        cmd("fill " + bounds + " air replace glass")
    (evidence / "record").touch()
    start = time.monotonic()
    last = None
    first_placed = False
    while time.monotonic() - start < 300:
        status = cmd("data get block " + DOCK + " Mobility.Status")
        if not first_placed and "Test passed" in cmd("execute if block 41 -60 130 stone_bricks"):
            print("First empty target now holds one stone brick block", flush=True)
            first_placed = True
        if status != last:
            print(round(time.monotonic() - start, 1), status.strip(), flush=True)
            cmd("data get entity " + BODY + " Pos")
            cmd("data get block " + DOCK + " BuilderLoad")
            cmd("data get block " + TABLE + " TableDrawerGroups")
            cmd("data get block " + DOCK + " Batches")
            cmd("data get block " + KILN + " Items")
            last = status
        if "Found no elements" in cmd(LEDGER + ".PersonalPlot.Ground") and "Test passed" not in cmd("execute if entity " + BODY):
            time.sleep(3)
            (evidence / "finish").touch()
            s.frame("complete", 4)
            require(first_placed, "first target missing")
            verify(cmd, batches + 1)
            return
        time.sleep(.8)
    raise SystemExit("construction did not finish")


def verify(cmd, batches=1):
    require("Found no elements" in cmd(LEDGER + ".PersonalPlot.Ground"), "unfinished survey")
    require("Test passed" not in cmd("execute if entity " + BODY), "still away")
    require("Found no elements" in cmd("data get block " + DOCK + " BuilderLoad"), "unspent load")
    require("Quantity" not in cmd("data get block " + TABLE + " TableDrawerGroups"), "unspent stock")
    require(cmd("data get block " + DOCK + " Batches").strip().endswith(f" {batches}L"), "unexpected batches")
    require("count:" not in cmd("data get block " + KILN + " Items"), "kiln remainder")
    expected = cabin()
    for x in range(7):
        for y in range(7):
            for z in range(7):
                block = expected.get((x, y, z), "air")
                line = f"execute if block {40+x} {-60+y} {128+z} {block}"
                require("Test passed" in cmd(line), line)
    print("Verified all 343 cells and empty shipment, drawer and kiln.", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for opt in ("game-dir", "server-dir", "evidence"):
        parser.add_argument("--" + opt, required=True, type=Path)
    parser.add_argument("--steps", nargs="+", default=["stage", "survey", "outfit", "observe"])
    args = parser.parse_args()
    s = ui.Session(args.game_dir, args.evidence, PLAYER)
    server = rcon.Rcon.for_server(args.server_dir)
    port = rcon.properties(args.server_dir)["server-port"]
    server.wait_ready()
    args.evidence.mkdir(parents=True, exist_ok=True)
    s.join_server(f"127.0.0.1:{port}")
    time.sleep(2)

    def cmd(line):
        result = server.command(line)
        with (args.evidence / "world.jsonl").open("a", encoding="utf-8") as log:
            log.write(json.dumps([line, result]) + "\n")
        return result

    for step in args.steps:
        if step == "stage":
            stage(cmd)
        elif step == "survey":
            survey(s, cmd)
        elif step == "outfit":
            outfit(s, cmd)
        elif step == "observe":
            observe(s, cmd, args.evidence)


if __name__ == "__main__":
    main()
