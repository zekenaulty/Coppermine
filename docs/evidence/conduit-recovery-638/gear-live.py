"""Run one gear checkpoint on a fresh, marked QA player and server. Never retry a charge."""
import json
from pathlib import Path
import re
import sys
import time

sys.path.insert(0, str(Path("tools/mcbotty").resolve()))
import ui
import rcon
import world_files

phase, action = sys.argv[1:]
client = Path("runs/qa-client-gear").resolve()
server = Path("runs/qa-server-gear").resolve()
world = server/"world"
name = "QA_Gear"


def require(value, why):
    if not value:
        raise ValueError(why)


def wait(test, timeout=800):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if result := test():
            return result
        time.sleep(2)
    raise TimeoutError("waiting for QA process or player state")


def owner(directory, pid):
    require(pid and Path("/proc", str(pid), "cwd").resolve() == directory, "wrong process")


for path in (client, server):
    require((path/".mcbotty-disposable").is_file(), "missing marker")
cfg = rcon.properties(server)
require((server/"gear-disposable-ok").is_file() and cfg["level-seed"] == "638144"
        and cfg["server-ip"] == "127.0.0.1" and cfg["level-type"].endswith(":flat")
        and cfg["server-port"] == "25638" and cfg["rcon.port"] == "25639", "invalid server")
require(phase in ("install", "recover", "check"), "unknown phase")
expect = phase == "install"
item = "coppermine:mill_gear_stage"
results = Path("gear-evidence")
results.mkdir(exist_ok=True)


def disk():
    require(not rcon.listener(25638) and not rcon.listener(25639), "server still running")
    path, = (world/"playerdata").glob("*.dat")
    player = world_files.read(path)
    chunk = world_files.chunk(world/"region", 50, 20)
    node, = [b for b in chunk["block_entities"] if (b["x"], b["y"], b["z"]) == (810, 102, 332)]
    require(node["id"] == "coppermine:copperline_conduit", "identity")
    hardware = node.get("ExtractionStages", {})
    counts = [0]*33
    counts[3] = 1
    require(hardware == ({"west": counts} if expect else {}), "wrong ledger")
    stage = [s for s in player["Inventory"] if s.get("id") == item]
    require(all(not s.get("components") for s in stage), "changed components")
    count = sum(s.get("count",1) for s in stage)
    require(count == (1 if expect else 2), "player inventory")
    if not expect:
        previous = json.loads((results/"install-disk.json").read_text())
        require(previous["player"] == path.stem, "different QA player")
    result = dict(phase=phase, player=path.stem, inventory=count, installed=int(expect),
                  saved=chunk["LastUpdate"], host=node["id"], digest=Path("digest638").read_text().strip())
    if phase == "check":
        result["stopped"] = world_files.read(world/"level.dat")["Data"]["Time"]
        forced = world_files.read(world/"data/chunks.dat")["data"]["Forced"]
        require(forced == [], "forced chunks retained")
        result["forced"] = len(forced)
    with (results/(phase+"-disk.json")).open("x") as out:
        print(json.dumps(result), file=out)
    print("OK on disk",phase,count,int(expect),chunk["LastUpdate"])


def run():
    require((server/"paid-once").exists() == (not expect), "phase mismatch")
    if phase != "install":
        prev = "install" if phase == "recover" else "recover"
        require((results/(prev+"-disk.json")).is_file(), "verify disk before resuming")
    owner(server,wait(lambda:rcon.server_process(server)))
    r = rcon.Rcon.for_server(server,timeout=180)
    r.wait_ready()
    cmd = r.command
    require(cmd("list").startswith("There are 0 of a max of "), "not empty")
    require("638144" in cmd("seed"), "seed")
    print("Ready",phase)
    if expect:
        cmd("difficulty peaceful")
        cmd("gamerule doMobSpawning false")
        cmd("gamerule randomTickSpeed 0")
    require("Marked chunk" in cmd("forceload add 810 332"), "load ticket")
    wait(lambda:"Test passed" in cmd("execute if loaded 810 102 332"),90)
    if expect:
        for pos in ("810 102 332","809 102 332","810 101 334"):
            require("Test passed" in cmd("execute if block "+pos+" air"), "not empty")
        require("Successfully filled" in cmd("fill 808 101 330 813 101 335 stone keep"), "platform")
    owner(client,wait(lambda:rcon.listener(38638)))
    session = ui.Session(client, results/(phase+"-ui"), name)
    session.wait_for("ready", lambda s: (s.get("screen") or {}).get("class","").rsplit(".",1)[-1]
                     in ("TitleScreen","JoinMultiplayerScreen","DisconnectedScreen"), timeout=800,retry_transport=True)
    print("Client ready")
    session.join_server("127.0.0.1:25638",timeout=720)
    player = wait(lambda:session.state().get("player"),150)
    require(player["name"] == name and cmd("list").strip().endswith(": "+name), "unexpected player")
    print("Joined",phase)
    require("Teleported" in cmd("tp QA_Gear 810.5 102 334.5 180 10"), "arrival")
    time.sleep(5)
    require("QA_Gear" in cmd("list"), "session lost")
    owner(server,rcon.server_process(server))
    owner(client,rcon.listener(38638))
    with (results/(phase+"-live.json")).open("x") as out:
        receipt = cmd("gear638 "+phase).strip()
        print(receipt[:190])
        require(re.fullmatch("GEAR638 "+phase+r" tick=\d+ inventory="+("1 fitted=1 pending=true" if expect
                else "2 fitted=0 pending=false")+" loose=0", receipt), "unexpected receipt")
        require("Unmarked chunk" in cmd("forceload remove 810 332"), "ticket release")
        print(json.dumps(dict(phase=phase,receipt=receipt,removed=True)),file=out,flush=True)
        print("Saving")
        require("Saved the game" in cmd("save-all"),"save")
    print("Stopping cleanly")
    require(r.stop(timeout=200),"stop")
    print("Closed",phase)


if action == "disk":
    disk()
else:
    require(action == "run", "bad action")
    run()
