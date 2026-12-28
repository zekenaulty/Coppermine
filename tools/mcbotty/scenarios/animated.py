"""#504: every painted animated texture in game, each view framed twice half a second apart to show motion.

python scenarios/animated.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--name PREFIX]
Joins the most recently played world at noon on the superflat floor near X 250, Y -60, Z -200 and builds a row at
Z -195: a nether portal, a glass tank of kelp, a tank of tall seagrass, a charged respawn anchor, an active and an
idle sculk sensor, and a sculk shrieker that can and one that can't summon. Frames: PREFIX-water-a/b (portal and
tanks), PREFIX-tops-a/b (anchor, sensors and shriekers from above), PREFIX-anchor-a/b (the anchor and the active
sensor up close), PREFIX-shriekers-a/b (both shriekers' inner tops) and PREFIX-hand-a/b (the omni tool, whose held
model shows the drive bearing). Then it removes the row.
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
    "fill 252 -60 -196 260 -56 -194 minecraft:glass replace",
    "fill 253 -60 -195 255 -57 -195 minecraft:water replace",
    "fill 257 -60 -195 259 -57 -195 minecraft:water replace",
    "fill 256 -60 -195 256 -56 -195 minecraft:glass replace",
    "fill 254 -60 -195 254 -58 -195 minecraft:kelp_plant replace",
    "setblock 254 -57 -195 minecraft:kelp[age=20] replace",
    "setblock 258 -60 -195 minecraft:tall_seagrass[half=lower] replace",
    "setblock 258 -59 -195 minecraft:tall_seagrass[half=upper] replace",
    "setblock 262 -60 -195 minecraft:respawn_anchor[charges=4] replace",
    "setblock 264 -60 -195 minecraft:sculk_sensor[sculk_sensor_phase=active] replace",
    "setblock 266 -60 -195 minecraft:sculk_sensor replace",
    "setblock 268 -60 -195 minecraft:sculk_shrieker[can_summon=true] replace",
    "setblock 270 -60 -195 minecraft:sculk_shrieker replace",
]
CLEAR = ["fill 247 -60 -196 271 -56 -194 minecraft:air replace"]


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
    command(session, "tp @s 253.5 -59 -199.5 0 8")
    time.sleep(2.5)
    twice(session, f"{args.name}-water")
    command(session, "tp @s 266.5 -57 -198.5 0 42")
    time.sleep(2.0)
    twice(session, f"{args.name}-tops")
    command(session, "gamemode spectator", "tp @s 263.5 -57.5 -196.6 0 56")  # a spectator does not fall
    time.sleep(1.5)
    twice(session, f"{args.name}-anchor")
    command(session, "tp @s 269.5 -57.5 -196.4 0 60")
    time.sleep(1.5)
    twice(session, f"{args.name}-shriekers")
    command(session, "gamemode creative", "give @s coppermine:omni_tool", "tp @s 266.5 -60 -205 180 -20")
    time.sleep(1.5)
    twice(session, f"{args.name}-hand")
    command(session, *CLEAR, "clear @s")
    session.act("done", "release-all")
    print("RESULT", args.name)


if __name__ == "__main__":
    main()
