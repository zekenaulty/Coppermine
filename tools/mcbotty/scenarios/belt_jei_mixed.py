"""#484: R over a marker, then JEI's + on a starter belt or an unpinned placed Workbench.

python tools/mcbotty/scenarios/belt_jei_mixed.py --game-dir runs/qa-client-NAME --server runs/qa-server-NAME \
    --evidence EVIDENCE_DIR [starter partial full refinery]

Start in-world on the flat QA server at GUI scale 2 with an empty bag and empty starter belt equipped.
Reserve empty stations at (0,-60,3) and (3,-60,3). No one else should use them. Both bridge patches are
required. The output item on the hotbar is only a lookup marker. Never take the crafting result.
Each successful case removes just its fixtures. On failure, leave the state intact for diagnosis.
"""
import argparse
from collections import Counter
import json
from pathlib import Path
import re
import sys
import time

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client  # noqa: E402
import jei  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402
from belt_plain_shift import point  # noqa: E402
from belt_reach import click, inventory_key, origin, press, use  # noqa: E402
from project_find_memory import close  # noqa: E402

OAK, ROCK = "minecraft:oak_planks", "minecraft:cobblestone"
TABLE, PISTON = "minecraft:crafting_table", "minecraft:piston"
SHEET, MODULE = "create:brass_sheet", "coppermine:mechanical_crafting_module"
PISTON_GRID = [OAK, OAK, OAK, ROCK, "minecraft:iron_ingot", ROCK, ROCK, "minecraft:redstone", ROCK]
MODULE_GRID = [SHEET, "create:mechanical_crafter", SHEET, TABLE, "create:brass_casing", TABLE,
               SHEET, "create:electron_tube", SHEET]
CASES = {
    "starter": (TABLE, [OAK] * 4, []),
    "partial": (PISTON, PISTON_GRID, ["minecraft:iron_ingot"]),
    "full": (PISTON, PISTON_GRID, PISTON_GRID[::-1]),
    "refinery": (MODULE, MODULE_GRID, []),
}


def require(ok, why):
    if not ok:
        raise RuntimeError(why)


def open_menu(s, starter):
    if starter:
        inventory_key(s)
    else:
        use(s)
    expected = "BeltScreen" if starter else "ProjectTableScreen"
    # A cold dedicated client may still be waiting for the open-screen packet after use().
    # Wait without a second click, which could act on an already-open grid.
    s.wait_for("open " + expected, lambda state: (state.get("screen") or {}).get("present"), timeout=20)
    screen = s.screen()
    require((screen.get("class") or "").endswith("." + expected), f"expected {expected}, opened {screen.get('class')}")
    if not starter and not any(v["menu_index"] == 1 and v["active"] for v in screen["slots"]):
        require(press(s, "Workbench"), "no Workbench task")


def points(s):
    """Grid and bag coordinates stay fixed until this Workbench closes."""
    left, top = origin(s)
    return {v["menu_index"]: (left + v["x"] + 8, top + v["y"] + 8)
            for v in s.screen()["slots"] if v["active"]}


def view(s, starter, marker):
    """Keep the result, the lookup marker and the counted stock separate, even on an incomplete grid."""
    slots = {v["menu_index"]: v for v in s.screen().get("slots", [])}
    grid, bag, storage, result = ((range(64, 68), range(27, 63), range(27), 68) if starter else
                                  (range(1, 10), range(37, 73), range(10, 37), 0))
    require(all(slots[i]["active"] for i in (*grid, *bag)), "need a live grid and lower Inventory pane")

    def stack(i):
        item = slots[i]["item"]
        return None if item["empty"] else [item["id"], item["count"]]

    cells = [stack(i) for i in grid]
    inventory = {i: stack(i) for i in bag if stack(i)}
    totals = Counter()
    for item in [*cells, *inventory.values()]:
        if item:
            totals[item[0]] += item[1]
    return {"grid": cells, "bag": inventory, "preview": stack(result), "marker_count": totals.pop(marker, 0),
            "stock": dict(totals), "storage": {i: stack(i) for i in storage if stack(i)}}


