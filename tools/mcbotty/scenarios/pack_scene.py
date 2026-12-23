"""#504: one fixed scene for judging resource packs, captured from the same cameras under every pack.

python scenarios/pack_scene.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--build] [--only NAME ...]

--build makes a Creative Superflat world from the title screen and builds the scene in it. Without --build the
scenario opens the most recent world, the one --build made, so the same blocks are captured again after a pack
change (set the packs with coppermine_client.py packs, then relaunch). --only limits the capture to named shots.

The scene, on a Superflat floor at y -61, the cameras looking south (+z):
  floor studies   two rows of 8 x 8 patches: natural ground at z 13-20, built surfaces at z 22-29
  cliff           stone over deepslate at z 32-34, ten high, with ores in both, for a wall study
  trees and pool  oak and birch to the west, a sand-bottomed pool to the east
  workshop        spruce floor, stone-brick walls, an open front between two doors (oak, Create andesite), glass,
                  a copper roof; inside, a creative-motor press and mixer over basins with meshed cogs, casings set
                  into the west wall, the storage tiers, Coppermine machines, tools in item frames, lanterns, and a
                  villager toolsmith facing the cameras

Shots (HUD hidden, spectator camera, settled):
  wide, workshop, interior, assembly, doors, storage, machines, villager   noon
  floor-<block>, wall-stone, wall-deepslate, aerial                          noon studies
  night-wide, night-workshop, night-interior, night-assembly                 the same cameras at midnight
  hotbar                                                                     nine items in the hotbar, HUD on
  title                                                                      only when named in --only: quits to
                                                                             the title screen to show its panorama
and contact.png, every shot labelled on one sheet (needs Pillow).
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from origin_waypoint import join_latest, quit_to_title  # noqa: E402

GROUND = -61
NATURAL = ["dirt", "stone", "deepslate", "cobblestone", "sand", "gravel"]
BUILT = ["oak_planks", "stone_bricks", "bricks", "create:andesite_casing", "create:brass_casing", "tuff_bricks"]
PATCH_X = [-29, -19, -9, 1, 11, 21]  # west edge of each 8-wide patch; patches end at x + 7
ORES = [("iron_ore", -27), ("copper_ore", -21), ("coal_ore", -15), ("gold_ore", -9), ("redstone_ore", -3),
        ("lapis_ore", 3), ("diamond_ore", 9), ("emerald_ore", 15), ("create:zinc_ore", 21)]
HOTBAR = ["minecraft:iron_pickaxe", "create:wrench", "coppermine:omni_tool", "create:goggles", "minecraft:oak_door",
          "create:cogwheel", "minecraft:glass", "coppermine:copper_chest", "minecraft:lantern"]


def ns(block):
    return block if ":" in block else f"minecraft:{block}"


def scene():
    """Every command that builds the scene, in order. Safe to run again: it clears its own space first."""
    commands = ["gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
                "gamerule doMobSpawning false", "gamerule randomTickSpeed 0", "gamerule mobGriefing false",
                "gamerule doFireTick false", "time set 6000", "weather clear", "kill @e[type=!player]"]
    for y in range(GROUND + 1, GROUND + 22):
        commands.append(f"fill -32 {y} -16 32 {y} 40 minecraft:air")
    commands.append(f"fill -32 {GROUND} -16 32 {GROUND} 40 minecraft:grass_block")
    for row, z in ((NATURAL, 13), (BUILT, 22)):
        for block, x in zip(row, PATCH_X):
            commands.append(f"fill {x} {GROUND} {z} {x + 7} {GROUND} {z + 7} {ns(block)}")
    # The cliff: deepslate below, stone above, a grass top, ores on its north face (z 32).
    commands += [f"fill -29 {GROUND + 1} 32 28 {GROUND + 4} 34 minecraft:deepslate",
                 f"fill -29 {GROUND + 5} 32 28 {GROUND + 9} 34 minecraft:stone",
                 f"fill -29 {GROUND + 10} 32 28 {GROUND + 10} 34 minecraft:grass_block"]
    for ore, x in ORES:
        deep = ore.replace("create:", "create:deepslate_") if ore.startswith("create:") else f"deepslate_{ore}"
        commands += [f"setblock {x} {GROUND + 7} 32 {ns(ore)}", f"setblock {x + 1} {GROUND + 7} 32 {ns(ore)}",
                     f"setblock {x} {GROUND + 6} 32 {ns(ore)}", f"setblock {x + 2} {GROUND + 2} 32 {ns(deep)}",
                     f"setblock {x + 2} {GROUND + 3} 32 {ns(deep)}"]
    # Trees, the pool and the path.
    commands += [f"fill -22 {GROUND + 1} 5 -22 {GROUND + 5} 5 minecraft:oak_log",
                 f"fill -24 {GROUND + 4} 3 -20 {GROUND + 6} 7 minecraft:oak_leaves[persistent=true] keep",
                 f"fill -23 {GROUND + 7} 4 -21 {GROUND + 7} 6 minecraft:oak_leaves[persistent=true] keep",
                 f"fill -15 {GROUND + 1} 8 -15 {GROUND + 6} 8 minecraft:birch_log",
                 f"fill -17 {GROUND + 5} 6 -13 {GROUND + 7} 10 minecraft:birch_leaves[persistent=true] keep",
                 f"fill 12 {GROUND - 1} 1 18 {GROUND - 1} 8 minecraft:sand",
                 f"fill 12 {GROUND} 1 18 {GROUND} 8 minecraft:water",
                 f"fill -1 {GROUND} -10 1 {GROUND} 1 minecraft:dirt_path"]
    # The workshop: x -6..6, z 2..10, walls y -60..-56, copper roof at -55.
    f = GROUND + 1
    commands += [f"fill -6 {GROUND} 2 6 {GROUND} 10 minecraft:spruce_planks",
                 f"fill -6 {f} 10 6 {f + 4} 10 minecraft:stone_bricks",
                 f"fill -6 {f} 2 -6 {f + 4} 10 minecraft:stone_bricks",
                 f"fill 6 {f} 2 6 {f + 4} 10 minecraft:stone_bricks",
                 f"fill -6 {f} 2 -3 {f + 4} 2 minecraft:stone_bricks",
                 f"fill 3 {f} 2 6 {f + 4} 2 minecraft:stone_bricks",
                 f"fill -2 {f + 3} 2 2 {f + 4} 2 minecraft:stripped_oak_log[axis=x]",
                 f"fill -7 {f + 5} 1 7 {f + 5} 11 minecraft:waxed_cut_copper",
                 f"fill -7 {f + 5} 1 7 {f + 5} 1 minecraft:waxed_weathered_cut_copper",
                 f"fill -4 {f + 1} 10 -2 {f + 2} 10 minecraft:glass_pane",
                 f"fill 2 {f + 1} 10 4 {f + 2} 10 minecraft:glass",
                 f"setblock -5 {f + 1} 2 minecraft:glass_pane", f"setblock -5 {f + 2} 2 minecraft:glass_pane",
                 f"setblock 5 {f + 1} 2 minecraft:glass", f"setblock 5 {f + 2} 2 minecraft:glass",
                 f"setblock -4 {f} 2 minecraft:oak_door[facing=north,half=lower]",
                 f"setblock -4 {f + 1} 2 minecraft:oak_door[facing=north,half=upper]",
                 f"setblock 4 {f} 2 create:andesite_door[facing=north,half=lower]",
                 f"setblock 4 {f + 1} 2 create:andesite_door[facing=north,half=upper]"]
    # Casings set into the west wall, facing the room.
    for z, casing in zip(range(4, 9), ["andesite_casing", "brass_casing", "copper_casing", "railway_casing",
                                       "shadow_steel_casing"]):
        commands.append(f"setblock -6 {f + 2} {z} create:{casing}")
    # Two running Create chains at the back: motor, shaft, gearbox, press over a basin; motor, shaft, cog, mixer.
    commands += [f"setblock -2 {f} 8 create:creative_motor[facing=up]",
                 f"setblock -2 {f + 1} 8 create:shaft[axis=y]",
                 f"setblock -2 {f + 2} 8 create:gearbox[axis=z]",
                 f"setblock -3 {f + 2} 8 create:mechanical_press[facing=east]",
                 f"setblock -3 {f} 8 create:basin",
                 f"setblock 1 {f} 8 create:creative_motor[facing=up]",
                 f"setblock 1 {f + 1} 8 create:shaft[axis=y]",
                 f"setblock 1 {f + 2} 8 create:cogwheel[axis=y]",
                 f"setblock 2 {f + 2} 8 create:mechanical_mixer",
                 f"setblock 2 {f} 8 create:basin",
                 f"setblock 0 {f + 2} 7 create:large_cogwheel[axis=y]",
                 f"setblock 4 {f} 9 create:fluid_tank", f"setblock 4 {f + 1} 9 create:fluid_tank",
                 f"setblock -4 {f} 9 create:depot", f"setblock 3 {f} 6 create:millstone"]
    # Storage tiers along the west wall, machines along the east wall.
    for z, tier in zip(range(3, 8), ["copper", "iron", "gold", "diamond", "netherite"]):
        commands.append(f"setblock -5 {f} {z} coppermine:{tier}_chest[facing=east]")
        commands.append(f"setblock -5 {f + 1} {z} coppermine:{tier}_barrel[facing=east]")
    for z, machine in zip((4, 6, 8), ["integrated_kiln", "cobbleforge", "sawbench"]):
        commands.append(f"setblock 5 {f} {z} coppermine:{machine}")
    # Light, tools on the back wall and a villager facing the cameras.
    commands += [f"setblock 0 {f + 4} 5 minecraft:lantern[hanging=true]",
                 f"setblock -3 {f + 4} 5 minecraft:lantern[hanging=true]",
                 f"setblock 3 {f + 4} 5 minecraft:lantern[hanging=true]",
                 f"setblock 0 {f + 2} 9 minecraft:wall_torch[facing=north]",
                 f"setblock -5 {f + 3} 9 minecraft:wall_torch[facing=north]",
                 f"setblock 5 {f + 3} 9 minecraft:wall_torch[facing=north]"]
    for x, item in ((-1, "minecraft:iron_pickaxe"), (0, "create:wrench"), (1, "coppermine:omni_tool")):
        commands.append(f'summon minecraft:item_frame {x} {f + 3} 9 {{Facing:2b,Fixed:1b,'
                        f'Item:{{id:"{item}",count:1}}}}')
    commands.append(f'summon minecraft:villager 1.5 {f} 4.5 {{NoAI:1b,Silent:1b,PersistenceRequired:1b,'
                    f'Rotation:[180f,0f],VillagerData:{{profession:"minecraft:toolsmith",level:3,'
                    f'type:"minecraft:plains"}}}}')
    commands.append(f'summon minecraft:iron_golem 8.5 {f} -2.5 {{NoAI:1b,Silent:1b,PersistenceRequired:1b,'
                    f'Rotation:[160f,0f]}}')
    return commands


def shots():
    """Name, camera (x, y, z, yaw, pitch) and time of day for every capture."""
    noon = [("wide", (0.5, -53, -15, 0, 18)), ("workshop", (0.5, -57.5, -7, 0, 12)),
            ("interior", (0.5, -58.4, 3.2, 0, 18)), ("assembly", (-0.5, -58.6, 5.2, 0, 22)),
            ("doors", (0, -58.8, -2.5, 0, 6)), ("storage", (-2.2, -58.6, 5, 90, 28)),
            ("machines", (2.6, -58.6, 6, -90, 28)), ("villager", (1.5, -58.4, 2.2, 0, 26)),
            ("wall-stone", (-12, -56.6, 26, 0, 0)), ("wall-deepslate", (10, -59.2, 27, 0, 0)),
            ("aerial", (0.5, -36, -12, 0, 52))]
    floors = [(f"floor-{block.split(':')[-1]}", (x + 4, -54.5, z + 4, 0, 90))
              for row, z in ((NATURAL, 13), (BUILT, 22)) for block, x in zip(row, PATCH_X)]
    night = [(f"night-{name}", camera) for name, camera in noon if name in ("wide", "workshop", "interior", "assembly")]
    return [(n, c, 6000) for n, c in noon + floors] + [(n, c, 18000) for n, c in night]


def capture(session, only=None):
    session.act("camera", "command", "gamemode spectator")
    session.act("camera", "raw-key", "key.keyboard.f1", "click")
    hour = None
    settle_first = 120
    for name, (x, y, z, yaw, pitch), time_of_day in shots():
        if only and name not in only:
            continue
        if time_of_day != hour:
            session.act("camera", "command", f"time set {time_of_day}")
            hour = time_of_day
        session.act("camera", "command", f"tp @s {x} {y} {z} {yaw} {pitch}")
        session.frame(name, settle_first)
        settle_first = 30
    session.act("camera", "command", "time set 6000")
    # F1 was pressed once to hide the HUD; press it once more so every run leaves the HUD as it found it.
    session.act("hotbar", "raw-key", "key.keyboard.f1", "click")
    if not only or "hotbar" in only:
        session.act("hotbar", "command", "gamemode creative")
        session.act("hotbar", "command", "tp @s 0.5 -60 -5 0 -10")
        session.frame("hotbar", 30)
    if only and "title" in only:
        # The title screen's panorama: leave the world, let the menu settle, and frame it. Run it last.
        quit_to_title(session)
        time.sleep(4)
        session.frame("title", 30)
    session.act("done", "release-all")


def contact(evidence, width=320):
    """Every shot, scaled to WIDTH and labelled, on one sheet."""
    from PIL import Image, ImageDraw
    evidence = Path(evidence)
    names = [name for name, _, _ in shots()] + ["hotbar", "title"]
    frames = [(name, Image.open(evidence / f"{name}.png").convert("RGB")) for name in names
              if (evidence / f"{name}.png").is_file()]
    if not frames:
        return None
    height = round(frames[0][1].height * width / frames[0][1].width)
    columns = 5
    rows = (len(frames) + columns - 1) // columns
    sheet = Image.new("RGB", (columns * (width + 6) + 6, rows * (height + 22) + 6), (24, 24, 26))
    draw = ImageDraw.Draw(sheet)
    for index, (name, frame) in enumerate(frames):
        x, y = 6 + (index % columns) * (width + 6), 6 + (index // columns) * (height + 22)
        sheet.paste(frame.resize((width, height)), (x, y))
        draw.text((x + 2, y + height + 4), name, fill=(235, 235, 235))
    sheet.save(evidence / "contact.png")
    return evidence / "contact.png"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--build", action="store_true", help="make a Creative Superflat world and build the scene")
    parser.add_argument("--only", nargs="+", help="capture only these shots")
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    if args.build:
        session.create_world("504")
        for command in scene():
            session.act("setup", "command", command)
            time.sleep(0.15)
        session.act("setup", "command", "tp @s 0.5 -60 -8 0 0")
        # The hotbar is filled once, here, so its advancement and quest toasts are gone before any capture.
        for slot, item in enumerate(HOTBAR):
            session.act("setup", "command", f"item replace entity @s hotbar.{slot} with {item}")
        time.sleep(25)
    else:
        join_latest(session)
        time.sleep(3)
    capture(session, args.only)
    try:
        contact(args.evidence)
    except ImportError:
        print("Pillow is not installed: skipped contact.png")
    print("scenario complete")


if __name__ == "__main__":
    main()
