"""Directed McBotty replay of an upgraded mill. Use only with seed.py and the disposable fixtures in README."""
import sys
import time
from pathlib import Path
from rcon import Rcon
from ui import Session


server = Path("runs/qa-server-deepmill")
client = Path("runs/qa-client-deepmill")
if not all((d / ".mcbotty-disposable").is_file() for d in (server, client)):
    raise SystemExit("Prepare fresh deepmill fixtures first.")
a = Session(client, Path(".local/903-upgraded/screens"))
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
    a.join_server('127.0.0.1:25915', timeout=150)


def esc():
    a.act('exit', 'raw-key', 'escape', 'click')
    time.sleep(0.5)


def press(text):
    a.click('pick', text)
    time.sleep(0.6)


def buttons():
    print([(w.get('message', w.get('text')), w.get('x'), w.get('y')) for w in a.widgets() if w.get('visible', True)][:15])


def stage():
    run('difficulty peaceful', 'gamerule doMobSpawning false', 'gamerule doDaylightCycle false', 'time set noon', 'tp DeepMill 32.5 -59 30 0 0')
    time.sleep(2)
    run('gamemode survival DeepMill', 'clear DeepMill', 'fill 22 -60 26 37 -60 42 cobblestone', 'setblock 30 -59 27 bell', 'setblock 29 -59 27 coppermine:village_noticeboard[facing=north]')
    for x in (29, 32):
        for z in (32, 35):
            run(f'fill {x} -59 {z} {x} -57 {z} oak_fence')
    run('fill 29 -56 32 32 -56 35 spruce_slab', 'setblock 31 -58 34 create:millstone', 'setblock 31 -59 34 create:cogwheel[axis=y]', 'setblock 31 -59 35 create:cogwheel[axis=y]', 'fill 30 -59 36 31 -59 36 cobblestone', 'fill 30 -59 38 31 -59 38 cobblestone', 'setblock 32 -59 37 cobblestone', 'setblock 29 -59 37 cobblestone', 'setblock 31 -58 35 coppermine:inverted_gearshift_gearbox[axis=x]', 'setblock 31 -58 36 coppermine:compound_gearbox[facing=north]', 'setblock 31 -58 37 coppermine:advanced_compact_water_mill[axis=z]{MillOutputRpm:16}', 'item replace entity DeepMill hotbar.0 with book', 'item replace entity DeepMill hotbar.1 with coppermine:omni_tool')
    time.sleep(2)
    run('data get block 31 -58 34 Speed', 'data get block 31 -58 37 MillGeneratedRpm')


def correct():
    run('setblock 31 -58 34 air', 'setblock 31 -59 34 create:millstone')
    time.sleep(2)
    run('data get block 31 -59 34 Speed')


def at_mill(slot=9, high=False):
    key('key.hotbar.' + str(slot))
    run(f'tp DeepMill 31.5 -59 32.25 0 {(-4 if high else 21)}')
    time.sleep(1)


def inspect_mill(tag, slot=2, high=False):
    at_mill(slot, high)
    use()
    time.sleep(0.8)
    print(a.screen_class())
    cap(tag)
    buttons()


def upgrade_build():
    for d in range(4):
        for u in range(-1, 5):
            height = min(2, u + 1, 4 - u)
            mat = 'bricks' if not d else 'dark_oak_planks'
            for y in range(5, 5 + height):
                if d in (0, 3):
                    run(f'setblock {32 - u} {y - 60} {32 + d} ' + ('glass' if y == 6 else 'dark_oak_planks'))
            run(f'setblock {32 - u} {height - 55} {32 + d} {mat}')
    for x in (33, 28):
        run(f'setblock {x} -59 32 stone_bricks', f'fill {x} -58 32 {x} -56 32 stripped_spruce_log', f'fill {x} -56 33 {x} -56 35 dark_oak_planks')
    for x in (32, 29):
        run(f'setblock {x} -55 33 glowstone')
    for x in (32, 30):
        run(f'setblock {x} -59 34 coppermine:precision_funnel[facing=west]')
    for x in (33, 29):
        run(f'setblock {x} -59 34 barrel')
    time.sleep(2)


