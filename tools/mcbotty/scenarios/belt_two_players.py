"""#484: two players use one Project Table's drawer at the same moment, on a dedicated server.

python scenarios/belt_two_players.py --alpha runs/qa-client-alpha --bravo runs/qa-client-bravo --server runs/qa-server-NAME
                                     --evidence EVIDENCE_DIR [--rounds 4] [CASE ...]
Needs a flat-world server from `coppermine_client.py prepare-server` and two clients prepared with their own --user and
--port, all launched from one digest. It joins both players, makes them operators and fits a Barrel Drawer to a table.
Every round clears both players, puts known dirt in place from the server, opens the table for both and has them act
together. A round passes when the items ended where the case should put them (either player may win a race), the
server's own count of both players, the table and the ground equals what was put in,
and each client's screen shows the table's and its own bag's server count, before and after closing and reopening.
  sync       Alpha stores 64; Bravo, who touches nothing, sees them
  take       both Shift-click the only stack
  carry      both left-click the only stack, then close
  halves     both right-click the only stack, then close
  store      both store 64 of their own with Ctrl+Shift-click
  cross      Alpha stores 64 while Bravo Shift-clicks the 64 already there
  rapid      both Shift-click one cell of four stacks four times: eight clicks for four stacks
  leave      both left-click the only stack, then disconnect without closing, and join again
report.json holds every round; frames are per player, taken in each case's first round after the act.
"""
import argparse
import json
import re
import sys
import threading
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import coppermine_client  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402
from belt_gestures import DIRT, bag, drawer, raw  # noqa: E402
from belt_reach import shift_use, slot_at, use  # noqa: E402
from project_find_memory import close  # noqa: E402

T = "0 -60 3"
STAND = {"Alpha": "0.5 -60 1.5 0 29.2", "Bravo": "0.5 -60 5.5 180 29.2"}
CASES = ("sync", "take", "carry", "halves", "store", "cross", "rapid", "leave")

# Where each case should leave the dirt: Alpha, Bravo, table. Either player may win where the first two can swap.
ENDS = {"sync": [(0, 0, 64)], "take": [(64, 0, 0), (0, 64, 0)], "carry": [(64, 0, 0), (0, 64, 0)],
        "halves": [(32, 16, 16), (16, 32, 16)], "store": [(0, 0, 128)], "cross": [(0, 64, 64)],
        "rapid": [(n * 64, 256 - n * 64, 0) for n in range(5)], "leave": [(64, 0, 0), (0, 64, 0)]}


def ended(case, count):
    """Whether the server's count is one the case's clicks lead to, so a click that missed can't pass."""
    return count["ground"] == 0 and (count["Alpha"], count["Bravo"], count["table"]) in ENDS[case]


class Run:
    def __init__(self, args):
        self.out = Path(args.evidence)
        self.out.mkdir(parents=True, exist_ok=True)
        self.rcon = rcon.Rcon.for_server(Path(args.server))
        self.lock = threading.Lock()  # both players' threads share the one RCON connection
        self.address = f"127.0.0.1:{rcon.properties(Path(args.server)).get('server-port', '25565')}"
        self.players = [ui.Session(d, self.out / coppermine_client.client_user(Path(d)).lower(),
                                   coppermine_client.client_user(Path(d))) for d in (args.alpha, args.bravo)]
        self.alpha, self.bravo = self.players

    def cmd(self, *lines):
        with self.lock:
            return [self.rcon.command(line) for line in lines][-1]

    def both(self, act):
        ui.together(*(lambda s=s: act(s) for s in self.players))

    def join(self):
        self.both(lambda s: s.join_server(self.address))
        time.sleep(2)

    def setup(self):
        self.both(lambda s: close(s) if s.status().get("in_world") else None)  # joining waits for a clear screen
        self.join()
        self.cmd(*(f"op {s.name}" for s in self.players), "gamerule sendCommandFeedback false", "gamerule doMobSpawning false",
                 "gamerule doDaylightCycle false", "time set 6000", "weather clear", f"setblock {T} minecraft:air",
                 f"setblock {T} coppermine:project_table", "clear Alpha", "gamemode survival @a",
                 f"tp Alpha {STAND['Alpha']}", "item replace entity Alpha hotbar.0 with coppermine:barrel_drawer")
        close(self.alpha)
        self.alpha.act("fit", "key", "key.hotbar.1", "click")
        time.sleep(0.5)
        shift_use(self.alpha)
        time.sleep(0.5)
        if "barrel_drawer" not in self.cmd(f"data get block {T}"):
            raise SystemExit("the drawer did not fit")

    def held(self, name):
        found = re.search(r"Found (\d+)", self.cmd(f"clear {name} {DIRT} 0"))
        return int(found[1]) if found else 0

    def table(self):
        found = self.cmd(f"data get block {T} TableDrawerGroups")
        return sum(int(n) for n in re.findall(rf'"{DIRT}"\}}[^{{}}]*Quantity: (\d+)', found))

    def ground(self):
        found = self.cmd(f"execute as @e[type=item] run data get entity @s Item")
        return sum(int(n) for n in re.findall(rf'(?:count: (\d+)[^{{}}]*"{DIRT}")', found))

    def server(self):
        return {"Alpha": self.held("Alpha"), "Bravo": self.held("Bravo"), "table": self.table(), "ground": self.ground()}

    def open(self, session):
        close(session)
        self.cmd(f"tp {session.name} {STAND[session.name]}")
        session.act("open", "key", "key.hotbar.9", "click")
        time.sleep(0.5)
        use(session)
        time.sleep(0.6)
        if not session.screen_class().endswith("ProjectTableScreen"):
            raise SystemExit(f"{session.name}: opened {session.screen_class()}")

    def views(self):
        return {s.name: {"table": drawer(s), "bag": bag(s)} for s in self.players}

    def agree(self, server, views):
        return all(v["table"] == min(server["table"], 64) and  # the bridge reads at most one stack per cell
                   v["bag"] == server[name] for name, v in views.items())


