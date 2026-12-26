"""#504: the other mods' interfaces Copper & Canvas restyles, for interface phase 4 (Dec 26).

python scenarios/mods_gallery.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Joins the most recently played world. In creative it opens the inventory with JEI's ingredient list beside it
(jei-list), opens a crafting table and clicks JEI's area over its arrow for the crafting recipes (jei-recipe, then
the next category, jei-recipe-2, with a page button under the cursor), opens FTB Quests' book (quests-book) and a quest in it
(quests-card), opens Create's filter and attribute filter from the hand (create-filter, create-attribute-filter)
and a brown toolbox (create-toolbox), and looks at a furnace two blocks away with no screen open for Jade's tooltip
(jade). The blocks are set back to air and the hotbar cleared; nothing else in the world is changed.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402
from quest_glance_cards import close as close_book  # noqa: E402
from seal_hint import close  # noqa: E402

CARD = "06C55C232E71B4FD"  # quarryworks.carbon_sample, a quest with a long card


def shoot(session, step, name):
    """Frame NAME with the cursor in the corner, if a screen opened (a mouse move with none open turns the camera)."""
    if session.screen_class():
        session.act(step, "mouse", "move", "--x", 4, "--y", 4)
        time.sleep(0.4)
    session.frame(name, 2)


def command(session, *texts):
    for text in texts:
        session.act("cmd", "command", text)
        time.sleep(0.35)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    for _ in range(3):
        if session.screen_class():
            close(session)
    report = {}
    command(session, "gamemode creative", "time set noon", "weather clear", "clear @s",
            "item replace entity @s hotbar.0 with minecraft:crafting_table")
    session.act("list", "key", "key.inventory", "click")
    time.sleep(1.2)
    report["inventory"] = session.screen_class().split(".")[-1]
    session.act("list", "mouse", "move", "--x", 4, "--y", 4)
    time.sleep(0.5)
    session.frame("jei-list", 2)
    close(session)
    command(session, "gamemode survival", "tp @s ~ ~ ~ 0 35", "setblock ~ ~ ~2 minecraft:crafting_table replace")
    time.sleep(1.0)
    session.act("recipe", "key", "key.hotbar.2", "click")
    session.act("recipe", "key", "key.use", "click")
    time.sleep(1.2)
    screen = session.screen()
    # JEI's click area over the crafting table's arrow opens its crafting recipes (JEI reads the click's position;
    # McBotty's cursor isn't the game's own, so hovering an item and pressing R doesn't reach JEI).
    left = (screen.get("gui_width", 640) - 176) // 2
    top = (screen.get("gui_height", 360) - 166) // 2
    session.act("recipe", "mouse", "click", "--x", left + 100, "--y", top + 43)
    time.sleep(1.5)
    report["recipe"] = session.screen_class().split(".")[-1]
    session.act("recipe", "mouse", "move", "--x", 4, "--y", 4)
    time.sleep(0.5)
    session.frame("jei-recipe", 2)
    session.act("recipe", "raw-key", "key.keyboard.left.shift", "down")
    session.act("recipe", "raw-key", "key.keyboard.page.down", "click")
    session.act("recipe", "raw-key", "key.keyboard.left.shift", "up")
    time.sleep(0.8)
    buttons = [w for w in session.widgets() if w.get("width", 0) <= 14 and w.get("height", 0) <= 14]
    if buttons:  # a page arrow, lit under the cursor
        b = buttons[0]
        session.act("recipe", "mouse", "move", "--x", b["x"] + b["width"] // 2, "--y", b["y"] + b["height"] // 2)
        time.sleep(0.6)
    session.frame("jei-recipe-2", 2)
    for _ in range(3):
        if session.screen_class():
            close(session)
    command(session, "setblock ~ ~ ~2 minecraft:air replace")
    command(session, "ftbquests open_book")
    time.sleep(2.0)
    report["book"] = session.screen_class().split(".")[-1]
    session.frame("quests-book", 3)
    close_book(session)
    command(session, f"ftbquests open_book {CARD}")
    time.sleep(2.0)
    session.frame("quests-card", 3)
    close_book(session)
    for _ in range(3):
        if session.screen_class():
            close(session)
    command(session, "item replace entity @s hotbar.0 with create:filter", "tp @s ~ ~ ~ 0 -60")
    session.act("filter", "key", "key.hotbar.1", "click")
    time.sleep(0.6)
    session.act("filter", "key", "key.use", "click")
    time.sleep(1.5)
    report["filter"] = session.screen_class().split(".")[-1]
    shoot(session, "filter", "create-filter")
    close(session)
    command(session, "item replace entity @s hotbar.0 with create:attribute_filter")
    time.sleep(0.6)
    session.act("filter", "key", "key.use", "click")
    time.sleep(1.5)
    shoot(session, "filter", "create-attribute-filter")
    close(session)
    command(session, "clear @s", "tp @s ~ ~ ~ 0 35", "setblock ~ ~ ~2 create:brown_toolbox replace")
    time.sleep(1.0)
    session.act("toolbox", "key", "key.use", "click")
    time.sleep(1.5)
    report["toolbox"] = session.screen_class().split(".")[-1]
    shoot(session, "toolbox", "create-toolbox")
    close(session)
    command(session, "setblock ~ ~ ~2 minecraft:air replace")
    command(session, "tp @s ~ ~ ~ 0 35", "setblock ~ ~ ~2 minecraft:furnace replace")
    time.sleep(1.5)
    session.frame("jade", 2)
    command(session, "setblock ~ ~ ~2 minecraft:air replace", "clear @s", "gamemode creative")
    session.act("done", "release-all")
    Path(args.evidence, "report.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    print("RESULT", json.dumps(report))


if __name__ == "__main__":
    main()
