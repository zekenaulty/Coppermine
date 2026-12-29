"""#813: preview, release and mine in Ocean with Ultimine off and on, then reconnect.

Run from the checkout root with NAME --evidence NEW_DIR. Use matching McBotty disposable folders,
a Hub server and an English client at the title screen prepared with --user. The fixture replaces
the held item and builds a platform high above Ocean. Rerun after a server restart. Inspect the
four preview frames for Shapeless and Mining 3 blocks, and check both logs for login or tick errors.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client as qa  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402

OCEAN = "execute in coppermine:home_ocean run "
DROPS = "@e[type=item,x=100,y=251,z=100,distance=..5]"


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("name")
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    client, server = qa.client_dir(args.name), qa.server_dir(args.name)
    for path in (client, server):
        require((path / qa.MARKER).is_file(), f"Missing disposable marker in {path}")
    player = qa.client_user(client)
    require(player and rcon.server_process(server), "Need --user and a running loopback QA server")
    cmd = rcon.Rcon.for_server(server).command
    address = "127.0.0.1:" + rcon.properties(server)["server-port"]
    options = (client / "options.txt").read_text(encoding="utf-8")
    key = re.search(r"^key_key\.ftbultimine:(key\.keyboard\.[^\s:]+)$", options, re.M)
    require(key, "Bind Ultimine to a keyboard key first")
    args.evidence.mkdir(parents=True, exist_ok=False)
    session = ui.Session(client, args.evidence, player)
    require(not session.status().get("in_world"), "Start at the title screen")
    session.join_server(address)
    require(session.disconnects == 0 and cmd("list").strip().endswith(": " + player), "Need one clean login")

    def ocean(command):
        return cmd(OCEAN + command).strip()

    def stock(block):
        # A fresh Omni-Tool can route the drops directly to the starter Work Belt.
        bag = cmd(f"clear {player} {block} 0")
        found = re.search(r"Found (\d+)", bag)
        require(found or "No items" in bag, bag)
        belt = cmd('data get entity ' + player + ' Inventory[{id:"coppermine:work_belt"}]'
                   '.components."minecraft:custom_data".Stock[{Type:{id:"minecraft:' + block + '"}}].Quantity')
        quantity = re.search(r"entity data: (\d+)", belt)
        return [int(found[1]) if found else 0, int(quantity[1]) if quantity else 0]

    def snapshot(block, tool):
        require("failed" in ocean(f"execute if entity {DROPS}"), "Loose items on the test platform")
        item = cmd(f"data get entity {player} SelectedItem")
        require(tool in item, "Unexpected tool or lost connection")
        damage = re.search(r'"minecraft:damage": (\d+)', item)
        cells = []
        for x in (99, 100, 101):
            if "passed" in ocean(f"execute if block {x} 251 100 {block}"):
                cells.append("X")
            else:
                require("passed" in ocean(f"execute if block {x} 251 100 air"), "Unexpected block")
                cells.append(".")
        return {"cells": "".join(cells), "damage": int(damage[1]) if damage else 0, "bag_belt": stock(block)}

    def activate(state):
        session.act("ultimine", "raw-key", key[1], state)
        time.sleep(0.8)

    def mine(tool, block, enabled):
        cmd(f"effect give {player} saturation 1 10 true")
        ocean(f"tp {player} 100.5 251 97.5 0 20")
        ocean(f"fill 99 251 100 101 251 100 {block}")
        cmd(f"item replace entity {player} weapon.mainhand with {tool}")
        time.sleep(1)
        hit = session.state()["crosshair"]
        require([hit.get(k) for k in ("id", "x", "y", "z")] == ["minecraft:" + block, 100, 251, 100], hit)
        before = snapshot(block, tool)
        require(before["cells"] == "XXX" and before["damage"] == 0, before)
        name = tool.split(":")[1] + "-" + block
        try:
            if enabled:
                activate("down")
                session.frame(name, settle=4)
                require(snapshot(block, tool) == before, "Changed during preview")
                activate("up")
                require(snapshot(block, tool) == before, "Changed at release")
                activate("down")
            session.act("mine", "key", "key.attack", "down")
            for _ in range(95):
                if "passed" in ocean("execute if block 100 251 100 air"):
                    break
                time.sleep(0.05)
        finally:
            session.act("stop", "key", "key.attack", "up")
            if enabled:
                activate("up")
        time.sleep(0.7)
        ocean(f"execute as {DROPS} run tp @s {player}")
        time.sleep(0.8)
        after = snapshot(block, tool)
        row = dict(tool=tool, block=block, ultimine=enabled, before=before, after=after)
        with (args.evidence / "trials.jsonl").open("a", encoding="utf-8") as output:
            print(json.dumps(row), file=output)
        n = 3 if enabled else 1
        require(after["cells"] == ("..." if enabled else "X.X") and after["damage"] == n, row)
        require(sum(after["bag_belt"]) - sum(before["bag_belt"]) == n, row)
        require(session.status().get("in_world"), row)

    cmd(f"gamemode creative {player}")
    ocean("forceload add 94 94 106 105")
    try:
        for _ in range(120):
            result = ocean("fill 94 250 94 106 250 105 smooth_stone")
            if "filled" in result:
                break
            time.sleep(0.25)
        else:
            raise SystemExit(result)
        ocean(f"tp {player} 100.5 251 97.5 0 45")
        cmd(f"gamemode survival {player}")
        cmd("time set day")
        cmd("weather clear")
        session.wait_for("Ocean", lambda status: status.get("in_world") and
                         (session.state().get("crosshair") or {}).get("id") == "minecraft:smooth_stone", timeout=60)
        require("coppermine:home_ocean" in cmd(f"data get entity {player} Dimension"), "Missing Ocean")
        require("entity data: 0" in cmd(f"data get entity {player} playerGameType"), "Expected Survival")
        time.sleep(11)  # Let join and game mode messages fade before capturing the overlay.
        for tool in ("coppermine:omni_tool", "minecraft:iron_axe"):
            for block in ("oak_fence", "oak_planks"):
                for enabled in (False, True):
                    mine(tool, block, enabled)
        saved = [stock("oak_fence"), snapshot("oak_planks", "minecraft:iron_axe")]
        session.disconnect()
        session.join_server(address)
        require(session.disconnects == 0 and saved == [stock("oak_fence"), snapshot("oak_planks", "minecraft:iron_axe")],
                "Reconnect changed stock, blocks or tool")
        print("Eight breaks and reconnect passed. Review the four selection frames and logs.", saved)
    finally:
        ocean("forceload remove 94 94 106 105")


if __name__ == "__main__":
    main()
