"""Repeat with Meter.java present. Use only in disposable ar642 after the untouched-pack checks."""
import json

from fixture import advance, clear, cmd, cursor, ends, guard, layout, out, tick, W, N
from native import cases

MAX = 100_000_000
LOAD = MAX // 2


def meter(s=-1, a=-1, b=-1, slots=1):
    reply = cmd(f'meter642 {s} {a} {b} {slots}')
    assert reply.startswith('stock '), reply
    return list(map(int, reply.split()[1:]))


def run(domain):
    guard()
    clear()
    for pos in ends:
        cmd(f'setblock {pos} {"gold_block" if domain == "item" else "diamond_block"}')

    def measure(name, cfg, initial=(LOAD, 0, 0), intervals=(20, 40, 40, 40), *, reset=True, slots=1):
        print(domain, name, flush=True)
        if reset:
            layout(domain, **cfg)
        stocks = meter(*initial, slots=slots)
        times = [tick()]
        checkpoints = [stocks]
        commits = []
        for n in intervals:
            times.append(advance(n, sprint=True))
            checkpoints.append(meter(slots=slots))
            commits.append(cursor(W, domain) + (cursor(N, domain) if cfg.get('physical') else []))
            assert sum(checkpoints[-1]) == sum(stocks), checkpoints
        with (out / 'index.jsonl').open('a') as f:
            print(json.dumps(dict(domain=domain, case=name, cfg=cfg, slots=slots,
                                  ticks=times, stocks=checkpoints, cursors=commits)), file=f)

    for name, cfg in cases.items():
        measure(name, cfg)
    for count in (1, 2, 16):
        measure(f'nearest-{count}', dict(count=count, rr=False))
        measure(f'priority-{count}', dict(count=count, priority=5))
    measure('mixed', dict(count=3, mixed=True, distinct=True))
    if domain == 'item':
        measure('fragmented', {}, slots=2)
    for count in (1, 16):
        cfg = dict(count=count)
        batch = 64 if domain == 'item' else 20_000
        measure(f'empty-{count}', cfg, (0, 0, 0))
        measure(f'refill-{count}', cfg, (count * batch, -1, -1), (5, 20), reset=False)
        measure(f'full-{count}', cfg, (LOAD, MAX, MAX))
        measure(f'far-only-{count}', cfg, (-1, -1, 0), (5, 15, 20), reset=False)
        measure(f'reopen-{count}', cfg, (-1, 0, -1), (5, 15, 20), reset=False)
    measure('partial', {}, (LOAD, MAX - batch // 4, 0), (5, 5, 10))
    for i in range(1, 9):
        measure(f'scarce-{i}', dict(count=2, distinct=True), (batch, 0 if i == 1 else -1, 0 if i == 1 else -1),
                (5,), reset=i == 1)


if __name__ == '__main__':
    for domain in ('item', 'fluid'):
        run(domain)
