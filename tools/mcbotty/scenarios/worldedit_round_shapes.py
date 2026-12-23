"""#397: WorldEdit's round shapes, built side by side so their outlines can be checked by eye.

python scenarios/worldedit_round_shapes.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--world]
Start it in a Creative world with commands (or from the title screen with --world, which makes a Superflat one).
It builds, on a pad at y 100 (away from the Superflat ground), from west to east:
  discs      one-layer cylinders of radius 1 to 5, in a row with a block between neighbours
  sphere     a sphere of radius 4
  ellipsoid  an ellipsoid of radii 6, 3, 4
  cones      a solid cone 5 5 5 and a shallow elliptical cone 6 3 4
  tower      a hollow cylinder 4 4 6 under a hollow cone 5 5 5 (the round-tower example in docs/worldedit.md)
and saves, with the HUD hidden:
  discs-top, sphere-top, ellipsoid-top, cones-top   straight down on each group, north up: every outline round,
                                                     with no single block sticking out at the four compass points
  sphere-side, ellipsoid-side, cones-side           level views of the same
  tower, tower-eaves, tower-inside-up               the tower from outside, under the eaves, and from inside
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402

Y = 100
# Clearing first lets the scenario run again in the same world; each fill stays under vanilla's 32768-block limit.
SETUP = ("gamemode creative", f"fill -45 {Y} -14 0 {Y + 12} 14 minecraft:air", f"fill 1 {Y} -14 45 {Y + 12} 14 minecraft:air",
         "gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
         "gamerule doMobSpawning false", "time set 6000", "weather clear",
         "item replace entity @s hotbar.0 with coppermine:worldedit_wand",
         "effect give @s minecraft:night_vision infinite 0 true",
         f"fill -40 {Y - 1} -12 40 {Y - 1} 12 minecraft:smooth_stone")
# Disc centers leave a one-block gap between neighbours: radius r spans r blocks each side of its center.
DISC_X = [-38 + sum(k + (k + 1) + 2 for k in range(1, r)) for r in range(1, 6)]
SHAPES = [f"we shape cyl white_concrete {r} {r} 1 --at {x} {Y} -7" for r, x in zip(range(1, 6), DISC_X)]
SHAPES += [f"we shape sphere light_blue_concrete 4 --at -12 {Y + 4} 4",
           f"we shape ellipsoid lime_concrete 6 3 4 --at 0 {Y + 3} 4",
           f"we shape cone orange_concrete 5 5 5 --at 12 {Y} 4",
           f"we shape cone red_concrete 6 4 3 --at 12 {Y} -8",
           f"we shape cyl stone_bricks 4 4 6 --hollow --at 28 {Y} 0",
           f"we shape cone spruce_planks 5 5 5 --hollow --at 28 {Y + 6} 0"]
TOP = {"discs-top": (-20, -7, 20), "sphere-top": (-12, 4, 12), "ellipsoid-top": (0, 4, 12),
       "cones-top": (12, -2, 18)}
SIDE = {"sphere-side": (-12, 4), "ellipsoid-side": (0, 4), "cones-side": (12, -2)}


def run(session, world):
    if world:
        session.create_world("397")
    for command in SETUP + tuple(SHAPES):
        session.act("setup", "command", command)
        time.sleep(0.4)
    session.act("setup", "command", "gamemode spectator")
    session.act("setup", "raw-key", "key.keyboard.f1", "click")
    for name, (x, z, height) in TOP.items():
        # Facing north, so the frame reads like a map: north up, east to the right.
        session.act(name, "command", f"tp @s {x + 0.5} {Y + height} {z + 0.5} 180 90")
        session.frame(name, 30)
    for name, (x, z) in SIDE.items():
        # From the south, so the disc row on the north side stays out of the way.
        session.act(name, "command", f"tp @s {x + 0.5} {Y + 3} {z + 16.5} 180 8")
        session.frame(name, 20)
    session.act("tower", "command", f"tp @s 28.5 {Y + 6} -14.5 0 12")
    session.frame("tower", 20)
    # The eye sits 1.6 blocks above the feet: keep it under the eaves, which start at Y + 6.
    session.act("tower", "command", f"tp @s 28.5 {Y + 2.5} -7.5 0 -40")
    session.frame("tower-eaves", 20)
    session.act("tower", "command", f"tp @s 28.5 {Y + 1} 0.5 0 -90")
    session.frame("tower-inside-up", 20)
    session.act("done", "release-all")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--world", action="store_true", help="make a Creative Superflat world from the title screen first")
    args = parser.parse_args()
    run(ui.Session(args.game_dir, args.evidence), args.world)
    print("scenario complete")
