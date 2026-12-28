"""#740 bench measurements for 4d0ad26c. Use only the named, freshly generated disposable pair."""
import contextlib, hashlib, io, json, os, re, subprocess, sys, time
from pathlib import Path

sys.path.insert(0,'tools/mcbotty')
sys.path.insert(0,'tools/mcbotty/scenarios')
import mcbotty,ui,rcon,equipment_change as ec

actor="QA_Quote"
client=Path.cwd()/"runs/qa-client-quote"
server=Path.cwd()/"runs/qa-server-quote2"
proof=Path.cwd()/"observations"


def require(ok, why):
    if not ok:
        raise ValueError(why)

def wait(test,timeout=360):
    end=time.monotonic()+timeout
    while time.monotonic()<end:
        if answer:=test():
            return answer
        time.sleep(1)
    raise TimeoutError("readiness")

def owner(root,pid):
    require(pid and Path('/proc',str(pid),'cwd').resolve()==root,"listener owner")

def check():
    owner(server,rcon.server_process(server))
    owner(client,rcon.listener(38774))
    require(cmd('list').strip().endswith(': '+actor) and s.state()['player']['name']==actor,"player")
    require(s.state()['world']['dimension']=='minecraft:overworld',"dimension")


def connect():
    global r,cmd,s
    require(os.environ.get("MINECLIENT_BRIDGE_ISOLATED_INPUT")=="true","isolated input")
    require(os.environ.get("DISPLAY")==":186","expected dedicated display")
    for path in (server,client):
        marker=path/".mcbotty-disposable"
        require(path.resolve(strict=True)==path and marker.is_file() and not marker.is_symlink(),"disposable")
    require(not any((server/"world/playerdata").glob("*.dat")),"fresh server only")
    digest=Path("digest740").read_text().strip()
    require(re.fullmatch("[0-9a-f]{64}",digest),"digest")
    jar=Path(".local/play-runtime")/digest/"coppermine-0.41.0.jar"
    require(hashlib.sha256(jar.read_bytes()).hexdigest()==digest,"jar")
    require(hashlib.sha256((server/"config/coppermine-server.toml").read_bytes()).hexdigest()
            =="838f987d5100f287f5a2f7f3fe1a78ad82defca9f3d9fd1405530ed67028c79d","config")
    cfg=rcon.properties(server)
    require(cfg["server-ip"]=="127.0.0.1" and cfg["level-seed"]=="740801" and cfg["level-type"].endswith(":flat")
            and cfg["server-port"]=="25774" and cfg["rcon.port"]=="25775","fixture")
    owner(server,wait(lambda:rcon.server_process(server)))
    r=rcon.Rcon.for_server(server,timeout=75)
    r.wait_ready()
    cmd=r.command
    require("740801" in cmd("seed"),"seed")
    owner(client,wait(lambda:rcon.listener(38774)))
    proof.mkdir()
    s=ui.Session(client,proof,actor)


def start():
    require(cmd('list').startswith('There are 0 of a max of '),"initial roster")
    require(not (proof/"started").exists(),"already started")
    (proof/"started").touch(exist_ok=False)
    for rule in ('doMobSpawning','doWeatherCycle','doDaylightCycle'):
        cmd('gamerule '+rule+' false')
    cmd("time set noon")
    cmd("difficulty normal")
    require("Marked chunk" in cmd("forceload add 807 328"),"ticket")
    wait(lambda:'Test passed' in cmd('execute if loaded 807 101 328'),90)
    require('Successfully filled' in cmd('fill 800 101 320 815 101 335 minecraft:stone keep'),"floor")
    require("Test passed" in cmd("execute if block 807 101 328 minecraft:stone"),"floor check")
    s.wait_for("ready",lambda v:(v.get("screen") or {}).get("class","").endswith(("TitleScreen","JoinMultiplayerScreen")),timeout=400,retry_transport=True)
    with contextlib.redirect_stdout(io.StringIO()):
        s.join_server("127.0.0.1:25774",timeout=180)
    check()
    require('Teleported' in cmd(f'tp {actor} 807.5 102 328.5 0 30'),"on platform")
    cmd('gamemode survival '+actor)
    time.sleep(4)
    check()
    require('Changed the block' in cmd('setblock 807 102 331 coppermine:project_table{StationModules:[{id:"coppermine:toolmaking_module",count:1}]}'),"station")
    require('Unmarked chunk' in cmd('forceload remove 807 328'),"ticket release")
    time.sleep(2)
    wait(lambda:'entity data: "minecraft:written_book"' in cmd('data get entity '+actor+' Inventory[].id'),30)
    require("entity data: 0b" in cmd('data get entity '+actor+' Inventory[].Slot'),"only starter folio")
    require(s.state()['player']['health']==20 and not s.screen_class(),"healthy")
    require(s.state()['crosshair']['id']=='coppermine:project_table',"aim")
    print("verified join")
    print(s.status()["window"])
    print(s.state().get("crosshair"))


def buttons():
    return [(mcbotty.label_of(w),w.get('x'),w.get('y'),w.get('active')) for w in s.widgets() if w.get('visible') and mcbotty.label_of(w)]

