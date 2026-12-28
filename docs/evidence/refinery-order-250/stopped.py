"""Use after recovery_stop.stop_and_verify and a clean server process exit only."""
import json
import os
from pathlib import Path

import rcon
import recovery_stop
import world_files


def audit(server):
    world = server / 'world'
    if (server.name != 'qa-server-f250r' or not (server / '.mcbotty-disposable').is_file()
            or rcon.properties(server)['level-seed'] != '484'
            or not recovery_stop.released(world / 'session.lock')):
        raise ValueError('expected stopped disposable f250r world')
    player, = (world / 'playerdata').glob('*.dat')
    saved = world_files.read(player)
    inventory = {str(v['Slot']): [v['id'], v['count']] for v in saved['Inventory']
                 if v['Slot'] < 36 or v['Slot'] == 103}
    if saved.get('neoforge:attachments', {}).get('coppermine:workshop_cursor'):
        raise ValueError('cursor')
    stations = {}
    for x in range(18, 134, 5):
        region = world_files.chunk(world / 'region', x // 16, 8)
        block, = [b for b in region['block_entities'] if (b['x'], b['y'], b['z']) == (x, -60, 128)]
        module = block['CopperlineRefiner']
        counts = [sum(stack['count'] for stack in module.get(k, {}).get('Items', []))
                  for k in ('Meshes', 'TrayIn', 'TrayOut', 'KilnBay')]
        if any(counts):
            raise ValueError((x, counts))
        stations[str(x)] = counts
    return dict(inventory=inventory, stations=stations)


if __name__ == '__main__':
    print(json.dumps(audit(Path(os.environ['S']))))
