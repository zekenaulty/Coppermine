"""Check the published measurements without a game, bridge, network, or external packages."""
from collections import Counter
from pathlib import Path
import json
import re
import sys

ROOT = Path(__file__).resolve().parent
MESH = 'coppermine:copper_mesh'
FINE = 'coppermine:washed_iron_grain_pile'
STICK = 'minecraft:stick'
ORE = 'minecraft:raw_iron'
IRON = 'minecraft:iron_ingot'
DRY = 'minecraft:dried_kelp'
KELP = 'minecraft:kelp'
ROCK = 'minecraft:cobblestone'
GEAR = {'103': ['minecraft:diamond_helmet', 1], '-106': ['minecraft:shield', 1]}
SHARED = ('empty', 'full', 'idle', 'timed', 'race', 'wait', 'held')
EXTRA = {'Smelt': ('long',), 'Refine': ('drawidle', 'drawer', 'longdrawer')}
EXPORT = ('drawer', 'longdrawer', 'race', 'long')
IDLE = ('idle', 'wait', 'drawidle')
HELD = ('held', 'wait')


def need(ok, detail):
    if not ok:
        raise ValueError(detail)


def stock(entries):
    amounts = Counter()
    for item, count in entries:
        need(count > 0, (item, count))
        amounts[item] += count
    return amounts


def verify_row(row, obj, ref, workbench, blocked):
    phase, bag = row['phase'], row['bag']
    need(all(bag[key] == gear for key, gear in GEAR.items()), 'gear')
    need(row['belt'] == [484, obj['x'], 128, 3] and row['brass'] == 13, 'belt')
    need(row['ground'] == 0 and row['ticks'][0] <= row['ticks'][1], 'drops or clock')
    banks = ('bag', 'Meshes', 'TrayIn', 'TrayOut', 'KilnBay', 'drawer', 'barrel')
    total = stock(v for bank in banks for v in row[bank].values())
    if row['cursor']:
        total.update(stock([row['cursor']]))
    if blocked:
        total[ROCK] = 33 * 64  # filler omitted from per-slot records, retained in total
    for raw, cooked in ((FINE, IRON), (KELP, DRY)):
        total[cooked] += total.pop(raw, 0)
    need(total == Counter(row['normalized']), ('physical totals', total))

    if phase in ('closed', 'end'):
        need(not row['client'] and row['menu'] is None, 'still open')
        return
    need(row['menu'] is not None, 'no menu')
    offset = 64 if workbench else 34
    visible = {str(int(k) + offset): v for k, v in bag.items() if 0 <= int(k) < 9}
    slots = [('drawer', 10)] if workbench else [('Meshes', 0)] if ref else [('TrayIn', 75), ('TrayOut', 84)]
    for bank, base in slots:
        visible.update({str(int(k) + base): v for k, v in row[bank].items()})
    need(visible == row['client'], ('settled visible slots', phase, visible, row['client']))


def verify_frames(folder, e):
    need(e['frames'][0][0] < 0 < e['frames'][-1][0], 'visual coverage')
    for k in {item for frame in e['frames'] for item in frame[2:]}:
        need(re.fullmatch('[0-9a-f]{12}', k) and (folder / 'pixels' / f'{k}.png').is_file(), k)


