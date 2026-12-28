"""Read only after verified disposable shutdown and clean launcher exits."""
import json
import os
from pathlib import Path

import rcon
import recovery_stop
import world_files


def readback(server):
    world = server / "world"
    if (server.name != "qa-server-f250s" or not (server / ".mcbotty-disposable").is_file()
            or rcon.properties(server)["level-seed"] != "484"
            or not recovery_stop.released(world / "session.lock")):
        raise ValueError("expected stopped disposable f250s")
    players = {}
    for path in (world / "playerdata").glob("*.dat"):
        saved = world_files.read(path)
        inventory = saved["Inventory"]
        key = "a" if any(v["id"] == "coppermine:work_belt" for v in inventory) else "b"
        if key in players:
            raise ValueError("ambiguous inventory")
        tags = saved["neoforge:attachments"]
        worn = [v for rack in tags["curios:inventory"]["Curios"]
                for v in rack["StacksHandler"]["Stacks"].get("Items", [])]
        players[key] = dict(inventory=inventory, cursor=tags.get("coppermine:workshop_cursor"), worn=worn)
    chunk = world_files.chunk(world / "region", 0, 0)
    table, = [v for v in chunk["block_entities"] if (v["x"], v["y"], v["z"]) == (6, -60, 3)]
    return dict(players=players, table=table["TableDrawerGroups"], block=table["id"], grid=table.get("Items", []))


if __name__ == "__main__":
    print(json.dumps(readback(Path(os.environ["S"]))))
