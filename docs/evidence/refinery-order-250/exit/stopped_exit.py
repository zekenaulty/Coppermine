"""Read the marked #250 exit fixture after a verified stop and clean launcher exit."""
import json
import os
from pathlib import Path

import rcon
import recovery_stop
import world_files
from cases import CASES, inventory, station


def audit(server):
    world = server / "world"
    if (server.name != "qa-server-f250s" or not (server / ".mcbotty-disposable").is_file()
            or rcon.properties(server)["level-seed"] != "484"
            or not recovery_stop.released(world / "session.lock")):
        raise ValueError("expected stopped disposable f250s world")
    player, = (world / "playerdata").glob("*.dat")
    saved = world_files.read(player)
    cursor = saved.get("neoforge:attachments", {}).get("coppermine:workshop_cursor")
    if cursor or inventory(saved["Inventory"]):
        raise ValueError("unexpected player stock")

    def block(x):
        region = world_files.chunk(world / "region", x // 16, 8)
        tile, = [b for b in region["block_entities"] if (b["x"], b["y"], b["z"]) == (x, -60, 128)]
        return tile

    rows = []
    for index in range(len(CASES)):
        x = 18 + index * 4
        a, b = [station(block(i)["CopperlineRefiner"]) for i in (x, x+1)]
        chest = block(x-1)
        if chest["id"] != "minecraft:chest":
            raise ValueError("missing receipt chest")
        receipt = [[t["id"], t["count"]] for t in chest.get("Items", [])]
        rows.append(dict(x=x, a=a, b=b, receipt=receipt))
    return dict(bag={}, cursor=None, sites=rows)


if __name__ == "__main__":
    print(json.dumps(audit(Path(os.environ["S"]))))
