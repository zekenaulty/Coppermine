"""After a successful, clean launcher exit, inspect one marked fixture without writing any game file."""
import fcntl
import uuid

from history_live import actor, folder, json, phase, rcon, require, root, server
import world_files
from reset_source import roster


def identifier(words):
    return str(uuid.UUID(bytes=b"".join(n.to_bytes(4,"big",signed=True) for n in words)))


def inspect():
    require(not any(rcon.listener(port) for port in (25790,25791)),"running")
    world=server/"world"
    require(world.resolve(strict=True)==world,"world")
    pid=roster([actor])[actor]
    require((folder/"actor").read_text()==pid and {f.stem for f in (world/"playerdata").glob("*.dat")}=={pid},"roster")
    with (world/"session.lock").open("rb") as lock:
        fcntl.lockf(lock,fcntl.LOCK_SH|fcntl.LOCK_NB)
        require(lock.read()=="☃".encode(),"lock")
        p=world_files.read(world/"playerdata"/(pid+".dat"))
        require(identifier(p["UUID"])==pid and p["Dimension"]=="minecraft:overworld" and p["playerGameType"]==0,"actor")
        require(not world_files.read(world/"data/chunks.dat")["data"]["Forced"],"ticket")
        slots={s["Slot"]:s for s in p["Inventory"]}
        require(len(slots)==len(p["Inventory"]),"slot collision")
        money={"minecraft:diamond":0,"minecraft:iron_ingot":0}
        cases=("unpaid","iron","steel","prepaid","direct","both","legacy")
        pieces={}
        ids=set()
        for i,label in enumerate(cases):
            entry=slots.pop(9+i)
            entry.pop("Slot")
            require(entry["id"]=="coppermine:clockwork_chestplate" and entry.get("count",1)==1,"chest")
            ident=identifier(entry["components"]["minecraft:custom_data"]["CopperEquipment"]["Id"])
            require(ident!=pid and ident not in ids,"identity")
            ids.add(ident)
            pieces[label]=entry
        for i,stack in slots.items():
            require(0<=i<36 and stack["id"] in money and not stack.get("components"),"unexpected item")
            money[stack["id"]]+=stack.get("count",1)
        require(money=={"minecraft:iron_ingot":18,"minecraft:diamond":8},"change")
    return dict(gear=pieces,change=money,players=1,tickets=0)


if __name__=="__main__":
    snapshot=inspect()
    root.mkdir(parents=True,exist_ok=True)
    if phase=="C":
        require(snapshot==json.loads((root/"B.json").read_text()),"second reload")
    with (root/(phase+".rows")).open("x") as f:
        f.write((folder/(phase+".rows")).read_text())
    with (root/(phase+".json")).open("x") as f:
        print(json.dumps(snapshot,sort_keys=True,indent=2),file=f)
    print(phase,"one player, seven unique pieces",snapshot["change"],"no tickets")
