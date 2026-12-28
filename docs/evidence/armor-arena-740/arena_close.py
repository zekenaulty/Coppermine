"""After a recorded arena return, stop this owned server and verify the stopped player's original item identities."""
from arena_join import *
import fcntl,uuid
import world_files
from reset_source import roster


def close():
    r=authority()
    s=session()
    check(r,s)
    row=(folder/"events.rows").read_text().splitlines()[-1]
    require(" return " in row and " pending=0 overworld=true " in row and "changed" not in row,"not returned")
    wait(lambda:"minecraft:overworld"==s.state()["world"]["dimension"] and not s.screen_class(),30)
    check(r,s)
    with contextlib.redirect_stdout(io.StringIO()):
        s.disconnect()
    wait(lambda:r.command("list").startswith("There are 0 of a max of "),60)
    print("Disconnected",s.screen_class(),flush=True)
    owner(server,rcon.server_process(server))
    require("Saved the game" in r.command("save-all"),"save")
    require(r.stop(timeout=180),"stop")
    print("Saved and stopped",flush=True)


def disk():
    require(not any(rcon.listener(k) for k in (25760,25761)),"running")
    world=server/"world"
    pid=roster([actor])[actor]
    require(str(pid)==(folder/"actor").read_text() and {f.stem for f in (world/"playerdata").glob("*.dat")}=={pid},"player")
    with (world/"session.lock").open("rb") as lock:
        fcntl.lockf(lock,fcntl.LOCK_SH|fcntl.LOCK_NB)
        require(lock.read()=="☃".encode(),"lock")
        player=world_files.read(world/"playerdata"/(pid+".dat"))
        require(player["Dimension"]=="minecraft:overworld" and player["playerGameType"]==0,"mode")
        require(not world_files.read(world/"data/chunks.dat")["data"]["Forced"],"tickets")
        records=(folder/"events.rows").read_text().splitlines()
        row=records[-1]
        require(" return " in row,"no return")
        fields=dict(pair.split("=",1) for pair in row.split()[3:])
        pieces=fields["gear"].split(",")
        inv={s["Slot"]:s for s in player["Inventory"]}
        require(len(inv)==len(player["Inventory"]) and len(pieces)==4,"slots")
        saved=[]
        ids=set()
        for i,kind in enumerate(["helmet","chestplate","leggings","boots"]):
            stack=inv[103-i]
            require(stack["id"]=="coppermine:clockwork_"+kind and stack.get("count",1)==1,"gear")
            comp=stack["components"]
            d=comp["minecraft:custom_data"]["CopperEquipment"]
            ident=str(uuid.UUID(bytes=b"".join(n.to_bytes(4,"big",signed=True) for n in d["Id"])))
            require(ident==(folder/("id"+str(i))).read_text() and ident not in ids,"identity")
            ids.add(ident)
            damage,cap,rem,rank,protection,travel,tier,count,fit,ench,worn=map(int,pieces[i].split("/"))
            require(comp.get("minecraft:damage",0)==damage and comp.get("minecraft:max_damage",[220,320,300,260][i])==cap
                    and d.get("WearRemainder",0)==rem and d.get("Protection",0)==protection and d.get("CoreTier",0)==tier
                    and d.get("Units",0)==units==count and not (fit or ench or worn),"equipment state")
            require(d.get("Investments",{})==d.get("MetalBonuses",{}) and sum(d.get("Investments",{}).values())==units,"payments")
            saved.append(dict(damage=damage,max=cap,travel=d.get("Travel",0),protection=protection,core=tier,
                              investments=d.get("Investments",{})))
        require(inv[0]["id"]=="minecraft:netherite_sword" and inv[0].get("components",{}).get("minecraft:damage",0)==int(fields["wear"]),"sword")
        result=dict(gear=saved,unique=len(ids),tickets=0,playerCount=1,health=player["Health"],sword=int(fields["wear"]),
                    items=sorted([s["id"]+"."+str(s.get("count",1)) for s in player["Inventory"] if s["Slot"] not in (0,100,101,102,103)]))
        with (root/"saved.json").open("x") as f:print(json.dumps(result,sort_keys=True),file=f)
        print("Disk verified",name,"slots",len(inv),"health",player["Health"],"wear",[g["damage"] for g in saved],flush=True)


if __name__=="__main__":
    require(sys.argv[2] in ("close","disk"),"phase")
    if sys.argv[2]=="close":close()
    else:disk()