def check(s, row, phase, marker, ingredients, filled):
    seen = row[phase] = view(s, marker == TABLE, marker)
    wanted = [[item, 1] for item in filled] + [None] * (len(ingredients) - len(filled))
    require(seen["grid"] == wanted and seen["stock"] == Counter(ingredients) and not seen["storage"]
            and seen["marker_count"] == 1 and [marker, 1] in seen["bag"].values(), f"{phase}: {seen}")
    if filled == ingredients:
        require(seen["preview"] == [marker, 1], f"{phase}: no result for {marker}")
    return seen


def bag_empty(s):
    player = s.state()["player"]
    return not any(not i["empty"] and i["slot"] in range(36) for i in player["inventory"]) and (
        player.get("offhand") or {}).get("empty", True)


def counts(nbt, wanted, player=False):
    """Only the plain QA stacks. Ignore worn slots (including the belt) and nested metadata."""
    found = Counter()
    for entry in re.findall(r"\{[^{}]*\}", nbt):
        item = re.search(r'\bid: "([^"]+)"', entry)
        if not item or item[1] not in wanted:
            continue
        slot = re.search(r"Slot: (-?\d+)", entry)
        if player and (not slot or int(slot[1]) not in (*range(36), -106)):
            continue
        count = re.search(r"count: (\d+)", entry)
        found[item[1]] += int(count[1]) if count else 1
    return dict(found)


def closed(s, cmd, row, name, marker, ingredients):
    """Count plain stacks after Escape. A stored type key is evidence of a leak, not a stack count."""
    wanted = {marker, *ingredients}
    inventory = cmd(f"data get entity {s.name} Inventory")
    require("has the following entity data" in inventory, f"missing inventory for {s.name}")
    grid = station = ""
    if name != "starter":
        path = "3 -60 3 CopperlineRefiner.SharedTable.Items" if name == "refinery" else "0 -60 3 Items"
        grid = cmd(f"data get block {path}")
        station = cmd(f"data get block {path.rsplit(' ', 1)[0]}")
        require("has the following block data" in station, "missing station data")
    groups = re.findall(r"\b(?:Stock|TableDrawerGroups): \[(.*?)\]", inventory + station)
    stored = sorted(item for item in wanted if any(f'"{item}"' in group for group in groups))
    loose = cmd(f"execute at {s.name} as @e[type=item,distance=..16] run data get entity @s Item")
    seen = row["server_closed"] = {"bag": counts(inventory, wanted, True), "grid": counts(grid, wanted),
                                   "loose": counts(loose, wanted), "stored_types": stored}
    bag = [marker, *ingredients] if name == "starter" else [marker]
    expected_grid = [] if name == "starter" else ingredients
    require(seen == {"bag": Counter(bag), "grid": Counter(expected_grid), "loose": {}, "stored_types": []},
            f"closed: {seen}")


def server_bag(s, cmd, row, phase, expected):
    """Count-only clear covers the player's bag and any stack still carried."""
    seen = row[phase] = {}
    for item in expected:
        reply = cmd(f"clear {s.name} {item} 0")
        match = re.search(r"Found (\d+)", reply)
        require(match or "No items were found" in reply, f"unknown count for {item}: {reply}")
        seen[item] = int(match[1]) if match else 0
    require(seen == expected, f"{phase}: {seen}, wanted {expected}")


