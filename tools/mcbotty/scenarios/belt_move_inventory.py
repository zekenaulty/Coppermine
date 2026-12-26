"""#483. Press To Belt on E and at a placed Project Table, with JEI installed.

python tools/mcbotty/scenarios/belt_move_inventory.py --game-dir runs/qa-client-NAME --evidence DIR
Run at GUI scales 2 and 3 (1280x720). Start at title for a fresh Superflat, or give --server PORT for a
disposable flat loopback server with operator rights. --compact-window also tries 854x480 after the first
transfer, only on a dedicated Xvfb display with one client at scale 2. Never use a played save.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from belt_reach import command, inventory_key, named, overlaps, shown  # noqa: E402
from belt_store_all import point  # noqa: E402
from belt_store_cases import VARIANT, hover  # noqa: E402
from belt_store_views import FILLERS, drawer, page_wheel, press, shown as visible_stock  # noqa: E402
from project_find_memory import AIM, T, close, open_table  # noqa: E402
from storage_kit_repaint import rejoin  # noqa: E402

# The bridge caps drawer previews at a stack. Keep every cell below that so every count is checkable.
FIRST = {i: (item, 1) for i, item in enumerate(FILLERS)} | {26: ("oak_log", 44)}
SECOND = FIRST | {26: ("oak_log", 54), 27: ("oak_log", 4), 28: ("birch_log", 7)}
ARMOR = ("iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots")


def check(session, rows, step, bag, stock, placed=False):
    player = session.state()["player"]
    inventory = {s["slot"]: (s["id"].split(":")[1], s["count"]) for s in player["inventory"] if not s["empty"]}
    main = {i - 9: item for i, item in inventory.items() if i >= 9}
    hotbar = [inventory.get(i) for i in range(9)]
    armor = [(s["id"], s["damage"]) for s in player["armor"]]
    offhand = (player["offhand"]["id"], player["offhand"]["count"])
    cells = drawer(session)
    grid = {s["menu_index"]: (s["item"]["id"], s["item"]["count"]) for s in session.screen()["slots"]
            if 1 <= s["menu_index"] <= 9 and not s["item"]["empty"]}
    row = rows[step] = dict(main=main, hotbar=hotbar, selected=player["selected_slot"], armor=armor,
                            offhand=offhand, drawer=cells, grid=grid, placed=placed)
    row["pass"] = (main == bag and cells == stock and grid == ({1: ("minecraft:stone", 3)} if placed else {})
                   and hotbar == [("glass", i + 1) for i in range(9)] and player["selected_slot"] == 6
                   and armor == [("minecraft:" + item, 0) for item in ARMOR] and offhand == ("minecraft:torch", 11))
    if not row["pass"]:
        raise SystemExit(f"{step} failed: {row}")
    if not placed:
        row["bag_belt_hotbar"] = sum(count for _, count in [*main.values(), *cells.values(), *hotbar])
    print(step, "PASS", row.get("bag_belt_hotbar", "placed"))


def button(session, rows, step, active=True):
    session.act(step, "settle", 3)
    w = named(session, "To Belt")
    if not w or w["active"] != active:
        raise SystemExit(f"{step}: expected To Belt enabled={active}, got {w} on {session.screen_class()}")
    collisions = [pair for pair in overlaps(shown(session)) if "To Belt" in pair]
    screen = session.screen()
    rows[step + "_button"] = {**{k: w[k] for k in ("x", "y", "width", "height", "active")}, "overlaps": collisions,
                              "gui": [screen["gui_width"], screen["gui_height"]]}
    x, y = w["x"] + w["width"] // 2, w["y"] + w["height"] // 2
    hover(session, x, y, step + "-hover")
    if collisions:
        raise SystemExit(f"{step}: overlapping buttons {collisions}")
    session.press(step, x, y)
    session.act(step, "mouse", "move", "--x", 4, "--y", 4)
    session.frame(step + "-after", 6)


def run(session, rows, server, compact):
    command(session, "difficulty peaceful", "gamerule doMobSpawning false", "gamerule sendCommandFeedback false",
            AIM, "gamemode survival", "clear @s", "curios clear @s", f"setblock {T} minecraft:air",
            f"setblock {T} coppermine:project_table")
    open_table(session)
    button(session, rows, "no-belt", False)
    close(session)
    command(session, "curios replace belt 0 @s with coppermine:work_belt[minecraft:custom_data={BeltFormat:1,Pages:2,BeltTable:{}}]",
            "item replace entity @s weapon.offhand with torch 11",
            *(f"item replace entity @s armor.{slot} with {item}" for slot, item in zip(("head", "chest", "legs", "feet"), ARMOR)),
            *(f"item replace entity @s hotbar.{i} with glass {i + 1}" for i in range(9)),
            *(f"item replace entity @s inventory.{i} with {item} {n}" for i, (item, n) in FIRST.items()))
    session.act("select", "key", "key.hotbar.7", "click")
    time.sleep(0.5)
    inventory_key(session)
    for label in ("Filters", "Reset", "Done"):
        press(session, "reset", label)
    check(session, rows, "before", FIRST, {})
    session.frame("before")
    # With a carried stack only the neighbouring + Belt action is available. Try the disabled button anyway.
    cell = point(session, 37)
    session.press("carry", *cell)
    session.act("carry", "settle", 4)
    if not (named(session, "+ Belt") or {}).get("active"):
        raise SystemExit("the separate cursor action was not enabled")
    button(session, rows, "carrying", False)
    session.press("return", *cell)
    session.act("return", "settle", 4)
    check(session, rows, "returned", FIRST, {})
    button(session, rows, "first-page")
    check(session, rows, "filled", {}, FIRST)
    close(session)

    if compact:
        from belt_panels import resize
        resize(854, 480)
    command(session, "item replace entity @s inventory.0 with oak_log 10",
            f"item replace entity @s inventory.13 with {VARIANT} 4", "item replace entity @s inventory.26 with birch_log 7")
    inventory_key(session)
    for label in ("Filters", "Building", "Building", "Done"):
        press(session, "hide", label)
    check(session, rows, "before-filtered", {0: ("oak_log", 10), 13: ("oak_log", 4), 26: ("birch_log", 7)}, FIRST)
    button(session, rows, "filtered")
    check(session, rows, "moved", {}, SECOND)
    visible = visible_stock(session)
    if not visible or any(item.endswith("_log") for item in visible):
        raise SystemExit("Building filter left logs visible")
    button(session, rows, "repeat")
    check(session, rows, "empty", {}, SECOND)
    for label in ("Filters", "Reset", "Done"):
        press(session, "reset", label)
    page_wheel(session)
    if visible_stock(session) != ["birch_log", "oak_log"]:
        raise SystemExit("page two did not show the two new stacks")
    hover(session, *point(session, 82), "page-two-keepsake")
    close(session)

    # The spare belt is ineligible. The placed table has a grid of its own and must receive nothing.
    command(session, f"item replace block {T} container.0 with stone 3",
            "item replace entity @s inventory.0 with birch_log 6", "item replace entity @s inventory.4 with coppermine:work_belt")
    open_table(session)
    spare = {4: ("work_belt", 1)}
    check(session, rows, "station-start", spare | {0: ("birch_log", 6)}, {}, True)
    button(session, rows, "station")
    check(session, rows, "station-end", spare, {}, True)
    close(session)
    inventory_key(session)
    final = SECOND | {28: ("birch_log", 13)}
    check(session, rows, "worn", spare, final)
    close(session)
    if server:
        session.disconnect()
        session.join_server(server)
    else:
        rejoin(session)
    inventory_key(session)
    check(session, rows, "rejoined", spare, final)
    session.frame("rejoined", 3)
    close(session)
    open_table(session)
    check(session, rows, "station-rejoined", spare, {}, True)
    close(session)
    mark = session.chat_mark()
    command(session, 'execute unless entity @e[type=item,distance=..8] run tellraw @s "483 clear ground"')
    time.sleep(0.8)
    rows["clear_ground"] = any("483 clear ground" in line for line in session.chat_since(mark))
    if not rows["clear_ground"]:
        raise SystemExit("could not confirm an empty ground around the table")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--server", type=int, metavar="PORT")
    parser.add_argument("--compact-window", action="store_true")
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    server = f"127.0.0.1:{args.server}" if args.server else None
    if server:
        session.join_server(server)
    else:
        session.create_world("483")
    window = session.status()["window"]
    rows = {"pass": False}
    try:
        run(session, rows, server, args.compact_window)
        rows["pass"] = True
    finally:
        (Path(args.evidence) / "report.json").write_text(json.dumps(rows, indent=1) + "\n", encoding="utf-8")
        if args.compact_window:
            from belt_panels import resize
            resize(window["width"], window["height"])
    print("RESULT PASS")


if __name__ == "__main__":
    main()
