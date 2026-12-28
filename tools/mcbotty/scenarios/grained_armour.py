"""#504: the grained armour in game (art/material_entities.py GRAIN): the game's colours with a painted grain.

python scenarios/grained_armour.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--name PREFIX]
Joins the most recently played world at noon on the superflat floor near X 250, Y -60, Z -200 and stands eight
armour stands at Z -195, facing the camera: leather dyed red and dyed blue, a turtle helmet, an elytra (turned to
show its back), Create's cardboard set, its copper and its netherite diving gear, and a stand holding a trident.
Frames PREFIX-left (X 250 to 256) and PREFIX-right (X 258 to 264), then removes the stands.
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402
from seal_hint import close  # noqa: E402

RED, BLUE = 11546150, 3949738  # the game's red and blue dyes


def dyed(rgb):
    return {slot: f"leather_{piece}[dyed_color={{rgb:{rgb}}}]"
            for slot, piece in (("head", "helmet"), ("chest", "chestplate"), ("legs", "leggings"), ("feet", "boots"))}


STANDS = [  # x, facing, {slot: item}
    (250, 180, dyed(RED)),
    (252, 180, dyed(BLUE)),
    (254, 180, {"head": "turtle_helmet"}),
    (256, 0, {"chest": "elytra"}),
    (258, 180, {"head": "create:cardboard_helmet", "chest": "create:cardboard_chestplate",
                "legs": "create:cardboard_leggings", "feet": "create:cardboard_boots"}),
    (260, 180, {"head": "create:copper_diving_helmet", "feet": "create:copper_diving_boots"}),
    (262, 180, {"head": "create:netherite_diving_helmet", "feet": "create:netherite_diving_boots"}),
    (264, 180, {"mainhand": "trident"}),
]


def command(session, *texts):
    for text in texts:
        session.act("cmd", "command", text)
        time.sleep(0.4)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--name", default="grained")
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    for _ in range(3):
        if session.screen_class():
            close(session)
    command(session, "gamemode creative", "time set noon", "weather clear", "clear @s", "kill @e[tag=grained]")
    for n, (x, facing, items) in enumerate(STANDS):
        tag = f"grained{n}"
        command(session, f"summon armor_stand {x}.5 -60 -194.5 {{Tags:[\"grained\",\"{tag}\"],Rotation:[{facing}f,0f],"
                         f"ShowArms:1b,NoGravity:1b}}")
        for slot, item in items.items():
            where = "weapon.mainhand" if slot == "mainhand" else f"armor.{slot}"
            item = item if ":" in item.split("[")[0] else f"minecraft:{item}"
            command(session, f"item replace entity @e[tag={tag},limit=1] {where} with {item}")
    command(session, "tp @s 253.5 -59.4 -198.6 0 12")
    time.sleep(2.5)
    session.frame(f"{args.name}-left", 2)
    command(session, "tp @s 261.5 -59.4 -198.6 0 12")
    time.sleep(2.0)
    session.frame(f"{args.name}-right", 1)
    command(session, "kill @e[tag=grained]")
    session.act("done", "release-all")
    print("RESULT", args.name)


if __name__ == "__main__":
    main()