def run(s, cmd, name, row):
    marker, ingredients, initial = CASES[name]
    starter = name == "starter"
    row.update(recipe=marker, ingredients=ingredients)
    require(bag_empty(s), "empty the QA player's bag and offhand first")
    cmd(f"gamemode survival {s.name}")
    if not starter:
        x, block = (3, "advanced_refinery") if name == "refinery" else (0, "project_table")
        cmd(f"tp {s.name} {x}.5 -60 1.5 0 29.2")
        time.sleep(.6)
        require("Test passed" in cmd(f"execute if block {x} -60 3 coppermine:{block}"), f"missing {block}")
    # One item per slot lets a real click put exactly one into each prefilled square.
    for i, item in enumerate(ingredients):
        cmd(f"item replace entity {s.name} inventory.{i} with {item}")
    cmd(f"item replace entity {s.name} hotbar.8 with {marker}")
    s.act(name, "key", "key.hotbar.1", "click")
    time.sleep(.5)
    open_menu(s, starter)
    seed = check(s, row, "seed", marker, ingredients, [])
    sources = seed["bag"].copy()
    coords = points(s) if not starter else {}
    for cell, item in enumerate(initial, 1):
        source = next(i for i, stack in sources.items() if stack == [item, 1])
        del sources[source]
        click(s, *coords[source])
        click(s, *coords[cell])
    before = check(s, row, "before", marker, ingredients, initial)
    index = next(i for i, stack in before["bag"].items() if stack == [marker, 1])
    x, y = point(s, index) if starter else coords[index]
    step = f"mixed-{name}"
    s.act(step, "mouse", "move", "--x", x, "--y", y)
    s.frame(step + "-before", 4)
    s.act(step, "raw-key", "key.keyboard.r", "click")
    time.sleep(1)
    require(jei.report(s) is not None, f"R did not open JEI over {marker}. Check Sort hovered")
    row["transfer"] = jei.turn_to(s, step, "transfer", recipe=marker)
    jei.press(s, step, "transfer", recipe=marker, hover=step + "-hover")
    time.sleep(1)
    s.act(step, "mouse", "move", "--x", 4, "--y", 280)
    s.frame(step + "-after", 3)
    check(s, row, "after", marker, ingredients, ingredients)
    close(s)
    closed(s, cmd, row, name, marker, ingredients)
    open_menu(s, starter)
    # Closing the 2x2 returns the items. A placed station must retain its grid.
    check(s, row, "reopened", marker, ingredients, [] if starter else ingredients)
    if not starter:
        coords = points(s)
        s.act(step, "raw-key", "key.keyboard.left.shift", "down")
        try:
            for index in range(1, 10):
                click(s, *coords[index])
        finally:
            s.act(step, "raw-key", "key.keyboard.left.shift", "up")
        check(s, row, "withdrawn", marker, ingredients, [])
    close(s)
    stock = Counter([marker, *ingredients])
    server_bag(s, cmd, row, "server_withdrawn", stock)
    for item, count in stock.items():
        cmd(f"clear {s.name} {item} {count}")
    server_bag(s, cmd, row, "server_cleaned", dict.fromkeys(stock, 0))
    time.sleep(.5)
    require(bag_empty(s), "leftover QA stock")
    row["pass"] = True


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--game-dir", required=True, type=Path)
    parser.add_argument("--server", required=True, type=Path)
    parser.add_argument("--evidence", required=True, type=Path)
    parser.add_argument("cases", nargs="*", default=list(CASES))
    args = parser.parse_args()
    user = coppermine_client.client_user(args.game_dir)
    require(user and set(args.cases) <= CASES.keys(), f"need a named client and cases from {list(CASES)}")
    s = ui.Session(args.game_dir, args.evidence, user)
    require(s.status().get("in_world"), "join the QA server first")
    close(s)
    server = rcon.Rcon.for_server(args.server)
    rows = {}
    try:
        for name in args.cases:
            row = rows[name] = {"pass": False}
            try:
                run(s, server.command, name, row)
                print("PASS", name, row["after"]["stock"], flush=True)
            finally:
                (args.evidence / "jei-mixed.json").write_text(json.dumps(rows, indent=1) + "\n", encoding="utf-8")
    finally:
        server.close()


if __name__ == "__main__":
    main()
