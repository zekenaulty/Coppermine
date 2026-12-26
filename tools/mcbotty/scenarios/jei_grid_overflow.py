"""#596. Displace nine unrelated gold ingots with a real JEI piston transfer.

python tools/mcbotty/scenarios/jei_grid_overflow.py --game-dir runs/qa-client-NAME \
    --server runs/qa-server-NAME --evidence EVIDENCE_DIR

Join the disposable flat server alone in Survival with both bridge patches, English, 960x720,
GUI scale 2, R for recipes, empty bag and offhand and an empty one-page starter Belt worn.
Reserve a fresh unclaimed Project Table at (0,-60,3) with no automation or loose items nearby.
RCON stocks fixtures. The client presses JEI's own + and never takes the result. On success
restore the starter Belt and empty the fixtures. On failure leave the last state for inspection.
Inspect the blocked hover and result frames for the instruction to make room. The report checks
item accounting and records any tooltip text JEI exposes. It cannot judge drawn feedback.
"""
import argparse
from collections import Counter
import json
from pathlib import Path
import re
import sys
import time
from uuid import uuid4

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client  # noqa: E402
import jei  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402
import belt_jei_mixed as mixed  # noqa: E402
from belt_jei_mixed import PISTON, PISTON_GRID, require  # noqa: E402
from belt_reach import press  # noqa: E402
from belt_store_cases import entries  # noqa: E402
from belt_store_views import FILLERS  # noqa: E402
from project_find_memory import AIM, T, close  # noqa: E402

GOLD, GLASS, BELT = "minecraft:gold_ingot", "minecraft:glass", "coppermine:work_belt"
INGREDIENTS = (mixed.OAK, "minecraft:iron_ingot", "minecraft:redstone", mixed.ROCK)
GOODS = ["minecraft:" + item for item in (*FILLERS, "apple", "potato", "carrot", "sugar", "wheat")
         if "minecraft:" + item not in {*INGREDIENTS, GOLD}]
SHIFT = "key.keyboard.left.shift"


def reserved(s, cmd):
    require(re.search(rf"There are 1 of .* players online: {re.escape(s.name)}\s*$", cmd("list")),
            "reserve the disposable server for this client alone")
    require("Test passed" in cmd(f"execute positioned {T} unless entity @e[type=item,distance=..16]"),
            "unexpected loose item near the reserved table")


def guard(s, cmd):
    status = s.status()
    window = status.get("window", {})
    require(status.get("in_world") and not s.screen_class(), "join the QA server and close all screens first")
    require((window.get("gui_width"), window.get("gui_height"), window.get("gui_scale")) == (480, 360, 2),
            "need 960x720 at GUI scale 2")
    require(s.held()["held_button"] == -1, "release any held mouse button before starting")
    reserved(s, cmd)
    require(len(set(GOODS)) == len(GOODS) == 27, "need exactly 27 unrelated drawer groups")
    require("Test passed" in cmd(f"execute if entity @a[name={s.name},gamemode=survival]"), "need Survival")
    require(mixed.bag_empty(s), "reserve all 36 ordinary slots and the offhand")
    inventory = cmd(f"data get entity {s.name} Inventory")
    occupied = {int(i) for i in re.findall(r"\bSlot: (-?\d+)b", inventory)}
    require("has the following entity data:" in inventory and occupied.isdisjoint({*range(36), -106}),
            "server bag or offhand is occupied")
    require("Test passed" in cmd(f"execute if block {T} coppermine:project_table"), "missing reserved table")
    table = cmd(f"data get block {T}")
    require("Items: []" in table and not re.search(r"TableDrawerGroups: \[[^\]]", table),
            "need an empty table and drawer")
    path = f'Inventory[{{id:"{BELT}"}}].components'
    raw = cmd(f"data get entity {s.name} {path}")
    require("has the following entity data: " in raw and re.search(r"Pages: 1\b", raw)
            and "Quantity:" not in raw and "Module" not in raw, "wear an empty one-page starter Belt")
    components = ",".join(entries(raw[raw.index("{"):]))
    require(len(components.encode()) < 900, "unexpected starter Belt data")
    return f"{BELT}[{components}]"


