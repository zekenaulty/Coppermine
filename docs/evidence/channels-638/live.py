"""Headless #638 base-rate controls. Only the freshly prepared ar638 server with the #642 meter."""
import gzip
import json
import os
from pathlib import Path
import re
import time

import rcon

server = Path("runs/qa-server-ar638")
out = Path(os.environ["Q"])
props = rcon.properties(server)
if not __debug__ or server.is_symlink() or not (server / ".mcbotty-disposable").is_file():
    raise SystemExit("Requires a fresh McBotty server and Python assertions")
if tuple(props[k] for k in ("level-seed", "server-port", "rcon.port")) != ("642", "25865", "25875"):
    raise SystemExit("Unexpected server")
remote = rcon.Rcon.for_server(server)
pipe = "coppermine:copperline_conduit"
west, north = "7 -60 8", "8 -60 7"


def cmd(line):
    reply = remote.command(line).strip()
    if "<--[HERE]" in reply or "Unknown or incomplete" in reply:
        raise RuntimeError((line, reply))
    return reply


def stocks(source=-1, a=-1, b=-1):
    reply = cmd(f"meter642 {source} {a} {b} 1")
    assert reply.startswith("stock "), reply
    return list(map(int, reply.split()[1:]))


def tick():
    return int(cmd("time query gametime").split()[-1])


def step(n):
    # Sprint from frozen includes one transition tick on 1.21.1. Verify against the actual clock.
    target = tick() + n
    cmd(f"tick sprint {n-1}t")
    deadline = time.monotonic() + 75
    while time.monotonic() < deadline:
        time.sleep(.15)
        now = tick()
        if now >= target:
            assert now == target, (now, target)
            return now
    raise TimeoutError(target)


def port(domain, pos, arm, target, channels, extract=False):
    speed = 7 if domain == "item" else 6

    def config(channel):
        if extract:
            return f'Extract:1b,Control:"ALWAYS",Speed:{speed}b,ExtractChannel:{channel}b'
        return f"Insert:1b,InsertChannel:{channel}b"

    cmd(f"setblock {pos} air")
    reply = cmd(f"setblock {pos} {pipe}{{Ports:{{{domain}:{{{arm}:{{{config(channels[0])}}}}}}}}}")
    assert "Changed" in reply, reply
    for i, ch in enumerate(channels[1:], 1):
        rule = f'{{Domain:"{domain}",Arm:"{arm}",Target:"{target}",Rule:{i},{config(ch)}}}'
        assert "Modified" in cmd(f"data modify block {pos} BlockFaces append value {rule}")


def trial(domain, n, mode):
    assert "0 of a max" in cmd("list")
    cmd(f"setblock {north} air")
    cmd(f"fill 3 -60 7 7 -60 7 {pipe}")
    ids = [0] * n if mode == "copies" else list(range(n))
    two = mode == "contacts"
    port(domain, "5 -60 7", "north", "south", sorted(set(ids)))
    port(domain, "3 -60 7", "west", "east", sorted(set(ids)))
    port(domain, west, "east", "west", ids[:1] if two else ids, True)
    if two:
        port(domain, north, "south", "north", ids[1:], True)
    full = 100_000_000 if mode == "blocked" else 0
    checkpoints = [stocks(0 if mode == "idle" else 50_000_000, full, full)]
    times = [tick()]
    cursors = []
    for delta in (20, 40, 40, 40):
        times.append(step(delta))
        checkpoints.append(stocks())
        data = cmd(f"data get block {west} Ports.{domain}.east")
        if n > 1:
            data += cmd(f"data get block {north} Ports.{domain}.south" if two else f"data get block {west} BlockFaces")
        cursors.append([int(i) for i in re.findall(r"Cursor: (\d+)", data)])
        assert sum(checkpoints[-1]) == sum(checkpoints[0])
    result = dict(domain=domain, mode=mode, rules=n, ticks=times, stocks=checkpoints, cursors=cursors)
    with (out / "live.jsonl").open("a") as f:
        print(json.dumps(result), file=f)
    print(domain, mode, n, checkpoints[-1], flush=True)


def capture():
    assert not (out / "live.jsonl").exists()
    assert "0 of a max" in cmd("list")
    cmd("tick freeze")
    stocks()  # proves this server has the isolated meter before any world edits
    cmd("gamerule doMobSpawning false")
    cmd("gamerule doTileDrops false")
    cmd("forceload add 8 8")
    time.sleep(1)
    step(20)
    start = tick()
    for domain, block in (("item", "gold_block"), ("fluid", "diamond_block")):
        cmd("fill 2 -60 6 8 -60 8 air")
        for pos in ("8 -60 8", "5 -60 6", "2 -60 7"):
            assert "Changed" in cmd(f"setblock {pos} {block}")
        for n in (1, 2, 4, 8, 16):
            trial(domain, n, "distinct")
        for mode, n in (("copies", 16), ("contacts", 2), ("idle", 16), ("blocked", 16)):
            trial(domain, n, mode)
    end = tick()
    with (server / "meter642.tsv").open() as src, gzip.open(out / "live.tsv.gz", "wt") as dest:
        for line in src:
            if start < int(line.split()[0]) <= end:
                dest.write(line)
    print("ticks", start, end)
    cmd("fill 2 -60 6 8 -60 8 air")
    cmd("forceload remove 8 8")
    cmd("tick unfreeze")
    print(cmd("stop"))


if __name__ == "__main__":
    capture()
