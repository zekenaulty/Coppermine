"""Read the saved marked pair after clean shutdown and extract its input trace."""
import json
import os
from pathlib import Path

import rcon
import recovery_stop
import world_files


def stopped(server, client):
    world = server / "world"
    if (server.name != "qa-server-f250s" or client.name != "qa-client-f250s"
            or not all((p / ".mcbotty-disposable").is_file() for p in (client, server))
            or rcon.properties(server)["level-seed"] != "484"
            or not recovery_stop.released(world / "session.lock")):
        raise ValueError("expected stopped disposable pair")
    players = [world_files.read(path) for path in (world / "playerdata").glob("*.dat")]
    player, = [p for p in players if any(item.get("components", {}).get("minecraft:custom_data", {})
                                        .get("BeltId") == [484, 11, 250, 2] for item in p["Inventory"])]
    tags = player["neoforge:attachments"]
    worn, = [v for rack in tags["curios:inventory"]["Curios"]
             for v in rack["StacksHandler"]["Stacks"].get("Items", [])]
    chunk = world_files.chunk(world / "region", 0, -1)
    block, = [v for v in chunk["block_entities"] if (v["x"], v["y"], v["z"]) == (10, -60, -4)]
    placed = dict(grid=block.get("Items", []), guide=block["PinnedPlan"]["Items"], stock=block["TableDrawerGroups"])
    traces = [line.split("INVENTORY INPUT (#250) remote ", 1)[1]
              for line in (client / "logs/latest.log").read_text().splitlines()
              if "INVENTORY INPUT (#250) remote " in line]
    return dict(worn=worn, bag=player["Inventory"], cursor=tags.get("coppermine:workshop_cursor"),
                block=block["id"], placed=placed, traces=traces)


if __name__ == "__main__":
    print(json.dumps(stopped(Path(os.environ["S"]), Path(os.environ["C"])), indent=2))
