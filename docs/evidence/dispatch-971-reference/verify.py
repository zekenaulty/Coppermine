from pathlib import Path
import json, re
from collections import Counter
h=Path(__file__).parent
def stock(r, xyz):
    lines=[s for s in r['server'] if s.startswith(xyz+' has the following block data: [')]
    assert len(lines)==1, (xyz,lines)
    c=Counter()
    for qty,item in re.findall(r'count: (\d+), Slot: \d+b, id: "([a-z:_]+)"', lines[0]):
        c[item]+=int(qty)
    return dict(c)
cu,iron,sheet='minecraft:copper_ingot','minecraft:iron_ingot','create:copper_sheet'
for run in ("ref5w", "ref5c"):
    d=h/f'frames{run}'
    def read(n):return json.loads((d/f'{n}-state.json').read_text())
    def verify(n,w,e):
        r=read(n)
        assert stock(r,'-1, 81, 0')==w and stock(r,'1, 81, 0')==e, (n,w,e,r)
        assert r['inventory']==initial['inventory']
        print(run,n,w,e)
    initial=read('changed')
    assert initial==read('cancel')
    ports=next(s for s in initial['server'] if s.startswith("0, 81, 0 has"))
    for v in ('west:', 'Extract: 1b', 'Insert: 1b', 'InsertChannel: 1b', 'InsertFilter: {Items: [{count: 1, Slot: 0b, id: "create:copper_sheet"', 'ExtractFilter: {Items: [{count: 1, Slot: 0b, id: "minecraft:iron_ingot"'):
        assert v in ports,(v,ports)
    verify('cancel',{}, {})
    verify('east',{}, {})
    verify('wait',{cu:17},{sheet:4,iron:7})
    for n in ['arrive','pasted','tabs','cycled']:verify(n,{cu:17,sheet:4},{iron:7})
    ps=next(s for s in read('pasted')['server'] if s.startswith("0, 81, 0 has"))
    assert 'InsertChannel:' not in ps and 'minecraft:copper_ingot' in ps and ps.count('create:copper_sheet')==2
    assert 'minecraft:water' in ' '.join(read('tabs')['server'])
    assert read('tabs')==read('cycled')
    if run=='ref5w' and (d/'stop-control.json').exists():
        stop=json.loads((d/'stop-control.json').read_text());restart=json.loads((d/'resume-control.json').read_text())
        assert 'count: 2, id: "minecraft:copper_ingot"' in str(stop['server'])
        assert stock(restart,'6, 81, 6')=={sheet:3,iron:5} and 'Found no elements matching HeldItem' in restart['server']
    if run in ('ref2w','ref5c','ref5w'):
        press=read('resumed' if run=='ref2w' else 'press')
        if run=='ref5c':
            assert stock(press,'6, 81, 6')=={sheet:2,iron:5}
            later=read('settled')
            assert press['inventory']==later['inventory']
            for prefix in ['6, 81, 7 has', '5, 81, 7 has']:
                earlier=next(line for line in press['server'] if line.startswith(prefix))
                if prefix.startswith('5,'):
                    assert 'Cursor: 1' in earlier
                    earlier=earlier.replace('Cursor: 1','Cursor: 2')
                assert earlier==next(line for line in later['server'] if line.startswith(prefix))
            press=later
        assert stock(press,'6, 81, 6')=={sheet:3,iron:5},press
        assert 'Found no elements matching HeldItem' in press['server']
        print('Press supplied two ingots. Three sheets total, five iron, empty Depot.')
