"""Inspect the saved #250 Shift-transfer observations offline. Python 3, no game or network."""
from collections import Counter, defaultdict
from hashlib import sha256
from PIL import Image
import json
from pathlib import Path
import re
from statistics import median
import sys


ROOT = Path(__file__).resolve().parent
MESH = 'coppermine:copper_mesh'
ORE = 'minecraft:raw_iron'
GEAR = {'103': ['minecraft:diamond_helmet', 1], '-106': ['minecraft:shield', 1],
        '1': ['minecraft:stick', 4]}
EMPTY = {'e5e9199c5371', '22fc485022ff'}  # plain and highlighted background at scale 3
ORDER = [('Refine', 0), ('Smelt', 100), ('Smelt', 0), ('Refine', 100)]
TRACE = re.compile(r'remote AdvancedRefineryMenu menu=(\d+) QUICK_MOVE button=0 slot=(\d+) '
                   r'state=(\d+)->(\d+) slot changed after (\d+) ms')


def check(ok, what):
    if not ok:
        raise ValueError(what)


def at_slot(r, d, phase, hot, target, lot):
    placed = phase.startswith('in')
    bag = dict(GEAR)
    if not placed:
        bag['2' if phase == 'start' else '8'] = lot
    check(r['phase'] == phase and r['bag'] == bag and r['cursor'] is None, (phase, 'inventory'))
    check(r['belt'] == [484, d['x'], 128, 3] and r['brass'] == 13, 'worn belt')
    check(not any(r[k] for k in ('heat', 'drawer', 'barrel', 'TrayOut', 'KilnBay', 'ground')), 'unexpected stock')
    check(r['Meshes'] == ({'1': lot} if placed and target == 1 else {}), 'mesh')
    check(r['TrayIn'] == ({'0': lot} if placed and target == 75 else {}), 'input')
    check(r['ticks'][0] <= r['ticks'][1], 'server ticks')
    if phase in ('closed', 'end'):
        check(r['menu'] is None and not r['client'], 'closed menu')
    else:
        check(r['menu'] is not None and r['client'] == {
            '35': GEAR['1'], str(target if placed else hot): lot}, (phase, r['client']))


def display(path, e, images):
    frames = e['frames']
    check(frames[0][0] < 0 < frames[-1][0], 'visual coverage')
    sequence = []
    for t, u, a, b in frames:
        check(t <= u, 'negative interval')
        images.update([a, b])
        state = (a not in EMPTY, b not in EMPTY)
        if not sequence or state != sequence[-1][0]:
            sequence.append([state, t, u, 1, u])
        else:
            sequence[-1][2] = u
            sequence[-1][3] += 1
    start = (True, False) if e['phase'].startswith('in') else (False, True)
    check(sequence[0][0] == start and sequence[-1][0] == start[::-1], (path, e['phase'], sequence))
    check(len(sequence) in (2, 3), (path, e['phase'], sequence))
    screen = 'direct'
    if len(sequence) == 3:
        state, first, last, samples, _ = sequence[1]
        screen = 'both' if state == (True, True) else 'empty'
        print('image', path.parent.name, path.stem, e['phase'], screen, first, last, samples)
    return screen, sequence[-1][4]


