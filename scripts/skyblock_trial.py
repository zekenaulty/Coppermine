"""Build or rehearse The Last Siding with the exported Create: Coppermine pack and a real server.

Each invocation gets a new disposable game directory. No existing save is edited.
"""
import argparse
import hashlib
import json
import math
import os
from pathlib import Path, PurePosixPath
import queue
import re
import shutil
import subprocess
import tempfile
import threading
import time
import zipfile

ROOT = Path(__file__).resolve().parents[1]
NAME = "Copperline - The Last Siding"
SLUG = "Copperline-The-Last-Siding-trial"
DIG = lambda f: hashlib.sha256(f.read_bytes()).hexdigest()
GENERATOR = {"biome":"minecraft:plains","features":False,"lakes":False,
             "layers":[{"block":"minecraft:air","height":1}],"structure_overrides":[]}


def stage(pack, run):
    lock = json.loads((ROOT/"coppermine/mods.lock.json").read_text())
    # A server runs without the client's renderers and shader packs (#521).
    pinned = [r for r in lock["mods"] if r.get("side")!="client"]
    with zipfile.ZipFile(pack) as z:
        m=json.loads(z.read("manifest.json"))
        assert {(r["projectID"],r["fileID"]) for r in m["files"]}=={(r["projectID"],r["fileID"]) for r in lock["mods"]+lock["shaderpacks"]}
        for n in z.namelist():
            if not n.startswith("overrides/") or n.endswith("/"):continue
            rel=PurePosixPath(n).relative_to("overrides")
            if not rel.parts or rel.is_absolute() or ".." in rel.parts or "\\" in n or ":" in n:raise ValueError(n)
            dest=run/rel;dest.parent.mkdir(exist_ok=True,parents=True);dest.write_bytes(z.read(n))
    for r in pinned:
        p=ROOT/".local/mod-cache/coppermine"/r["filename"]
        if DIG(p)!=r["sha256"]:raise RuntimeError("Mod digest mismatch: "+p.name)
        shutil.copy2(p,run/"mods"/p.name)
    return m["version"]


class Server:
    def __init__(self,run):
        self.run=run;self.p=None;self.q=queue.Queue();self.seq=0
    def __enter__(self):
        self.log=(self.run/"trial.log").open("w",encoding="utf8")
        env=dict(os.environ,JAVA_HOME=os.environ.get("JAVA_HOME",r"C:\Program Files\Java\jdk-21"))
        command=[str(ROOT/"gradlew.bat"),"--offline","--console=plain","--project-cache-dir",".gradle/skyblock-trial",
                 "runServer","-PcopperExportRun="+self.run.name]
        self.p=subprocess.Popen(command,cwd=ROOT,env=env,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,
                                encoding="utf8",errors="replace",bufsize=1)
        def pump():
            for line in self.p.stdout:
                self.log.write(line);self.log.flush();self.q.put(line)
            self.q.put(None)
        self.reader=threading.Thread(target=pump,daemon=True);self.reader.start()
        try:self.wait("For help,",180)
        except BaseException:
            self.__exit__(None,None,None);raise
        return self
    def wait(self,mark,timeout=30):
        lines=[];end=time.monotonic()+timeout
        while time.monotonic()<end:
            try:line=self.q.get(timeout=1)
            except queue.Empty:continue
            if line is None:raise RuntimeError("Server exited: "+str(self.run/"trial.log"))
            lines.append(line)
            if mark in line:return "".join(lines)
        raise RuntimeError(f"Timed out waiting for {mark}: {self.run/'trial.log'}")
    def cmds(self,cs):
        self.seq+=1;end=f"TRIAL_BATCH_{self.seq}_OK"
        self.p.stdin.write("\n".join(cs+["say "+end])+"\n");self.p.stdin.flush()
        text=self.wait("[Server] "+end,60)
        if re.search("Unknown or incomplete command|Incorrect argument for command|Expected (?:whitespace|end of quote)|Invalid resource|Can't place block at",text):
            raise ValueError(text[-1800:])
        return text
    def check(self,condition):
        o=self.cmds(["execute "+condition+" run say ISLAND_TEST_PASSED"])
        if "[Server] ISLAND_TEST_PASSED" not in o:raise AssertionError(condition)
    def __exit__(self,*args):
        if self.p and self.p.poll() is None:
            self.p.stdin.write("stop\n");self.p.stdin.flush()
            if self.p.wait(timeout=60)!=0:raise RuntimeError("Server shutdown failed; see "+str(self.run))
        self.reader.join(5);self.log.close()


