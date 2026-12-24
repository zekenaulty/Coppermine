"""#520, #521: connected windows and casings beside running Create machines, from fixed cameras by day and night.

python scenarios/connected_shaders.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--build] [--only NAME ...]

--build makes a Creative Superflat world and builds the scene in it. Without --build the scenario opens the most
recent world, so the same blocks can be captured again with other mods, packs or shaders.

The scene, on a Superflat floor at y -61, the cameras looking south (+z):
  windows   one pane, a 3 x 3 and a 7 x 2 of Create's industrial iron window, and a 3 x 3 of plain glass, set in a
            stone-brick wall with daylight behind it
  casings   one block and a 3 x 3 each of copper, andesite and brass casing
  machines  a creative motor turning a shaft, a cogwheel and a large cogwheel

Shots: windows, glass, windows-angled, casings, machines and machines-later (noon; the pair shows the machines turning),
gap (the 3 x 3 window and copper casing with their middle blocks removed, then put back), night.
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402

F = -60  # the first block above the floor
WINDOW = "create:industrial_iron_window"
CASINGS = [("copper_casing", -8), ("andesite_casing", -1), ("brass_casing", 6)]
WINDOW_GAP, CASING_GAP = (-5, F + 2, 8), (-5, F + 1, 3)


def scene():
    """Every command that builds the scene, in order. Safe to run again: it clears its own space first."""
    commands = ["gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
                "gamerule doMobSpawning false", "gamerule randomTickSpeed 0", "time set 6000", "weather clear",
                f"fill -16 {F} -8 16 {F + 9} 14 minecraft:air",
                f"fill -10 {F} 8 12 {F + 4} 8 minecraft:stone_bricks",
                f"setblock -9 {F + 2} 8 {WINDOW}",
                f"fill -6 {F + 1} 8 -4 {F + 3} 8 {WINDOW}",
                f"fill -2 {F + 1} 8 4 {F + 2} 8 {WINDOW}",
                f"fill 7 {F + 1} 8 9 {F + 3} 8 minecraft:glass"]
    for casing, x in CASINGS:
        commands += [f"setblock {x} {F} 3 create:{casing}", f"fill {x + 2} {F} 3 {x + 4} {F + 2} 3 create:{casing}"]
    commands += [f"setblock 13 {F} 3 create:creative_motor[facing=up]", f"setblock 13 {F + 1} 3 create:shaft[axis=y]",
                 f"setblock 13 {F + 2} 3 create:cogwheel[axis=y]", f"setblock 14 {F + 2} 4 create:large_cogwheel[axis=y]"]
    return commands


# Name, camera (x, y, z, yaw, pitch), time of day.
SHOTS = [("windows", (-1.5, -58, 4.4, 0, -2), 6000), ("glass", (8.5, -59.3, 4.4, 0, 0), 6000),
         ("windows-angled", (-9, -57, 4.6, -60, 5), 6000),
         ("casings", (0.5, -57.5, -4.5, 0, 12), 6000), ("machines", (13.5, -57, 0, 0, 20), 6000),
         ("machines-later", (13.5, -57, 0, 0, 20), 6000), ("night", (0.5, -57, -6, 0, 8), 18000)]


def view(session, name, camera, settle=30):
    session.act(name, "command", "tp @s {} {} {} {} {}".format(*camera))
    session.frame(name, settle)


def gap(session, block):
    window, casing = ((block, block) if block else (WINDOW, "create:copper_casing"))
    for (x, y, z), what in ((WINDOW_GAP, window), (CASING_GAP, casing)):
        session.act("gap", "command", f"setblock {x} {y} {z} {what}")


def main(argv):
    parser = argparse.ArgumentParser(prog="connected_shaders")
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--build", action="store_true")
    parser.add_argument("--only", nargs="+", metavar="NAME")
    args = parser.parse_args(argv)
    session = ui.Session(args.game_dir, args.evidence)
    if not session.status().get("in_world"):
        if args.build:
            session.create_world("520521")
        else:
            join_latest(session)
    if args.build:
        session.act("scene", "command", "tp @s 0.5 -57 -4 0 10")
        time.sleep(2)
        for command in scene():
            session.act("scene", "command", command)
    session.act("camera", "command", "gamemode spectator")
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    for name, camera, hour in SHOTS:
        if not args.only or name in args.only:
            session.act(name, "command", f"time set {hour}")
            view(session, name, camera)
    session.act("camera", "command", "time set 6000")
    if not args.only or "gap" in args.only:
        gap(session, "minecraft:air")
        view(session, "gap", (-4.5, -57.5, -3, 0, 4))
        gap(session, None)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    session.act("done", "release-all")


if __name__ == "__main__":
    main(sys.argv[1:])
