"""#452 / #454: a lone WorldEdit first corner keeps its marker. The same steps for every build under test.

python scenarios/worldedit_first_corner.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it while the client sits on the title screen. It makes a Creative Superflat world (seed 452), builds a stone pad
above the clouds with one oak target at (0, 200, 0), selects the target with the wand, and saves these frames:
  F0-view     the view before any selection, after a long settle so join messages and toasts have faded
  F1-click    5 ticks after the wand click (the action bar should read "Pos1 set to 0 200 0")
  F2a-away    40 ticks looking east
  F2-view     F0's camera again, 100 ticks later
  F3-far      4 blocks further back
  F4-cleared  after worldedit sel clear
F0 is taken with the crosshair off the target, so vanilla's hover outline cannot pass for the marker.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402

SCENE = ("gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
         "gamerule doMobSpawning false", "time set 6000", "weather clear",
         "fill -4 199 -9 4 199 4 minecraft:stone", "setblock 0 200 0 minecraft:oak_planks",
         "item replace entity @s hotbar.0 with coppermine:worldedit_wand",
         "worldedit sel clear", "worldedit sel show on", "tp @s 0.5 200 -3.5 0 0")


def run(session):
    session.create_world("452")
    for command in SCENE:
        session.act("setup", "command", command)
        time.sleep(0.3)
    session.act("setup", "key", "key.hotbar.1", "click")
    session.frame("F0-view", 300)
    session.act("click", "look", 0, 15.6)
    session.act("click", "settle", 5)
    crosshair = session.bridge.call("GET", "/control/state")[1].get("crosshair")
    (session.bridge.evidence / "click-crosshair.json").write_text(json.dumps(crosshair, indent=1), encoding="utf-8")
    session.act("click", "key", "key.attack", "click")
    session.frame("F1-click", 5)
    session.act("away", "look", 90, 0)
    session.frame("F2a-away", 40)
    session.act("back", "look", 0, 0)
    session.frame("F2-view", 100)
    session.act("far", "command", "tp @s 0.5 200 -7.5 0 0")
    session.frame("F3-far", 40)
    session.act("clear", "command", "worldedit sel clear")
    session.frame("F4-cleared", 40)
    session.act("done", "release-all")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    run(ui.Session(args.game_dir, args.evidence))
    print("scenario complete")
