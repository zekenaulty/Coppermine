"""Export relay hold excess in the measured intervals, excluding joins and menus between clicks."""
from collections import defaultdict
import json
from pathlib import Path
import sys


def extract(folder, raw):
    times = json.loads(raw.read_text())
    rows = []
    for label in ['control', 'probe']:
        for path in sorted((folder / label).glob('*-*-*.json')):
            d = json.loads(path.read_text())
            for event in d['events']:
                lo = event['issuedNs'] / 1e6
                hi = lo + event['frames'][-1][1]
                obs = defaultdict(list)
                for direction, t, late in times:
                    if lo <= t <= hi:
                        obs[direction].append(late)
                if set(obs) != {'up', 'down'}:
                    raise ValueError((path.name, event['phase'], 'missing direction'))
                rows.append([label, d['index'], event['phase'], d['oneWayMs'], obs['up'], obs['down']])
    if len(rows) != 256:
        raise ValueError('incomplete relay trials')
    with (folder / 'relay-ms.json').open('x') as f:
        f.write(json.dumps(rows) + '\n')


if __name__ == '__main__':
    extract(Path(sys.argv[1]), Path(sys.argv[2]))
