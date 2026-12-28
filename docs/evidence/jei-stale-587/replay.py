"""Reproduction of #587 on disposable McBotty worlds. Read README.md before use."""
from pathlib import Path
from types import SimpleNamespace
import sys,json,re,time
if not __debug__ or sys.argv[1:] not in (['observed'],['plain']):
    raise SystemExit("python3 -B .../replay.py observed|plain")
traced=sys.argv[1]=='observed'
from collections import Counter
sys.path[:0]=['tools/mcbotty','tools/mcbotty/scenarios']
import ui,rcon,coppermine_client as mc,jei
from refinery_two_players import Refinery, POS, REFINERY, close, require
from belt_jei_mixed import PISTON_GRID as recipe, PISTON, view, points, bag_empty, counts
from recovery_stop import stop_and_verify
root=Path(__file__).parent
base=root/'evidence'
assert root.resolve().is_relative_to(Path('.local').resolve()) and not base.exists()
assert (root/'address').read_text().startswith('127.0.0.1:')
srv=Path('runs/qa-server-jei587' + ('' if traced else 'plain'))
alpha,beta=[Path('runs/qa-client-jei587'+which) for which in ('a','b')]
assert all((p/mc.MARKER).is_file() for p in [srv,alpha,beta])
assert rcon.properties(srv)['server-ip']=='127.0.0.1'
r=Refinery(SimpleNamespace(alpha=alpha,bravo=beta,server=srv,evidence=base))
r.rtt=0
r.rcon=rcon.Rcon.for_server(srv,timeout=90)
a,b=r.players
assert (a.name,b.name)==('Delta587','Echo587')
rc=r.rcon
def log(row):
    with (base/'trial.jsonl').open('a') as f:
        print(json.dumps(dict(mono_ns=time.monotonic_ns(),**row)),file=f)
def cmd(command):
    result=rc.command(command)
    with (base/'reads.jsonl').open('a') as f:
        print(json.dumps([time.monotonic_ns(),command,result]),file=f)
    return result
def tick():
    return int(re.search(r'(\d+)$',cmd('time query gametime'))[1])
def snap():
    p=srv/'jeitrace587.jsonl'
    if not traced:
        assert not p.exists() and not (srv/'mods/jeitrace587.jar').exists()
        return []
    return [json.loads(x) for x in p.read_text().splitlines() if x.strip()]
def join():
    rc.wait_ready(820)
    assert cmd('list').startswith('There are 0 ') and not snap()
    for command in ('difficulty peaceful','gamerule doDaylightCycle false','gamerule doMobSpawning false',
                    'gamerule spawnChunkRadius 0','time set noon','weather clear','coppermine difficulty'):
        print(cmd(command).splitlines()[0])
    for s,address in zip((a,b),[(root/'address').read_text(),r.address]):
        s.act('ready','wait-ready','--timeout',740)
        for _ in range(240):
            if s.screen_class().endswith(('TitleScreen','DisconnectedScreen','JoinMultiplayerScreen')):break
            time.sleep(1)
        assert not s.status()['in_world']
        s.join_server(address,timeout=730)
        time.sleep(2)
        print(cmd("list"),s.screen_class(),s.state()['player']['gamemode'])
    assert json.loads((srv/'ops.json').read_text())==[]
def setup():
    assert 'Test passed' in cmd(f'execute if block {POS} minecraft:air')
    for s,coord in [(a,'6.5 -60 1.5 0 29.2'),(b,'6.5 -60 5.5 180 29.2')]:
        assert bag_empty(s) and not s.screen_class()
        print(cmd(f'tp {s.name} {coord}'))
    time.sleep(.75)
    print(cmd(f'setblock {POS} {REFINERY}'))
    assert "Test passed" in cmd(f"execute if block {POS} {REFINERY}")
    for i,item in enumerate(recipe):
        cmd(f'item replace entity {a.name} inventory.{i} with {item}')
    cmd(f'item replace entity {a.name} hotbar.8 with {PISTON}')
    time.sleep(.65)
    r.both(r.open)
    time.sleep(.75)
    print('STATION',cmd(f'data get block {POS}')[:640])
    for s in (a,b):
        print('PLAYER',s.name,cmd(f'data get entity {s.name} Inventory')[:640])
        print('VIEW',view(s,False,PISTON))
    log(dict(stage='setup',tick=tick()))

