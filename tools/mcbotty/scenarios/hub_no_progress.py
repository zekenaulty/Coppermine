"""#387: Hub exhibits teach without granting progress, and the same rigs outside the Hub still count.

python scenarios/hub_no_progress.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--phase all|make|hub|outside]
Start at the title screen or in any world. Phases, in order:
  make     a "Coppermine Hub (multiplayer)" world (seed 387), switched to Expert with /coppermine difficulty set expert
           and reopened so the profile applies
  hub      as a survival visitor holding a copper ingot, then an Omni-Tool: crouch-use the gallery's water wheel, its
           stressometer and the compact mill's millstone with each, then stand by the nine-panel Skyfire exhibit in daylight and use its Kindled
           receiver by hand (claim protection stops a visitor's use). The exhibit has no owner, so waiting nearby
           never reaches its award path: make the visitor its owner with /data and wait again, so only the Hub guard
           stands between them and the fact. Save and Quit, rejoin, and read the facts again
  outside  /clone the same three exhibits 100 blocks east, outside the Hub's claimed columns, pour the copied flume's
           water again (a cloned flume has no current), inspect each copy the same way, make the visitor the copied
           receiver's owner and wait by it as in the Hub, then use it by hand, and read the facts again
Each step records its chat replies. The facts are the advancements every Hub-sensitive award goes through, read
with `execute if entity @s[advancements={...}]`.
"""
import argparse
import json
import math
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from field_manual import say  # noqa: E402
from origin_waypoint import join_latest, quit_to_title  # noqa: E402

FACTS = ["hydraulics/first_turn", "hydraulics/geared_line", "hydraulics/heavy_line", "hydraulics/field_work",
         "hydraulics/gear_train", "quarry/solar_kindled"]
SHIFT = 100  # the copies sit 100 blocks east, past the claimed columns (x -48..47)
# Exhibit blocks (HubBuilder offsets from the origin at 0, 64, 0) and where a player stands to reach them.
WHEEL, WHEEL_STAND = (-22, 65, -20), (-21.5, 64, -17.5)
GAUGE, GAUGE_STAND = (-15, 70, -19), (-14.5, 70, -21.5)
MILLSTONE, MILL_STAND = (17, 65, -19), (17.5, 64, -16.5)
RECEIVER, RECEIVER_STAND = (19, 64, 18), (20.5, 64, 20.5)
SKYFIRE_WATCH = (12.5, 64, 12.5)  # inside the receiver's 24-block witness box
REGIONS = [((-28, 63, -24), (-8, 73, -14)), ((13, 63, -21), (24, 69, -14)), ((13, 63, 16), (21, 69, 21))]


def east(pos):
    return (pos[0] + SHIFT, *pos[1:])


def chat(session, mark):
    text = (Path(session.game_dir) / "logs" / "latest.log").read_text(encoding="utf-8", errors="replace")
    return [line.split("[CHAT] ", 1)[1] for line in text[mark:].splitlines() if "[CHAT] " in line], len(text)


def log_mark(session):
    return chat(session, 0)[1]


def aim(session, stand, target):
    """Teleport to stand, looking at the centre of the target block from eye height."""
    eye = (stand[0], stand[1] + 1.62, stand[2])
    dx, dy, dz = target[0] + .5 - eye[0], target[1] + .5 - eye[1], target[2] + .5 - eye[2]
    yaw = math.degrees(math.atan2(-dx, dz))
    pitch = -math.degrees(math.atan2(dy, math.hypot(dx, dz)))
    session.act("aim", "command", f"tp @s {stand[0]} {stand[1]} {stand[2]} {yaw:.1f} {pitch:.1f}")
    time.sleep(0.8)


def facts(session):
    held = {}
    for fact in FACTS:
        lines = say(session, "facts", f"execute if entity @s[advancements={{coppermine:{fact}=true}}]")
        held[fact] = any("Test passed" in line for line in lines)
    return held


def inspect(session, name, target, stand, crouch=True):
    aim(session, stand, target)
    mark = log_mark(session)
    if crouch:
        session.act(name, "key", "key.sneak", "down")
        time.sleep(0.3)
    session.act(name, "key", "key.use", "click")
    time.sleep(1.2)
    if crouch:
        session.act(name, "key", "key.sneak", "up")
    session.frame(name, 5)
    return chat(session, mark)[0]


def kindled(session, at):
    lines = say(session, "heat", "execute if block %d %d %d coppermine:solar_heat_receiver[blaze=kindled]" % at)
    return any("Test passed" in line for line in lines)


def own(session, at):
    """Make the player the owner of the receiver at `at`, as if they had placed it."""
    uuid = re.search(r"\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]", say(session, "owner", "data get entity @s UUID")[-1]).groups()
    return say(session, "owner", "data merge block %d %d %d {Owner:[I;%s,%s,%s,%s]}" % (*at, *uuid))[-1]


def hold_copper(session):
    session.act("hold", "command", "item replace entity @s weapon.mainhand with minecraft:copper_ingot 4")
    time.sleep(0.3)


def make(session, report):
    session.create_world("387", "Coppermine Hub (multiplayer)")
    time.sleep(3)
    report["profile_request"] = say(session, "make", "coppermine difficulty set expert")
    quit_to_title(session)
    join_latest(session)
    time.sleep(3)
    report["profile"] = say(session, "make", "coppermine difficulty")


