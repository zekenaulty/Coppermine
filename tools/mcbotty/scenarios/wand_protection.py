"""#222: the Builder's Wand against real protection on a dedicated server: another team's FTB claim and spawn protection.

python scenarios/wand_protection.py --client runs/qa-client-NAME --server runs/qa-server-NAME --digest DIGEST
                                    --evidence EVIDENCE_DIR
Needs a flat-world QA server already running and a client prepared with --user, at the title screen. prepare-server turns
spawn protection off, so set spawn-protection=16 in its server.properties before starting it. The player is a
survival player, not an operator. In each case the wand is in Line mode with Stone Bricks, aimed at the top of the floor
and facing east, so an open Line is five blocks:
  open          nothing protected: 5
  claim-edge    a Line that starts three blocks short of a chunk claimed by a server team: 3, and none inside
  claim-inside  a click inside that claim: 0
  own-claim     inside a chunk the player claimed: 5
  spawn-edge    a Line that starts three blocks short of spawn protection: 3 (an operator exists, as vanilla requires)
  spawn-inside  a click inside spawn protection: 0
  released      the claim-inside click again after the server team unclaims the chunk: 5
Each case records which of the five spots were built, the bricks spent and the wand's wear, read through RCON. A refused
spot must cost nothing. Building's reserve can hand bricks back mid-click, so each case also reads the player's XP and
reserve ledger: a payout gives exactly 1 XP and takes 100 per brick from the ledger. The bricks spent must equal the bricks
built less the bricks the ledger paid back, and with no payout they must be equal.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402
from recovery_save import save_records  # noqa: E402
from two_players import Server  # noqa: E402
from wand_modes import MAX_RESERVE, RESERVE_PERCENT, look  # noqa: E402

IN = "execute in minecraft:overworld "
BRICKS, TEAM = "minecraft:stone_bricks", "wandqa"
CLAIM_X, OWN_X, SPAWN_X, Z = 32, 80, 200, 8  # the first x of each claimed chunk; the world spawn's x
EDGE = SPAWN_X - 16  # vanilla's default spawn-protection radius, inclusive
STOCK = 40
CASES = [("open", 5, 5), ("claim-edge", CLAIM_X - 3, 3), ("claim-inside", CLAIM_X + 5, 0), ("own-claim", OWN_X + 5, 5),
         ("spawn-edge", EDGE - 3, 3), ("spawn-inside", EDGE + 5, 0)]


def readings(run, player):
    """The player's XP points and Building's reserve for the bricks, in hundredths of a brick, across profiles."""
    xp = re.search(r"has (\d+) experience points", run(f"xp query {player} points"))
    ledger = run(f"data get entity {player} NeoForgeData.PlayerPersisted.CoppermineCopperline.Building.Reserves")
    if not xp:
        raise SystemExit("could not read the player's XP")
    return int(xp.group(1)), sum(int(n) for n in re.findall(rf'"[^"]*{BRICKS}[^"]*": (\d+)', ledger))


def paid_for(built, spent, payouts, ledger_back):
    """Whether the bricks spent are the bricks built, less only what a recorded reserve payout handed back."""
    back = built - spent
    return back == ledger_back and (back == 0 if payouts == 0 else back > 0)


def case(session, server, player, name, x, expected):
    run = lambda command: server.run(name, command)  # noqa: E731
    run(IN + f"run fill {x - 3} -60 {Z - 2} {x + 6} -57 {Z + 2} minecraft:air")
    run(f"clear {player}")
    run(f'item replace entity {player} hotbar.0 with coppermine:builders_wand[coppermine:wand_block={{id:"{BRICKS}"}},'
        'coppermine:wand_mode="line"]')
    run(f"give {player} {BRICKS} {STOCK}")
    stand = (x - 1.5, -60, Z + 0.5)
    yaw, pitch = look(stand, (x + 0.5, -60, Z + 0.5))
    run(IN + f"run tp {player} {stand[0]} {stand[1]} {stand[2]} {yaw:.3f} {pitch:.3f}")
    hair = {}
    for _ in range(6):
        time.sleep(0.8)
        hair = session.state().get("crosshair", {})
        if [hair.get(k) for k in ("x", "y", "z", "face")] == [x, -61, Z, "up"]:
            break
    session.frame(f"{name}-before", 5)
    before = readings(run, player)
    session.act(name, "key", "key.use", "click")
    time.sleep(1)
    session.frame(f"{name}-after", 5)
    built = [server.passed(name, IN + f"if block {x + i} -60 {Z} {BRICKS}") for i in range(6)]
    left = re.search(r"Found (\d+)", run(f"clear {player} {BRICKS} 0"))
    wear = re.search(r"(\d+)$", run(f'data get entity {player} SelectedItem.components."minecraft:damage"'))
    spent = STOCK - (int(left.group(1)) if left else 0)
    after = readings(run, player)
    owed = before[1] + sum(built) * RESERVE_PERCENT
    if owed > MAX_RESERVE:
        raise SystemExit("the reserve ledger is near its cap, so a refund can't be told apart; use a fresh player")
    payouts, ledger_back = after[0] - before[0], (owed - after[1]) / 100
    result = {"aimed": [hair.get(k) for k in ("x", "y", "z", "face")] == [x, -61, Z, "up"], "built": built, "spent": spent,
              "reserve_payouts": payouts, "reserve_back": ledger_back,
              "wear": int(wear.group(1)) if wear else 0, "expected": expected}
    result["pass"] = (result["aimed"] and built == [i < expected for i in range(6)] and result["wear"] == (expected > 0)
                      and paid_for(sum(built), spent, payouts, ledger_back))
    return result


def team_id(server_dir):
    """FTB finds a server team by its name and the first eight characters of its ID, which names its saved file."""
    folder = Path(server_dir) / "world/ftbteams/server"
    deadline = time.monotonic() + 10
    while True:
        matches = [p for p in folder.glob("*.snbt")
                   if f'"ftbteams:display_name": "{TEAM}"' in p.read_text(encoding="utf-8")]
        if len(matches) == 1:
            return f"{TEAM}#{matches[0].stem[:8]}"
        if matches or time.monotonic() >= deadline:
            raise SystemExit(f"expected one saved server team called {TEAM}, found {len(matches)}")
        time.sleep(.25)


def main():
    parser = argparse.ArgumentParser()
    for name in ("client", "server", "digest", "evidence"):
        parser.add_argument(f"--{name}", required=True)
    args = parser.parse_args()
    evidence = Path(args.evidence)
    evidence.mkdir(parents=True, exist_ok=True)
    player = coppermine_client.client_user(args.client)
    server = Server(args.server, evidence, args.digest, None)
    session = ui.Session(args.client, evidence / "client", player)
    session.join_server(server.address)
    time.sleep(5)
    for command in (f"deop {player}", "op QA_Operator", f"gamemode survival {player}", "difficulty peaceful", "time set 6000",
                    "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "weather clear",
                    f"curios replace belt 0 {player} with minecraft:air", IN + f"run setworldspawn {SPAWN_X} -60 {Z}",
                    IN + f"run tp {player} {OWN_X + 5} -60 {Z}"):
        server.run("setup", command)
    created = server.run("setup", f"ftbteams server create {TEAM}")
    if f"Created new server team '{TEAM}'!" not in created:
        raise SystemExit(f"cannot create a fresh team: {created}")
    save_records(lambda command: server.run("setup", command))
    team = team_id(args.server)
    if rcon.properties(args.server).get("spawn-protection") != "16":
        raise SystemExit("set spawn-protection=16 in the server's server.properties and restart it")
    report = {"player_claims": server.run("setup", f"execute as {player} at {player} run ftbchunks claim")}
    report["server_claims"] = server.run("setup", IN + f"positioned {CLAIM_X + 8} -60 {Z} run ftbchunks admin claim_as {team}")
    report["cases"] = {name: case(session, server, player, name, x, expected) for name, x, expected in CASES}
    report["server_unclaims"] = server.run("setup", IN + f"positioned {CLAIM_X + 8} -60 {Z} run ftbchunks admin unclaim_as {team}")
    report["cases"]["released"] = case(session, server, player, "released", CLAIM_X + 5, 5)
    report["pass"] = all(c["pass"] for c in report["cases"].values())
    (evidence / "report.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    session.disconnect()
    print("RESULT", json.dumps(report))
    return 0 if report["pass"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