def leave(s):
    if s.status()['in_world']:
        s.act('release','release-all')
        s.disconnect()
        time.sleep(2)
    for _ in range(6):
        assert not s.status()['in_world']
        screen=s.screen_class().split('.')[-1]
        if screen in ('DisconnectedScreen','JoinMultiplayerScreen'): s.click('exit','Back')
        elif screen=='TitleScreen':
            try: s.click('exit','Quit Game')
            except (SystemExit,ConnectionError):pass
            return
        else:break
        time.sleep(2)
    raise Exception('not quit')


iron='minecraft:iron_ingot'
gold='minecraft:gold_ingot'
wanted=sorted(set(recipe+[PISTON,gold]))
def stock():
    start=tick()
    table=cmd(f'data get block {POS}')
    assert f'id: "{REFINERY}"' in table
    grid=cmd(f'data get block {POS} CopperlineRefiner.SharedTable.Items')
    loose=cmd(f'execute positioned {POS} as @e[type=item,distance=..16] run data get entity @s Item')
    players={}
    gear=''
    for s in (a,b):
        inside=cmd(f'data get entity {s.name} Inventory')
        assert 'has the following entity data' in inside
        gear+=inside
        bag=counts(inside,wanted,True)
        cursor=Counter()
        for item in wanted:
            total=cmd(f'clear {s.name} {item} 0')
            m=re.search(r'Found (\d+)',total)
            assert m or 'No items were found' in total,total
            n=(int(m[1]) if m else 0)-bag.get(item,0)
            assert n>=0,(item,inside,total)
            if n:cursor[item]=n
        players[s.name]=dict(bag=bag,cursor=dict(cursor))
    groups=re.findall(r'\b(?:Stock|TableDrawerGroups): \[(.*?)\]',gear+table)
    stored=sorted(item for item in wanted if any(f'"{item}"' in g for g in groups))
    cells=[None]*9
    for entry in re.findall(r'\{[^{}]*\}',grid):
        i=int(re.search(r'Slot: (\d+)',entry)[1])
        name=re.search(r'id: "([^"]+)"',entry)[1]
        number=int(re.search(r'count: (\d+)',entry)[1])
        assert cells[i] is None
        cells[i]=[name,number]
    return dict(start=start,end=tick(),cells=cells,grid=counts(grid,wanted),table=counts(table,wanted),
                players=players,stored=stored,loose=counts(loose,wanted),
                any_drop='has the following entity data' in loose)
def audit(stage,expected,frames=False,closed=False,extra=None,carried=None):
    time.sleep(.75)
    info=stock()
    views={}
    if closed:
        assert not a.screen_class() and not b.screen_class()
    else:
        for s in (a,b):
            assert s.screen_class().endswith('ProjectTableScreen'),s.screen_class()
            views[s.name]=view(s,False,PISTON)
        if frames:r.both(lambda s:s.frame(stage,2))
    log(dict(stage=stage,server=info,views=views,trace_rows=len(snap())))
    print('AUDIT',stage,info['start'],info['end'],info['grid'],info['players'])
    assert info['table']==info['grid'] and not info['stored'] and not info['loose'] and not info['any_drop'],info
    total=Counter(info['grid'])
    for who,p in info['players'].items():
        total.update(p['bag'])
        total.update(p['cursor'])
        assert p['cursor']==(carried or {}).get(who,{}),p
    assert total==Counter(recipe+[PISTON]+(extra or [])),total
    assert info['cells']==[[item,1] if item else None for item in expected],info['cells']
    for who,v in views.items():
        assert not v['storage'] and v['grid']==info['cells'],(who,v)
        observed=Counter()
        for item,n in v['bag'].values():observed[item]+=n
        assert observed==info['players'][who]['bag'],(who,observed)
        expected_preview=[PISTON,1] if expected==recipe else (['minecraft:iron_nugget',9] if expected==partial else ['minecraft:gold_nugget',9] if expected==[gold]+[None]*8 else None)
        assert v['preview']==expected_preview,(who,v['preview'])
    return info
