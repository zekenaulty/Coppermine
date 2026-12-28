"""Run against the stopped f250s disposable pair after both launchers exit cleanly."""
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
    player, = (world / "playerdata").glob("*.dat")
    saved = world_files.read(player)
    item, = saved["Inventory"]
    if (item["Slot"], item["id"], item["count"]) != (0, "coppermine:work_belt", 1):
        raise ValueError("expected only held belt")
    belt = item["components"]["minecraft:custom_data"]
    chunk = world_files.chunk(world / "region", 0, 0)
    table, = [v for v in chunk["block_entities"] if (v["x"], v["y"], v["z"]) == (6, -60, 3)]
    return dict(belt=belt["BeltId"], held=belt["Stock"], table=table["TableDrawerGroups"],
                cursor=saved["neoforge:attachments"].get("coppermine:workshop_cursor"),
                block=table["id"], grid=table.get("Items", []))


if __name__ == "__main__":
    print(json.dumps(readback(Path(os.environ["S"]))))
