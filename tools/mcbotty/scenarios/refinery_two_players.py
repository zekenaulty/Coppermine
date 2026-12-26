"""#484: two survival players share the Workbench of an unpowered placed Advanced Refinery.

python tools/mcbotty/scenarios/refinery_two_players.py --alpha runs/qa-client-astra --bravo runs/qa-client-bravo \
    --server runs/qa-server-belts --evidence EVIDENCE_DIR [--rtt-ms 200] [--rounds 1] [take carry leave]

Use an isolated, flat QA server. Reserve (6,-60,3), wear empty starter belts and keep dirt out of both
inventories and the test area. Use GUI scale 2. A positive RTT rejoins both clients through a loopback
relay, adds the delay after login, then disconnects them when done. "take" races two withdrawals from
one cell. "carry" has the first player hold the drawer stack while the second withdraws the grid stack,
then closes and reopens both menus. "leave" interrupts that carry with a kick instead of closing normally.
A failed check stops the run before cleanup, preserving evidence. The bridge cannot inspect a cursor,
so compare count-only clear (includes carried items) to player Inventory (excludes them).
"""
import argparse
import json
import re
import sys
import time
from threading import Barrier
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from belt_gestures import DIRT, bag, raw  # noqa: E402
from belt_reach import press, slot_at, use  # noqa: E402
from belt_two_players import Run, tap  # noqa: E402
from click_latency import Relay  # noqa: E402
from project_find_memory import close  # noqa: E402

POS = "6 -60 3"
REFINERY = "coppermine:advanced_refinery"
CASES = ("take", "carry", "leave")
DRAWER, GRID = 23, 17


def stacks(text):
    """Count our plain, component-free marker stacks in player Inventory, grid or loose item data."""
    matches = re.findall(r'\{[^{}]*id: "minecraft:dirt"[^{}]*\}', text)
    return sum(int(re.search(r"count: (\d+)", entry)[1]) for entry in matches)


def require(ok, why):
    if not ok:
        raise RuntimeError(why)


