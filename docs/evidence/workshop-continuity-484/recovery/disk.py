"""Player-only reads after normal saves. Entity regions only after verified QA shutdown."""
from pathlib import Path
import os
import json
import sys

import rcon
import recovery_stop
import world_files

SERVER = Path(os.environ["S"])
WORLD = SERVER / "world"
OUT = Path(os.environ["OUT"])
if (SERVER.name != "qa-server-f250s" or not (SERVER / ".mcbotty-disposable").is_file()
        or rcon.properties(SERVER)["level-seed"] != "484"
        or rcon.properties(SERVER)["server-ip"] != "127.0.0.1"):
    raise ValueError("marked solo QA pair only")


def player():
    user, = [u for u in json.loads((SERVER / "usercache.json").read_text()) if u["name"] == "QA_Conductor"]
    saved = world_files.read(WORLD / "playerdata" / (user["uuid"] + ".dat"))
    tags = saved["neoforge:attachments"]
    worn, = [v for rack in tags["curios:inventory"]["Curios"]
             for v in rack["StacksHandler"]["Stacks"].get("Items", [])]
    held, = [v for v in saved["Inventory"] if v["Slot"] == 0]
    if any(v["id"] != "coppermine:work_belt" or v["count"] != 1 for v in (held, worn)):
        raise ValueError("expected two belt hosts")
    mirror = [v for v in saved["Inventory"] if v["Slot"] == 94]
    if mirror and mirror != [dict(worn, Slot=94)]:
        raise ValueError("different mirror")
    return dict(held=held["components"]["minecraft:custom_data"],
                worn=worn["components"]["minecraft:custom_data"],
                loose=[v for v in saved["Inventory"] if v["Slot"] not in (0, 94)],
                recovery=tags.get("coppermine:workshop_cursor"),
                mirrors=len(mirror), pos=saved["Pos"])


def record(label, row):
    with (OUT / (label + ".json")).open("x") as f:
        json.dump(row, f, sort_keys=True)
        f.write("\n")


def stopped():
    if not recovery_stop.released(WORLD / "session.lock"):
        raise RuntimeError("cannot read a live region")
    items = [dict(item=e["Item"], pos=e["Pos"], age=e["Age"]) for x in (-1, 0) for z in (-1, 0)
             for e in (world_files.chunk(WORLD / "entities", x, z) or {}).get("Entities", [])
             if e["id"] == "minecraft:item"]
    return dict(tick=world_files.read(WORLD / "level.dat")["Data"]["Time"], player=player(), items=items)


if __name__ == "__main__":
    data = stopped()
    record(sys.argv[1] + "-stopped", data)
    print("stopped", data["tick"], "recovery", data["player"]["recovery"], "ground", data["items"])