def click(s,slot,label):
    x,y=points(s)[slot]
    s.press(label,x,y)
    time.sleep(.36)
def pick(s,item):
    return next(i for i,v in view(s,False,PISTON)['bag'].items() if v[0]==item)
def put(s,item,slot,label):
    click(s,pick(s,item),label+'-pick')
    click(s,slot,label+'-place')
def reopen(stage,expected,extra=None):
    r.both(close)
    audit(stage+'-closed',expected,closed=True,extra=extra)
    r.both(r.open)
    return audit(stage+'-reopen',expected,frames=True,extra=extra)
empty=[None]*9
partial=[iron]+[None]*8
def lookup(stage):
    x,y=points(a)[pick(a,PISTON)]
    a.act(stage,'mouse','move','--x',x,'--y',y)
    a.frame(stage+'-lookup',3)
    a.act(stage,'raw-key','key.keyboard.r','click')
    time.sleep(1.2)
    assert jei.report(a)
    button=jei.turn_to(a,stage,'transfer',recipe=PISTON)
    assert button['state']=='enabled',button
    x,y=jei.centre(button['matches'][0])
    a.act(stage,'mouse','move','--x',x,'--y',y)
    a.frame(stage+'-ready',4)
    button=jei.find(a,'transfer',recipe=PISTON)
    assert button['state']=='enabled',button
    log(dict(stage=stage+'-ready',tick=tick(),button=button))
    return button
def attempt(stage):
    before=len(snap())
    button=jei.find(a,'transfer',recipe=PISTON)
    assert len(button['matches'])==1,button
    a.frame(stage+'-press',1)
    button=jei.find(a,'transfer',recipe=PISTON)
    start=tick()
    log(dict(stage=stage+'-press',tick=start,button=button,trace_rows=before))
    a.press(stage+'-press',*jei.centre(button['matches'][0]))
    time.sleep(.6)
    after=snap()
    log(dict(stage=stage+'-clicked',tick=tick(),screen=a.screen_class(),trace_rows=len(after)))
    print('PRESS',stage,start,button['state'],a.screen_class(),[t.get('accepted') for t in after[before:]])
    return button['state']
def back(stage):
    time.sleep(1)
    a.frame(stage+'-response',4)
    if jei.report(a):
        a.act(stage,'raw-key','key.keyboard.escape','click')
        time.sleep(.8)
    assert a.screen_class().endswith('ProjectTableScreen'),a.screen_class()
def gate(on):
    if on:
        assert not (root/'ack').exists()
        (root/'hold').touch(exist_ok=False)
    else:(root/'hold').unlink(missing_ok=True)
    for _ in range(100):
        if (root/'ack').exists()==on:return
        time.sleep(.02)
    raise RuntimeError("gate failed")

def seed(stage):
    audit(stage+'-start',empty)
    put(a,iron,1,stage+'-seed')
    audit(stage+'-partial',partial,frames=True)
def unmake(stage):
    assert [v[0] for v in view(a,False,PISTON)['grid']]==recipe
    assert view(a,False,PISTON)['preview']==[PISTON,1]
    assert not view(b,False,PISTON)['bag']
    a.act(stage,'raw-key','key.keyboard.left.shift','down')
    try:
        for i in range(1,10):click(a,i,stage+'-recover')
    finally:a.act(stage,'raw-key','key.keyboard.left.shift','up')
    audit(stage+'-empty',empty,frames=True)
def take(stage,replace=None):
    assert view(b,False,PISTON)['grid'][0]==[iron,1]
    if replace:click(b,pick(b,replace),stage+'-replace')
    click(b,1,stage+'-take')
    click(b,37,stage+'-deposit')
    m=cmd(f'data get block {POS} CopperlineRefiner.SharedTable.Items')
    n=cmd(f'data get entity {b.name} Inventory')
    sv=view(b,False,PISTON)
    assert counts(m,wanted)==({replace:1} if replace else {}),m
    assert counts(n,wanted,True)=={iron:1},n
    assert sv['bag'][37]==[iron,1] and sv['grid'][0]==([replace,1] if replace else None)
    log(dict(stage=stage+'-withdrawn',tick=tick(),grid=m,bag=counts(n,wanted,True),view=sv))
