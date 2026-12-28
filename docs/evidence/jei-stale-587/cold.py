"""Read stopped saves. Exact plain stacks in the shared table and both bags."""
from pathlib import Path
import json,sys
sys.path.insert(0,'tools/mcbotty')
import world_files as w

def read(prefix):
    d=Path('runs')/('qa-server-'+prefix)/'world'
    assert (d.parent/'.mcbotty-disposable').exists()
    chunk=w.chunk(d/'region',0,0)
    tile,=[x for x in chunk['block_entities'] if (x['x'],x['y'],x['z'])==(6,-60,3)]
    assert tile['id']=='coppermine:advanced_refinery'
    assert not tile['Speed'] and not tile['EngineGeneratedRpm']
    stock=tile['CopperlineRefiner']['SharedTable']
    assert set(stock)=={'Items'}
    actors={}
    for p in (d/'playerdata').glob('*.dat'):
        q=w.read(p)
        assert q['playerGameType']==0
        assert q['Pos'][0:2]==[6.5,-60.0]
        who={1.5:'Delta587',5.5:'Echo587'}[q['Pos'][2]]
        assert who not in actors
        actors[who]=[i for i in q['Inventory'] if i['Slot']<36]
        assert all(not z for z in stocks(q['Inventory']))
    assert len(actors)==2
    return {'lastUpdate':chunk['LastUpdate'],'cells':sorted(stock['Items'],key=lambda v:v['Slot']),'players':actors,'loadedStock':[]}

def stocks(obj):
    if isinstance(obj,dict):
        for key,val in obj.items():
            if key in ('Stock','TableDrawerGroups'): yield val
            yield from stocks(val)
    if isinstance(obj,list):
        for x in obj: yield from stocks(x)

if __name__=='__main__':
    for name in sys.argv[1:]:
        out=read(name)
        with open(Path(__file__).parent/(name+'-save.json'),'x') as f:
            json.dump(out,f,indent=2,sort_keys=True)
        print(name,out['lastUpdate'],len(out['cells']),out['players'])
