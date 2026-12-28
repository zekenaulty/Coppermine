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
    row=record(case,case)
    require_view(row,case=case,menu="closed",loose="",free=0,other="-")
    enter()
    if case=="worn":
        click_button("Equipped item")
        time.sleep(.5)
        require_view(record("worn.target"),tool="-",mat="-",hand="-",other="-")
    else:
        slot(30 if case=="hotbar" else 3,shift=True)
        require_view(record(case+".tool"),tool="gear.0.320.0.0",mat="-",other="-",hand="-",free=1)
    if case in ("two","late","worn"):
        slot(4,shift=True)
    else:
        slot(4)
        slot(1,button=1)
        slot(4)
    time.sleep(.75)
    quote=record(case+".quote")
    expect(quote,case,case in ("merge","two","late","worn"))
    require(trace.is_file(),"missing client observer")
    return quote


def expect(row,case,bulk):
    require_view(row,status=2,tool="-" if case=="worn" else "gear.0.320.0.0",mat="copper_block.1",
                 cost="1/1" if bulk else "1/0",change="8/1" if bulk else "8/0",
                 preview="gear.1.344.1.0/"+("gear.4.391.4.0" if bulk else "-"),
                 hand="-",other="-",loose="")


def finish(case):
    close()
    row=record(case+".closed")
    require_view(row,menu="closed",other="-",loose="")
    return row


def refuse(case):
    pre=record(case+".pre")
    expect(pre,case,False)
    require_view(pre,free=1)
    slot(2,shift=True)
    after=record(case+".refused")
    expect(after,case,False)
    require_view(after,stock=pre["stock"],free=1,dirt=pre["dirt"])
    return after


def one():
    begin("one")
    refuse("one")
    row=finish("one")
    require_view(row,free=0,dirt=34*64)
    require("gear.0.320.0.0" in row["stock"] and "copper_block.2" in row["stock"],"returned inputs")


def restart():
    before=record("stop.before")
    require_view(before,menu="closed",case="one",other="-",free=0,loose="",dirt=34*64)
    require("gear.0.320.0.0" in before["stock"] and "copper_block.2" in before["stock"],"stock")
    require("Unmarked chunk" in cmd("forceload remove 805 325"),"release")
    require("Saved the game" in cmd("save-all"),"save")
    require(r.stop(timeout=200),"shutdown")
    print("Stopped with both inputs")


def returned():
    before=[line for line in (root/"server.rows").read_text().splitlines() if line.startswith("stop.before ")]
    require(len(before)==1,"stop")
    after=record("restart.after")
    require(after==dict(token.split("=",1) for token in before[0].split()[4:]),"rejoin mismatch")
    record("one.escrow","stow")


def stop():
    require_view(record("done"),menu="closed",case="-",free=36,loose="",stock="",other="-")
    require("Saved the game" in cmd("save-all"),"save")
    require(r.stop(timeout=200),"stop")
    print("Stopped empty")


def bulk(case):
    row=begin(case)
    require_view(row,free=1 if case=="merge" else 2)
    if case=="late":
        slot(6,button=1)
        slot(3)
        time.sleep(.8)
        refuse(case)
        slot(3)
        slot(6)
        time.sleep(.8)
        restored=record("late.restored")
        expect(restored,case,True)
        require_view(restored,free=2)
        require(restored["rev"]!=row["rev"],"reused approval")
    slot(2,shift=True)
    result=record(case+".taken")
    require_view(result,free=0,tool="-",mat="-",hand="-",change="0/0",loose="",other="-")
    require("gear.4.391.4.0" in result["stock"],"result")
    require("copper_ingot.57" in result["stock"] if case=="merge" else "copper_ingot.1" in result["stock"],"change")
    require_view(finish(case),stock=result["stock"])


def single():
    begin("single")
    slot(2)
    row=record("single.cursor")
    require_view(row,tool="-",mat="-",free=0,hand="gear.1.344.1.0",loose="",change="0/0")
    require("copper_ingot.8" in row["stock"],"change")
    # Exchange the piece with half a dirt stack, then merge that dirt into the other half.
    slot(6)
    slot(7)
    row=finish("single")
    require_view(row,dirt=33*64,free=0)
    require("gear.1.344.1.0" in row["stock"] and "copper_ingot.8" in row["stock"],"cursor result")


def worn():
    begin("worn")
    targets=[w for name,w in buttons(s.screen()) if name.startswith("Apply") and w.get("active",True)]
    require(len(targets)==1,"apply")
    button=targets[0]
    press("worn",button["x"]+button["width"]//2,button["y"]+button["height"]//2,shift=True)
    row=record("worn.applied")
    require_view(row,tool="-",mat="-",free=0,dirt=35*64,hand="-",other="-",change="0/0",loose="")
    require("38.gear.4.391.4.0" in row["stock"] and "copper_ingot.1" in row["stock"],"worn result")
    require_view(finish("worn"),stock=row["stock"],loose="")


def hotbar():
    row=begin("hotbar")
    view=s.screen()
    anchor,=[w for name,w in buttons(view) if name=="Placed item"]
    target,=[a for a in view["slots"] if a["menu_index"]==2]
    x=anchor["x"]+target["x"]
    y=anchor["y"]-10+target["y"]
    with contextlib.redirect_stdout(io.StringIO()):
        s.act("hotbar","mouse","move","--x",x,"--y",y)
        s.act("hotbar","settle",3)
        s.act("hotbar","raw-key","key.keyboard.1","click")
    time.sleep(.8)
    after=record("hotbar.refused")
    expect(after,"hotbar",False)
    require_view(after,stock=row["stock"],free=1,dirt=row["dirt"])
    require("before.2.0.SWAP" in trace.read_text(),"number key did not reach result")
    row=finish("hotbar")
    require_view(row,free=0,dirt=34*64)
    require("gear.0.320.0.0" in row["stock"] and "copper_block.2" in row["stock"],"returned inputs")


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
    require_view(record("full.space"),free=1,hand="-",change="8/0")
    row=finish("full")
    require_view(row,loose="",other="-")
    require("gear.0.320.0.0" in row["stock"] and "copper_block.2" in row["stock"],"refused inputs")
