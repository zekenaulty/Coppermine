"""#452: the rest of the first-corner checks, after worldedit_first_corner.py covered a lone wand pos1.

python scenarios/worldedit_corner_cases.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it at the title screen or in any world (it saves and quits first). It makes a Creative Superflat world (seed 452)
with a stone pad above the clouds and oak targets at (0, 200, 0) and (2, 200, 0), then frames each case from
(0.5, 200, -3.5) looking level, so the crosshair is off the targets and vanilla's hover outline is not in view:
  A-pos2-wand      only pos2, set with the wand's right click
  B-pos1-command   only pos1, from `worldedit sel pos1 0 200 0`
  C-pos2-command   only pos2, from `worldedit sel pos2 0 200 0`
  D-moved          pos1 moved to (2, 200, 0): the marker follows and none stays at (0, 200, 0)
  E-incomplete     `worldedit set minecraft:glass` with only pos1 (chat should refuse; nothing placed)
  F-show-off       the same lone pos1 after `worldedit sel show off`
  G-show-on        and after `worldedit sel show on`
  H-complete       pos1 at (0, 200, 0) and pos2 at (2, 201, 2): the normal inclusive 3x2x3 box
  I-same-block     pos1 and pos2 both at (0, 200, 0)
  J-cleared        after `worldedit sel clear`
  P1..P4, P-closed polygon points clicked with the wand on the pad at (-3, 199, 1), (3, 199, 1), (3, 199, 4) and
                   (-3, 199, 4), framed from above after each, then after `worldedit sel point close`
  V1..V5, V-closed the same four points in convex mode, a fifth on top of the oak at (0, 200, 0), then closed
report.json holds each case's chat replies, and `worldedit sel size` where a region exists.
"""
import argparse
import json
import math
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import quit_to_title  # noqa: E402

SCENE = ("gamerule sendCommandFeedback true", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
         "gamerule doMobSpawning false", "time set 6000", "weather clear",
         "fill -8 199 -12 8 199 8 minecraft:stone", "setblock 0 200 0 minecraft:oak_planks",
         "setblock 2 200 0 minecraft:oak_planks", "setblock 0 204 -7 minecraft:barrier",
         "item replace entity @s hotbar.0 with coppermine:worldedit_wand",
         "worldedit sel clear", "worldedit sel mode cuboid", "worldedit sel show on")
VIEW = "tp @s 0.5 200 -3.5 0 0"
ABOVE = (0.5, 205, -6.5)  # on an invisible barrier, so a Creative player does not fall while a frame settles
POINTS = [(-3, 199, 1), (3, 199, 1), (3, 199, 4), (-3, 199, 4)]  # clear of the oak targets


def log_mark(session):
    return len((Path(session.game_dir) / "logs" / "latest.log").read_text(encoding="utf-8", errors="replace"))


def chat_since(session, mark):
    text = (Path(session.game_dir) / "logs" / "latest.log").read_text(encoding="utf-8", errors="replace")[mark:]
    return [line.split("[CHAT] ", 1)[1] for line in text.splitlines() if "[CHAT] " in line]


def command(session, step, text):
    session.act(step, "command", text)
    time.sleep(0.4)


def look_at(session, stand, target, step):
    eye = (stand[0], stand[1] + 1.62, stand[2])
    dx, dy, dz = target[0] - eye[0], target[1] - eye[1], target[2] - eye[2]
    yaw = math.degrees(math.atan2(-dx, dz))
    pitch = -math.degrees(math.atan2(dy, math.hypot(dx, dz)))
    command(session, step, f"tp @s {stand[0]} {stand[1]} {stand[2]} {yaw:.1f} {pitch:.1f}")
    session.act(step, "settle", 5)


def case(session, report, name, commands=(), settle=60):
    """Run the case's commands, return to the level view and frame it, keeping the chat it produced."""
    mark = log_mark(session)
    for text in commands:
        command(session, name, text)
    command(session, name, VIEW)
    session.frame(name, settle)
    report[name] = chat_since(session, mark)


def size(session, report, name):
    mark = log_mark(session)
    command(session, name, "worldedit sel size")
    time.sleep(0.8)
    report[name + "-size"] = chat_since(session, mark)


def click(session, target, button):
    """Click a block's top face with the wand from 1.5 blocks south of it and above, as a player reaching down."""
    look_at(session, (target[0] + .5, target[1] + 1, target[2] - 1.5), (target[0] + .5, target[1] + 1, target[2] + .5),
            "click")
    session.act("click", "key", button, "click")
    time.sleep(0.6)


def polygon(session, report, mode, prefix, close, points=POINTS):
    mark = log_mark(session)
    command(session, prefix, "worldedit sel clear")
    command(session, prefix, f"worldedit sel mode {mode}")
    centre = (0.5, 199.5, 2.5)
    for index, point in enumerate(points, 1):
        click(session, point, "key.attack")
        look_at(session, ABOVE, centre, prefix)
        session.frame(f"{prefix}{index}", 40)
    if close:
        command(session, prefix, "worldedit sel point close")
        look_at(session, ABOVE, centre, prefix)
        session.frame(f"{prefix}-closed", 40)
    report[prefix] = chat_since(session, mark)
    size(session, report, prefix)


def run(session, report):
    if session.status().get("in_world"):
        quit_to_title(session)
    session.create_world("452")
    for text in SCENE:
        command(session, "setup", text)
    session.act("setup", "key", "key.hotbar.1", "click")
    command(session, "setup", VIEW)
    session.frame("0-view", 200)

    # A: pos2 first, with the wand's right click on (0, 200, 0).
    mark = log_mark(session)
    session.act("A", "look", 0, 15.6)
    session.act("A", "settle", 5)
    session.act("A", "key", "key.use", "click")
    time.sleep(0.6)
    report["A-click"] = chat_since(session, mark)
    case(session, report, "A-pos2-wand", settle=100)

    case(session, report, "B-pos1-command", ["worldedit sel clear", "worldedit sel pos1 0 200 0"])
    case(session, report, "C-pos2-command", ["worldedit sel clear", "worldedit sel pos2 0 200 0"])
    case(session, report, "D-moved", ["worldedit sel clear", "worldedit sel pos1 0 200 0", "worldedit sel pos1 2 200 0"])
    case(session, report, "E-incomplete", ["worldedit set minecraft:glass"])
    mark = log_mark(session)
    command(session, "E", "execute if block 2 200 0 minecraft:oak_planks")
    command(session, "E", "execute if block 0 200 0 minecraft:oak_planks")
    time.sleep(0.6)
    report["E-blocks-kept"] = chat_since(session, mark)
    case(session, report, "F-show-off", ["worldedit sel show off"])
    case(session, report, "G-show-on", ["worldedit sel show on"])
    case(session, report, "H-complete", ["worldedit sel pos1 0 200 0", "worldedit sel pos2 2 201 2"])
    size(session, report, "H")
    case(session, report, "I-same-block", ["worldedit sel pos1 0 200 0", "worldedit sel pos2 0 200 0"])
    size(session, report, "I")
    case(session, report, "J-cleared", ["worldedit sel clear"])

    polygon(session, report, "poly", "P", close=True)
    # Convex takes a fifth point inside the four, on top of the oak at (0, 200, 0); its hull stays the four corners.
    polygon(session, report, "convex", "V", close=True, points=POINTS + [(0, 200, 0)])
    command(session, "done", "worldedit sel clear")
    session.act("done", "release-all")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {}
    try:
        run(session, report)
    finally:
        out = Path(args.evidence) / "report.json"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=1))


if __name__ == "__main__":
    main()