def verify_trial(folder, view, mode, totals):
    path = folder / f'{view}-{mode}.json'
    d = json.loads(path.read_text(encoding='utf-8'))
    ref = view == 'Refine'
    drawer = mode in EXTRA['Refine']
    batch = mode not in ('empty', 'full')
    partial = batch and (not ref or drawer)
    need((view, mode) == (d['view'], d['kind']), 'label')
    need(d['initial'] == [True, False], 'start page')
    need(d['return'] == ([False, True] if drawer else [True, False]), 'return page')
    rows = {s['phase']: s for s in d['states']}
    events = {e['phase']: e for e in d['events']}
    need(len(rows) == len(d['states']) and len(events) == len(d['events']), 'duplicate phase')
    need(list(rows)[-3:] == ['closed', 'reopened', 'end'], 'round trip')
    need(rows['start']['menu'] != rows['reopened']['menu'], 'reopen')
    need(d['window']['gui_scale'] == float(folder.name[-1]), 'scale')

    exp = stock(GEAR.values())
    exp[STICK] = 4
    if ref:
        exp[MESH] = 1 if mode == 'empty' else 2
    else:
        exp[ORE] = 31 + (9 * 64 if mode == 'full' else 0)
    product = IRON if ref else DRY
    output = 'drawer' if ref else 'TrayOut'
    if batch:
        exp[product] = 16
    if partial:
        exp[ROCK] = 33 * 64
        exp[product] += 58
    for phase, row in rows.items():
        bench = drawer and phase in ('before', 'burst', 'settled')
        verify_row(row, d, ref, bench, partial)
        need(Counter(row['normalized']) == exp, (phase, exp))
        if phase not in ('closed', 'reopened', 'end'):
            need((row['menu'] != rows['start']['menu']) == (bench or phase == 'back'), 'menu')
        held = (phase == 'split' or phase.startswith('invalid') or
                mode in HELD and phase in ('before', 'settled'))
        need(row['cursor'] == ([STICK, 2] if held else None), ('cursor', phase))
        need(row['bag']['1'] == [STICK, 2 if held else 4], ('sticks', phase))
        if phase.startswith('invalid'):
            need(not row['TrayIn'] and str(events[phase]['slot']) not in row['Meshes'], 'invalid placement')

    for key in ('bag', 'Meshes', 'TrayIn', 'TrayOut', 'KilnBay', 'drawer', 'barrel', 'cursor', 'heat'):
        need(all(row[key] == rows['end'][key] for row in d['states'][-4:]), ('reopen changed', key))
    if mode == 'full':
        need(list(events) == ['full0', 'full1', 'full2'], 'full count')
        for row in rows.values():
            need(row['bag']['2'] == ([MESH, 1] if ref else [ORE, 31]), 'source moved')
            need(row['Meshes'] == {'1': [MESH, 1]} if ref else
                 row['TrayIn'] == {str(i): [ORE, 64] for i in range(9)}, 'full destination')
    elif mode == 'empty':
        need(list(events)[:5] == ['split', 'invalid0', 'invalid1', 'invalid2', 'park'], 'invalid count')
        bank, slot, item = ('Meshes', '1', [MESH, 1]) if ref else ('TrayIn', '0', [ORE, 31])
        for i in range(3):
            need(rows[f'insert{i}'][bank] == {slot: item}, 'accepted deposit')
            row = rows[f'withdraw{i}']
            need(not row[bank] and row['bag']['8'] == item, 'accepted withdrawal')
    else:
        need(('burst' in events) == (mode not in HELD), 'burst')
        need(rows['end']['heat'] == 0 and not rows['end']['KilnBay'], 'finished')
        if mode in IDLE:
            need(all(row['heat'] == 0 for row in rows.values()), 'idle timer')
            need(rows['before'][output] == {'0': [product, 16]}, 'idle control')
        else:
            need(0 < rows['before']['heat'] < rows['running']['heat'], 'no countdown')
            need(rows['before']['KilnBay'] == {'0': [FINE if ref else KELP, 16]}, 'lot')
            trigger = events['invalid' if mode in HELD else 'burst']['trigger']
            need(0 < trigger['heat'] <= 1.5, 'not near completion')
        moved = 6 if partial and mode not in HELD else 0
        exported = 16 - moved if mode in EXPORT else 0
        remaining = 16 - moved - exported
        final = rows['end']
        need(final['barrel'] == ({'0': [product, exported]} if exported else {}), 'export')
        need(final[output] == ({'0': [product, remaining]} if remaining else {}), 'remaining')
        if partial:
            need(final['bag']['8'] == [product, 58 + moved], 'player gain')
        elif mode not in HELD:
            need(final['bag']['8'] == [MESH, 1] and not final['Meshes'], 'mesh transfer')
    totals['states'] += len(rows)
    totals['trials'] += 1
    totals['new menu to page 1' if drawer else 'same menu page 5'] += 1

    control = 1 if ref else 75
    if mode == 'empty':
        need(len(events) == 11, 'empty count')
    elif batch:
        need(set(events) == ({'split', 'invalid', 'park'} if mode in HELD else
                             {'split', 'invalid', 'park', 'burst'}), 'batch count')
    for phase, e in events.items():
        burst = phase == 'burst'
        expected_taps = (72 if mode.startswith('long') else 12) if burst else 1
        need(len(e['mouse']) == expected_taps and all(x[2] for x in e['mouse']), 'input')
        need(all(a <= b for a, b, _ in e['mouse']), 'input clock')
        if phase in ('split', 'park'):
            slot = 35
        elif phase.startswith('invalid'):
            slot = 2 if ref and batch else control
        elif phase.startswith('withdraw'):
            slot = control
        elif burst:
            slot = 10 if drawer else 1 if ref else 84
        else:
            slot = 36 if phase.startswith('full') or phase == 'insert0' else 42
        need(e['slot'] == slot, ('click target', phase, slot))
        need(e['shift'] == phase.startswith(('full', 'insert', 'withdraw', 'burst')), 'Shift')
        need(e['button'] == int(phase == 'split'), 'button')
        need(e['trace'] and all('remote ' in t for t in e['trace']), ('trace', phase))
        verb = 'QUICK_MOVE' if e['shift'] else 'PICKUP'
        command = f"menu={rows[phase]['menu']} {verb} button={e['button']} slot={slot} "
        need(all(command in line for line in e['trace']), ('menu event', phase, command))
        verify_frames(folder, e)
        totals['clicks'] += expected_taps
        totals['trace rows'] += len(e['trace'])
        if phase.startswith('full'):
            need(all('no observed change' in line for line in e['trace']), 'full trace')
        if phase.startswith('invalid'):
            outcome = 'no observed change' if ref else 'cursor changed'
            need(all(outcome in line for line in e['trace']), 'invalid trace')
            totals[view + ' invalid'] += 1
            totals[view + ' cursor changed'] += int(any('cursor changed' in t for t in e['trace']))
        if burst:
            totals['bursts'] += 1
            totals['burst clicks'] += expected_taps
            totals['burst trace rows'] += len(e['trace'])
            samples = d['samples']
            need(samples and all(a[0] <= a[1] for a in samples), 'bad brackets')
            need(any(a[0] == a[1] and a[2] == 0 and a[3] == remaining and
                     a[4] == final['bag']['8'][1] and a[5] == exported for a in samples), 'final tick')
            if mode.startswith('long'):
                spans = d['msFromTrigger']
                need(len(spans) == len(d['samples']), 'missing brackets')
                early = [a for a, (start, stop) in zip(samples, spans)
                         if 0 < start <= stop < e['mouse'][-1][0]]
                need({8, 10} <= {a[5] for a in early if a[0] == a[1]}, 'missing barrel step during burst')