def observe(path, e, entry, target, hot, size, menu, before, after):
    """Only decoded packets for the active menu and changes at a screen draw are retained."""
    records = [line.strip().split() for line in e['observer']]
    check(all(int(x[2]) == menu for x in records), 'observer menu')
    clicks = [x for x in records if x[1] == 'click']
    slots = [x for x in records if x[1] == 'slot']
    frames = [x for x in records if x[1] == 'frame']
    check(len(clicks) == 1 and len(slots) == 2 and len(records) == 3 + len(frames), ('packets', records))
    click = clicks[0]
    first, last = slots
    check(click[3:] == [str(before), 'QUICK_MOVE', str(e['click']), '0', '0', '0'], 'prediction')
    check(int(click[0]) <= int(first[0]) <= int(last[0]), 'inbound order')
    deposit = e['phase'].startswith('in')
    target_count = size if deposit else 0
    values = {target: target_count, hot: size - target_count}
    for i, (record, slot) in enumerate(zip(slots, sorted(values)), 1):
        check(record[3:] == [str(before + i), str(slot), str(values[slot]), 'false'], ('slot', record))
    check(after - before in (1, 2), 'trace state')
    check(e['guarded'], 'no guarded counts')
    times = [t for _, _, t in e['guarded']]
    check(all(a < b for a, b in zip(times, times[1:])), 'guard times')
    for machine, inventory, _ in e['guarded']:
        check((machine, inventory) in ((size, 0), (0, size)), 'combined query')
        entry['guarded'].append((machine, inventory))
    check(e['guarded'][-1][:2] == [target_count, size - target_count], 'guarded settlement')
    entry['clickToFirst'].append((int(first[0]) - int(click[0])) / 1e6)
    entry['gap'].append((int(last[0]) - int(first[0])) / 1e6)
    check(frames and int(frames[-1][3]) == before + 2, ('settled render', records))
    deltas = [int(row[3]) - before for row in frames]
    check(deltas in ([2], [1, 2]), ('draw order', frames))
    if len(frames) == 2:
        check(int(frames[0][-1]) + 1 == int(frames[1][-1]), 'draw indices')
        check(int(frames[0][0]) < int(frames[1][0]), 'draw times')
    state = {target: size - target_count, hot: target_count}
    frame_kind = 'direct'
    for row in frames:
        delta = int(row[3]) - before
        check(delta in (1, 2), row)
        for slot in sorted(values)[:delta]:
            state[slot] = values[slot]
        counts = [int(n) for n in row[4:9]]
        check(counts == [state.get(j, 0) for j in (1,36,42,75)] + [0], ('draw', row))
        if delta == 1:
            frame_kind = 'both' if sum(counts) else 'empty'
            print('draw', path.stem, e['phase'], frame_kind, frames)
    entry['frame'].append(frame_kind)
    if path.stem == '3-Refine-100' and e['phase'] == 'out0':
        check(deltas == [1, 2] and after == before + 1, 'Refine intermediate')
        check(frame_kind == entry['visual'][-1] == 'empty', 'Refine sampled gap')
        check(sum(x in EMPTY and y in EMPTY for _, _, x, y in e['frames']) == 4, 'gap sample count')
        check(all((a, b) == (0, 1) for a, b, _ in e['guarded']), 'mesh in inventory')
    if frame_kind != entry['visual'][-1]:
        print('draw vs image', path.stem, e['phase'], frame_kind, entry['visual'][-1])


