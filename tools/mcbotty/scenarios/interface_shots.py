"""#504: the Copper & Canvas interface in a client, for the interface pilot.

python scenarios/interface_shots.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Joins the most recently played world and plays in survival. It shoots:
  hud        the hotbar with items, the selection frame, hearts with a half heart, hunger, armour and the
             experience bar
  inventory  the player's inventory screen
  furnace    a burning furnace smelting raw iron, with its flame and arrow drawn
  chest      a chest's screen, which the game draws in two parts
  crafting   a crafting table's screen
  chat       a chat line in the pack's font: accented, Cyrillic and Greek letters, digits and descenders
  pause      the pause menu's buttons, then the same with the mouse over one
Each block is placed two blocks in front of the player and looked at; nothing else in the world is changed.
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402


def command(session, *texts):
    for text in texts:
        session.act("cmd", "command", text)
        time.sleep(0.35)


def close(session):
    for _ in range(3):
        if not session.screen_class():
            return
        session.act("close", "raw-key", "key.keyboard.escape", "click")
        time.sleep(0.6)


def open_block(session, name, block, settle=2.0):
    """Place BLOCK two blocks in front, look at it, open it and shoot NAME."""
    command(session, "tp @s ~ ~ ~ 0 35", f"setblock ~ ~ ~2 {block} replace")
    time.sleep(0.8)
    session.act("open", "key", "key.use", "click")
    time.sleep(settle)
    session.frame(name, 2)
    close(session)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    command(session, "gamemode survival", "time set 6000", "weather clear", "effect clear @s", "clear @s",
            "item replace entity @s armor.chest with minecraft:iron_chestplate",
            "item replace entity @s armor.head with minecraft:leather_helmet",
            "item replace entity @s hotbar.0 with minecraft:iron_pickaxe",
            "item replace entity @s hotbar.1 with minecraft:torch 32",
            "item replace entity @s hotbar.2 with minecraft:bread 12",
            "item replace entity @s hotbar.4 with minecraft:oak_planks 64",
            "item replace entity @s inventory.0 with minecraft:copper_ingot 20",
            "item replace entity @s inventory.10 with minecraft:raw_iron 9",
            "xp set @s 12 levels", "xp set @s 30 points",
            # full health first: health carries over between runs, and the damage once killed the player
            "effect give @s minecraft:instant_health 1 10 true", "damage @s 5 minecraft:generic",
            "effect give @s minecraft:hunger 4 120 true")
    session.act("hud", "key", "key.hotbar.2", "click")
    time.sleep(5)
    command(session, "effect clear @s", "tp @s ~ ~ ~ 0 10")
    time.sleep(1)
    session.frame("hud", 2)
    session.act("inventory", "key", "key.inventory", "click")
    time.sleep(1.5)
    session.frame("inventory", 2)
    close(session)
    open_block(session, "furnace", 'minecraft:furnace[facing=north]{Items:[{Slot:0b,id:"minecraft:raw_iron",count:16},'
                                   '{Slot:1b,id:"minecraft:coal",count:8}]}', settle=4.0)
    open_block(session, "chest", 'minecraft:chest[facing=north]{Items:[{Slot:0b,id:"minecraft:copper_block",count:12},'
                                 '{Slot:13b,id:"minecraft:apple",count:5}]}')
    open_block(session, "crafting", "minecraft:crafting_table")
    command(session, 'tellraw @s {"text":"Copper & Canvas: Sphinx of black quartz, judge my vow. '
                     '\\u00c9\\u00e9 \\u00c0\\u00c7 \\u0150\\u0151 \\u0416\\u0436 \\u03a9\\u03c9 0123456789 gjpqy"}')
    time.sleep(1)
    session.frame("chat", 2)
    command(session, "setblock ~ ~ ~2 minecraft:air replace")
    session.act("pause", "raw-key", "key.keyboard.escape", "click")
    time.sleep(1.5)
    session.frame("pause", 0)  # the game is paused: no ticks to wait on
    screen = session.screen()
    width, height = screen.get("gui_width", 640), screen.get("gui_height", 360)
    session.act("hover", "mouse", "move", "--x", width // 2, "--y", height // 4 + 10)  # on Back to Game
    time.sleep(0.8)
    session.frame("pause-hover", 0)
    close(session)
    session.act("done", "release-all")
    print("scenario complete")


if __name__ == "__main__":
    main()
