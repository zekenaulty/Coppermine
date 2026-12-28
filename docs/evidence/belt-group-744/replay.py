"""Replay #744 on a fresh dedicated QA pair. See README for restrictions and setup."""
from contextlib import contextmanager, redirect_stdout
import json
import os
from pathlib import Path
import re
import time

import rcon
import ui
from belt_reach import named, press, slot_at
from industrial_line import put, read, require
from project_find_memory import close

WHO = "QA_Conductor"
WORN = '"neoforge:attachments"."curios:inventory".Curios[].StacksHandler.Stacks.Items[{id:"coppermine:work_belt"}].components."minecraft:custom_data"'
RECOVERY = '"neoforge:attachments"."coppermine:workshop_cursor"'
SAND = 'minecraft:sand'
ROCK = 'minecraft:cobblestone'
OTHER = 'stone coal stick dirt gravel clay coal_block flint apple wheat bread oak_log spruce_log iron_ingot gold_ingot copper_ingot brick string paper bone redstone diamond emerald potato carrot sugar feather'.split()
CASES = ['match', 'room', 'offpage', 'full', 'fullmatch', 'bag', 'bagfull', 'plus']
out = Path(os.environ['OUT'])
client, server = Path(os.environ['C']), Path(os.environ['S'])
for path in (client, server):
    require((path / '.mcbotty-disposable').is_file(), 'marked disposable pair only')
props = rcon.properties(server)
require(props['level-seed'] == '744' and props['level-type'].replace(chr(92), '') == 'minecraft:flat', 'wrong world')
out.mkdir(parents=True, exist_ok=True)
require(not any(out.iterdir()), 'new OUT only')
s = ui.Session(client, out, WHO)
remote = rcon.Rcon.for_server(server)


@contextmanager
def quiet():
    with (out / 'bridge.log').open('a') as log, redirect_stdout(log):
        yield


def cmd(op):
    return remote.command('execute in minecraft:overworld run ' + op).strip()


def entity(key):
    return cmd(f'data get entity {WHO} {key}').split('has the following entity data: ')[-1]


def decode(tag):
    # Plain fixture stacks only. Reject unrecognised output and incomplete replies.
    tag = re.sub(r'\[[BIL];', '[', tag)
    tag = re.sub(r'([{,]\s*)([A-Za-z_][A-Za-z_0-9]*):', r'\1"\2":', tag)
    tag = re.sub(r'(-?\d+)[sbfLdB](?=[\]},]|$)', r'\1', tag)
    return json.loads(tag)


def group(i, key, n):
    return f'{{Slot:{i},Type:{{id:"minecraft:{key}",count:1}},Quantity:{n}}}'


def cells(records):
    result = {v['Slot']: [v['Type']['id'] if ':' in v['Type']['id'] else 'minecraft:' + v['Type']['id'], v['Quantity']] for v in records}
    require(len(result) == len(records) and all(v['Type'].get('count', 1) == 1 for v in records), 'stock keys')
    return result


