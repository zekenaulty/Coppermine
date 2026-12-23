"""#379: paying for Omni-Tool repairs and investments with blocks and ingots, and getting exact change, in a client.

python scenarios/equipment_change.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it at the title screen or in any world (it saves and quits first). It makes a Creative Superflat world (seed 3790)
and plays in survival at a Project Table with a Toolmaking Module, in its Equipment view (Gear + Material -> Result).
Repairs are priced in ninths of an ingot, a copper block is worth 81, and mending one point takes one ninth, so:
  block-repair    a Copper Omni-Tool with 1 damage and a copper block: mended, change 8 ingots and 8 nuggets
  ingot-repair    the same with one copper ingot: mended, change 8 nuggets
  full-inventory  a one-point repair from a Compressed Copper Block (729 ninths) with the inventory full when the bench
                  quotes: "Make room for 3 stacks of change", the result stays empty and a click takes nothing; then two
                  stacks of stone are cleared and the same click pays 8 blocks, 8 ingots and 8 nuggets
  filled-after-quote  the block repair quoted with room, then every slot filled before the click: the bench asks for
                  room again and takes nothing (#496; before it, the change dropped at the player's feet)
  invest          an undamaged tool and one Compressed Copper Block (81 ingots): the tool's investment rises, and the
                  change plus what was invested adds up to 81 ingots
  crafting-grid   a tool with 1 damage and a copper block in a crafting table: mended, with the change left in the grid
Counts come from `clear @s <item> 0`, which counts without removing; the tool's damage and components from /data get.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import mcbotty  # noqa: E402
import ui  # noqa: E402
from field_manual import say  # noqa: E402
from origin_waypoint import quit_to_title  # noqa: E402

TABLE = (0, -60, 6)
CRAFTING = (3, -60, 6)
COUNTED = ["minecraft:copper_block", "minecraft:copper_ingot", "create:copper_nugget",
           "coppermine:compressed_copper_block_1", "coppermine:omni_tool", "minecraft:stone"]


def command(session, *texts):
    for text in texts:
        session.act("cmd", "command", text)
        time.sleep(0.35)


def counts(session):
    found = {}
    for item in COUNTED:
        line = " ".join(say(session, "count", f"clear @s {item} 0"))
        match = re.search(r"Found (\d+) matching", line)
        found[item.split(":")[1]] = int(match.group(1)) if match else 0
    return found


def tool(session):
    line = " ".join(say(session, "tool", 'data get entity @s Inventory[{id:"coppermine:omni_tool"}].components'))
    return line.split("following entity data: ", 1)[-1][:600] if "following" in line else "no components"


def close(session):
    for _ in range(3):
        if not session.screen_class():
            return
        session.act("close", "raw-key", "key.keyboard.escape", "click")
        time.sleep(0.6)


def open_bench(session):
    command(session, "tp @s 0.5 -60 3.5 0 30")
    session.act("open", "key", "key.hotbar.9", "click")
    session.act("open", "key", "key.use", "click")
    time.sleep(1.5)
    if not any(mcbotty.label_of(w) == "Placed item" and w.get("visible") for _, w in mcbotty.walk(session.screen())):
        session.click("open", "More…")
        time.sleep(0.6)
        session.click("open", "Equipment")
        time.sleep(1.2)


def origin(session):
    button = next(w for _, w in mcbotty.walk(session.screen()) if mcbotty.label_of(w) == "Placed item")
    return button["x"] - 10, button["y"] - 18  # the bench's top-left, from its Placed item button


def slots(session):
    return {s["menu_index"]: s for s in session.screen().get("slots", []) if s["menu_index"] < 39}


def bench(session):
    return {i: ("" if s["item"]["empty"] else f'{s["item"]["count"]} {s["item"]["id"]}')
            for i, s in slots(session).items() if i < 3}


def point(session, index, left_top):
    slot = slots(session)[index]
    return left_top[0] + slot["x"] + 8, left_top[1] + slot["y"] + 8


def click(session, index, left_top, shift=False):
    x, y = point(session, index, left_top)
    if shift:
        session.act("click", "raw-key", "key.keyboard.left.shift", "down")
    session.act("click", "mouse", "click", "--x", x, "--y", y)
    if shift:
        session.act("click", "raw-key", "key.keyboard.left.shift", "up")
    time.sleep(0.6)


def load(session, left_top, *items):
    """Shift-click each item from the inventory onto the bench."""
    for item in items:
        index = next(i for i, s in slots(session).items() if i >= 3 and s["item"]["id"] == item)
        click(session, index, left_top, shift=True)


def take(session, left_top):
    """Click the result, then put what the cursor holds into the first empty inventory slot."""
    click(session, 2, left_top)
    empty = next((i for i, s in slots(session).items() if i >= 3 and s["item"]["empty"]), None)
    if empty is not None:
        click(session, empty, left_top)


def fresh(session, damage, material, count=1):
    close(session)
    command(session, "clear @s", "kill @e[type=item]",
            f"give @s coppermine:omni_tool[damage={damage}]" if damage else "give @s coppermine:omni_tool",
            f"give @s {material} {count}")


def chat_since(session, mark):
    text = (Path(session.game_dir) / "logs" / "latest.log").read_text(encoding="utf-8", errors="replace")[mark:]
    return [line.split("[CHAT] ", 1)[1] for line in text.splitlines() if "[CHAT] " in line]


def mark(session):
    return len((Path(session.game_dir) / "logs" / "latest.log").read_text(encoding="utf-8", errors="replace"))


def drops(session):
    """Count and clear the item entities on the ground: change the bench put at the player's feet."""
    found = []
    for _ in range(6):
        line = " ".join(say(session, "drops", "data get entity @e[type=item,limit=1,sort=nearest] Item"))
        match = re.search(r'\{count: (\d+), id: "([^"]+)"', line)
        if not match:
            break
        found.append(f"{match.group(1)} {match.group(2)}")
        command(session, "kill @e[type=item,limit=1,sort=nearest]")
    return found


