"""Audit the activation receipts without launching a client. Run beside activation.txt."""
from collections import Counter
from pathlib import Path
import re

rows=(Path(__file__).parent/'activation.txt').read_text().splitlines()
first,second='\n'.join(rows).split('--- new client process ---')
assert first.count("click Paste connection")==8 and second.count("click Paste connection")==7
for part in (first,second):
    assert "All dimensions are saved" in part and "BUILD SUCCESSFUL" in part
def audit(part,lot):
    return [s.split('audit building=')[1] for s in part.splitlines()
            if s.startswith('RESTART971 %d t='%lot) and 'audit building=' in s]
before,after=audit(first,7)[-1],audit(second,7)
assert "guides=1 current=1 configured=8/15 restore=false trained=false plaque=true" in before
assert before==after[0] and before.replace('plaque=true','plaque=false') in after
assert before==[s for s in after if 'configured=8/15' in s][-1]
assert 'serial=- guides=0 current=0 configured=15/15 restore=true trained=true plaque=true' in after[-1]
assert 'valid plan near=true reach=true hit=true' in second and 'identical neighbor NBT' in second
assert "That is not a marked conduit" in second and 'click Fit plaque' in second
assert audit(first,8)[0]==audit(second,8)[-1]
assert all('current=0 configured=0/4 restore=false trained=false plaque=true' in a for a in audit(first+second,8))
assert 'load=128.0/256.0' in second and 'load=224.0/256.0' in second
assert "job=conduit" in second and second.count("click >")==2 and "click Confirm changes" in second

def items(contents):
    return Counter({}) if not contents else sum((Counter({k:int(n)}) for k,n in
        (pair.rsplit("x",1) for pair in contents.split(','))),Counter())
previous=Counter()
first_scrap=None
next_roll=None
active=False
start=None
for row in rows:
    if 'command feed 7 8' in row: active=True
    if not active: continue
    if 'RESTART971 action' in row:
        assert sum(previous.values())==8, 'another driver action before eighth delivery'
        break
    if not row.startswith('RESTART971 7 t=') or 'foreign=[' not in row: continue
    tick=int(row.split('t=')[1].split()[0])
    if start is None and 'bin=[golden_sheetx8,cogwheelx40,large_cogwheelx40,iron_nuggetx40]' in row:
        assert 'iron=[copper_ingotx8]' in row and 'foreign=[]' in row
        start=tick
    now=items(row.split('foreign=[')[1].split(']')[0])
    assert not previous-now and 'drops=' not in row
    if now!=previous:
        additions=now-previous
        print(tick, tick-start, dict(additions), 'in catch',dict(now))
        if first_scrap and next_roll is None: next_roll=tick
        if first_scrap is None and set(additions)-{'precision_mechanism'}: first_scrap=tick
        previous=now
    if sum(now.values())==8:
        assert 'made=[copperline_conduitx16] stuck=0' in row
        assert 'D2=.[] H=.[] D3=.[] H=.[] D4=.[] H=.[] bin=[]' in row
        assert 'made=1 alloy=30 planks=254' in row
        break
assert sum(previous.values())==8
print('First salvage',first_scrap,'subsequent delivery',next_roll)

assert first_scrap==4272 and next_roll==4412
assert previous==Counter(cogwheel=3, precision_mechanism=5) and start==1831 and tick==7112
idle=[row for row in rows if row.startswith('RESTART971 7 t=') and 'foreign=[' in row
      and int(row.split('t=')[1].split()[0])>=tick]
assert any('bin=[golden_sheetx1,cogwheelx5,large_cogwheelx5,iron_nuggetx5]' in row for row in idle)
for row in idle:
    current=items(row.split('foreign=[')[1].split(']')[0])
    assert not previous-current
assert sum(current.values())==9 and 'D2=.[] H=.[] D3=.[] H=.[] D4=.[] H=.[] bin=[]' in idle[-1]
print("After idle and a fresh single kit",dict(current))
