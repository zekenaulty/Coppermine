"""Drive one fresh arena visit with McBotty. Only the client selects targets and makes movement and attack requests."""
from arena_join import *
import math

ARENA="coppermine:monster_arena"
TYPES={"minecraft:"+n for n in ("zombie","spider","skeleton","husk")}
def invoke(s,path,fields=None):
    code,body=s.bridge.call("POST" if fields is not None else "GET","/control/"+path,fields)
    require(code==200 and body.get("ok",True),"bridge "+path)
    return body

def state(s):
    a=invoke(s,"state?radius=32")
    require(a["player"]["name"]==actor and not a["nearby"]["truncated"],"nearby")
    return a

def visit():
    r=authority()
    s=session()
    check(r,s)
    log=folder/"events.rows"
    text=log.read_text()
    require(text.count(" piece ")==4 and text.count(" stage ")==1 and " entered " not in text and " error " not in text,"stage")
    require(not s.screen_class() and state(s)["world"]["dimension"]=="minecraft:overworld","at home")
    held=False
    entry=time.monotonic()
    with (root/"inputs.rows").open("x") as out:
        def note(*args):
            print(*args,file=out,flush=True)
        def command(action):
            invoke(s,"command",{"command":"coppermine monster arena"+action})
        def key(mapping,action):
            invoke(s,"key",{"mapping":"key."+mapping,"action":action,"exact":False})
        def walk(on):
            nonlocal held
            if on!=held:
                key("forward","down" if on else "up")
                held=on
                note(now,"walk",int(on))
        def target(x,y,z):
            yaw=math.degrees(math.atan2(-x,z))
            pitch=math.degrees(math.atan2(-y,math.hypot(x,z)))
            invoke(s,"look",{"yaw":yaw,"pitch":pitch,"relative":False})
        now=-1
        try:
            command("")
            wait(lambda:" entered " in log.read_text(),45)
            print("Entered",name,flush=True)
            last=-200
            active=False
            exiting=False
            seen=0
            count=0
            stage="start"
            while time.monotonic()-entry<450:
                events=log.read_text().splitlines()
                for event in events[seen:]:
                    if " wave " in event or " clear " in event or " death " in event:
                        print(event.split(" gear=")[0][:152],flush=True)
                    if " spawn " in event:active=True
                    if " clear " in event:
                        active=False
                        if " clear wave=5 " in event:stage="clear5"
                    if " death " in event:stage="defeat"
                    require(" error " not in event,"observation mismatch")
                seen=len(events)
                if " return " in events[-1]:break
                if stage=="defeat" or exiting:
                    walk(False)
                    time.sleep(.15)
                    continue
                if stage=="clear5":
                    walk(False)
                    command(" leave")
                    exiting=True
                    continue
                if not active:
                    walk(False)
                    time.sleep(.18)
                    continue
                view=state(s)
                if view["world"]["dimension"]!=ARENA:
                    walk(False)
                    time.sleep(.15)
                    continue
                now=view["world"]["game_time"]
                p=view["player"]
                threats=[m for m in view["nearby"]["entities"] if m["type"] in TYPES and m["alive"] and m.get("health",0)>0]
                if not threats:
                    walk(False)
                    time.sleep(.14)
                    continue
                mob=min(threats,key=lambda e:sum((e[k]-p[k])**2 for k in ("x","y","z")))
                dx,dy,dz=(mob[k]-p[k] for k in ("x","y","z"))
                d=math.hypot(dx,dz)
                target(dx,dy+(.48 if mob["type"]=="minecraft:spider" else 1.18)-1.62,dz)
                walk(d>2.05)
                count+=1
                if count%8==0:note(now,"pursue",mob["type"],round(d,2))
                if d<3.35 and now-last>=13:
                    after=state(s)
                    hit=after.get("crosshair") or {}
                    stamp=after["world"]["game_time"]
                    if hit.get("type")=="entity" and any(t["entity_id"]==hit.get("entity_id") for t in threats):
                        key("attack","click")
                        last=stamp
                        note(last,"attack",mob["type"],round(d,2))
                time.sleep(.04)
            else:
                walk(False)
                if ARENA==state(s)["world"]["dimension"] and not exiting:command(" leave")
                stage="timeout"
            text=wait(lambda:log.read_text() if " return " in log.read_text() else None,40)
            note(now,"end",stage)
            print(stage,"events",len(text.splitlines()),"strikes",text.count(" strike "),"attempts",text.count(" hit "),flush=True)
            require(stage in ("defeat","clear5") and " pending=0 overworld=true " in text and "changed" not in text,"finish")
        finally:
            invoke(s,"release-all",{})
    wait(lambda:state(s)["world"]["dimension"]=="minecraft:overworld",30)
    check(r,s)


if __name__=="__main__":
    visit()