def put(cmd, name, slot, item, count=64):
    target = f"hotbar.{slot}" if slot < 9 else f"inventory.{slot - 9}"
    reply = cmd(f"item replace entity {name} {target} with {item} {count}")
    require("Replaced a slot" in reply, f"could not set fixture slot {slot}")


def seed(cmd, name):
    grid = ",".join(f'{{Slot:{i}b,id:"{GOLD}",count:1}}' for i in range(9))
    cmd(f"data modify block {T} Items set value [{grid}]")
    for i, item in enumerate(INGREDIENTS, 9):
        put(cmd, name, i, item)


def fill_drawer(cmd):
    # Assemble off the table to stay under the RCON request limit and apply all 27 groups once.
    key = f"qa:jei_grid_overflow groups_{uuid4().hex}"
    try:
        cmd(f"data modify storage {key} set value []")
        for i, item in enumerate(GOODS):
            group = f'{{Type:{{count:1,id:"{item}"}},Slot:{i},Quantity:1}}'
            cmd(f"data modify storage {key} append value {group}")
        cmd(f"data modify block {T} TableDrawerGroups set from storage {key}")
    finally:
        cmd(f"data remove storage {key}")


def groups(nbt, key):
    """Read quantities, never the single-item type samples stored alongside them."""
    match = re.search(rf"\b{key}: \[(.*?)\]", nbt)
    data = match[1] if match else ""
    items = re.findall(r'Type: \{[^{}]*id: "([^"]+)"', data)
    amounts = [int(n) for n in re.findall(r"Quantity: (\d+)", data)]
    require(len(set(items)) == len(items) == len(amounts) == data.count("Type:"),
            f"unexpected {key} group layout")
    return dict(zip(items, amounts))


def expected(case, transferred, shift=False):
    """Return exact bag, grid, worn Belt and drawer counts. None distinguishes absent from empty."""
    bag = Counter(dict.fromkeys(INGREDIENTS, 64))
    if shift or case == "relieved":
        bag[mixed.ROCK] = 63
    bag.update({GLASS: 64 * (30 if case == "relieved" else 31), PISTON: 1})
    grid = [GOLD] * 9
    belt = {} if case == "belt" else None
    drawer = Counter(GOODS) if case in ("belt", "blocked", "relieved") else {}
    if transferred:
        grid = PISTON_GRID
        bag.subtract(grid)
        destination = {"belt": belt, "drawer": drawer, "relieved": bag}[case]
        destination[GOLD] = 9
    return bag, grid, belt, drawer


def station(s):
    mixed.open_menu(s, False)
    if not any(slot["active"] and slot["menu_index"] == 37 for slot in s.screen()["slots"]):
        require(press(s, "Inventory"), "need the Inventory pane")


