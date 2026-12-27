"""Run beside a disposable McBotty loopback QA server, once per process. No players."""
from pathlib import Path
import json
import re
import sys
import time

sys.path.insert(0, str(Path("tools/mcbotty").resolve()))
import rcon
import world_files

site = Path("runs/qa-server-walk").resolve()
world = site/"world"
a = (810, 102, 332)
b = (2410, 102, 332)
feed = (809, 102, 332)
pump = (810, 102, 331)
east = (2411, 102, 332)
south = (2410, 102, 333)
north = (2410, 102, 331)
west = (2409, 102, 332)
iron, gold, water = "minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:water"
coal, lava = "minecraft:coal", "minecraft:lava"


def check(value, message):
    if not value:
        raise ValueError(message)


def xyz(p):
    return " ".join(map(str, p))


def packed(pos):
    x, y, z = pos
    return (x << 38) | (z << 12) | y


def wait(fn, seconds=140):
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        if result := fn():
            return result
        time.sleep(.35)
    raise TimeoutError("server or fixture state did not settle")


def guard():
    check((site/".mcbotty-disposable").is_file() and (site/"walk-639-only").is_file()
          and site == Path.cwd()/"runs/qa-server-walk" and not world.is_symlink(), "wrong root")
    cfg = rcon.properties(site)
    check(cfg["server-ip"] == "127.0.0.1" and cfg["server-port"] == "25678" and cfg["rcon.port"] == "25679"
          and cfg["level-type"].endswith(":flat") and cfg["level-seed"] == "639073"
          and cfg["level-name"] == "world", "wrong world")


def connect():
    global r, cmd, process
    guard()
    process = wait(lambda:rcon.server_process(site), 650)
    check(Path("/proc", str(process), "cwd").resolve() == site, "wrong process")
    r = rcon.Rcon.for_server(site, timeout=150)
    r.wait_ready(650)
    cmd = r.command
    expect("seed", "639073")
    expect("list", "There are 0 of a max of ")


def expect(command, target):
    result = cmd(command)
    check(target in result, (command[:120], result[:170]))
    return result


def mark(pos, add):
    x, _, z = pos
    if add:
        expect(f"forceload add {x} {z}", "Marked chunk")
        wait(lambda:"Test passed" in cmd("execute if loaded "+xyz(pos)))
    else:
        expect(f"forceload remove {x} {z}", "Unmarked chunk")


def tick():
    return int(expect("time query gametime", "The time is ").split("The time is ")[1])


def step(n):
    then = tick() + n
    cmd(f"tick step {n}")
    wait(lambda:tick() == then)
    check(tick() == then, "time moved past end of window")
    return then


def setblock(pos, block):
    expect("setblock "+xyz(pos)+" "+block+" keep", "Changed the block")


def get(pos, path):
    return expect("data get block "+xyz(pos)+" "+path, "block data: ").split("block data: ",1)[1].strip()


def put(pos, path, value):
    expect("data modify block "+xyz(pos)+" "+path+" set value "+value, "Modified block")


def stacks(entries):
    return "["+",".join('{Slot:%db,id:"%s",count:%d}' % (i, name, size)
                        for i, (name,size) in enumerate(entries))+"]"


def tank(liquid, amount):
    return 'create:fluid_tank{Size:1,Height:1,Window:1b,TankContent:{Fluid:{id:"%s",amount:%d}}}' % (liquid, amount)


def extra(domain, side, target, settings):
    return '{Domain:"%s",Arm:"%s",Target:"%s",Rule:1,%s}' % (domain, side, target, settings)


def install():
    setblock(feed,"minecraft:barrel{Items:"+stacks([(iron,64),(iron,32),(gold,64),(gold,16)])+"}")
    setblock(pump,tank(water,6000))
    for pos in [east,south]:
        setblock(pos, "minecraft:barrel{Items:"+stacks([(coal,64)]*27)+"}")
    for pos in [north,west]:
        setblock(pos,tank(lava,4000))
    for pos, peer in [(a,b),(b,a)]:
        setblock(pos,"coppermine:remote_conduit{RemotePeer:"+str(packed(peer))+"L}")

    def outlet(priority, channel=0):
        return 'Insert:1b,Extract:0b,InsertChannel:%db,Priority:%d' % (channel, priority)
    put(b,"Ports","{item:{east:{"+outlet(10)+"},south:{"+outlet(1)+"}},fluid:{north:{"
        +outlet(1)+"},west:{"+outlet(10)+"}}}")
    put(b,"BlockFaces","["+",".join(extra(domain,side,target,outlet(priority,1)) for domain,side,target,priority
        in [("item","east","west",10),("item","south","north",1),
            ("fluid","north","south",1),("fluid","west","east",10)])+"]")

    def pull(channel, filt, speed):
        return ('Insert:0b,Extract:1b,Control:"ALWAYS",ExtractChannel:%db,Speed:%db,ExtractFilter:{Limit:1b,%s}'
                % (channel, speed, filt))
    def item(name, floor, channel):
        return pull(channel,"Items:"+stacks([(name,floor)]),7)
    def fluid(channel):
        return pull(channel,'Fluids:[{Slot:0b,id:"minecraft:water",amount:1000}]',6)
    put(a, "Ports","{item:{west:{"+item(iron,7,0)+"}},fluid:{north:{"+fluid(0)+"}}}")
    put(a, "BlockFaces","["+extra("item","west","east",item(gold,5,1))+","
        +extra("fluid","north","south",fluid(1))+"]")


