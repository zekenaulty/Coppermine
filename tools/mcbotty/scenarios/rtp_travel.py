"""#263: /coppermine rtp in each home world, and its cooldown, cancel, dimension-change and disconnect rules.

python scenarios/rtp_travel.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start at the title screen or in any world (it saves and quits first). One "Coppermine Hub (multiplayer)" world, seed
263. Every search runs in survival, as an ordinary traveller would (singleplayer cheats make the player an operator,
which rtp does not need or check). Steps:
  hub      /coppermine rtp in the Hub: refused ("unavailable here")
  homes    for the Stone, Sky, Ocean and Wilds gates in turn: use the gate with an empty hand, wait for the home, then
           /coppermine rtp. Records the seconds until "Teleported to", the horizontal distance (256-2,048 expected),
           and the landing: a floor that is not air, water or lava, and air at the feet and head
  rules    in the Wilds: a second rtp straight after a trip (cooling down), rtp twice in one tick (already
           searching), start and cancel in one tick (cancelled, the player stays put, and the original cooldown still
           applies), cancel with nothing pending, start and change dimension in one tick (cancelled after changing
           worlds; no later move), and start then Save and Quit and rejoin (no move after the rejoin; retried if the
           trip finished before the save). A search here finishes within about a second, so the one-tick cases run
           from a two-line function in a small datapack written into the save
Each step's chat and readings are in report.json; a frame is taken after each landing.
"""
import argparse
import json
import math
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import mcbotty  # noqa: E402
import ui  # noqa: E402
from field_manual import say  # noqa: E402
from hub_no_progress import aim, chat, log_mark  # noqa: E402
from origin_waypoint import join_latest, quit_to_title  # noqa: E402

# Hub floor gates (HubBuilder): Stone, Sky and Ocean are 3x3 pads around these centres; the Wilds gate is one block.
GATES = {"stone": (-29, 63, 0), "sky": (0, 63, -29), "ocean": (29, 63, 0), "wilds": (-7, 63, 15)}
HUB_SPAWN = "0.5 64 31.5"
DONE = ("Teleported to", "No safe random destination", "timed out", "cancelled", "unavailable", "cooling down",
        "Already searching")


def entity_data(session, path):
    """The reply to /data get entity @s PATH; search progress lines can arrive in between, so find it by its text."""
    for _ in range(3):
        for line in reversed(say(session, path, f"data get entity @s {path}")):
            if "has the following entity data" in line:
                return line
    raise SystemExit(f"no reply to data get entity @s {path}")


def pos(session):
    found = re.search(r"\[([-\d.]+)d, ([-\d.]+)d, ([-\d.]+)d\]", entity_data(session, "Pos"))
    return tuple(float(v) for v in found.groups())


def dimension(session):
    return entity_data(session, "Dimension").split('"')[-2]


def survival(session, on):
    say(session, "mode", "gamemode survival" if on else "gamemode creative")


def wait_reply(session, mark, seconds):
    """Chat since mark, until an rtp outcome line appears or seconds pass; returns (lines, elapsed)."""
    start = time.time()
    while time.time() - start < seconds:
        time.sleep(1)
        lines = chat(session, mark)[0]
        if any(word in line for line in lines for word in DONE if "Searching for a safe" not in line):
            return lines, round(time.time() - start, 1)
    return chat(session, mark)[0], None


def landing(session):
    """The floor, feet and head at the player's position, as pass/fail tests."""
    # #minecraft:air includes cave_air, which fills Stone's caverns.
    tests = {"floor_not_air": "unless block ~ ~-1 ~ #minecraft:air", "floor_not_water": "unless block ~ ~-1 ~ minecraft:water",
             "floor_not_lava": "unless block ~ ~-1 ~ minecraft:lava", "feet_air": "if block ~ ~ ~ #minecraft:air",
             "head_air": "if block ~ ~1 ~ #minecraft:air"}
    return {name: "Test passed" in say(session, "land", f"execute at @s {test}")[-1] for name, test in tests.items()}


def rtp(session, label):
    before = pos(session)
    mark = log_mark(session)
    say(session, label, "coppermine rtp")
    lines, elapsed = wait_reply(session, mark, 120)
    time.sleep(2)
    after = pos(session)
    result = {"chat": lines, "seconds": elapsed, "from": before, "to": after,
              "distance": round(math.hypot(after[0] - before[0], after[2] - before[2]))}
    if any("Teleported to" in line for line in lines):
        result["landing"] = landing(session)
        session.frame(f"{label}-landing", 4)
    return result


def go_home(session, name, report):
    gate = GATES[name]
    survival(session, False)
    say(session, "hub", f"execute in minecraft:overworld run tp @s {HUB_SPAWN}")
    time.sleep(3)
    say(session, "hand", "item replace entity @s weapon.mainhand with minecraft:air")
    aim(session, (gate[0] + 0.5, 64, gate[2] + 2.5), gate)
    mark = log_mark(session)
    session.act("gate", "key", "key.use", "click")
    for _ in range(60):
        time.sleep(5)
        if dimension(session) != "minecraft:overworld":
            break
    time.sleep(4)
    report[f"{name}_gate"] = chat(session, mark)[0][-3:]
    report[f"{name}_dimension"] = dimension(session)
    session.frame(f"{name}-home", 3)