def tap(session, x, y, button=0, *mods):
    for mod in mods:
        raw(session, mod, "down")
    session.act("click", "mouse", "click", "--x", x, "--y", y, *(["--button", button] if button else []))
    for mod in reversed(mods):
        raw(session, mod, "up")


def held_tap(run, points, mods=(), button=0):
    """Hold the modifiers for both players first, so the clicks themselves go out together."""
    for mod in mods:
        run.both(lambda s: raw(s, mod, "down"))
    run.both(lambda s: [s.act("click", "mouse", "click", "--x", x, "--y", y, *(["--button", button] if button else []))
                        for x, y in points[s.name]])
    for mod in reversed(mods):
        run.both(lambda s: raw(s, mod, "up"))


def round_of(run, case, frames):
    both = [s.name for s in run.players]
    run.both(close)
    stocked = {"sync": 0, "store": 0, "rapid": 4}.get(case, 1)
    given = {"sync": ["Alpha"], "store": both, "cross": ["Alpha"]}.get(case, [])
    stock = f'{{Type:{{count:1,id:"{DIRT}"}},Slot:0,Quantity:{64 * stocked}}}' if stocked else ""
    run.cmd("kill @e[type=item]", *(f"clear {name}" for name in both), f"data modify block {T} TableDrawerGroups set value [{stock}]",
            *(f"item replace entity {name} inventory.0 with {DIRT} 64" for name in given))
    start = 64 * (stocked + len(given))
    before = run.server()
    if sum(before.values()) != start:
        raise SystemExit(f"{case}: bad start {before}, wanted {start}")
    run.both(run.open)
    opened = run.views()
    cell = {s.name: [slot_at(s, 10)] for s in run.players}
    own = {s.name: [slot_at(s, 37)] for s in run.players}
    store, take = ("left.control", "left.shift"), ("left.shift",)
    if case == "sync":
        tap(run.alpha, *own["Alpha"][0], 0, *store)
    elif case == "take":
        held_tap(run, cell, take)
    elif case in ("carry", "leave"):
        held_tap(run, cell)
    elif case == "halves":
        held_tap(run, cell, button=1)
    elif case == "store":
        held_tap(run, own, store)
    elif case == "cross":
        ui.together(lambda: tap(run.alpha, *own["Alpha"][0], 0, *store), lambda: tap(run.bravo, *cell["Bravo"][0], 0, *take))
    elif case == "rapid":
        held_tap(run, {name: at * 4 for name, at in cell.items()}, take)
    time.sleep(1)
    if frames:
        for s in run.players:
            # A carried stack is drawn at the mouse, where it would hide the cell's own count.
            x, y = slot_at(s, 24)
            s.act("aside", "mouse", "move", "--x", x, "--y", y)
            time.sleep(0.3)
            s.frame(f"{case}", 0)
    row = {"case": case, "start": start, "opened": opened, "after": run.server()}
    row["shown"] = run.views()
    ok = ended(case, row["after"]) and sum(row["after"].values()) == start
    if case in ("carry", "halves", "leave"):  # the server counts the carried stack; the client's bag does not
        ok &= all(v["table"] == row["after"]["table"] and v["bag"] == 0 for v in row["shown"].values())
    else:
        ok &= run.agree(row["after"], row["shown"])
    if case == "leave":
        for s in run.players:
            close_and_leave(s)
        run.join()
    else:
        run.both(close)
    time.sleep(0.5)
    run.both(run.open)
    row["closed"], row["reopened"] = run.server(), run.views()
    ok &= ended(case, row["closed"]) and sum(row["closed"].values()) == start and run.agree(row["closed"], row["reopened"])
    row["pass"] = ok
    return row


def close_and_leave(session):
    """Drop the connection with the table still open and the stack carried, as a kick or a lost line does."""
    session.act("leave", "command", "kick @s")
    session.wait_for("leave", lambda s: not s.get("in_world"), timeout=60)


def main():
    parser = argparse.ArgumentParser()
    for name in ("alpha", "bravo", "server", "evidence"):
        parser.add_argument(f"--{name}", required=True)
    parser.add_argument("--rounds", type=int, default=4)
    parser.add_argument("cases", nargs="*", metavar="CASE", help=", ".join(CASES))
    args = parser.parse_args()
    if unknown := set(args.cases) - set(CASES):
        parser.error(f"unknown case: {', '.join(sorted(unknown))}")
    run = Run(args)
    run.setup()
    rows = []
    for case in args.cases or CASES:
        for n in range(args.rounds):
            rows.append({"round": n + 1, **round_of(run, case, n == 0)})
            print(json.dumps(rows[-1]), flush=True)
            (run.out / "report.json").write_text(json.dumps(rows, indent=1) + "\n", encoding="utf-8")
    run.both(close)
    passed = sum(row["pass"] for row in rows)
    print("RESULT", "PASS" if passed == len(rows) else "FAIL", f"{passed}/{len(rows)}")


if __name__ == "__main__":
    main()
