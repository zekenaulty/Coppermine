"""Private two-boot capacity probe. Start only on the marked seed. Never repeat a mutating command."""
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

STEPS={'A':['setup','zero','two','merge','late','cursor','worn','one'], 'B':['reload']}


def run(phase):
    actor,port='QA_Change',38740
    server=Path('runs/qa-server-change').resolve()
    client=Path('runs/qa-client-change').resolve()
    log=server/'change-740'
    for path in (server,client):
        require((path/'.mcbotty-disposable').is_file(),'wrong profile')
    cfg=rcon.properties(server)
    require((log/'permission').is_file() and cfg['server-ip']=='127.0.0.1' and cfg['level-seed']=='740723'
            and cfg['level-type'].endswith(':flat') and cfg['server-port']=='25740' and cfg['rcon.port']=='25741',
            'wrong server')
    root=Path('receipts')
    root.mkdir(exist_ok=True)
    if phase!='A':
        require((root/(chr(ord(phase)-1)+'.saved')).is_file(),'unverified preceding stop')
    require(not (log/(STEPS[phase][0]+'.started')).exists(),'step already attempted')
    owner(server,wait(lambda:rcon.server_process(server)))
    r=rcon.Rcon.for_server(server,timeout=180)
    r.wait_ready()
    cmd=r.command
    require(cmd('list').startswith('There are 0 of a max of ') and '740723' in cmd('seed'),'roster')
    if phase=='A':
        cmd('difficulty peaceful')
        cmd('gamerule doMobSpawning false')
        cmd('gamerule randomTickSpeed 0')
    print('Ready',phase)
    require('Marked chunk' in cmd('forceload add 805 325'),'ticket')
    wait(lambda:'Test passed' in cmd('execute if loaded 802 102 322'),90)
    if phase=='A':
        require('Successfully filled' in cmd('fill 800 101 320 815 101 335 minecraft:stone keep'),'floor')
    owner(client,wait(lambda:rcon.listener(port)))
    s=ui.Session(client,root/(phase+'-ui'),actor)
    s.wait_for('ready',lambda state:(state.get('screen') or {}).get('class','').rsplit('.',1)[-1]
               in ('TitleScreen','JoinMultiplayerScreen','DisconnectedScreen'),timeout=800,retry_transport=True)
    with contextlib.redirect_stdout(io.StringIO()):
        s.join_server('127.0.0.1:25740',timeout=660)
    player=wait(lambda:s.state().get('player'),150)
    require(player['name']==actor and cmd('list').strip().endswith(': '+actor),'wrong player')
    print('Joined',phase)
    with (root/(phase+'.rows')).open('x') as out:
        for step in STEPS[phase]:
            if step=='setup':
                require('Teleported' in cmd(f'tp {actor} 807.5 102 327.5 180 10'),'arrival')
                time.sleep(5)
            if step=='reload': time.sleep(5)
            owner(server,rcon.server_process(server))
            owner(client,rcon.listener(port))
            require(cmd('list').strip().endswith(': '+actor),'disconnected')
            row=cmd('change740 '+step).strip()
            print(row[:165],flush=True)
            require(row.startswith('C740 '+step+' ') and row==(log/(step+'.ok')).read_text(),'step refused')
            print(row,file=out,flush=True)
        require('Unmarked chunk' in cmd('forceload remove 805 325'),'ticket release')
        require('Saved the game' in cmd('save-all'),'ordinary save')
    print('Stopping',phase)
    require(r.stop(timeout=200),'stop')
    print('Closed',phase)


if __name__=='__main__':
    run(sys.argv[1])
