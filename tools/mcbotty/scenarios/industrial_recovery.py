"""Factory shutdown and two-reopen ledger for #484. Only for fresh McBotty flat QA servers.

See docs/evidence/factory-limits-484. Never repeat a partial charge. The hard case
leaves the server frozen for the operator to interrupt only that disposable process.
"""
import argparse
from collections import Counter
import json
from pathlib import Path
import sys
import socket
from threading import Lock
import time

sys.path.insert(0, str(Path(__file__).resolve().parent))
from industrial_endurance import Factory, line, require, RAW
import world_files

TOTAL = 2304
FILL = "minecraft:cobblestone"


class Recovery(Factory):
    def __init__(self, args):
        super().__init__(args)
        self.full = args.case == "full"
        self.world = args.server / "world"
        self.fill_lock = Lock()

    def join_pair(self):
        # The bridge can report in_world before the first player state is available.
        for s in self.players:
            s.join_server(self.address, timeout=860)
            deadline = time.monotonic() + 120
            while not (owner := s.state().get("player")):
                require(time.monotonic() < deadline, f"{s.name}: no player after join")
                time.sleep(1)
            require(owner["name"] == s.name, f"{s.name}: wrong launch profile")
        self.online(self.names)

    def open(self, s):
        super().open(s)
        if self.full:
            # Open with an empty hand, then fill every ordinary slot before the click.
            # Factory opens the two clients concurrently. They share one RCON socket.
            with self.fill_lock:
                require("Gave" in self.cmd(f"give {s.name} {FILL} 2304"), "cannot fill bag")
                self.check_bag(s.name)

    def check_bag(self, name):
        inv = self.cmd(f"data get entity {name} Inventory")
        require(all(f"Slot: {i}b" in inv for i in range(36)) and inv.count("count: 64") == inv.count(FILL) == 36,
                f"{name}: expected 36 full filler stacks")

    def flush(self, phase):
        row = self.ledger(phase, TOTAL, self.names)
        reply = self.cmd("save-all flush")
        require("Saved the game" in reply and self.tick() == row["tick"], f"save failed: {reply}")
        self.note(phase + "_saved", dict(tick=self.tick(), result=reply))
        return row

    def start(self):
        self.build()
        self.note("case", dict(full=self.full, expected=TOTAL))
        self.load_pair()

    def load_pair(self):
        self.arrival(fresh=True)
        self.charge(0, None)
        with self.frozen():
            self.flush("before_click")
        self.withdraw()

    def withdraw(self):
        self.race(TOTAL, None)
        for s in self.players:
            require(s.screen_class().endswith("ProjectTableScreen"), "lost workbench")
            if self.full:
                self.check_bag(s.name)
        with self.frozen():
            row = self.flush("carried")
            require(all(v["cursor"] == {RAW: 64} for v in row["players"].values()), "lost carry")
            require(all(m["heat"] or m["wash"] for m in row["machines"]), "no paid work")
        if self.full:
            require(self.rcon.stop(), "stop failed")
            return
        self.wait(120)
        require("frozen" in self.cmd("tick freeze"), "could not hold final tick")
        last = self.ledger("unflushed", TOTAL, self.names)
        require(last["delivered"] > row["delivered"] and all(
            p["cursor"] == {RAW: 64} for p in last["players"].values()), "no pending work")
        print("Held for external termination of this disposable QA server only", flush=True)

    def reopen(self, number):
        self.join_pair()
        self.wait(80)
        with self.frozen():
            before = {n: self.player(n) for n in self.names}
            loose = line.stocks(self.cmd("execute as @e[type=item] run data get entity @s Item"))
            self.note(f"join_{number}", dict(tick=self.tick(), players=before, loose=loose))
            if self.full and number == 1:
                for name in self.names:
                    self.check_bag(name)
                # Items that land on the refinery top go back into production.
                require(not (set(loose) - {RAW}) and loose[RAW] in (0, 64, 128), "unexpected drops")
                for name in self.names:
                    require("64" in self.cmd(f"clear {name} {FILL} 64"), "cannot make pickup room")
        if self.full and number == 1:
            # Real item pickup, without giving either player any replacement piles.
            self.wait(80)
            for name in self.names:
                if self.player(name)["bag"].get(RAW) != 64:
                    if "Test passed" not in self.cmd("execute if entity @e[type=item]"):
                        break
                    self.cmd(f"execute as {name} at @s run tp @s @e[type=item,sort=nearest,limit=1,distance=..12]")
                    self.wait(60)
        self.settle(number, loose)

    def settle(self, number, loose):
        self.online(self.names)
        with self.frozen():
            tick = self.tick()
            row = line.scan(self.cmd)
            players = {name: self.player(name) for name in self.names}
            accounted = row["units"] + sum(line.units(part) for p in players.values() for part in p.values())
            require(self.tick() == tick, "simulation advanced during count")
            self.note(f"return_{number}", dict(tick=tick, players=players, expected=TOTAL,
                                               accounted=accounted, **row))
        # Preserve even a failing control for the second restart. Never refill a deficit.
        require(self.rcon.stop(), "stop failed")
        picked = sum(p["bag"][RAW] for p in players.values())
        # A running intake can also catch a stack between counting drops and pickup.
        expected = 128
        if self.full and number == 1:
            require(picked <= loose[RAW] and all(p["bag"] in ({}, {RAW: 64}) for p in players.values()),
                    "unexpected pickup")
            expected = picked
        if self.full and number == 2:
            rows = [json.loads(v) for v in self.log.read_text().splitlines()]
            prior = next(r for r in rows if r["phase"] == "return_1")
            require(players == prior["players"], "player balance changed on second reopen")
            expected = sum(p["bag"].get(RAW, 0) for p in prior["players"].values())
        require(accounted == TOTAL and picked == expected
                and all(not p["cursor"] for p in players.values()), f"unexpected balance: {accounted}, {players}")


