"""Shields and armour stands in the pack's painted materials (#504).

A row of armour stands, arms shown, each holding a shield: a plain one (shield_base_nopattern), a dyed one with no
pattern, and dyed ones with patterns (shield_base under the pattern masks). The stands show armorstand/wood.

    python tools/mcbotty/scenarios/shields.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-x]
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
X0, Z0 = 376, -120
EYE = 1.62
SPACING = 2
SHIELDS = [
    None,
    ("white", []),
    ("red", [("white", "cross")]),
    ("blue", [("yellow", "border"), ("white", "flower")]),
    ("black", [("orange", "gradient_up")]),
    ("green", [("lime", "stripe_center"), ("white", "creeper")]),
    ("yellow", [("red", "bricks")]),
]


def shield_item(spec):
    """The shield in item-argument form, short enough for the chat line's 256 characters."""
    if spec is None:
        return "shield"
    base, patterns = spec
    listed = ",".join(f'{{pattern:"{name}",color:"{colour}"}}' for colour, name in patterns)
    return f"shield[base_color={base}" + (f",banner_patterns=[{listed}]]" if patterns else "]")


def build():
    x1 = X0 + SPACING * len(SHIELDS)
    commands = [f"kill @e[type=minecraft:armor_stand,x={X0 - 4},y={GROUND},z={Z0 - 6},dx={x1 - X0 + 8},dy=6,dz=16]",
                f"fill {X0 - 4} {GROUND + 1} {Z0 - 6} {x1 + 4} {GROUND + 6} {Z0 + 10} minecraft:air",
                f"fill {X0 - 4} {GROUND} {Z0 - 6} {x1 + 4} {GROUND} {Z0 + 10} minecraft:stone"]
    for index, spec in enumerate(SHIELDS):
        x = X0 + SPACING * index + 0.5
        commands.append(f"summon minecraft:armor_stand {x} {GROUND + 1} {Z0 + 0.5} {{ShowArms:1b,Rotation:[0f,0f]}}")
        stand = f"@e[type=armor_stand,x={x},y={GROUND + 1},z={Z0 + 0.5},distance=..0.6]"
        for hand in ("weapon.mainhand", "weapon.offhand"):
            commands.append(f"item replace entity {stand} {hand} with {shield_item(spec)}")
    return commands


def facing(camera, target):
    dx, dy, dz = (t - c for t, c in zip(target, camera))
    return round(-math.degrees(math.atan2(dx, dz)), 2), round(-math.degrees(math.atan2(dy, math.hypot(dx, dz))), 2)


def shots():
    middle = (X0 + SPACING * (len(SHIELDS) - 1) / 2 + 0.5, GROUND + 1.3, Z0 + 0.5)
    near = (X0 + SPACING * 2 + 0.5, GROUND + 1.1, Z0 + 0.5)
    views = [("row", (middle[0], GROUND + 2.2, Z0 + 8.5), middle),
             ("close", (near[0] + 0.4, GROUND + 1.5, Z0 + 2.6), near),
             ("angle", (X0 - 2.5, GROUND + 2.0, Z0 + 3.5), (X0 + 5, GROUND + 1.2, Z0 + 0.5))]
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
    session.act("setup", "command", f"forceload add {X0 - 4} {Z0 - 6} {X0 + SPACING * len(SHIELDS) + 4} {Z0 + 10}")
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