def verify_controls():
    folder = ROOT / 'controls'
    nav = json.loads((folder / 'navigation.json').read_text())
    phases = ['first', 'smelt', 'refine', 'before-workbench', 'workbench', 'after-workbench', 'closed']
    need([s['phase'] for s in nav] == phases, 'navigation order')
    fifth, first = [True, False], [False, True]
    exp = stock([*GEAR.values(), (STICK, 4), (MESH, 1)])
    for row in nav:
        verify_row(row, {'x': 147}, row['phase'] != 'smelt', row['phase'] == 'workbench', False)
        need(Counter(row['normalized']) == exp and row['bag'] == nav[0]['bag'] and
             not row['cursor'], 'navigation stock')
    need([s['page'] for s in nav] == [fifth] * 4 + [None, first, None], 'navigation pages')
    need(len({s['menu'] for s in nav[:4]}) == 1 and
         len({s['menu'] for s in nav[:6]}) == 3, 'navigation menus')
    print('navigation', [(s['phase'], s['menu'], s['page']) for s in nav])

    for view in ('Refine', 'Smelt'):
        d = json.loads((folder / f'{view}-joint.json').read_text())
        ref = view == 'Refine'
        bank, slot, lot = ('Meshes', '1', [MESH, 1]) if ref else ('TrayIn', '0', [ORE, 31])
        target = 1 if ref else 75
        need(d['view'] == view and d['kind'] == 'joint' and d['window']['gui_scale'] == 3, 'label')
        need(d['initial'] == d['return'] == fifth, 'joint page')
        moves = [name + str(i) for i in range(10) for name in ('insert', 'withdraw')]
        need([row['phase'] for row in d['states']] ==
             ['start', *moves, 'closed', 'reopened', 'end'], 'joint round trip')
        need([e['phase'] for e in d['events']] == moves, 'joint input order')
        need(d['states'][0]['menu'] != d['states'][-2]['menu'], 'expected new menu')
        exp = stock([*GEAR.values(), (STICK, 4), lot])
        for row in d['states']:
            verify_row(row, d, ref, False, False)
            need(Counter(row['normalized']) == exp and row['cursor'] is None, 'joint totals')
            phase = row['phase']
            if phase.startswith('insert'):
                need(row[bank] == {slot: lot}, 'joint deposit')
            else:
                need(not row[bank] and row['bag']['2' if phase == 'start' else '8'] == lot, 'joint withdrawal')
        simultaneous = []
        for e, row in zip(d['events'], d['states'][1:]):
            hotbar = 36 if e['phase'] == 'insert0' else 42
            clicked = hotbar if e['phase'].startswith('insert') else target
            need(e['slot'] == clicked and e['observed'] == [hotbar, target] and
                 e['shift'] and not e['button'] and len(e['mouse']) == 1 and e['mouse'][0][2], 'joint click')
            pattern = f"menu={row['menu']} QUICK_MOVE button=0 slot={clicked} "
            need(any(pattern in line for line in e['trace']), 'joint trace')
            verify_frames(folder, e)
            # These two keys are the scale 3 background and hover without an item.
            empty = {'e5e9199c5371', '22fc485022ff'}
            if any(left not in empty and right not in empty for _, _, left, right in e['frames']):
                simultaneous.append(e['phase'])
        need(simultaneous == (['insert9'] if ref else []), 'unexpected nonblank crops')
        if ref:
            entry = d['events'][18]
            overlap = [r for r in entry['frames'] if r[2:] == ['011dc518aefb', 'b75c9379dad0']]
            need(len(overlap) == 4 and overlap[0][0] > 0 and overlap[-1][1] < entry['clearMs'],
                 'paired mesh observations')
        print(view, 'joint moves', len(moves), 'both crops nonblank', simultaneous)

    d = json.loads((ROOT / 'limits' / 'scale3-incomplete.json').read_text())
    need(d['x'] == 82 and d['initial'] == d['return'] == fifth and
         d['limit'] and len(d['burstTrace']) == 12, 'incomplete run')
    for e in d['events']:
        verify_frames(ROOT / 'scale3', e)
    exp = stock([*GEAR.values(), (STICK, 4), (MESH, 2), (IRON, 16)])
    for row in d['states']:
        verify_row(row, d, True, False, False)
        need(Counter(row['normalized']) == exp, 'recovery stock')
    need([s['phase'] for s in d['states'][-4:]] == ['recovered', 'closed', 'reopened', 'end'], 'recovery')
    for row in d['states'][-4:]:
        need(row['drawer'] == {'0': [IRON, 16]} and not row['cursor'] and
             row['bag']['2'] == row['bag']['8'] == [MESH, 1], 'recovery counts')
    print('excluded incomplete trial, recovery records', len(d['states']))


def main():
    for folder in ([Path(arg) for arg in sys.argv[1:]] or [ROOT / 'scale2', ROOT / 'scale3']):
        totals = Counter()
        for view in ('Refine', 'Smelt'):
            for mode in SHARED + EXTRA[view]:
                try:
                    verify_trial(folder, view, mode, totals)
                except Exception as error:
                    raise ValueError(f'{folder.name} {view}-{mode}: {error}') from error
        print(folder.name, dict(totals))
    if not sys.argv[1:]:
        verify_controls()


if __name__ == '__main__':
    main()
