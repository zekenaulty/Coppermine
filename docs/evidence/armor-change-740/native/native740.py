"""Read both sides. Only the fixture stages stock. Use real screen presses for all bench interactions."""
import contextlib
import io
from pathlib import Path
import time
from join740 import owner, require, wait, ui, rcon
import mcbotty

actor="QA_Quote"
server=Path("runs/qa-server-quote").resolve()
client=Path("runs/qa-client-quote").resolve()
log=server/"native-740"
trace=client/"arrival740/trace.rows"
root=Path("receipts")
for path in (server,client):
    require((path/".mcbotty-disposable").is_file(),"profile")
cfg=rcon.properties(server)
require((log/"permission").is_file() and (trace.parent/"permission").is_file()
        and cfg["server-ip"]=="127.0.0.1" and cfg["level-seed"]=="740750"
        and cfg["server-port"]=="25750" and cfg["rcon.port"]=="25751","config")
owner(server,rcon.server_process(server))
owner(client,rcon.listener(38750))
r=rcon.Rcon.for_server(server,timeout=120)
cmd=r.command
s=ui.Session(client,root/"native-ui",actor)
require("740750" in cmd("seed") and cmd("list").strip().endswith(": "+actor)
        and s.state()["player"]["name"]==actor,"player")


def record(label,action="see"):
    owner(server,rcon.server_process(server))
    require(cmd("list").strip().endswith(": "+actor),"roster")
    row=cmd("native740 "+action).strip()
    print(label,row,flush=True)
    require(row.startswith("N740 "+action+" "),"rejected")
    with (root/"server.rows").open("a") as f:
        print(label,row,file=f)
    return dict(pair.split("=",1) for pair in row.split()[3:])


def press(label,x,y,button=0,shift=False,quick=False):
    owner(client,rcon.listener(38750))
    with contextlib.redirect_stdout(io.StringIO()):
        if shift:
            s.act(label,"raw-key","key.keyboard.left.shift","down")
        try:
            if shift: s.act(label,"settle",2)
            if quick:
                s.act(label,"mouse","move","--x",x,"--y",y)
                s.act(label,"mouse","hold","--x",x,"--y",y,"--button",button)
                if s.held()["held_button"]==button:
                    s.act(label,"mouse","up","--x",x,"--y",y,"--button",button)
            else: s.press(label,x,y,button)
        finally:
            if shift:
                s.act(label,"raw-key","key.keyboard.left.shift","up")
    if not quick: time.sleep(.45)


def buttons(view):
    return [(mcbotty.label_of(w),w) for _,w in mcbotty.walk(view) if w.get("visible",True)]


def summary():
    view=s.screen()
    print(s.screen_class(),[(name[:24],w.get("active")) for name,w in buttons(view) if name and len(name)<50][:30])
    if view.get("class","").endswith("$Bench"):
        print([(slot["menu_index"],slot["item"].get("id"),slot["item"].get("count"))
               for slot in view["slots"] if slot["menu_index"]<14])
    print("trace rows",len(trace.read_text().splitlines()) if trace.is_file() else 0)


