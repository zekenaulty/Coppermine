"""Repeat one pass against a running, isolated ar642 server and client. See docs/evidence/extraction-642/REPLAY.md."""
import argparse
import sys
from pathlib import Path

if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('mode', choices=('stock', 'meter'))
    args = p.parse_args()
    if not __debug__:
        raise SystemExit('Run with assertions enabled')

scenario = Path(__file__).resolve().parent
sys.path[:0] = [str(scenario.parents[2] / "docs/evidence/extraction-642"), str(scenario.parent)]
from fixture import A, B, W, N, clear, cmd, guard, layout, out, s, server, setup
from native import build, compare, fragmented, prime
from readback import inspect
from trials import run


def stock():
    clear()
    build('item')
    layout('item', count=16, distinct=True)
    prime('item')
    inspect(W, 'item', 'items-sixteen', last=True, summary=True)
    compare('item')
    fragmented()
    layout('item', count=2, physical=True, distinct=True)
    inspect(W, 'item', 'west')
    inspect(N, 'item', 'north')
    layout('item', rr=False, priority=5)
    inspect(W, 'item', 'nearest')
    inspect(A, 'item', 'near')
    inspect(B, 'item', 'far')

    clear()
    build('fluid')
    compare('fluid')
    layout('fluid', count=16, distinct=True)
    inspect(W, 'fluid', 'fluid-sixteen', last=True, summary=True)
    layout('fluid', count=2, physical=True, distinct=True)
    inspect(N, 'fluid', 'fluid-north')
    inspect(W, 'fluid', 'fluid-west')
    layout('fluid', count=16)
    inspect(W, 'fluid', 'fluid-same', summary=True)
    inspect(B, 'fluid', 'fluid-far')


def shutdown():
    guard()
    clear()
    s.disconnect()
    assert '0 of a max' in cmd('list')
    for c in ('tick unfreeze', 'save-all flush', 'stop'):
        print(cmd(c))


if __name__ == '__main__':
    if (server / 'mods/meter642.jar').exists() != (args.mode == 'meter'):
        raise SystemExit('Wrong server fixture')
    if any(out.glob('native*.jsonl' if args.mode == 'stock' else 'index.jsonl')):
        raise SystemExit('Keep each run in a new output directory')
    s.join_server("127.0.0.1:25864", timeout=240)
    setup()
    if args.mode == 'stock':
        stock()
    else:
        for domain in ('item', 'fluid'):
            run(domain)
    shutdown()
