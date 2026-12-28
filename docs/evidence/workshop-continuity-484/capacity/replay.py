"""Full destination and identity checks. Use only on the fresh disposable pair in README."""
import contextlib
import json
import os
from pathlib import Path
import re
import time

import mcbotty
import rcon
import ui
from belt_reach import click, inventory_key, named, origin, press, slot_at
from industrial_line import put, read, require
from project_find_memory import close

WHO = "QA_Conductor"
WORN = '"neoforge:attachments"."curios:inventory".Curios[].StacksHandler.Stacks.Items[{id:"coppermine:work_belt"}].components."minecraft:custom_data"'
CURSOR = '"neoforge:attachments"."coppermine:workshop_cursor"'
SAND = "minecraft:sand"
out = Path(os.environ['OUT'])
out.mkdir(parents=True, exist_ok=True)
require(not any(out.iterdir()), 'use a new evidence directory')
game, server = Path(os.environ['C']), Path(os.environ['S'])
for path in (game, server):
    require((path/'.mcbotty-disposable').is_file(), 'disposable pair only')
require(rcon.properties(server).get('level-seed') == '484', 'wrong seed')
s = ui.Session(game, out, WHO)
r = rcon.Rcon.for_server(server)


def cmd(op):
    return r.command('execute in minecraft:overworld run ' + op).strip()


def entity(key):
    return cmd(f'data get entity {WHO} {key}').split('has the following entity data: ')[-1]


def item(name, amount, slot):
    return f'{{Slot:{slot},Type:{{id:"minecraft:{name}",count:1}},Quantity:{amount}}}'


def belt(x, quantity, spare=False):
    if spare:
        data = 'Pages:1,Stock:[' + item("clay_ball", 17, 2) + ']'
    else:
        data = ('Pages:5,BeltSocket:1b,BeltRefinery:{Overflow:"STOP",SharedTable:{StationModules:'
                '[{id:"coppermine:toolmaking_module",count:1}]}},Stock:[' + item("sand", quantity, 134) + ']')
    return ('coppermine:work_belt[minecraft:custom_data={BeltFormat:1,BeltId:[I;484,' +
            str(x) + ',128,' + ('2' if spare else '1') + '],' + data + '}]')


def table_pos(x):
    return f'{x} -60 128'


def stage(x, mode):
    require(not s.screen_class() and cmd('list').startswith('There are 1 of ') and '[484]' in cmd('seed'), 'solo fresh flat seed 484')
    require('Test passed' in cmd(f'execute if entity @a[name={WHO},gamemode=survival]'), 'Survival')
    for op in ('gamerule doMobSpawning false', 'gamerule doDaylightCycle false', 'time set noon',
               'difficulty peaceful', 'weather clear', f'tp {WHO} {x}.5 -60 131.5 180 21'):
        cmd(op)
    time.sleep(0.8)
    pos = table_pos(x)
    require('Test passed' in cmd(f'execute if block {pos} air'), 'occupied position')
    cmd(f'curios clear {WHO}')
    cmd(f'clear {WHO}')
    kind = 'advanced_refinery' if mode == 'plant' else 'project_table'
    put(cmd, pos, 'coppermine:' + kind + '[facing=south]')
    if mode in ('placed', 'out', 'in'):
        group = item('sand', 254 if mode == 'in' else 112, 26)
        require('Modified block data' in cmd(f'data modify block {pos} TableDrawerGroups set value [{group}]'), 'stock')
    quantity = 254 if mode == 'out' else 112
    require('Replaced slot' in cmd(f'curios replace belt 0 {WHO} with {belt(x,quantity)}'), 'wear')
    if mode in ('portable', 'placed'):
        for i in range(36):
            loc = f'hotbar.{i}' if i < 9 else f'inventory.{i-9}'
            stack = 'stone 16' if i < 2 else 'sand 62' if i == 2 else 'cobblestone 64'
            require('Replaced' in cmd(f'item replace entity {WHO} {loc} with {stack}'), loc)
    if mode in ('plant', 'mobile', 'table', 'engines'):
        require('Replaced' in cmd(f'item replace entity {WHO} hotbar.1 with {belt(x,17,True)}'), 'spare')
    time.sleep(0.8)


def screen():
    return s.screen_class().split('.')[-1]


def enter(mobile=False):
    if mobile:
        inventory_key(s)
    else:
        hit = s.state()['crosshair']
        require(hit['id'] in ('coppermine:project_table', 'coppermine:advanced_refinery'), 'aim')
        s.act('station', 'key', 'key.use', 'click')
        time.sleep(0.95)


