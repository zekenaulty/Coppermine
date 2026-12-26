"""#250: which Project Table clicks wait for the server, and whether rapid clicks under delay lose or invent anything.

python scenarios/click_latency.py --client runs/qa-client-NAME --server runs/qa-server-NAME --digest DIGEST
                                  --evidence EVIDENCE_DIR [--delays 0,200]
Needs a flat-world QA server already running and a client prepared with --user, launched with
JAVA_TOOL_OPTIONS=-Dcopperline.traceInventory=true. The client joins through a loopback relay in this script that holds
every byte for half of each delay in each direction, so a delay is the round trip it adds.

At each delay a survival player stands at a placed Project Table with a Barrel Drawer and does each action ROUNDS times,
waiting for one to finish before the next. The client's own trace gives the time from input to the first frame that
shows a change. An action whose time grows by about the delay waits for the server; one that doesn't is predicted.
Then, while a hopper feeds the table sand, it clicks quickly without waiting: pickups, put-downs, shift-transfers, page
turns and result clicks. After three quiet seconds, two things must hold:
  conserved  the server's count of each item over the table, player, cursor, hopper and chest is what it started as,
             with four planks counted as one log
  agrees     every cell of drawer page 1 and the grid shows the client what the server holds there
report.json holds every reading. Frame times include software rendering, so compare delays, not absolute times.
"""
import argparse
import json
import re
import socket
import statistics
import sys
import threading
import time
from pathlib import Path
from queue import Queue

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client  # noqa: E402
import ui  # noqa: E402
from belt_store_all import player_slots, point  # noqa: E402
from project_find_memory import TABLE, T, close  # noqa: E402
from server_profile_jei import found  # noqa: E402
from two_players import Server  # noqa: E402

IN = "execute in minecraft:overworld run "
HOPPER, CHEST = "0 -59 3", "0 -58 3"
RESULT, GRID, PAGE_ONE, CELLS = 0, range(1, 10), 10, 27  # menu slots; the block's own slots are one lower
COBBLE, LOG, PLANK, SAND = "cobblestone", "oak_log", "oak_planks", "sand"
ROUNDS = 5
LINE = re.compile(r"INVENTORY INPUT \(#250\) (\w+) (\w+) menu=\d+ (.+?) slot=(-?\d+) state=\S+ (.+) after (\d+) ms")


class Relay:
    """A loopback TCP relay that delivers bytes, in order, a fixed time after they arrive."""

    def __init__(self, target):
        self.target, self.one_way = target, 0.0
        self.listener = socket.create_server(("127.0.0.1", 0))
        self.address = f"127.0.0.1:{self.listener.getsockname()[1]}"
        threading.Thread(target=self.accept, daemon=True).start()

    def accept(self):
        while True:
            client, _ = self.listener.accept()
            server = socket.create_connection(self.target)
            for a, b in ((client, server), (server, client)):
                a.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
                queue = Queue()
                threading.Thread(target=self.read, args=(a, queue), daemon=True).start()
                threading.Thread(target=self.write, args=(b, queue), daemon=True).start()

    def read(self, source, queue):
        data = b"x"
        while data:
            try:
                data = source.recv(65536)
            except OSError:
                data = b""
            queue.put((time.monotonic() + self.one_way, data))

    @staticmethod
    def write(sink, queue):
        while True:
            due, data = queue.get()
            time.sleep(max(0, due - time.monotonic()))
            try:
                if not data:
                    sink.shutdown(socket.SHUT_WR)
                    return
                sink.sendall(data)
            except OSError:
                return