def saved_stock(tag):
    """Count plain stacks and physical drawer quantities. Never charge a type sample."""
    if isinstance(tag, list):
        return sum((saved_stock(item) for item in tag), Counter())
    if not isinstance(tag, dict):
        return Counter()
    if "Quantity" in tag or isinstance(tag.get("Type"), dict) and tag["Type"].get("id") in line.TYPES:
        require(type(tag.get("Quantity")) is int and tag["Quantity"] > 0
                and isinstance(tag.get("Type"), dict) and "id" in tag["Type"],
                "bad drawer quantity or sample")
        item = tag["Type"]["id"]
        return Counter({item: tag["Quantity"]}) if item in line.TYPES else Counter()
    if tag.get("id") in line.TYPES:
        require(isinstance(tag.get("count"), int) and tag["count"] > 0, "unrecognized saved stock")
        return Counter({tag["id"]: tag["count"]})
    return sum((saved_stock(v) for v in tag.values() if isinstance(v, (dict, list))), Counter())


def disk(world):
    """Read only the current checkpoint. Ignore .dat_old, filters and item type samples."""
    blocks = world_files.chunk(world / "region", 6, 6)["block_entities"]
    by_pos = {(b["x"], b["y"], b["z"]): b for b in blocks}
    # Conduit filters are configuration, not stock. This line uses instantaneous ports.
    stock = {pos: saved_stock(by_pos[tuple(map(int, pos.split()))]) for pos in
             [*(f"{x} 100 {z}" for x in (98, 100, 102) for z in line.LANES), line.TABLE, *line.SINKS]}
    jobs = []
    for z in line.LANES:
        module = by_pos[100, 100, z]["CopperlineRefiner"]
        jobs.append(dict(wash=module.get("WashWork", 0), heat=module.get("HeatWork", 0),
                         bay="KilnBay" in module))
    entities = [entity["Item"] for x in (5, 6, 7) for z in (5, 6, 7)
                for entity in (world_files.chunk(world / "entities", x, z) or {}).get("Entities", [])
                if entity["id"] == "minecraft:item"]
    players = []
    for path in sorted((world / "playerdata").glob("*.dat")):
        data = world_files.read(path)
        bag = data.pop("Inventory")
        filler = sum(s["count"] for s in bag if s["id"] == FILL)
        players.append(dict(bag=saved_stock(bag), other=saved_stock(data), filler=filler))
    require(len(players) == 2, "expected two saved players")
    items = saved_stock(entities)
    total = sum(stock.values(), Counter()) + items + sum((p["bag"] + p["other"] for p in players), Counter())
    return dict(tick=world_files.read(world / "level.dat")["Data"]["Time"], blocks=stock, jobs=jobs,
                players=players, drops=items, total=total, units=line.units(total))


