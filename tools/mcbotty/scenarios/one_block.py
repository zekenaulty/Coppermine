"""#504: one block in game, for the one-block workflow's "inspect it in game" step (README, "Paint one block").

python scenarios/one_block.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR --block ID [--item ID]
    [--name NAME] [--zoom SCALE]
Joins the most recently played world at noon, on the superflat floor at X 250, Y -60, Z -200 (away from the other
scenarios' sites). It builds a small stone wall three blocks ahead, sets BLOCK in front of it, and hangs ITEM
(BLOCK's item by default) in a fixed item frame on the wall beside it, since some textures show only on the item
(the remote conduit's hallmark). It frames them close (NAME-close) and from six blocks back (NAME-far), and with the
item held (NAME-hand). Last it shows ITEM SCALE times its size on an item display three blocks ahead at eye
level (NAME-zoom), for marks too small to read otherwise. Then it removes everything it placed and clears the
hotbar.
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402
from seal_hint import close  # noqa: E402

SPOT = "250 -60 -200"


def command(session, *texts):
    for text in texts:
        session.act("cmd", "command", text)
        time.sleep(0.4)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--block", required=True, help="a block id, such as coppermine:remote_conduit")
    parser.add_argument("--item", help="the item to frame and hold; the block's own item by default")
    parser.add_argument("--name", help="the frames' name prefix; the block's path by default")
    parser.add_argument("--zoom", type=float, default=3.0, help="the item display's scale (0 skips the view)")
    args = parser.parse_args()
    item = args.item or args.block
    name = args.name or args.block.split(":")[-1]
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    for _ in range(3):
        if session.screen_class():
            close(session)
    command(session, "gamemode creative", "time set noon", "weather clear", "clear @s",
            f"tp @s {SPOT} 0 15")
    time.sleep(2.0)
    command(session, "fill ~-1 ~ ~3 ~1 ~1 ~3 minecraft:stone replace",
            f"setblock ~ ~ ~2 {args.block} replace",
            f"summon minecraft:item_frame ~1 ~1 ~2 {{Facing:2b,Fixed:1b,Invisible:0b,Tags:[\"one_block\"],"
            f"Item:{{id:\"{item}\",count:1}}}}")
    time.sleep(2.0)
    session.frame(f"{name}-close", 2)
    command(session, f"tp @s 250 -60 -206 0 8")
    time.sleep(1.5)
    session.frame(f"{name}-far", 2)
    command(session, f"tp @s {SPOT} 0 15", f"item replace entity @s hotbar.0 with {item}")
    session.act("hand", "key", "key.hotbar.1", "click")
    time.sleep(1.0)
    session.frame(f"{name}-hand", 2)
    command(session, "kill @e[type=minecraft:item_frame,tag=one_block]", "setblock ~ ~ ~2 minecraft:air replace",
            "fill ~-1 ~ ~3 ~1 ~1 ~3 minecraft:air replace", "clear @s")
    if args.zoom:
        scale = f"{args.zoom:g}f"
        command(session, f"tp @s {SPOT} 0 0",
                f"summon minecraft:item_display ~ ~1.62 ~3 {{Tags:[\"one_block\"],brightness:{{sky:15,block:15}},"
                f"item:{{id:\"{item}\",count:1}},"
                f"transformation:[{scale},0f,0f,0f,0f,{scale},0f,0f,0f,0f,{scale},0f,0f,0f,0f,1f]}}")
        time.sleep(2.0)
        session.frame(f"{name}-zoom", 2)
        command(session, "kill @e[type=minecraft:item_display,tag=one_block]")
    session.act("done", "release-all")
    print("RESULT", name)


if __name__ == "__main__":
    main()