def raise_line():
    for x in (29, 30, 32, 33):
        run(f'setblock {x} -59 34 air')
    run('setblock 31 -59 34 create:cogwheel[axis=y]', 'setblock 31 -58 34 create:millstone', 'setblock 32 -58 34 coppermine:precision_funnel[facing=west]', 'setblock 30 -58 34 coppermine:precision_funnel[facing=west]', 'setblock 33 -58 34 barrel', 'setblock 29 -58 34 coppermine:copper_barrel', 'item replace block 29 -58 34 container.44 with emerald 13', 'data merge block 30 -58 34 {Policy:{Amount:7,Ghosts:[{Slot:0,Stack:{id:"create:wheat_flour",count:1}}]}}')
    for x in (29, 32):
        run(f'fill {x} -59 31 {x} -58 31 stone')
    time.sleep(2)


def audit_line():
    run('data get block 31 -58 34 Speed', 'data get block 30 -58 34 Policy', 'data get block 29 -58 34 Items', 'data get block 31 -58 37 MillOutputRpm', 'clear DeepMill create:wheat_flour 0')


def board_view():
    key('key.hotbar.9')
    run('tp DeepMill 29.5 -59 29.20 180 36')
    time.sleep(1.5)
    key('key.use')
    time.sleep(1)
    print(a.screen_class())
    buttons()


def stop():
    a.disconnect()
    run("save-all flush", "stop")


def main(phase):
    join()
    time.sleep(2)
    if phase == "raised":
        stage()
        inspect_mill("mill903-raised", 2, True)
        esc()
        correct()
        at_mill()
        cap("mill903-floor")
        run("data get entity DeepMill playerGameType", "data get block 31 -59 34 Speed")
    elif phase == "collect":
        at_mill()
        run("data get block 31 -59 34 Speed", "clear DeepMill create:wheat_flour 0",
            'summon item 31.5 -57.75 34.5 {Item:{id:"minecraft:wheat",count:1},PickupDelay:40}')
        time.sleep(5)
        print(r.command("data get block 31 -59 34 OutputInventory"))
        key("key.use")
        time.sleep(1.3)
        run("clear DeepMill create:wheat_flour 0", "data get block 31 -59 34 OutputInventory",
            "data get block 31 -59 34 NeoForgeData.VillageProduction.grinding", "data get block 31 -58 37 MillOutputRpm")
        cap("mill903-collected")
    elif phase == "upgrade":
        run("clear DeepMill create:wheat_flour 0", "data get block 31 -59 34 Speed",
            "data get block 31 -59 34 NeoForgeData.VillageProduction.grinding", "data get block 31 -58 37 MillOutputRpm")
        inspect_mill("mill903-restart")
        press("Upgrades")
        press("Start upgrade")
        upgrade_build()
        inspect_mill("mill903-planned", 1)
        press("Finish")
        time.sleep(1)
        run("clear DeepMill create:wheat_flour 0", "data get block 31 -59 34 NeoForgeData.VillageProduction.grinding",
            "data get block 31 -59 34 Speed", "data get block 31 -58 37 MillOutputRpm")
        inspect_mill("mill903-automatic")
        esc()
        run("save-all flush")
        input("Record the Tier III save. Press Enter to stage the second correction. ")
        run("tp DeepMill 29.5 -59 29.0 180 38")
        for x, field in [(32, "Buffer"), (30, "Buffer"), (33, "Items"), (29, "Items"),
                         (31, "InputInventory.Items"), (31, "OutputInventory.Items")]:
            if not r.command(f"data get block {x} -59 34 {field}").strip().endswith("[]"):
                raise SystemExit("Expected empty fixture before staging the second change.")
        raise_line()
        audit_line()
        board_view()
        press("Buildings")
        cap("mill903-board")
        press("View")
        cap("mill903-rebound")
        audit_line()
        press("Buildings")
        press("View")
        cap("mill903-board-repeat")
        esc()
    elif phase == "confirm":
        audit_line()
        inspect_mill("mill903-final", 2, True)
        esc()
    stop()


if __name__ == "__main__":
    if sys.argv[1:] not in (["raised"], ["collect"], ["upgrade"], ["confirm"]):
        raise SystemExit("Choose raised, collect, upgrade or confirm")
    main(sys.argv[1])
