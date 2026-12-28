"""Refine and Smelt. Use a fresh, isolated, marked pair per GUI scale."""
from collections import Counter
import contextlib
import json
import os
from pathlib import Path
import re
import threading
import time

import mcbotty
import rcon
import ui
from belt_reach import named, press
from industrial_line import put, read, require
from passive import Watch
from project_find_memory import close

WHO = 'QA_Conductor'
BELT = '"neoforge:attachments"."curios:inventory".Curios[].StacksHandler.Stacks.Items[{id:"coppermine:work_belt"}].components."minecraft:custom_data"'
RECOVERY = '"neoforge:attachments"."coppermine:workshop_cursor"'
MESH = 'coppermine:copper_mesh'
ORE = 'minecraft:raw_iron'
STICK = 'minecraft:stick'
FINE = 'coppermine:washed_iron_grain_pile'
IRON = 'minecraft:iron_ingot'
KELP = 'minecraft:kelp'
DRY = 'minecraft:dried_kelp'
DRAWER = ('drawer','drawidle','longdrawer')
IDLE = ('idle','drawidle','wait')
EXPORT = ('race','drawer','longdrawer','long')
HELD = ('held','wait')
RUNS = ('idle','timed','race','drawer','drawidle','wait','held','longdrawer','long')
CASES = [('Refine','empty'), ('Smelt','empty'), ('Refine','full'), ('Smelt','full'),
         ('Refine','idle'), ('Smelt','idle'), ('Refine','timed'), ('Smelt','timed'),
         ('Refine','race'), ('Smelt','race'), ('Refine','drawer'),
         ('Refine','drawidle'), ('Smelt','wait'), ('Smelt','held'),
         ('Refine','wait'), ('Refine','held'), ('Smelt','long'), ('Refine','longdrawer')]
out, trace = Path(os.environ['OUT']), Path(os.environ['TRACE'])
game, server = Path(os.environ['C']), Path(os.environ['S'])
for path in (game, server):
    require((path/'.mcbotty-disposable').is_file(), 'marked disposable pair only')
require(rcon.properties(server)['level-seed'] == '484', 'expected seed 484')
require(trace.is_file(), 'trace log must be readable')
require(rcon.properties(server)['level-type'].replace(chr(92), '') == 'minecraft:flat', 'flat only')
out.mkdir(exist_ok=True, parents=True)
require(not any(out.iterdir()), 'new output directory only')
s = ui.Session(game, out, WHO)
r = rcon.Rcon.for_server(server)


@contextlib.contextmanager
def quiet():
    with (out/'bridge.log').open('a') as f, contextlib.redirect_stdout(f):
        yield


# Keep concurrent read-only command replies separate during the burst trigger.
command_lock = threading.Lock()


def cmd(op):
    with command_lock:
        return r.command('execute in minecraft:overworld run ' + op).strip()


def data(tag):
    # Plain fixture stacks only. Reject unrecognised text rather than silently dropping a count.
    tag = re.sub(r'\[[BIL];', '[', tag)
    tag = re.sub(r'([{,]\s*)([A-Za-z_][A-Za-z_0-9]*):',r'\1"\2":',tag)
    tag = re.sub(r'(-?\d+)[sfFLbdB](?=[\]},]|$)', r'\1', tag)
    return json.loads(tag)


def entity(key, default=None):
    x = cmd(f'data get entity {WHO} {key}')
    if x.startswith('Found no elements') and default is not None:
        return default
    return data(x.split('has the following entity data: ')[-1])


def tick():
    return int(cmd('time query gametime').split()[-1])


def pos(x):
    return f'{x} -60 128'


def raw(x):
    return read(cmd, pos(x), 'CopperlineRefiner')


def gate(x, locked):
    block = 'redstone_block' if locked else 'air'
    require('Changed the block' in cmd(f'setblock {pos(x+1)} {block}'), 'gate')


def stack(i, key, n):
    return f'{{Slot:{i},id:"{key}",count:{n}}}'


