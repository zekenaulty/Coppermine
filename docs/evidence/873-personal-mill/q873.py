import sys,os,math,time,pathlib,json
from ui import Session
from rcon import Rcon
q=pathlib.Path(os.environ['Q'])
a=Session(os.environ['A'],q/'screens')
r=Rcon.for_server(os.environ['S'])
def run(*cmds):
 for cmd in cmds:
  out=r.command(cmd)
  print(out[:250])
def aim(x,y,z):
 run(f'tp DeepPrint ~ ~ ~ facing {x} {y} {z}')
def look(yaw,pitch):a.act('orient','look',yaw,pitch)
def key(k,kind='click'):a.act(k,'key',k,kind)
def click(x,y):a.act('select','mouse','click','--x',x,'--y',y)
def use():
 key('key.sneak','down');time.sleep(.45);key('key.use');time.sleep(.25);key('key.sneak','up');time.sleep(.55)
def cap(n):a.act(n,'frame',n)
def join():a.join_server("127.0.0.1:25951",timeout=150)

def esc():
 a.act('exit','raw-key','escape','click');time.sleep(.5)
def press(text):
 a.click("pick",text);time.sleep(.6)
def board():
 key("key.hotbar.9")
 run("tp DeepPrint 32.5 -59 31.4 180 3")
 time.sleep(1.1)
 key("key.use")
 time.sleep(1)
 print(a.screen_class())
def buttons():
 print([(w.get("message",w.get('text')),w.get("x"),w.get("y")) for w in a.widgets() if w.get("visible",True)][:15])
import contextlib,io
baseact=a.act
def act(*args):
 with contextlib.redirect_stdout(io.StringIO()):
  return baseact(*args)
a.act=act

def stage():
 run("difficulty peaceful","gamerule doMobSpawning false","gamerule doDaylightCycle false","time set noon","tp DeepPrint 32.5 -59 30 0 0")
 time.sleep(2)
 run("gamemode survival DeepPrint","clear DeepPrint","fill 22 -60 26 37 -60 42 cobblestone","setblock 30 -59 27 bell","setblock 29 -59 27 coppermine:village_noticeboard[facing=north]")
 for x in (29,32):
  for z in (32,35):run(f"fill {x} -59 {z} {x} -57 {z} oak_fence")
 run("fill 29 -56 32 32 -56 35 spruce_slab","setblock 31 -58 34 create:millstone",
     "setblock 31 -59 34 create:cogwheel[axis=y]","setblock 31 -59 35 create:cogwheel[axis=y]",
     "fill 30 -59 36 31 -59 36 cobblestone","fill 30 -59 38 31 -59 38 cobblestone",
     "setblock 32 -59 37 cobblestone","setblock 29 -59 37 cobblestone",
     "setblock 31 -58 35 coppermine:inverted_gearshift_gearbox[axis=x]",
     "setblock 31 -58 36 coppermine:compound_gearbox[facing=north]",
     "setblock 31 -58 37 coppermine:advanced_compact_water_mill[axis=z]{MillOutputRpm:16}",
     "item replace entity DeepPrint hotbar.0 with book","item replace entity DeepPrint hotbar.1 with coppermine:omni_tool")
 time.sleep(2)
 run("data get block 31 -58 34 Speed","data get block 31 -58 37 MillGeneratedRpm")
def correct():
 run("setblock 31 -58 34 air","setblock 31 -59 34 create:millstone")
 time.sleep(2)
 run("data get block 31 -59 34 Speed")
def at_mill(slot=9,high=False):
 key("key.hotbar."+str(slot))
 run(f"tp DeepPrint 31.5 -59 32.25 0 {-4 if high else 21}")
 time.sleep(1)
def inspect_mill(tag,slot=2,high=False):
 at_mill(slot,high)
 use()
 time.sleep(.8)
 print(a.screen_class())
 cap(tag)
 buttons()
