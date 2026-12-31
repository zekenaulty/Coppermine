"""Directed #899 Survival bench checks on McBotty deep899 only. See the evidence README."""
from pathlib import Path
import sys, time
sys.path.insert(0, str(Path("tools/mcbotty").resolve()))
sys.path.insert(0, str(Path("tools/mcbotty/scenarios").resolve()))
from ui import Session
from rcon import Rcon, properties
from equipment_change import slots, origin, load, point, bench, click, close, take

server = Path("runs/qa-server-deep899")
client = Path("runs/qa-client-deep899")
for folder in [server, client]:
    if folder.is_symlink() or not (folder / ".mcbotty-disposable").is_file():
        raise SystemExit("Only use the paired disposable deep899 directories")
if properties(server)["server-port"] != "25915" or properties(server)["rcon.port"] != "25916":
    raise SystemExit("Unexpected fixture ports")
base = Path("docs/evidence/899-directed-equipment")
evidence = Path(".local/mcbotty/deep899")
player = "Deep899"
a = Session(client, evidence)
r = Rcon.for_server(server)

def run(*commands):
    for cmd in commands:
        print(r.command(cmd).strip()[:245])

def key(k):
    a.act(k, "key", k, "click")

def press(label):
    a.click("select",label)
    time.sleep(.7)

def join():
    a.join_server("127.0.0.1:25915", timeout=180)
    time.sleep(3)

def stage():
    run("difficulty peaceful","gamerule doMobSpawning false","gamerule doDaylightCycle false","time set noon","tp Deep899 0.5 -60 3.5 0 30")
    time.sleep(2)
    run('setblock 0 -60 6 coppermine:project_table{StationModules:[{id:"coppermine:toolmaking_module",count:1}]}')
    time.sleep(1)

def supply(name, metal, count):
    assert not a.screen_class()
    gun, desc = name.split("-")
    assert gun in ("pistol","shotgun") and desc in ("one","full","prepaid","copper","mixed")
    path = (base/("899-"+name+".snbt") if desc in ("one","full") else
            Path("coppermine/src/testmod/resources/fixtures/coppermine/firearm-899")/(name+".snbt"))
    item = path.read_text().strip()
    assert item.startswith("{") and len(item)<1800
    key("key.hotbar.9")
    assert metal in ("minecraft:iron_ingot","minecraft:diamond") and count in (8,64)
    run("clear Deep899","setblock 3 -60 6 air","setblock 3 -60 6 barrel{Items:[{Slot:0b,"+item[1:]+"]}",
        "item replace entity Deep899 hotbar.0 from block 3 -60 6 container.0",
        "data remove block 3 -60 6 Items",f"item replace entity Deep899 hotbar.1 with {metal} {count}")
    time.sleep(.8)

def open_table():
    key("key.hotbar.9")
    key("key.use")
    time.sleep(1.2)
    if not a.screen_class().endswith("ToolmakingClient$Bench"):
        press("More")
        press("Equipment")
    time.sleep(.8)
    print(a.screen_class())

def place():
    ids = [s["item"]["id"] for i,s in slots(a).items() if i>=3 and not s["item"]["empty"]]
    print(ids)
    assert len(ids)==2
    load(a,origin(a),*ids)
    time.sleep(.7)
    print(bench(a))

def cap(n):
    a.act(n,"frame",n)

def hover(i,n,modifier=None):
    x,y=point(a,i,origin(a))
    if modifier:
        a.act("hold","raw-key","key.keyboard.left."+modifier,"down")
    try:
        a.act("hover","mouse","move","--x",x,"--y",y)
        time.sleep(.65)
        cap("899-"+n)
    finally:
        if modifier:
            a.act("release","raw-key","key.keyboard.left."+modifier,"up")

def inventory():
    return r.command("data get entity Deep899 Inventory").strip().split("following entity data: ")[-1]

def scroll_history(i, name, steps=(-1,1)):
    x,y=point(a,i,origin(a))
    before=bench(a)
    a.act("hold","raw-key","key.keyboard.left.control","down")
    try:
        a.act("hover","mouse","move","--x",x,"--y",y)
        time.sleep(.65)
        cap("899-"+name+"-0")
        for n,d in enumerate(steps,1):
            a.act("scroll","mouse","scroll","--x",x,"--y",y,"--scroll",d)
            time.sleep(.6)
            cap("899-"+name+"-"+str(n))
    finally:
        a.act("release","raw-key","key.keyboard.left.control","up")
    assert bench(a)==before

def verify_old():
    t=inventory()
    for marker in ('"minecraft:diamond": [I; 3, 4]', 'CopperInvestments: 16',
                   'id: "coppermine:clockwork_shotgun"', '"minecraft:damage": 123',
                   'Paid before service', '"minecraft:unbreaking": 2','OtherMod: "preserved"'):
        assert marker in t, marker
    assert 'Found 5 matching' in r.command("clear Deep899 minecraft:diamond 0")
    print("Prepaid shotgun keeps the round, wear, enchantment, old credits and unrelated data. Five diamonds remain.")

def gun_case(kind, metal, count):
    supply(kind,metal,count)
    open_table()
    place()

def verify_iron():
    t=inventory()
    assert '"minecraft:iron_ingot": [I; 0, 4]' in t
    assert 'Found 1 matching' in r.command("clear Deep899 minecraft:iron_ingot 0")
    assert 'Found 1 matching' in r.command("clear Deep899 coppermine:flintlock_pistol 0")
    print("One pistol, four credited iron positions and one unspent ingot.")

def spend_iron():
    click(a,2,origin(a),True)
    assert bench(a)[1]=="1 minecraft:iron_ingot"
    close(a)
    time.sleep(.8)
    verify_iron()

def refuse_iron():
    click(a,2,origin(a),True)
    assert bench(a)[1]=="64 minecraft:iron_ingot" and bench(a)[2]==""
    close(a)
    time.sleep(.7)
    assert 'Found 64 matching' in r.command("clear Deep899 minecraft:iron_ingot 0")
    assert 'Found 1 matching' in r.command("clear Deep899 coppermine:clockwork_shotgun 0")
    print("Refused result left one shotgun and 64 iron.")

def old_purchase():
    gun_case("shotgun-prepaid","minecraft:diamond",8)
    hover(0,"old-paid","control")
    hover(2,"old-preview")
    take(a,origin(a))
    assert bench(a)[1]=="5 minecraft:diamond"
    close(a)
    time.sleep(.7)
    verify_old()

if __name__=="__main__":
    phase = sys.argv[1:]
    if phase==["start"]:
        join()
        stage()
        old_purchase()
    elif phase==["verify"]:
        join()
        verify_old()
        gun_case("pistol-one","minecraft:iron_ingot",8)
        hover(2,"final800","control")
        hover(2,"final-single")
        hover(2,"final-batch","shift")
    elif phase==["pistol"]:
        scroll_history(2,"final-pistol",(-1,-1,1,1))
        hover(2,"small-quote")
        spend_iron()
    elif phase==["shotgun"]:
        gun_case("shotgun-full","minecraft:iron_ingot",64)
        scroll_history(0,"final-shotgun")
        hover(2,"final-refusal")
        refuse_iron()
    elif phase==["wide"]:
        gun_case("shotgun-full","minecraft:iron_ingot",64)
        hover(0,"final720","control")
        close(a)
    else:
        raise SystemExit("Use start, verify, pistol, shotgun or wide. Read the directed evidence first.")