def settled(stage):
    lookup(stage)
    take(stage)
    b.frame(stage+'-withdrawn',1)
    time.sleep(3)
    assert attempt(stage)=='disabled'
    back(stage)
def restore(stage):
    put(b,iron,1,stage+'-restore')
    audit(stage+'-restored',partial)
    lookup(stage)
    attempt(stage)
    back(stage)
    audit(stage+'-recovered',recipe,frames=True)
def held_take(stage,replace=None):
    # Cache pointers before pausing. The ordinary left clicks are the same as belt_jei_mixed.
    from belt_reach import click as press_cell
    v=view(b,False,PISTON)
    assert v['grid'][0]==[iron,1]
    assert not v['bag'] or (replace and v['bag']=={37:[replace,1]})
    coords=points(b)
    lookup(stage)
    gate(True)
    try:
        if replace:press_cell(b,*coords[37])
        press_cell(b,*coords[1])
        press_cell(b,*coords[37])
        m=cmd(f'data get block {POS} CopperlineRefiner.SharedTable.Items')
        n=cmd(f'data get entity {b.name} Inventory')
        assert counts(m,wanted)==({replace:1} if replace else {}),m
        assert counts(n,wanted,True)=={iron:1},n
        sv=view(b,False,PISTON)
        assert sv['bag'][37]==[iron,1] and sv['grid'][0]==([replace,1] if replace else None)
        log(dict(stage=stage+'-withdrawn',tick=tick(),grid=m,bag=counts(n,wanted,True),view=sv))
        ui.together(lambda:b.frame(stage+'-withdrawn',1),lambda:attempt(stage))
        assert (root/'ack').exists()
    finally:
        gate(False)
    back(stage)


def main():
    join()
    for s in [a,b]:
     assert [(x['slot'],x['id']) for x in s.state()['player']['inventory'] if not x['empty']]==[(0,'minecraft:written_book')]
     print(cmd(f'clear {s.name} minecraft:written_book 1'))
    time.sleep(.8)
    setup()
    if traced:
        seed('control')
        assert not snap()
        audit('control-checked',partial)
        lookup('control')
        attempt('control')
        back('control')
        assert len(snap())==2 and snap()[1]['accepted']
        audit('control-result',recipe,frames=True)
        reopen('control',recipe)
        unmake('control')
        seed('settled')
        settled('settled')
        audit('settled-result',empty,frames=True)
        reopen('settled',empty)
        put(b,iron,1,'held-return')
        audit('held-partial',partial,frames=True)
        assert len(snap())==2
        held_take('held')
        audit('held-result',empty,frames=True)
        reopen('held',empty)
        restore('retry')
        reopen('retry',recipe)
        assert len(snap())==6 and snap()[5]['accepted']
        unmake('retry')
    r.both(close)
    audit('swap-original',empty,closed=True)
    assert 'has the following entity data' in cmd('data get entity Echo587 Inventory')
    print(cmd(f'item replace entity {b.name} inventory.0 with {gold}'))
    time.sleep(.75)
    r.both(r.open)
    audit('swap-start',empty,extra=[gold])
    put(a,iron,1,'swap-seed')
    audit('swap-partial',partial,frames=True,extra=[gold])
    held_take('swap',gold)
    wrong=recipe.copy()
    wrong[4]=gold
    audit('swap-result',wrong,frames=True,extra=[gold])
    reopen('swap',wrong,extra=[gold])
    r.both(close)
    audit('swap-finish',recipe[:4]+[gold]+recipe[5:],closed=True,extra=[gold])
    r.both(leave)
    time.sleep(2)
    assert cmd('list').startswith('There are 0 ')
    print('STOPPED',stop_and_verify(srv,rc))
    (root/'done').touch()

if __name__=='__main__':
    main()
