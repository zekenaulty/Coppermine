"""Private armor measurement. Join the fixture. Start only on the marked seed. Never repeat a mutating command."""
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

import fcntl
import world_files
from reset_source import roster

phase=int(sys.argv[1])
require(phase in range(4),"phase")
actor="QA_Edge"
server=Path.cwd()/"runs/qa-server-wear"
client=Path.cwd()/"runs/qa-client-wear"
folder=server/"wear740"
root=Path.cwd()/"observations"
for path in (server,client):
    marker=path/".mcbotty-disposable"
    require(path.resolve(strict=True)==path and marker.is_file() and not marker.is_symlink(),"disposable")
for path in (folder,folder/"permission",folder/"build",server/"server.properties",root,root/"private"):
    require(path.resolve()==path,"redirected fixture")
build=(folder/"build").read_text()
require(build in ("baseline","candidate") and not Path(".git").exists(),"archive")
cfg=rcon.properties(server)
require(cfg["server-ip"]=="127.0.0.1" and cfg["level-seed"]=="740801" and cfg["level-type"].endswith(":flat")
        and cfg["server-port"]=="25780" and cfg["rcon.port"]=="25775","config")
def session():
    owner(client,wait(lambda:rcon.listener(38780)))
    return ui.Session(client,root/"private",actor)


def authority():
    owner(server,wait(lambda:rcon.server_process(server)))
    r=rcon.Rcon.for_server(server,timeout=150)
    r.wait_ready()
    require("740801" in r.command("seed"),"seed")
    return r


def check(r,s):
    owner(server,rcon.server_process(server))
    owner(client,rcon.listener(38780))
    require(r.command("list").strip().endswith(": "+actor) and s.state()["player"]["name"]==actor,"actor")


def trial(joined=False):
    require(not any((folder/f"started{n}").exists() for n in range(phase,4)),"already staged")
    require(all((root/f"{n}.json").is_file() for n in range(phase)),"previous disk checks")
    r=authority()
    cmd=r.command
    if joined:
        require(phase>0,"fresh staging cannot resume")
        s=session()
        check(r,s)
    else:
        require(cmd("list").startswith("There are 0 of a max of "),"roster")
    cmd("difficulty normal")
    require("Normal" in cmd("difficulty"),"difficulty")
    if phase==0:
        for rule in ("doMobSpawning","doWeatherCycle","doDaylightCycle","naturalRegeneration"):
            cmd("gamerule "+rule+" false")
        cmd("time set noon")
        cmd("gamerule randomTickSpeed 0")
        require("Marked chunk" in cmd("forceload add 805 325"),"ticket")
        wait(lambda:"Test passed" in cmd("execute if loaded 802 102 322"),90)
        require("Successfully filled" in cmd("fill 800 101 320 815 101 335 minecraft:stone keep"),"floor")
    require("false" in cmd("gamerule naturalRegeneration"),"regeneration")
    print("Ready",build,phase,flush=True)
    if not joined:
        s=session()
        s.wait_for("ready",lambda v: (v.get("screen") or {}).get("class","").endswith(("TitleScreen","JoinMultiplayerScreen")),timeout=600,retry_transport=True)
        with contextlib.redirect_stdout(io.StringIO()):
            s.join_server("127.0.0.1:25780",timeout=180)
    check(r,s)
    def position():
        require("Teleported" in cmd(f"tp {actor} 807.5 102 328.5 180 0"),"arrival")
    def action(name,index):
        result=cmd("wear740 "+name).strip()
        print(result[:160],flush=True)
        require(result==f"W740 {name} {phase} {index}",name)
    position()
    time.sleep(5)
    check(r,s)
    if phase==0:
        require("Unmarked chunk" in cmd("forceload remove 805 325"),"release")
    require(not s.screen_class() and s.state()["world"]["dimension"]=="minecraft:overworld","client")
    (folder/"permission").write_text(f"{build} {phase}")
    action("load",0)
    time.sleep(1.6)
    if phase:
        for i in range(3):
            check(r,s)
            action("hit",i)
            time.sleep(2)
            action("check",i)
            position()
            if phase==2:
                action("repair",i)
                time.sleep(1.6)
                action("fixed",i)
            action("next",(i+1)%3)
            time.sleep(1.6)
    action("seal",0)
    close()


def close():
    require((folder/f"{phase}.rows").read_text().splitlines()[-1].startswith("seal "),"incomplete")
    r=authority()
    s=session()
    check(r,s)
    require("No force loaded chunks" in r.command("forceload query"),"ticket")
    wait(lambda:"minecraft:overworld"==s.state()["world"]["dimension"] and not s.screen_class(),30)
    with contextlib.redirect_stdout(io.StringIO()):
        s.disconnect()
    wait(lambda:r.command("list").startswith("There are 0 of a max of "),60)
    owner(server,rcon.server_process(server))
    require("Saved the game" in r.command("save-all flush"),"save")
    require(r.stop(timeout=180),"shutdown")
    print("Stopped",s.screen_class(),flush=True)


def disk():
    require(not any(rcon.listener(k) for k in (25780,25775)),"running")
    world=server/"world"
    pid=roster([actor])[actor]
    require({f.stem for f in (world/"playerdata").glob("*.dat")}=={pid},"actor")
    with (world/"session.lock").open("rb") as lock:
        fcntl.lockf(lock,fcntl.LOCK_SH|fcntl.LOCK_NB)
        require(lock.read()=="☃".encode(),"lock")
        player=world_files.read(world/"playerdata"/(pid+".dat"))
        require(player["Dimension"]=="minecraft:overworld" and player["playerGameType"]==0,"mode")
        require(not world_files.read(world/"data/chunks.dat")["data"]["Forced"],"tickets")
        inventory={s["Slot"]:s for s in player["Inventory"]}
        require(len(player["Inventory"])==3 and set(inventory)=={9,10,102},"custody")
        pieces=[inventory[k] for k in (102,9,10)]
        require(all(s["id"]=="coppermine:clockwork_chestplate" for s in pieces),"type")
        saved=dict(phase=phase,health=player["Health"],pieces=pieces)
    with (root/f"{phase}.json").open("x") as out:
        print(json.dumps(saved,sort_keys=True),file=out)
    print("Disk",phase,saved["health"],[s["components"]["minecraft:damage"] for s in pieces],flush=True)


def quit_client():
    require(not any(rcon.listener(k) for k in (25780,25775)),"server")
    s=session()
    with contextlib.redirect_stdout(io.StringIO()):
        if s.screen_class().endswith("JoinMultiplayerScreen"):
            s.act("exit","raw-key","key.keyboard.escape","click")
        wait(lambda:s.screen_class().endswith("TitleScreen"),25)
        s.click("quit","Quit Game")


if __name__=="__main__":
    if len(sys.argv)==2 or sys.argv[2]=="resume_before_load":
        trial(len(sys.argv)>2)
        disk()
    else:
        {"close":close,"disk":disk,"quit":quit_client}[sys.argv[2]]()