def island(cx,cz,stages):
    cs=[]
    for y,rx,rz,mat in stages:
        for z in range(-rz,rz+1):
            # Ellipse clipped a little asymmetrically at each tip.
            nx=int(rx*math.sqrt(max(0,1-((z+.13)/(rz+.5))**2)))
            cs.append(f"fill {cx-nx} {y} {cz+z} {cx+nx} {y} {cz+z} {mat}")
    return cs


def sign(x,y,z,rot,lines):
    texts=[json.dumps(json.dumps({"text":s},separators=(",",":"))) for s in (list(lines)+[""]*4)[:4]]
    return f"setblock {x} {y} {z} oak_sign[rotation={rot}]"+'{front_text:{messages:['+','.join(texts)+']}}'


def build(s):
    s.cmds(["forceload add -16 -16 15 15","forceload add 96 -16 111 15","forceload add 192 80 207 111",
            "gamerule spawnRadius 0","setworldspawn 0 81 -2 0","time set 1000","weather clear"])
    cs=island(0,0,[(72,1,1,"stone"),(73,3,2,"stone"),(74,4,3,"stone"),(75,5,5,"stone"),
                     (76,7,5,"stone"),(77,8,6,"stone"),(78,8,7,"dirt"),(79,9,7,"dirt"),(80,9,7,"grass_block")])
    cs+=island(104,0,[(76,1,1,"tuff"),(77,3,2,"tuff"),(78,4,3,"stone"),(79,5,4,"dirt"),(80,5,4,"grass_block")])
    cs+=island(200,96,[(76,2,2,"tuff"),(77,4,3,"tuff"),(78,5,4,"stone"),(79,6,5,"stone"),(80,6,5,"mossy_stone_bricks")])
    for dx in (-1,0,1):
        for x,z,face in [(200+dx,94,"south"),(200+dx,98,"north"),(198,96+dx,"east"),(202,96+dx,"west")]:
            cs.append(f"setblock {x} 81 {z} end_portal_frame[facing={face},eye=false]")
    for i in range(0,len(cs),35):s.cmds(cs[i:i+35])
    s.cmds(["fill 1 78 0 6 80 2 stone_bricks","fill 2 80 1 5 80 1 air","setblock 3 79 1 air","setblock 2 80 1 water",
            "fill -7 79 2 -4 79 5 stone","fill -6 80 3 -5 80 4 water",
            "setblock -4 80 4 farmland[moisture=7]","setblock -4 81 4 wheat[age=7]",
            "setblock -4 80 3 farmland[moisture=7]","setblock -4 81 3 wheat[age=7]",
            "setblock -5 80 5 farmland[moisture=7]","setblock -5 81 5 wheat[age=7]",
            "setblock -6 80 5 farmland[moisture=7]","setblock -6 81 5 wheat[age=7]",
            "setblock -7 81 3 sugar_cane","setblock -7 82 3 sugar_cane",
            "place feature minecraft:oak -5 81 -2",
            "setblock -1 81 -4 barrel[facing=up]",
            "setblock 0 81 5 torch","setblock -2 81 -5 torch","setblock 6 81 -2 torch",
            "setblock 102 81 0 dark_oak_log","setblock 102 82 0 lantern",
            sign(0,81,-4,0,["THE LAST SIDING","Starting stores","The book is in","the barrel."]),
            sign(3,81,3,8,["FOUNDRY TRENCH","West: spring","East: add lava","Mine beside lava"]),
            sign(-1,81,4,8,["FIELD ASSAY","Woven screen","and four cobble","in running water"]),
            sign(103,81,0,12,["OLD SURVEY","Gate at","X 200 / Z 96","Bring 12 eyes."])])
    pages=[
        "Ada's first survey\n\nThe rails are gone. Across the gap the second siding still has its lamp. Leave the islands in place and put the line back to work.",
        "A spring feeds the west end of the trench. Put lava at the east end and mine the block beside it. Leave the drop open. The island has stone and logs for a backup crucible if the lava is lost.",
        "Cut the oak, save a sapling, and make a wooden pick. Grow wheat for bread and mesh. The kelp can grow in a deeper tank. Keep a sugar cane for paper.",
        "Make a Fiber Mesh at a crafting table with four sticks at the corners and four wheat between. Hold it in your main hand with four cobble in the other. Use it on running water for an andesite and an iron nugget.",
        "Eight hand assays buy four andesite alloy. Use two for shafts, one for a casing and one for a hand crank. Keep spare shafts. Run cobble through a Millstone three times. Save some gravel and weigh nine iron fines. Look in The Assay Office for the first wheel pair. A press and basin can later make andesite from two flint, gravel and a little lava.",
        "The lamp is 104 blocks east. Give that dock a barrel and rod to receive its first shipment. Read the lost survey there. It points to a dormant gate. You will need twelve Eyes of Ender."
    ]
    comp={"title":"The Last Siding","author":"Ada Pike","pages":[json.dumps({"text":x},separators=(",",":")) for x in pages]}
    items=["lava_bucket","oak_sapling 2","wheat_seeds 4","kelp","bread 4",
           "written_book[minecraft:written_book_content="+json.dumps(comp,separators=(",",":"))+"]"]
    s.cmds([f"item replace block -1 81 -4 container.{i} with minecraft:{it}" for i,it in enumerate(items)])
    for cond in ["if block -5 81 -2 oak_log","if block -4 81 4 wheat[age=7]","if block -7 81 3 sugar_cane",
                 "if block 2 80 1 water[level=0]","if block 3 80 1 water","if block 4 80 1 air","if block 104 80 0 grass_block",
                 'if items block -1 81 -4 container.5 minecraft:written_book','if items block -1 81 -4 container.4 minecraft:bread',
                 "if block 30 -63 0 air"]:s.check(cond)
    s.cmds(["forceload remove all","time set 1000","save-all flush"])