@contextlib.contextmanager
def quiet():
    with (out / 'bridge.log').open('a') as log, contextlib.redirect_stdout(log):
        yield


def frame(label):
    with quiet():
        s.frame(label, 2)


def pick(xy):
    with quiet():
        click(s, *xy)
    time.sleep(0.25)


def shift(xy):
    with quiet():
        s.act('aim', 'mouse', 'move', '--x', xy[0], '--y', xy[1])
        s.act('shift', 'raw-key', 'key.keyboard.left.shift', 'down')
        try:
            click(s, *xy)
        finally:
            s.act('release', 'raw-key', 'key.keyboard.left.shift', 'up')
    time.sleep(0.3)


def visible():
    return [(mcbotty.label_of(w),w['x'],w['y'],w['width'],w.get('active')) for w in s.widgets()
            if w.get('visible') and mcbotty.label_of(w) in
            ('›','‹','<','>','Belt','Inventory','+ Belt','Engines','Workbench','More…')]


def stacks():
    return [(v['menu_index'],v['x'],v['y'],v['item']['id'],v['item']['count']) for v in s.screen()['slots']
            if v.get('active') and not v['item']['empty'] and v['item']['id'] != 'minecraft:cobblestone']


def upper_end():
    left, top = origin(s)
    for _ in range(4):
        pick((left + 174, top + 141))
    require(any(v[0] == 189 and v[3] == SAND for v in stacks()), "expected sand at slot 134")


def lower_end():
    with quiet():
        require(press(s, "Belt", 30), "lower Belt")
        for _ in range(4):
            if named(s, "›", 12)["active"]:
                require(press(s, "›", 12), "next lower")
    require(not named(s, "›", 12)["active"] and named(s, "‹", 12)["active"], "last of multiple pages")


def lower_cell():
    tab = named(s, "Belt", 30)
    return tab["x"] + 96, tab["y"] + 57


def cursor():
    value = cmd(f"execute if items entity {WHO} player.cursor *")
    if value == "Test failed":
        return 0
    require('Test passed' in value, value)
    return int(re.search(r"(\d+)$", value)[1])


def collect(x, mode, phase):
    text = entity("Inventory")
    bag = {}
    for ent in re.findall(r"\{[^{}]*\}", text):
        slot = re.search(r"Slot: (\d+)b", ent)
        if slot and int(slot[1]) < 36:
            bag[int(slot[1])] = (re.search(r'id: "minecraft:(\w+)"', ent)[1], int(re.search(r"count: (\d+)", ent)[1]))

    def counts(name):
        return {i:n for i,(k,n) in bag.items() if k == name}
    worn = entity(WORN)
    ident = [484, x, 128, 1]
    require('BeltId: [I; '+', '.join(map(str,ident))+']' in worn and worn.count('minecraft:sand') == 1, 'worn')
    belt_qty = int(entity(WORN + '.Stock[{Slot:134}].Quantity'))
    if mode != "portable":
        stock = read(cmd, table_pos(x), "TableDrawerGroups")
        require(stock.count('minecraft:sand') == 1 and 'Slot: 26' in stock, stock)
        drawer = int(re.search(r'Quantity: (\d+)', stock)[1])
    else:
        drawer = 0
    require(cmd(f'execute positioned {table_pos(x)} if entity @e[type=item,distance=..16]') == 'Test failed', 'drops')
    carried = cursor()
    saved = entity(CURSOR)
    if not carried:
        require('Found no elements' in saved, saved)
    sand = sum(counts('sand').values())
    held = cmd(f'clear {WHO} minecraft:sand 0')
    count = int(re.search(r"Found (\d+)",held)[1]) if "Found " in held else 0
    require(count == sand + (carried if SAND in saved else 0), (held, saved, sand))
    total = sand + belt_qty + drawer + (carried if SAND in saved else 0)
    require(total == {'portable':174, 'placed':286, 'in':366, 'out':366}[mode], total)
    row = dict(phase=phase, screen=screen(), menu=s.screen().get("container_id"), tick=s.state()["world"]["game_time"],
               worn=ident, belt134=belt_qty, drawer26=drawer, bagSlots=len(bag), sand=counts('sand'), totalSand=total,
               stone=counts('stone'), cursor=carried, ground=0, cobble=sum(counts('cobblestone').values()))
    if screen():
        page = next(v["menu_index"] for v in s.screen()["slots"] if v.get("active") and v["x"] == 8 and v["y"] == 90)
        row['upperFirst'] = page
        if mode in ('in','out'):
            row["lowerLast"] = not named(s,'›',12)['active'] and named(s,'‹',12)['active']
    if carried:
        row["attachment"] = saved
    with (out/(mode+'.jsonl')).open('a') as f:
        f.write(json.dumps(row)+'\n')
    print(mode, phase, belt_qty, drawer, counts('sand'), carried, flush=True)
    return row


