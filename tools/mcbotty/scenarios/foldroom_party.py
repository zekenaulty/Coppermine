"""#396 · Revoke an offer while the party's claim and both hopper lines keep working.

Run on a fresh transfer396 server with GateKeeper and GateSmith in separate disposable
clients. After the server launcher exits, run verify with the same --evidence path.
"""
import argparse
import json
import re
from pathlib import Path

import foldroom_transfer as base
from industrial_line import require
import ui

SUCCESSOR = Path("runs/qa-client-successor396")
SMITH = "GateSmith"
# Probe phase, GateKeeper rank, GateSmith rank, ownership changes, membership changes.
STAGES = {
    "prime":       ("primed",   "OWNER",   "MEMBER",  0, 0),
    "handover":    ("handed",   "OFFICER", "OWNER",   1, 0),
    "back":        ("back",     "OWNER",   "OFFICER", 2, 0),
    "beforekick":  ("pending",  "OFFICER", "OWNER",   3, 0),
    "lost":        ("lost",     None,      "OWNER",   3, 1),
    "restored":    ("restored", "MEMBER",  "OWNER",   3, 2),
    "finishparty": ("done",     "MEMBER",  "OWNER",   3, 2),
}
WINDOWS = ("prime", "handover", "lost")


def check(v, action):
    phase, rank_a, rank_b, transfers, changes = STAGES[action]
    p = v["party"]
    member = rank_a is not None
    require(v["phase"] == phase and v["players"] == 2 and not v["op"] and not p["opB"]
            and v["chunk"] == p["chunkB"] == 56, f"unexpected actors at {phase}")
    require(p["sameClaim"] and v["claim"] == "party" and v["claims"] == v["flags"] == v["ticket"] == 1
            and not v["foreign"] and not v["plain"] and not v["offline"], f"claim drift at {phase}")
    require(p["transfers"] == transfers and p["teamEvents"] == changes and p["rankB"] == rank_b
            and p["memberA"] == v["matched"] == member and v["team"] == ("party" if member else "personal")
            and (p["rankA"] == rank_a if member else p["rankA"] in ("NONE", "INVITED")),
            f"unexpected party change at {phase}")
    # Record the actual land policy, even if a former member can still interact.
    require(p["editA"] == v["mayEdit"] and p["interactA"] == v["mayInteract"], "policy readings disagree")
    events = p["changes"]
    require([e["event"] for e in events] == ["leader"] * transfers + ["out", "in"][:changes],
            "unexpected callback history")
    previous = -1
    for e, stage in zip(events, ("handover", "back", "beforekick", "lost", "restored")):
        require(previous <= e["tick"] <= v["tick"] and e["sameClaim"] and e["ticket"] and e["ticking"],
                "claim service interrupted in callback")
        _, expected_a, expected_b, _, _ = STAGES[stage]
        require(e["memberA"] == (expected_a is not None) and e["rankA"] == (expected_a or "NONE")
                and e["rankB"] == expected_b, "rank drift in callback")
        previous = e["tick"]
    if action == "finishparty":
        require(p["deliveries"] == dict(handover=0, back=0, lost=0, restored=0, fresh=4, replay=0),
                "unexplained delivery")
    moved = 4 if phase == "done" else 0
    require(p["transferred"] == moved and v["stock"] == [16 - moved, moved], f"stock drift at {phase}")
    for x in ("24", "56"):
        rig = v[x]
        require(rig["present"] and rig["ticking"] and min(rig["top"], rig["hopper"], rig["out"]) >= 0
                and rig["top"] + rig["hopper"] + rig["out"] == 1024, f"lost control {x} at {phase}")