def fixture(x, view, kind):
    require(not s.screen_class() and s.status()['in_world'], 'start with no menu open')
    require('[484]' in cmd('seed') and cmd('list').startswith('There are 1 of '), 'solo seed 484')
    require('Test passed' in cmd(f'execute if entity @a[name={WHO},gamemode=survival]'), 'Survival')
    for op in ('gamerule doMobSpawning false','gamerule doDaylightCycle false','time set noon',
               'difficulty peaceful','weather clear',f'tp {WHO} {x}.5 -60 131.5 180 21'):
        cmd(op)
    time.sleep(0.7)
    for p in (pos(x),pos(x+1),f'{x} -60 127'):
        require(cmd(f'execute if block {p} air')=='Test passed', 'use an unused site')
    require(cmd(f'execute if block {x} -61 128 grass_block')=='Test passed', 'fresh flat ground')
    cmd(f'curios clear {WHO}')
    cmd(f'clear {WHO}')
    for place, item in [('armor.head','diamond_helmet'), ('weapon.offhand','shield'),
                        ('hotbar.1','stick 4'), ('hotbar.2',MESH if view=='Refine' else ORE+' 31')]:
        require('Replaced' in cmd(f'item replace entity {WHO} {place} with {item}'), place)
    belt = ('coppermine:work_belt[minecraft:custom_data={BeltFormat:1,Pages:5,BeltId:[I;484,'+str(x)+',128,3],'
            'Stock:[{Slot:134,Type:{id:"create:brass_sheet",count:1},Quantity:13}]}]')
    require('Replaced slot' in cmd(f'curios replace belt 0 {WHO} with {belt}'), 'wear')
    if kind in RUNS:
        if view == 'Smelt' or kind in DRAWER:
            for i in range(36):
                if i in (1,2,8):
                    continue
                target = f'hotbar.{i}' if i<9 else f'inventory.{i-9}'
                require('Replaced' in cmd(f'item replace entity {WHO} {target} with cobblestone 64'),target)
            partial = DRY if view == 'Smelt' else IRON
            require('Replaced' in cmd(f'item replace entity {WHO} hotbar.8 with {partial} 58'), 'room')
    gate(x,True)
    put(cmd, f'{x} -61 128', 'minecraft:lava', 'grass_block')
    cfg = ['NoCobble:1b','NoDeepslate:1b','Overflow:"STOP"',
           'FluidPool:[{id:"minecraft:water",amount:1000},{id:"minecraft:lava",amount:1000}]',
           'WaterEngines:{Rpm:16,Mills:[{id:"coppermine:industrial_heavy_water_mill",count:1}]}']
    shared = ['TableItemSides:{back:"products"}','TableItemTransfer:{back:"to_block"}']
    if kind in RUNS and view=='Refine':
        cfg.append('Meshes:{Size:7,Items:['+stack(1,MESH,1)+']}')
    if kind in IDLE:
        if view == 'Refine':
            shared.append('TableDrawerGroups:[{Slot:0,Type:{id:"'+IRON+'",count:1},Quantity:16}]')
        else:
            cfg.append('TrayOut:{Size:9,Items:['+stack(0,DRY,16)+']}')
    elif kind == 'full':
        if view == 'Refine':
            cfg.append('Meshes:{Size:7,Items:['+stack(1,MESH,1)+']}')
        else:
            cfg.append('TrayIn:{Size:9,Items:['+','.join(stack(i,ORE,64) for i in range(9))+']}')
    elif kind in RUNS:
        if view == 'Refine':
            shared.append('TableDrawerGroups:[{Slot:0,Type:{id:"'+FINE+'",count:1},Quantity:16}]')
        else:
            cfg.append('TrayIn:{Size:9,Items:['+stack(0,KELP,16)+']}')
    cfg.append('SharedTable:{'+','.join(shared)+'}')
    put(cmd, pos(x), 'coppermine:advanced_refinery[facing=south]{CopperlineRefiner:{'+','.join(cfg)+'}}')
    time.sleep(0.8)


def open_view(x, view):
    hit = s.state()['crosshair']
    require(hit.get('x') == x and hit.get('id') == 'coppermine:advanced_refinery', 'aim')
    with quiet():
        s.act('open', 'key', 'key.use', 'click')
        time.sleep(0.8)
        if not s.screen_class().endswith('PlantScreen'):
            require(press(s,view,62), 'cannot reach '+view)
    time.sleep(0.4)
    active = {v['menu_index'] for v in s.screen()['slots'] if v.get('active')}
    require((1 if view=='Refine' else 75) in active, 'wrong screen')


def frame(name):
    with quiet():
        s.frame(name, 2)


def point(index):
    if s.screen_class().endswith('ProjectTableScreen'):
        from belt_reach import slot_at
        return slot_at(s,index)
    tab = named(s,'Inventory',56)
    cell, = [v for v in s.screen()['slots'] if v.get('active') and v['menu_index']==index]
    return tab['x']-11+cell['x']+8,tab['y']-129+cell['y']+8


