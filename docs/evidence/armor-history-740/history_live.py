"""Historical armor measurement. Join the fixture. Start only on the marked seed. Never repeat a mutating command."""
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

import mcbotty
phase=sys.argv[1]
require(phase in ("A","B","C"),"phase")
actor="QA_History"
server=Path.cwd()/"runs/qa-server-history"
client=Path.cwd()/"runs/qa-client-history"
folder=server/"history740"
root=Path.cwd()/"receipts"
for path in (server,client):
    marker=path/".mcbotty-disposable"
    require(path.resolve(strict=True)==path and marker.is_file() and not marker.is_symlink(),"disposable")
for path in (folder,folder/"permission",server/"server.properties",root,root/"private"):
    require(path.resolve()==path,"redirected fixture")
require(folder.is_dir() and (folder/"permission").is_file(),"authorization")
cfg=rcon.properties(server)
require((folder/"permission").read_text().strip()==phase,"authorization")
require(cfg["server-ip"]=="127.0.0.1" and cfg["level-seed"]=="740819" and cfg["level-type"].endswith(":flat")
        and cfg["server-port"]=="25790" and cfg["rcon.port"]=="25791","config")


def session():
    owner(client,wait(lambda:rcon.listener(38790)))
    return ui.Session(client,root/"private",actor)


def authority():
    owner(server,wait(lambda:rcon.server_process(server)))
    r=rcon.Rcon.for_server(server,timeout=150)
    r.wait_ready()
    require("740819" in r.command("seed"),"seed")
    return r


def check(r,s):
    owner(server,rcon.server_process(server))
    owner(client,rcon.listener(38790))
    require(r.command("list").strip().endswith(": "+actor) and s.state()["player"]["name"]==actor,"actor")


def join():
    require(not (folder/(phase+".started")).exists() and not (folder/(phase+".rows")).exists(),"already staged")
    if phase!="A":
        prev="A" if phase=="B" else "B"
        require((root/(prev+".json")).is_file() and (folder/(prev+".rows")).is_file(),"previous stop")
    r=authority()
    cmd=r.command
    require(cmd('list').startswith('There are 0 of a max of '),'roster')
    cmd('difficulty normal')
    for rule in ('doMobSpawning','doWeatherCycle','doDaylightCycle'):cmd('gamerule '+rule+' false')
    cmd("time set noon")
    cmd('gamerule randomTickSpeed 0')
    require('Marked chunk' in cmd('forceload add 805 325'),'ticket')
    wait(lambda:'Test passed' in cmd('execute if loaded 802 102 322'),90)
    if phase=="A":
        require('Successfully filled' in cmd('fill 800 101 320 815 101 335 minecraft:stone keep'),'floor')
    print("Ready",phase,flush=True)
    s=session()
    s.wait_for("ready",lambda v: (v.get("screen") or {}).get("class","").endswith(("TitleScreen","JoinMultiplayerScreen")),timeout=600,retry_transport=True)
    with contextlib.redirect_stdout(io.StringIO()):
        s.join_server("127.0.0.1:25790",timeout=180)
    check(r,s)
    require("Teleported" in cmd(f"tp {actor} 807.5 102 328.5 180 0"),"arrival")
    time.sleep(6)
    check(r,s)
    require("Unmarked chunk" in cmd("forceload remove 805 325"),"ticket release")
    require(not s.screen_class() and s.state()["world"]["dimension"]=="minecraft:overworld","client")
    result=cmd("history740 "+phase).strip()
    print(result[:160],flush=True)
    require(result=="H740 "+phase+" "+str({"A":34,"B":3,"C":0}[phase]),"settlement")
    require((folder/(phase+".rows")).is_file(),"missing receipt")
    time.sleep(2)
    check(r,s)
    wait(lambda:not s.screen_class(),30)
    with contextlib.redirect_stdout(io.StringIO()):
        s.disconnect()
    wait(lambda:cmd("list").startswith("There are 0 of a max of "),60)
    print("Disconnected",s.screen_class(),flush=True)
    owner(server,rcon.server_process(server))
    require("Saved the game" in cmd("save-all"),"save")
    require(r.stop(timeout=180),"stop")
    print("Saved and stopped",phase,flush=True)


if __name__=="__main__":
    join()
