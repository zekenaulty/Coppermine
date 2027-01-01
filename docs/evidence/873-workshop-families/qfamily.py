import os,time,pathlib,json
from ui import Session
from rcon import Rcon
q=pathlib.Path(os.environ['Q'])
a=Session(os.environ['A'],q/'screens')
if os.environ["S"]!="runs/qa-server-deepfamilies" or os.environ["A"]!="runs/qa-client-deepfamilies" or not (pathlib.Path(os.environ["S"])/".mcbotty-disposable").is_file():raise SystemExit("Only the dedicated disposable deepfamilies fixture")
r=Rcon.for_server(os.environ['S'])
def run(*cmds):
 for cmd in cmds:
  out=r.command(cmd)
  print(out[:250])
def aim(x,y,z):
 run(f'tp DeepFamily ~ ~ ~ facing {x} {y} {z}')
def look(yaw,pitch):a.act('orient','look',yaw,pitch)
def key(k,kind='click'):a.act(k,'key',k,kind)
def click(x,y):a.act('select','mouse','click','--x',x,'--y',y)
def use():
 key('key.sneak','down');time.sleep(.45);key('key.use');time.sleep(.25);key('key.sneak','up');time.sleep(.55)
def cap(n):a.act(n,'frame',n)
def join():a.join_server("127.0.0.1:25961",timeout=150)

def esc():
 a.act('exit','raw-key','escape','click');time.sleep(.5)
def press(text):
 a.click("pick",text);time.sleep(.6)
def buttons():
 print([(w.get("message",w.get('text')),w.get("x"),w.get("y")) for w in a.widgets() if w.get("visible",True)][:15])
import contextlib,io
baseact=a.act
def act(*args):
 with contextlib.redirect_stdout(io.StringIO()):
  return baseact(*args)
a.act=act

from seedfam import families
names=["Arch","Birch","Cedar","Dune","Elm"]
source,copy=32,46
def zone(i):return 32+14*i
def parts(i,stage):
 d={}
 for line in (q/"parts.txt").read_text().splitlines():
  if line.startswith(f"FPART {families[i]} {stage} "):
   _,_,_,dx,dy,dz,block=line.split()
   d[int(dx),int(dy),int(dz)]=block
 return d
def quiet(command):
 out=r.command(command)
 if any(s in out for s in ["Unknown","Incorrect","Expected","not loaded","No player","Invalid","argument","Incomplete","failed"]):raise RuntimeError((command,out))
 return out
def prepare():
 run("difficulty peaceful","gamerule doMobSpawning false","gamerule doDaylightCycle false","time set noon","tp DeepFamily 32.5 -59 58.5 0 0")
 time.sleep(2)
 run("gamemode survival DeepFamily","clear DeepFamily","item replace entity DeepFamily hotbar.0 with book",
     "item replace entity DeepFamily hotbar.1 with coppermine:omni_tool","item replace entity DeepFamily hotbar.3 with paper 6",
     "item replace entity DeepFamily hotbar.4 with ink_sac 6")
def frame(i,x):
 z=zone(i)
 pts=[(x-7,z-1),(x+3,z-1),(x+3,z+9),(x-7,z+9)]
 def pos(j):
  a,b=pts[j%4];return (a<<38)|(b<<12)|(-59&4095)
 for j,(a,b) in enumerate(pts):
  quiet(f"setblock {a} -59 {b} coppermine:survey_marker"+'{Links:['+str(pos(j-1))+'L,'+str(pos(j+1))+'L],Down:1,Height:8,Auto:0b}')
def yard(i,x):
 z=zone(i)
 quiet(f'fill {x-6} -60 {z} {x+2} -60 {z+8} air')
 quiet(f'setblock {x} -60 {z} stone_bricks')
 if x==source:
  frame(i,x)
  quiet(f"setblock {x-1} -59 {z-3} coppermine:schematic_table")
