"""Extract the measured loadout and input receipts after both disposable processes exit."""
from pathlib import Path
import fcntl,hashlib,json,sys
sys.path.insert(0,"tools/mcbotty")
import rcon,world_files
from reset_source import roster

def require(ok,reason):
    if not ok:
        raise ValueError(reason)

root=Path.cwd()
profile=root/"runs/qa-server-quote2"
world=profile/"world"
src=root/"observations"
require(profile.resolve()==profile and (profile/".mcbotty-disposable").is_file(),"profile")
require(not any(rcon.listener(n) for n in (25774,25775,38774)),"live")
require(rcon.properties(profile)["level-seed"]=="740801","seed")
require(hashlib.sha256((profile/"config/coppermine-server.toml").read_bytes()).hexdigest()=="838f987d5100f287f5a2f7f3fe1a78ad82defca9f3d9fd1405530ed67028c79d","config")
actor="QA_Quote"
pid=roster([actor])[actor]
with (world/"session.lock").open("rb") as lock:
    fcntl.lockf(lock,fcntl.LOCK_SH|fcntl.LOCK_NB)
    require(lock.read()=="☃".encode(),"lock")
    require({f.stem for f in (world/"playerdata").glob("*.dat")}=={pid},"roster")
    require(not world_files.read(world/"data/chunks.dat")["data"]["Forced"],"tickets")
    pl=world_files.read(world/"playerdata"/(pid+".dat"))
    require(pl["Dimension"]=="minecraft:overworld" and pl["playerGameType"]==0 and pl["Health"]==20,"player")
    items=pl["Inventory"]
    for item in items:
        if item["id"]=="minecraft:written_book":
            require(item["components"]["minecraft:custom_data"]["coppermine_copperline_folio"]==1,"folio")
            del item["components"]
    print([(v['Slot'],v['count'],v['id']) for v in items])
    with (src/"saved.json").open("x") as out:
        print(json.dumps(items,indent=2,sort_keys=True),file=out)
with (src/"inputs.jsonl").open("x") as out:
    for x in map(json.loads,(src/"actions.jsonl").read_text().splitlines()):
        if x["step"]!="bench":
            continue
        require(x["cmd"] in {"mouse","key","raw-key"} and x["status"]==200 and x["reply"]["ok"],"action")
        if x["cmd"]=="mouse" and x["request"]["action"]=="move":
            continue
        print(json.dumps({k:x[k] for k in ("action","cmd","request","game_time_before")},sort_keys=True),file=out)
