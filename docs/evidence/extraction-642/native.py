"""Check unconstrained throughput on ordinary double chests and Create tanks."""
import json
import re

from fixture import advance, cmd, cursor, ends, guard, layout, out, tick, W, N

chests = [['8 -60 8', '9 -60 8'], ['5 -60 6', '6 -60 6'], ['1 -60 7', '2 -60 7']]
tanks = [('8 -60 8', '10 -37 10'), ('5 -60 4', '7 -37 6'), ('0 -60 7', '2 -37 9')]


def build(domain):
    guard()
    if domain == 'item':
        for pair in chests:
            for pos, side in zip(pair, ('left', 'right')):
                cmd(f'setblock {pos} chest[facing=north,type={side}]')
    else:
        for first, last in tanks:
            cmd(f'fill {first} {last} create:fluid_tank')
    advance(40)


def prime(domain):
    if domain == 'item':
        stock = ','.join(f'{{Slot:{slot}b,id:"iron_ingot",count:64}}' for slot in range(27))
        for i, pair in enumerate(chests):
            for pos in pair:
                cmd(f'data merge block {pos} {{Items:[{stock if i == 0 else ""}]}}')
    else:
        for i, (pos, _) in enumerate(tanks):
            value = '{Fluid:{id:"minecraft:water",amount:1600000}}' if i == 0 else '{}'
            cmd(f'data modify block {pos} TankContent set value {value}')


def stock(domain):
    if domain == 'item':
        return [sum(int(n) for pos in pair for n in re.findall(
            r'count: (\d+)', cmd(f'data get block {pos} Items'))) for pair in chests]
    return [int((re.findall(r'amount: (\d+)', cmd(f'data get block {pos} TankContent')) or [0])[0])
            for pos, _ in tanks]


cases = {
    'single': {}, 'two': dict(count=2), 'sixteen': dict(count=16),
    'physical': dict(count=2, physical=True), 'alias': dict(count=2, alias=True),
    'two-colors': dict(count=2, distinct=True), 'sixteen-colors': dict(count=16, distinct=True),
    'physical-colors': dict(count=2, physical=True, distinct=True),
}


def compare(domain):
    guard()
    amount = 64 if domain == 'item' else 20000
    for name, cfg in cases.items():
        count = cfg.get('count', 1)
        layout(domain, **cfg)
        prime(domain)
        before = stock(domain)
        assert before == [3456 if domain == 'item' else 1600000, 0, 0], before
        log = [[tick(), before, [0] * count]]
        for i in range(1, 4):
            now = advance(5)
            state = stock(domain)
            cursors = cursor(W, domain) + (cursor(N, domain) if cfg.get('physical') else [])
            log.append([now, state, cursors])
            print(domain, name, log[-1])
            assert sum(before) == sum(state) and before[0] - state[0] == count * i * amount
            assert cursors == [i] * count
        assert all(b - a == count * amount for a, b in zip(log[1][1][1:], state[1:]))
        with (out / f'native-{domain}.jsonl').open('a') as f:
            print(json.dumps([name, log]), file=f)


def fragmented():
    guard()
    layout('item')
    stacks = ','.join(f'{{Slot:{slot}b,id:"iron_ingot",count:32}}' for slot in range(27))
    for i, pair in enumerate(chests):
        for pos in pair:
            cmd(f'data merge block {pos} {{Items:[{stacks if i == 0 else ""}]}}')
    log = [[tick(), stock('item'), [0]]]
    assert log[0][1] == [1728, 0, 0]
    for i in range(1, 6):  # 20 warm, then four matched 20-tick windows
        now = advance(20)
        state = stock('item')
        pos = cursor(W, 'item')
        log.append([now, state, pos])
        print('fragmented', log[-1])
        assert state == [1728 - i * 256, i * 256, 0] and pos == [i * 8]
    with (out / 'native-item.jsonl').open('a') as f:
        print(json.dumps(['fragmented', log]), file=f)
