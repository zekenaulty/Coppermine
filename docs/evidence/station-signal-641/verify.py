from pathlib import Path
from collections import Counter
import re, csv, sys

def parse(raw):
    rows = []
    tables = {}
    totals = Counter()
    for name, t, label, signal, state, bag, mask, phase, age in raw:
        trial = tables.setdefault(name,{})
        assert label not in trial, (name, label)
        trial[label] = (int(signal),state,int(bag),int(mask))
        assert int(bag)+int(mask).bit_count() == 3 and 0 <= int(mask) <= 7
        if label.endswith(('.call','.auto')):
            prev = next((int(row[6]) for row in reversed(rows) if row[0]==name and row[2].endswith(('.auto','.call'))),0)
            assert rows[-1][2] == label.rsplit('.',1)[0]+'.sample'
            assert rows[-1][0:2]==[name,t] and rows[-1][5:7]==[bag,mask]
            if state.startswith('UNAVAILABLE/'):
                assert int(mask)==prev
                totals['skipped']+=1
            else:
                assert (int(mask)^prev).bit_count()==1
                totals['installed' if int(mask)>prev else 'returned']+=1
        rows.append([name,t,label,signal,state,bag,mask,phase,age])
    assert set(tables)=={p+str(i) for p in ['first','last'] for i in [5,10,20]}
    for name,c in tables.items():
        period=int(re.search(r'\d+',name)[0])
        first=name.startswith('first')
        assert c['readings'][1]=='40/'+str(40//period)
        assert c['direct.last.auto']==(0,'CHANGED/3/0/0',0,7)
        for event,value in [('cold.quote',0),('offQuote.quote',-1),('offConfirm.confirm',-1),
                            ('powered.confirm',15),('switched.confirm',15)]:
            assert c[event]==(value,'UNAVAILABLE',3,0)
        assert c['offConfirm.replay']==(-1,'STALE',3,0)
        assert c['aligned.first.sample']==(0,'0/current',2,1)
        last=(-1,'UNAVAILABLE/2/1/0',1,3)
        assert c['aligned.last.auto']==((-1,'CHANGED/3/0/0',0,7) if first else last)
        assert c['deferred.first.auto' if first else 'deferred.last.auto']==((-1,'UNAVAILABLE/0/1/2',3,0) if first else last)
        assert c['singleBack.refund1.call']==(-1,'CHANGED/1/0/0',3,0)
        sel='activeOff.row0' if first else 'activeOff.row2'
        assert c[sel+'.sample'][:2]==(0,'-1/other')
        assert c[sel+'.auto']==((0,'UNAVAILABLE/0/1/2',3,0) if first else (0,'UNAVAILABLE/2/1/0',1,3))
        assert c['finished']==(0,'OK',3,0)
    assert totals=={'installed':51,'returned':51,'skipped':15}
    print(len(rows),totals)
    return sorted(rows,key=lambda r:r[0])


header='trial tick event callback_signal result bag installed_mask phase callback_sample_age'.split()
if __name__=='__main__':
    for arg in sys.argv[1:]:
        f=Path(arg)
        if f.suffix=='.csv':
            with f.open() as stream:
                reader=csv.reader(stream)
                assert next(reader)==header
                parse(reader)
        else:
            lines=f.read_text().splitlines()
            assert any('All 6 required tests passed' in l for l in lines)
            rows=parse(l.split()[1:] for l in lines if l.startswith('TRACE641 '))
            with f.with_suffix('.csv').open('x',newline='') as stream:
                out=csv.writer(stream,lineterminator='\n')
                out.writerow(header)
                out.writerows(rows)
