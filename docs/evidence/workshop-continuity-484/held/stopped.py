"""Summarize final player stock after recovery_stop verification and clean launcher exit."""
import json
import os
from pathlib import Path

import rcon
import recovery_stop
import world_files


def audit(server):
    world = server / "world"
    if (server.name != "qa-server-f250s" or not (server / ".mcbotty-disposable").is_file()
            or rcon.properties(server)["level-seed"] != "484"
            or not recovery_stop.released(world / "session.lock")):
        raise ValueError("expected stopped disposable f250s world")
    player, = (world / "playerdata").glob("*.dat")
    saved = world_files.read(player)
    attachments = saved["neoforge:attachments"]
    cursor = attachments.get("coppermine:workshop_cursor")
    slots = saved["Inventory"]
    held, = [s for s in slots if s["Slot"] == 0]
    worn, = [s for rack in attachments["curios:inventory"]["Curios"]
             for s in rack["StacksHandler"]["Stacks"].get("Items", [])
             if s["id"] == "coppermine:work_belt"]
    loose = [s for s in slots if s["Slot"] not in (0,94)]
    mirrors = [s for s in slots if s["Slot"] == 94]
    if mirrors and mirrors != [{**worn, "Slot": 94}]:
        raise ValueError("different worn mirror")
    if any(s["id"] != "coppermine:work_belt" or s["count"] != 1 for s in (worn,held)):
        raise ValueError("unexpected belt")
    return dict(held=held["components"]["minecraft:custom_data"],
                worn=worn["components"]["minecraft:custom_data"],
                loose=loose, recovery=cursor, mirrors=len(mirrors))


if __name__ == "__main__":
    print(json.dumps(audit(Path(os.environ["S"]))))
