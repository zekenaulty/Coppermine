"""After one recorded hit, stop this owned server and verify the stopped player's original item identities."""
from edge_join import *
import fcntl,uuid
import world_files
from reset_source import roster


def close():
    r=authority()
    s=session()
    check(r,s)
    row=(folder/"events.rows").read_text().splitlines()[-1]
    require(row.startswith("after "),"no hit")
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
    require(not any(rcon.listener(k) for k in (25780,25781)),"running")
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
        require(row.startswith("after "),"no hit")
        pieces=[s.split() for s in records if s.startswith("piece ")]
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
            _,slot,rank,tier,fe,cu,au,count,cap,*_=pieces[i]
            ledger={"minecraft:"+m+"_ingot":int(n) for m,n in (("iron",fe),("copper",cu),("gold",au)) if int(n)}
            require(i==int(slot) and int(rank)==12 and d["Protection"]>=2304 and d["Units"]==int(count)
                    and comp["minecraft:damage"]==int(row.split()[2+i]) and comp["minecraft:max_damage"]==int(cap)
                    and d.get("CoreTier",0)==int(tier) and not d.get("MetalOffsets"),"state")
            require(d["Investments"]==d["MetalBonuses"]==ledger and sum(ledger.values())==int(count),"ledger")
            saved.append(dict(wear=comp["minecraft:damage"],maximum=int(cap),protection=d["Protection"],
                              core=int(tier),investments=ledger))
        require(len(inv)==4,"extra gear")
        result=dict(gear=saved,unique=len(ids),tickets=0,playerCount=1,health=player["Health"])
        root.mkdir(exist_ok=True,parents=True)
        with (root/"events.rows").open("x") as f:
            f.write((folder/"events.rows").read_text())
        with (root/"saved.json").open("x") as f:print(json.dumps(result,sort_keys=True),file=f)
        print("Disk verified",name,"slots",len(inv),"health",player["Health"],"wear",[g["wear"] for g in saved],flush=True)


if __name__=="__main__":
    require(sys.argv[2] in ("close","disk"),"phase")
    if sys.argv[2]=="close":close()
    else:disk()
