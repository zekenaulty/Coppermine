"""Reconcile both sets of saved measurements with the requested routes. Python 3, offline."""
from collections import defaultdict
import json
from pathlib import Path

SAND = 'minecraft:sand'
ROCK = 'minecraft:cobblestone'
CASES = ['match', 'room', 'offpage', 'full', 'fullmatch', 'bag', 'bagfull', 'plus', 'expiry']


def need(ok, detail):
    if not ok:
        raise ValueError(detail)


def expected(mode):
    route = {
        'room': (100, 64, 0), 'offpage': (256, 0, 0),
        'full': (0, 0, 0), 'fullmatch': (256, 0, 0),
        'bag': (256, 0, 64), 'bagfull': (256, 0, 0)
    }
    if mode in ('match', 'expiry'):
        full = [110, 256, 0, 0]
        final = [46, 256, 64, 0]
        steps = dict(start=[112, 254, 0, 0], partial=full, refuse=full, repeat=full,
                     lift=[110, 192, 0, 64], space=[110, 192, 64, 0], retry=final)
        if mode == 'expiry':
            steps['between'] = final
        steps['expired'] = final
    elif mode == 'plus':
        held, final = [48, 256, 0, 64], [112, 256, 0, 0]
        steps = dict(start=final, lift=held, button=held, restored=final)
    else:
        start, gain, bag = route[mode]
        final = [112 - gain - bag, start + gain, bag, 0]
        steps = dict(start=[112, start, 0, 0], attempt=final)
    steps.update(closed=final, reopened=final, end=final)
    return steps


def check(folder):
    runs = defaultdict(list)
    for line in (folder / 'counts.jsonl').read_text().splitlines():
        row = json.loads(line)
        runs[row['mode']].append(row)
    need(list(runs) == CASES, 'case order')
    for mode, rows in runs.items():
        phases = expected(mode)
        first = rows[0]
        full = mode in ('full', 'fullmatch')
        pages = 1 if full else 5
        slot = '0' if mode == 'offpage' else str(pages * 27 - 1)
        spare = {i: v for i, v in first['lower'].items() if v[0] != SAND}
        need(len(spare) == (27 if mode == 'full' else 26 if full else 0), 'other groups')
        need(len(set(k for k, n in spare.values() if n == 1)) == len(spare), 'distinct fillers')
        by_name = {r['phase']: r for r in rows}
        need([r['phase'] for r in rows] == list(phases), mode)
        for phase, vector in phases.items():
            r = by_name[phase]
            supply, worn, loose, held = vector
            where = (folder.name, mode, phase)
            need(r['ticks'][0] <= r['ticks'][1] and not r['drops'], where)
            need(r['beltId'] == first['beltId'] and r['pages'] == pages, where)
            need(r['sand'] == vector and sum(vector) == sum(first['sand']), where)
            need(r['upper'] == {'26': [SAND, supply]} and r['cursor'] == held, where)
            target = spare.copy()
            if worn:
                target[slot] = [SAND, worn]
            need(r['lower'] == target, where)
            if mode == 'bagfull':
                need(r['bag'] == {str(i): [ROCK, 64] for i in range(36)}, where)
            else:
                need(all(k == SAND and n > 0 for k, n in r['bag'].values()), where)
                need(sum(n for k, n in r['bag'].values()) == loose, where)
            if phase in ('closed', 'end'):
                need(r['menu'] is None, where)
            else:
                need(r['menu'] is not None and (r['menu'] != first['menu']) == (phase == 'reopened'), where)
                if pages == 5 and mode not in ('bag', 'bagfull'):
                    need(r['arrows'] == [not held, False], where)
        if mode in ('match', 'expiry'):
            refusal = by_name['repeat']['startMs']
            retry = by_name['retry']['startMs']
            need(0 < retry - refusal < 3000, 'retry timing')
            print(folder.name, mode, 'retry delay (ms)', retry - refusal)
            if mode == 'expiry':
                sampled = by_name['between']['sampleMs']
                need(refusal + 3000 < sampled < retry + 3000, 'timed sample')
                print('sample completed after refusal and retry (ms)', sampled - refusal, sampled - retry)
    print(folder.name, len(runs), 'trials', sum(map(len, runs.values())), 'rows balanced')


if __name__ == '__main__':
    for label in ('A', 'B'):
        check(Path(__file__).resolve().parent / label)
