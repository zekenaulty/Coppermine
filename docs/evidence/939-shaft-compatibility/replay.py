"""Directed workshop shaft check. Use only the isolated deepshaft fixtures in README."""
from pathlib import Path
import time

from rcon import Rcon
from ui import Session

server = Path("runs/qa-server-deepshaft")
client = Path("runs/qa-client-deepshaft")
if not all((root / ".mcbotty-disposable").is_file() for root in (server, client)):
    raise SystemExit("Prepare both disposable fixtures first.")
a = Session(client, Path(".local/939-shafts/screens"))
r = Rcon.for_server(server)


def run(*cmds):
    for cmd in cmds:
        out = r.command(cmd)
        print(out[:250])


def key(k, kind='click'):
    a.act(k, 'key', k, kind)


def use():
    key('key.sneak', 'down')
    time.sleep(0.45)
    key('key.use')
    time.sleep(0.25)
    key('key.sneak', 'up')
    time.sleep(0.55)


def cap(n):
    a.act(n, 'frame', n)


def join():
    a.join_server('127.0.0.1:25935', timeout=150)


def esc():
    a.act('exit', 'raw-key', 'escape', 'click')
    time.sleep(0.5)


def press(text):
    a.click('pick', text)
    time.sleep(0.6)


def buttons():
    print([(w.get('message', w.get('text')), w.get('x'), w.get('y')) for w in a.widgets() if w.get('visible', True)][:21])


def stage():
    run('difficulty peaceful', 'gamerule doMobSpawning false', 'gamerule doDaylightCycle false', 'time set noon', 'tp DeepShaft 32.5 -59 30 0 0')
    time.sleep(2)
    run('gamemode survival DeepShaft', 'clear DeepShaft', 'fill 22 -60 26 37 -60 42 cobblestone')
    for x in (28, 32):
        for z in (32, 35):
            run(f'fill {x} -59 {z} {x} -57 {z} oak_fence')
    run('fill 28 -56 32 32 -56 35 spruce_slab', 'setblock 31 -59 34 create:depot', 'setblock 32 -59 34 stone_bricks', 'setblock 30 -59 33 stone_bricks', 'setblock 30 -59 35 stone_bricks', 'setblock 29 -59 34 create:encased_fan[facing=east]', 'setblock 30 -59 34 water', 'setblock 28 -59 34 create:hand_crank[facing=west]', 'item replace entity DeepShaft hotbar.0 with book', 'item replace entity DeepShaft hotbar.1 with coppermine:omni_tool')


def inspect(label, slot=2):
    key('key.hotbar.' + str(slot))
    run('tp DeepShaft 29.5 -59 32.25 0 21')
    time.sleep(1.15)
    use()
    time.sleep(0.55)
    print(a.screen_class())
    cap(label)
    buttons()


def gear(axis='y'):
    run('setblock 28 -59 34 air', 'setblock 28 -59 34 create:cogwheel[axis=x]', 'setblock 28 -58 34 create:cogwheel[axis=x]', 'setblock 27 -58 34 create:gearbox[axis=y]', f'setblock 27 -58 35 coppermine:inverted_gearshift_gearbox[axis={axis}]', 'setblock 27 -58 36 coppermine:compound_gearbox[facing=north]', 'fill 27 -59 36 28 -59 36 cobblestone', 'fill 27 -59 38 28 -59 38 cobblestone', 'setblock 26 -59 37 cobblestone', 'setblock 29 -59 37 cobblestone', 'setblock 27 -58 37 coppermine:advanced_compact_water_mill[axis=z]{MillOutputRpm:16}')
    time.sleep(2)


def signal(on):
    run('setblock 27 -57 35 ' + ('redstone_block' if on else 'air'))
    time.sleep(2)


def report(axis='x'):
    run('data get block 29 -59 34 Speed', 'data get block 27 -58 37 MillOutputRpm', 'data get block 27 -58 37 MillGeneratedRpm', 'data get block 27 -58 36 Speed', 'data get block 27 -58 35 Speed', 'data get block 31 -59 34 HeldItem.Item', 'data get block 29 -59 34 Network')
    for pos, state in [('27 -58 35', f'coppermine:inverted_gearshift_gearbox[axis={axis},powered=true]'), ('27 -58 36', 'coppermine:compound_gearbox[facing=north]'), ('27 -58 37', 'coppermine:advanced_compact_water_mill[axis=z]')]:
        run(f'execute if block {pos} {state}')


def upgrade():
    for d in range(4):
        for u in range(-1, 6):
            height = min(2, u + 1, 5 - u)
            mat = 'prismarine_bricks' if not d else 'prismarine'
            for y in range(5, 5 + height):
                if d in (0, 3):
                    run(f'setblock {32 - u} {y - 60} {32 + d} ' + ('glass' if y == 6 else 'prismarine'))
            run(f'setblock {32 - u} {height - 55} {32 + d} {mat}')
    for x in (33, 27):
        run(f'setblock {x} -59 32 stone_bricks', f'fill {x} -58 32 {x} -56 32 stripped_spruce_log', f'fill {x} -56 33 {x} -56 35 prismarine')
    for x in (32, 28):
        run(f'setblock {x} -55 33 shroomlight')
    run('setblock 31 -59 32 coppermine:copper_barrel', 'setblock 31 -59 36 barrel', 'item replace block 31 -59 32 container.44 with emerald 13', 'setblock 31 -59 33 coppermine:precision_funnel[facing=north]', 'data merge block 31 -59 33 {Policy:{Amount:7,Ghosts:[{Slot:0,Stack:{id:"coppermine:washed_iron_grain",count:1}}]}}', 'setblock 31 -59 35 coppermine:precision_funnel[facing=north]')
    time.sleep(2)


def audit():
    report()
    run('data get block 31 -59 33 Policy', 'data get block 31 -59 32 Items', 'data get block 31 -59 36 Items')