def route(x, mode):
    enter(mode == 'portable')
    require(screen()=='ProjectTableScreen', screen())
    if mode == 'portable':
        upper_end()
    if mode in ('in','out'):
        lower_end()


def transfer(x, mode):
    hot = slot_at(s,64)
    upper = slot_at(s,36)
    lower = lower_cell() if mode in ('in','out') else None
    source = lower if mode == 'in' else upper
    def sample(name):
        frame(mode+'-'+name)
        return collect(x,mode,name)
    initial = sample('before')
    for name in ('partial','refused','repeat'):
        time.sleep(3.3)
        shift(source)
        row = sample(name)
        require(row['cursor'] == 0 and row['menu'] == initial['menu'], row)
    if lower:
        pick(upper if mode == 'in' else lower)
        sample('lift')
        pick(hot)
    else:
        pick(hot)
        sample('lift')
        pick(slot_at(s,65))
    sample('space')
    shift(source)
    sample('retry')
    with quiet():
        close(s)
    collect(x,mode,'closed')
    with quiet():
        route(x,mode)
    sample('reopened')
    with quiet():
        close(s)
    collect(x,mode,'final')


def notice(x):
    mode = 'out'
    stage(x,mode)
    with quiet():
        route(x,mode)
    source = slot_at(s,36)
    shift(source)
    time.sleep(3.3)
    shift(source)
    frame('notice-shift')
    collect(x, mode, 'control-refusal')
    pick(source)
    collect(x, mode, 'control-lift')
    time.sleep(3.3)
    with quiet():
        require(press(s, '+ Belt'), '+ Belt unusable')
        s.act('move off', 'mouse', 'move', '--x', 40, '--y', 240)
    frame('notice-add')
    collect(x, mode, 'control-plus')
    pick(source)
    collect(x, mode, 'control-return')
    with quiet():
        close(s)
    collect(x, mode, 'control-end')


def belt_check(x, mode, label, worn, held):
    """Verify distinct identity + stock in active Curios and the physical cursor or hotbar."""
    frame(mode+'-'+label)
    def code(i):
        return f'484,{x},128,{i}'
    def marker(i):
        return ('sand',112,134,5) if i==1 else ('clay_ball',17,2,1)
    other = 3-worn
    gear = entity(WORN)
    name,count,index,pages = marker(worn)
    require('BeltId:[I;'+code(worn)+']' in gear.replace(' ', ''), 'wrong belt')
    require(f'Pages: {pages}' in gear and f'Quantity: {count}' in gear and f'Slot: {index}' in gear
            and f'minecraft:{name}' in gear and ('BeltRefinery:' in gear) == (worn == 1), gear)
    label2,n,slot,p2 = marker(other)
    target = 'player.cursor' if held else 'hotbar.1'
    condition = ('coppermine:work_belt[minecraft:custom_data~{BeltId:[I;'+code(other)+'],Pages:'+
                 str(p2)+',Stock:['+item(label2,n,slot)+']}]')
    require(cmd(f'execute if items entity {WHO} {target} {condition}') == 'Test passed, count: 1',
            f'{target} missing belt {other}')
    require(cursor()==int(held), 'cursor')
    require('Found 1 matching' in cmd(f'clear {WHO} coppermine:work_belt 0'), 'cursor + bag belt count')
    require(cmd(f'execute positioned {table_pos(x)} if entity @e[type=item,distance=..16]') == 'Test failed', 'drops')
    sc=s.screen()
    base=next((v['menu_index'] for v in sc.get('slots',[]) if v.get('active') and v['x']==8 and v['y']==90), None)
    row=dict(phase=label, tick=s.state()['world']['game_time'],screen=screen(),menu=sc.get("container_id"),
             worn=code(worn),cursor=code(other) if held else None,hotbar1=None if held else code(other),
             sand134=112,clay2=17,ground=0,upperFirst=base,
             arrows=[(k,active) for k,_,_,_,active in visible() if k in ('‹','›','Inventory')])
    print(label, row['screen'],row['menu'], worn,target,base,row['arrows'],flush=True)
    with (out/(mode+'.jsonl')).open('a') as f:
        f.write(json.dumps(row)+'\n')


