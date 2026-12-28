"""Offline comparison for the two station experiments. No server, profiles or services."""
from collections import Counter, defaultdict
from pathlib import Path
import sys

CONTROLS = ("next", "same", "one", "two", "reverse")
PEERS = ("one1", "two1", "two2", "reverse1", "reverse2")


def need(ok, where):
    if not ok:
        raise ValueError(where)


def pair(value):
    a, b = value.split("/")
    return int(a), int(b)


def check(path, skew):
    starts, after = {}, {}
    calls, ticks = defaultdict(list), defaultdict(list)
    used, deadlines = Counter(), Counter()
    group = "skew" if skew else "aligned"
    last = 0
    for line in path.read_text().splitlines():
        kind, name, *values = line.split()
        if kind == "S641":
            role, local, world, server = map(int, values)
            need(name == group and role not in starts and world == server, line)
            starts[role] = (local, world)
            continue
        if kind == "Z641":
            local, world, server, stock, peers, running = values
            need(name not in after and world == server, line)
            after[name] = (int(local), int(world), stock, int(peers), running)
            continue
        local, world, server, op, serial, mask, deadline, reads, slots, quote, gate, result, done, running, stock = values
        local, world, server = int(local), int(world), int(server)
        need(kind == "Q641" and last <= world == server, line)
        last = world
        before, end = pair(reads)
        prior, nxt = pair(deadline)
        need(prior == deadlines[name] and before == used[server], line)
        need(gate in ("menu", "in", "reads", "bypass") and end == before + (gate in ("in", "reads")), line)
        need((gate == "reads") == (before >= 2 and end > before), line)
        if gate == "menu":
            need(prior > world and nxt == prior and result in ("BUSY", "-"), line)
        if end > before:
            need(prior <= world and nxt == world + 1, line)
        deadlines[name], used[server] = nxt, end
        need(sum(map(int, stock.split("/"))) == (1 if name in PEERS else 3), line)
        calls[name].append((local, world, op, int(serial), int(mask), gate, result, done, running,
                            stock, prior, nxt, before, end, slots, quote))
        ticks[world].append((name, op, gate, result, reads, slots, stock))

    need(starts.keys() == {1, 2, 3}, "missing fixture start")
    zero = starts[1][1]
    need([starts[i][1] - zero for i in (1, 2, 3)] == ([0, 1, 3] if skew else [0, 0, 0]), "bad offsets")
    sizes = {group + "1": 10, group + "2": 4, group + "3": 10}
    targets = [group + "3"]
    if not skew:
        targets.extend(["base7", *CONTROLS])
        sizes.update(base0=10, base7=10, base15=4)
        sizes.update({name: 1 for name in PEERS})
        sizes.update({name: 11 if name in ("same", "two") else 10 for name in CONTROLS})
    need({k: len(v) for k, v in calls.items()} == sizes, "unexpected actors or lengths")
    need(set(after) == (set() if skew else set(CONTROLS)), "broadcast controls")
    for role, (start_tick, start_world) in starts.items():
        for row in calls[group + str(role)]:
            need(row[0] - start_tick == row[1] - start_world, "test clock")

    for name in targets:
        rows = calls[name]
        first = rows[0][1]
        sequence = [(row[1] - first, *row[2:7]) for row in rows[:9]]
        need(sequence == [
            (0, "SURVEY", 1, 0, "in", "LIST"), (0, "INSTALL", 2, 7, "menu", "BUSY"),
            (0, "INSTALL", 3, 7, "menu", "-"), (1, "INSTALL", 4, 8, "bypass", "STALE"),
            (2, "INSTALL", 5, 7, "in", "QUOTE"), (2, "CONFIRM", 6, 0, "menu", "BUSY"),
            (3, "CONFIRM", 6, 0, "in", "STALE"), (4, "INSTALL", 7, 7, "in", "QUOTE"),
            (5, "CONFIRM", 8, 1, "bypass", "STALE")], name + " request sequence")
        bad, valid = rows[8:10]
        need(bad[10:12] == (bad[1], bad[1]+1) and bad[-1] == "3/3", "mask consumed quote")
        gate = "menu" if name == "same" else "reads" if name in ("two", "skew3") else "in"
        accept = gate == "in"
        need(valid[0] - bad[0] == valid[1] - bad[1] == int(name != "same"), name + " tick")
        need(valid[2:10] == ("CONFIRM", 8, 0, gate, "WORKING" if accept else "BUSY",
                              "0", str(accept).lower(), "3/0/0"), name + " admission")
        need(valid[-1] == "3/0" and valid[-2] == ("0/1" if accept else "0/0"), name + " slot or quote")
        need(all(row[9] == "3/0/0" for row in rows), name + " charge during accept")
        if name in CONTROLS:
            count = {"one": 1, "two": 2, "reverse": 2}.get(name, 0)
            need(after[name] == (*valid[:2], "2/1/0" if accept else "3/0/0", count, valid[8]), "broadcast")
            if not accept:
                replay = rows[10]
                need(replay[1] == valid[1]+1 and replay[2:9] == ("CONFIRM", 8, 0, "in", "STALE", "0", "false"),
                     "refusal replay")

    if skew:
        need(ticks[zero+16] == [
            ("skew1", "SURVEY", "in", "LIST", "0/1", "0/0", "2/1/0"),
            ("skew2", "SURVEY", "in", "LIST", "1/2", "0/0", "3/0/0"),
            ("skew3", "CONFIRM", "reads", "BUSY", "2/3", "0/0", "3/0/0")], "collision")
        print("Skew reproduced at", zero+16, "after both sibling surveys. Three stages retained.")
    else:
        need(calls["aligned3"][9][1] == zero+13, "aligned issue tick")
        for name in PEERS:
            event, = calls[name]
            need(event[1] == calls[name[:-1]][9][1] and event[2] == "SURVEY" and event[9] == "1/0/0"
                 and event[6] == ("BUSY" if name == "reverse2" else "LIST"), name)
        need([r[0] for r in ticks[calls["reverse"][9][1]]] == ["reverse", "reverse1", "reverse2"], "order")
        print("Original and aligned requests admitted. Five timing and viewer controls matched.")


if __name__ == "__main__":
    need(len(sys.argv) <= 2, "usage: verify.py [receipt-directory]")
    root = Path(sys.argv[1]) if len(sys.argv) == 2 else Path(__file__).resolve().parent
    check(root / "run2.txt", False)
    check(root / "run3.txt", True)