def mouse(pt, button=0, action='click'):
    req = dict(action=action,button=button,x=pt[0],y=pt[1])
    start = time.monotonic_ns()
    status,response = s.bridge.call('POST','/control/mouse',req)
    end = time.monotonic_ns()
    require(status==200 and response.get('ok'), response)
    if action=='click':
        require(response.get('handled') and response['pressed'] and response['released'], response)
    return (start,end,response.get('handled'))



def occupied(items):
    return {i['Slot']:[i['id'],i['count']] for i in items if i.get('count')}


def add_counts(counter, stacks):
    for key,n in stacks.values():
        counter[key] += n


def state(x, view, kind, phase):
    t0 = tick()
    inventory = entity('Inventory')
    bag = occupied([i for i in inventory if i['Slot'] < 36 or i['Slot'] == 103])
    # Only native inventory slots. Slot 94 is a mirror of the Curios attachment.
    belt = entity(BELT)
    require(belt['BeltId']==[484,x,128,3] and belt['Pages']==5 and
            belt['Stock']==[{'Slot':134,'Quantity':13,'Type':{'id':'create:brass_sheet','count':1}}],belt)
    require(bag[103]==['minecraft:diamond_helmet',1] and bag[-106]==['minecraft:shield',1], 'equipment')
    cur = entity(RECOVERY,{})
    check = cmd(f'execute if items entity {WHO} player.cursor *')
    expect = 'Test passed, count: '+str(cur['count']) if cur else 'Test failed'
    require(check==expect,(check,expect))
    held = [cur['id'], cur['count']] if cur else None
    plant = data(raw(x))
    groups = {v['Slot']:[v['Type']['id'],v['Quantity']] for v in plant.get('SharedTable',{}).get('TableDrawerGroups',[])}
    stocks = {key:occupied(plant.get(key,{}).get('Items',[])) for key in ('Meshes','TrayIn','TrayOut','KilnBay')}
    require(not any(plant.get(k) for k in ('TrayProducts','WashProducts','HeatProducts')), 'pending products')
    require(not plant.get('SharedTable',{}).get('Items'), 'unexpected grid stock')
    barrel = {}
    if kind in EXPORT and phase!='start':
        barrel = occupied(data(read(cmd,f'{x} -60 127','Items')))
    require(cmd(f'execute positioned {pos(x)} if entity @e[type=item,distance=..16]')=='Test failed','drops')
    t1 = tick()
    total = Counter()
    for stock in [bag,groups,barrel,*stocks.values()]:
        add_counts(total,stock)
    if held:
        total[held[0]]+=held[1]
    expected = Counter({'minecraft:diamond_helmet':1,'minecraft:shield':1,STICK:4})
    ref = view=='Refine'
    if ref:
        expected[MESH] = 1 + int(kind!='empty')
    else:
        expected[ORE] = 31 + (576 if kind=='full' else 0)
    if kind in RUNS:
        if not ref or kind in DRAWER:
            expected['minecraft:cobblestone']=33*64
            expected[IRON if ref else DRY]=58
        expected[IRON if ref else DRY]+=16
    for key,product in [(FINE,IRON),(KELP,DRY)]:
        if total[key]:
            total[product]+=total.pop(key)
    require(total==expected, (phase,total,expected,plant))
    screen = s.screen()
    visible = {slot['menu_index']:[slot['item']['id'],slot['item']['count']] for slot in screen.get('slots',[])
               if slot['active'] and not slot['item']['empty'] and slot['item']['id']!='minecraft:cobblestone'}
    return dict(phase=phase,ticks=[t0,t1],menu=screen.get('container_id'),client=visible,
                bag={k:v for k,v in bag.items() if v[0]!='minecraft:cobblestone'},cursor=held,belt=belt['BeltId'],
                brass=belt['Stock'][0]['Quantity'],drawer=groups,barrel=barrel,ground=0,heat=plant.get('HeatWork',0),
                **stocks,normalized=dict(total))


def key(down):
    status, reply = s.bridge.call('POST','/control/raw-key',
        {'key':'key.keyboard.left.shift','action':'down' if down else 'up'})
    require(status==200 and reply['down']==down,reply)


def trace_lines(offset):
    with trace.open('rb') as f:
        f.seek(offset)
        return [line.split('INVENTORY INPUT (#250) ')[-1] for line in f.read().decode(errors='replace').splitlines()
                if 'INVENTORY INPUT (#250)' in line]


def page_end(label, initial):
    with quiet():
        require(press(s,'Belt',30),'Belt')
        if initial:
            for _ in range(4):
                if named(s,'›',12)['active']:
                    require(press(s,'›',12),'forward')
        arrows = [bool(named(s,mark,12)['active']) for mark in ('‹','›')]
        mouse((15,85),action='move')
        if label:
            frame(label)
        require(press(s,'Inventory',56),'Inventory')
    return arrows


