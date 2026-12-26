"""#642 pinned McBotty fixture. Only for the fresh ar642 world described in README.md."""
import json
import os
import re
import time
from pathlib import Path

import rcon
import ui

server = Path('runs/qa-server-ar642')
client = Path('runs/qa-client-ar642')
out = Path(os.environ['Q'])
for folder in (server, client):
    if folder.is_symlink() or not (folder / '.mcbotty-disposable').is_file():
        raise SystemExit('prepare ar642 first')
props = rcon.properties(server)
if (props['level-seed'], props['server-port'], props['rcon.port']) != ('642', '25864', '25874'):
    raise SystemExit('unexpected world or ports')
remote = rcon.Rcon.for_server(server)
s = ui.Session(client, out / 'ui', 'ArchFlow')
W, N, A, B = '7 -60 8', '8 -60 7', '5 -60 7', '3 -60 7'
ends = ['8 -60 8', '5 -60 6', '2 -60 7']
pipe = 'coppermine:copperline_conduit'


def cmd(command):
    reply = remote.command(command)
    with (out / 'ledger.jsonl').open('a') as f:
        print(json.dumps([command, reply]), file=f)
    if any(x in reply for x in ('<--[HERE]', 'Unknown or incomplete', 'Expected ', 'Invalid ')):
        raise RuntimeError((command, reply))
    return reply


def guard():
    if not re.search(r'1 of a max of \d+ players online: ArchFlow$', cmd('list').strip()):
        raise RuntimeError('join alone as ArchFlow')


def tick():
    return int(re.search(r'(\d+)\D*$', cmd('time query gametime'))[1])


def advance(n, sprint=False):
    before = tick()
    # On 1.21.1, sprinting from frozen also advances the transition tick.
    cmd(f'tick sprint {n-1}t' if sprint else f'tick step {n}')
    deadline = time.monotonic() + 90
    while time.monotonic() < deadline:
        time.sleep(0.20 if sprint else 0.06)
        now = tick()
        if now >= before + n:
            assert now == before + n, (n, before, now)
            return now
    raise TimeoutError((n, before, now))


def setup():
    guard()
    for c in ('difficulty peaceful', 'gamerule doMobSpawning false', 'time set noon',
              'gamerule doDaylightCycle false', 'weather clear', 'gamerule doWeatherCycle false',
              'gamerule doTileDrops false', 'tp ArchFlow 7.5 -60 11.5 180 20.5',
              'item replace entity ArchFlow hotbar.0 with coppermine:omni_tool'):
        cmd(c)
    time.sleep(1)
    cmd('tick freeze')


def conduit(pos, domain, arm, rules):
    # Primary target touches the arm. Other rules carry an explicit block face and zero-based ID.
    first, *more = rules
    cmd(f'setblock {pos} air')
    cmd(f'setblock {pos} {pipe}{{Ports:{{{domain}:{{{arm}:{{{first[2]}}}}}}}}}')
    for target, index, settings in more:
        tag = f'{{Domain:"{domain}",Arm:"{arm}",Target:"{target}",Rule:{index},{settings}}}'
        reply = cmd(f'data modify block {pos} BlockFaces append value {tag}')
        assert 'Modified' in reply, reply


def layout(domain, count=1, distinct=False, physical=False, alias=False, rr=True, priority=0, mixed=False):
    guard()
    assert not physical or count == 2 and not alias
    assert not alias or count == 2
    cmd(f'setblock {W} air')
    cmd(f'setblock {N} air')
    cmd(f'fill 3 -60 7 7 -60 7 {pipe}')
    for pos, arm, target, rank in ((A, 'north', 'south', 0), (B, 'west', 'east', priority)):
        conduit(pos, domain, arm, [(target, i, f'Insert:1b,InsertChannel:{i}b,Priority:{rank}')
                                    for i in range(count if distinct else 1)])
    rules = []
    for i in range(count):
        channel = i if distinct else 0
        speed = 7 if domain == 'item' else 6
        extra = ''
        if mixed:
            # Full speed, half/quarter speed and a third rule rejecting this resource.
            if i == 1:
                speed -= 1
            key, sample = ('Items', 'id:"minecraft:iron_ingot",count:1') if domain == 'item' else (
                'Fluids', 'id:"minecraft:water",amount:1000')
            extra = f',ExtractFilter:{{Deny:{int(i == 2)}b,{key}:[{{Slot:0b,{sample}}}]}}'
        port = (f'Extract:1b,Control:"ALWAYS",Speed:{speed}b,ExtractChannel:{channel}b,'
                f'RoundRobin:{int(rr)}b{extra}')
        other = i == 1 and (physical or alias)
        rules.append(('north' if other else 'west', 0 if other else i, port))
    conduit(W, domain, 'east', rules[:1] if physical else rules)
    if physical:
        conduit(N, domain, 'south', rules[1:])


def cursor(pos, domain):
    arm = 'east' if pos == W else 'south'
    primary = cmd(f'data get block {pos} Ports.{domain}.{arm}')
    assert 'Extract: 1b' in primary, primary
    more = cmd(f'data get block {pos} BlockFaces')
    return [int(n) for n in re.findall(r'Cursor: (\d+)', primary + more)]


def clear():
    guard()
    cmd('fill 0 -60 4 10 -32 10 air')
