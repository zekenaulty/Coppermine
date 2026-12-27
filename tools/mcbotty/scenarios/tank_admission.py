"""#692. Compare a refused new tank with the same recovered controller on a live station.

python3 tools/mcbotty/scenarios/tank_admission.py --game-dir runs/qa-client-NAME \
    --server runs/qa-server-NAME --evidence NEW_DIR

Prepare a named client (for example, prepare with --user QA_Tanks). Join a fresh
disposable flat 692 loopback world alone in Survival. Move starter items out of
hotbar slots 1–3, close menus and use English at 1280x720, GUI 2. Supplies two matching
controller payloads by command (one already fitted). Uses real buttons and Shift.
Review both refusal frames for legibility. Use a fresh world for the next run.
"""
import argparse
import json
from pathlib import Path
import re
import sys
import time

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client
import rcon
import ui
from belt_reach import click, named, press, use
from industrial_line import put, read, require
from project_find_memory import close

POS = "40 -60 128"
TANK = "create:fluid_tank"
NAME = """'"Gauge 375"'"""
DATA = ('{Boiler:{ActiveHeat:0,Engines:0,PassiveHeat:0b,Supply:0.0f,Update:0b,Whistles:0},'
        'Height:1,Luminosity:0,Size:1,TankContent:{Fluid:{amount:375,id:"minecraft:water"}},'
        'Window:1b,id:"create:fluid_tank"}')


def run(s, server, log):
    def cmd(line):
        return server.command("execute in minecraft:overworld run " + line).strip()

    def inventory():
        raw = cmd(f"data get entity {s.name} Inventory")
        require("entity data: [" in raw and raw.endswith("]"), "inventory unavailable")
        return raw.split("entity data: ", 1)[1]

    def check(stage):
        plant = read(cmd, POS, "CopperlineRefiner")
        bag = inventory()
        tick = cmd("time query gametime").split()[-1]
        drops = cmd(f"execute positioned {POS} as @e[type=item,distance=..8] run data get entity @s Item")
        print(json.dumps(dict(stage=stage, tick=tick, plant=plant, bag=bag, drops=drops)), file=log, flush=True)
        require('FluidPool: [{amount: 1125, id: "minecraft:water"}]' in plant and not drops, stage)
        return plant, bag

    def button(label, active=True):
        deadline = time.monotonic() + 20
        while time.monotonic() < deadline:
            widget = named(s, label)
            if widget and (active is None or widget["active"] == active):
                return widget
            time.sleep(0.2)
        raise RuntimeError(f"{label} unavailable on {s.screen_class()}")

    require(s.status().get("in_world") and not s.screen_class(), "join first and close menus")
    listing = cmd("list")
    require("There are 1 of " in listing and listing.endswith(": " + s.name), "join alone with the named client")
    require(cmd(f"data get entity {s.name} playerGameType").endswith("data: 0"), "need Survival")
    require(not re.search(r"Slot: [012]b", inventory()), "empty hotbar slots 1–3 first")
    cmd(f"tp {s.name} 40.5 -60 131.5 180 21")
    time.sleep(2)
    installed = ('{id:"create:fluid_tank",count:1,components:{"minecraft:custom_name":' + NAME
                 + ',"minecraft:block_entity_data":' + DATA + '}}')
    put(cmd, POS, 'coppermine:advanced_refinery[facing=south]{CopperlineRefiner:{CopperFluidTanks:2,'
        'FluidPool:[{id:"minecraft:water",amount:1125}],CopperFluidTankItems:[{id:"create:fluid_tank",count:1},'
        + installed + '],SharedTable:{StationModules:[{id:"coppermine:toolmaking_module",count:1}]}}}')
    cmd(f"item replace entity {s.name} hotbar.1 with {TANK}[minecraft:custom_name={NAME},minecraft:block_entity_data={DATA}]")
    cmd(f"item replace entity {s.name} hotbar.2 with {TANK}")
    s.act("select", "key", "key.hotbar.1", "click")
    time.sleep(1)
    require(s.state()["crosshair"].get("id") == "coppermine:advanced_refinery", "check aim")
    use(s)
    button("Fluids", None)
    if not named(s, "+Tank"):
        button("Fluids")
        require(press(s, "Fluids"), "open Fluids")
    install = button("+Tank", False)
    plant, bag = check("before")
    require("Gauge 375" in plant and "Gauge 375" in bag and "CopperFluidTanks: 2" in plant, "setup")
    # Measure from visible controls. The navigation rail shifts the window off centre.
    gauge = (install["x"] - 62 + 38, install["y"] - 2 + 208)
    plain = (gauge[0] + 18, gauge[1])
    click(s, *gauge)
    require(not named(s, "+Tank")["active"] and "Gauge 375" not in inventory(), "accepted full tank")
    s.act("cursor", "mouse", "move", "--x", 307, "--y", 210)
    s.frame("cursor")
    click(s, *gauge)
    require(check("returned") == (plant, bag), "refused item changed")
    click(s, *plain)
    button("+Tank")
    require(press(s, "+Tank"), "fit plain control")
    button("-Tank")
    fitted, paid = check("plain")
    require("CopperFluidTanks: 3" in fitted and "Slot: 2b" not in paid, "plain control")
    require(press(s, "-Tank"), "recover plain")
    restored, returned = check("plain-returned")
    plain_item = '{count: 1, Slot: 0b, id: "create:fluid_tank"}'
    require(restored == plant and plain_item in returned, "prior fitting changed or missing plain return")
    require(press(s, "-Tank"), "recover old fitting")
    button("-Tank", False)
    last, recovered = check("recovered")
    expected = returned.replace("count: 1, Slot: 1b", "count: 2, Slot: 1b")
    require("CopperFluidTanks: 1" in last and "Gauge 375" not in last
            and expected != returned and recovered == expected, "expected two identical gauges and one guarded socket")
    require(press(s, "Station"), "return to station")
    button("More…")
    require(press(s, "More…"), "open More")
    button("Components")
    require(press(s, "Components"), "open Components")
    install = button("Install", False)
    x, y = install["x"] - 178 + 64, install["y"] - 3 + 214
    s.act("aim", "mouse", "move", "--x", x, "--y", y)
    s.act("shift", "raw-key", "key.keyboard.left.shift", "down")
    try:
        click(s, x, y)
        s.frame("shift")
    finally:
        s.act("shift", "raw-key", "key.keyboard.left.shift", "up")
    require(check("shift") == (last, recovered), "refitting changed inventory or pool")
    close(s)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--game-dir", type=Path, required=True)
    parser.add_argument("--server", type=Path, required=True)
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    for path, prefix in ((args.game_dir, "qa-client-"), (args.server, "qa-server-")):
        require(path.name.startswith(prefix) and (path / coppermine_client.MARKER).is_file(),
                "use marked disposable McBotty instances")
    props = rcon.properties(args.server)
    require(props.get("server-ip") == "127.0.0.1" and props.get("level-seed") == "692"
            and props.get("level-type", "").endswith(":flat"), "need loopback flat QA seed 692")
    player = coppermine_client.client_user(args.game_dir)
    require(player and re.fullmatch(r"[a-zA-Z0-9_]{1,16}", player), "need a named QA client")
    args.evidence.mkdir(parents=True, exist_ok=False)
    server = rcon.Rcon.for_server(args.server)
    try:
        with (args.evidence / "station.jsonl").open("x", encoding="utf-8") as log:
            run(ui.Session(args.game_dir, args.evidence, player), server, log)
    finally:
        server.close()


if __name__ == "__main__":
    main()