def observe(s, cmd, row, phase, transferred, opened=True):
    bag, grid, belt, drawer = expected(row["case"], transferred, row["gesture"] == "Shift+")
    inventory = cmd(f"data get entity {s.name} Inventory")
    table = cmd(f"data get block {T}")
    require("has the following entity data:" in inventory and "has the following block data:" in table,
            f"{phase}: could not read both sides")
    loose = cmd(f"execute positioned {T} unless entity @e[type=item,distance=..16]")
    actual_belt = groups(inventory, "Stock") if f'id: "{BELT}"' in inventory else None
    actual_drawer = groups(table, "TableDrawerGroups")
    # Count the crafting slots separately. TableDrawerGroups also has a one-item Type for each group.
    actual_grid = mixed.counts(cmd(f"data get block {T} Items"), {GOLD, *INGREDIENTS, PISTON, GLASS})
    actual_bag = mixed.counts(inventory, {GOLD, *INGREDIENTS, PISTON, GLASS}, player=True)
    summary = {"bag": actual_bag, "grid": actual_grid, "belt": actual_belt,
               "drawer_groups": len(actual_drawer), "drawer_gold": actual_drawer.get(GOLD, 0),
               "ground_clear": "Test passed" in loose}
    row[phase] = summary
    require(summary["ground_clear"] and actual_bag == bag and actual_grid == Counter(grid)
            and actual_belt == belt and actual_drawer == drawer, f"{phase}: wrong server counts {summary}")
    menu = None
    if opened:
        menu = mixed.view(s, False, PISTON)
        shown_bag = Counter()
        for item, count in menu["bag"].values():
            shown_bag[item] += count
        shown_drawer = {item: count for item, count in menu["storage"].values()}
        require(menu["grid"] == [[item, 1] for item in grid] and shown_bag == bag
                and menu["bag"].get(72) == [PISTON, 1] and menu["marker_count"] == 1
                and shown_drawer == drawer and len(menu["storage"]) == len(drawer)
                and (not transferred or menu["preview"] == [PISTON, 1]), f"{phase}: unexpected client slots")
        # A count-only clear includes stock on the cursor. Compare it with the bag, excluding the output preview.
        mixed.server_bag(s, cmd, {}, phase, {**bag, GOLD: bag[GOLD]})
    return inventory, table, menu


def transfer(s, label, row, shift):
    x, y = mixed.points(s)[72]
    s.act(label, "mouse", "move", "--x", x, "--y", y)
    s.frame(label + "-before", 3)
    s.act(label, "raw-key", "key.keyboard.r", "click")
    time.sleep(1)
    require(jei.report(s) is not None, "R did not open JEI over the piston marker. Check Sort hovered.")
    found = jei.turn_to(s, label, "transfer", recipe=PISTON)
    require(len(found["matches"]) == 1, "expected one visible JEI piston transfer")
    x, y = jei.centre(found["matches"][0])
    if shift:
        s.act(label, "raw-key", SHIFT, "down")
    try:
        s.act(label, "mouse", "move", "--x", x, "--y", y)
        s.frame(label + "-hover", 4)
        button = jei.find(s, "transfer", recipe=PISTON)
        require(len(button["matches"]) == 1, "lost the piston transfer while hovering")
        row["control"] = button["state"]
        row["tooltip"] = button["matches"][0].get("error_text", [])
        # Deliberately press even when disabled. A refused transfer must leave all stock intact.
        s.press(label, *jei.centre(button["matches"][0]))
    finally:
        if shift:
            s.act(label, "raw-key", SHIFT, "up")
    s.frame(label + "-result", 5)
    row["still_in_jei"] = jei.report(s) is not None
    if row["still_in_jei"]:
        s.act(label, "raw-key", "key.keyboard.escape", "click")
        time.sleep(.7)
    require(s.screen_class().endswith("ProjectTableScreen"), "lost the Workbench after JEI")


def trial(s, cmd, report, case, shift=False):
    label = case + ("-shift" if shift else "")
    row = report["trials"][label] = {"case": case, "gesture": "Shift+" if shift else "+", "pass": False}
    station(s)
    before = observe(s, cmd, row, "before", False)
    transfer(s, label, row, shift)
    safe = case != "blocked"
    after = observe(s, cmd, row, "after", safe)
    close(s)
    require(not s.screen_class(), "the Workbench did not close")
    closed = observe(s, cmd, row, "closed", safe, opened=False)
    station(s)
    s.act(label, "mouse", "move", "--x", 8, "--y", 100)
    s.frame(label + "-reopened", 4)
    reopened = observe(s, cmd, row, "reopened", safe)
    if not safe:
        require(before == after == reopened and before[:2] == closed[:2],
                f"{label}: refusal changed the player, table or visible slots")
    else:
        require(after == reopened and after[:2] == closed[:2], f"{label}: changed after reopening")
    if case == "belt" and press(s, "Belt", 30):
        s.frame("belt-destination", 4)
        require(press(s, "Inventory"), "could not restore the Inventory pane")
    close(s)
    require(not s.screen_class(), "close the Workbench before changing fixtures")
    row["closed"] = row["reopened"] = "matches after"
    row["pass"] = True
    print("PASS accounting", label, row["after"], flush=True)


