"""#504: a line-up of villagers and zombie villagers, each mixing biome, profession and level layers, for judging
painted entity skins in game.

python scenarios/villager_lineup.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-x] [--family]

Run it in the pack scene's world. --build places a stage east of the brick wall (x 70 to 84, z -44 to -36): a stone
floor and a solid froglight roof, which lights the figures evenly and keeps zombie villagers from burning at noon, and
summons the line-up (no AI, silent, invulnerable, facing south). Without --build it opens the latest world and
captures the line-up as it stands, so the same figures can be photographed under different packs.

Shots (HUD hidden, spectator camera, noon): front (the whole row), close-left and close-right (three figures each,
from two blocks), back (from behind), angle (three quarters). Writes NAME.png per shot and contact.png.

--family shows the whole villager family instead, on a second stage (x 90 to 108, z -78 to -36): five rows of up to
eight, each in front of its own stone backdrop: the seven biome types and the wandering trader; the fourteen vanilla
professions over two rows at levels 1 to 5, so every badge shows; Coppermine's eight; zombie villagers of every
type. Shots: ROW-front and ROW-close-left/-right for each row, and contact.png.
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402

GROUND = -61
X0, X1, Z0, Z1 = 70, 84, -44, -36
ROW_Z = -40
# (entity, biome type, profession, level): the base, a type alone, types with professions and badges, Coppermine's
# own profession, and zombie villagers (whose painted base is worn with the game's own layers until those are painted).
FIGURES = [
    ("villager", "plains", "none", 1), ("villager", "desert", "none", 1), ("villager", "desert", "librarian", 2),
    ("villager", "snow", "farmer", 1), ("villager", "plains", "coppermine:smelter", 1),
    ("zombie_villager", "plains", "none", 1), ("zombie_villager", "snow", "farmer", 1),
]


FAMILY_X0, FAMILY_X1, FAMILY_Z1 = 90, 108, -36
ROW_STEP = 9
VANILLA = ["armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman", "fletcher", "leatherworker",
           "librarian", "mason", "nitwit", "shepherd", "toolsmith", "weaponsmith"]
COPPERMINE = ["crusher", "line_fitter", "miller", "ore_dresser", "presswright", "sawyer", "washer", "smelter"]
TYPES = ["plains", "desert", "jungle", "savanna", "snow", "swamp", "taiga"]
FAMILY = [
    ("types", [("villager", t, "none", 1) for t in TYPES] + [("wandering_trader", None, None, None)]),
    ("professions-1", [("villager", "plains", j, 1 + i % 5) for i, j in enumerate(VANILLA[:7])]),
    ("professions-2", [("villager", "plains", j, 1 + (i + 2) % 5) for i, j in enumerate(VANILLA[7:])]),
    ("coppermine", [("villager", "plains", f"coppermine:{j}", 1 + i % 5) for i, j in enumerate(COPPERMINE)]),
    ("zombies", [("zombie_villager", t, j, 2) for t, j in zip(TYPES, ["farmer", "librarian", "cleric", "armorer",
                                                                     "fisherman", "shepherd", "butcher"])]
     + [("zombie_villager", "plains", "coppermine:smelter", 2)]),
]


def summon(kind, x, z, biome, job, level):
    tags = "NoAI:1b,Silent:1b,Invulnerable:1b,PersistenceRequired:1b,Rotation:[0f,0f]"
    if biome:
        job = job if ":" in job else f"minecraft:{job}"
        tags += f',VillagerData:{{type:"minecraft:{biome}",profession:"{job}",level:{level}}}'
    return f"summon minecraft:{kind} {x} {GROUND + 1} {z} {{{tags}}}"


def row_z(index):
    return FAMILY_Z1 - 4 - index * ROW_STEP


def build_family():
    z0 = row_z(len(FAMILY) - 1) - 3
    top = GROUND + 5
    commands = [f"fill {FAMILY_X0} {GROUND + 1} {z0} {FAMILY_X1} {top + 1} {FAMILY_Z1} minecraft:air",
                f"fill {FAMILY_X0} {GROUND} {z0} {FAMILY_X1} {GROUND} {FAMILY_Z1} minecraft:smooth_stone",
                f"fill {FAMILY_X0} {top} {z0} {FAMILY_X1} {top} {FAMILY_Z1} minecraft:ochre_froglight",
                f"kill @e[type=!minecraft:player,x={FAMILY_X0},y={GROUND},z={z0},dx={FAMILY_X1 - FAMILY_X0},dy=8,"
                f"dz={FAMILY_Z1 - z0}]"]
    for index, (_, figures) in enumerate(FAMILY):
        z = row_z(index)
        commands.append(f"fill {FAMILY_X0} {GROUND + 1} {z - 2} {FAMILY_X1} {top - 1} {z - 2} minecraft:smooth_stone")
        for slot, (kind, biome, job, level) in enumerate(figures):
            commands.append(summon(kind, FAMILY_X0 + 2.5 + slot * 2, z + 0.5, biome, job, level))
    return commands


def family_shots():
    eye = GROUND + 2.1
    shots = []
    for index, (name, figures) in enumerate(FAMILY):
        z = row_z(index) + 0.5
        mid = FAMILY_X0 + 2.5 + (len(figures) - 1)
        shots += [(f"{name}-front", (mid, eye, z + 6.3, 180, 8)),
                  (f"{name}-close-left", (FAMILY_X0 + 5.5, eye - 0.3, z + 3.6, 180, 6)),
                  (f"{name}-close-right", (FAMILY_X0 + 13.5, eye - 0.3, z + 3.6, 180, 6))]
    return shots


def build():
    top = GROUND + 5
    commands = [f"fill {X0} {GROUND + 1} {Z0} {X1} {top + 1} {Z1} minecraft:air",
                f"fill {X0} {GROUND} {Z0} {X1} {GROUND} {Z1} minecraft:smooth_stone",
                f"fill {X0} {top} {Z0} {X1} {top} {Z1} minecraft:ochre_froglight",
                f"kill @e[type=!minecraft:player,x={X0},y={GROUND},z={Z0},dx={X1 - X0},dy=8,dz={Z1 - Z0}]"]
    for index, (kind, biome, job, level) in enumerate(FIGURES):
        commands.append(summon(kind, X0 + 1.5 + index * 2, ROW_Z + 0.5, biome, job, level))
    return commands


def shots():
    mid = X0 + 1.5 + (len(FIGURES) - 1)  # the row's middle x
    eye = GROUND + 2.1
    return [("front", (mid, eye, ROW_Z + 6.5, 180, 8)),
            ("close-left", (X0 + 3.5, eye - 0.3, ROW_Z + 3.2, 180, 6)),
            ("close-right", (X0 + 10.5, eye - 0.3, ROW_Z + 3.2, 180, 6)),
            ("back", (mid, eye, ROW_Z - 5.5, 0, 8)),
            ("angle", (X0 - 2.5, eye + 0.6, ROW_Z + 4.5, 225, 14))]


def capture(session, suffix="", plan=None):
    for name, (x, y, z, yaw, pitch) in plan or shots():
        session.act("camera", "command", f"tp @s {x} {y} {z} {yaw} {pitch}")
        session.frame(name + suffix, 60)


def contact(evidence, suffix="", width=480, plan=None):
    from PIL import Image, ImageDraw
    evidence = Path(evidence)
    frames = [(n + suffix, Image.open(evidence / f"{n}{suffix}.png").convert("RGB")) for n, _ in plan or shots()
              if (evidence / f"{n}{suffix}.png").is_file()]
    if not frames:
        return
    height = round(frames[0][1].height * width / frames[0][1].width)
    columns = 3
    rows = (len(frames) + columns - 1) // columns
    sheet = Image.new("RGB", (columns * (width + 6) + 6, rows * (height + 22) + 6), (24, 24, 26))
    draw = ImageDraw.Draw(sheet)
    for index, (name, frame) in enumerate(frames):
        x, y = 6 + (index % columns) * (width + 6), 6 + (index // columns) * (height + 22)
        sheet.paste(frame.resize((width, height)), (x, y))
        draw.text((x + 2, y + height + 4), name, fill=(235, 235, 235))
    sheet.save(evidence / f"contact{suffix}.png")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--build", action="store_true")
    parser.add_argument("--suffix", default="", help="added to each shot's name, e.g. --suffix=-facesheet")
    parser.add_argument("--family", action="store_true", help="the whole villager family on its own stage")
    args = parser.parse_args()
    plan = family_shots() if args.family else shots()
    area = (FAMILY_X0, row_z(len(FAMILY) - 1) - 3, FAMILY_X1, FAMILY_Z1) if args.family else (X0, Z0, X1, Z1)
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    session.act("camera", "command", "gamemode spectator")
    session.act("camera", "command", "time set 6000")
    if args.build:
        session.act("setup", "command", "forceload add {} {} {} {}".format(*area))
        for command in build_family() if args.family else build():
            session.act("setup", "command", command)
            time.sleep(0.3)
    x, y, z, yaw, pitch = plan[0][1]
    session.act("camera", "command", f"tp @s {x} {y} {z} {yaw} {pitch}")
    time.sleep(8)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    capture(session, args.suffix, plan)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    session.act("done", "release-all")
    contact(args.evidence, args.suffix, plan=plan)
    print("scenario complete")


if __name__ == "__main__":
    main()
