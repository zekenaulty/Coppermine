"""#392: tiered chest and barrel capacity, scrolling, Find, Sort and the block-above rule, in the real screen.

python scenarios/storage_slots.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--world]
Start it in a Creative world with commands (or from the title screen with --world, which makes a Superflat one).
Frame names carry the GUI scale, so running it again at another guiScale adds a second set.

Capacity: each container is placed with an emerald in its first slot and a diamond in its last (by NBT, since
/item replace stops at container.53), opened, and scrolled to the end; the screen's own "Rows a-b of n" label and the
diamond in the last row show the capacity. Saves, per container:
  <tier>-<kind>-s<scale>-top, <tier>-<kind>-s<scale>-end
Then, on a Netherite chest with items spread through it:
  find-s<scale>-typed      Ctrl+F, then "note": both renamed notes marked, first and last rows, screen still open
  find-s<scale>-enter      Enter jumps to the note in the last row
  find-s<scale>-wrapped    Enter again wraps to the first
  find-s<scale>-hopper     a hopper under the chest takes the first note: its scrollbar mark goes
  find-s<scale>-hotkeys    "e", "1" and "q" typed into Find: still text, no item moved or dropped, screen open
  sort-key-s<scale>        R over a storage slot after clicking out of Find: the whole storage sorted
  sort-s<scale>            the Sort button on a fresh copy
  jei-chest-<n>-s<scale>   R over a Netherite chest in the creative hotbar, then Shift+Page Down through JEI's categories
  jei-kit-<n>-s<scale>     the same for a Netherite Storage Upgrade, ending on its information page
And the block-above rule, with stone on top:
  above-chest-s<scale>     a tiered chest refuses to open, like vanilla's
  above-barrel-s<scale>    an upright tiered barrel still opens from its side
It prints a JSON report of what the screens held, so the checks are not only visual.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402

POS = (0, -60, 2)
CAPACITY = {"wood": 27, "copper": 45, "iron": 54, "gold": 81, "diamond": 108, "netherite": 126}
KINDS = ("chest", "barrel")


def block_id(tier, kind):
    return f"minecraft:{kind}" if tier == "wood" else f"coppermine:{tier}_{kind}"


def item(slot, item_id, count=1, name=None):
    components = ',components:{"minecraft:custom_name":\'"%s"\'}' % name if name else ""
    return '{Slot:%db,id:"%s",count:%d%s}' % (slot, item_id, count, components)


def place(session, tier, kind, items, facing="north"):
    x, y, z = POS
    session.act("place", "command", f"setblock {x} {y} {z} minecraft:air")
    session.act("place", "command", f"setblock {x} {y} {z} {block_id(tier, kind)}[facing={facing}]")
    for entry in items:  # one at a time: commands stop at 256 characters
        session.act("place", "command", f"data modify block {x} {y} {z} Items append value {entry}")
    time.sleep(0.4)


def close(session):
    for _ in range(3):
        if not session.screen_class():
            return
        session.act("close", "raw-key", "key.keyboard.escape", "click")
        time.sleep(0.6)


def use(session):
    session.act("use", "key", "key.use", "click")
    time.sleep(1.2)
    return session.screen()


def stored(session):
    """The block's own Items as sorted (slot, item id, count): read from /data get in the client log, not the screen."""
    x, y, z = POS
    log = Path(session.game_dir) / "logs" / "latest.log"
    marker = "has the following block data:"
    seen = log.read_text(encoding="utf-8", errors="replace").count(marker)
    session.act("stored", "command", "gamerule sendCommandFeedback true")
    session.act("stored", "command", f"data get block {x} {y} {z} Items")
    text = ""
    for _ in range(30):
        time.sleep(0.2)
        text = log.read_text(encoding="utf-8", errors="replace")
        if text.count(marker) > seen:
            break
    session.act("stored", "command", "gamerule sendCommandFeedback false")
    line = text[text.rindex(marker):].splitlines()[0]
    items = []
    for body in top_level_compounds(line[line.index("[") + 1:] if "[" in line else ""):
        slot, item_id, count = (re.search(pattern, body) for pattern in (r"Slot: (\d+)b", r'id: "([^"]+)"', r"count: (\d+)"))
        if slot and item_id:
            items.append((int(slot.group(1)), item_id.group(1), int(count.group(1)) if count else 1))
    return sorted(items)


def top_level_compounds(text):
    """Each item compound of an SNBT list, whole, with any nested components inside it."""
    depth, start, quote = 0, 0, None
    for i, char in enumerate(text):
        if quote:
            quote = None if char == quote and text[i - 1] != "\\" else quote
        elif char in "\"'":
            quote = char
        elif char == "{":
            depth, start = depth + 1, i if depth == 0 else start
        elif char == "}":
            depth -= 1
            if depth == 0:
                yield text[start:i + 1]


def container_items(screen):
    """The container's visible slots as (window slot, item id, count), player inventory left out."""
    slots = screen.get("slots", [])[: max(0, screen.get("slots_total", 0) - 36)]
    return [(s["container_slot"], s["item"]["id"], s["item"]["count"]) for s in slots if not s["item"]["empty"]]