FUNCTIONS = {
    # A search here finishes within a second, faster than separate chat commands, so the cases that need a pending
    # search run their commands in one tick from a function.
    "rtp_twice": "coppermine rtp\ncoppermine rtp\n",
    "rtp_then_cancel": "coppermine rtp\ncoppermine rtp cancel\n",
    "rtp_then_hub": f"coppermine rtp\nexecute in minecraft:overworld run tp @s {HUB_SPAWN}\n",
}


def install_functions(session):
    """Write a small datapack into the open world's save and /reload it."""
    world = max((Path(session.game_dir) / "saves").iterdir(), key=lambda d: (d / "level.dat").stat().st_mtime)
    pack = world / "datapacks" / "mcbotty"
    (pack / "data" / "mcbotty" / "function").mkdir(parents=True, exist_ok=True)
    (pack / "pack.mcmeta").write_text('{"pack": {"pack_format": 48, "description": "McBotty QA functions"}}\n')
    for name, body in FUNCTIONS.items():
        (pack / "data" / "mcbotty" / "function" / f"{name}.mcfunction").write_text(body)
    return say(session, "reload", "reload")


def rules(session, report):
    """Run in the Wilds right after a completed trip."""
    rule = report["rules"] = {}
    rule["reload"] = install_functions(session)
    time.sleep(6)
    mark = log_mark(session)
    say(session, "cool", "coppermine rtp")
    wait_reply(session, mark, 30)
    mark = log_mark(session)
    say(session, "cool", "coppermine rtp")  # straight after a completed trip
    rule["right_after_trip"] = wait_reply(session, mark, 5)[0]
    time.sleep(6)

    mark = log_mark(session)
    say(session, "twice", "function mcbotty:rtp_twice")
    rule["twice"] = wait_reply(session, mark, 30)[0]
    time.sleep(6)

    start = pos(session)
    mark = log_mark(session)
    say(session, "cancel", "function mcbotty:rtp_then_cancel")
    say(session, "cancel", "coppermine rtp cancel")
    say(session, "cancel", "coppermine rtp")
    time.sleep(10)
    rule["cancel"] = chat(session, mark)[0]
    rule["cancel_moved"] = round(math.dist(start, pos(session)), 1)
    time.sleep(6)

    mark = log_mark(session)
    say(session, "dimension", "function mcbotty:rtp_then_hub")
    time.sleep(15)
    rule["dimension_change"] = chat(session, mark)[0]
    rule["dimension_after"] = dimension(session)
    rule["position_after"] = pos(session)

    # Save and Quit takes about a second to start, and a search here can finish sooner. The case counts only when
    # the trip had not finished by the save; otherwise it tries again, up to three times.
    rule["disconnect_attempts"] = []
    for _ in range(3):
        survival(session, False)
        say(session, "back", "coppermine home wilds")
        time.sleep(4)
        survival(session, True)
        time.sleep(6)
        start = pos(session)
        mark = log_mark(session)
        say(session, "disconnect", "coppermine rtp")
        quit_to_title(session)
        before_quit = chat(session, mark)[0]
        join_latest(session)
        time.sleep(15)
        attempt = {"chat_before_quit": before_quit, "pending_at_quit": not any("Teleported to" in line for line in before_quit),
                   "dimension": dimension(session), "moved": round(math.dist(start, pos(session)), 1)}
        rule["disconnect_attempts"].append(attempt)
        if attempt["pending_at_quit"]:
            break
    rule["disconnect_dimension"], rule["disconnect_moved"] = attempt["dimension"], attempt["moved"]
    rule["disconnect_pending_at_quit"] = attempt["pending_at_quit"]


def run(session, report):
    if session.status().get("in_world"):
        for _ in range(3):
            if not session.screen().get("present"):
                break
            session.act("close", "raw-key", "key.keyboard.escape", "click")
            time.sleep(0.5)
        quit_to_title(session)
    session.create_world("263", "Coppermine Hub (multiplayer)")
    time.sleep(5)
    for command in ("gamerule sendCommandFeedback true", "time set 6000", "weather clear", "gamerule doDaylightCycle false",
                    "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                    "effect give @s minecraft:saturation infinite 0 true", "effect give @s minecraft:resistance infinite 4 true"):
        say(session, "setup", command)
    survival(session, True)
    mark = log_mark(session)
    say(session, "hub", "coppermine rtp")
    report["hub"] = wait_reply(session, mark, 5)[0]
    for name in GATES:
        go_home(session, name, report)
        survival(session, True)
        time.sleep(2)
        report[f"{name}_rtp"] = rtp(session, name)
    rules(session, report)  # straight after the Wilds trip, so its cooldown is still running


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--rules-only", action="store_true", help="only the rules, from a Wilds home in the open world")
    args = parser.parse_args()
    evidence = Path(args.evidence)
    evidence.mkdir(parents=True, exist_ok=True)
    session = ui.Session(args.game_dir, evidence)
    report = {}
    try:
        if args.rules_only:
            survival(session, False)
            say(session, "home", "coppermine home wilds")
            time.sleep(4)
            survival(session, True)
            rules(session, report)
        else:
            run(session, report)
    finally:
        (evidence / "report.json").write_text(json.dumps(report, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=1, ensure_ascii=False))


if __name__ == "__main__":
    main()
