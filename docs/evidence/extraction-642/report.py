"""Validate both capture sets and regenerate the normalized CSV with the standard library alone."""
import csv
import gzip
import json
import math
import sys
from pathlib import Path


def matrix(domain):
    basic = {
        'single': {}, 'two': {'count': 2}, 'sixteen': {'count': 16},
        'physical': {'count': 2, 'physical': True}, 'alias': {'count': 2, 'alias': True},
        'two-colors': {'count': 2, 'distinct': True}, 'sixteen-colors': {'count': 16, 'distinct': True},
        'physical-colors': {'count': 2, 'physical': True, 'distinct': True},
    }
    extra = {}
    for n in (1, 2, 16):
        extra[f'nearest-{n}'] = dict(count=n, rr=False)
        extra[f'priority-{n}'] = dict(count=n, priority=5)
    extra['mixed'] = dict(count=3, mixed=True, distinct=True)
    if domain == 'item':
        extra['fragmented'] = {}
    for n in (1, 16):
        for key in ('empty', 'refill', 'full', 'far-only', 'reopen'):
            extra[f'{key}-{n}'] = dict(count=n)
    extra['partial'] = {}
    for i in range(1, 9):
        extra[f'scarce-{i}'] = dict(count=2, distinct=True)
    return basic, extra


def lines(path):
    return [json.loads(line) for line in path.read_text().splitlines()]


