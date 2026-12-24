"""#397: WorldEdit's dome and helix, built side by side so their outlines can be checked by eye.

python scenarios/worldedit_dome_helix.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--world]
Runs like worldedit_open_shapes.py, on the same pad at y 100. From west to east:
  dome       a hollow half sphere of radius 8
  cut-dome   the same with its south half cut away, to show the shell and the open base
  flat       a solid dome 9 by 6, 4 high
  ramp       a clockwise helix 5 5 15, two blocks wide around a well
  stair      a counterclockwise helix 4 6 12, solid to its center post
  tower      the domed tower with a spiral stair from docs/worldedit.md, with its south half cut away
It saves a frame of each with the HUD hidden, then undoes every shape. report.json holds the chat replies.
"""
import argparse
import json
from pathlib import Path

import worldedit_open_shapes as scene
from worldedit_open_shapes import Y, ui

SHAPES = [f"we dome copper_block 8 --hollow --at -50 {Y} 0",
          f"we dome light_blue_concrete 8 --hollow --at -30 {Y} 0",
          f"we dome white_concrete 9 6 4 --at -9 {Y} 0",
          f"we helix stone_bricks 5 5 15 --hollow 2 --at 10 {Y} 0",
          f"we helix oak_planks 4 6 12 ccw --at 24 {Y} 0",
          f"we shape cyl stone_bricks 7 7 12 --hollow --at 46 {Y} 0",
          f"we helix spruce_planks 6 6 12 --hollow 2 --at 46 {Y} 0",
          f"we dome copper_block 7 --hollow --at 46 {Y + 12} 0"]
EXTRA = [f"fill -38 {Y} 1 -22 {Y + 9} 9 minecraft:air", f"fill 38 {Y} 1 54 {Y + 19} 9 minecraft:air"]
VIEWS = {"dome": (-50, 5, 20, 180, 8), "dome-top": (-50, 30, 0, 180, 90), "cut-dome": (-30, 5, 16, 180, 10),
         "flat": (-9, 5, 18, 180, 12), "ramp": (10, 9, 20, 180, 8), "ramp-top": (10, 32, 0, 180, 90),
         "stair": (24, 8, 18, 180, 8), "tower": (46, 9, 24, 180, 2), "tower-up": (46, 0, 0, 180, -90)}

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--world", action="store_true", help="make a Creative Superflat world from the title screen first")
    args = parser.parse_args()
    result = scene.run(ui.Session(args.game_dir, args.evidence), args.world, SHAPES, EXTRA, VIEWS)
    (Path(args.evidence) / "report.json").write_text(json.dumps(result, indent=1) + "\n", encoding="utf-8")
    print("RESULT", json.dumps(result))