def bench_case(session, report, name, damage, material, fill_before=0, fill_after=False):
    """Load the bench, optionally with the inventory full of stone, take the result, and record what came back.

    fill_before: stone given before loading, so the inventory is full when the bench quotes (two slots free up as the
    tool and material move to the bench). fill_after: fill every slot after the quote, then take."""
    fresh(session, damage, material)
    if fill_before:
        command(session, f"give @s minecraft:stone {fill_before}", "kill @e[type=item]")
    open_bench(session)
    left_top = origin(session)
    load(session, left_top, "coppermine:omni_tool", material)
    time.sleep(0.6)
    case = {"loaded": bench(session)}
    session.frame(f"{name}-quote", 3)
    if fill_before or fill_after:
        if fill_after:
            command(session, "give @s minecraft:stone 2304", "kill @e[type=item]")
            time.sleep(0.6)
        click(session, 2, left_top)
        time.sleep(0.6)
        case["full_click_bench"] = bench(session)
        case["full_click_drops"] = drops(session)
        session.frame(f"{name}-full-click", 3)
        if fill_after:
            close(session)
            case["counts"] = counts(session)
            case["tool"] = tool(session)
            report[name] = case
            return
        command(session, "clear @s minecraft:stone 128")
        time.sleep(1.2)
        case["freed_bench"] = bench(session)
    take(session, left_top)
    case["after_bench"] = bench(session)
    case["drops"] = drops(session)
    session.frame(f"{name}-taken", 3)
    close(session)
    case["counts"] = counts(session)
    case["tool"] = tool(session)
    report[name] = case


def crafting_case(session, report):
    fresh(session, 1, "minecraft:copper_block")
    command(session, "tp @s 3.5 -60 3.5 0 30")
    session.act("open", "key", "key.use", "click")
    time.sleep(1.2)
    screen = session.screen()
    left_top = ((screen["gui_width"] - 176) // 2, (screen["gui_height"] - 166) // 2)
    grid = {s["menu_index"]: s for s in screen.get("slots", [])}

    def at(index):
        return left_top[0] + grid[index]["x"] + 8, left_top[1] + grid[index]["y"] + 8

    def press(index):
        x, y = at(index)
        session.act("craft", "mouse", "click", "--x", x, "--y", y)
        time.sleep(0.5)

    tool_slot = next(i for i, s in grid.items() if i >= 10 and s["item"]["id"] == "coppermine:omni_tool")
    block_slot = next(i for i, s in grid.items() if i >= 10 and s["item"]["id"] == "minecraft:copper_block")
    press(tool_slot), press(1), press(block_slot), press(2)
    after = {s["menu_index"]: s for s in session.screen().get("slots", [])}
    case = {"result": "" if after[0]["item"]["empty"] else after[0]["item"]["id"]}
    session.frame("crafting-grid-ready", 3)
    press(0)
    empty = next(i for i, s in {x["menu_index"]: x for x in session.screen()["slots"]}.items()
                 if i >= 10 and s["item"]["empty"])
    press(empty)
    after = {s["menu_index"]: s for s in session.screen().get("slots", [])}
    case["grid_after"] = {i: f'{after[i]["item"]["count"]} {after[i]["item"]["id"]}'
                          for i in range(1, 10) if not after[i]["item"]["empty"]}
    session.frame("crafting-grid-taken", 3)
    close(session)
    case["counts"] = counts(session)
    case["tool"] = tool(session)
    report["crafting-grid"] = case


def run(session, report):
    if session.status().get("in_world"):
        close(session)
        quit_to_title(session)
    session.create_world("3790")
    command(session, "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "time set 6000",
            'setblock 0 -60 6 coppermine:project_table{StationModules:[{id:"coppermine:toolmaking_module",count:1}]}',
            "setblock 3 -60 6 minecraft:crafting_table", "gamemode survival",
            "effect give @s minecraft:saturation infinite 0 true")
    bench_case(session, report, "block-repair", 1, "minecraft:copper_block")
    bench_case(session, report, "ingot-repair", 1, "minecraft:copper_ingot")
    # 34 stacks of stone leave two slots, which the tool and the block free again on the bench: room for two stacks.
    bench_case(session, report, "full-inventory", 1, "coppermine:compressed_copper_block_1", fill_before=2176)
    bench_case(session, report, "filled-after-quote", 1, "minecraft:copper_block", fill_after=True)
    bench_case(session, report, "invest", 0, "coppermine:compressed_copper_block_1")
    crafting_case(session, report)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {}
    try:
        run(session, report)
    finally:
        out = Path(args.evidence) / "report.json"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=1))


if __name__ == "__main__":
    main()