def archive(world,out):
    if out.exists():raise FileExistsError(out)
    # Versions predating this marker shipped the original map's JEI world identity.
    (world/"data"/"coppermine_last_siding_v1.txt").write_text("Copperline - The Last Siding v1\n",encoding="utf8")
    tmp=out.with_suffix(".partial")
    with zipfile.ZipFile(tmp,"x",zipfile.ZIP_DEFLATED,compresslevel=5) as z:
        for f in sorted(world.rglob("*")):
            if not f.is_file() or f.name.endswith((".lock","_old",".bak")):continue
            # This factory creates an unplayed start. Player records or acquired data belong to another world.
            if f.relative_to(world).parts[0] in ("playerdata","stats","advancements"):raise ValueError("Unexpected player data")
            z.write(f,Path(NAME)/f.relative_to(world))
    tmp.rename(out)


def test(s):
    # All mutations stay in the separate rehearsal instance; the distributed island keeps its initial trench and unused lava bucket.
    s.cmds(["forceload add -16 -16 15 15","forceload add 96 -16 111 15","forceload add 192 80 207 111","forceload add 160 160"])
    # Four mature plants supply the first Fiber Mesh. Save the lone kelp for propagation before drying it.
    for x,z in [(-4,4),(-4,3),(-5,5),(-6,5)]:s.check(f"if block {x} 81 {z} wheat[age=7]")
    for cond in ["if block -5 81 -2 oak_log","if block -6 80 3 water[level=0]",
                 "if block 2 80 1 water[level=0]","if block 3 80 1 water[level=1]","if block 4 80 1 air","if block 103 81 0 oak_sign",
                 'if items block -1 81 -4 container.3 minecraft:kelp',
                 'if items block -1 81 -4 container.0 minecraft:lava_bucket','if items block -1 81 -4 container.1 minecraft:oak_sapling',
                 'if items block -1 81 -4 container.2 minecraft:wheat_seeds','if items block -1 81 -4 container.5 minecraft:written_book',
                 "if block 160 -64 160 air","if block 160 64 160 air"]:s.check(cond)
    # Use the exact packaged fluid placement and native block drops in a clear evidence barrel.
    s.cmds(["setblock 5 80 1 lava","setblock 0 81 1 barrel"])
    for i in range(5):
        for _ in range(40):
            if "[Server] FLOW_READY" in s.cmds(["execute if block 4 80 1 cobblestone run say FLOW_READY"]):break
            time.sleep(.15)
        else:raise AssertionError("Cobble source did not regenerate")
        s.cmds(["loot insert 0 81 1 mine 4 80 1 minecraft:wooden_pickaxe","setblock 4 80 1 air"])
    s.check('if data block 0 81 1 {Items:[{id:"minecraft:cobblestone",count:5}]}')
    s.cmds(["loot insert 0 81 1 mine -5 81 -2",
            "loot insert 0 81 1 mine -4 81 4"])
    for item in ["oak_log","wheat"]:s.check(f'if data block 0 81 1 {{Items:[{{id:"minecraft:{item}"}}]}}')
    s.check("if block 2 80 1 water[level=0]");s.check("if block 5 80 1 lava[level=0]")
    for dx in (-1,0,1):
        for x,z,face in [(200+dx,94,"south"),(200+dx,98,"north"),(198,96+dx,"east"),(202,96+dx,"west")]:
            s.check(f"if block {x} 81 {z} end_portal_frame[facing={face},eye=false]")
    s.check("if block 200 81 96 air")
    # Flat Overworld suppresses structures locally. Nether fortresses remain available for late brass.
    locate=s.cmds(["execute in minecraft:the_nether run locate structure minecraft:fortress"])
    if not re.search(r"nearest.*minecraft:fortress.*at",locate,re.I):raise AssertionError(locate)
    print(next(line.strip() for line in locate.splitlines() if "minecraft:fortress" in line),flush=True)
    print("PASS: void, two sites, exact starter cargo, guide, native oak/wheat drops, five regenerated cobble and intact fluid sources",flush=True)


