from pathlib import Path
import json
import re

root = Path(__file__).parent / 'qa3'
checks = json.loads((root / 'counts.json').read_text())
states = []
for line in (root / 'server.txt').read_text().splitlines():
    tm, kind, key, tag = line.split(' ', 3)
    if kind == 'DIS971':
        states.append({})
    elif kind == 'PORT971':
        states[-1][key] = tag
    else:
        raise ValueError(kind)

assert len(states) == len(checks)
assert [int(c['Configured']) for c in checks[:8]] == [0, 0, 1, 1, 4, 2, 3, 4]
assert all(c['CanRestore'] == '0b' for c in checks[:4])
assert all(c['Commissioned'] == c['CanRestore'] == '1b' for c in checks[4:8])
assert states[2] == states[3], 'reissuing changed the first connection'
assert states[4] == states[7], 'defaults differ from initial commissioning'
assert set(states[4]) == {'sheet.stock', 'sheet.depot', 'basin.feed', 'basin.collect'}
assert all('ExtractChannel:4b' in states[5][k] for k in ('sheet.stock', 'sheet.depot'))
assert states[6] == {**states[5], 'sheet.stock': states[4]['sheet.stock']}
assert checks[8]['JobKey'].strip('"') == 'copper_sheet'
assert checks[9]['JobKey'].strip('"') == 'golden_sheet'
assert 'minecraft:gold_ingot' in states[9]['sheet.stock']
assert 'create:golden_sheet' in states[9]['sheet.depot']

def barrel(name):
    text = (root / (name + '.txt')).read_text()
    assert 'Found no elements matching HeldItem' in text
    return sorted((item, int(count)) for count, item in re.findall(r'count: (\d+), Slot: \d+b, id: "([^"]+)"', text))

first = [('create:copper_sheet', 2), ('minecraft:iron_ingot', 3)]
assert barrel('copper') == first
assert barrel('goldDone') == sorted(first + [('create:golden_sheet', 1)])
print('Press recovery, job, barrel and Depot readbacks passed.')
extension = [(i, c) for i, c in enumerate(checks) if c['Total'] == '12']
assert [int(c['Configured']) for i, c in extension] == [4, 4, 4, 4, 8, 12]
for i, c in extension:
    assert all(states[i][k] == states[10][k] for k in states[10])
    assert c['CanRestore'] == ('1b' if c['Configured'] == '12' else '0b')
print('Clockmaker extension retained every original port through commissioning.')
hands = (root / 'results.txt').read_text()
assert '-2, 81, 9 has the following block data: []' in hands
assert '-2, 80, 11 has the following block data: [{count: 2, Slot: 0b, id: "create:precision_mechanism"}]' in hands
assert hands.count('Found no elements matching HeldItem') == 3
assert all(f'-1, 82, {z} has the following block data: {{}}' in hands for z in (8, 9, 10))
print('Two mechanisms reached the output barrel and all three Depots and hands cleared.')

assert (root / 'later.txt').read_text() == hands
inventory = (root / 'inventory.txt').read_text().splitlines()
for name in ('one', 'reissued', 'recovered', 'after 4 more'):
    assert next(s for s in inventory if s.startswith(name + ' [')).count("'coppermine:construction_blueprint', 1") == 1
for name in ('done', 'filed'):
    assert 'construction_blueprint' not in next(s for s in inventory if s.startswith(name + ' ['))
print('Later readback unchanged. One carried sheet during setup and none after filing.')
nearby = root.parent / 'qa4c'
cold = json.loads((nearby / 'counts.json').read_text())
assert [c['JobKey'].strip('"') for c in cold] == ['copper_sheet'] * 4 + ['deepslate'] * 2
assert cold[-1]['Configured'] == cold[-1]['Total'] == '4'
assert cold[-1]['Stocked'] == '0b'
print('The selected cold job persisted with the new supply target and empty stock.')
receipts = (root.parent / 'qa5' / 'receipts.txt').read_text().splitlines()
starter = next(s for s in receipts if s.startswith('Starter971 '))
water = next(s for s in receipts if s.startswith('Water971 '))
assert all(cue in starter for cue in ('Pressing house', 'Mechanical Press', 'Tier II', 'Water power', 'Omni-Tool'))
assert 'Tier III' in water and 'barrels' in water
print('The two staged site registration receipts include both expected benefits.')