def event(index, observe, button=0, shift=False, taps=1, delay=.62, before=None, hover=0, camera=Watch):
    points = [point(i) for i in observe]
    xy = point(index)
    away=(15,85)
    window=s.status()['window']
    mouse(away,action='move')
    mark=trace.stat().st_size
    requests=[]
    with camera(window,points,out/'pixels') as watch:
        if shift:
            key(True)
        try:
            gate_record = before() if before else None
            for _ in range(taps):
                requests.append(mouse(xy,button))
        finally:
            if shift:
                key(False)
        if hover:
            time.sleep(hover)
        moved=mouse(away,action='move')[1]
        time.sleep(delay)
    zero=requests[0][0]
    to_ms=lambda t: round((t-zero)/1e6,2)
    logs=trace_lines(mark)
    return dict(slot=index,button=button,shift=shift,observed=observe,xy=xy,
                mouse=[[to_ms(a),to_ms(b),c] for a,b,c in requests],clearMs=to_ms(moved),
                trigger=gate_record,trace=logs,frames=watch.rows(zero))


def result(view,kind,x):
    stem=f'{view}-{kind}'
    ledger=out/(stem+'.json')
    require(not ledger.exists(), 'fresh output per run')
    obj=dict(view=view,kind=kind,x=x,window=s.status()['window'],states=[],events=[])
    def save():
        ledger.write_text(json.dumps(obj,ensure_ascii=False)+'\n',encoding='utf-8')
    def sample(phase):
        row=state(x,view,kind,phase)
        obj['states'].append(row)
        save()
        print(stem,phase,row['ticks'],row['cursor'],row['heat'],flush=True)
        return row
    def act(phase,*args,**kwargs):
        ev=event(*args,**kwargs)
        ev['phase']=phase
        obj['events'].append(ev)
        return sample(phase)
    fixture(x,view,kind)
    open_view(x,view)
    obj['initial']=page_end(stem+'-page' if kind=='empty' else None,True)
    require(obj['initial']==[True,False], 'page five')
    ref=view=='Refine'
    target=1 if ref else 75
    sample('start')
    if kind=='empty':
        split=act('split',35,[35,target],button=1)
        require(split['cursor']==[STICK,2],split)
        for i in range(3):
            row=act('invalid'+str(i),target,[35,target],delay=2.18)
            require(row['cursor']==[STICK,2],row)
            if i==0:
                frame(stem+'-refused')
        require(act('park',35,[35,target])['cursor'] is None,'park')
        src=36
        for i in range(3):
            row=act('insert'+str(i),src,[src,target],shift=True)
            require((row['Meshes'] if ref else row['TrayIn']),row)
            row=act('withdraw'+str(i),target,[42,target],shift=True)
            src,=[k+34 for k,v in row['bag'].items() if v[0]==(MESH if ref else ORE)]
            require(34<=src<=42,src)
    elif kind=='full':
        frame(stem+'-start')
        for i in range(3):
            row=act('full'+str(i),36,[36,target],shift=True,delay=2.18)
            require(row['bag'][2]==([MESH,1] if ref else [ORE,31]),row)
    else:
        timed_run(x,view,kind,stem,obj,act,sample)
    if kind in DRAWER:
        obj['return']=page_end(stem+'-back',False)
        sample('back')
    else:
        obj['return']=page_end(stem+'-return' if kind in ('race','held') else None,False)
        require(obj['return']==[True,False],'page lost')
    with quiet():
        close(s)
    sample('closed')
    open_view(x,view)
    sample('reopened')
    with quiet():
        close(s)
    sample('end')
    save()
    return obj



