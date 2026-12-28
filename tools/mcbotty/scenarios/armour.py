"""Worn metal armour in the pack (#504): an armour stand in each set (leather and the metals), and a husk (it doesn't burn by day) in iron at the end, in daylight.

The worn layers (models/armor/<metal>_layer_1 and _2) are built from the painted metal blocks in relief
(art/material_entities.py ARMOUR): the game's plates and light in the painting's tone and grain.

    python tools/mcbotty/scenarios/armour.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-x]
"""
import argparse
import math
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402

GROUND = -61
X0, Z0 = 376, -360
EYE = 1.62
SPACING = 2
SETS = ["leather", "chainmail", "iron", "golden", "diamond", "netherite"]
PIECES = ["boots", "leggings", "chestplate", "helmet"]


def build():
    x1 = X0 + SPACING * len(SETS)
    commands = [f"fill {X0 - 4} {GROUND + 1} {Z0 - 6} {x1 + 4} {GROUND + 6} {Z0 + 10} minecraft:air",
                f"fill {X0 - 4} {GROUND} {Z0 - 6} {x1 + 4} {GROUND} {Z0 + 10} minecraft:stone",
                f"kill @e[type=!minecraft:player,x={X0 - 4},y={GROUND},z={Z0 - 6},dx={x1 - X0 + 8},dy=6,dz=16]"]
    # Summon, then equip: a summon carrying all four pieces runs past chat's 256 characters.
    slots = dict(zip(PIECES, ["armor.feet", "armor.legs", "armor.chest", "armor.head"]))
    for index, metal in enumerate(SETS):
        commands.append(f"summon minecraft:armor_stand {X0 + SPACING * index + 0.5} {GROUND + 1} {Z0 + 0.5} "
                        f"{{Rotation:[0f,0f],ShowArms:1b,Tags:[\"qa_armour_{metal}\"]}}")
        commands += [f"item replace entity @e[tag=qa_armour_{metal},limit=1] {slot} with minecraft:{metal}_{piece}"
                     for piece, slot in slots.items()]
    commands.append(f"summon minecraft:husk {x1 + 0.5} {GROUND + 1} {Z0 + 0.5} "
                    f"{{NoAI:1b,PersistenceRequired:1b,Silent:1b,Rotation:[0f,0f],Tags:[\"qa_armour_husk\"]}}")
    commands += [f"item replace entity @e[tag=qa_armour_husk,limit=1] {slot} with minecraft:iron_{piece}"
                 for piece, slot in slots.items()]
    return commands


def facing(camera, target):
    dx, dy, dz = (t - c for t, c in zip(target, camera))
    return round(-math.degrees(math.atan2(dx, dz)), 2), round(-math.degrees(math.atan2(dy, math.hypot(dx, dz))), 2)


def shots():
    middle = (X0 + SPACING * len(SETS) / 2 + 0.5, GROUND + 1.2, Z0 + 0.5)
    def stand(index):
        return X0 + SPACING * index + 0.5
    views = [("sets", (middle[0], GROUND + 2.2, Z0 + 8.5), middle),
             ("iron-gold", (stand(2.5), GROUND + 1.9, Z0 + 3.4), (stand(2.5), GROUND + 1.2, Z0 + 0.5)),
             ("diamond-netherite", (stand(4.5), GROUND + 1.9, Z0 + 3.4), (stand(4.5), GROUND + 1.2, Z0 + 0.5)),
             ("chainmail-back", (stand(1), GROUND + 1.9, Z0 - 2.4), (stand(1), GROUND + 1.2, Z0 + 0.5)),
             ("husk", (stand(len(SETS)), GROUND + 2.0, Z0 + 3.4), (stand(len(SETS)), GROUND + 1.3, Z0 + 0.5))]
    return [(name, camera + facing(camera, target)) for name, camera, target in views]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--build", action="store_true")
    parser.add_argument("--suffix", default="", help="added to each shot's name")
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    session.act("camera", "command", "gamemode spectator")
    session.act("camera", "command", "time set 6000")
    session.act("camera", "command", "gamerule doDaylightCycle false")
    session.act("setup", "command", f"forceload add {X0 - 4} {Z0 - 6} {X0 + SPACING * len(SETS) + 4} {Z0 + 10}")
    name, (x, y, z, yaw, pitch) = shots()[0]
    session.act("camera", "command", f"tp @s {x} {y - EYE} {z} {yaw} {pitch}")
    time.sleep(6)
    if args.build:
        for command in build():
            session.act("setup", "command", command)
            time.sleep(0.3)
    time.sleep(3)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    for shot, (x, y, z, yaw, pitch) in shots():
        session.act("camera", "command", f"tp @s {x:.3f} {y - EYE:.3f} {z:.3f} {yaw} {pitch}")
        session.frame(f"{shot}{args.suffix}", 40)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    session.act("done", "release-all")
    print("scenario complete")


if __name__ == "__main__":
    main()