def counts(values):
    out = {}
    for name, count in values:
        out[name] = out.get(name, 0) + int(count)
    return out


def read(pos):
    dry = pos in (feed,east,south)
    txt = get(pos,"Items" if dry else "TankContent")
    check(txt.count("{") == txt.count("}") and len(txt) < 3600, "truncated read")
    keys = re.findall(r'id: "([^"]+)"', txt)
    sizes = re.findall(r'(?:count|amount): ([0-9]+)', txt)
    check(len(sizes)==len(keys) and len(sizes)==len(re.findall(r"\bid: ",txt)), txt[:90])
    return counts(zip(keys,sizes))


def snapshot(label, expected, remote=True):
    start = tick()
    values = [read(p) for p in ([feed,pump,east,south,north,west] if remote else [feed,pump])]
    check(tick()==start, "not frozen")
    print(json.dumps(dict(phase=label,tick=start,stocks=values)),flush=True)
    check(values==expected,label)
    check(get(a,"RemotePeer")==str(packed(b))+"L","source pairing")


base = [{iron:96, gold:80}, {water:6000}]
blocked = base+[{coal:1728}, {coal:1728}, {lava:4000}, {lava:4000}]
opened = base+[{}, {}, {}, {}]
final = [{iron:7, gold:5}, {water:1000}, {gold:75}, {iron:89}, {water:5000}, {}]

def before():
    expect("forceload query","No force loaded chunks")
    for pos in (a,b):
        mark(pos,True)
    cmd("difficulty peaceful")
    cmd("gamerule doMobSpawning false")
    expect("tick freeze","The game is frozen")
    install()
    snapshot("fresh",blocked)
    step(120)
    snapshot("warm",blocked)
    check(get(b,"RemotePeer")==str(packed(a))+"L","peer not reciprocal")
    for pos in (b,a):
        mark(pos,False)


def after():
    expect("forceload query","No force loaded chunks")
    mark(a,True)
    expect("tick freeze","The game is frozen")
    snapshot("cold",base,False)
    for i in range(5):
        expect("execute unless loaded "+xyz(b)+" run time query gametime","The time is ")
        step(40)
    expect("execute unless loaded "+xyz(b)+" run time query gametime","The time is ")
    snapshot("absent",base,False)
    mark(b,True)
    step(60)
    snapshot("blocked",blocked)
    expect("data remove block "+xyz(b)+" RemotePeer","Modified block")
    for pos in (east,south):
        put(pos,"Items","[]")
    for pos in (west,north):
        put(pos,"TankContent","{}")
    put(b,"Ports.item.south.Priority","20")
    put(b,"Ports.fluid.north.Priority","20")
    put(b,'BlockFaces[{Domain:"fluid",Arm:"north",Rule:1}].Priority',"20")
    step(60)
    snapshot("split",opened)
    put(b,"RemotePeer",str(packed(a))+"L")
    step(120)
    snapshot("reconnected",final)
    step(100)
    snapshot("reserve",final)
    for pos in (b,a):
        mark(pos,False)


def archive(phase):
    guard()
    check(not rcon.server_process(site) and all(not rcon.listener(x) for x in (25678,25679)),"live")
    check(not world_files.read(world/"data/chunks.dat")["data"]["Forced"],"tickets retained")
    check(not list((world/"playerdata").glob("*.dat")),"foreign player")
    blocks={}
    for x,y,z in (a,b):
        chunk=world_files.chunk(world/"region",x>>4,z>>4)
        blocks.update({(p['x'],p['y'],p['z']):p for p in chunk["block_entities"]})
    for pos,peer in [(a,b),(b,a)]:
        check(blocks[pos]["RemotePeer"]==packed(peer),"peer")
    stocks=[]
    for pos in (feed,pump,east,south,north,west):
        data=blocks[pos]
        stack=data.get("TankContent",{}).get("Fluid")
        values=([stack] if stack else data.get("Items",[]))
        stocks.append(counts((x["id"], x.get("count", x.get("amount"))) for x in values))
    check(stocks==(blocked if phase=="before" else final),stocks)
    check(len(blocks[a]["BlockFaces"])==2 and len(blocks[b]["BlockFaces"])==4,"saved rules")
    print(json.dumps(dict(phase=phase+"-offline",stocks=stocks,tickets=[],closed=True)),flush=True)


if __name__ == "__main__":
    phase, = sys.argv[1:]
    check(phase in ("before","after"),"before or after")
    connect()
    check((site/"before.complete").exists()==(phase=="after"),"missing or repeated phase")
    if phase=="after":
        check(int((site/"before.complete").read_text())!=process,"not a fresh process")
    (site/(phase+".started")).touch(exist_ok=False)
    print(json.dumps(dict(phase=phase, revision=Path("commit639").read_text().strip(),
                          jar=Path("digest639").read_text().strip())), flush=True)
    if phase=="before":
        before()
    else:
        after()
    expect("forceload query","No force loaded chunks")
    expect("save-all","Saved the game")
    check(r.stop(timeout=200),"stop")
    archive(phase)
    with (site/(phase+".complete")).open("x") as out:
        print(process,file=out)
