"""#426: every tiered chest and barrel look side by side, from the same camera, in the same light.

python scenarios/storage_finishes.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--world]
Start it in a Creative world with commands (or from the title screen with --world, which makes a Superflat one).
It builds a row of chests facing the camera and a row of upright barrels, one of each look (the five tiers, then
each finish), with a vanilla chest and barrel at the west end for reference, and saves:
  chest-<look>, barrel-<look>    one look each, HUD hidden, camera 2 blocks off at 35 degrees
  overview                       both rows from above
  compare-level, compare-high    vanilla's chest beside the first three looks, at eye level and from above: the sizes
                                 must match, and the lid seam must not flicker
  items-barrels, items-chests    the hotbar holding the nine Copper, Iron and Gold barrels, then chests, as items
  grid                           the single-look frames cropped and labelled on one sheet (needs Pillow)
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402

LOOKS = [("copper", None), ("copper", "zinc"), ("copper", "tin"), ("iron", None), ("iron", "bronze"),
         ("iron", "brass"), ("gold", None), ("gold", "rose_gold"), ("gold", "steel"), ("diamond", None),
         ("netherite", None)]
SCENE = ("gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
         "gamerule doMobSpawning false", "time set 6000", "weather clear", "fill -14 -61 -6 14 -61 8 minecraft:smooth_stone",
         "fill -14 -60 -6 14 -50 8 minecraft:air")


def name(tier, finish):
    return tier if finish is None else f"{tier}_{finish}"


def nbt(finish):
    return "" if finish is None else '{Finish:"%s"}' % finish


def component(finish):
    return "" if finish is None else '[coppermine:storage_finish="%s"]' % finish


def x_of(index):
    return -10 + 2 * index


def run(session, world):
    if world:
        session.create_world("426")
    for command in SCENE:
        session.act("setup", "command", command)
        time.sleep(0.3)
    for index, (tier, finish) in enumerate(LOOKS):
        x = x_of(index)
        session.act("setup", "command", f"setblock {x} -60 0 coppermine:{tier}_chest[facing=north]{nbt(finish)}")
        session.act("setup", "command", f"setblock {x} -60 4 coppermine:{tier}_barrel[facing=up]{nbt(finish)}")
        time.sleep(0.2)
    session.act("setup", "command", f"setblock {x_of(-1)} -60 0 minecraft:chest[facing=north]")
    session.act("setup", "command", f"setblock {x_of(-1)} -60 4 minecraft:barrel[facing=up]")
    session.act("setup", "raw-key", "key.keyboard.f1", "click")
    session.act("compare", "command", f"tp @s {x_of(1) + 0.5} -60 -3.5 0 0")
    session.frame("compare-level", 40)
    session.act("compare", "command", f"tp @s {x_of(1) + 0.5} -59 -3.5 0 25")
    session.frame("compare-high", 12)
    session.act("overview", "command", "tp @s 0.5 -50 -4 0 60")
    session.frame("overview", 40)
    for index, (tier, finish) in enumerate(LOOKS):
        x = x_of(index) + 0.5
        session.act("chest", "command", f"tp @s {x} -58.4 -2.1 0 35")
        session.frame(f"chest-{name(tier, finish)}", 12)
        session.act("barrel", "command", f"tp @s {x} -58.2 6.1 180 35")
        session.frame(f"barrel-{name(tier, finish)}", 12)
    session.act("items", "raw-key", "key.keyboard.f1", "click")
    session.act("items", "command", "tp @s 0.5 -55 -12 0 -30")
    for kind in ("barrel", "chest"):
        for slot in range(9):
            tier, finish = LOOKS[slot]
            session.act("items", "command", f"item replace entity @s hotbar.{slot} with coppermine:{tier}_{kind}{component(finish)}")
        session.frame(f"items-{kind}s", 20)
    session.act("done", "release-all")


def grid(evidence):
    """One sheet: a chest and a barrel per look, cropped from the single-look frames, labelled, five looks a row."""
    from PIL import Image, ImageDraw
    evidence = Path(evidence)
    cell_w, cell_h, label = 220, 200, 22
    rows = [LOOKS[i:i + 5] for i in range(0, len(LOOKS), 5)]
    sheet = Image.new("RGB", (10 + 5 * (2 * cell_w + 14), 10 + len(rows) * (cell_h + label + 12)), (28, 28, 30))
    draw = ImageDraw.Draw(sheet)
    for r, row in enumerate(rows):
        for c, (tier, finish) in enumerate(row):
            x, y = 10 + c * (2 * cell_w + 14), 10 + r * (cell_h + label + 12)
            for k, kind in enumerate(("chest", "barrel")):
                frame = Image.open(evidence / f"{kind}-{name(tier, finish)}.png").convert("RGB")
                scale = frame.width / 854  # the crop was picked on the default 854x480 window
                box = tuple(round(v * scale) for v in (317, 70, 537, 270))
                sheet.paste(frame.crop(box).resize((cell_w, cell_h)), (x + k * cell_w, y))
            draw.text((x + 4, y + cell_h + 4), name(tier, finish), fill=(235, 235, 235))
    sheet.save(evidence / "grid.png")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--world", action="store_true", help="make a Creative Superflat world from the title screen first")
    args = parser.parse_args()
    run(ui.Session(args.game_dir, args.evidence), args.world)
    try:
        grid(args.evidence)
    except ImportError:
        print("Pillow is not installed: skipped grid.png")
    print("scenario complete")
