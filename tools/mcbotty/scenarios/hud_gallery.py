"""#504: the HUD, boss bars, toasts, menus and sign editors Copper & Canvas builds, for interface phase 2 (Dec 26).

python scenarios/hud_gallery.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Joins the most recently played world in survival with a shield in the offhand and shoots the HUD: seven boss bars
in two groups (every colour, plain and notched), hearts poisoned with absorption, withered, frozen in powder snow,
the hunger effect's drumsticks, air bubbles bursting under water, and a horse's hearts and jump bar, held and
charging. Then an advancement toast and a recipe toast, an oak and a crimson hanging sign's editor, the controls
list and, back at the title screen, the world list. Every block it places is set back to air and every creature it
summons is tagged cc_gallery and removed. The toasts need an advancement and a recipe newly given, so it takes
minecraft:story/iron_tools and the lantern's recipe away first and leaves them given: a QA world's progress.
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402
from screen_gallery import TAG, close, command  # noqa: E402

BARS = (("pink", "progress", 80), ("blue", "notched_6", 60), ("red", "notched_10", 45), ("green", "notched_12", 70),
        ("yellow", "notched_20", 90), ("purple", "progress", 35), ("white", "notched_10", 100))


def boss_bars(session, group, name):
    for colour, style, value in group:
        command(session, f'bossbar add cc:{colour} "{colour.title()} {style}"', f"bossbar set cc:{colour} color {colour}",
                f"bossbar set cc:{colour} style {style}", f"bossbar set cc:{colour} value {value}",
                f"bossbar set cc:{colour} players @a")
    time.sleep(0.8)
    session.frame(name, 2)
    command(session, *(f"bossbar remove cc:{colour}" for colour, _, _ in group))


def effect_shot(session, name, effects, wait=2.0, damage=0):
    command(session, *(f"effect give @s minecraft:{effect}" for effect in effects))
    if damage:
        command(session, f"damage @s {damage} minecraft:generic")
    time.sleep(wait)
    session.frame(name, 2)
    command(session, "effect clear @s", "effect give @s minecraft:instant_health 1 10 true")
    time.sleep(1.0)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    close(session)
    command(session, "gamemode survival", "time set 6000", "weather clear", "effect clear @s", "clear @s",
            "effect give @s minecraft:instant_health 1 10 true", "effect give @s minecraft:saturation 2 10 true",
            "item replace entity @s hotbar.0 with minecraft:iron_pickaxe",
            "item replace entity @s weapon.offhand with minecraft:shield", "xp set @s 30 levels", "tp @s ~ ~ ~ 0 0")
    time.sleep(1.0)
    session.frame("hud", 2)
    boss_bars(session, BARS[:5], "boss-bars")
    boss_bars(session, BARS[5:], "boss-bars-2")
    effect_shot(session, "hud-poisoned", ("poison 30 0", "absorption 30 1"), damage=5)
    effect_shot(session, "hud-withered", ("wither 30 0",), damage=5)
    effect_shot(session, "hud-hunger", ("hunger 30 120",), wait=4.0)
    command(session, "effect give @s minecraft:saturation 2 10 true")
    command(session, "setblock ~ ~ ~ minecraft:powder_snow", "setblock ~ ~1 ~ minecraft:powder_snow")
    time.sleep(8.5)  # a player is fully frozen after 140 ticks in powder snow
    session.frame("hud-frozen", 0)
    command(session, "setblock ~ ~1 ~ minecraft:air", "setblock ~ ~ ~ minecraft:air",
            "effect give @s minecraft:instant_health 1 10 true")
    time.sleep(2.0)
    command(session, "setblock ~ ~ ~ minecraft:water", "setblock ~ ~1 ~ minecraft:water")
    time.sleep(4.0)
    session.frame("hud-air", 0)
    command(session, "setblock ~ ~1 ~ minecraft:air", "setblock ~ ~ ~ minecraft:air")
    time.sleep(1.5)
    command(session, "tp @s ~ ~ ~ 0 12", 'summon minecraft:horse ~ ~ ~2 {Tame:1b,Silent:1b,Tags:["%s"],'
                                         'SaddleItem:{id:"minecraft:saddle",count:1}}' % TAG)
    time.sleep(1.0)
    command(session, f"ride @s mount @e[tag={TAG},limit=1,sort=nearest]")
    time.sleep(1.5)
    session.frame("hud-horse", 2)
    session.act("jump", "key", "key.jump", "down")
    try:
        time.sleep(0.6)
        session.frame("hud-horse-jump", 0)
    finally:
        session.act("jump", "key", "key.jump", "up")
    time.sleep(1.5)
    command(session, "ride @s dismount", f"kill @e[tag={TAG}]")
    time.sleep(1.0)
    command(session, "advancement revoke @s only minecraft:story/iron_tools", "advancement grant @s only minecraft:story/iron_tools")
    time.sleep(1.2)
    session.frame("toast-advancement", 2)
    time.sleep(6.0)
    command(session, "recipe take @s minecraft:lantern", "recipe give @s minecraft:lantern")
    time.sleep(1.2)
    session.frame("toast-recipe", 2)
    time.sleep(5.0)
    for wood in ("oak", "crimson"):
        command(session, "tp @s ~ ~ ~ 0 0", f"setblock ~ ~1 ~2 minecraft:{wood}_hanging_sign[rotation=8] replace")
        time.sleep(0.8)
        session.act("sign", "key", "key.use", "click")
        time.sleep(1.2)
        session.frame(f"sign-{wood}", 0)
        close(session)
        command(session, "setblock ~ ~1 ~2 minecraft:air replace")
    session.act("pause", "raw-key", "key.keyboard.escape", "click")
    time.sleep(1.2)
    session.click("options", "Options")
    time.sleep(1.0)
    session.click("controls", "Controls")
    time.sleep(1.2)
    session.frame("controls-list", 0)  # in 1.21.1 the controls screen is itself a list over the menu's list background
    close(session)
    session.act("pause", "raw-key", "key.keyboard.escape", "click")
    time.sleep(1.2)
    session.click("quit", "Save and Quit")
    session.wait_for("title", lambda s: (s["screen"].get("class") or "").endswith("TitleScreen"), timeout=120)
    time.sleep(2.0)
    session.click("worlds", "Singleplayer")
    time.sleep(2.0)
    session.frame("world-list", 0)
    close(session)
    session.act("done", "release-all")
    print("scenario complete")


if __name__ == "__main__":
    main()