def away_point(screen):
    """An empty GUI point left of the panel, for clicking out of Find and parking the cursor off any tooltip."""
    find = next((c for c in screen.get("children", []) if c.get("message", "").startswith("Find")), None)
    left = (find["x"] - 8) if find else screen.get("gui_width", 427) // 4
    return max(4, left // 2), screen.get("gui_height", 240) // 2


def grid_point(screen):
    """A GUI point over the container grid: just above the Find box, or the screen's middle without one."""
    find = next((c for c in screen.get("children", []) if c.get("message", "").startswith("Find")), None)
    if find:
        return find["x"] + 81, find["y"] - 54
    return screen.get("gui_width", 427) // 2, screen.get("gui_height", 240) // 3


def run(session, world):
    if world:
        session.create_world("392")
    x, y, z = POS
    for command in ("gamemode creative", "gamerule sendCommandFeedback false", "time set 6000",
                    f"fill {x - 3} {y} {z - 3} {x + 3} {y + 3} {z + 3} minecraft:air",
                    f"fill {x - 3} {y - 1} {z - 3} {x + 3} {y - 1} {z + 3} minecraft:smooth_stone",
                    "clear @s"):
        session.act("setup", "command", command)
        time.sleep(0.3)
    scale = int(session.status().get("window", {}).get("gui_scale", 0))
    report = {"gui_scale": scale, "containers": {}}
    face_front = f"tp @s {x + 0.5} {y} {z - 1.5} 0 40"  # the use ray meets the front face, under anything on top
    for tier, capacity in CAPACITY.items():
        for kind in KINDS:
            name = f"{tier}-{kind}"
            close(session)
            place(session, tier, kind, [item(0, "minecraft:emerald"), item(capacity - 1, "minecraft:diamond"),
                                        item(capacity, "minecraft:redstone")])
            kept = stored(session)
            session.act(name, "command", face_front)
            screen = use(session)
            entry = {"title": screen.get("title"), "screen": (screen.get("class") or "").split(".")[-1],
                     "visible_rows": max(0, screen.get("slots_total", 0) - 36) // 9, "top": container_items(screen),
                     "stored": kept, "last_slot_kept": (capacity - 1, "minecraft:diamond", 1) in kept,
                     "past_end_dropped": all(slot < capacity for slot, _, _ in kept)}
            session.frame(f"{name}-s{scale}-top", 3)
            gx, gy = grid_point(screen)
            for _ in range(capacity // 9):
                session.act(name, "mouse", "scroll", "--x", str(gx), "--y", str(gy), "--scroll", "-1")
                time.sleep(0.15)
            time.sleep(0.5)
            entry["end"] = container_items(session.screen())
            session.frame(f"{name}-s{scale}-end", 3)
            report["containers"][name] = entry
    close(session)

    # Find and Sort on a Netherite chest with renamed notes in its first and last rows.
    spread = [item(0, "minecraft:paper", 1, "Ore Note"), item(7, "minecraft:cobblestone", 12), item(40, "minecraft:diamond", 2),
              item(63, "minecraft:oak_log", 5), item(88, "minecraft:diamond_block"), item(124, "minecraft:diamond", 3),
              item(125, "minecraft:paper", 1, "Ore Note")]
    place(session, "netherite", "chest", spread)
    session.act("find", "command", face_front)
    before = stored(session)
    screen = use(session)
    ax, ay = away_point(screen)
    session.act("find", "raw-key", "key.keyboard.left.control", "down")  # the bridge holds it in its own key table
    session.act("find", "raw-key", "key.keyboard.f", "click")
    session.act("find", "raw-key", "key.keyboard.left.control", "up")
    time.sleep(0.4)
    screen = session.screen()
    report["find_ctrl_f_focus"] = screen.get("focused_class", "")  # JEI's GuiTextFieldFilter here means JEI took it
    report["find_ctrl_f_focused"] = report["find_ctrl_f_focus"].endswith("EditBox")
    if not report["find_ctrl_f_focused"]:
        box = next(c for c in screen.get("children", []) if c.get("message", "").startswith("Find"))
        session.act("find", "mouse", "click", "--x", str(box["x"] + 8), "--y", str(box["y"] + 6))
        time.sleep(0.4)
    session.act("find", "mouse", "move", "--x", str(ax), "--y", str(ay))
    session.act("find", "text", "note")
    time.sleep(0.8)
    shown = lambda: {slot: item_id for slot, item_id, _ in container_items(session.screen())}  # noqa: E731
    report["find_typed"] = {"open": bool(session.screen().get("open")), "shown": shown()}
    session.frame(f"find-s{scale}-typed", 3)
    for step in ("enter", "wrapped"):  # the first note is in view: Enter goes to the last, then wraps to the first
        session.act("find", "raw-key", "key.keyboard.enter", "click")
        time.sleep(0.8)
        report[f"find_{step}"] = {"open": bool(session.screen().get("open")), "shown": shown()}
        session.frame(f"find-s{scale}-{step}", 3)
    x, y, z = POS
    session.act("find", "command", f"setblock {x} {y - 1} {z} minecraft:hopper")  # it pulls the first slot: a note
    time.sleep(0.25)
    session.act("find", "command", f"setblock {x} {y - 1} {z} minecraft:smooth_stone")
    time.sleep(0.8)
    session.frame(f"find-s{scale}-hopper", 3)
    after_hopper = stored(session)  # the hotkeys below are judged against this, so the hopper can't hide a loss
    session.act("find", "text", "e1q")
    time.sleep(0.6)
    screen = session.screen()
    report["find_hotkeys"] = {"open": bool(screen.get("open")), "focused": screen.get("focused_class", "")}
    session.frame(f"find-s{scale}-hotkeys", 3)
    after = stored(session)
    report["find_before"], report["find_after"] = before, after
    report["find_after_hopper"] = after_hopper
    report["hopper_took"] = [entry for entry in before if entry not in after_hopper]
    report["hopper_took_only_the_first_note"] = report["hopper_took"] == [(0, "minecraft:paper", 1)] \
        and [entry for entry in before if entry != (0, "minecraft:paper", 1)] == after_hopper
    report["find_moved_nothing"] = after_hopper == after
    session.act("sort", "mouse", "click", "--x", str(ax), "--y", str(ay))  # click out of Find to give keys back
    time.sleep(0.3)
    gx, gy = grid_point(screen)
    for _ in range(16):  # the screen moves one row per wheel event, whatever its size
        session.act("sort", "mouse", "scroll", "--x", str(gx), "--y", str(gy), "--scroll", "1")
        time.sleep(0.15)
    session.act("sort", "mouse", "move", "--x", str(gx), "--y", str(gy))  # over a storage slot
    session.act("sort", "raw-key", "key.keyboard.r", "click")  # the sort key sorts the whole storage
    time.sleep(0.8)
    session.act("sort", "mouse", "move", "--x", str(ax), "--y", str(ay))
    report["sort_key"] = stored(session)
    session.frame(f"sort-key-s{scale}", 3)
    close(session)
    place(session, "netherite", "chest", spread)
    screen = use(session)
    session.click("sort", "Sort")
    time.sleep(0.8)
    session.act("sort", "mouse", "move", "--x", str(ax), "--y", str(ay))
    report["sort_button"] = stored(session)
    session.frame(f"sort-s{scale}", 3)
    close(session)

    # JEI pages for the chest and its kit. R over a storage slot is the sort key, so look them up from the creative
    # hotbar, which the sort key leaves alone. JEI switches category on Shift+Page Down.
    session.act("jei", "command", "item replace entity @s hotbar.0 with coppermine:netherite_chest")
    session.act("jei", "command", "item replace entity @s hotbar.1 with coppermine:netherite_storage_upgrade")
    for index, name in enumerate(("chest", "kit")):
        session.act("jei", "key", "key.inventory", "click")
        time.sleep(1)
        screen = session.screen()
        left, top = (screen.get("gui_width", 640) - 195) // 2, (screen.get("gui_height", 360) - 136) // 2
        session.act("jei", "mouse", "move", "--x", str(left + 17 + 18 * index), "--y", str(top + 120))
        time.sleep(0.4)
        session.act("jei", "raw-key", "key.keyboard.r", "click")
        time.sleep(1.2)
        report[f"jei_{name}"] = (session.screen_class() or "").split(".")[-1]
        session.act("jei", "mouse", "move", "--x", "4", "--y", "4")
        for page in range(3):
            if page:
                session.act("jei", "raw-key", "key.keyboard.left.shift", "down")
                session.act("jei", "raw-key", "key.keyboard.page.down", "click")
                session.act("jei", "raw-key", "key.keyboard.left.shift", "up")
                time.sleep(0.8)
            session.frame(f"jei-{name}-{page + 1}-s{scale}", 3)
        close(session)
    session.act("jei", "command", "clear @s")

    # Stone on top: the chest stays shut, the upright barrel opens from its side.
    place(session, "iron", "chest", [])
    session.act("above", "command", f"setblock {x} {y + 1} {z} minecraft:stone")
    session.act("above", "command", face_front)
    report["above_chest_opened"] = bool(use(session).get("open"))
    session.frame(f"above-chest-s{scale}", 3)
    close(session)
    place(session, "iron", "barrel", [], facing="up")
    session.act("above", "command", f"setblock {x} {y + 1} {z} minecraft:stone")
    session.act("above", "command", f"tp @s {x + 0.5} {y} {z - 1.5} 0 40")
    screen = use(session)
    report["above_barrel_opened"] = bool(screen.get("open"))
    report["above_barrel_title"] = screen.get("title")
    session.frame(f"above-barrel-s{scale}", 3)
    close(session)
    session.act("done", "release-all")
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--world", action="store_true", help="make a Creative Superflat world from the title screen first")
    args = parser.parse_args()
    result = run(ui.Session(args.game_dir, args.evidence), args.world)
    out = Path(args.evidence) / f"report-s{result['gui_scale']}.json"
    out.write_text(json.dumps(result, indent=1), encoding="utf-8")
    print(json.dumps(result, indent=1))
    print("scenario complete")
