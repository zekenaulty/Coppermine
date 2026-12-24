"""#504: a line-up of villagers and zombie villagers, each mixing biome, profession and level layers, for judging
painted entity skins in game.

python scenarios/villager_lineup.py --game-dir runs/qa-client-NAME --evidence DIR [--build] [--suffix=-x]

Run it in the pack scene's world. --build places a stage east of the brick wall (x 70 to 84, z -44 to -36): a stone
floor and a solid froglight roof, which lights the figures evenly and keeps zombie villagers from burning at noon, and
summons the line-up (no AI, silent, invulnerable, facing south). Without --build it opens the latest world and
captures the line-up as it stands, so the same figures can be photographed under different packs.

Shots (HUD hidden, spectator camera, noon): front (the whole row), close-left and close-right (three figures each,
from two blocks), back (from behind), angle (three quarters). Writes NAME.png per shot and contact.png.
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


def build():
    top = GROUND + 5
    commands = [f"fill {X0} {GROUND + 1} {Z0} {X1} {top + 1} {Z1} minecraft:air",
                f"fill {X0} {GROUND} {Z0} {X1} {GROUND} {Z1} minecraft:smooth_stone",
                f"fill {X0} {top} {Z0} {X1} {top} {Z1} minecraft:ochre_froglight",
                f"kill @e[type=!minecraft:player,x={X0},y={GROUND},z={Z0},dx={X1 - X0},dy=8,dz={Z1 - Z0}]"]
    for index, (kind, biome, job, level) in enumerate(FIGURES):
        x = X0 + 1.5 + index * 2
        job = job if ":" in job else f"minecraft:{job}"
        commands.append(f"summon minecraft:{kind} {x} {GROUND + 1} {ROW_Z + 0.5} {{NoAI:1b,Silent:1b,Invulnerable:1b,"
                        f"PersistenceRequired:1b,Rotation:[0f,0f],VillagerData:{{type:\"minecraft:{biome}\","
                        f"profession:\"{job}\",level:{level}}}}}")
    return commands


def shots():
    mid = X0 + 1.5 + (len(FIGURES) - 1)  # the row's middle x
    eye = GROUND + 2.1
    return [("front", (mid, eye, ROW_Z + 6.5, 180, 8)),
            ("close-left", (X0 + 3.5, eye - 0.3, ROW_Z + 3.2, 180, 6)),
            ("close-right", (X0 + 10.5, eye - 0.3, ROW_Z + 3.2, 180, 6)),
            ("back", (mid, eye, ROW_Z - 5.5, 0, 8)),
            ("angle", (X0 - 2.5, eye + 0.6, ROW_Z + 4.5, 225, 14))]


def capture(session, suffix=""):
    for name, (x, y, z, yaw, pitch) in shots():
        session.act("camera", "command", f"tp @s {x} {y} {z} {yaw} {pitch}")
        session.frame(name + suffix, 60)


def contact(evidence, suffix="", width=480):
    from PIL import Image, ImageDraw
    evidence = Path(evidence)
    frames = [(n + suffix, Image.open(evidence / f"{n}{suffix}.png").convert("RGB")) for n, _ in shots()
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
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    session.act("camera", "command", "gamemode spectator")
    session.act("camera", "command", "time set 6000")
    if args.build:
        session.act("setup", "command", f"forceload add {X0} {Z0} {X1} {Z1}")
        for command in build():
            session.act("setup", "command", command)
            time.sleep(0.3)
    x, y, z, yaw, pitch = shots()[0][1]
    session.act("camera", "command", f"tp @s {x} {y} {z} {yaw} {pitch}")
    time.sleep(8)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    capture(session, args.suffix)
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    session.act("done", "release-all")
    contact(args.evidence, args.suffix)
    print("scenario complete")


if __name__ == "__main__":
    main()
