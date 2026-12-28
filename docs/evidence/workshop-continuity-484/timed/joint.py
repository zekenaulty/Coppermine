"""Supplementary paired pixel control in the scale 3 disposable world. Use a new OUT."""
import json

from passive import JointWatch
from replay import (MESH, ORE, close, event, fixture, open_view, out, page_end, quiet,
                    r, require, s, state)


def joint(x, view):
    ref = view == 'Refine'
    bank, target, cell, lot = ('Meshes', 1, 1, [MESH, 1]) if ref else ('TrayIn', 75, 0, [ORE, 31])
    record = dict(x=x, view=view, kind='joint', window=s.status()['window'], states=[], events=[])
    path = out / f'{view}-joint.json'

    def sample(phase):
        row = state(x, view, 'empty', phase)
        require(not row['cursor'], 'unexpected cursor')
        record['states'].append(row)
        path.write_text(json.dumps(record) + '\n', encoding='utf-8')
        return row

    fixture(x, view, 'empty')
    open_view(x, view)
    record['initial'] = page_end(None, True)
    sample('start')
    for i in range(10):
        for deposit in (True, False):
            hotbar = 36 if i == 0 and deposit else 42
            slot = hotbar if deposit else target
            phase = ('insert' if deposit else 'withdraw') + str(i)
            entry = event(slot, [hotbar, target], shift=True, camera=JointWatch)
            entry['phase'] = phase
            record['events'].append(entry)
            row = sample(phase)
            if deposit:
                require(row[bank] == {cell: lot}, 'missing deposit')
            else:
                require(not row[bank] and row['bag'][8] == lot, 'missing withdrawal')
        print(view, i + 1, flush=True)
    record['return'] = page_end(None, False)
    require(record['initial'] == record['return'] == [True, False], 'page')
    with quiet():
        close(s)
    sample('closed')
    open_view(x, view)
    sample('reopened')
    with quiet():
        close(s)
    sample('end')


if __name__ == '__main__':
    try:
        joint(152, 'Smelt')
        joint(157, 'Refine')
    finally:
        r.close()