def click_button(label):
    options=[w for name,w in buttons(s.screen()) if name==label and w.get("active",True)]
    require(len(options)==1,"widget "+label)
    w=options[0]
    press("nav",w["x"]+w["width"]//2,w["y"]+w["height"]//2)


def open_table():
    require(not s.screen_class(),"expected game")
    hit=s.state().get("crosshair") or {}
    print("aim",str(hit)[:120])
    with contextlib.redirect_stdout(io.StringIO()):
        s.act("table","key","key.use","click")
    time.sleep(1.2)


def enter():
    open_table()
    for _ in range(5):
        if s.screen_class().endswith("$Bench"):
            return
        choices=[name for name,w in buttons(s.screen()) if w.get("active",True)]
        next_label=next((k for k in ("Equipment","More…","Station","S") if k in choices),None)
        require(next_label,"navigation")
        click_button(next_label)
        time.sleep(.3)
    raise ValueError("equipment")


def close():
    require(s.screen_class().endswith("$Bench"),"bench")
    with contextlib.redirect_stdout(io.StringIO()):
        s.act("escape","raw-key","key.keyboard.escape","click")
    time.sleep(.7)
    require(not s.screen_class(),"close")


def slot(i,button=0,shift=False,quick=False):
    view=s.screen()
    require(view.get("class","").endswith("$Bench"),"equipment")
    anchor,=[w for name,w in buttons(view) if name=="Placed item"]
    target,=[a for a in view["slots"] if a["menu_index"]==i]
    x=anchor["x"]-8+target["x"]+8
    y=anchor["y"]-18+target["y"]+8
    print("press",i,button,"shift" if shift else "plain","quick" if quick else "normal",flush=True)
    press(f"slot{i}",x,y,button,shift,quick)


def require_view(row,**pairs):
    for k,v in pairs.items():
        require(row[k]==str(v),"unexpected "+k)


def begin(case):
    require(not s.screen_class(),"starting screen")
    require_view(record(case,""+case),case=case,menu="closed",loose="")
    enter()
    slot(3,shift=True)
    require_view(record(case+".tool"),tool="gear.0.320.0.0",mat="-",other="-",hand="-")
    if case in ("merge","one","full"):
        slot(4)
        slot(1,button=1)
        slot(4)
    else:
        slot(4,shift=True)
    quoted=record(case+".quote")
    require_view(quoted,status=2,tool="gear.0.320.0.0",mat="copper_block.1",cost="1/1",change="8/1",
                 preview="gear.1.344.1.0/gear.4.391.4.0",hand="-",other="-",loose="")
    require(trace.is_file(),"missing client observer")
    return quoted


def finish(case):
    close()
    return record(case+".closed")

def single_result():
    slot(2)
    require_view(record("single.taken"),tool="-",mat="-",hand="gear.1.344.1.0",loose="",change="0/0")
    # The ingots normally use the first empty hotbar address. Re-read a physical vacancy.
    dest=next(a["menu_index"] for a in s.screen()["slots"]
              if 3<=a["menu_index"]<=38 and a["item"]["empty"])
    slot(dest)
    row=finish("single")
    require_view(row,loose="",other="-")
    require("gear.1.344.1.0" in row["stock"] and "copper_ingot.8" in row["stock"],"payment")


def shift_result(case):
    require(case in ("merge","one"),"case")
    row=record(case+".pre")
    require_view(row,free=1,hand="-",change="8/1")
    slot(2,shift=True)
    result=record(case+".taken")
    require_view(result,free=0,tool="-",mat="-",hand="-",change="0/0",loose="copper_ingot.1" if case=="one" else "")
    require("gear.4.391.4.0" in result["stock"] and "copper_block.1" in result["stock"],"stock")
    require("copper_ingot.57" in result["stock"] if case=="merge" else "copper_ingot" not in result["stock"],"change")
    row=finish(case)
    require_view(row,stock=result["stock"],loose=result["loose"])


def full_result():
    # Split an unrelated dirt stack between it and the slot vacated by the chestplate.
    slot(6,button=1)
    slot(3)
    time.sleep(.9)
    row=record("full.blocked")
    require_view(row,free=0,status=43,hand="-",preview="-/-",change="0/0")
    slot(2,shift=True)
    result=record("full.after")
    require_view(result,free=0,status=43,hand="-",tool="gear.0.320.0.0",mat="copper_block.1",loose="")
    slot(3)
    slot(6)
    time.sleep(.9)
    require_view(record("full.space"),free=1,hand="-",change="8/1")
    row=finish("full")
    require_view(row,loose="",other="-")
    require("gear.0.320.0.0" in row["stock"] and "copper_block.2" in row["stock"],"refused inputs")

def swap(case,quick=False):
    # Pick up the quartz block from inventory and exchange it directly with the copper block.
    slot(5,quick=quick)
    slot(1,quick=quick)
    time.sleep(.7)
    row=record(case+".swapped")
    require_view(row,tool="gear.0.320.0.0",mat="quartz_block.1",hand="copper_block.1",loose="",change="3/1")
    slot(5,quick=quick)
    if quick:
        slot(5,quick=True)
        slot(1,quick=True)
        slot(5,quick=True)
        time.sleep(.7)
        require_view(record(case+".back"),mat="copper_block.1",hand="-",change="8/1")
    else:
        slot(2)
        require_view(record(case+".taken"),mat="-",hand="gear.1.320.0.1",change="0/0")
        slot(3)
    return finish(case)


def remove_payment():
    slot(1)
    time.sleep(.7)
    require_view(record("remove.inhand"),hand="copper_block.1",mat="-",preview="-/-",change="0/0")
    slot(4)
    return finish("remove")

def recover():
    start=record("remove.rejoined")
    require_view(start,case="remove",menu="closed",stock="",other="-")
    require(sorted(start["loose"].split(","))==["copper_block.1","gear.0.320.0.0"],"ground")
    require(not s.screen_class(),"screen")
    with contextlib.redirect_stdout(io.StringIO()):
        try:
            s.act("collect","key","key.forward","down")
            s.act("collect","settle",14)
        finally:
            s.act("collect","key","key.forward","up")
    time.sleep(.8)
    end=record("remove.recovered")
    require_view(end,case="remove",menu="closed",free=34,other="-",loose="")
    require("gear.0.320.0.0" in end["stock"] and "copper_block.1" in end["stock"],"recovery")


def reposition():
    require_view(record("quick.before"),menu="closed",case="-",free=36,loose="")
    require("Teleported" in cmd(f"tp {actor} 807.5 102 328.5 180 22"),"reset position")
    time.sleep(1.5)


def stop():
    require_view(record("done"),menu="closed",case="-",free=36,loose="",stock="",other="-")
    require("Unmarked chunk" in cmd("forceload remove 805 325"),"ticket")
    require("Saved the game" in cmd("save-all"),"save")
    require(r.stop(timeout=200),"stop")
    print("Closed")
