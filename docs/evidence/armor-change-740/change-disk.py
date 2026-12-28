"""Read the stopped change fixture only. No mixed world is loaded or modified."""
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

ROOT = Path("runs/qa-server-change")
WORLD = ROOT / "world"
LOG = ROOT / "change-740"
OUT = Path("receipts")
CHEST = "coppermine:clockwork_chestplate"
INGOT = "minecraft:copper_ingot"
BLOCK = "minecraft:copper_block"
# step, paid units, max durability, returned stock (including initial headroom)
STOCK = [("zero",0,320,BLOCK,1),("two",4,391,INGOT,1),("merge",4,391,INGOT,57),
         ("late",0,320,BLOCK,1),("cursor",1,344,INGOT,8),("worn",4,391,INGOT,1),
         ("one",4,391,INGOT,1)]


def identity(words):
    return str(uuid.UUID(bytes=b"".join(n.to_bytes(4,"big",signed=True) for n in words)))


def trace(name):
    return (LOG/name).read_text().strip()


def disk(phase):
    require((ROOT/".mcbotty-disposable").is_file() and (LOG/"permission").is_file(),"missing marker")
    cfg=rcon.properties(ROOT)
    require(cfg["level-seed"]=="740723" and cfg["server-ip"]=="127.0.0.1"
            and cfg["server-port"]=="25740" and cfg["rcon.port"]=="25741","wrong server")
    require(not any(rcon.listener(port) for port in (25740,25741)),"running server")
    with (WORLD/"session.lock").open("rb") as lock:
        fcntl.lockf(lock,fcntl.LOCK_SH|fcntl.LOCK_NB)
        require(lock.read()=="☃".encode(),"session lock")
        check(phase)


def plain(stack,item,n):
    require(stack["id"]==item and stack.get("count",1)==n and not stack.get("components"),"stock")


def check(phase):
    actor = "QA_Change"
    pid = roster([actor])[actor]
    require({path.stem for path in (WORLD/"playerdata").glob("*.dat")}=={pid} and trace("actor")==pid,"actor")
    player = world_files.read(WORLD/"playerdata"/(pid+".dat"))
    require(identity(player["UUID"])==pid and player["playerGameType"]==0,"wrong actor or mode")
    team=reset_preview.snbt((WORLD/"ftbteams/player"/(pid+".snbt")).read_bytes())
    require(team["id"]==pid and team["type"]=="player" and team["player_name"]==actor
            and not list((WORLD/"ftbteams/party").glob("*.snbt")),"team")
    inv = {s["Slot"]:s for s in player["Inventory"]}
    require(set(inv)==set(range(36)) and len(player["Inventory"])==36,"inventory")
    for slot,item in inv.items():
        if slot!=8:
            plain(item,"minecraft:dirt",64)
    chunk=world_files.chunk(WORLD/"region",50,20)
    loose=world_files.chunk(WORLD/"entities",50,20)
    require(chunk and loose and loose["Position"]==[50,20],"missing chunk")
    entities = [e for e in loose["Entities"] if e["id"]=="minecraft:item"]
    require(len(entities)==1 and identity(entities[0]["UUID"])==trace("drop"),"loose entity")
    plain(entities[0]["Item"],INGOT,1)
    boxes = {b["x"]-802:b["Items"] for b in chunk["block_entities"]
             if b["id"]=="minecraft:barrel" and (b["y"],b["z"])==(102,321)}
    require(set(boxes)==set(range(8)) and not boxes[7] and len(boxes[0])==int(trace("starters")),"escrow")
    seen=set()
    spent=0
    returned=0
    for i,(step,n,max_d,item,value) in enumerate(STOCK,1):
        if step=="one":
            piece=inv[8]
            back=entities[0]["Item"]
        else:
            slots = {s["Slot"]:s for s in boxes[i]}
            require(len(boxes[i])==2 and set(slots)=={0,1},"barrel")
            piece,back=slots[0],slots[1]
        plain(back,item,value)
        require(piece["id"]==CHEST and piece.get("count",1)==1,"piece")
        components=piece["components"]
        data=components["minecraft:custom_data"]["CopperEquipment"]
        key=identity(data["Id"])
        require(key==trace(step+".id") and key not in seen,"identity")
        seen.add(key)
        require(data.get("Units",0)==n and components.get("minecraft:max_damage",320)==max_d
                and not components.get("minecraft:damage",0),"units or durability")
        for field in ("Investments","MetalBonuses"):
            require(data.get(field,{})==({INGOT:n} if n else {}),"typed gain")
        charge=sum(1+i//2 for i in range(1,n+1))
        stock=value*(9 if item==BLOCK else 1)-(56 if step=="merge" else 0)
        require(charge+stock==9,"line balance")
        spent+=charge
        returned+=stock
    require(len(seen)==7 and spent+returned==63,"all lines")
    # Keep actual identifiers and full component patches only inside the marked fixture.
    kept=json.dumps([inv,boxes,entities[0]["Item"]],sort_keys=True)
    if phase=="A":
        with (LOG/"stopped").open("x") as f:
            f.write(kept)
    else:
        require(phase=="B" and kept==trace("stopped"),"post-restart contents")
    data=world_files.read(WORLD/"level.dat")["Data"]
    forced=world_files.read(WORLD/"data/chunks.dat")["data"]["Forced"]
    require(forced==[],"outstanding forced chunks")
    rows=(OUT/(phase+".rows")).read_text().splitlines()
    for row in rows:
        require(row==trace(row.split()[1]+".ok"),"wrong receipt")
    latest=int(rows[-1].split()[2])
    require(latest<=data["Time"] and chunk["LastUpdate"]<=data["Time"],"world clocks")
    require([r.split()[1] for r in rows]==(["setup"]+[v[0] for v in STOCK] if phase=="A" else ["reload"]),"steps")
    result=dict(phase=phase,world=data["Time"],chunk=chunk["LastUpdate"],last=latest,
                unique=len(seen),spent=spent,retained=returned,starter=len(boxes[0]),loose=1,gear_slot=8,
                forced=len(forced),teams=1,matched_prior=phase=="B")
    with (OUT/(phase+".saved")).open("x") as f:
        print(json.dumps(result,sort_keys=True),file=f)
    print(result)


if __name__=="__main__":
    disk(sys.argv[1])