def worn_point():
    w=named(s,'+ Belt')
    return w['x']+23,w['y']-46


def belt_hotbar():
    if screen()=='InventoryScreen':
        sc=s.screen()
        hot=next(v for v in sc['slots'] if v['menu_index']==37)
        return (sc['gui_width']-176)//2+hot['x']+8, (sc['gui_height']-166)//2+hot['y']+8
    if screen()=='ProjectTableScreen':
        return slot_at(s,65)
    idx, = [v[0] for v in stacks() if v[3]=='coppermine:work_belt' and v[1] in (26,30)]
    return slot_at(s,idx)


def change(x,mode,old):
    hp=belt_hotbar()
    wp=worn_point()
    pick(hp)
    belt_check(x,mode,'lift'+str(old),old,True)
    pick(wp)
    time.sleep(0.75)
    belt_check(x,mode,'worn'+str(3-old),3-old,True)
    if screen()=='InventoryScreen':
        hp=belt_hotbar()
    pick(hp)
    belt_check(x,mode,'park'+str(old),3-old,False)


def headgear():
    for slot,kind in [('hotbar.2','iron'),('armor.head','diamond')]:
        require('Replaced' in cmd(f'item replace entity {WHO} {slot} with {kind}_helmet'), slot)


def helmet(x,mode):
    slot, = [v[0] for v in stacks() if v[3]=='minecraft:iron_helmet']
    bx, by = worn_point()
    bag=slot_at(s,slot)
    def sample(label,head,other,on_cursor):
        where='player.cursor' if on_cursor else 'hotbar.2'
        for k,v in [('armor.head',head),(where,other)]:
            require(cmd(f'execute if items entity {WHO} {k} {v}_helmet') == 'Test passed, count: 1', (k,v))
        require(cursor()==int(on_cursor),'helmet cursor')
        frame(mode+'-'+label)
        old=entity(WORN)
        require(f'BeltId: [I; 484, {x}, 128, 1]' in old and 'Quantity: 112' in old,'belt')
        row=dict(phase=label,screen=screen(),menu=s.screen()['container_id'],head=head,other=other,where=where,
                 belt=[484,x,128,1],sand134=112, arrows=[(k,a) for k,_,_,_,a in visible() if k in ('‹','›')])
        print(label,head,other,where,row['arrows'],flush=True)
        with (out/(mode+'-armor.jsonl')).open('a') as f:
            f.write(json.dumps(row)+'\n')
    sample('original','diamond','iron',False)
    pick(bag)
    sample('iron-up','diamond','iron',True)
    pick((bx-34,by-18))
    sample('diamond-up','iron','diamond',True)
    pick(bag)
    sample('parked','iron','diamond',False)
    pick(bag)
    pick((bx-34,by-18))
    pick(bag)
    sample('returned','diamond','iron',False)


def swaps(x,mode):
    mobile=mode in ('mobile','engines')
    belt_check(x,mode,'fifth',1,False)
    change(x,mode,1)
    with quiet():
        if mobile:
            close(s)
            enter(True)
        else:
            require(press(s,'Belt',30),'small belt')
    belt_check(x,mode,'short',2,False)
    change(x,mode,2)
    with quiet():
        if mobile:
            close(s)
            enter(True)
        else:
            require(press(s,'Belt',30),'large belt')
    belt_check(x,mode,'restored',1,False)
    with quiet():
        close(s)


def main():
    for x, mode in [(37, 'portable'), (42, 'placed'), (47, 'out'), (52, 'in')]:
        stage(x, mode)
        with quiet():
            route(x, mode)
        transfer(x, mode)
    notice(57)
    for x, mode in [(62, 'table'), (67, 'mobile'), (72, 'plant'), (77, 'engines'), (82, 'table')]:
        stage(x, mode)
        if x >= 77:
            headgear()
        with quiet():
            enter(mode in ('mobile', 'engines'))
            if mode == 'engines':
                require(press(s, 'Engines'), 'Engines')
            if mode == 'mobile':
                upper_end()
            else:
                lower_end()
        if x >= 77:
            helmet(x, 'engines' if x == 77 else 'placed')
        if x != 82:
            swaps(x, mode)
        else:
            with quiet():
                close(s)


if __name__ == '__main__':
    try:
        main()
    finally:
        r.close()