def trial(mode, x, expiry=False):
    pos = f'{x} -60 128'
    full = mode in ('full', 'fullmatch')
    bag = mode in ('bag', 'bagfull')
    pages = 1 if full else 5
    match = 0 if mode == 'offpage' else pages * 27 - 1
    initial = {'match': 254, 'room': 100, 'full': 0}.get(mode, 256)
    other = {i: ['minecraft:' + name, 1] for i, name in enumerate(OTHER[:27 if not initial else 26])} if full else {}
    # Keep the 27-address fixture below a single RCON request. Default stack count is one.
    records = [f'{{Slot:{i},Type:{{id:{key.split(":")[1]}}},Quantity:{n}}}' for i, (key, n) in other.items()]
    if initial:
        records.append(group(match, 'sand', initial))
    identity = [744, x, 128, 1]
    require(not s.screen_class() and s.status()['in_world'], 'join alone with no menu')
    require('[744]' in cmd('seed') and cmd('list').startswith('There are 1 of '), 'solo seed 744')
    require('Test passed' in cmd(f'execute if entity @a[name={WHO},gamemode=survival]'), 'Survival')
    for op in ('gamerule doMobSpawning false', 'gamerule doDaylightCycle false', 'time set noon',
               'difficulty peaceful', 'weather clear', f'tp {WHO} {x}.5 -60 131.5 180 21'):
        cmd(op)
    time.sleep(.8)
    require(cmd(f'execute if block {pos} air') == 'Test passed', 'unused site')
    cmd(f'curios clear {WHO}')
    cmd(f'clear {WHO}')
    put(cmd, pos, 'coppermine:project_table[facing=south]')
    require('Modified block data' in cmd(f'data modify block {pos} TableDrawerGroups set value [' +
                                         group(26, 'sand', 112) + ']'), 'table stock')
    belt = ('coppermine:work_belt[minecraft:custom_data={BeltFormat:1,BeltId:[I;' + ','.join(map(str, identity))
            + '],Pages:' + str(pages) + ',Stock:[' + ','.join(records) + ']}]')
    require('Replaced slot' in cmd(f'curios replace belt 0 {WHO} with {belt}'), 'wear')
    if mode == 'bagfull':
        for i in range(36):
            key = f'hotbar.{i}' if i < 9 else f'inventory.{i-9}'
            require('Replaced' in cmd(f'item replace entity {WHO} {key} with cobblestone 64'), key)
    time.sleep(.8)
    origin = time.monotonic()

    def now():
        return round((time.monotonic() - origin) * 1000)

    def open_menu():
        hit = s.state()['crosshair']
        require(hit['id'] == 'coppermine:project_table' and hit['x'] == x, 'aim')
        with quiet():
            s.act('open', 'key', 'key.use', 'click')
            time.sleep(.95)
            require(s.screen_class().endswith('ProjectTableScreen'), 'Workbench')
            if not bag:
                require(press(s, 'Belt', 30), 'Belt')
                for _ in range(pages - 1):
                    require(press(s, '›', 12), 'next lower')
            else:
                tab = named(s, 'Inventory', 56)
                if tab and tab['active']:
                    require(press(s, 'Inventory', 56), 'bag')
        return s.screen()['container_id']

    def click(xy, shift=False):
        if shift:
            s.act('shift', 'raw-key', 'key.keyboard.left.shift', 'down')
        try:
            start = now()
            status, resp = s.bridge.call('POST', '/control/mouse', dict(action='click', button=0, x=xy[0], y=xy[1]))
            require(status == 200 and resp['ok'] and resp['pressed'] and resp['released'] and resp['handled'], 'click')
        finally:
            if shift:
                s.act('release', 'raw-key', 'key.keyboard.left.shift', 'up')
        time.sleep(.18)
        return start

    menu = open_menu()
    upper = slot_at(s, 36)
    expected = [112, initial, 0, 0]

    def record(phase, start=None, capture=True):
        name = mode + '-' + phase
        if capture:
            with quiet():
                s.frame(name, 2)
        stamp = now()
        t0 = int(cmd('time query gametime').split()[-1])
        top = cells(decode(read(cmd, pos, 'TableDrawerGroups')))
        live = decode(entity(WORN))
        require(live['Pages'] == pages and live['BeltId'] == identity, 'worn Belt')
        lower = cells(live['Stock'])
        inventory = decode(entity('Inventory'))
        slots = {i['Slot']: [i['id'], i['count']] for i in inventory if 0 <= i['Slot'] < 36}
        require(all(key in (SAND, ROCK) for key, count in slots.values()), 'unexpected inventory')
        carried = cmd(f'execute if items entity {WHO} player.cursor *')
        saved = entity(RECOVERY)
        held = 0 if saved.startswith('Found no elements') else decode(saved)['count']
        require(carried == (f'Test passed, count: {held}' if held else 'Test failed')
                and (not held or decode(saved)['id'] == SAND), 'cursor')
        require(cmd(f'execute positioned {pos} if entity @e[type=item,distance=..16]') == 'Test failed', 'drops')
        t1 = int(cmd('time query gametime').split()[-1])
        supply, worn, loose, cursor = expected
        require(top == {26: [SAND, supply]}, (name, top))
        wanted = dict(other)
        if worn:
            wanted[match] = [SAND, worn]
        require(lower == wanted, (name, lower, wanted))
        require(sum(n for k, n in slots.values() if k == SAND) == loose and held == cursor, 'loose stock')
        require(sum(n for k, n in slots.values() if k == ROCK) == (2304 if mode == 'bagfull' else 0), 'bag fill')
        require(sum(expected) == 112 + initial, 'accounting')
        snapshot = s.screen()
        mid = snapshot.get('container_id')
        arrows = None
        if phase in ('closed', 'end'):
            require(not s.screen_class() and mid is None, 'menu still open')
        else:
            require(mid == menu, 'menu changed')
            if not bag and pages > 1:
                arrows = [bool(named(s, mark, 12)['active']) for mark in ('‹', '›')]
                require(arrows == [not held, False], 'selected Belt page')
        event = dict(mode=mode, phase=phase, ticks=[t0,t1], menu=mid, arrows=arrows,
                     startMs=start, sampleMs=stamp, beltId=identity, pages=pages, upper=top,
                     lower=lower, bag=slots, cursor=held, drops=0, sand=expected.copy())
        with (out / 'counts.jsonl').open('a') as log:
            log.write(json.dumps(event) + '\n')
        print(name, expected, flush=True)

    def shift(phase, move=0, to_bag=False):
        with quiet():
            start = click(upper, True)
        expected[0] -= move
        expected[2 if to_bag else 1] += move
        record(phase, start)
        return start

    record('start')
    if mode == 'match':
        shift('partial', 2)
        time.sleep(3.3)
        shift('refuse')
        time.sleep(3.3)
        refused = shift('repeat')
        tab = named(s, 'Belt', 30)
        with quiet():
            start = click((tab['x'] + 96, tab['y'] + 57))
        expected[:] = [110, 192, 0, 64]
        record('lift', start, False)
        with quiet():
            start = click(slot_at(s,64))
        expected[:] = [110, 192, 64, 0]
        record('space', start, False)
        retry = shift('retry', 64)
        print('refusal to retry ms', retry - refused, flush=True)
        if expiry:
            time.sleep(max(0, (refused + 3580 - now()) / 1000))
            record('between')
        time.sleep(3.3)
        record('expired')
    elif mode == 'plus':
        with quiet():
            start = click(upper)
        expected[:] = [48, 256, 0, 64]
        record('lift', start, False)
        with quiet():
            before = now()
            require(press(s, '+ Belt'), '+ Belt')
            s.act('clear', 'mouse', 'move', '--x', 40, '--y', 240)
        record('button', before)
        with quiet():
            start = click(upper)
        expected[:] = [112, 256, 0, 0]
        record('restored', start, False)
    else:
        shift('attempt', 64 if mode in ('bag', 'room') else 0, bag)

    with quiet():
        close(s)
    record('closed', capture=False)
    old = menu
    menu = open_menu()
    require(menu != old, 'fresh menu')
    record('reopened')
    with quiet():
        close(s)
    record('end', capture=False)


if __name__ == '__main__':
    try:
        if os.environ.get('EXPIRE') == '1':
            trial('match', 123, True)
        else:
            for i, mode in enumerate(CASES):
                trial(mode, 73 + 5 * i if i < 3 else 128 + (i - 3) * 5)
    finally:
        remote.close()