def upgrade_build():
 for d in range(4):
  for u in range(-1,5):
   height=min(2,u+1,4-u)
   mat="bricks" if not d else "dark_oak_planks"
   for y in range(5,5+height):
    if d in (0,3):run(f"setblock {32-u} {y-60} {32+d} "+("glass" if y==6 else "dark_oak_planks"))
   run(f"setblock {32-u} {height-55} {32+d} {mat}")
 for x in (33,28):
  run(f"setblock {x} -59 32 stone_bricks",f"fill {x} -58 32 {x} -56 32 stripped_spruce_log",f"fill {x} -56 33 {x} -56 35 dark_oak_planks")
 for x in (32,29): run(f"setblock {x} -55 33 glowstone")
 for x in (32,30):
  run(f"setblock {x} -59 34 coppermine:precision_funnel[facing=west]")
 for x in (33,29):run(f"setblock {x} -59 34 barrel")
 time.sleep(2)


def table():
 key("key.hotbar.9")
 run("tp DeepPrint 31.5 -59 31.5 180 29")
 time.sleep(.9);key("key.use");time.sleep(.7);buttons()
def corner(slot):
 key("key.hotbar."+str(slot))
 run("tp DeepPrint 44.5 -59 30.5 0 38")
 time.sleep(1)
def input_grain(x):
 run('data modify block %d -59 34 InputInventory.Items set value [{Slot:0b,id:"minecraft:wheat",count:1}]'%x)
def pair():
 for x in (31,43):
  run(f"data get block {x} -59 34 Speed",f"data get block {x} -59 34 OutputInventory.Items",f"data get block {x} -59 34 NeoForgeData.VillageProduction",f"data get block {x} -58 37 MillOutputRpm",f"data get block {x-1} -60 33 Facade",f"execute if block {x-2} -60 33 copper_block")
def shell():
 run("fill 41 -60 32 44 -60 35 cobblestone","setblock 41 -60 33 copper_block","setblock 42 -60 33 coppermine:copperline_conduit")
 for x in (41,44):
  for z in (32,35):run(f"fill {x} -59 {z} {x} -57 {z} oak_fence")
 run("fill 41 -56 32 44 -56 35 spruce_slab","setblock 43 -59 34 create:millstone","setblock 43 -59 35 create:cogwheel[axis=y]",
     "fill 42 -59 36 43 -59 36 cobblestone","fill 42 -59 38 43 -59 38 cobblestone",
     "setblock 44 -59 37 cobblestone","setblock 41 -59 37 cobblestone",
     "setblock 43 -58 35 coppermine:inverted_gearshift_gearbox[axis=x]",
     "setblock 43 -58 36 coppermine:compound_gearbox[facing=north]",
     "setblock 43 -58 37 coppermine:advanced_compact_water_mill[axis=z]{MillOutputRpm:8}")
def copy_menu(label):
 key("key.hotbar.2");run("tp DeepPrint 43.5 -59 32.25 0 21")
 time.sleep(1);use();time.sleep(.65);buttons();cap(label)
def upgrade_copy():
 for d in range(4):
  for u in range(-1,5):
   height=min(2,u+1,4-u)
   mat="bricks" if not d else "dark_oak_planks"
   for y in range(5,5+height):
    if d in (0,3):run(f"setblock {44-u} {y-60} {32+d} "+("glass" if y==6 else "dark_oak_planks"))
   run(f"setblock {44-u} {height-55} {32+d} {mat}")
 for x in (45,40):
  run(f"setblock {x} -59 32 stone_bricks",f"fill {x} -58 32 {x} -56 32 stripped_spruce_log",f"fill {x} -56 33 {x} -56 35 dark_oak_planks")
 for x in (44,41): run(f"setblock {x} -55 33 glowstone")
 for x in (44,42):
  run(f"setblock {x} -59 34 coppermine:precision_funnel[facing=west]")
 for x in (45,41):run(f"setblock {x} -59 34 barrel")
 time.sleep(2)


def markers():
 pts=[(27,31),(33,31),(33,39),(27,39)]
 def pos(i):
  x,z=pts[i%4];return (x<<38)|(z<<12)|(-59&4095)
 for i,(x,z) in enumerate(pts):
  run(f"setblock {x} -59 {z} coppermine:survey_marker"+'{Links:['+str(pos(i-1))+'L,'+str(pos(i+1))+'L],Down:1,Height:5,Auto:0b}')
 run("setblock 28 -58 33 red_terracotta")
if __name__=='__main__':exec(sys.argv[1])
