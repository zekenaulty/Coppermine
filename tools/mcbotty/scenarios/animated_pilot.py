"""#504: the animated textures in game: a nether portal and kelp in a glass tank, each framed twice to show motion.

python scenarios/animated_pilot.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--name PREFIX]
Joins the most recently played world at noon on the superflat floor at X 250, Y -60, Z -200. It builds an obsidian
frame with a portal at Z -195 and a three-block glass tank of water holding kelp beside it, frames each close twice
half a second apart (PREFIX-portal-a/b, PREFIX-kelp-a/b) and both together (PREFIX-both), then removes them.
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402
from seal_hint import close  # noqa: E402

BUILD = [
    "fill 247 -60 -195 250 -56 -195 minecraft:obsidian replace",
    "fill 248 -59 -195 249 -57 -195 minecraft:nether_portal[axis=x] replace",
    "fill 253 -60 -196 255 -56 -194 minecraft:glass replace",
    "fill 254 -60 -195 254 -57 -195 minecraft:water replace",
    "setblock 254 -60 -195 minecraft:kelp_plant replace",
    "setblock 254 -59 -195 minecraft:kelp_plant replace",
    "setblock 254 -58 -195 minecraft:kelp[age=20] replace",
]
CLEAR = ["fill 247 -60 -195 250 -56 -195 minecraft:air replace",
         "fill 253 -60 -196 255 -56 -194 minecraft:air replace"]


def command(session, *texts):
    for text in texts:
        session.act("cmd", "command", text)
        time.sleep(0.4)


def twice(session, name):
    session.frame(f"{name}-a", 2)
    time.sleep(0.5)
    session.frame(f"{name}-b", 0)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--name", default="animated")
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    for _ in range(3):
        if session.screen_class():
            close(session)
    command(session, "gamemode creative", "time set noon", "weather clear", "clear @s", *CLEAR, *BUILD)
    command(session, "tp @s 249 -60 -199 0 -12")
    time.sleep(2.5)
    twice(session, f"{args.name}-portal")
    command(session, "tp @s 254.5 -60 -197.6 0 -5")
    time.sleep(2.0)
    twice(session, f"{args.name}-kelp")
    command(session, "tp @s 251.5 -60 -203 0 -8")
    time.sleep(1.5)
    session.frame(f"{args.name}-both", 1)
    command(session, *CLEAR)
    session.act("done", "release-all")
    print("RESULT", args.name)


if __name__ == "__main__":
    main()
