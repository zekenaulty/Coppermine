"""Interrupt an injected 5/3 line at a frozen, non-cycle tick. Run once per phase."""
import json
from pathlib import Path
import runpy
import sys
import time

fixture = runpy.run_path(str(Path(__file__).with_name("line-comparison.py")))
lab = fixture["lab"]
require = lab.require
from rcon import Rcon, properties, server_process
import world_files

p = Path("runs/coppermine-qa-server")
props = properties(p)
require((p/"line-disposable-ok").is_file() and (p/".mcbotty-disposable").is_file(), "markers")
require(props.get("server-ip") == "127.0.0.1" and props.get("level-seed") == "484239"
        and props.get("level-type", "").endswith(":flat"), "need loopback flat QA seed 484239")
phase = sys.argv[1]
expected = 192000


def wait_chunks(trial):
    end = time.monotonic() + 90
    for pos in lab.CHUNKS:
        x,z = pos.split()
        while "Test passed" not in trial.cmd(f"execute if loaded {x} 100 {z}"):
            require(time.monotonic() < end, f"chunk loading timeout: {pos}")
            time.sleep(.25)


def cursors(trial):
    ports = [f"807 100 332", *(f"809 100 {z}" for z in lab.LANES)]
    return [lab.number(lab.read(trial.cmd, pos, "Ports.item.west"), "Cursor", 0) for pos in ports]


def before(trial):
    trial.cmd("difficulty peaceful")
    trial.cmd("gamerule doMobSpawning false")
    trial.cmd("gamerule randomTickSpeed 0")
    trial.cmd("gamerule doWeatherCycle false")
    for pos in lab.CHUNKS:
        trial.check(f"forceload add {pos}", "Marked chunk ")
    wait_chunks(trial)
    trial.check("tick freeze", "The game is frozen")
    trial.deploy()
    trial.install(1)
    trial.install(4)
    trial.name = "restart"
    trial.configure(5,3,"repeat")
    trial.charge(True, expected//2)
    trial.note("seed",tick=trial.tick(),expected=trial.expected,cursors=cursors(trial))
    trial.snapshot("warm",trial.advance(200))
    trial.snapshot("held",trial.advance(413))
    trial.note("hold",tick=trial.tick(),cursors=cursors(trial),flush=trial.cmd("save-all flush"))
    (p/"resume-frozen").touch(exist_ok=False)


def after(trial):
    rows = [json.loads(s) for s in Path("before.jsonl").read_text().splitlines()]
    held, hold = rows[-2:]
    require(held["phase"]=="held" and hold["phase"]=="hold", "no completed checkpoint")
    trial.name,trial.lanes,trial.expected = "restart",4,expected
    wait_chunks(trial)
    require("The game is frozen" in trial.cmd("tick query"), "not frozen on start")
    trial.note("first",tick=trial.tick(),cursors=cursors(trial))
    require(trial.tick()==held["tick"] and cursors(trial)==hold["cursors"], "tick or cursor changed")
    reopened = trial.snapshot("reopened")
    for key in ("delivered","feed","total","machines"):
        require(held[key]==reopened[key], f"changed on load: {key}")
    previous = reopened
    for i in range(2):
        row = trial.snapshot("sample",trial.advance(400))
        trial.note("window",index=i+1,**lab.interval(previous,row))
        previous=row
    for i in range(10):
        if previous["delivered"]==expected:
            break
        previous=trial.snapshot("drain",trial.advance(400))
    require(previous["delivered"]==expected, "failed to drain")
    end = trial.snapshot("settled",trial.advance(80))
    require(end["delivered"]==expected, "late changes")
    trial.note("final",tick=trial.tick(),cursors=cursors(trial))
    for pos in reversed(lab.CHUNKS):
        trial.check(f"forceload remove {pos}","Unmarked chunk ")
    trial.note("saved",tick=trial.tick(),flush=trial.cmd("save-all flush"))


def disk():
    require(not server_process(p), "read only after server exit")
    from industrial_recovery import saved_stock
    data = world_files.chunk(p/"world"/"region",50,20)
    cells = {(b["x"],b["y"],b["z"]):b for b in data["block_entities"]}
    rows = [json.loads(s) for s in Path(("before" if phase=="hold" else "after")+".jsonl").read_text().splitlines()]
    summary = next(r for r in rows if r["phase"]==("held" if phase=="hold" else "settled"))
    ports = [cells[x,100,z]["Ports"]["item"]["west"].get("Cursor",0)
             for x,z in [(807,332),*((809,z) for z in lab.LANES)]]
    machines = [cells[808,100,z] for z in lab.LANES]
    jobs = [m["CopperlineRefiner"] for m in machines]
    inventories = [saved_stock(cells[x,100,332]) for x in (806,810)] + [saved_stock(m) for m in machines]
    saved = dict(tick=data["LastUpdate"],ports=ports,inventories=inventories,
                 work=[[m.get("WashWork",0),m.get("HeatWork",0)] for m in jobs])
    print(json.dumps(saved,separators=(",",":")))
    require(saved["tick"]==summary["tick"],"chunk time mismatch")
    require(ports==next(r["cursors"] for r in rows if r["phase"] in ("hold","final")), "disk turns")
    require(inventories[0][lab.RAW]==summary["feed"] and inventories[1][lab.IRON]==summary["delivered"], "tables")
    require(inventories[2:]==[m["stock"] for m in summary["machines"]], "saved stocks")
    require(saved["work"]==[[m["wash"],m["heat"]] for m in summary["machines"]], "machine work")
    require(sum(lab.units(s) for s in inventories)==expected, "saved total")


if phase in ("hold","settled"):
    disk()
else:
    require(phase in ("before","after"), "unknown phase")
    server=Rcon.for_server(p,timeout=180)
    server.wait_ready(280)
    pid=server_process(p)
    require(pid and Path("/proc", str(pid), "cwd").resolve()==p.resolve(), "wrong server")
    require(server.command("list").startswith("There are 0 of a max of "), "server not empty")
    with Path(phase+".jsonl").open("x",encoding="utf-8") as log:
        check=fixture["Comparison"](server.command,log)
        check.empty()
        (before if phase=="before" else after)(check)
        check.empty()
        require(server.stop(), "stop failed")
