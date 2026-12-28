"""Private arena observer. Join the fixture. Start only on the marked seed. Never repeat a mutating command."""
import contextlib
import io
import json
from pathlib import Path
import sys
import time

sys.path.insert(0, str(Path('tools/mcbotty').resolve()))
import ui
import rcon

def require(ok, why):
    if not ok:
        raise ValueError(why)

def wait(test, timeout=800):
    until=time.monotonic()+timeout
    while time.monotonic()<until:
        if value:=test():
            return value
        time.sleep(2)
    raise TimeoutError("readiness")

def owner(root,pid):
    require(pid and Path('/proc',str(pid),'cwd').resolve()==root,'unrelated process')

import re
import mcbotty
name=sys.argv[1]
require(re.fullmatch(r"[a-z][0-9]{1,2}",name),"name")
actor="QA_Arena"
server=Path("runs/qa-server-arena"+name).resolve()
client=Path("runs/qa-client-arena").resolve()
folder=server/"arena740"
root=Path("receipts")/name
for path in (server,client):
    require((path/".mcbotty-disposable").is_file() and not path.is_symlink(),"disposable")
cfg=rcon.properties(server)
units=int((folder/"permission").read_text().strip())
require(cfg["server-ip"]=="127.0.0.1" and cfg["level-seed"]=="740801" and cfg["level-type"].endswith(":flat")
        and cfg["server-port"]=="25760" and cfg["rcon.port"]=="25761" and units in (0,4,10,32),"config")


def session():
    owner(client,wait(lambda:rcon.listener(38760)))
    return ui.Session(client,root/"private",actor)


def authority():
    owner(server,wait(lambda:rcon.server_process(server)))
    r=rcon.Rcon.for_server(server,timeout=150)
    r.wait_ready()
    require("740801" in r.command("seed"),"seed")
    return r


def check(r,s):
    owner(server,rcon.server_process(server))
    owner(client,rcon.listener(38760))
    require(r.command("list").strip().endswith(": "+actor) and s.state()["player"]["name"]==actor,"actor")


def join():
    require(not (folder/"events.rows").exists(),"already staged")
    r=authority()
    cmd=r.command
    require(cmd('list').startswith('There are 0 of a max of '),'roster')
    cmd('difficulty normal')
    for rule in ('doMobSpawning','doWeatherCycle','doDaylightCycle'):cmd('gamerule '+rule+' false')
    cmd("time set noon")
    cmd('gamerule randomTickSpeed 0')
    require('Marked chunk' in cmd('forceload add 805 325'),'ticket')
    wait(lambda:'Test passed' in cmd('execute if loaded 802 102 322'),90)
    require('Successfully filled' in cmd('fill 800 101 320 815 101 335 minecraft:stone keep'),'floor')
    print("Ready",name,units,flush=True)
    s=session()
    s.wait_for("ready",lambda v: (v.get("screen") or {}).get("class","").endswith(("TitleScreen","JoinMultiplayerScreen")),timeout=600,retry_transport=True)
    with contextlib.redirect_stdout(io.StringIO()):
        s.join_server("127.0.0.1:25760",timeout=180)
    check(r,s)
    require("Teleported" in cmd(f"tp {actor} 807.5 102 328.5 180 0"),"arrival")
    time.sleep(6)
    check(r,s)
    result=cmd("arena740 set"+str(units)).strip()
    print(result[:170],flush=True)
    require(result=="A740 staged "+str(units),"setup")
    require("Unmarked chunk" in cmd("forceload remove 805 325"),"release")
    time.sleep(2)
    print("Staged",name,units,s.screen_class(),flush=True)


if __name__=="__main__":
    join()
