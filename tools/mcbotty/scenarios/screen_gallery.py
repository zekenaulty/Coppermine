"""#504: every screen Copper & Canvas builds, for interface phase 1 (Dec 26).

python scenarios/screen_gallery.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Joins the most recently played world and, in survival, opens each of these two blocks in front of the player and
shoots it: anvil, beacon, brewing stand (fuelled and brewing), cartography table, crafter, enchanting table,
grindstone, loom, smithing table, stonecutter and a chest (Inventory Tweaks' sort buttons). Then a villager's trades
(one out of stock), a chested donkey's inventory, the inventory with an effect, the recipe book, Curios's slots,
the advancements and the options screens. In creative it shoots the creative inventory's item, search and inventory
tabs, and the gamemode switcher. Every block it places is set back to air and every creature it summons is tagged
cc_gallery and removed. This changes inventory, effects and XP. Use a new disposable fixture.
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402

TAG = "cc_gallery"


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


def gui(session):
    screen = session.screen()
    return screen.get("gui_width", 640), screen.get("gui_height", 360)


def open_block(session, name, block, settle=1.5, setup=()):
    """Place BLOCK two blocks in front, run SETUP (chat commands stop at 256 characters, so long contents go in
    separately), look at it, open it, shoot NAME, close it and set the block back to air."""
    command(session, "tp @s ~ ~ ~ 0 35", f"setblock ~ ~ ~2 {block} replace", *setup)
    time.sleep(0.8)
    session.act("open", "key", "key.use", "click")
    time.sleep(settle)
    session.frame(name, 2)
    close(session)
    command(session, "setblock ~ ~ ~2 minecraft:air replace")


def open_creature(session, name, summon, settle=1.5, ride=False, setup=()):
    """Summon a creature two blocks in front (tagged), run SETUP, open it by using it or riding it, shoot NAME and
    remove it."""
    command(session, "tp @s ~ ~ ~ 0 12", f"summon {summon}", *setup)
    time.sleep(1.0)
    if ride:
        command(session, f"ride @s mount @e[tag={TAG},limit=1,sort=nearest]")
        time.sleep(0.8)
        session.act("open", "key", "key.inventory", "click")
    else:
        session.act("open", "key", "key.use", "click")
    time.sleep(settle)
    session.frame(name, 2)
    close(session)
    if ride:
        command(session, "ride @s dismount")
    command(session, f"kill @e[tag={TAG}]")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    close(session)  # a screen an earlier run left open
    command(session, "gamemode survival", "time set 6000", "weather clear", "effect clear @s", "clear @s",
            "effect give @s minecraft:instant_health 1 10 true",
            "item replace entity @s hotbar.0 with minecraft:iron_pickaxe",
            "item replace entity @s inventory.0 with minecraft:copper_ingot 20",
            "xp set @s 30 levels")
    open_block(session, "anvil", "minecraft:anvil[facing=north]")
    open_block(session, "beacon", "minecraft:beacon")
    open_block(session, "brewing", "minecraft:brewing_stand", settle=3.0, setup=(
        'item replace block ~ ~ ~2 container.0 with minecraft:potion[potion_contents={potion:"minecraft:water"}]',
        "item replace block ~ ~ ~2 container.3 with minecraft:nether_wart 4",
        "item replace block ~ ~ ~2 container.4 with minecraft:blaze_powder 8",
        "data merge block ~ ~ ~2 {Fuel:12b,BrewTime:240s}"))
    open_block(session, "cartography", "minecraft:cartography_table")
    open_block(session, "crafter", "minecraft:crafter")
    open_block(session, "enchanting", "minecraft:enchanting_table")
    open_block(session, "grindstone", "minecraft:grindstone[face=floor,facing=north]")
    open_block(session, "loom", "minecraft:loom[facing=north]")
    open_block(session, "smithing", "minecraft:smithing_table")
    open_block(session, "stonecutter", "minecraft:stonecutter[facing=north]")
    open_block(session, "chest-sort", 'minecraft:chest[facing=north]{Items:[{Slot:0b,id:"minecraft:copper_block",'
                                      'count:12},{Slot:26b,id:"minecraft:apple",count:5}]}')
    villager = f"@e[tag={TAG},limit=1]"
    open_creature(session, "villager", 'minecraft:villager ~ ~ ~2 {NoAI:1b,Silent:1b,Tags:["%s"],Xp:20,'
                                       'VillagerData:{profession:"minecraft:librarian",level:2,type:"minecraft:plains"}}'
                                       % TAG, setup=(
        f'data modify entity {villager} Offers set value {{Recipes:[{{buy:{{id:"minecraft:emerald",count:5}},'
        f'sell:{{id:"minecraft:bookshelf",count:1}},maxUses:12,xp:5}}]}}',
        f'data modify entity {villager} Offers.Recipes append value {{buy:{{id:"minecraft:paper",count:24}},'
        f'sell:{{id:"minecraft:emerald",count:1}},maxUses:16,uses:16,xp:2}}'))
    open_creature(session, "donkey", 'minecraft:donkey ~ ~ ~2 {NoAI:1b,Silent:1b,Tame:1b,ChestedHorse:1b,Tags:["%s"],'
                                     'SaddleItem:{id:"minecraft:saddle",count:1}}' % TAG, ride=True)
    session.act("curios", "key", "key.curios.open.desc", "click")
    time.sleep(1.5)
    session.frame("curios", 2)
    close(session)
    command(session, "effect give @s minecraft:speed 120 1", "effect give @s minecraft:night_vision 120 0 true")
    session.act("inventory", "key", "key.inventory", "click")
    time.sleep(1.5)
    session.frame("inventory-effects", 2)
    width, height = gui(session)
    session.act("book", "mouse", "click", "--x", (width - 176) // 2 + 114, "--y", height // 2 - 13)
    time.sleep(1.2)
    session.frame("recipe-book", 2)
    # the book stays open on later screens until it is closed: its button moves right with the inventory
    session.act("book", "mouse", "click", "--x", 177 + (width - 376) // 2 + 114, "--y", height // 2 - 13)
    time.sleep(0.8)
    session.frame("recipe-book-closed", 2)
    close(session)
    command(session, "effect clear @s")
    session.act("advancements", "key", "key.advancements", "click")
    time.sleep(2.0)
    session.frame("advancements", 0)  # it pauses a single-player game
    close(session)
    command(session, "gamemode creative")
    session.act("creative", "key", "key.inventory", "click")
    time.sleep(1.5)
    session.frame("creative", 0)
    width, height = gui(session)
    left, top = (width - 195) // 2, (height - 136) // 2
    session.act("search", "mouse", "click", "--x", left + 195 - 14, "--y", top - 14)
    time.sleep(1.0)
    session.frame("creative-search", 0)
    session.act("creative-inventory", "mouse", "click", "--x", left + 195 - 14, "--y", top + 136 + 14)
    time.sleep(1.0)
    session.frame("creative-inventory", 0)
    close(session)
    session.act("switcher", "raw-key", "key.keyboard.f3", "down")
    try:
        session.act("switcher", "raw-key", "key.keyboard.f4", "click")
        time.sleep(0.8)
        session.frame("gamemode-switcher", 0)
    finally:
        session.act("switcher", "raw-key", "key.keyboard.f3", "up")  # it switches back to survival, the last mode
    time.sleep(0.8)
    command(session, "gamemode survival")
    session.act("pause", "raw-key", "key.keyboard.escape", "click")
    time.sleep(1.2)
    session.click("options", "Options")
    time.sleep(1.2)
    session.frame("options", 0)
    session.click("video", "Video Settings")
    time.sleep(1.2)
    session.frame("video-settings", 0)
    close(session)
    session.act("done", "release-all")
    print("scenario complete")


if __name__ == "__main__":
    main()
