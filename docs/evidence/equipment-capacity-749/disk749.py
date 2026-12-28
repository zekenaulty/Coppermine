"""Read the stopped native fixture only. No mixed world is loaded or modified."""
import fcntl
import json
from pathlib import Path
import sys
import uuid
sys.path.insert(0,str(Path("tools/mcbotty").resolve()))
import rcon
import world_files
import reset_preview
from reset_source import require, roster

ROOT = Path("runs/qa-server-quote")
WORLD = ROOT / "world"
LOG = ROOT / "native-740"
OUT = Path("receipts")
CHEST = "coppermine:clockwork_chestplate"
INGOT = "minecraft:copper_ingot"
BLOCK = "minecraft:copper_block"
STOCK={"one":(0,320,BLOCK,2),"merge":(4,391,INGOT,57),"two":(4,391,INGOT,1),"late":(4,391,INGOT,1),
       "full":(0,320,BLOCK,2),"hotbar":(0,320,BLOCK,2),"worn":(4,391,INGOT,1),"single":(1,344,INGOT,8)}


def identity(words):
    return str(uuid.UUID(bytes=b"".join(n.to_bytes(4,"big",signed=True) for n in words)))


def trace(name):
    return (LOG/name).read_text().strip()


def disk():
    require((ROOT/".mcbotty-disposable").is_file() and (LOG/"permission").is_file(),"missing marker")
    cfg=rcon.properties(ROOT)
    require(cfg["level-seed"]=="740750" and cfg["server-ip"]=="127.0.0.1"
            and cfg["server-port"]=="25750" and cfg["rcon.port"]=="25751","wrong server")
    require(not any(rcon.listener(port) for port in (25750,25751)),"running server")
    with (WORLD/"session.lock").open("rb") as lock:
        fcntl.lockf(lock,fcntl.LOCK_SH|fcntl.LOCK_NB)
        require(lock.read()=="☃".encode(),"session lock")
        check()


def plain(stack,item,n):
    require(stack["id"]==item and stack.get("count",1)==n and not stack.get("components"),"stock")


def check():
    actor = "QA_Quote"
    pid = roster([actor])[actor]
    require({path.stem for path in (WORLD/"playerdata").glob("*.dat")}=={pid} and trace("actor")==pid,"actor")
    player = world_files.read(WORLD/"playerdata"/(pid+".dat"))
    require(identity(player["UUID"])==pid and player["playerGameType"]==0,"wrong actor or mode")
    team=reset_preview.snbt((WORLD/"ftbteams/player"/(pid+".snbt")).read_bytes())
    require(team["id"]==pid and team["type"]=="player" and team["player_name"]==actor
            and not list((WORLD/"ftbteams/party").glob("*.snbt")),"team")
    chunk=world_files.chunk(WORLD/"region",50,20)
    loose=world_files.chunk(WORLD/"entities",50,20)
    require(chunk and [chunk["xPos"],chunk["zPos"]]==[50,20],"chunk")
    # RegionFile opens with CREATE on a read. An unused region can be empty from first load.
    # Only accept this fixture's pre-setup file, no external stream and no partial header.
    path=WORLD/"entities/r.1.0.mca"
    region=path.read_bytes()
    at=4*(18+20*32)
    require(not (WORLD/"entities/c.50.20.mcc").exists(),"external data")
    if not region:
        require(loose is None and path.stat().st_mtime_ns <= (LOG/"starter").stat().st_mtime_ns,
                "empty region changed during trial")
    else:
        require(len(region)>=8192 and (region[at:at+4]==bytes(4) if loose is None
                else loose["Position"]==[50,20] and not any(e["id"]=="minecraft:item" for e in loose["Entities"])),
                "loose stock")
    boxes={b["x"]-802:b["Items"] for b in chunk["block_entities"]
           if b["id"]=="minecraft:barrel" and (b["y"],b["z"])==(102,321)}
    require(set(boxes)==set(range(9)) and len(boxes[0])==int(trace("starter")),"escrow")
    forced=world_files.read(WORLD/"data/chunks.dat")["data"]["Forced"]
    require(forced==[],"ticket")
    now=world_files.read(WORLD/"level.dat")["Data"]["Time"]
    require(chunk["LastUpdate"]<=now and int((OUT/"server.rows").read_text().splitlines()[-1].split()[3])<=now,"clock")
    if sys.argv[1:]==["before"]:
        require(not any(boxes[i] for i in range(1,9)),"premature escrow")
        inv=player["Inventory"]
        require(len(inv)==36 and {s["Slot"] for s in inv}==set(range(36)),"bag")
        piece,=[s for s in inv if s["id"]==CHEST]
        attrs=piece["components"]
        data=attrs["minecraft:custom_data"]["CopperEquipment"]
        require(piece.get("count",1)==1 and identity(data["Id"])==trace("one.id")
                and data.get("Units",0)==0 and not data.get("Investments") and not data.get("MetalBonuses")
                and attrs.get("minecraft:max_damage",320)==320 and not attrs.get("minecraft:damage",0),"piece")
        block,=[s for s in inv if s["id"]==BLOCK]
        plain(block,BLOCK,2)
        for s in inv:
            if s is not block and s is not piece: plain(s,"minecraft:dirt",64)
        record=dict(world=now,chunk=chunk["LastUpdate"],unique=1,loose=0,tickets=0,unpaid=True,
                    dirt=34*64,blocks=2,entity_region_bytes=len(region),starter=len(boxes[0]))
        with (OUT/"before.json").open("x") as f:
            print(json.dumps(record,sort_keys=True,indent=2),file=f)
        print(record)
        return
    require(sys.argv[1:]==["after"] and not player["Inventory"],"unexpected player stock or phase")
    seen=set()
    result={}
    for i,(step,(n,cap,item,count)) in enumerate(STOCK.items(),1):
        items=boxes[i]
        require(int(trace(step+".stowed"))==len(items),"stowed")
        piece,=[s for s in items if s["id"]==CHEST]
        require(piece.get("count",1)==1,"piece")
        components=piece["components"]
        data=components["minecraft:custom_data"]["CopperEquipment"]
        key=identity(data["Id"])
        require(key==trace(step+".id") and key not in seen,"identity")
        seen.add(key)
        require(data.get("Units",0)==n and components.get("minecraft:max_damage",320)==cap
                and not components.get("minecraft:damage",0),"units or durability")
        for field in ("Investments","MetalBonuses"):
            require(data.get(field,{})==({item:n} if n else {}),"typed gain")
        wanted={item:count}
        if step in ("merge","single"):
            wanted[BLOCK]=1
        actual={}
        for s in items:
            if s is piece: continue
            require(not s.get("components"),"extra components")
            actual[s["id"]]=actual.get(s["id"],0)+s.get("count",1)
        require(wanted==actual,"wrong stock "+step)
        result[step]=[n,cap,actual]
    record=dict(world=now,chunk=chunk["LastUpdate"],unique=len(seen),loose=0,tickets=0,starter=len(boxes[0]),entity_region_bytes=len(region),stock=result)
    with (OUT/"saved.json").open("x") as f:
        print(json.dumps(record,sort_keys=True,indent=2),file=f)
    print(record)


if __name__=="__main__":
    disk()
