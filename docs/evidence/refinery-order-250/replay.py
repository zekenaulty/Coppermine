"""Refine and Smelt. Use only on the marked, isolated #250 pair. See README.md."""
from collections import Counter
import contextlib
import json
import os
from pathlib import Path
import re
import time

import mcbotty
import rcon
import ui
from belt_reach import named, press
from industrial_line import put, read, require
from passive import JointWatch
from project_find_memory import close

WHO = 'QA_Conductor'
BELT = '"neoforge:attachments"."curios:inventory".Curios[].StacksHandler.Stacks.Items[{id:"coppermine:work_belt"}].components."minecraft:custom_data"'
RECOVERY = '"neoforge:attachments"."coppermine:workshop_cursor"'
MESH = 'coppermine:copper_mesh'
ORE = 'minecraft:raw_iron'
STICK = 'minecraft:stick'
out, trace = Path(os.environ['OUT']), Path(os.environ['TRACE'])
game, server = Path(os.environ['C']), Path(os.environ['S'])
for path in (game, server):
    require((path/'.mcbotty-disposable').is_file(), 'marked disposable pair only')
require((game.name, server.name) == ('qa-client-f250r', 'qa-server-f250r'), 'wrong QA pair')
require(rcon.properties(server)['server-ip'] == '127.0.0.1', 'private loopback only')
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


def cmd(op):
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


def fixture(x, view):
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
    require('Changed the block' in cmd(f'setblock {pos(x+1)} redstone_block'), 'lock')
    put(cmd, f'{x} -61 128', 'minecraft:lava', 'grass_block')
    cfg = ['NoCobble:1b','NoDeepslate:1b','Overflow:"STOP"',
           'FluidPool:[{id:"minecraft:water",amount:1000},{id:"minecraft:lava",amount:1000}]',
           'WaterEngines:{Rpm:16,Mills:[{id:"coppermine:industrial_heavy_water_mill",count:1}]}']
    shared = ['TableItemSides:{back:"products"}','TableItemTransfer:{back:"to_block"}']
    cfg.append('SharedTable:{'+','.join(shared)+'}')
    put(cmd, pos(x), 'coppermine:advanced_refinery[facing=south]{CopperlineRefiner:{'+','.join(cfg)+'}}')
    time.sleep(0.8)


def open_view(x, view):
    for _ in range(60):
        hit = s.state()['crosshair']
        if hit.get('x') == x and hit.get('id') == 'coppermine:advanced_refinery':
            break
        time.sleep(.12)
    require(hit.get('x') == x and hit.get('id') == 'coppermine:advanced_refinery', 'aim')
    with quiet():
        s.act('open', 'key', 'key.use', 'click')
        time.sleep(1.4)
        if not s.screen_class().endswith('PlantScreen'):
            require(press(s,view,62), 'cannot reach '+view)
    time.sleep(0.4)
    active = {v['menu_index'] for v in s.screen()['slots'] if v.get('active')}
    require((1 if view=='Refine' else 75) in active, 'wrong screen')


def point(index):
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


def state(x, view, phase):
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
    require(cmd(f'execute positioned {pos(x)} if entity @e[type=item,distance=..16]')=='Test failed','drops')
    t1 = tick()
    total = Counter()
    for stock in [bag,groups,*stocks.values()]:
        add_counts(total,stock)
    if held:
        total[held[0]]+=held[1]
    expected = Counter({'minecraft:diamond_helmet':1,'minecraft:shield':1,STICK:4})
    ref = view=='Refine'
    expected[MESH if ref else ORE] = 1 if ref else 31
    require(total==expected, (phase,total,expected,plant))
    screen = s.screen()
    visible = {slot['menu_index']:[slot['item']['id'],slot['item']['count']] for slot in screen.get('slots',[])
               if slot['active'] and not slot['item']['empty'] and slot['item']['id']!='minecraft:cobblestone'}
    return dict(phase=phase,ticks=[t0,t1],menu=screen.get('container_id'),client=visible,
                bag={k:v for k,v in bag.items() if v[0]!='minecraft:cobblestone'},cursor=held,belt=belt['BeltId'],
                brass=belt['Stock'][0]['Quantity'],drawer=groups,barrel={},ground=0,heat=plant.get('HeatWork',0),
                **stocks,normalized=dict(total))


def key(down):
    status, reply = s.bridge.call('POST','/control/raw-key',
        {'key':'key.keyboard.left.shift','action':'down' if down else 'up'})
    require(status==200 and reply['down']==down,reply)


def page_end(initial):
    with quiet():
        require(press(s,'Belt',30),'Belt')
        if initial:
            for _ in range(4):
                if named(s,'›',12)['active']:
                    require(press(s,'›',12),'forward')
        arrows = [bool(named(s,mark,12)['active']) for mark in ('‹','›')]
        mouse((15,85),action='move')
        require(press(s,'Inventory',56),'Inventory')
    return arrows


relay = Path(os.environ['RELAY'])
variant = os.environ['VARIANT']
require(variant in ('control','probe'), 'label')
require((game/'mods/refinerytrace.jar').is_file() == (variant == 'probe'), 'observer presence')
# Block 2 reverses the order. Eight in and eight out per block.
ORDER = [('Refine',0), ('Smelt',100), ('Smelt',0), ('Refine',100)]


def hold(delay):
    require(delay in (0,100), 'outside bounded delay')
    (relay/'request').write_text(str(delay))
    time.sleep(.55)
    require((relay/'current').read_text()==str(delay), 'relay setting')


