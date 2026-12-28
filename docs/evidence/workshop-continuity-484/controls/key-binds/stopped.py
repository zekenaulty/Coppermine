"""Read the disposable player's saved bindings, worn host and both inventories after clean exit."""
import json
import os
from pathlib import Path

import rcon
import recovery_stop
import world_files


def stopped(client, server):
    world = server / "world"
    if (server.name != "qa-server-f250s" or client.name != "qa-client-f250s"
            or not all((path / ".mcbotty-disposable").is_file() for path in (client, server))
            or rcon.properties(server)["level-seed"] != "484"
            or not recovery_stop.released(world / "session.lock")):
        raise ValueError("expected stopped disposable f250s")
    names = ["key.coppermine.grid_fill", "key.coppermine.belt_store"]
    lines = (client / "options.txt").read_text().splitlines()
    options = dict(line[4:].split(":", 1) for line in lines if line.startswith("key_"))
    players = [world_files.read(p) for p in (world / "playerdata").glob("*.dat")]
    player, = [p for p in players if any(i["id"] == "minecraft:granite" for i in p["Inventory"])]
    tags = player["neoforge:attachments"]
    worn, = [v for rack in tags["curios:inventory"]["Curios"]
             for v in rack["StacksHandler"]["Stacks"].get("Items", [])]
    chunk = world_files.chunk(world / "region", 0, 0)
    placed, = [v for v in chunk["block_entities"] if (v["x"], v["y"], v["z"]) == (10, -60, 3)]
    return dict(keys=[options[name] for name in names], count=len(options),
                worn=worn, bag=player["Inventory"], cursor=tags.get("coppermine:workshop_cursor"),
                block=placed["id"], grid=placed.get("Items", []), stock=placed.get("TableDrawerGroups", []))


if __name__ == "__main__":
    print(json.dumps(stopped(Path(os.environ["C"]), Path(os.environ["S"]))))
