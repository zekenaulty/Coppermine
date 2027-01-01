from pathlib import Path
import re
root=Path(__file__).resolve().parent
older=(root/'priorfinal/read.txt').read_text().splitlines()
assert len(older)==2 and all(s.endswith(' No setup') for s in older)
observed=[]
for raw in (root/'paired/read.txt').read_text().splitlines():
    meta=raw.split('} {',1)[1]
    def value(field):
        match=re.search(r'(?:^|,)'+field+r':(\d+|".*?")',meta)
        assert match, field
        return int(match[1]) if match[1].isdigit() else match[1][1:-1]
    state=tuple(value(k) for k in ('Configured','Total','BenchFault','Powered','CanPaste','CanRestore','CanJob'))
    observed.append(state)
    assert value('JobKey')=='copper_sheet'
    if state[2]: assert value('Fault')=='Connect the hand at 8, 82, 8 to the press hub.'
print(*observed,sep='\n')
assert observed == [(0,4,0,1,1,0,0),(0,7,0,1,1,0,0),(0,15,1,0,1,0,0),(8,15,1,0,1,0,0),(15,15,0,1,0,1,1),(15,15,0,1,0,1,1)]
print('Two older workshops and six commissioned-layout readings verified.')