class Refinery(Run):
    def setup_pair(self, rtt):
        self.rtt = rtt
        self.relay = None
        self.stand = {self.alpha.name: "6.5 -60 1.5 0 29.2", self.bravo.name: "6.5 -60 5.5 180 29.2"}
        require(len(self.stand) == 2 and None not in self.stand, "prepare distinct named QA clients")
        self.both(lambda s: close(s) if s.status().get("in_world") else None)
        if rtt:
            self.both(lambda s: s.disconnect() if s.status().get("in_world") else None)
            self.relay = Relay(("127.0.0.1", int(self.address.split(":")[1])))
            self.address = self.relay.address
        self.join()
        if self.relay:
            self.relay.one_way = rtt / 2000
        for s in self.players:
            self.cmd(f"gamemode survival {s.name}", f"tp {s.name} {self.stand[s.name]}")
        time.sleep(1)
        if "Test passed" in self.cmd(f"execute if block {POS} minecraft:air"):
            self.cmd(f"setblock {POS} {REFINERY}")
        require("Test passed" in self.cmd(f"execute if block {POS} {REFINERY}"), "reserve a bare refinery or air")

    def open(self, s):
        occupied = {v["slot"] for v in s.state()["player"]["inventory"] if not v["empty"]}
        hotkey = next(i + 1 for i in range(9) if i not in occupied)
        s.act("empty-hand", "key", f"key.hotbar.{hotkey}", "click")
        time.sleep(.4 + self.rtt / 1000)
        use(s)
        s.wait_for("workbench", lambda st: ((st.get("screen") or {}).get("class") or "").endswith("ProjectTableScreen"), 30)
        if not any(v["menu_index"] == 1 and v.get("active") for v in s.screen()["slots"]):
            require(press(s, "Workbench"), f"{s.name}: select Workbench")

    def stock(self):
        """The drawer's Type contains a one-item key. Count Quantity instead of counting that key."""
        block = self.cmd(f"data get block {POS}")
        require(f'id: "{REFINERY}"' in block, "missing refinery")
        groups = re.search(r"TableDrawerGroups: (\[.*?\])", block)
        drawer = 0
        if groups:
            require(groups[1].count(f'"{DIRT}"') == 1, "unexpected drawer stock")
            drawer = int(re.search(r"Quantity: (\d+)", groups[1])[1])
            block = block.replace(groups[0], "")
        grid = stacks(block)
        loose = stacks(self.cmd(f"execute positioned {POS} as @e[type=item,distance=..16] run data get entity @s Item"))
        result = {"drawer": drawer, "grid": grid, "loose": loose}
        for s in self.players:
            inventory = self.cmd(f"data get entity {s.name} Inventory")
            require("has the following entity data" in inventory, f"missing inventory for {s.name}")
            inside = stacks(inventory)
            total = self.cmd(f"clear {s.name} {DIRT} 0")
            match = re.search(r"Found (\d+)", total)
            require(match or "No items were found" in total, f"unknown count for {s.name}: {total}")
            result[s.name] = {"bag": inside, "cursor": (int(match[1]) if match else 0) - inside}
        return result

    @staticmethod
    def view(s):
        screen = s.screen()
        require(screen.get("class", "").endswith("ProjectTableScreen"), f"{s.name}: lost workbench")
        slots = {v["menu_index"]: v for v in screen["slots"]}
        for index in (1, 10):
            require(slots[index].get("active"), f"{s.name}: inactive slot {index}")
        return {"bag": bag(s), "cells": {str(i): v["item"]["count"] for i, v in slots.items()
                if 1 <= i <= 36 and v["item"].get("id") == DIRT and not v["item"]["empty"]}}

    def snapshot(self, row, phase, grid, drawer, destinations):
        """Each allowed destination lists (alpha bag, alpha cursor, bravo bag, bravo cursor)."""
        time.sleep(.65 + self.rtt / 1000)
        counts = self.stock()
        views = ui.together(*(lambda s=s: self.view(s) for s in self.players))
        row[phase] = {"server": counts, "clients": dict(zip(self.stand, views))}
        split = tuple(counts[s.name][k] for s in self.players for k in ("bag", "cursor"))
        total = sum(split) + sum(counts[k] for k in ("drawer", "grid", "loose"))
        cells = {idx: n for idx, n in (("1", grid), ("10", drawer)) if n}
        require(counts["drawer"] == drawer and counts["grid"] == grid and counts["loose"] == 0
                and split in destinations and total == row["seed"], f"{phase}: accounting {counts}")
        for s, view in zip(self.players, views):
            require(view == {"bag": counts[s.name]["bag"], "cells": cells}, f"{phase}: {s.name} stale {view}")
        return split

    def take(self, row):
        points = ui.together(*(lambda s=s: slot_at(s, 10) for s in self.players))
        barrier = Barrier(2, timeout=30)
        start = time.monotonic_ns()

        def act(s, point):
            request = {"action": "click", "button": 0, "x": point[0], "y": point[1]}
            tick = s.bridge.game_time()
            barrier.wait()
            begin = time.monotonic_ns()
            status, reply = s.bridge.call("POST", "/control/mouse", request)
            end = time.monotonic_ns()
            s.bridge.log({"cmd": "mouse", "step": "take", "game_time_before": tick,
                          "request": request, "status": status, "reply": reply})
            require(status == 200 and reply.get("handled") and reply.get("pressed") and reply.get("released"),
                    f"{s.name} missed the click")
            return [(v - start) / 1_000_000 for v in (begin, end)]

        try:
            self.both(lambda s: raw(s, "left.shift", "down"))
            windows = ui.together(*(lambda s=s, p=p: act(s, p) for s, p in zip(self.players, points)))
            # Wall-clock RPC windows, not a claim that both packets arrived on one server tick.
            row["click_ms"] = dict(zip(self.stand, windows))
            require(max(w[0] for w in windows) < min(w[1] for w in windows), "click calls did not overlap")
        finally:
            self.both(lambda s: raw(s, "left.shift", "up"))
        return self.snapshot(row, "acted", 0, 0, [(DRAWER, 0, 0, 0), (0, 0, DRAWER, 0)])

    def trial(self, case, row, frames):
        self.both(close)
        initial = row["initial"] = self.stock()
        require(initial == {"drawer": 0, "grid": 0, "loose": 0,
                            **{s.name: {"bag": 0, "cursor": 0} for s in self.players}}, "clear prior test stock first")
        table = self.cmd(f"data get block {POS}")
        require("SharedTable:" not in table,
                "refusing to replace existing refinery stock")
        grid = 0 if case == "take" else GRID
        row["seed"] = DRAWER + grid
        item = f'{{Slot:0b,id:"{DIRT}",count:{grid}}}' if grid else ""
        group = f'{{Slot:0,Type:{{id:"{DIRT}",count:1}},Quantity:{DRAWER}}}'
        self.cmd(f"data modify block {POS} CopperlineRefiner.SharedTable set value {{Items:[{item}],TableDrawerGroups:[{group}]}}")
        self.both(self.open)
        self.snapshot(row, "opened", grid, DRAWER, [(0, 0, 0, 0)])
        if case == "take":
            end = self.take(row)
        else:
            tap(self.alpha, *slot_at(self.alpha, 10))
            self.snapshot(row, "held", GRID, 0, [(0, DRAWER, 0, 0)])
            try:
                raw(self.bravo, "left.shift", "down")
                tap(self.bravo, *slot_at(self.bravo, 1))
            finally:
                raw(self.bravo, "left.shift", "up")
            self.snapshot(row, "acted", 0, 0, [(0, DRAWER, GRID, 0)])
            end = (DRAWER, 0, GRID, 0)
        if frames:
            self.both(lambda s: s.act("park", "mouse", "move", "--x", 226, "--y", 25))
            self.both(lambda s: s.frame(case + "-acted"))
        if case == "leave":
            # Keep Bravo's menu open while the server returns the carried items to Alpha.
            self.cmd(f"kick {self.alpha.name} QA reconnect")
            self.alpha.wait_for("kick", lambda st: not st.get("in_world"), 60)
            self.alpha.join_server(self.address, timeout=600)
            time.sleep(2)
            self.open(self.alpha)
            self.snapshot(row, "rejoined", 0, 0, [end])
        self.both(close)
        self.both(self.open)
        self.snapshot(row, "reopened", 0, 0, [end])
        if frames:
            self.both(lambda s: s.frame(case + "-reopened"))
        self.both(close)
        require(self.stock() == row["reopened"]["server"], "inventory changed on last close")
        for s in self.players:
            self.cmd(f"clear {s.name} {DIRT}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("alpha", "bravo", "server", "evidence"):
        parser.add_argument("--" + key, required=True)
    parser.add_argument("--rounds", type=int, default=1)
    parser.add_argument("--rtt-ms", type=int, default=0)
    parser.add_argument("cases", nargs="*", metavar="CASE", help=", ".join(CASES))
    args = parser.parse_args()
    if set(args.cases) - set(CASES) or args.rounds < 1 or args.rtt_ms < 0:
        parser.error("choose take, carry or leave, positive rounds and a nonnegative RTT")
    run = Refinery(args)
    rows = []
    run.setup_pair(args.rtt_ms)
    for case in args.cases or CASES:
        for n in range(args.rounds):
            row = {"case": case, "round": n + 1, "added_rtt_ms": args.rtt_ms, "pass": False}
            rows.append(row)
            try:
                run.trial(case, row, n == 0)
                row["pass"] = True
            except (Exception, SystemExit) as exc:
                row["error"] = str(exc)
                raise
            finally:
                (run.out / "report.json").write_text(json.dumps(rows, indent=2) + "\n", encoding="utf-8")
                print("RESULT", json.dumps(row), flush=True)
    if run.relay:
        run.both(lambda s: s.disconnect())


if __name__ == "__main__":
    main()