def run(s, cmd, report):
    starter = guard(s, cmd)
    cmd(AIM.replace("@s", s.name))
    s.act("aim", "key", "key.hotbar.2", "click")

    def aimed(_):
        hit = s.state().get("crosshair") or {}
        return hit.get("id") == "coppermine:project_table" and " ".join(str(hit.get(k)) for k in "xyz") == T

    s.wait_for("aim at reserved table", aimed, 15)
    for slot in (*range(8), *range(13, 36)):
        put(cmd, s.name, slot, GLASS)
    put(cmd, s.name, 8, PISTON, 1)
    # An empty table drawer can accept the gold before it reaches the worn Belt.
    # Leave exactly one kind of storage with a free address in each positive control.
    fill_drawer(cmd)
    seed(cmd, s.name)
    trial(s, cmd, report, "belt")

    reserved(s, cmd)
    cmd(f"curios replace belt 0 {s.name} with minecraft:air")
    cmd(f"data modify block {T} TableDrawerGroups set value []")
    seed(cmd, s.name)
    trial(s, cmd, report, "drawer")

    reserved(s, cmd)
    fill_drawer(cmd)
    seed(cmd, s.name)
    trial(s, cmd, report, "blocked")
    # 16 pistons could consume all 64 cobble and free a slot. 15 from 63 leave three behind.
    reserved(s, cmd)
    put(cmd, s.name, 9 + INGREDIENTS.index(mixed.ROCK), mixed.ROCK, 63)
    trial(s, cmd, report, "blocked", shift=True)

    # Change only one thing after the second refusal. All 27 drawer groups stay occupied.
    reserved(s, cmd)
    put(cmd, s.name, 7, "minecraft:air", 1)
    trial(s, cmd, report, "relieved")

    # Every item in the originally empty bag, grid and drawer is now accounted for.
    reserved(s, cmd)
    bag, _, _, _ = expected("relieved", True)
    mixed.server_bag(s, cmd, {}, "cleanup", bag)
    for item, count in bag.items():
        cmd(f"clear {s.name} {item} {count}")
    cmd(f"data modify block {T} Items set value []")
    cmd(f"data modify block {T} TableDrawerGroups set value []")
    cmd(f"curios replace belt 0 {s.name} with {starter}")
    time.sleep(.7)
    require(guard(s, cmd) == starter, "starter Belt changed during fixture cleanup")
    report["restored"] = True


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--game-dir", type=Path, required=True)
    parser.add_argument("--server", type=Path, required=True)
    parser.add_argument("--evidence", type=Path, required=True)
    args = parser.parse_args()
    for root, prefix in ((args.game_dir, "qa-client-"), (args.server, "qa-server-")):
        require(root.resolve().name.startswith(prefix) and (root / coppermine_client.MARKER).is_file(),
                f"need a disposable McBotty {prefix} directory")
    require(rcon.properties(args.server).get("level-type", "").replace("\\:", ":") == "minecraft:flat",
            "only use a disposable flat server")
    user = coppermine_client.client_user(args.game_dir)
    require(user, "prepare a named client")
    s = ui.Session(args.game_dir, args.evidence, user)
    server = rcon.Rcon.for_server(args.server)
    report = {"trials": {}, "restored": False, "inspect_feedback": [
        "blocked-hover.png", "blocked-result.png", "blocked-shift-hover.png", "blocked-shift-result.png"]}
    try:
        run(s, server.command, report)
    finally:
        server.close()
        (args.evidence / "jei-grid-overflow.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