class Table:
    def __init__(self, server, session, player):
        self.server, self.session, self.player = server, session, player
        self.log = Path(session.game_dir) / "logs" / "latest.log"

    def rcon(self, step, command):
        return self.server.run(step, IN + command)

    def count(self, pos, slots, item):
        match = re.search(r"count: (\d+)", self.rcon("count", f"execute if items block {pos} {slots} minecraft:{item}"))
        return int(match.group(1)) if match else 0

    def build(self):
        for command in ("difficulty peaceful", "gamerule doDaylightCycle false", "time set 6000", "weather clear",
                        "fill -3 -60 -3 6 -56 6 minecraft:air", "kill @e[type=item]", f"gamemode survival {self.player}",
                        f"clear {self.player}",
                        f'setblock {T} coppermine:project_table{{BarrelDrawerFittings:[{{id:"coppermine:barrel_drawer",count:1}}]}}',
                        f"item replace block {T} container.9 with minecraft:{COBBLE} 30",
                        f"item replace block {T} container.10 with minecraft:{LOG} 40",
                        f"item replace block {T} container.40 with minecraft:paper 1",
                        f"item replace entity {self.player} inventory.0 with minecraft:{COBBLE} 20"):
            self.rcon("build", command)

    def open(self):
        self.rcon("open", f"tp {self.player} 0.5 -60 1.5 0 29.2")
        time.sleep(1.5)
        self.session.act("open", "key", "key.use", "click")
        time.sleep(2)
        if not self.session.screen_class().endswith(TABLE):
            raise SystemExit(f"the table did not open: {self.session.screen_class()}")
        self.points = {}

    def at(self, index):
        if index not in self.points:
            self.points[index] = point(self.session, index)
        return self.points[index]

    def click(self, index, modifier=None):
        x, y = self.at(index)
        if modifier:
            self.session.act("click", "raw-key", f"key.keyboard.left.{modifier}", "down")
        self.session.act("click", "mouse", "click", "--x", x, "--y", y)
        if modifier:
            self.session.act("click", "raw-key", f"key.keyboard.left.{modifier}", "up")

    def wheel(self, notches):
        x, y = self.at(PAGE_ONE)
        self.session.act("page", "mouse", "scroll", "--x", x, "--y", y, "--scroll", notches)

    def holding(self, item):
        """The first player slot holding item, as the client shows it."""
        return min((i for i, (name, _) in player_slots(self.session).items() if name == item), default=None)

    def trace(self, mark):
        text = self.log.read_text(encoding="utf-8", errors="replace")[mark:]
        return [dict(zip(("side", "menu", "action", "slot", "outcome", "ms"), m.groups())) for m in LINE.finditer(text)]

    def mark(self):
        return len(self.log.read_text(encoding="utf-8", errors="replace"))


def timed(table):
    """Every action ROUNDS times, one at a time. Returns action -> trace entries of the measured click alone."""
    out = {}

    def measure(name, act):
        mark = table.mark()
        act()
        time.sleep(1.3)
        out.setdefault(name, []).extend(table.trace(mark)[-1:] or [{"outcome": "nothing traced", "ms": "-1"}])

    empty = 60  # a main-inventory slot nothing else uses
    for _ in range(ROUNDS):
        measure("pick up from the drawer", lambda: table.click(PAGE_ONE))
        measure("put down in the drawer", lambda: table.click(PAGE_ONE))
        slot = table.holding(COBBLE)
        measure("pick up from the player", lambda: table.click(slot))
        measure("put down in the player's slot", lambda: table.click(slot))
        measure("shift-click to the drawer", lambda: table.click(slot, "shift"))
        measure("shift-click to the player", lambda: table.click(PAGE_ONE, "shift"))
        table.click(table.holding(COBBLE), "shift")  # back to the drawer, then split it again for the next round
        time.sleep(1)
        table.rcon("reset", f"item replace block {T} container.9 with minecraft:{COBBLE} 30")
        table.rcon("reset", f"clear {table.player} minecraft:{COBBLE}")
        table.rcon("reset", f"item replace entity {table.player} inventory.0 with minecraft:{COBBLE} 20")
        time.sleep(1)
        measure("turn the drawer page", lambda: table.wheel(-1))
        table.wheel(1)
        time.sleep(1)
        table.rcon("reset", f"item replace block {T} container.0 with minecraft:air")
        table.rcon("reset", f"item replace block {T} container.10 with minecraft:{LOG} 40")
        time.sleep(1)
        measure("Alt-click a log into the grid", lambda: table.click(PAGE_ONE + 1, "alt"))
        measure("take the crafting result", lambda: table.click(RESULT))
        table.click(empty)
        time.sleep(1)
    return out


def totals(table):
    """What the server holds of each item everywhere, planks as quarter logs."""
    everywhere = {}
    table.rcon("count", "tick freeze")  # so the hopper moves nothing between two counts
    for item in (COBBLE, LOG, PLANK, SAND):
        everywhere[item] = sum(table.count(pos, "container.*", item) for pos in (T, HOPPER, CHEST)) \
            + found(table.server, table.player, f"minecraft:{item}")
    table.rcon("count", "tick unfreeze")
    return {COBBLE: everywhere[COBBLE], "wood": everywhere[LOG] * 4 + everywhere[PLANK], SAND: everywhere[SAND],
            "raw": everywhere}


