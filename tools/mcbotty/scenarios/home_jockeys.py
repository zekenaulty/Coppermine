"""#388: does a peaceful home stay free of chicken jockeys through repeated trips to other dimensions?

python scenarios/home_jockeys.py --client runs/qa-client-NAME --server runs/qa-server-NAME --digest DIGEST
                                 --evidence EVIDENCE_DIR [--heap 3G] [--trips 6] [--only CASE]
Needs a fresh server from `prepare-server NAME --level-type minecraft:normal` already running from DIGEST, and one
launched client whose player is not an operator. It is always midnight on Hard. The home is 1,600 blocks from spawn, so
its chunks unload when the player leaves, unless a case force-loads them.
  saved    what the old leak left in saves: an unnamed baby zombie on a jockey chicken; beside it a named jockey, a
           zombie villager in a minecart and an ordinary hen. One trip unloads and reloads them
  trips    --trips round trips with the home unloaded while away, then as many with it force-loaded, taking the Wilds,
           the Nether and the End in turn. After each, every hostile, rider and jockey chicken at home is counted.
           The Wilds count shows that hostiles do spawn there under the same conditions
  portal   an unnamed jockey enters a Nether portal that leads home; what arrives, and what is left after a reload
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(HERE), str(HERE / "scenarios")]
import coppermine_client  # noqa: E402
import ui  # noqa: E402
from two_players import Server  # noqa: E402

HOME, X, Z = "minecraft:overworld", 1600, 1600
AWAY = ["coppermine:wilds", "minecraft:the_nether", "minecraft:the_end"]
HOSTILE = ["#minecraft:undead", "creeper", "spider", "enderman", "witch", "slime"]
CASES = {"stray": "unnamed baby zombie", "gus": "named baby zombie", "patient": "zombie villager in a cart"}


class Run:
    def __init__(self, a):
        self.evidence = Path(a.evidence)
        self.evidence.mkdir(parents=True, exist_ok=True)
        self.server = Server(a.server, self.evidence, a.digest, a.heap)
        self.user = coppermine_client.client_user(Path(a.client))
        self.client = ui.Session(Path(a.client), self.evidence / "client", self.user)
        self.trips, self.report = a.trips, {}

    def cmd(self, step, command, dim=HOME):
        return self.server.run(step, f"execute in {dim} run {command}")

    def count(self, step, selector, dim=HOME, at=(X, 100, Z)):
        x, y, z = at
        reply = self.server.run(step, f"execute in {dim} positioned {x} {y} {z} if entity @e[{selector},distance=..400]")
        found = re.search(r"count: (\d+)", reply)
        if not found and "failed" not in reply:
            raise SystemExit(f"{step}: unexpected reply {reply!r}")
        return int(found.group(1)) if found else 0

    def loaded(self, step):
        return self.server.passed(step, f"execute if loaded {X} 100 {Z}")

    def census(self, step):
        """Everything hostile at home apart from the tagged fixtures, plus jockey chickens and anything ridden."""
        return {"hostiles": sum(self.count(step, f"type={t},tag=!fixture") for t in HOSTILE),
                "jockey_chickens": self.count(step, "type=chicken,tag=!fixture,nbt={IsChickenJockey:1b}"),
                "fixtures": {tag: self.count(step, f"tag={tag}") for tag in [*CASES, "stray_hen", "gus_hen", "hen"]}}

    def travel(self, step, dim, where, wait):
        self.server.run(step, f"execute in {dim} run tp {self.user} {where}")
        time.sleep(wait)
        if self.server.dimension(self.user) != dim:
            raise SystemExit(f"{step}: the player is not in {dim}")

    def go_home(self, step):
        self.travel(step, HOME, f"{X}.5 {self.y} {Z}.5 0 20", 20)

    def away(self, step, dim):
        where = "8900.5 200 0.5" if dim.endswith("wilds") else "200.5 100 200.5" if dim.endswith("nether") else "0.5 100 0.5"
        self.travel(step, dim, where, 40)

    def setup(self):
        for rule in ("doDaylightCycle false", "doWeatherCycle false", "keepInventory true"):
            self.server.run("setup", "gamerule " + rule)
        for c in ("difficulty hard", "time set midnight", "weather clear"):
            self.server.run("setup", c)
        self.client.join_server(self.server.address)
        time.sleep(5)
        self.server.run("setup", f"gamemode spectator {self.user}")
        self.travel("setup", HOME, f"{X}.5 200 {Z}.5", 25)
        self.cmd("setup", f"spreadplayers {X} {Z} 0 1 false {self.user}")
        time.sleep(3)
        self.y = round(self.server.pos(self.user)[1])
        # A stone floor with room for the fixtures, so none of them drifts, suffocates or drowns.
        self.cmd("setup", f"fill {X - 6} {self.y - 1} {Z - 6} {X + 6} {self.y - 1} {Z + 6} stone")
        self.cmd("setup", f"fill {X - 6} {self.y} {Z - 6} {X + 6} {self.y + 4} {Z + 6} air")
        self.server.run("setup", f"gamemode creative {self.user}")
        self.report["home"] = [X, self.y, Z]

    def jockey(self, step, tag, pos, extra="", dim=HOME, ai=True):
        still = "" if ai else "NoAI:1b,"
        return self.cmd(step, f"summon chicken {pos} {{{still}IsChickenJockey:1b,Tags:[fixture,{tag}_hen],Passengers:[{{id:zombie,"
                              f"IsBaby:1b,{still}Tags:[fixture,{tag}]{extra}}}]}}", dim)

    def saved(self):
        y = self.y
        self.jockey("saved", "stray", f"{X + 3} {y} {Z + 3}", ai=False)
        self.jockey("saved", "gus", f"{X - 3} {y} {Z + 3}", ",CustomName:'\"Gus\"',PersistenceRequired:1b", ai=False)
        self.cmd("saved", f"summon minecart {X} {y} {Z + 5} {{Tags:[fixture],Passengers:[{{id:zombie_villager,NoAI:1b,Tags:[fixture,patient]}}]}}")
        self.cmd("saved", f"summon chicken {X} {y} {Z + 3} {{NoAI:1b,Tags:[fixture,hen]}}")
        time.sleep(3)
        before = self.census("saved")
        self.client.frame("saved-before", 5)
        self.away("saved", AWAY[0])
        unloaded = not self.loaded("saved")
        self.go_home("saved")
        self.client.frame("saved-after", 5)
        after = self.census("saved")
        self.report["saved"] = {"before": before, "unloaded_while_away": unloaded, "after": after,
            "stray_hen_is_a_jockey": self.count("saved", "tag=stray_hen,nbt={IsChickenJockey:1b}") > 0}

    def round_trips(self):
        self.report["trips"] = []
        for kept in (False, True):
            self.cmd("trips", f"forceload {'add' if kept else 'remove'} {X - 48} {Z - 48} {X + 48} {Z + 48}")
            for i in range(self.trips):
                dim = AWAY[i % len(AWAY)]
                self.away("trips", dim)
                row = {"force_loaded": kept, "to": dim, "home_loaded_while_away": self.loaded("trips")}
                if dim.endswith("wilds"):
                    row["wilds_hostiles"] = sum(self.count("trips", f"type={t}", dim, (8900, 100, 0)) for t in HOSTILE)
                self.go_home("trips")
                row.update(self.census("trips"))
                self.report["trips"].append(row)
                print(json.dumps(row), flush=True)
        self.cmd("trips", "forceload remove all")

    def portal(self):
        """Both ends are built by hand, so the Nether end links to the home end 8 blocks per block away."""
        y, nx, nz = self.y, X // 8, Z // 8
        for dim, x, py, z in ((HOME, X + 20, y, Z), ("minecraft:the_nether", nx + 2, 100, nz)):
            self.cmd("portal", f"forceload add {x} {z}", dim)
            time.sleep(5)
            self.cmd("portal", f"fill {x - 4} {py - 1} {z - 4} {x + 4} {py + 5} {z + 4} air", dim)
            self.cmd("portal", f"fill {x - 4} {py - 1} {z - 4} {x + 4} {py - 1} {z + 4} stone", dim)
            self.cmd("portal", f"fill {x - 1} {py - 1} {z} {x + 2} {py + 3} {z} obsidian", dim)
            self.cmd("portal", f"fill {x} {py} {z} {x + 1} {py + 2} {z} nether_portal[axis=x]", dim)
        self.jockey("portal", "stray2", f"{nx + 3} 100 {nz}.5", dim="minecraft:the_nether")
        # Hold them where they arrive and take the home portal down, or they can walk back through it.
        for _ in range(60):
            if self.count("portal", "tag=stray2_hen"):
                break
            time.sleep(0.5)
        for tag in ("stray2_hen", "stray2"):
            self.cmd("portal", f"execute as @e[tag={tag}] run data merge entity @s {{NoAI:1b}}")
        self.cmd("portal", f"fill {X + 20} {y} {Z} {X + 21} {y + 2} {Z} air")
        time.sleep(3)
        def seen(tag, dim, at):
            return self.count("portal", f"tag={tag}", dim, at)
        nether = ("minecraft:the_nether", (nx, 100, nz))
        out = {"in_nether": seen("stray2", *nether), "arrived_rider": seen("stray2", HOME, (X, 100, Z)),
               "arrived_hen": seen("stray2_hen", HOME, (X, 100, Z)),
               "arrived_riding": self.count("portal", "tag=stray2_hen,nbt={Passengers:[{}]}") > 0}
        self.client.frame("portal-arrived", 5)
        for dim in (HOME, "minecraft:the_nether"):
            self.cmd("portal", "forceload remove all", dim)
        self.away("portal", AWAY[2])
        out["unloaded_while_away"] = not self.loaded("portal")
        self.go_home("portal")
        out.update(rider_after_reload=seen("stray2", HOME, (X, 100, Z)), hen_after_reload=seen("stray2_hen", HOME, (X, 100, Z)),
                   hen_is_a_jockey=self.count("portal", "tag=stray2_hen,nbt={IsChickenJockey:1b}") > 0)
        self.report["portal"] = out


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    for name in ("client", "server", "digest", "evidence"):
        p.add_argument("--" + name, required=True)
    p.add_argument("--heap")
    p.add_argument("--trips", type=int, default=6)
    p.add_argument("--only", choices=["saved", "round_trips", "portal"], help="run one case after the setup")
    args = p.parse_args()
    run = Run(args)
    try:
        cases = [getattr(run, args.only)] if args.only else [run.saved, run.round_trips, run.portal]
        for phase in [run.setup, *cases]:
            phase()
            print(phase.__name__, json.dumps(run.report.get(phase.__name__, "")), flush=True)
    finally:
        (run.evidence / "report.json").write_text(json.dumps(run.report, indent=1) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