def build(i,x,tier=3):
 z=zone(i)
 prev=parts(i,3) if tier==4 else {}
 for (dx,dy,dz),block in sorted(parts(i,tier).items(),key=lambda e:(e[1].startswith("minecraft:water["),e[1].startswith("minecraft:ladder"),e[0][1])):
  if prev.get((dx,dy,dz))==block:continue
  if tier==3 and (dx,dy,dz) in ((0,0,0),(0,0,1)):continue
  if "advanced_compact" in block:block+='{MillOutputRpm:64}'
  if "washing_chamber" in block:block+='{CopperlineModule:{Reservoir:{Fluid:{id:"minecraft:water",amount:1000}}}}'
  quiet(f"setblock {x+dx} {dy-60} {z+dz} {block}")
 if tier==3:
  quiet(f"setblock {x} -60 {z+1} copper_block")
  quiet(f"setblock {x+2} -60 {z+1} red_terracotta")
  quiet(f"setblock {x-3} -60 {z+1} coppermine:copperline_conduit"+'{Facade:{Name:"minecraft:oak_planks"}}')
 print("placed",families[i],x,tier,flush=True)
def anchor(i,x):
 return f"{x-(3 if i>=3 else 1)} {-57 if i<2 else -59} {zone(i)+2}"
def speed(i,x):return r.command("data get block "+anchor(i,x)+" Speed")
def to_machine(i,x):
 key("key.hotbar.2")
 z=zone(i)
 if i<2:where=f"{x-.5} -58 {z+1.05} 0 3"
 elif i==2:where=f"{x-1.55} -59 {z+1.35} -42 36"
 else:where=f"{x-2.5} -59 {z+.45} 0 28"
 run("tp DeepFamily "+where)
 time.sleep(1)
def machine(i,x):
 to_machine(i,x);use();time.sleep(.5)
 print(a.screen_class());buttons()

products=["create:copper_sheet","minecraft:dirt","minecraft:stripped_oak_log","coppermine:washed_iron_grain","minecraft:glass"]
inputs=[["copper_ingot"],["sand","gravel","clay_ball"],["oak_log"],["coppermine:iron_fines"],["sand"]]
def bays(i,x):
 def pos(d):return f"{x-1} -59 {zone(i)+d}"
 return (pos(0),pos(4),pos(5)) if i==2 else (pos(4),pos(1),pos(0))
def configure(i,x):
 inlet,outlet,storage=bays(i,x)
 quiet(f'data modify block {outlet} Policy.Ghosts set value [{{Slot:0,Stack:{{id:"{products[i]}",count:1}}}}]')
def load_stock(i,x):
 inlet,outlet,storage=bays(i,x)
 assert "[]" in r.command(f"data get block {inlet} Items")
 items=",".join('{Slot:%db,id:"%s",count:1}'%(k,item if ":" in item else "minecraft:"+item) for k,item in enumerate(inputs[i]))
 quiet(f'data modify block {inlet} Items set value [{items}]')
def observe(i,x,tag):
 z=zone(i)
 inlet,outlet,storage=bays(i,x)
 record={k:r.command("data get block "+path).strip() for k,path in dict(input=inlet+" Items",filter=outlet+" Policy.Ghosts",product=storage+" Items",speed=anchor(i,x)+" Speed",cover=f"{x-3} -60 {z+1} Facade").items()}
 for dx,block in [(0,"copper_block"),(2,"red_terracotta")]:
  record[block]=r.command(f"execute if block {x+dx} -60 {z+1} {block}").strip()
 for item in ("paper","ink_sac"):
  record[item]=r.command("clear DeepFamily "+item+" 0").strip()
 prefix="data get entity DeepFamily NeoForgeData.PlayerPersisted.CoppermineCopperline.VillageCommissions."
 record["revision"]=r.command(prefix+"PersonalMills."+names[i]+".Title").strip()
 record["active"]=r.command(prefix+"PersonalPlot.Blueprint.Title").strip()
 (q/f"ops-{tag}-{i}-{x}.json").write_text(json.dumps(record,indent=2)+"\n")
 print(i,x,record["speed"],record["product"],flush=True)
