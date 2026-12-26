"""McBotty readback from server-synced screens. Configure via RCON while frozen, then inspect."""
import time
import mcbotty
from fixture import s, cmd, W, N, A, B, pipe
from project_find_memory import close

poses = {
    W: "7.5 -60 11.5 180 20.5",
    N: "8.5 -60 4.5 0 20.5",
    A: "5.5 -60 10.5 180 20.5",
    B: "3.5 -60 10.5 180 20.5",
}
arms = {W: "East", N: "South", A: "North", B: "West"}


def widgets():
    return [(mcbotty.label_of(w), w) for w in s.widgets() if w.get('visible', True)]


def point(label):
    for _ in range(12):
        w = next((w for t, w in widgets() if t.startswith(label)), None)
        if w:
            break
        time.sleep(.3)
    else:
        raise ValueError((label, [t for t,w in widgets()]))
    return w['x'] + w['width'] / 2, w['y'] + w['height'] / 2


def snap(name, label=None):
    x, y = point(label) if label else (5, 340)
    s.act('hover', 'mouse', 'move', '--x', x, '--y', y)
    time.sleep(0.6)
    print(s.frame(name, 0))


def inspect(pos, domain, name, last=False, summary=False):
    close(s)
    cmd('tp ArchFlow ' + poses[pos])
    s.act('hand', 'key', 'key.hotbar.1', 'click')
    for _ in range(12):
        time.sleep(.35)
        hit = s.state()['crosshair']
        if pipe in str(hit) and all(hit.get(k) == v for k, v in zip(('x', 'y', 'z'), map(int, pos.split()))):
            break
    assert pipe in str(hit), hit
    s.act('open', 'key', 'key.use', 'click')
    time.sleep(1)
    assert s.screen_class().endswith('ConduitScreen'), s.screen_class()
    s.click('tab', 'Items' if domain == 'item' else 'Fluids')
    s.click('arm', arms[pos] + ' ·')
    s.click('edit', 'Configure selected block')
    point('Independent colour rules')
    if last:
        x, y = point('Independent colour rules')
        s.act('last', 'mouse', 'click', '--x', x, '--y', y, '--button', 1)
        time.sleep(.6)
        point('Extract channel: black')
    snap(name, 'Routing: ' if pos in (W, N) else 'Raise insertion priority')
    if summary:
        snap(name + '-rules', 'Independent colour rules')
    close(s)