def movement(start, end):
    ticks = end["tick"] - start["tick"]
    require(ticks >= 80, "short control window")
    for x in ("24", "56"):
        delta = end[x]["out"] - start[x]["out"]
        require(ticks // 8 <= delta <= (ticks + 7) // 8, f"hopper cadence at {x} in {start['phase']}")


class PartyTrial(base.Trial):
    max_players = 2

    def __init__(self, evidence):
        require(SUCCESSOR.resolve() == SUCCESSOR.absolute() and (SUCCESSOR / ".mcbotty-disposable").is_file(),
                "need disposable successor396")
        super().__init__(evidence)
        self.b = ui.Session(SUCCESSOR, evidence / "successor", SMITH)

    def pair(self):
        self.r.wait_ready(timeout=900)
        require(not json.loads((base.SERVER / "ops.json").read_text())
                and not any((base.WORLD / "playerdata").glob("*.dat")), "fresh non-op world required")
        v = self.sample("fresh")
        require(v["phase"] == "idle" and v["players"] == v["claims"] == v["flags"] == 0, "occupied fixture")
        for cmd in ("difficulty peaceful", "gamerule doMobSpawning false", "time set 6000",
                    "gamerule doDaylightCycle false", "weather clear"):
            self.r.command(cmd)
        self.join()
        status = self.b.status()
        require(not status["in_world"] and status["input_isolation"]["enabled"], "need isolated second client")
        self.b.join_server(self.address)
        self.b.wait_for("clock", lambda v: v["in_world"] and self.b.bridge.game_time() is not None, timeout=180)
        self.b.act("arrival", "settle", 40)
        require(self.b.state()["player"]["gamemode"] == "survival" and self.sample("both")["players"] == 2
                and set(self.r.command("list").strip().split(": ")[-1].split(", ")) == {base.PLAYER, SMITH},
                "wrong second player")

    def smith(self, step, command):
        self.b.act(step, "command", command)
        self.b.frame(step, 18)
        return self.sample(step)

    def party_id(self, player):
        info = self.r.command(f"execute as {player} run ftbteams info")
        short = re.search(r"Short Team ID: (CopperGate#[0-9a-fA-F]{8})\b", info)
        require(short, "missing CopperGate short ID")
        return short.group(1)

    def move_smith(self, x, together=True):
        reply = self.r.command(f"tp {SMITH} {x*16 + 4.5} -60 389.5 -30 12")
        require("Teleported" in reply, "GateSmith move failed")
        self.b.act("move", "settle", 35)
        for name in ((base.PLAYER, SMITH) if together else (SMITH,)):
            selector = f"@a[name={name},x={x*16},y=-64,z=384,dx=15,dy=16,dz=15]"
            require("Test passed" in self.r.command("execute if entity " + selector), f"wrong landing for {name}")

    def stage(self, action):
        check(self.sample(action, action), action)
        self.s.frame(action, 3)
        self.b.frame(action, 3)
        if action not in WINDOWS:
            return
        # Exclude the commands and both frame captures from the timed interval.
        start = self.sample(action + "-start")
        check(start, action)

        def elapsed(v):
            check(v, action)
            return v["tick"] >= start["tick"] + 80

        movement(start, self.wait(action + "-end", elapsed))

    def run(self):
        self.pair()
        self.player_command("create", "ftbteams party create CopperGate")
        self.player_command("invite", f"ftbteams party invite {SMITH}")
        party = self.party_id(base.PLAYER)
        self.smith("join", f"ftbteams party join {party}")
        require(self.party_id(SMITH) == party, "successor did not join")

        # Claim after both join so the kick cannot return a pre-party claim to GateKeeper.
        self.rig(24)
        self.move_smith(24)
        v = self.player_command("claim", "ftbchunks claim 0")
        require(v["claim"] == "party" and v["claims"] == 1 and not v["flags"], "party claim failed")
        v = self.player_command("load", "ftbchunks load 0")
        require(v["flags"] == v["ticket"] == 1, "native ticket missing")
        self.rig(56)
        self.move_smith(56)
        self.place(902, -59, 'barrel{Items:[{Slot:0b,id:"minecraft:copper_ingot",count:16}]}')
        self.place(903, -59, "barrel")
        self.wait("station", lambda v: v["chunk"] == 56 and v["stock"] == [16, 0]
                  and v["ticket"] == 1 and v["24"]["ticking"] and v["56"]["ticking"])
        self.stage("prime")
        self.player_command("pass", f"ftbteams party transfer_ownership {SMITH}")
        self.stage("handover")
        self.smith("return", f"ftbteams party transfer_ownership {base.PLAYER}")
        self.stage("back")
        self.player_command("pass-again", f"ftbteams party transfer_ownership {SMITH}")
        self.stage("beforekick")
        self.smith("kick", f"ftbteams party kick {base.PLAYER}")
        self.stage("lost")
        self.smith("reinvite", f"ftbteams party invite {base.PLAYER}")
        self.player_command("rejoin", f"ftbteams party join {party}")
        self.stage("restored")
        self.stage("finishparty")

        self.move_smith(24, together=False)
        v = self.smith("unload", "ftbchunks unload 0")
        require(v["claims"] == 1 and not v["flags"] and not v["ticket"], "ticket remains")
        v = self.smith("unclaim", "ftbchunks unclaim 0")
        require(not v["claims"] and not v["flags"], "claim remains")
        self.b.disconnect()
        self.s.disconnect()
        v = self.wait("departed", lambda v: not v["players"])
        require(v["phase"] == "done" and v["claims"] == v["flags"] == v["ticket"] == 0, "incomplete release")
        self.r.stop()


def verify(evidence):
    rows = [json.loads(line) for line in (evidence / "events.jsonl").read_text().splitlines()]
    require([v["step"] for v in rows if v["step"] in STAGES] == list(STAGES), "incomplete action sequence")
    for v in rows:
        if v["step"] in STAGES:
            check(v, v["step"])
    for action in WINDOWS:
        window = [v for v in rows if v["step"] in (action + "-start", action + "-end")]
        require(len(window) >= 2 and window[0]["step"].endswith("-start")
                and all(v["step"].endswith("-end") for v in window[1:]), "missing control window")
        for v in window:
            check(v, action)
        movement(window[0], window[-1])
    base.verify(evidence, check=lambda edges: require(edges == [], "unexpected personal transfer"))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("run", "verify"))
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    if args.mode == "run":
        PartyTrial(args.evidence).run()
    else:
        verify(args.evidence)