def check_disk(row, stage, full, checkpoint):
    """Require the checkpoint, not the unflushed tail, after an abrupt exit."""
    if stage == "carried" and not full:
        require(row["tick"] == checkpoint["tick"], "different durable tick")
        saved = row["blocks"]
        for i, z in enumerate(line.LANES):
            require(all(row["jobs"][i][key] == checkpoint["machines"][i][key] for key in ("wash", "heat", "bay")),
                    "saved job progress differs from flush")
            require(saved[f"98 100 {z}"] == checkpoint["feeds"][i]
                    and saved[f"100 100 {z}"] == checkpoint["machines"][i]["stock"]
                    and saved[f"102 100 {z}"] == checkpoint["buffers"][i]
                    and saved[line.SINKS[i]] == checkpoint["sinks"][i], "saved lane differs from flush")
        require(saved[line.TABLE] == checkpoint["shared"], "changed shared table")
    require(row["units"] == TOTAL, f"saved balance {row['units']} instead of {TOTAL}")
    overflow = full and stage == "carried"
    require(row["drops"] == ({RAW: 128} if overflow else {}), "wrong overflow")
    for player in row["players"]:
        require(player["filler"] == (2304 if overflow else 2240 if full else 0), "unexpected filler")
        held = Counter(player["bag"]) + Counter(player["other"])
        if full and not overflow:
            require(not player["other"] and held in ({}, {RAW: 64}), "unexpected recovered inventory")
        elif stage != "carried":
            require(not player["other"] and player["bag"] == {RAW: 64}, "cursor did not return to bag")
        else:
            require(held == ({} if overflow else {RAW: 64}), "wrong saved player stock")
    if full and not overflow:
        bags = sorted(p["bag"].get(RAW, 0) for p in row["players"])
        require(bags == sorted(p["bag"].get(RAW, 0) for p in checkpoint["players"].values()),
                "saved pickup count differs from the live count")


def check_reopen(last, phase, follow_failure):
    require(last["phase"] == ("disk_carried" if phase == "first" else "disk_return_1"),
            "read the stopped checkpoint first")
    require("error" not in last or follow_failure, "failed disk check, preserve it before following a control")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("alpha", "bravo", "server", "evidence"):
        parser.add_argument("--" + name, required=True, type=Path)
    parser.add_argument("case", choices=("full", "hard"))
    parser.add_argument("phase", choices=("start", "disk", "first", "second"))
    parser.add_argument("--follow-failure", action="store_true",
                        help="reopen a preserved failed checkpoint for diagnosis only")
    args = parser.parse_args()
    f = Recovery(args)
    if args.phase != "start":
        rows = [json.loads(s) for s in f.log.read_text(encoding="utf-8").splitlines()]
        require([r["full"] for r in rows if r["phase"] == "case"] == [f.full], "case mismatch")
        previous = rows[-1]["phase"]
        if args.phase == "disk":
            with socket.socket() as check:
                check.settimeout(3)
                require(check.connect_ex(f.rcon.address) != 0, "wait for the QA server to stop")
            stage = {"carried_saved" if f.full else "unflushed": "carried",
                     "return_1": "return_1", "return_2": "return_2"}.get(previous)
            require(stage, "unexpected checkpoint")
            row = disk(f.world)
            try:
                check_disk(row, stage, f.full, next(r for r in rows if r["phase"] == stage))
            except RuntimeError as error:
                f.note("disk_" + stage, dict(row, error=str(error)))
                raise
            f.note("disk_" + stage, row)
            return
        check_reopen(rows[-1], args.phase, args.follow_failure)
    f.rcon.wait_ready()
    if args.phase == "start":
        f.start()
    else:
        f.reopen(1 if args.phase == "first" else 2)


if __name__ == "__main__":
    main()
