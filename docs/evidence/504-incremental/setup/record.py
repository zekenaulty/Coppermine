"""McBotty adapter for #665. Supply a fresh 1.21.1 disposable run, pinned one_block.py, and evidence directory.

No production assets are embedded. Keep private McBotty actions and logs outside public evidence.
"""
import argparse
from hashlib import sha256
import json
from pathlib import Path
import sys
import time

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--scenario", type=Path, required=True)
parser.add_argument("--game-dir", type=Path, required=True)
parser.add_argument("--evidence", type=Path, required=True)
parser.add_argument("--new-world", action='store_true')
args = parser.parse_args()
game = args.game_dir.resolve()
if not game.name.startswith('qa-client-') or not (game / '.mcbotty-disposable').is_file():
    raise SystemExit('Prepare a disposable QA profile first')
if sha256(args.scenario.read_bytes()).hexdigest() != '924648d14a4f3613b2438e2aef1678e554b22ef9a7b82832baf0067ca7ec548e':
    raise SystemExit('Expected one_block.py as at 30432d8d')
sys.path.insert(0, str(args.scenario.resolve().parent))
import one_block
from one_block import ui, command, join_latest

out = args.evidence.resolve()
out.mkdir(parents=True,exist_ok=True)
def hud(session):
    session.act("hud", "raw-key", "key.keyboard.f1", "click")
    time.sleep(.45)
def select(data, keys):
    return {k: data.get(k) for k in keys.split()}
class Capture(ui.Session):
    def frame(self, name, settle=0):
        hand = name.endswith('-hand')
        if hand:
            hud(self)
        state = self.state()
        data = {
            'feet': select(state['player'], 'x y z yaw pitch gamemode on_ground selected_slot effects_total'),
            'world': state['world'],
            'displays': [select(e, 'type x y z yaw pitch') for e in state['nearby']['entities']
                         if e['type'] in ('minecraft:item_frame','minecraft:item_display')],
            'hud':hand, 'settle_ticks':settle,
        }
        path = super().frame(name,settle)
        if hand:
            hud(self)
        data['capture'] = select(json.loads(path.with_suffix('.json').read_text()),'image game_time_before game_time_after')
        data['sha256'] = sha256(path.read_bytes()).hexdigest()
        (out/(name+'-setup.json')).write_text(json.dumps(data,indent=2)+'\n')
        if name.endswith('-zoom'):
            command(self, 'gamerule sendCommandFeedback true')
            subject = '@e[type=minecraft:item_display,tag=one_block,limit=1]'
            for key in ('item_display','transformation.scale','billboard','brightness'):
                command(self, f'data get entity {subject} {key}')
        return path

ui.Session = Capture
s=Capture(game,out)
if args.new_world:
    s.create_world('665')
else:
    join_latest(s)
time.sleep(3)
for _ in range(3):
    if s.screen_class():
        one_block.close(s)
command(s,'gamerule doMobSpawning false','gamerule doWeatherCycle false','gamerule doDaylightCycle false',
        'gamerule sendCommandFeedback false', 'gamerule randomTickSpeed 0', 'time set noon','weather clear',
        'gamemode creative', 'tp @s 250 -60 -200 0 15')
time.sleep(2)
command(s,'fill 247 -61 -201 253 -61 -196 minecraft:grass_block replace')
hud(s)
sys.argv=[str(args.scenario), '--game-dir',str(game),'--evidence',str(out),'--block','coppermine:remote_conduit',
          '--item','coppermine:remote_conduit','--name','conduit','--zoom','3']
one_block.main()
# Same camera as the display. Three white blocks next to two black blocks make a 5 by 2 rectangle,
# its north face is exactly 2.5 m down the camera axis. Remove it again before the next run.
command(s, 'fill 248 -60 -197 250 -59 -197 minecraft:white_concrete replace',
        'fill 251 -60 -197 252 -59 -197 minecraft:black_concrete replace')
time.sleep(2)
s.frame('reference',2)
command(s, 'fill 248 -60 -197 252 -59 -197 minecraft:air replace')
time.sleep(1)
s.frame('empty',2)
hud(s)
s.act("done","release-all")
print("Recorded all 6 views")