def timed_run(x,view,kind,stem,obj,act,sample):
    ref = view=='Refine'
    idle = kind in IDLE
    extraction = kind in EXPORT
    done = IRON if ref else DRY
    barrel_pos = f'{x} -60 127'

    def wait_heat(limit):
        for _ in range(300):
            work = data(raw(x)).get('HeatWork',0)
            if 0 < work <= limit:
                return work
            time.sleep(.04 if limit<3 else .10)
        raise RuntimeError(f'no heat below {limit}')

    if not idle:
        gate(x,False)
        wait_heat(153)
        if extraction:
            put(cmd,barrel_pos,'minecraft:barrel')
    sample('running')
    # The same occupied cursor and deliberate refusal before the timed arrival or idle burst.
    against=2 if ref else 75
    row=act('split',35,[35,against],button=1)
    require(row['cursor']==[STICK,2], 'split failure')
    def refuse(**options):
        row=act('invalid',against,[35,against],**options)
        require(row['cursor']==[STICK,2] and not row['TrayIn'],'bad item entered the plant')

    if kind not in HELD:
        refuse(delay=2.18)
        require(not act('park',35,[35,against])['cursor'],'park')
    if kind in DRAWER:
        with quiet():
            require(press(s,'Workbench',62),'drawer reach')
        time.sleep(.6)
        require(s.screen_class().endswith('ProjectTableScreen'),'drawer')
    target=10 if kind in DRAWER else 1 if ref else 84
    point(target)
    if not idle:
        wait_heat(28)
    mouse((15,85),action='move')
    frame(stem+'-before')
    sample('before')

    if kind in HELD:
        def arrival():
            if not idle:
                work=wait_heat(1.5)
            else:
                time.sleep(.4)
                work=0
            return dict(heat=work,tick=tick())
        refuse(delay=1.4,before=arrival,hover=.88)
        held=sample('settled')
        require(held['heat']==0 and not held['KilnBay'], 'work not settled')
        frame(stem+'-after')
        require(not act('park',35,[35,against])['cursor'],'park')
        return

    # Interleave read-only, tick-bracketed world samples with the burst. Keep the GUI thread independent.
    readings=[]
    spans=[]
    errors=[]
    finish=threading.Event()
    def sampler():
        conn=rcon.Rcon.for_server(server)
        def ask(op):
            with command_lock:
                return conn.command('execute in minecraft:overworld run '+op).strip()
        try:
            while not finish.is_set():
                start=time.monotonic_ns()
                t0=int(ask('time query gametime').split()[-1])
                snap=data(read(ask,pos(x),'CopperlineRefiner'))
                carried=ask(f'data get entity {WHO} Inventory[{{Slot:8b}}]')
                hot=0 if carried.startswith('Found no elements') else data(carried.split('has the following entity data: ')[-1])['count']
                dest=data(read(ask,barrel_pos,'Items')) if extraction else []
                t1=int(ask('time query gametime').split()[-1])
                spans.append((start,time.monotonic_ns()))
                produced = (sum(g['Quantity'] for g in snap.get('SharedTable',{}).get('TableDrawerGroups',[])
                                if g['Type']['id']==IRON) if ref else
                            sum(g['count'] for g in snap.get('TrayOut',{}).get('Items',[]) if g['id']==DRY))
                mesh=sum(g['count'] for g in snap.get('Meshes',{}).get('Items',[]) if g['id']==MESH)
                readings.append([t0,t1,snap.get('HeatWork',0),produced,hot,sum(g['count'] for g in dest if g['id']==done),mesh])
                finish.wait(.045)
        except Exception as exc:
            errors.append(str(exc))
        finally:
            conn.close()

    watch=threading.Thread(target=sampler,daemon=True)
    origin=[]
    def trigger():
        if not idle:
            wait_heat(6)
        watch.start()
        if not idle:
            work=wait_heat(1.5)
        else:
            time.sleep(.45)
            work=0
        point_of_issue=dict(heat=work,tick=tick())
        origin.append(time.monotonic_ns())
        return point_of_issue
    try:
        # Main Workbench and drawer use different slot indices.
        receive=72 if kind in DRAWER else 42
        event_row=event(target,[target,receive],shift=True,taps=72 if kind.startswith('long') else 12,delay=2.32,before=trigger)
        event_row['phase']='burst'
        obj['events'].append(event_row)
    finally:
        finish.set()
        if watch.ident is not None:
            watch.join(4)
    obj['samples']=readings
    obj['msFromTrigger']=[[round((a-origin[0])/1e6,2),round((b-origin[0])/1e6,2)] for a,b in spans]
    require(readings and not errors and not watch.is_alive(), errors)
    sample('burst')
    time.sleep(1.2)
    after=sample('settled')
    frame(stem+'-after')
    require(after['heat']==0 and not after['KilnBay'] and not after['cursor'],'unsettled')
    if kind in DRAWER:
        with quiet():
            require(press(s,view,62),'return to Refine')
        time.sleep(.5)


if __name__ == '__main__':
    try:
        for i, (view, mode) in enumerate(CASES):
            site = 142 if mode == 'timed' and view == 'Refine' and s.status()['window']['gui_scale'] == 3 else 52 + 5 * i
            result(view, mode, site)
    finally:
        r.close()
