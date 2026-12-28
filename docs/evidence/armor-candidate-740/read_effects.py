"""Inspect active effects on one marked, stopped, disposable candidate server. No save writes."""
from pathlib import Path
import fcntl
import json
import re
import sys

sys.path.insert(0, str(Path("tools/mcbotty").resolve()))
import rcon
import world_files
from reset_source import roster


def require(ok, reason):
    if not ok:
        raise ValueError(reason)


def read(case):
    require(re.fullmatch(r"[uvw](?:0|4|32|227)", case) is not None, "trial")
    require(not any(rcon.listener(k) for k in (25760,25761)), "server active")
    name = "qa-server-arena" + case
    server = Path.cwd() / "runs" / name
    private = server / "arena740"
    cfg = rcon.properties(server)
    world = server / "world"
    player_id = roster(["QA_Arena"])["QA_Arena"]
    path = world / "playerdata" / (player_id + ".dat")
    for part in (server, private, world, path, world / "session.lock", server / ".mcbotty-disposable"):
        require(part.exists() and part.resolve() == part, "profile path")
    require((server / ".mcbotty-disposable").is_file() and cfg["server-ip"] == "127.0.0.1"
            and cfg["level-seed"] == "740801" and cfg["server-port"] == "25760", "profile")
    require((private / "actor").read_text() == str(player_id)
            and (private / "permission").read_text().strip() == case[1:]
            and {p.name for p in path.parent.glob("*.dat")} == {path.name}, "player")
    require(" return " in (private / "events.rows").read_text().splitlines()[-1], "return")
    with (world / "session.lock").open("rb") as lock:
        fcntl.lockf(lock,fcntl.LOCK_SH|fcntl.LOCK_NB)
        require(lock.read() == "☃".encode(), "lock")
        player = world_files.read(path)
        require(player["Dimension"] == "minecraft:overworld" and player["playerGameType"] == 0, "mode")
        return {"trial": case, "hp": player["Health"], "food": player["foodLevel"],
                "effects": [{"id": e["id"], "amplifier": e.get("amplifier",0), "ticks": e["duration"]}
                            for e in player.get("active_effects",[])]}


if __name__ == "__main__":
    for case in sys.argv[1:]:
        print(json.dumps(read(case),sort_keys=True))
