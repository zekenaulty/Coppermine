"""#781: assign a lit footpath, interrupt a fuel kiln, resume after restart and request inspection.

Use a fresh McBotty flat server (seed 781) and one English Survival client Mason781 at 1280x720, GUI 2.
Start the server and client from the same digest. Run with --phase build, restart the stopped server with
the same digest and run --phase resume. The only setup writes are terrain, a resident, machinery and supplies.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import rcon  # noqa: E402
import ui  # noqa: E402
from industrial_line import require  # noqa: E402

PLAYER = "Mason781"
LEDGER = f"data get entity {PLAYER} NeoForgeData.PlayerPersisted.CoppermineCopperline.VillageCommissions"
TABLE = "41 -59 129"
KILN = "41 -60 129"
WORKER = "41 -59 130"
BOARD = "36 -60 128"


def wait_for(check, message, limit=60):
    start = time.monotonic()
    while not check():
        if time.monotonic() - start > limit:
            raise SystemExit(message)
        time.sleep(.75)


def use(s, step):
    s.act(step, "key", "key.use", "click")
    time.sleep(.8)


def aim(cmd, stand, target):
    require("Teleported" in cmd(f"tp {PLAYER} {stand} {target}"), "aim")
    time.sleep(1)


def board(s, cmd, action):
    aim(cmd, "36.5 -60 125.5", "0 20.5")
    use(s, "board")
    s.frame("board-" + action, 5)
    s.click("commission", action)
    time.sleep(1)
    s.act("leave", "raw-key", "key.keyboard.escape", "click")
    time.sleep(.7)


def setup(s, cmd):
    require("781" in cmd("seed") and "1 of " in cmd("list"), "expected fresh solo seed 781")
    require("Test passed" in cmd(f"execute if entity @a[name={PLAYER},gamemode=survival]"), "Survival builder")
    aim(cmd, "36.5 -60 125.5", "0 20.5")
    for pos in (TABLE, KILN, WORKER, BOARD):
        require("Test passed" in cmd(f"execute if block {pos} air"), "use a new fixture")
    for op in ("gamerule doMobSpawning false", "gamerule doDaylightCycle false", "time set noon",
               "difficulty peaceful", "weather clear", f"clear {PLAYER}",
               "setblock 34 -60 128 bell",
               f"setblock {BOARD} coppermine:village_noticeboard",
               'summon villager 35.5 -60 128.5 {NoAI:1b,VillagerData:{type:"minecraft:plains",profession:"minecraft:farmer",level:1}}',
               "setblock 38 -60 133 oak_planks", "setblock 37 -60 133 oak_planks", "setblock 36 -60 133 oak_planks",
               f'setblock {KILN} coppermine:integrated_kiln{{HeatMode:"FUEL_ONLY"}}',
               f"setblock {TABLE} coppermine:project_table[facing=south]",
               f"setblock {WORKER} coppermine:artisan_golem[facing=north]",
               "setblock 41 -59 131 create:creative_motor[facing=north]"):
        cmd(op)
    groups = ",".join(f'{{Slot:{i},Type:{{id:"minecraft:{item}",count:1}},Quantity:{count}}}'
                      for i, (item, count) in enumerate((("oak_fence", 4), ("lantern", 4), ("cobblestone", 12),
                                                         ("coal", 2))))
    require("Modified block data" in cmd(f"data modify block {TABLE} TableDrawerGroups set value [{groups}]"), "stock")
    time.sleep(1)


def counts(cmd):
    data = cmd(f"data get block {TABLE} TableDrawerGroups")
    groups = re.findall(r'\{[^{}]*Type: \{[^{}]*\}[^{}]*\}', data)
    result = {}
    for group in groups:
        item = re.search(r'id: "minecraft:([^"]+)"', group)[1]
        result[item] = result.get(item, 0) + int(re.search(r'Quantity: (\d+)', group)[1])
    require("following block data" in data or "Found no elements" in data, "stock unavailable")
    require(data.count("Quantity") == len(groups), "unrecognized drawer count")
    return result


def paid(cmd):
    data = cmd(f"data get block {KILN} Items")
    require("following block data" in data, "kiln unavailable")
    return sum(map(int, re.findall(r'count: (\d+)', data)))


def build(s, cmd):
    board(s, cmd, "Accept")
    require('Job: "walk"' in cmd(LEDGER), "expected footpath")
    aim(cmd, "38.5 -60 130.5", "0 20.5")
    s.act("plan", "key", "key.hotbar.1", "click")
    time.sleep(.5)
    require("construction_blueprint" in cmd(f"data get entity {PLAYER} SelectedItem"), "hold plan")
    use(s, "anchor")
    require("ActiveProject" in cmd(LEDGER), "anchor")
    s.frame("anchored", 5)
    cmd(f"item replace entity {PLAYER} weapon.mainhand with paper")
    cmd(f"item replace entity {PLAYER} weapon.offhand with brick")
    aim(cmd, "39.5 -60 130.5", "-90 14")
    wait_for(lambda: s.state().get("crosshair", {}).get("id") == "coppermine:artisan_golem", "aim at the Artisan", 8)
    use(s, "assign")
    require("ConstructionAssignment:" in cmd(f"data get block {WORKER} ConstructionJob"), "assignment")
    s.frame("assigned", 2)
    aim(cmd, "36.5 -60 129.5", "0 6")
    wait_for(lambda: "cobblestone" in cmd(f"data get block {KILN} Items"), "no intake")
    require(counts(cmd) == {"cobblestone": 8, "coal": 1} and paid(cmd) == 4, "first batch")
    require("Modified block data" in cmd(f"data remove block {TABLE} TableDrawerGroups[{{Slot:3}}]"), "remove spare coal")
    require(counts(cmd) == {"cobblestone": 8}, "fuel removal")
    s.frame("in-progress", 2)
    for line in (f"data get block {KILN}", f"data get block {WORKER} ArtisanState", f"data get block {TABLE} TableDrawerGroups"):
        cmd(line)
    cmd("save-all flush")
    cmd("stop")


def resume(s, cmd):
    require("ConstructionAssignment:" in cmd(f"data get block {WORKER} ConstructionJob"), "worker lost its assignment")
    aim(cmd, "36.5 -60 129.5", "0 6")
    s.frame("reconnected", 6)
    wait_for(lambda: "Coal" in cmd(f"data get block {WORKER} ArtisanState"), "expected fuel shortage", 120)
    require(counts(cmd) == {"cobblestone": 8} and paid(cmd) == 0, "first batch after restart")
    time.sleep(2)
    s.frame("missing-fuel", 4)
    require("Modified block data" in cmd(f"data modify block {TABLE} TableDrawerGroups append value "
            '{Slot:6,Type:{id:"minecraft:coal",count:1},Quantity:2}'), "resupply")
    wait_for(lambda: "1b" in cmd(LEDGER + ".ActiveProject.Built"), "footpath did not complete", 150)
    time.sleep(2)
    s.frame("built", 5)
    for y, layers in enumerate((["PPPBB", "BBBBB", "BBBBB"], ["FAAAF", ".AAA.", "FAAAF"], ["LA.AL", ".AAA.", "LAAAL"])):
        blocks = dict(P="oak_planks", B="stone_bricks", F="oak_fence", A="air", L="lantern")
        for z, row in enumerate(layers):
            for x, letter in enumerate(row):
                if letter != ".":
                    pos = f"{38 - x} {-60 + y} {133 + z}"
                    require("Test passed" in cmd(f"execute if block {pos} {blocks[letter]}"), "wrong cell at " + pos)
    for line in (f"data get block {KILN}", f"data get block {WORKER} Batches", f"data get block {TABLE} TableDrawerGroups"):
        cmd(line)
    require("Consumed: 1b" in cmd(LEDGER + ".ActiveProject"), "blueprint was not consumed")
    require(cmd(f"data get block {WORKER} Batches").strip().endswith(" 3L"), "three crafts")
    left = counts(cmd)
    require(set(left) <= {"coal"} and paid(cmd) == 0, "unexpected surplus")
    require("Found no elements" in cmd(f"data get block {WORKER} ConstructionJob"), "worker not released")
    require("Test passed" in cmd("execute positioned 37 -59 132 unless entity @e[type=item,distance=..14]"), "loose items")
    before = s.state()["player"]["xp_total"]
    board(s, cmd, "Inspect")
    s.frame("inspected", 3)
    require("walk: 1b" in cmd(LEDGER + ".Schematics"), "missing completion unlock")
    xp = s.state()["player"]["xp_total"]
    require(xp - before == 384, "inspection XP")
    require("Found no elements" in cmd(LEDGER + ".ActiveProject"), "commission not retired")
    require("WALK: 1b" in cmd(LEDGER + ".Paid"), "missing payment")
    cmd(f"execute as {PLAYER} at @s run coppermine village inspect")
    time.sleep(.5)
    require(s.state()["player"]["xp_total"] == xp and cmd(LEDGER + ".Paid").count("WALK: 1b") == 1,
            "duplicate payment")
    print(f"Verified 40 cells, three crafts, one inspection ({before} to {xp} XP). Drawer {left}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for opt in ("game-dir", "server-dir", "evidence"):
        parser.add_argument("--" + opt, required=True, type=Path)
    parser.add_argument("--phase", choices=["build", "resume"], required=True)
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

    if args.phase == "build":
        setup(s, cmd)
        build(s, cmd)
    else:
        resume(s, cmd)


if __name__ == "__main__":
    main()
