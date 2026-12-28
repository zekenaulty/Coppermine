"""Private native quote observer. Join the fixture. Start only on the marked seed. Never repeat a mutating command."""
import contextlib
import io
import json
from pathlib import Path
import sys
import time

sys.path.insert(0, str(Path('tools/mcbotty').resolve()))
import ui
import rcon

def require(ok, why):
    if not ok:
        raise ValueError(why)

def wait(test, timeout=800):
    until=time.monotonic()+timeout
    while time.monotonic()<until:
        if value:=test():
            return value
        time.sleep(2)
    raise TimeoutError("readiness")

def owner(root,pid):
    require(pid and Path('/proc',str(pid),'cwd').resolve()==root,'unrelated process')

def run(phase):
    actor,port='QA_Quote',38750
    server=Path('runs/qa-server-quote').resolve()
    client=Path('runs/qa-client-quote').resolve()
    log=server/'native-740'
    for path in (server,client):
        require((path/'.mcbotty-disposable').is_file(),'wrong profile')
    cfg=rcon.properties(server)
    require((log/'permission').is_file() and cfg['server-ip']=='127.0.0.1' and cfg['level-seed']=='740750'
            and cfg['level-type'].endswith(':flat') and cfg['server-port']=='25750' and cfg['rcon.port']=='25751',
            'wrong server')
    root=Path('receipts')
    root.mkdir(exist_ok=True)
    owner(server,wait(lambda:rcon.server_process(server)))
    r=rcon.Rcon.for_server(server,timeout=180)
    r.wait_ready()
    cmd=r.command
    require(cmd('list').startswith('There are 0 of a max of ') and '740750' in cmd('seed'),'roster')
    if phase=='A':
        cmd('difficulty peaceful')
        cmd('gamerule doMobSpawning false')
        cmd('gamerule randomTickSpeed 0')
    print('Ready',phase)
    if phase=='A':
        require('Marked chunk' in cmd('forceload add 805 325'),'ticket')
        wait(lambda:'Test passed' in cmd('execute if loaded 802 102 322'),90)
        require('Successfully filled' in cmd('fill 800 101 320 815 101 335 minecraft:stone keep'),'floor')
    owner(client,wait(lambda:rcon.listener(port)))
    s=ui.Session(client,root/(phase+'-ui'),actor)
    s.wait_for('ready',lambda state:(state.get('screen') or {}).get('class','').rsplit('.',1)[-1]
               in ('TitleScreen','JoinMultiplayerScreen','DisconnectedScreen'),timeout=800,retry_transport=True)
    with contextlib.redirect_stdout(io.StringIO()):
        s.join_server('127.0.0.1:25750',timeout=660)
    player=wait(lambda:s.state().get('player'),150)
    require(player['name']==actor and cmd('list').strip().endswith(': '+actor),'wrong player')
    print('Joined',phase)
    if phase=='A':
        require('Teleported' in cmd(f'tp {actor} 807.5 102 328.5 180 22'),'arrival')
        time.sleep(5)
        row=cmd('native740 setup').strip()
        require(row.startswith("N740 setup "),"setup")
        with (root/'server.rows').open("x") as f:
            print("start",row,file=f)
        print(row)
    else:
        time.sleep(3)
        print(cmd("native740 see").strip())


if __name__=='__main__':
    run(sys.argv[1])