def burst(table):
    """Quick clicks with no waiting, while sand arrives."""
    table.rcon("feed", f"setblock {CHEST} minecraft:chest")
    for slot in range(4):
        table.rcon("feed", f"item replace block {CHEST} container.{slot} with minecraft:{SAND} 64")
    table.rcon("feed", f"setblock {HOPPER} minecraft:hopper[facing=down]")
    time.sleep(3)
    before = totals(table)
    fed = table.count(CHEST, "container.*", SAND)
    mark, started = table.mark(), time.monotonic()
    clicks = 0
    for turn in range(6):
        for index, modifier in ((PAGE_ONE, None), (PAGE_ONE, None), (PAGE_ONE, "shift"), (37, "shift"),
                                (PAGE_ONE + 1, "alt"), (RESULT, None), (RESULT, None), (61 + turn, None),
                                (PAGE_ONE + 1, None), (PAGE_ONE + 1, None)):
            table.click(index, modifier)
            clicks += 1
        table.wheel(-1)
        table.wheel(1)
        clicks += 2
    seconds = time.monotonic() - started
    time.sleep(2)
    table.session.frame("burst-end", 1)
    # Stop the line, then let everything settle.
    table.rcon("feed", f"data merge block {HOPPER} {{TransferCooldown:32767}}")
    time.sleep(3)
    after, traced = totals(table), table.trace(mark)
    shown = {s["menu_index"]: (s["item"]["id"].split(":")[1], s["item"].get("count", 1))
             for s in table.session.screen()["slots"] if not s["item"]["empty"]}
    differs = {}
    for menu_index in [*GRID, *range(PAGE_ONE, PAGE_ONE + CELLS)]:
        cell = menu_index - 1
        name, count = shown.get(menu_index, (None, 0))
        if name:
            real = table.count(T, f"container.{cell}", name)
        else:
            empty = "Test failed" in table.rcon("cell", f"execute if items block {T} container.{cell} *")
            real = 0 if empty else -1
        if min(real, 64) != min(count, 64):
            differs[cell] = {"client": [name, count], "server": real}
    return {"clicks": clicks, "seconds": round(seconds, 1), "sand_fed_during": fed - table.count(CHEST, "container.*", SAND),
            "before": before, "after": after, "differs": differs,
            "traced": len(traced), "overlapping": sum(t["outcome"] == "overlapping input" for t in traced),
            "conserved": all(before[k] == after[k] for k in (COBBLE, "wood", SAND)), "agrees": not differs}


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    for name in ("--client", "--server", "--digest", "--evidence"):
        parser.add_argument(name, required=True)
    parser.add_argument("--delays", default="0,200")
    args = parser.parse_args()
    evidence = Path(args.evidence)
    evidence.mkdir(parents=True, exist_ok=True)
    player = coppermine_client.client_user(args.client)
    server = Server(args.server, evidence, args.digest, coppermine_client.SERVER_HEAP)
    session = ui.Session(args.client, evidence / "client", player)
    host, port = server.address.split(":")
    relay = Relay((host, int(port)))
    table = Table(server, session, player)
    report = {}
    session.join_server(relay.address)
    try:
        for delay in map(int, args.delays.split(",")):
            relay.one_way = 0
            close(session)
            table.build()
            time.sleep(1)
            relay.one_way = delay / 2000
            table.open()
            entry = report[f"{delay} ms"] = {"timed": timed(table)}
            entry["median_ms"] = {name: statistics.median(int(t["ms"]) for t in rows)
                                  for name, rows in entry["timed"].items()}
            print(delay, json.dumps(entry["median_ms"]))
            entry["burst"] = burst(table)
            print(delay, "BURST", json.dumps(entry["burst"]))
            relay.one_way = 0
            time.sleep(1)
            close(session)
        report["pass"] = all(e["burst"]["conserved"] and e["burst"]["agrees"] for e in report.values())
        print("RESULT", "PASS" if report["pass"] else "FAIL")
    finally:
        relay.one_way = 0
        (evidence / "report.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
        session.disconnect()


if __name__ == "__main__":
    main()