def all_pairs(tag):
 for i in range(5):
  for x in [source,copy]:observe(i,x,tag)
def init_src():
 for i in range(5):
  if i:
   yard(i,source);build(i,source)
  yard(i,copy)
  observe(i,source,"empty")
  configure(i,source);load_stock(i,source)

def require_screen(s):
 if not a.screen_class().endswith(s):raise RuntimeError((s,a.screen_class()))
def design(i):
 require_screen("WorkshopDesignScreen")
 click(310,271);a.act('name','text',names[i]);press("Use markers")
 require_screen("WorkshopDesignScreen")
 press("Hand fittings")
 cap(f"fam-{i}-markers")
 press("Save privately")
 require_screen("BuildingScreen")
 cap(f"fam-{i}-saved")
 press("Close")
def shelf(i):
 z=zone(i)
 key("key.hotbar.9")
 run(f"tp DeepFamily {source-.5} -59 {z-1.5} 180 33")
 time.sleep(.9);key("key.use");time.sleep(.7)
 press("Blueprints");require_screen("SchematicScreen")
def latest(i):
 for _ in range(25+i):click(455,119)
 cap(f"fam-{i}-shelf")
 buttons()
def fresh(i):
 press("Print copy");press("Back");press("Close")
 key("key.hotbar.3")
 run(f"tp DeepFamily {copy+.5} -59 {zone(i)-1.5} 0 38")
 time.sleep(.8);key("key.use");time.sleep(.9)
 cap(f"fam-{i}-plot")
 observe(i,source,"paid")
def staged_pair(i):
 build(i,copy);time.sleep(4)
 observe(i,copy,"new")
 configure(i,copy);load_stock(i,copy)
def original(i):
 machine(i,source);require_screen("BuildingScreen")
 cap(f"fam-{i}-machine")
 press("Save as Personal Design")
 cap(f"fam-{i}-auto")
 design(i);shelf(i);latest(i)

def finish_pair(i):
 data=json.loads((q/f"ops-paid-{i}-32.json").read_text())
 assert names[i]+" · r1" in data["active"],data
 staged_pair(i)
 new=json.loads((q/f"ops-new-{i}-46.json").read_text())
 assert "[]" in new["filter"] and "[]" in new["product"] and "Found no" in new["active"],new
 cap(f"fam-{i}-finished")
def pair(i):
 original(i);fresh(i);finish_pair(i)
def upgrade(i):
 machine(i,copy);press('Upgrades');cap(f'fam-{i}-start')
 press('Start upgrade');time.sleep(1)
 build(i,copy,4);time.sleep(3)
 machine(i,copy);press("Active guide");cap(f"fam-{i}-ready")
 press("Finish");time.sleep(.9)
 machine(i,copy);cap(f"fam-{i}-four");press("Close")
def sample(tag):
 for i in range(5):
  for x in (source,copy): load_stock(i,x)
 time.sleep(17)
 all_pairs(tag);run("save-all flush")
def verify_metal(tag):
 rows={}
 for i in range(5):
  for x in (source,copy):
   block="exposed_copper" if i==3 else "copper_block"
   check=r.command(f"execute if block {x} -60 {zone(i)+1} {block}").strip()
   assert check=="Test passed"
   rows[f"{i}-{x}"]=block
 (q/f"metal-{tag}.json").write_text(json.dumps(rows,indent=2)+"\n")


def revise(i):
 machine(i,copy)
 require_screen("BuildingScreen")
 press("Save as Personal Design")
 cap(f"fam-{i}-tier4")
 require_screen("WorkshopDesignScreen")
 click(310,271);a.act("name","text",names[i])
 time.sleep(.35);cap(f"fam-{i}-revise")
 press("Save revision 2")
 require_screen("BuildingScreen")
 cap(f"fam-{i}-revision")
 press("Close")
 observe(i,copy,"revised")
 data=json.loads((q/f"ops-revised-{i}-46.json").read_text())
 assert names[i]+" · r2" in data["revision"] and "Found 1 matching" in data["paper"] and "Found 1 matching" in data["ink_sac"],data