def trial(path, d, stats, images):
    variant = path.parent.name
    check(d['variant'] == variant.split('-')[0] and d['window']['gui_scale'] == 3, 'profile')
    check(d['x'] == (18 if variant == 'control' else 58) + 5 * d['index'], 'fixture site')
    check((d['window']['width'], d['window']['height']) == (1280, 800), 'resolution')
    check(d['initial'] == d['return'] == [True, False], 'Belt page')
    check(len(d['states']) == 20 and len(d['events']) == 16, 'sample count')
    target, lot = (1, [MESH, 1]) if d['view'] == 'Refine' else (75, [ORE, 31])
    rows = d['states']
    menu = rows[0]['menu']
    at_slot(rows[0], d, 'start', 36, target, lot)
    check(rows[-2]['menu'] != menu, 'menu was not replaced')
    for r, phase in zip(rows[-3:], ('closed', 'reopened', 'end')):
        at_slot(r, d, phase, 42, target, lot)
    for i, (e, r) in enumerate(zip(d['events'], rows[1:])):
        direction = 'out' if i % 2 else 'in'
        phase = direction + str(i // 2)
        hot = 36 if i == 0 else 42
        clicked = hot if direction == 'in' else target
        check(r['menu'] == menu and e['phase'] == phase and e['click'] == clicked, 'menu input')
        check(e['observed'] == [hot, target] and e['handled'], 'paired cells')
        at_slot(r, d, phase, hot, target, lot)
        check(len(e['trace']) == 1, 'trace length')
        match = TRACE.fullmatch(e['trace'][0])
        check(match, e['trace'])
        mid, source, before, after, ms = map(int, match.groups())
        check((mid, source) == (menu, clicked), 'trace target')
        screen, visible = display(path, e, images)
        entry = stats[variant, d['view'], d['oneWayMs'], direction]
        entry['ms'].append(ms)
        entry['delta'].append(after - before)
        entry['visual'].append(screen)
        entry['visible'].append(visible)
        if not e['samples']:
            check(variant == 'control' and d['index'] == 0 and phase == 'out3' and
                  e['clearMs'] >= 510, 'missing in-flight reads')
            print('pointer cleared after sampler cutoff', variant, path.stem, phase, e['clearMs'])
        for a, b, station, carried, end in e['samples']:
            check(a <= b and station in (0,lot[1]) and carried in (0,lot[1]), 'sampler')
            if station + carried != lot[1]:
                entry['split'].append((a, b))
                print('split read', variant, path.stem, phase, a, b, station, carried)
            if a == b:
                entry['single'].append(a)
            else:
                entry['mixed'].append(a)
        if variant == 'control':
            check(not e['observer'] and 'guarded' not in e, 'unexpected packet witness')
            check(after - before == 2, 'control trace')
        else:
            observe(path, e, entry, target, hot, lot[1], menu, before, after)


def report(root):
    stats = defaultdict(lambda: defaultdict(list))
    for variant in ('control', 'probe', 'probe-direct'):
        folder = root / variant
        images = set()
        direct = variant == 'probe-direct'
        runs = [(view, 0) for view in ['Refine', 'Smelt', 'Smelt', 'Refine'] * 2] if direct else ORDER + ORDER[::-1]
        for i, (v, delay) in enumerate(runs, 8 if direct else 0):
            path = folder / f'{i}-{v}-{delay}.json'
            d = json.loads(path.read_text())
            check((d['index'], d['view'], d['oneWayMs']) == (i, v, delay), path)
            trial(path, d, stats, images)
        for k in images:
            check(re.fullmatch('[a-f0-9]{12}', k), k)
            with Image.open(folder / 'pixels' / f'{k}.png') as crop:
                check(crop.size == (42, 42) and crop.mode == 'RGB', k)
                check((len(crop.getcolors(42 * 42)) == 1) == (k in EMPTY), k)
                check(sha256(crop.convert('RGBA').tobytes('raw', 'BGRA')).hexdigest()[:12] == k, k)
    for key, e in sorted(stats.items()):
        print(*key, len(e['ms']), 'trace median', median(e['ms']), 'visual', dict(Counter(e['visual'])),
              'state', dict(Counter(e['delta'])), 'frames', dict(Counter(e['frame'])),
              'final sample', round(median(e['visible']), 2),
              'first reply / gap', [round(median(e[k]), 3) for k in ('clickToFirst', 'gap') if e[k]])
    print('single-tick reads', sum(len(e['single']) for e in stats.values()),
          'multi-tick reads', sum(len(e['mixed']) for e in stats.values()))
    print('guarded checks', sum(len(e['guarded']) for e in stats.values()))
    relay = root / 'relay-ms.json'
    check(relay.is_file(), 'missing relay timings')
    timings = json.loads(relay.read_text())
    expected = {(label, i, d + str(k), ms)
                for label in ('control', 'probe') for i, (_, ms) in enumerate(ORDER + ORDER[::-1])
                for d in ('in', 'out') for k in range(8)}
    check(len(timings) == len(expected) and {tuple(row[:4]) for row in timings} == expected, 'relay coverage')
    check(all(up and down and min(up + down) >= 0 for *_, up, down in timings), 'relay observations')
    for ms in (0, 100):
        for index, name in ((4, 'up'), (5, 'down')):
            delays = [ms + x for row in timings if row[3] == ms for x in row[index]]
            print('relay', ms, name, len(delays), 'median', median(delays), 'max', max(delays))
    saved = json.loads((root / 'stopped.json').read_text())
    check(saved['stations'] == {str(x): [0] * 4 for x in range(18, 134, 5)}, 'saved banks')
    check(saved['inventory'] == {**GEAR, '8': [MESH, 1]}, 'saved inventory')
    print('stopped save', len(saved['stations']), 'empty stations, one mesh in slot 8')
    return stats


if __name__ == '__main__':
    report(Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT)