def main():
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument("mode",choices=["build","test"])
    parser.add_argument("--pack",required=True,type=Path);parser.add_argument("--world",required=True,type=Path)
    parser.add_argument("--eula-file",required=True,type=Path)
    a=parser.parse_args()
    if not re.search(r"(?m)^eula=true\s*$",a.eula_file.read_text()):raise ValueError("An already accepted local EULA file is required")
    if a.mode=="build" and a.world.exists():raise FileExistsError(a.world)
    run=Path(tempfile.mkdtemp(prefix="export-siding-",dir=ROOT/"runs"));print("Disposable instance:",run,flush=True)
    version=stage(a.pack,run);shutil.copyfile(a.eula_file,run/"eula.txt")
    (run/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nspawn-protection=0\n"
        "view-distance=3\nsimulation-distance=3\nlevel-name="+NAME+"\nlevel-seed=260712\nlevel-type=minecraft:flat\n"
        "generator-settings="+json.dumps(GENERATOR,separators=(",",":"))+"\ngenerate-structures=true\ngamemode=survival\ndifficulty=normal\n")
    if a.mode=="test":
        with zipfile.ZipFile(a.world) as z:
            for entry in z.infolist():
                rel=PurePosixPath(entry.filename)
                if rel.parts[:1]!=(NAME,) or len(rel.parts)<2 or ".." in rel.parts or ":" in entry.filename or "\\" in entry.filename:raise ValueError(entry.filename)
                if entry.is_dir():continue
                dest=run/rel;dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes(z.read(entry))
    with Server(run) as s:
        print("Running",a.mode,"on exported Create: Coppermine",version,flush=True)
        if a.mode=="build":build(s)
        else:test(s)
    if a.mode=="build":archive(run/NAME,a.world)
    print(a.mode,"complete:",a.world,"SHA-256",DIG(a.world),flush=True)

if __name__=="__main__":main()
