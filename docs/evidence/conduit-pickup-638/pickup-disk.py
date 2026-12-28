"""Read the stopped pickup fixture only. No mixed world is loaded or modified."""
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

ROOT = Path("runs/qa-server-pickup")
WORLD = ROOT / "world"
LOG = ROOT / "pickup-638"
OUT = Path("receipts")
STAGE = "coppermine:mill_gear_stage"
SLOTS = {"A": (2, 0, {"gift":63,"merge-drop":3,"partial-drop":2}),
         "B": (2, 64, {"merge-drop":3,"partial-drop":1}),
         "C": (2, 68, {}), "D": (2, 68, {})}


def identity(words):
    return str(uuid.UUID(bytes=b"".join(n.to_bytes(4,"big",signed=True) for n in words)))


def trace(name):
    return (LOG/name).read_text().strip()


def counted(stack):
    require(stack["id"]==STAGE and not stack.get("components"),"nonplain stack")
    value=stack.get("count",1)
    require(0 < value <= 64,"invalid stack count")
    return value


def disk(phase):
    require((ROOT/".mcbotty-disposable").is_file() and (LOG/"permission").is_file(),"missing marker")
    cfg=rcon.properties(ROOT)
    require(cfg["level-seed"]=="638723" and cfg["server-ip"]=="127.0.0.1"
            and cfg["server-port"]=="25678" and cfg["rcon.port"]=="25679","wrong server")
    require(not any(rcon.listener(port) for port in (25678,25679)),"running server")
    with (WORLD/"session.lock").open("rb") as lock:
        fcntl.lockf(lock,fcntl.LOCK_SH|fcntl.LOCK_NB)
        require(lock.read()=="☃".encode(),"session lock")
        check(phase)


def check(phase):
    expectedA,expectedB,entities=SLOTS[phase]
    people=roster(["QA_Smith"] if phase=="A" else ["QA_Smith","QA_Pal"])
    require({path.stem for path in (WORLD/"playerdata").glob("*.dat")}==set(people.values()),"player list")
    require(not list((WORLD/"ftbteams/party").glob("*.snbt")),"party")
    for actor,pid in people.items():
        require(trace("smith" if actor=="QA_Smith" else "pal")==pid,"identity marker")
        player=world_files.read(WORLD/"playerdata"/(pid+".dat"))
        require(identity(player["UUID"])==pid and player["playerGameType"]==0,"wrong actor or mode")
        team=reset_preview.snbt((WORLD/"ftbteams/player"/(pid+".snbt")).read_bytes())
        require(team["id"]==pid and team["type"]=="player" and team["player_name"]==actor,"personal team")
        items=player["Inventory"]
        stages=sorted(counted(s) for s in items if s["id"]==STAGE)
        wanted=[expectedA] if actor=="QA_Smith" else ([64] if expectedB==64 else [4,64])
        require(stages==wanted, "wrong saved stack distribution")
        if actor=="QA_Pal":
            require({i["Slot"] for i in items if 0<=i["Slot"]<=35}==set(range(36)), "vacancy")
            filler,=[i for i in items if i["Slot"]==int(trace("filler"))]
            if phase=="B":
                require(filler["id"]=="minecraft:stone" and filler["count"]==64,"filler")
            else:
                require(counted(filler)==4,"merge slot")
    chunk=world_files.chunk(WORLD/"region",50,20)
    loose=world_files.chunk(WORLD/"entities",50,20)
    require(chunk and loose and loose["Position"]==[50,20],"missing chunk")
    require(not any(t.get("ExtractionStages") or t["id"]=="coppermine:copperline_conduit"
                    for t in chunk["block_entities"]), "installed stock still present")
    expected={trace(k):v for k,v in entities.items()}
    all_ids={trace(k) for k in ("gift","donor","paper","partial-drop","merge-drop","veto-drop","redirect-drop")}
    require(len(all_ids)==7,"duplicate issuance reference")
    actual={}
    paper=0
    for entity in loose["Entities"]:
        if entity["id"]!="minecraft:item":
            continue
        key=identity(entity["UUID"])
        slot=entity["Item"]
        if key==trace("paper"):
            require(slot["id"]=="minecraft:paper" and slot.get("count",1)==1,"paper")
            paper+=1
        elif slot["id"]==STAGE:
            require("Owner" not in entity and key not in actual,"owner or duplicate")
            if key==trace("gift"):
                require(identity(entity["Thrower"])==people["QA_Smith"],"gift thrower")
            else:
                require("Thrower" not in entity,"thrower on release")
            actual[key]=counted(slot)
        else:
            require(key not in all_ids,"incorrect item identity")
    require(paper==1 and actual==expected,"loose records")
    data=world_files.read(WORLD/"level.dat")["Data"]
    forced=world_files.read(WORLD/"data/chunks.dat")["data"]["Forced"]
    require(forced==[],"outstanding forced chunks")
    rows=(OUT/(phase+".rows")).read_text().splitlines()
    for row in rows:
        require(row==trace(row.split()[1]+".ok"),"wrong receipt")
    latest=int(rows[-1].split()[2])
    require(latest<=data["Time"] and chunk["LastUpdate"]<=data["Time"],"world clocks")
    require(expectedA+expectedB+sum(actual.values())==70,"disposition")
    result=dict(phase=phase,world=data["Time"],chunk=chunk["LastUpdate"],last=latest,
                maker=expectedA,buddy=expectedB,drops=entities,paper=paper,forced=len(forced),teams=len(people))
    with (OUT/(phase+".saved")).open("x") as f:
        print(json.dumps(result,sort_keys=True),file=f)
    print(result)


if __name__=="__main__":
    disk(sys.argv[1])