def guarded_stock(x, view, start):
    """Each successful execute chain tests the machine and reads inventory within one command."""
    bank, item, n = ('Meshes', MESH, 1) if view == 'Refine' else ('TrayIn', ORE, 31)
    condition = f'data block {pos(x)} CopperlineRefiner.{bank}.Items[{{id:"{item}",count:{n}}}]'
    samples = []
    for test in ('if', 'unless'):
        response = cmd(f'execute {test} {condition} run data get entity {WHO} Inventory')
        if not response:
            continue
        inventory = data(response.split('has the following entity data: ')[-1])
        bag = sum(a['count'] for a in inventory if 0 <= a['Slot'] < 36 and a['id'] == item)
        station = n if test == 'if' else 0
        require(station + bag == n, ('guarded custody', test, station, bag))
        samples.append([station, bag, round((time.monotonic_ns() - start) / 1e6, 2)])
    return samples


def transfer(x, view, source, hot, target):
    points = [point(i) for i in (hot,target)]
    pt = point(source)
    away = (15,85)
    mouse(away,action='move')
    mark = trace.stat().st_size
    with JointWatch(s.status()['window'],points,out/'pixels') as camera:
        key(True)
        try:
            start, stop, ok = mouse(pt)
        finally:
            key(False)
        cleared = mouse(away,action='move')[1]
        # Read the authoritative pair while replies can still be in flight. Bracket every read.
        samples = []
        guarded = []
        while time.monotonic_ns()-start < 510_000_000:
            if variant == 'probe':
                guarded.extend(guarded_stock(x,view,start))
            t0 = tick()
            live = data(raw(x))
            bank = 'Meshes' if view=='Refine' else 'TrayIn'
            plant = sum(a['count'] for a in live.get(bank,{}).get('Items',[]))
            bag = sum(a['count'] for a in entity('Inventory') if 0<=a['Slot']<36 and a['id'] in (MESH,ORE))
            t1 = tick()
            samples.append([t0,t1,plant,bag,round((time.monotonic_ns()-start)/1e6,2)])
            time.sleep(.038)
        time.sleep(max(.3, .93-(time.monotonic_ns()-start)/1e9))
    with trace.open('rb') as f:
        f.seek(mark)
        lines=f.read().decode(errors='replace').splitlines()
    log=[line.split('INVENTORY INPUT (#250) ')[-1] for line in lines if 'INVENTORY INPUT (#250)' in line]
    packets=[line.split('REFINERY_OBS ')[-1] for line in lines if 'REFINERY_OBS ' in line]
    result = dict(click=source,observed=[hot,target],issuedNs=start,responseMs=round((stop-start)/1e6,2),
                clearMs=round((cleared-start)/1e6,2),handled=ok,frames=camera.rows(start),
                samples=samples,trace=log,observer=packets)
    if variant == 'probe':
        result['guarded'] = guarded
    return result


def trial(i, x, view, delay):
    path=out/f'{i}-{view}-{delay}.json'
    require(not path.exists(), 'new trial')
    hold(delay)
    fixture(x,view)
    open_view(x,view)
    ref=view=='Refine'
    target,cell,bank,lot=(1,1,'Meshes',[MESH,1]) if ref else (75,0,'TrayIn',[ORE,31])
    run=dict(variant=variant, index=i, x=x, view=view, oneWayMs=delay, window=s.status()['window'],
             states=[],events=[])
    def sample(label):
        row=state(x,view,label)
        run['states'].append(row)
        path.write_text(json.dumps(run)+'\n')
        require(not row['cursor'] and not row['drawer'] and not row['heat'], 'custody')
        return row
    run['initial']=page_end(True)
    require(run['initial']==[True,False], 'page 5')
    menu=sample('start')['menu']
    for pair in range(8):
        for deposit in (True,False):
            hot=36 if pair==0 and deposit else 42
            phase=('in' if deposit else 'out')+str(pair)
            e=transfer(x,view,hot if deposit else target,hot,target)
            e['phase']=phase
            run['events'].append(e)
            row=sample(phase)
            require(row['menu']==menu and row[bank]==({cell:lot} if deposit else {}), phase)
            require((deposit and 8 not in row['bag']) or (not deposit and row['bag'][8]==lot), 'inventory')
            require(row['client']=={35:[STICK,4],target if deposit else 42:lot}, 'settled display')
            require(len(e['trace'])==1 and 'QUICK_MOVE' in e['trace'][0], ('trace',e['trace']))
            require(bool(e['observer'])==(variant=='probe'), ('observer',e['observer']))
            time.sleep(max(0, 1.30-(time.monotonic_ns()-e['issuedNs'])/1e9))
        print(variant,i,view,delay,pair+1,flush=True)
    run['return']=page_end(False)
    require(run['initial']==run['return'],'page changed')
    with quiet():
        close(s)
    time.sleep(.45)
    sample('closed')
    open_view(x,view)
    sample('reopened')
    with quiet():
        close(s)
    time.sleep(.45)
    sample('end')
    print('closed',i,flush=True)


if __name__=='__main__':
    try:
        if os.environ.get('DIRECT') == '1':
            # After disconnecting the relay client, join the dedicated port directly.
            # Still check that the now unused relay is set to zero.
            require(variant == 'probe', 'direct supplement is instrumented')
            for i, v in enumerate(['Refine', 'Smelt', 'Smelt', 'Refine'] * 2, 8):
                trial(i, 98 + (i - 8) * 5, v, 0)
        else:
            for i, (v, d) in enumerate(ORDER + ORDER[::-1]):
                trial(i, (18 if variant == 'control' else 58) + i * 5, v, d)
    finally:
        r.close()
