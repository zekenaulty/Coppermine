"""#504: the smaller environmental details in game: the sun, the moon, a beacon beam and small entities.

python scenarios/environment.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--name PREFIX]
Joins the most recently played world on the superflat floor near X 250, Y -60, Z -200. Frames: PREFIX-sun (noon,
looking up), PREFIX-moon (midnight, looking up), PREFIX-beacon (a lit beacon on iron, from the side) and
PREFIX-small (arrows, a spectral arrow, a lead knot on a fence, a shulker bullet, a dragon fireball held still and
experience orbs, framed as soon as they appear, before the orbs drift). Then it removes what it built.
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402
from seal_hint import close  # noqa: E402

BEACON = ["fill 249 -60 -193 251 -60 -191 minecraft:iron_block replace",
          "setblock 250 -59 -192 minecraft:beacon replace"]
SMALL = ["setblock 256 -60 -197 minecraft:oak_fence replace",
         "summon leash_knot 256 -60 -197",
         "summon arrow 252.5 -59 -197.5 {Motion:[0.0,-1.0,0.0]}",
         "summon spectral_arrow 253.5 -59 -197.5 {Motion:[0.0,-1.0,0.0]}",
         "summon shulker_bullet 254.5 -59.2 -197.5 {NoGravity:1b}",
         "summon dragon_fireball 255 -59 -196 {power:[0.0,0.0,0.0],acceleration_power:0.0d,Motion:[0.0,0.0,0.0]}",
         "summon experience_orb 252.5 -59.6 -196 {Value:3}",
         "summon experience_orb 253.5 -59.6 -196 {Value:40}",
         "summon experience_orb 254.5 -59.6 -195.6 {Value:900}"]
CLEAR = ["fill 249 -60 -193 251 -59 -191 minecraft:air replace", "setblock 256 -60 -197 minecraft:air replace",
         "kill @e[type=!player,distance=..40]"]


def command(session, *texts):
    for text in texts:
        session.act("cmd", "command", text)
        time.sleep(0.4)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--name", default="environment")
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    for _ in range(3):
        if session.screen_class():
            close(session)
    command(session, "gamemode spectator", "weather clear", "gamerule doDaylightCycle false", "time set 6000",
            "tp @s 254 -58 -205 0 -90")
    time.sleep(2.5)
    session.frame(f"{args.name}-sun", 1)
    command(session, "time set 18000")
    time.sleep(2.5)
    session.frame(f"{args.name}-moon", 1)
    command(session, "time set 6000", *BEACON, "tp @s 250.5 -58 -197.5 0 -25")
    time.sleep(5)  # a beacon checks its pyramid every few seconds before the beam shows
    session.frame(f"{args.name}-beacon", 1)
    command(session, "tp @s 254.5 -57.6 -200.2 0 38")
    time.sleep(1.0)
    command(session, *SMALL)
    time.sleep(0.6)
    session.frame(f"{args.name}-small", 0)
    command(session, *CLEAR, "gamemode creative")  # the daylight cycle stays off, as the other scenarios leave it
    session.act("done", "release-all")
    print("RESULT", args.name)


if __name__ == "__main__":
    main()
