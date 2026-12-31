"""Directed #903 actions on the dedicated legacy_903 fixture. Run named phases in README order."""
from pathlib import Path
import sys
import time

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from ui import Session
from rcon import Rcon, properties

client = Path("runs/qa-client-deep903")
server = Path("runs/qa-server-deep903")
evidence = Path(".local/mcbotty/deep903")
for folder in (client, server):
    if folder.is_symlink() or not (folder / ".mcbotty-disposable").is_file():
        raise SystemExit("Only use the paired deep903 disposable folders.")
config = properties(server)
if config.get("server-port") != "25905" or config.get("rcon.port") != "25906":
    raise SystemExit("Check the deep903 fixture ports.")
a = Session(client, evidence)
r = Rcon.for_server(server)


def run(*commands):
    for command in commands:
        print(r.command(command))


def key(k, kind="click"):
    a.act(k, "key", k, kind)


def use():
    key("key.sneak", "down")
    try:
        time.sleep(.45)
        key("key.use")
        time.sleep(.25)
    finally:
        key("key.sneak", "up")
    time.sleep(.55)


def cap(name):
    a.act(name, "frame", name)


def press(label):
    a.click("pick", label)
    time.sleep(.6)


def close():
    a.act("exit", "raw-key", "escape", "click")
    time.sleep(.5)


def click_mill(slot, y, tag):
    key('key.hotbar.' + str(slot))
    run(f'tp Deep903 31.5 -59 32.25 0 {(-4 if y > -58 else 21)}')
    time.sleep(1)
    use()
    time.sleep(0.7)
    print('screen', a.screen_class())
    cap(tag)

def stage():
    run('difficulty peaceful', 'gamerule doMobSpawning false', 'gamerule doDaylightCycle false', 'time set noon', 'tp Deep903 32.5 -59 30 0 0')
    time.sleep(2)
    run('clear Deep903', 'fill 22 -60 28 37 -60 42 cobblestone', 'setblock 30 -59 29 bell', 'setblock 29 -59 29 coppermine:village_noticeboard[facing=north]', "summon villager 27 -59 29 {NoAI:1b,PersistenceRequired:1b,VillagerData:{type:'minecraft:plains',profession:'minecraft:mason',level:2}}")
    for x in (29, 32):
        for z in (32, 35):
            run(f'fill {x} -59 {z} {x} -57 {z} oak_fence')
    run('fill 29 -56 32 32 -56 35 spruce_slab', 'setblock 31 -58 34 create:millstone', 'setblock 31 -59 34 create:hand_crank[facing=down]', 'item replace entity Deep903 hotbar.0 with book', 'item replace entity Deep903 hotbar.1 with coppermine:omni_tool')
    time.sleep(1)

def convert():
    run('setblock 31 -58 34 air', 'setblock 31 -59 34 create:millstone', 'setblock 31 -59 35 create:cogwheel[axis=y]', 'setblock 31 -58 35 create:hand_crank[facing=up]')
    time.sleep(1)

def restored():
    run('setblock 31 -58 35 air', 'setblock 31 -59 35 air', 'setblock 31 -59 34 air', 'setblock 31 -58 34 create:millstone', 'setblock 31 -59 34 create:hand_crank[facing=down]')
    time.sleep(1)

def open_board():
    key('key.hotbar.9')
    run('tp Deep903 29.5 -59 30.7 180 40')
    time.sleep(1.2)
    key('key.use')
    time.sleep(1)
    print(a.screen_class())

def open_face():
    key('key.hotbar.9')
    run('tp Deep903 32.5 -59 29.4 0 3')
    time.sleep(1.2)
    key('key.use')
    time.sleep(0.9)
    print(a.screen_class())


def check(screen=""):
    actual = a.screen_class()
    if (screen and not actual.endswith(screen)) or (not screen and actual):
        raise RuntimeError(f"Expected {screen or 'world'}, saw {actual}")


if __name__ == "__main__":
    if sys.argv[1:] == ["raised"]:
        a.join_server("127.0.0.1:25905", timeout=150)
        time.sleep(3)
        stage()
        click_mill(1, -57.5, "903-raised-good")
        check("MillUpgradeScreen")
        close()
        click_mill(2, -57.5, "903-tools")
        check("BuildingScreen")
        press("Fit plaque")
        close()
    elif sys.argv[1:] == ["floor"]:
        check()
        convert()
        click_mill(1, -58.5, "903-book")
        check()
        click_mill(2, -58.5, "903-omni")
        check()
        open_face()
        check("BuildingScreen")
        cap("903-plaque")
        close()
        open_board()
        press("Buildings")
        press("View")
        check("BuildingScreen")
        cap("903-board")
        close()
    elif sys.argv[1:] == ["rejoin"]:
        a.join_server("127.0.0.1:25905", timeout=150)
        time.sleep(3)
        click_mill(1, -58.5, "903-reloaded")
        check()
        open_face()
        check("BuildingScreen")
        cap("903-reloaded-plaque")
        close()
        restored()
        click_mill(1, -57.5, "903-restored")
        check("MillUpgradeScreen")
        close()
    else:
        raise SystemExit("Use raised, floor or rejoin per the directed replay.")
