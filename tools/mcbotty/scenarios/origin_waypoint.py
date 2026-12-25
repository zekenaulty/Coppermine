"""#459: FTB Chunks' gray dev-mode beam at 0, 65, 0 stays gone in a world made before the fix, and a player's own
waypoint at the same spot stays.

python scenarios/origin_waypoint.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR --phase make|before|check

make   On a build from before #460, at the title screen. It makes a Creative Superflat world (seed 459), builds #452's
       stone pad above the clouds with one oak target at (0, 200, 0), and saves A0-before from #452's camera at
       (0.5, 200, -3.5): the gray beam should rise behind the target. Then it saves and quits.
check  On the build under test, at the title screen. It opens that same world (the most recently played) and saves:
  B1-existing      the same camera: no gray beam
  B2-player        after /ftbchunks waypoint add puts "Origin survey" (red, Overworld) at 0, 65, 0: a red beam
  B3-manager       FTB Chunks' Waypoint Manager
  B4-after-nether  the camera again after a trip to the Nether and back
  B5-rejoined      the camera again after Save and Quit and rejoining
  B6-manager       the Waypoint Manager after rejoining
The HUD stays on in the camera frames, because FTB Chunks draws no waypoint beams while F1 hides it; F3+D clears
chat first. report.json records each step and the
waypoint command's own reply from the client log.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from storage_kit_repaint import rejoin  # noqa: E402

CAMERA = "tp @s 0.5 200 -3.5 0 15.6"
SCENE = ("gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
         "gamerule doMobSpawning false", "time set 6000", "weather clear",
         "fill -4 199 -9 4 199 4 minecraft:stone", "setblock 0 200 0 minecraft:oak_planks", "clear @s")
WAYPOINT = 'ftbchunks waypoint add "Origin survey" 0 65 0 minecraft:overworld red'


def camera(session, name, settle=100):
    """The HUD stays on: FTB Chunks draws no waypoint beams while F1 hides it. F3+D clears chat instead."""
    session.act(name, "command", CAMERA)
    time.sleep(0.5)
    session.act(name, "raw-key", "key.keyboard.f3", "down")
    session.act(name, "raw-key", "key.keyboard.d", "click")
    session.act(name, "raw-key", "key.keyboard.f3", "up")
    return session.frame(name, settle).name


def manager(session, name):
    session.act(name, "key", "key.ftbchunks.waypoint_manager", "click")
    time.sleep(1.5)
    opened = session.screen_class()
    path = session.frame(name, 5)
    for _ in range(3):
        if not session.screen_class():
            break
        session.act(name, "raw-key", "key.keyboard.escape", "click")
        time.sleep(0.6)
    return {"frame": path.name, "screen": opened}


def log_since(session, mark):
    text = (Path(session.game_dir) / "logs" / "latest.log").read_text(encoding="utf-8", errors="replace")
    return text[mark:], len(text)


def quit_to_title(session):
    session.act("quit", "raw-key", "key.keyboard.escape", "click")
    time.sleep(1)
    session.click("quit", "Save and Quit")
    session.wait_for("quit", lambda s: (s["screen"].get("class") or "").endswith("TitleScreen"), timeout=120)


def join_latest(session):
    """Open the most recently played world, which the list shows first. A client still in a world stays there."""
    if session.status().get("in_world"):
        return
    session.wait_for("title", lambda s: (s["screen"].get("class") or "").endswith("TitleScreen"))
    session.click("join", "Singleplayer")
    time.sleep(2)
    screen = session.screen()
    session.act("join", "mouse", "click", "--x", screen.get("gui_width", 640) // 2, "--y", 68)
    time.sleep(0.8)
    session.click("join", "Play Selected World")
    session.wait_for("join", lambda s: s.get("in_world") and not s["screen"].get("present"), timeout=600)


def make(session, report):
    session.create_world("459")
    for command in SCENE:
        session.act("setup", "command", command)
        time.sleep(0.3)
    report["A0-before"] = camera(session, "A0-before", 300)
    quit_to_title(session)


def before(session, report):
    """Rejoin the world make left, still on the old build, and take A0-before again."""
    join_latest(session)
    report["A0-before"] = camera(session, "A0-before", 300)
    quit_to_title(session)


def check(session, report):
    join_latest(session)
    report["B1-existing"] = camera(session, "B1-existing", 300)

    _, mark = log_since(session, 0)
    session.act("waypoint", "command", "gamerule sendCommandFeedback true")
    session.act("waypoint", "command", WAYPOINT)
    time.sleep(1.5)
    reply, _ = log_since(session, mark)
    report["waypoint_command"] = WAYPOINT
    report["waypoint_reply"] = [line.split("[CHAT] ", 1)[1] for line in reply.splitlines() if "[CHAT]" in line][-3:]
    session.act("waypoint", "command", "gamerule sendCommandFeedback false")
    report["B2-player"] = camera(session, "B2-player")
    report["B3-manager"] = manager(session, "B3-manager")

    session.act("nether", "command", "execute in minecraft:the_nether run tp @s 0.5 120 0.5")
    time.sleep(8)
    session.act("nether", "command", "execute in minecraft:overworld run tp @s 0.5 200 -3.5 0 15.6")
    time.sleep(8)
    report["B4-after-nether"] = camera(session, "B4-after-nether")

    rejoin(session)
    report["B5-rejoined"] = camera(session, "B5-rejoined", 300)
    report["B6-manager"] = manager(session, "B6-manager")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--phase", choices=("make", "before", "check"), required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {"phase": args.phase, "status": session.status().get("version")}
    {"make": make, "before": before, "check": check}[args.phase](session, report)
    out = Path(args.evidence) / f"report-{args.phase}.json"
    out.write_text(json.dumps(report, indent=1), encoding="utf-8")
    print(json.dumps(report, indent=1))


if __name__ == "__main__":
    main()
