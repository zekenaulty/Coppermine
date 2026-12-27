"""Exercise the unavailable and reloaded conduit screens on a private client and server."""
import json
from pathlib import Path
import sys
import time

sys.path.insert(0, str(Path("tools/mcbotty").resolve()))
import ui
import rcon
import mcbotty

client = Path("runs/qa-client-missing").resolve()
server = Path("runs/qa-server-missing").resolve()
name = "QA_Host"


def require(value, why):
    if not value:
        raise ValueError(why)


def wait(test, timeout=800):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if result := test():
            return result
        time.sleep(2)
    raise TimeoutError("waiting for QA process or player state")


def owner(directory, pid):
    require(pid and Path("/proc", str(pid), "cwd").resolve() == directory, "wrong process")


for path in (client, server):
    require((path/".mcbotty-disposable").is_file(), "missing marker")
cfg = rcon.properties(server)
require((server/"missing-host-ok").is_file() and cfg["level-seed"] == "638145"
        and cfg["server-ip"] == "127.0.0.1" and cfg["level-type"].endswith(":flat")
        and cfg["server-port"] == "25648" and cfg["rcon.port"] == "25649", "invalid server")

results = Path("host-evidence")
results.mkdir()
owner(server,wait(lambda:rcon.server_process(server)))
r = rcon.Rcon.for_server(server,timeout=180)
r.wait_ready()
cmd = r.command
require(cmd("list").startswith("There are 0 of a max of ") and "638145" in cmd("seed"), "unexpected server")
print("Ready")
cmd("difficulty peaceful")
cmd("gamerule doMobSpawning false")
require("Marked chunk" in cmd("forceload add 810 332"), "load ticket")
wait(lambda:"Test passed" in cmd("execute if loaded 810 102 332"),90)
require("Test passed" in cmd("execute if block 810 102 332 air"),"occupied")
require("Successfully filled" in cmd("fill 808 101 330 813 101 335 stone keep"),"platform")
require("Changed the block" in cmd("setblock 810 102 332 coppermine:copperline_conduit keep"),"host")

owner(client,wait(lambda:rcon.listener(38648)))
s = ui.Session(client,results,name)
s.wait_for("ready",lambda st:(st.get("screen") or {}).get("class","").endswith("TitleScreen"),
           timeout=900,retry_transport=True)
s.join_server("127.0.0.1:25648",timeout=720)
require(s.state()["player"]["name"] == name and cmd("list").strip().endswith(": "+name),"unexpected player")
require("Teleported" in cmd("tp QA_Host 810.5 102 334.5 180 29.2"), "arrival")
cmd("item replace entity QA_Host hotbar.0 with coppermine:omni_tool")
time.sleep(6)
s.act("hand","key","key.hotbar.1","click")
time.sleep(1)
print("Joined")
rows = []


def step(label):
    owner(server,rcon.server_process(server))
    owner(client,rcon.listener(38648))
    require(cmd("missing638 "+label).strip()=="HOST638 "+label, label+" refused")


def capture(label, missing):
    wait(lambda:s.screen_class().endswith(".ConduitScreen"),45)
    s.act("hold-"+label, "settle", 12)
    screen = s.screen()
    require(screen["class"].endswith(".ConduitScreen") and not screen["children_truncated"], "incomplete")
    slots = screen["slots"]
    widgets = [w for _,w in mcbotty.walk(screen) if ".ConduitScreen$" in w.get("class","")]
    faces = [w for w in widgets if w["class"].endswith("$FaceButton")]
    row = dict(label=label,menu=screen["container_id"],slots=sum(bool(i["active"]) for i in slots),
               visible=sum(bool(w["visible"]) for w in widgets),active=sum(bool(w["active"]) for w in widgets),
               faces=sum(bool(w["visible"]) for w in faces))
    print(row)
    require(len(faces)==6 and len(slots)==36, "widget or slot count")
    if missing:
        require(not any(row[k] for k in ("visible","active","slots")), "stale controls")
    else:
        require(row["faces"]==6 and row["active"]>0, "loaded controls")
    rows.append(row)
    s.frame(label)
    return faces


def close():
    s.act("close","raw-key","key.keyboard.escape","click")
    wait(lambda:not s.screen_class(),20)
    time.sleep(1)
    step("closed")


step("hide")
face = capture("missing",True)[0]
s.press("inert",face["x"]+8,face["y"]+8)
step("restore")
capture("restored",True)
require(rows[0]["menu"] == rows[1]["menu"], "menu replaced")
close()
s.act("open","key","key.use","click")
capture("reopened",False)
require(rows[2]["menu"] != rows[0]["menu"], "old menu")
seen = []
for i in range(3):
    button, = [w for w in s.widgets() if w.get("visible") and w.get("active")
               and mcbotty.label_of(w).startswith("Whole face:")]
    seen.append(mcbotty.label_of(button))
    if i<2:
        s.press("change"+str(i),button["x"]+8,button["y"]+8)
        time.sleep(1)
print("Face",seen)
require(seen[0]==seen[2] and seen[1]!=seen[0], "round trip")
close()
disconnect = "normal"
try:
    s.disconnect()
except SystemExit as error:
    # The bridge can lose the reply while the client tears down its world. Never send a second click.
    if not str(error).startswith("disconnect: mouse "):
        raise
    s.wait_for("verify disconnect", lambda st: st.get("in_world") is False
               and (st.get("screen") or {}).get("class","").endswith("JoinMultiplayerScreen"),
               timeout=60, retry_transport=True)
    disconnect = "missing bridge reply, checked client and server independently"
    print(error)
wait(lambda:cmd("list").startswith("There are 0 of a max of "),30)
owner(server,rcon.server_process(server))
require("Unmarked chunk" in cmd("forceload remove 810 332"), "ticket")
require(r.stop(timeout=200),"stop")
with (results/"result.json").open("x") as out:
    print(json.dumps(dict(rows=rows,face=seen,disconnect=disconnect,client=Path("client638").read_text(),
                          server=Path("server638").read_text())),file=out)
print("Passed")
