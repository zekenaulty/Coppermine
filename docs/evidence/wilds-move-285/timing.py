"""Replay one change to the deadline against measured observations, preserving every actual observation."""
import json
from pathlib import Path
data=json.loads(Path(__file__).with_name("trace-1.json").read_text())
rows=data["records"]
starts={r['c']:r for r in rows if r['p']=='START'}
villages=[r for r in rows if r['p']=='VILLAGE']
winner,=[r for r in rows if r['result']=='winner']
assert len(starts)==len(villages)==8
print('First terrain | actual start | settlement due | actual slack | terrain-only slack')
for r in villages:
    s=starts[r['c']]
    assert s['full']==s['end']==r['start'] and s['full']-s['terrain']==s['e']
    if r['due']<0:
        assert r['full']<0 and r['ticks']==1200
        continue
    assert r['due']==r['full']+20==r['settled']
    current=r['start']+1200-r['due']
    earlier=s['terrain']+1200-r['due']
    print(s['terrain'],r['start'],r['due'],current,earlier,'winner' if s['c']==winner['c'] else '')
    assert current>0 and earlier<=0
print('No simulation of the effect of earlier tickets on readiness or the shared queue.')
