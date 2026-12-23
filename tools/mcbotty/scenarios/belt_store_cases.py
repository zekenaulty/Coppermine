"""#482's remaining visual cases: the worn belt, a same-item variant with different components, and a vanilla chest.

python scenarios/belt_store_cases.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it at the title screen, or in any world (it saves and quits first). It makes a Superflat world (seed 482) and fits
a Project Table and a Barrel Drawer to a Work Belt as belt_store_all.py does, as a survival player. Then:
  worn        the fitted belt replaces the starter belt in the Curios belt slot, and E opens its workbench. Ctrl+Shift+double-click
              a plain oak log stack: every plain oak log stack is stored, and the renamed oak log stack ("Keepsake") stays
  variant     Ctrl+Shift+double-click the renamed stack: only it is stored
  chest       the belt comes off. At a vanilla chest holding three plain oak log stacks, the renamed stack, two birch log
              stacks and stone, Shift+double-click a plain oak log stack in the chest with nothing carried. Vanilla moves
              only the clicked stack: its sweep needs a carried stack
  carried     with stone from the player's inventory on the cursor, Shift+double-click a birch log stack in the chest:
              vanilla sweeps every birch log stack to the player, and the stone stays on the cursor
  carried_oak still carrying the stone, Shift+double-click one of the plain oak log stacks left in the chest: whether
              vanilla's sweep takes the renamed oak log stack too
Frames: C*-*.png. report.json holds the player's and the chest's contents after every step, the renamed stack
counted apart as "oak_log (Keepsake)".
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import ui  # noqa: E402
from origin_waypoint import quit_to_title  # noqa: E402
from project_find_memory import AIM, TABLE, T, close  # noqa: E402
from belt_store_all import fit_belt, point, store_click  # noqa: E402

NAME = "Keepsake"
VARIANT = f"minecraft:oak_log[minecraft:custom_name='\"{NAME}\"']"
CHEST = (("container.0", "minecraft:oak_log", 10), ("container.4", "minecraft:oak_log", 3),
         ("container.8", "minecraft:oak_log", 7), ("container.12", VARIANT, 4), ("container.20", "minecraft:stone", 20),
         ("container.22", "minecraft:birch_log", 5), ("container.24", "minecraft:birch_log", 9))


# The bridge reports an item's id and count but not its name, so the renamed stack is tracked by the slot it starts
# in: inventory.13 is menu index 50 on the workbench, and container.12 is index 12 in the chest. Neither gesture under
# test may move it, and a hover frame shows its name.
VARIANT_SLOTS = (50, 12)


def label(item, index=None):
    name = item["id"].split(":")[1]
    return f"{name} ({NAME})" if index in VARIANT_SLOTS and name == "oak_log" else name


def contents(session, indices):
    """Menu index -> (label, count) for every occupied, active slot among these indices."""
    return {s["menu_index"]: (label(s["item"], s["menu_index"]), s["item"].get("count", 1))
            for s in session.screen().get("slots", [])
            if s["menu_index"] in indices and s.get("active", True) and not s["item"]["empty"]}


def hover(session, x, y, name):
    session.act("hover", "mouse", "move", "--x", x, "--y", y)
    session.frame(name, 4)


def totals(slots):
    out = {}
    for name, count in slots.values():
        out[name] = out.get(name, 0) + count
    return out


def record(session, report, step, groups):
    report[step] = {"screen": (session.screen_class() or "").split(".")[-1]}
    for group, indices in groups.items():
        report[step][group] = totals(contents(session, indices))


def first(session, indices, wanted):
    return min(i for i, (name, _) in contents(session, indices).items() if name == wanted)


def chest_point(session, menu_index):
    """A vanilla three-row chest: 176 by 168, centred."""
    screen = session.screen()
    left, top = (screen["gui_width"] - 176) // 2, (screen["gui_height"] - 168) // 2
    slot = next(s for s in screen["slots"] if s["menu_index"] == menu_index)
    return left + slot["x"] + 8, top + slot["y"] + 8


def shift_double(session, x, y):
    session.act("chest", "mouse", "move", "--x", x, "--y", y)
    session.act("chest", "raw-key", "key.keyboard.left.shift", "down")
    for _ in range(2):
        session.act("chest", "mouse", "click", "--x", x, "--y", y)
    session.act("chest", "raw-key", "key.keyboard.left.shift", "up")
    time.sleep(0.8)


def entries(snbt):
    """The top-level key=value pairs of an SNBT compound, keys unquoted, for an item argument's component list."""
    body, out, depth, start, quote = snbt.strip()[1:-1], [], 0, 0, None
    for i, ch in enumerate(body):
        if quote:
            if ch == quote and body[i - 1] != "\\":
                quote = None
        elif ch in "\"'":
            quote = ch
        elif ch in "{[":
            depth += 1
        elif ch in "}]":
            depth -= 1
        elif ch == "," and depth == 0:
            out.append(body[start:i]); start = i + 1
    out.append(body[start:])
    pairs = []
    for entry in filter(None, (e.strip() for e in out)):
        key, value = entry.split(":", 1) if not entry.startswith('"') else entry[1:].split('": ', 1)
        pairs.append(f"{key.strip()}={value.strip()}")
    return pairs


