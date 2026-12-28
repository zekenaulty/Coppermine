"""#504: every block and item of the Copper & Canvas catalogue, laid out in rows and photographed a page at a time.

python scenarios/pack_gallery.py --game-dir runs/qa-client-NAME --evidence DIR --plan PLAN.json [--plan ...]
                                 [--pages N ...] [--no-build]

PLAN is a catalogue plan (art-and-assets/copper-canvas/plans/full/*.json). Its objects give the blocks and items; its
recolour and derive textures are tried as blocks of the same name. The gallery is built in the world the client is
in (the pack scene's world: run pack_scene.py --build once), east of the scene at x 64 and beyond, so the scene stays
as it is. Each page's chunks are force-loaded while it is built.

  block pages   32 blocks on a smooth-stone floor, 8 to a row a block apart, seen from the north and above, so the
                top and north face (the front, for blocks that face a way) of each show
  item pages    72 items in item frames on a grey wall, 12 to a row

Writes block-NNN.png and item-NNN.png, and gallery.json: which block or item stands at
which column and row of each page (column 0 at the left, row 0 nearest the camera for
blocks and at the top for items), so a fault in a photograph can be traced to its texture. --no-build captures
pages already built (after a pack change and a reload). A block or item that doesn't exist is skipped by the game
and leaves a gap; gallery.json still lists it.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402

GROUND = -61
BLOCK_COLUMNS, BLOCK_ROWS = 8, 4
ITEM_COLUMNS, ITEM_ROWS = 12, 6
ORIGIN_X, ORIGIN_Z, PAGES_PER_ROW = 64, -16, 6
PAGE_W, PAGE_D = 32, 24


def ids(plans):
    """(blocks, items) named by catalogue plans, in plan order, without repeats."""
    blocks, items = [], []
    for plan in plans:
        for job in json.loads(Path(plan).read_text(encoding="utf-8"))["jobs"]:
            if job.get("standalone"):
                continue  # a texture no block or item is named after
            name = job.get("object") or job.get("target", "")
            namespace, _, path = name.partition(":")
            folder, _, rest = path.partition("/")
            if not rest or "/" in rest:
                continue  # an orphan texture in a subfolder names no block or item
            wanted = blocks if folder == "block" else items if folder == "item" else None
            if wanted is not None and f"{namespace}:{rest}" not in wanted:
                wanted.append(f"{namespace}:{rest}")
    return blocks, items


def pages(blocks, items):
    """[(page name, kind, [(id, column, row)])], block pages first."""
    out = []
    for kind, names, columns, rows in (("block", blocks, BLOCK_COLUMNS, BLOCK_ROWS),
                                       ("item", items, ITEM_COLUMNS, ITEM_ROWS)):
        per = columns * rows
        for number, start in enumerate(range(0, len(names), per), 1):
            chunk = names[start:start + per]
            out.append((f"{kind}-{number:03d}", kind, [(n, i % columns, i // columns) for i, n in enumerate(chunk)]))
    return out


def origin(index):
    """The north-west corner of page INDEX's area."""
    return ORIGIN_X + (index % PAGES_PER_ROW) * PAGE_W, ORIGIN_Z + (index // PAGES_PER_ROW) * PAGE_D


def build(index, kind, cells):
    """The commands that clear page INDEX's area and lay out its cells."""
    x0, z0 = origin(index)
    x1, z1 = x0 + PAGE_W - 4, z0 + PAGE_D - 4
    commands = [f"forceload add {x0} {z0} {x1} {z1}"]
    for y in range(GROUND + 1, GROUND + 10):
        commands.append(f"fill {x0} {y} {z0} {x1} {y} {z1} minecraft:air")
    commands.append(f"fill {x0} {GROUND} {z0} {x1} {GROUND} {z1} minecraft:smooth_stone")
    if kind == "block":
        for name, column, row in cells:
            # Looking south, east is on the left: column 0 goes furthest east so pages read left to right.
            commands.append(f"setblock {x0 + 2 + 2 * (BLOCK_COLUMNS - 1 - column)} {GROUND + 1} {z0 + 6 + 2 * row} "
                            f"{name}")
    else:
        wall = z0 + 8
        commands.append(f"fill {x0} {GROUND + 1} {wall} {x0 + ITEM_COLUMNS + 1} {GROUND + ITEM_ROWS + 1} {wall} "
                        f"minecraft:gray_concrete")
        for name, column, row in cells:
            commands.append(f"summon minecraft:item_frame {x0 + ITEM_COLUMNS - column} {GROUND + ITEM_ROWS - row} "
                            f"{wall - 1} "
                            f'{{Facing:2b,Fixed:1b,Invisible:1b,Item:{{id:"{name}",count:1}}}}')
    return commands


def camera(index, kind):
    """(x, y, z, yaw, pitch) that frames page INDEX, looking south."""
    x0, z0 = origin(index)
    if kind == "block":
        return x0 + 9.5, GROUND + 7.5, z0 + 3, 0, 45
    return x0 + 7.0, GROUND + 3.6, z0 + 1.6, 0, 0


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--plan", nargs="+", required=True, help="catalogue plans whose blocks and items to show")
    parser.add_argument("--pages", nargs="+", help="only these pages, by name (block-001, item-003 ...)")
    parser.add_argument("--no-build", action="store_true", help="capture pages already built")
    args = parser.parse_args()
    laid = pages(*ids(args.plan))
    evidence = Path(args.evidence)
    evidence.mkdir(parents=True, exist_ok=True)
    (evidence / "gallery.json").write_text(json.dumps(
        {name: {"kind": kind, "cells": [{"id": n, "column": c, "row": r} for n, c, r in cells]}
         for name, kind, cells in laid}, indent=1) + "\n", encoding="utf-8")
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    for command in ("gamerule sendCommandFeedback false", "gamerule randomTickSpeed 0", "gamerule doTileDrops false",
                    "time set 6000", "weather clear", "gamemode spectator"):
        session.act("setup", "command", command)
    session.act("setup", "raw-key", "key.keyboard.f1", "click")
    for index, (name, kind, cells) in enumerate(laid):
        if args.pages and name not in args.pages:
            continue
        x, y, z, yaw, pitch = camera(index, kind)
        session.act(name, "command", f"tp @s {x} {y} {z} {yaw} {pitch}")
        if not args.no_build:
            time.sleep(2)
            for command in build(index, kind, cells):
                try:
                    session.act(name, "command", command)
                except SystemExit as failure:  # a block or item that doesn't exist only leaves a gap
                    print(f"skipped: {failure}")
                time.sleep(0.1)
        session.frame(name, 120)
        print(f"captured {name} ({len(cells)} {kind}s)", flush=True)
    session.act("done", "raw-key", "key.keyboard.f1", "click")
    session.act("done", "command", "gamemode creative")
    session.act("done", "release-all")
    print("scenario complete")


if __name__ == "__main__":
    main()