def verify_native(folder, domain):
    cases = lines(folder / f'native-{domain}.jsonl')
    expected, _ = matrix(domain)
    if domain == 'item':
        expected['fragmented'] = {}
    assert [name for name, _ in cases] == list(expected)
    for name, checks in cases:
        first, initial, cursors = checks[0]
        n = len(cursors)
        split = name == 'fragmented'
        assert n == expected[name].get('count', 1)
        assert initial == [1728 if split else 3456 if domain == 'item' else 1600000, 0, 0]
        batch = (64 if domain == 'item' else 20000) * n * (4 if split else 1)
        assert len(checks) == (6 if split else 4)
        for i, (tick, stocks, progress) in enumerate(checks):
            assert tick == first + i * (20 if split else 5)
            assert stocks[0] == initial[0] - batch * i and sum(stocks) == initial[0]
            assert progress == [i * (8 if split else 1)] * n
            assert stocks[2] == (0 if split else batch * (i // 2))
        assert stocks[0] > 0


def percentile(samples):
    return round(sorted(samples)[math.ceil(len(samples) * .95) - 1] / 1e6, 3)


def check(row, trace):
    domain, name, cfg = row['domain'], row['case'], row['cfg']
    times, stocks, snapshots = row['ticks'], row['stocks'], row['cursors']
    n = cfg.get('count', 1)
    item = domain == 'item'
    batch = 64 if item else 20000
    physical = cfg.get('physical', False)
    other = physical or cfg.get('alias')
    split = name == 'fragmented'
    mixed = name == 'mixed'
    ids = ['W1', 'N1'] if other else [f'W{i+1}' for i in range(n)]
    intervals = [20, 40, 40, 40]
    if name.startswith('refill'):
        intervals = [5, 20]
    elif name.startswith(('far-only', 'reopen')):
        intervals = [5, 15, 20]
    elif name.startswith('scarce'):
        intervals = [5]
    elif name == 'partial':
        intervals = [5, 5, 10]
    assert [b-a for a, b in zip(times, times[1:])] == intervals
    assert len(times) == len(stocks) == len(snapshots) + 1 and row['slots'] == (2 if split else 1)
    steady = len(times) == 5
    last = stocks[0]
    commits = [0] * n
    if name.startswith(('refill', 'far-only', 'reopen', 'scarce')):
        # Cursors persist during silent changes. Recover starting offset from the preceding case.
        commits = trace['previous'].copy() if not name.endswith('scarce-1') else [0] * n
    for window, (start, stop) in enumerate(zip(times, times[1:])):
        phase = 'warm' if steady and window == 0 else str(window + int(not steady))
        span = stop - start
        rate = 20 / span
        deliveries = [[0, 0, 0] for _ in ids]  # polls, near, far
        ms, work = [], []
        other_resolutions = 0
        for t in range(start + 1, stop + 1):
            elapsed, state, events = trace[t]
            # Shape refreshes can resolve capabilities too. Prove every scheduled pull by its
            # slot/tank probe and require that excluded resolutions transferred nothing.
            other_resolutions += sum(1 for event in events if not any(event[1:]))
            events = [event for event in events if any(event[1:])]
            ms.append(elapsed)
            eligible = []
            for i in range(n):
                north = physical and i == 1
                pos = ((8 if north else 7) << 38) | ((7 if north else 8) << 12) | (-60 & 4095)
                interval = 10 if item and mixed and i == 1 else 5
                if (t + pos) % interval == 0:
                    eligible.append(i)
            assert len(eligible) == len(events), (name, t, eligible, events)
            delta = [0, 0, 0]
            probes = drains = lookups = 0
            for i, (label, a, b, reads, sims, taken, near, far, hits) in zip(eligible, events):
                assert label == domain[0] + ids[i][0], (name, label)
                assert a == b == 1 and reads == row['slots'], (name, i, a, b, reads)
                assert sims == int(not item and last[0] > 0 and not (mixed and i == 2) and
                                   last[0] + delta[0] > 0), (name, t, i, sims)
                assert taken == near + far and taken <= batch
                assert hits == (2 if split else 1) * int(taken > 0)
                assert not (near and far)
                delta[0] -= taken
                delta[1] += near
                delta[2] += far
                probes += reads
                drains += sims
                lookups += a + b
                deliveries[i][0] += 1
                deliveries[i][1] += near
                deliveries[i][2] += far
                commits[i] += hits
            assert [a+b for a,b in zip(last, delta)] == state, (name, t, last, delta, state)
            last = state
            work.append((len(events), probes, drains, lookups, -delta[0]))
        assert last == stocks[window+1]
        saved = snapshots[window]
        # Primary zero cursor isn't serialized, extra rules include zero.
        assert saved == commits or (not commits[0] and saved == commits[1:]), (name, saved, commits)
        diffs = [after - before for before, after in zip(stocks[window], last)]
        assert sum(diffs) == 0 and all(x >= 0 for x in diffs[1:])
        sums = [sum(values) for values in zip(*work)]
        pulls, probes, drains, lookups, taken = sums
        assert lookups == pulls * 2 and taken == -diffs[0]
        if steady:
            for i, (polls, a, b) in enumerate(deliveries):
                assert polls == span // (10 if item and mixed and i == 1 else 5)
                expected = polls * (5000 if not item and mixed and i == 1 else batch)
                if name.startswith(('empty', 'full')) or mixed and i == 2:
                    expected = 0
                assert a + b == expected, (name, i, a, b, expected)
                if name.startswith('priority'):
                    assert a == 0
                elif name.startswith('nearest') or split:
                    assert b == 0
                else:
                    assert a == b
        if name.startswith(('refill', 'far-only', 'reopen')) and window == 0:
            assert taken == n * batch
        if name.startswith('refill') and window == 1:
            assert not taken
        if name.startswith('far-only'):
            assert not diffs[1]
        if name.startswith('reopen') and window == 2:
            assert diffs[1] == diffs[2] == 2 * n * batch
        if name.startswith('scarce'):
            assert sum(deliveries[0][1:]) == batch and sum(deliveries[1][1:]) == 0
        if name == 'partial' and window == 0:
            assert diffs[1:] == [batch // 4, 0]
        if name == 'partial' and window == 1:
            assert diffs[1:] == [0, batch]
        active = [m for m, w in zip(ms, work) if w[0]]
        per20 = [round(x*rate, 3) for x in (pulls, probes, drains, lookups, pulls,
                                           pulls * (7 if physical else 6), *diffs)]
        normalized = ['%s=%g:%g:%g' % (key, p*rate, a*rate, b*rate)
                      for key, (p, a, b) in zip(ids, deliveries)]
        yield [domain, name, phase, start, stop, *per20,
               max(w[0] for w in work), max(w[1] for w in work), max(w[4] for w in work),
               other_resolutions, percentile(ms), percentile(active), round(max(ms)/1e6, 3),
               ' '.join(normalized),
               ' '.join(f'{key}={p}:{a}:{b}' for key, (p, a, b) in zip(ids, deliveries))]
    trace['previous'] = commits


def report(folder):
    for domain in ('item', 'fluid'):
        verify_native(folder, domain)
    index = lines(folder / 'index.jsonl')
    expected = []
    for domain in ('item', 'fluid'):
        basic, extra = matrix(domain)
        expected.extend((domain, name, cfg) for name, cfg in (basic | extra).items())
    assert [(r['domain'], r['case'], r['cfg']) for r in index] == expected
    assert all(a['ticks'][-1] == b['ticks'][0] for a, b in zip(index, index[1:]))
    trace = {}
    with gzip.open(folder / 'meter.tsv.gz', 'rt') as f:
        for line in f:
            tick, ns, s, a, b, *events = line.strip().split('\t')
            parsed = []
            for entry in events:
                label, *values = entry.split(',')
                parsed.append([label, *map(int, values)])
            assert int(tick) not in trace
            trace[int(tick)] = int(ns), list(map(int, [s, a, b])), parsed
    writer = csv.writer(sys.stdout, lineterminator='\n')
    writer.writerow(('domain case window from_exclusive through polls20 probes20 drainSims20 lookups20 '
                     'searches20_derived nodes20_derived source20 A20 B20 maxPolls maxProbes maxMoved '
                     'otherResolutions p95_ms activeP95_ms peak_ms rulePolls20:A20:B20 windowRulePolls:A:B').split())
    for row in index:
        writer.writerows(check(row, trace))


if __name__ == '__main__':
    if not __debug__:
        raise SystemExit('Run with assertions enabled')
    report(Path(sys.argv[1]))
