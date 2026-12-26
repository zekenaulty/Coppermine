"""#397: WorldEdit's frustum, arch and torus, built side by side so their outlines can be checked by eye.

python scenarios/worldedit_open_shapes.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--world]
Start it in a Creative world with commands (or from the title screen with --world, which makes a Superflat one).
On a pad at y 100 it builds, from west to east:
  chimney    a hollow frustum 5 to 2, 14 high
  cooling    the cooling tower from docs/worldedit.md: a hollow frustum 9 to 5, 14 high, under one 5 to 7, 6 high
  bridge     the arch 8 7 5 north, two blocks thick, from docs/worldedit.md, with a plank deck
  gate       the upright torus 7 1 around z from docs/worldedit.md
  rings      a flat torus 6 2, and a hollow one with its east half cut away to show the tube wall
It saves, with the HUD hidden, a level frame of each group, cooling-top and rings-top straight down, and cooling-inside
looking up from the floor. Then the player undoes every shape: undone shows the pad empty of them.
report.json holds the chat replies, which give each shape's block count, and the count of every undo.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402

Y = 100
SETUP = ["gamemode creative", "kill @e[type=item]"]
SETUP += [f"fill {x} {y} -14 {min(x + 24, 62)} {y + 11} 14 minecraft:air" for x in range(-62, 63, 25) for y in (Y - 1, Y + 11)]
SETUP += ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false", "time set 6000",
          "weather clear", "item replace entity @s hotbar.0 with coppermine:worldedit_wand",
          "effect give @s minecraft:night_vision infinite 0 true",
          f"fill -60 {Y - 1} -13 60 {Y - 1} 13 minecraft:smooth_stone"]
SHAPES = [f"we frustum bricks 5 2 14 --hollow --at -52 {Y} 0",
          f"we frustum white_concrete 9 5 14 --hollow --at -32 {Y} 0",
          f"we frustum white_concrete 5 7 6 --hollow --at -32 {Y + 14} 0",
          f"we arch stone_bricks 8 7 5 north --thickness 2 --at -6 {Y} 2",
          f"we torus copper_block 7 1 z --at 16 {Y + 8} 0",
          f"we torus orange_concrete 6 2 --at 36 {Y + 2} 0",
          f"we torus light_blue_concrete 6 2 --at 54 {Y + 2} 0 --hollow"]
EXTRA = [f"fill -14 {Y + 7} -2 2 {Y + 7} 2 minecraft:spruce_planks", f"fill 54 {Y} -9 62 {Y + 4} 9 minecraft:air"]
# Name -> camera x, y above the pad, z, yaw (180 looks north), pitch.
VIEWS = {"chimney": (-52, 8, 20, 180, 8), "cooling": (-32, 10, 24, 180, 5), "cooling-top": (-32, 40, 0, 180, 90),
         "cooling-inside": (-32, 0, 0, 180, -90), "bridge": (-6, 3, 20, 180, 3), "bridge-oblique": (8, 7, 16, 135, 15),
         "gate": (16, 7, 20, 180, 3), "rings": (45, 9, 20, 180, 25), "rings-top": (45, 24, 0, 180, 90),
         "cut-tube": (63, 4, 9, 135, 18)}


def run(session, world, shapes=SHAPES, extra=EXTRA, views=VIEWS):
    if world:
        session.create_world("397")
    report = {}
    for command in SETUP:
        session.act("setup", "command", command)
        time.sleep(0.2)
    session.act("setup", "command", f"tp @s 0.5 {Y + 1} 0.5 180 0")
    time.sleep(3)
    for command in shapes:
        mark = session.chat_mark()
        session.act("shape", "command", command)
        time.sleep(0.8)
        report[command] = session.chat_since(mark)
    for command in extra:
        session.act("extra", "command", command)
    session.act("setup", "command", "gamemode spectator")
    session.act("setup", "raw-key", "key.keyboard.f1", "click")
    for name, (x, up, z, yaw, pitch) in views.items():
        session.act(name, "command", f"tp @s {x + 0.5} {Y + up} {z + 0.5} {yaw} {pitch}")
        session.frame(name, 20)
    session.act("undo", "command", "gamemode creative")
    report["undo"] = []
    for _ in shapes:
        mark = session.chat_mark()
        session.act("undo", "command", "we undo")
        time.sleep(0.8)
        report["undo"].append(session.chat_since(mark))
    session.act("undo", "command", "gamemode spectator")
    session.act("undo", "command", f"tp @s 0.5 {Y + 30} 40.5 180 35")
    session.frame("undone", 20)
    session.act("done", "raw-key", "key.keyboard.f1", "click")
    session.act("done", "command", "gamemode creative")
    session.act("done", "release-all")
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--world", action="store_true", help="make a Creative Superflat world from the title screen first")
    args = parser.parse_args()
    result = run(ui.Session(args.game_dir, args.evidence), args.world)
    (Path(args.evidence) / "report.json").write_text(json.dumps(result, indent=1) + "\n", encoding="utf-8")
    print("RESULT", json.dumps(result))
