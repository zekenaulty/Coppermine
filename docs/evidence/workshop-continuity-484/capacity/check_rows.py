"""Cross-check the recorded observations, or pass a fresh OUT directory from replay.py."""
import json
from pathlib import Path
import sys

root = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("rows")


def read(name, phases):
    records = [json.loads(line) for line in (root/(name+'.jsonl')).read_text().splitlines()]
    assert [r['phase'] for r in records] == phases, name
    return records


steps = 'before partial refused repeat lift space retry closed reopened final'.split()
control = 'control-refusal control-lift control-plus control-return control-end'.split()
for x, case, total in [(37, 'portable', 174), (42, 'placed', 286), (47, 'out', 366), (52, 'in', 366)]:
    rows = read(case, steps + (control if case == 'out' else []))
    bag = case in ('portable', 'placed')
    for i, row in enumerate(rows[:10]):
        assert row['ground'] == 0 and row['worn'] == [484, x, 128, 1]
        assert row['totalSand'] == total
        assert row['cursor'] == ((16 if bag else 64) if i == 4 else 0)
        if i == 4:
            assert ('minecraft:stone' if bag else 'minecraft:sand') in row['attachment']
        if i <= 6:
            assert row['menu'] == rows[0]['menu']
            assert row['upperFirst'] == (163 if case == 'portable' else 10)
            if not bag and i != 4:
                assert row['lowerLast']
        if i == 8:
            assert row['menu'] != rows[0]['menu']
        if i in (7, 9):
            assert not row['screen']
        src = row['belt134'] if case in ('portable', 'in') else row['drawer26']
        assert src == [112, 110, 110, 110, 110, 110, 46, 46, 46, 46][i]
        if bag:
            assert row['cobble'] == 33*64 and row['bagSlots'] == (35 if i in (4, 5) else 36)
            assert sum(row['stone'].values()) == (16 if i == 4 else 32)
            assert row['sand'] == ({'2': 62} if i == 0 else {'2': 64} if i < 6 else {'2': 64, '0': 64})
            assert (row['belt134'] == 112 if case == 'placed' else row['drawer26'] == 0)
        else:
            dst = row['drawer26'] if case == 'in' else row['belt134']
            assert dst == (254 if i == 0 else 192 if i in (4, 5) else 256)
            assert row['sand'] == ({} if i < 5 else {'0': 64})
    for i, row in enumerate(rows[10:]):
        assert row['worn'] == [484, 57, 128, 1] and row['ground'] == 0
        assert row['cursor'] == (64 if i in (1, 2) else 0)
        assert row['belt134'] == 256 and row['drawer26'] + row['cursor'] == 110 and not row['sand']
    print(case, len(rows), 'capacity observations checked')


for x, case in [(62, 'table'), (67, 'mobile'), (72, 'plant'), (77, 'engines')]:
    rows = read(case, 'fifth lift1 worn2 park1 short lift2 worn1 park2 restored'.split())
    for i, row in enumerate(rows):
        worn = 2 if 2 <= i <= 5 else 1
        assert row['worn'] == f'484,{x},128,{worn}'
        other = f'484,{x},128,{3-worn}'
        assert (row['cursor'], row['hotbar1']) == ((other, None) if i in (1, 2, 5, 6) else (None, other))
        assert row['sand134'] == 112 and row['clay2'] == 17 and row['ground'] == 0
        if case in ('table', 'plant'):
            assert row['menu'] == rows[0]['menu'] and row['screen'] == 'ProjectTableScreen'
            if i in (2, 6):
                assert not dict(row['arrows'])['Inventory']
        elif i in (2, 3, 6, 7):
            assert row['screen'] == 'InventoryScreen'
        elif i in (4, 5):
            assert row['screen'] == 'BeltScreen'
    if case == 'mobile':
        assert rows[0]['upperFirst'] == 163
    else:
        assert dict(rows[0]['arrows'])['‹'] and not dict(rows[0]['arrows'])['›']
    if case in ('table', 'plant'):
        assert not dict(rows[-1]['arrows'])['‹'] and dict(rows[-1]['arrows'])['›']
    else:
        assert rows[-1]['upperFirst'] == 10 and rows[-1]['menu'] != rows[0]['menu']
    print(case, len(rows), 'belt observations checked')


for x, case in [(77, 'engines-armor'), (82, 'placed-armor')]:
    rows = read(case, 'original iron-up diamond-up parked returned'.split())
    for i, row in enumerate(rows):
        assert row['menu'] == rows[0]['menu'] and row['belt'] == [484, x, 128, 1] and row['sand134'] == 112
        assert {row['head'], row['other']} == {'iron', 'diamond'}
        assert row['head'] == ('iron' if i in (2, 3) else 'diamond')
        assert row['where'] == ('player.cursor' if i in (1, 2) else 'hotbar.2')
        assert dict(row['arrows']) == {'‹': i not in (1, 2), '›': False}
    print(case, len(rows), 'armor observations checked')
