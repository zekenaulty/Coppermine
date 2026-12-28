"""Extra scale 3 control in the same disposable world, at an unused site. Set a fresh OUT."""
import json
import time

from replay import (close, fixture, open_view, out, page_end, press, quiet, r, require,
                    s, state)


def navigation():
    x = 147
    results = []

    def record(label, select=None):
        page = None if select is None else page_end(label, select)
        row = state(x, 'Refine', 'empty', label)
        row['page'] = page
        results.append(row)
        print(label, row['menu'], page, flush=True)
        (out / 'navigation.json').write_text(json.dumps(results) + '\n', encoding='utf-8')

    def change(task):
        with quiet():
            require(press(s, task, 62), task)
        time.sleep(.7)
        if task in ('Refine', 'Smelt'):
            active = {v['menu_index'] for v in s.screen()['slots'] if v.get('active')}
            require(s.screen_class().endswith('PlantScreen') and
                    (1 if task == 'Refine' else 75) in active, 'expected ' + task)

    fixture(x, 'Refine', 'empty')
    open_view(x, 'Refine')
    record('first', True)
    change('Smelt')
    record('smelt', False)
    change('Refine')
    record('refine', False)
    record('before-workbench', True)
    change('Workbench')
    require(s.screen_class().endswith('ProjectTableScreen'), 'expected Workbench')
    record('workbench')
    change('Refine')
    record('after-workbench', False)
    with quiet():
        close(s)
    record('closed')


if __name__ == '__main__':
    try:
        navigation()
    finally:
        r.close()