def origin():
    return next((x-8,y-18) for label,x,y,_ in buttons() if label=='Placed item')

def bag():
    return {v['menu_index']:[v['item'].get('id'),v['item'].get('count')] for v in s.screen().get('slots',[]) if not v['item']['empty'] and v['menu_index']<42}

def send(*args):
    with contextlib.redirect_stdout(io.StringIO()):
        s.act('bench',*args)

def hotkey(key,mode="click"):
    send("raw-key","key.keyboard."+key,mode)
    time.sleep(.32)

@contextlib.contextmanager
def modifier(name):
    if name:hotkey("left."+name,"down")
    try:
        yield
    finally:
        if name:hotkey("left."+name,"up")

def pointer(x,y,click=False):
    send("mouse","click" if click else "move","--x",x,"--y",y)
    time.sleep(.8 if click else .45)

def offset(x,y):
    l,t=origin()
    return l+x,t+y

def button(label):
    w=next(w for w in s.widgets() if w.get('visible') and w.get('active') and mcbotty.label_of(w)==label)
    pointer(w['x']+w['width']//2,w['y']+w['height']//2,True)

def frame(name,xy,mod=None):
    require(not (proof/(name+'.png')).exists(),"frame name in use")
    with modifier(mod):
        pointer(*xy)
        with contextlib.redirect_stdout(io.StringIO()):
            s.frame(name,settle=4)
    print(name,bag())

def slot(i):
    return ec.point(s,i,origin())

def load(name):
    i=next(i for i,(item,count) in bag().items() if 3<=i<39 and item==name)
    with modifier("shift"):
        pointer(*slot(i),True)

def record(label):
    check()
    inv=cmd("data get entity "+actor+" Inventory").strip()
    require(inv.endswith("]"),"inventory truncated")
    inv=re.sub(r'components: \{"minecraft:written_book_content".*?\}, id: "minecraft:written_book"', 'id: "minecraft:written_book"',inv)
    loose=cmd('execute positioned 807 102 328 if entity @e[type=item,distance=..20]').strip()
    require("Test failed" in loose,"loose item or unknown query result")
    row=dict(label=label,bag=bag(),inventory=inv.split("entity data: ")[-1],
        armor=cmd("attribute "+actor+" minecraft:generic.armor get"),
        window=s.status()['window'],time=s.state()['world'].get("game_time"))
    with (proof/"ledger.jsonl").open("a") as f:
        print(json.dumps(row,sort_keys=True),file=f)
    print(label,row["armor"],str(row["bag"])[:355])
    return row

def tool():
    check()
    require(not s.screen_class() and s.state()['crosshair']['id']=='coppermine:project_table',"aim")
    send("key","key.hotbar.9","click")
    time.sleep(.4)
    send("key","key.use","click")
    time.sleep(1.4)
    if not any(b[0]=='Placed item' for b in buttons()):
        if not any(b[0]=='Equipment' for b in buttons()):
            button('More…')
        button('Equipment')
    print(origin(),bag())

def piece(kind,seq,maximum,xp,iron=0,copper=0,diamond=0):
    values={m:c for m,c in [('iron_ingot',iron),('copper_ingot',copper),('diamond',diamond)] if c}
    paid=','.join(f'"minecraft:{m}":{n}' for m,n in values.items())
    credits=','.join(f'"minecraft:{m}":[I;0,{n}]' for m,n in values.items())
    core=',CoreTier:1,Core:"minecraft:iron_ingot"' if iron>=4 else ''
    tag='Id:[I;0,740,764,%s],Protection:%sL,Investments:{%s},ArmorCredits:{%s}%s'%(seq,xp,paid,credits,core)
    return 'coppermine:clockwork_'+kind+'[minecraft:max_damage='+str(maximum)+',minecraft:custom_data={CopperEquipment:{'+tag+'}}]'

def equip(slot_name,stack,count=1):
    require(not s.screen_class(),"setup during screen")
    require("Test failed" in cmd(f"execute if items entity {actor} {slot_name} *"),"occupied or unknown slot")
    result=cmd(f'item replace entity {actor} {slot_name} with {stack} {count}')
    require("Replaced" in result,result[:140])

def threshold():
    check()
    equip("armor.head",piece("helmet",1,388,2304,0,1))
    equip("armor.chest",piece("chestplate",2,614,2304,31))
    equip("armor.legs",piece("leggings",3,517,2304,1,2))
    equip("armor.feet",piece("boots",4,600,2304,4,10))
    equip('hotbar.3','minecraft:iron_block',2)
    time.sleep(1.5)
    return record('threshold')

def terminal():
    equip('armor.chest',piece("chestplate",5,766,144,31,15,2))
    equip('hotbar.3','minecraft:iron_block',4)
    equip('hotbar.4','minecraft:gold_block')
    time.sleep(1.5)
    return record('terminal')


def resize(w,h):
    import belt_panels
    check()
    require(os.environ.get('DISPLAY')==':186' and os.environ.get('MINECLIENT_BRIDGE_ISOLATED_INPUT')=='true',"isolation")
    tree=subprocess.check_output(['xwininfo','-root','-tree'],text=True)
    require(len([x for x in tree.splitlines() if 'Minecraft' in x])==1,"window")
    belt_panels.resize(w,h)
    v=s.status()['window']
    require([v['width'],v['height'],v['gui_scale']]==[w,h,2],"unexpected scale")
    print("resized",origin(),v['gui_width'],v['gui_height'])

def apply(label,expected,shift=False):
    require(bag().get(2)==['coppermine:clockwork_chestplate',1],"preview unavailable")
    with modifier("shift" if shift else None):
        button(f'Apply · {expected}')
    return record(label)


def stow(indices):
    require(s.screen_class().endswith("inventory.InventoryScreen"),"inventory")
    v=s.status()['window']
    l,t=(v['gui_width']-176)//2,(v['gui_height']-166)//2
    for i in indices:
        require(bag()[i][0].startswith("coppermine:clockwork_"),"gear slot")
        with modifier("shift"):
            pointer(l+16,t+16+18*(i-5),True)
        require(i not in bag(),"still equipped")
    hotkey('escape')
    time.sleep(.6)
    record('stowed_'+str(len(indices)))


def refuse(label):
    require(1 in bag() and 2 not in bag(),"not refused")
    pre=record(label+'_before')
    for mod in (None,"shift"):
        with modifier(mod):
            pointer(*offset(129,116),True)
        now=record(label+('_shift' if mod else '_ordinary'))
        for key in ('bag','inventory','armor'):
            require(now[key]==pre[key],'refusal changed '+key)

def unload():
    with modifier('shift'):
        pointer(*slot(1),True)
    require(1 not in bag(),"material not returned")


def core():
    equip("armor.chest","coppermine:clockwork_chestplate[minecraft:max_damage=380,minecraft:damage=379]")
    equip("hotbar.3","coppermine:bronze_block",3)
    time.sleep(1)
    record("core")
    tool()
    button("Equipped item")
    load("coppermine:bronze_block")
    record("core_quote")

def finish():
    check()
    require(not s.screen_class(),"menu open")
    require('No force loaded chunks' in cmd('forceload query'),"ticket")
    with contextlib.redirect_stdout(io.StringIO()):
        s.disconnect()
    wait(lambda:cmd('list').startswith('There are 0 of a max of '),60)
    owner(server,rcon.server_process(server))
    require('Saved the game' in cmd('save-all flush'),"save")
    require(r.stop(),"shutdown")
    print("Saved and stopped",s.screen_class(),flush=True)
    hotkey("escape")
    wait(lambda:s.screen_class().endswith("TitleScreen"),25)
    print(buttons()[:9],flush=True)
    require(not any(rcon.listener(p) for p in [25774,25775]),"server running")
    button("Quit Game")



def stash(indices):
    hotkey("escape")
    time.sleep(1)
    send("key","key.inventory","click")
    time.sleep(1)
    stow(indices)


def measure():
    start()
    record("starter")
    threshold()
    tool()
    button("Equipped item")
    button("Next equipped slot: Chest: Clockwork Chestplate")
    load("minecraft:iron_block")
    record("threshold_quote")
    frame("threshold",slot(2))
    resize(640,480)
    frame("small-threshold",slot(2))
    frame("small-apply",offset(129,116))
    apply("threshold_paid",2)
    time.sleep(10)
    resize(1100,684)
    frame("threshold-wide-ctrl",offset(43,83),"control")
    stash([5,6,7,8])

    terminal()
    tool()
    button("Equipped item")
    load("minecraft:iron_block")
    record("cap_quote")
    resize(640,480)
    frame("cap-shift",slot(2),"shift")
    apply("cap_paid",2,True)
    frame("cap-refused",slot(2))
    frame("cap-item",offset(43,83),"control")
    refuse("iron_refusal")
    resize(1100,684)
    frame("cap-wide-item",offset(43,83),"control")
    unload()
    load("minecraft:gold_block")
    record("gold_quote")
    frame("gold",slot(2))
    apply("gold_paid",1)
    stash([6])

    core()
    resize(640,480)
    frame("core-small",slot(2))
    apply("bronze_1",1)
    time.sleep(12)
    frame("core-settled-result",slot(2),"shift")
    frame("core-settled-apply",offset(129,116),"shift")
    frame("core-settled-status",offset(88,64),"shift")
    resize(854,480)
    frame("core-mid-apply",offset(129,116),"shift")
    resize(1100,684)
    frame("core-wide-apply",offset(129,116),"shift")
    resize(640,480)
    apply("bronze_4",1,True)
    refuse("bronze_refusal")
    resize(1100,684)
    frame("bronze-wide",offset(43,83),"control")
    frame("bronze-disabled",offset(129,116))
    frame("bronze-hint",slot(1),"shift")
    unload()
    record("returned")
    hotkey("escape")
    time.sleep(1)
    record("closed")
    finish()


if __name__=="__main__":
    require(sys.argv[1:]==["--fresh-quote2"],"disposable fixture only")
    connect()
    measure()