def hub(session, report):
    for command in ("gamemode survival", "time set 6000", "weather clear", "gamerule doDaylightCycle false",
                    "gamerule doWeatherCycle false", "effect give @s minecraft:saturation infinite 0 true"):
        session.act("hub", "command", command)
        time.sleep(0.3)
    report["hub_before"] = facts(session)
    hold_copper(session)
    report["hub_wheel"] = inspect(session, "hub-wheel", WHEEL, WHEEL_STAND)
    report["hub_gauge"] = inspect(session, "hub-gauge", GAUGE, GAUGE_STAND)
    report["hub_millstone"] = inspect(session, "hub-millstone", MILLSTONE, MILL_STAND)
    # #414 asks for both inspecting tools: the same three exhibits with an Omni-Tool.
    session.act("hold", "command", "item replace entity @s weapon.mainhand with coppermine:omni_tool")
    time.sleep(0.3)
    report["hub_wheel_omni"] = inspect(session, "hub-wheel-omni", WHEEL, WHEEL_STAND)
    report["hub_gauge_omni"] = inspect(session, "hub-gauge-omni", GAUGE, GAUGE_STAND)
    report["hub_millstone_omni"] = inspect(session, "hub-millstone-omni", MILLSTONE, MILL_STAND)
    aim(session, SKYFIRE_WATCH, RECEIVER)
    mark = log_mark(session)
    time.sleep(60)
    report["hub_skyfire_chat"] = chat(session, mark)[0]
    report["hub_receiver"] = say(session, "hub", "data get block %d %d %d" % RECEIVER)
    report["hub_receiver_kindled"] = kindled(session, RECEIVER)
    session.frame("hub-skyfire", 5)
    # The Hub's receiver has no owner, so waiting nearby never reaches its award path, and a visitor's hand use is
    # stopped by the Hub's claim protection. Make the visitor its owner, as a player's own receiver would be, and
    # wait again: the passive award path then passes the owner check and meets only the Hub guard.
    session.act("hub", "command", "item replace entity @s weapon.mainhand with minecraft:air")
    report["hub_receiver_by_hand"] = inspect(session, "hub-receiver", RECEIVER, RECEIVER_STAND, crouch=False)
    report["hub_receiver_owned"] = own(session, RECEIVER)
    aim(session, SKYFIRE_WATCH, RECEIVER)
    mark = log_mark(session)
    time.sleep(30)
    report["hub_owned_chat"] = chat(session, mark)[0]
    report["hub_after"] = facts(session)
    quit_to_title(session)
    join_latest(session)
    time.sleep(5)
    report["hub_rejoined"] = facts(session)


def outside(session, report):
    session.act("outside", "command", "gamemode creative")
    session.act("outside", "command", "forceload add 60 -30 130 25")
    time.sleep(2)
    report["clones"] = []
    for low, high in REGIONS:
        report["clones"] += say(session, "outside", "clone %d %d %d %d %d %d %d %d %d" % (*low, *high, *east(low)))
    # /clone copies the flume's water without the current the wheels read, so pour it again as a builder would:
    # clear the copy's water and fill the source row at the head of the flume.
    for command in ("fill 76 64 -23 82 64 -20 minecraft:air replace minecraft:water", "fill 76 64 -23 82 64 -23 minecraft:water"):
        report["clones"] += say(session, "outside", command)
    session.act("outside", "command", "gamemode survival")
    hold_copper(session)
    aim(session, east(WHEEL_STAND), east(WHEEL))
    time.sleep(10)  # let the water run and the drive spin up
    report["outside_wheel"] = inspect(session, "outside-wheel", east(WHEEL), east(WHEEL_STAND))
    report["outside_gauge"] = inspect(session, "outside-gauge", east(GAUGE), east(GAUGE_STAND))
    report["outside_millstone"] = inspect(session, "outside-millstone", east(MILLSTONE), east(MILL_STAND))
    session.act("outside", "command", "item replace entity @s weapon.mainhand with minecraft:air")
    # The same owner and wait as in the Hub: here the passive path should sign the fact.
    report["outside_receiver_owned"] = own(session, east(RECEIVER))
    aim(session, east(RECEIVER_STAND), east(RECEIVER))
    mark = log_mark(session)
    time.sleep(20)
    report["outside_owned_chat"] = chat(session, mark)[0]
    report["outside_after_wait"] = facts(session)
    report["outside_receiver_block"] = say(session, "outside", "data get block %d %d %d" % east(RECEIVER))
    report["outside_receiver_kindled"] = kindled(session, east(RECEIVER))
    report["outside_receiver"] = inspect(session, "outside-receiver", east(RECEIVER), east(RECEIVER_STAND), crouch=False)
    report["outside_after"] = facts(session)
    session.act("outside", "command", "forceload remove all")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--phase", default="all", choices=["all", "make", "hub", "outside"])
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    out = Path(args.evidence) / "report.json"
    report = json.loads(out.read_text(encoding="utf-8")) if out.exists() else {}
    for phase in (["make", "hub", "outside"] if args.phase == "all" else [args.phase]):
        if phase == "make" and session.status().get("in_world"):
            quit_to_title(session)
        {"make": make, "hub": hub, "outside": outside}[phase](session, report)
        out.write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=1))


if __name__ == "__main__":
    main()
