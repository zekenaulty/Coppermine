"""Private quartz settlement. Join the fixture. Start only on the marked seed. Never repeat a mutating command."""
import contextlib
import io
import json
from pathlib import Path
import sys
import time

sys.path.insert(0, str(Path('tools/mcbotty').resolve()))
import ui
import mcbotty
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
require(phase in range(2),"phase")
actor="QA_Edge"
server=Path.cwd()/"runs/qa-server-quartz"
client=Path.cwd()/"runs/qa-client-quartz"
folder=server/"quartz740"
root=Path.cwd()/"observations"
for path in (server,client):
    marker=path/".mcbotty-disposable"
    require(path.resolve(strict=True)==path and marker.is_file() and not marker.is_symlink(),"disposable")
for path in (folder,folder/"permission",folder/"build",server/"server.properties",root,root/"private"):
    require(path.resolve()==path,"redirected fixture")
build=(folder/"build").read_text().strip()
require(build=="candidate" and not Path(".git").exists(),"archive")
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


def shown(s,index):
    return next(t for t in s.screen()["slots"] if t["menu_index"]==index)


def preview(s):
    item=shown(s,2)["item"]
    return "" if item["empty"] else item["id"]


def click(s,index):
    require(s.screen_class().endswith("$Bench"),"screen")
    anchor,=[w for w in s.widgets() if w.get("visible") and mcbotty.label_of(w)=="Placed item"]
    target=shown(s,2)
    x,y=anchor["x"]+target["x"],anchor["y"]+target["y"]-10
    tender=shown(s,1)["item"]
    require(shown(s,0)["item"]["id"]=="coppermine:clockwork_chestplate" and not tender["empty"],"placed")
    before=preview(s)
    def send(*args):
        with contextlib.redirect_stdout(io.StringIO()):
            s.act(f"result{index}",*args)
    send("mouse","move","--x",x,"--y",y)
    time.sleep(.4)
    if index%2:send("raw-key","key.keyboard.left.shift","down")
    try:
        time.sleep(.45)
        send("mouse","click","--x",x,"--y",y)
        time.sleep(.85)
    finally:
        if index%2:send("raw-key","key.keyboard.left.shift","up")
    time.sleep(.4)
    with (root/f"{phase}.inputs").open("a") as out:
        print(index,"shift" if index%2 else "normal",x,y,tender["id"],tender["count"],
              before or "-",preview(s) or "-",file=out)


def trial():
    require(not any((folder/f"started{n}").exists() for n in range(phase,2)),"already staged")
    require(all((root/f"{n}.json").is_file() for n in range(phase)),"previous disk checks")
    r=authority()
    cmd=r.command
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
    s=session()
    s.wait_for("ready",lambda v: (v.get("screen") or {}).get("class","").endswith(("TitleScreen","JoinMultiplayerScreen")),timeout=600,retry_transport=True)
    with contextlib.redirect_stdout(io.StringIO()):
        s.join_server("127.0.0.1:25780",timeout=180)
    check(r,s)
    def position():
        require("Teleported" in cmd(f"tp {actor} 807.5 102 328.5 180 0"),"arrival")
    def action(name,index):
        result=cmd("quartz740 "+name).strip()
        print(result[:160],flush=True)
        require(result==f"Q740 {name} {phase} {index}",name)
    position()
    time.sleep(5)
    check(r,s)
    if phase==0:
        require("Unmarked chunk" in cmd("forceload remove 805 325"),"release")
    require(not s.screen_class() and s.state()["world"]["dimension"]=="minecraft:overworld","client")
    (folder/"permission").write_text(str(phase))
    action("load",0)
    time.sleep(1.6)
    for i in range(6):
        check(r,s)
        action("open",i)
        wait(lambda:s.screen_class().endswith("$Bench"),30)
        time.sleep(1)
        require((preview(s)=="coppermine:clockwork_chestplate")==bool(phase),"before preview")
        action("seen",i)
        click(s,i)
        require(preview(s)=="","after preview")
        action("finish",i+1)
        wait(lambda:not s.screen_class(),25)
    action("seal",6)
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
        inv=player["Inventory"]
        require(len(inv)==len({s["Slot"] for s in inv}) and all(s["id"] in (
            "coppermine:clockwork_chestplate","minecraft:quartz","minecraft:quartz_block",
            "coppermine:compressed_quartz_1","minecraft:netherite_ingot") for s in inv),"unrelated inventory")
        saved=dict(phase=phase,health=player["Health"],inventory=inv)
    with (root/f"{phase}.json").open("x") as out:
        print(json.dumps(saved,sort_keys=True),file=out)
    print("Disk",phase,saved["health"],len(inv),flush=True)


def quit_client():
    require(not any(rcon.listener(k) for k in (25780,25775)),"server")
    s=session()
    with contextlib.redirect_stdout(io.StringIO()):
        if s.screen_class().endswith("JoinMultiplayerScreen"):
            s.act("exit","raw-key","key.keyboard.escape","click")
        wait(lambda:s.screen_class().endswith("TitleScreen"),25)
        s.click("quit","Quit Game")


if __name__=="__main__":
    if len(sys.argv)==2:
        trial()
        disk()
    else:
        {"close":close,"disk":disk,"quit":quit_client}[sys.argv[2]]()