def wear_fitted(session, report):
    """Wear the fitted belt from hotbar slot 9 in the Curios belt slot, replacing the starter belt every player wears.

    Vanilla's item command can't reach a Curios slot, so this copies the belt's components into Curios' replace command.
    A command too long to send as chat goes through a one-line datapack function.
    """
    session.act("wear", "command", "gamerule sendCommandFeedback true")
    mark = session.chat_mark()
    session.act("wear", "command", "data get entity @s Inventory[{Slot:8b}].components")
    time.sleep(1)
    line = next(l for l in session.chat_since(mark) if "data" in l and "{" in l)
    command = f"curios replace belt 0 @s with coppermine:work_belt[{','.join(entries(line[line.index('{'):]))}]"
    report["wear_command_length"] = len(command)
    if len(command) < 250:
        session.act("wear", "command", command)
    else:
        world = max((Path(session.game_dir) / "saves").iterdir(), key=lambda d: d.stat().st_mtime)
        pack = world / "datapacks" / "mcbotty_wear"
        (pack / "data" / "mcbotty" / "function").mkdir(parents=True, exist_ok=True)
        (pack / "pack.mcmeta").write_text('{"pack":{"pack_format":48,"description":"McBotty"}}', encoding="utf-8")
        (pack / "data" / "mcbotty" / "function" / "wear.mcfunction").write_text(command + "\n", encoding="utf-8")
        session.act("wear", "command", "reload")
        time.sleep(3)
        session.act("wear", "command", "function mcbotty:wear")
    time.sleep(1)
    report["wear"] = session.chat_since(mark)[-2:]
    for command in ("item replace entity @s hotbar.8 with minecraft:air", "gamerule sendCommandFeedback false"):
        session.act("wear", "command", command)
        time.sleep(0.4)


def worn(session, report):
    fit_belt(session, report)
    wear_fitted(session, report)
    session.act("wear", "command", f"item replace entity @s inventory.13 with {VARIANT} 4")
    time.sleep(0.4)
    session.act("wear", "key", "key.inventory", "click")
    time.sleep(1.5)
    player = range(37, 73)  # ProjectTableMenu.PLAYER .. END_PLAYER
    groups = {"player": player}
    report["worn_screen"] = (session.screen_class() or "").split(".")[-1]
    if not report["worn_screen"].endswith(TABLE):
        raise SystemExit(f"E did not open the worn belt's workbench: {report['worn_screen']}")
    record(session, report, "worn_before", groups)
    session.frame("C1-worn-before", 3)
    store_click(session, first(session, player, "oak_log"), 2)
    record(session, report, "worn", groups)
    session.frame("C2-worn-stored", 3)
    hover(session, *point(session, first(session, player, f"oak_log ({NAME})")), "C2b-variant-name")
    store_click(session, first(session, player, f"oak_log ({NAME})"), 2)
    record(session, report, "variant", groups)
    session.frame("C3-variant-stored", 3)
    close(session)


def chest(session, report):
    for command in ("curios replace belt 0 @s with minecraft:air", "clear @s",
                    "item replace entity @s hotbar.4 with minecraft:stone 12", f"setblock {T} minecraft:chest"):
        session.act("chest", "command", command)
        time.sleep(0.4)
    for slot, item, count in CHEST:
        session.act("chest", "command", f"item replace block {T} {slot} with {item} {count}")
        time.sleep(0.2)
    session.act("chest", "command", AIM)
    time.sleep(0.6)
    session.act("chest", "key", "key.use", "click")
    time.sleep(1.2)
    report["chest_screen"] = (session.screen_class() or "").split(".")[-1]
    box, player = range(0, 27), range(27, 63)
    groups = {"chest": box, "player": player}
    record(session, report, "chest_before", groups)
    session.frame("C4-chest-before", 3)
    shift_double(session, *chest_point(session, first(session, box, "oak_log")))
    record(session, report, "chest", groups)
    session.frame("C5-chest-oak", 3)
    hover(session, *chest_point(session, first(session, box, f"oak_log ({NAME})")), "C5b-chest-variant-name")
    stone = first(session, player, "stone")
    x, y = chest_point(session, stone)
    session.act("carry", "mouse", "click", "--x", x, "--y", y)
    time.sleep(0.6)
    shift_double(session, *chest_point(session, first(session, box, "birch_log")))
    record(session, report, "carried", groups)
    session.act("carry", "mouse", "move", "--x", x + 30, "--y", y - 30)
    session.frame("C6-chest-carried", 3)
    # The renamed stack is oak, so only a carried sweep of oak shows whether vanilla matches components.
    shift_double(session, *chest_point(session, first(session, box, "oak_log")))
    record(session, report, "carried_oak", groups)
    session.act("carry", "mouse", "move", "--x", x + 30, "--y", y - 30)
    session.frame("C7-chest-carried-oak", 3)  # no hover: a carried stack is drawn over the slot under the cursor
    close(session)
    time.sleep(0.5)
    closed = {}
    for item in session.state().get("player", {}).get("inventory", []):
        if not item.get("empty"):
            closed[label(item)] = closed.get(label(item), 0) + item.get("count", 1)  # names aren't reported here
    report["closed_inventory"] = closed  # the stone left on the cursor is back in the inventory


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {}
    if session.status().get("in_world"):
        quit_to_title(session)
    session.create_world("482")
    for command in ("gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 6000",
                    "weather clear", "clear @s", f"setblock {T} coppermine:project_table"):
        session.act("setup", "command", command)
        time.sleep(0.3)
    try:
        worn(session, report)
        chest(session, report)
    finally:
        out = Path(args.evidence) / "report.json"
        out.write_text(json.dumps(report, indent=1), encoding="utf-8")
    print("RESULT", json.dumps(report))


if __name__ == "__main__":
    main()
