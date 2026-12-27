"""#673: view a real Foundry batch from the aisle and interrupt the ladle halfway.

Use a fresh McBotty flat server (seed 613) with exactly one disposable Survival
client already joined, English UI, HUD visible, both hands empty. This builds a
fixture, replaces hotbar slots 1–5 and changes the clock and weather. Launch with
--game-dir runs/qa-client-NAME --server-dir runs/qa-server-NAME --player QA_NAME
--evidence NEW_DIR. Add --form for the original button route, --watch for
18 seconds of Pour widget sampling before starting. No frozen ticks.
"""
import argparse
import csv
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import rcon  # noqa: E402
import ui  # noqa: E402
from belt_reach import named, press, use  # noqa: E402
from project_find_memory import close  # noqa: E402


def require(condition, problem):
    if not condition:
        raise RuntimeError(problem)


def run(session, server, player, ledger, button, watch):
    def cmd(command):
        return server.command("execute in minecraft:overworld run " + command).strip()

    def field(path):
        reply = cmd(("data get block 40 -59 40 " + path).rstrip())
        require("following block data: " in reply, reply)
        return reply.split("following block data: ", 1)[1].strip('"')

    def tick():
        return int(cmd("time query gametime").split()[-1])

    def until(test, timeout):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            if test():
                return
            time.sleep(.1)
        raise RuntimeError("Timed out at " + field("Charge"))

    def sample(name):
        before = tick()
        record = field("Charge")
        keys = [re.search(r'\b' + key + r': "?([A-Z\d.]+)', record)[1]
                for key in ("Phase", "Heat", "Travel", "Iron", "Water")]
        ledger.writerow([name, before, *keys, record.count("one_piece_bedplate"), tick()])
        return record

    def pose(x, z, yaw, pitch):
        cmd(f"tp {player} {x}.5 -59 {z}.5 {yaw} {pitch}")
        time.sleep(.8)

    def hud():
        session.act("hud", "raw-key", "key.keyboard.f1", "click")
        time.sleep(.6)

    def touch(x, slot):
        close(session)
        if x == 38:
            pose(35, 40, -90, 24)
        elif x == 42:
            pose(45, 40, 90, 24)
        else:
            pose(40, 43, 180, 22)
        session.act("select", "key", f"key.hotbar.{slot}", "click")
        time.sleep(.5)
        use(session)

    def click(label):
        # The menu can arrive a few ticks before its data slots.
        until(lambda: (named(session, label) or {}).get("active", False), 8)
        if watch and label == "Pour":
            time.sleep(1.6)
            deadline = time.monotonic() + 18
            with (session.bridge.evidence / "widget.csv").open("x", encoding="utf-8", newline="") as out:
                readings = csv.writer(out, lineterminator="\n")
                readings.writerow(("game_time_before", "active"))
                states = []
                while time.monotonic() < deadline:
                    before = session.state()["world"]["game_time"]
                    active = bool((named(session, label) or {}).get("active"))
                    readings.writerow((before, int(active)))
                    states.append(active)
                    time.sleep(.04)
            require(len(states) >= 10 and all(states), f"Pour active on {sum(states)} of {len(states)} reads")
        require(press(session, label), f"{label} became unavailable")

    def frame(name):
        require(not session.screen_class(), "Screen still open")
        sample(name + "-before")
        session.frame(name)
        sample(name + "-after")

    def aisle(name):
        close(session)
        pose(40, 44, 180, 8)
        hud()
        frame(name)

    listing = cmd("list")
    require(listing.startswith("There are 1 of ") and listing.endswith(": " + player), listing)
    require(not session.screen_class(), "Start in the world with no open menu")
    cmd(f"tp {player} 40.5 -59 43.5 180 20")
    time.sleep(2)
    require(cmd("execute if block 40 -59 40 minecraft:air").startswith("Test passed"),
            "Use a fresh flat world, the controller position must be empty")
    for rule in ("doMobSpawning", "doDaylightCycle", "doWeatherCycle"):
        cmd(f"gamerule {rule} false")
    for command in ("time set 4500", "weather clear", "difficulty peaceful", "gamemode survival " + player,
                    "fill 30 -61 29 49 -60 51 polished_andesite", "fill 38 -60 39 42 -59 41 stone_bricks",
                    "setblock 40 -60 40 coppermine:solar_hearth", "setblock 40 -59 39 create:shaft[axis=z]",
                    "setblock 40 -59 41 air", "setblock 40 -59 40 coppermine:industrial_foundry[facing=south]",
                    "setblock 38 -59 40 coppermine:foundry_support", "setblock 42 -59 40 air",
                    "setblock 40 -59 38 create:water_wheel[facing=south]", "fill 39 -60 38 42 -60 38 air",
                    "setblock 39 -60 38 water"):
        cmd(command)
    for index, item in enumerate(("air", "coppermine:bed_mold", "iron_block 4", "water_bucket", "coppermine:omni_tool")):
        cmd(f"item replace entity {player} hotbar.{index} with {item}")
    time.sleep(2)
    touch(40, 1)
    session.frame("plan")
    click("Form")
    time.sleep(.7)
    require("Operator:" not in field(""), "Incomplete machine formed")
    session.frame("refused")
    cmd("setblock 42 -59 40 coppermine:foundry_support")
    aisle("loose")
    hud()
    touch(40, 1 if button else 5)
    if button:
        click("Form")
    require("Operator:" in field(""), "Not formed")
    aisle("formed")
    until(lambda: float(field("DryTurn").rstrip("f")) == 1200, 30)
    hud()
    touch(40, 2)
    touch(38, 3)
    touch(38, 4)
    require(field("Charge.Iron") == "4" and field("Charge.Water") == "1000", "Wrong charge")
    aisle("loaded")
    hud()
    touch(40, 1)
    click("Pour")
    aisle("melting")
    until(lambda: field("Charge.Phase") == "TIP", 85)
    until(lambda: float(field("Charge.Travel").rstrip("f")) >= 900, 25)
    frame("tipping")
    cmd("setblock 40 -61 40 redstone_block")
    time.sleep(1)
    paused = sample("cutoff")
    require('Phase: "TIP"' in paused, "Missed the ladle, retry on a fresh server")
    frame("paused")
    time.sleep(2)
    require(sample("still") == paused, "Charge changed with no heat")
    cmd("setblock 40 -61 40 polished_andesite")
    until(lambda: field("Charge.Phase") == "QUENCH", 25)
    frame("quench")
    until(lambda: field("Charge.Phase") == "IDLE", 15)
    time.sleep(.8)
    frame("ready")
    require(field("Charge").count("one_piece_bedplate") == 1, "Missing the reserved result")
    hud()
    touch(42, 1)
    inventory = cmd("data get entity " + player + " Inventory")
    require(inventory.count("one_piece_bedplate") == 1 and "minecraft:bucket" in inventory
            and "one_piece_bedplate" not in sample("collected") and "bed_mold" in field("Charge"),
            "Check the outlet, retained mold and returned bucket")
    aisle("collected")
    hud()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for arg in ("game-dir", "server-dir", "evidence"):
        parser.add_argument("--" + arg, type=Path, required=True)
    parser.add_argument("--player", required=True)
    parser.add_argument("--form", action="store_true")
    parser.add_argument("--watch", action="store_true")
    args = parser.parse_args()
    require(re.fullmatch(r"[a-zA-Z0-9_]{1,16}", args.player), "Use the exact QA player name")
    for directory, prefix in ((args.game_dir, "qa-client-"), (args.server_dir, "qa-server-")):
        require(directory.name.startswith(prefix) and (directory / ".mcbotty-disposable").is_file(),
                "Use only McBotty disposable instances")
    props = rcon.properties(args.server_dir)
    require(props.get("level-type", "").endswith(":flat") and props.get("level-seed") == "613",
            "Use a fresh flat seed 613 server")
    args.evidence.mkdir(parents=True, exist_ok=False)
    session = ui.Session(args.game_dir, args.evidence, args.player)
    server = rcon.Rcon.for_server(args.server_dir)
    try:
        with (args.evidence / "pour.csv").open("x", encoding="utf-8", newline="") as out:
            ledger = csv.writer(out, lineterminator="\n")
            ledger.writerow("event tick_before phase heat travel iron water plate tick_after".split())
            run(session, server, args.player, ledger, args.form, args.watch)
    finally:
        server.close()


if __name__ == "__main__":
    main()
