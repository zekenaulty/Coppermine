"""#390: a Project Table remembers its Find search until it is cleared or the player logs out.

python scenarios/project_find_memory.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it at the title screen, or in any world (it saves and quits first). It makes a Creative Superflat world
(seed 390) with a placed Project Table at (0, -60, 3), fitted with a Barrel Drawer and stocked with oak log, oak
planks, stone, birch log, dark oak planks and cobblestone. Find "oak" should leave the three oak items.

Placed table, in order (each step records whether Find is open and which items the drawer shows):
  typed        Find, then type "oak"
  jei          R over JEI's ingredient list opens its recipe view; Escape returns (R over a drawer slot sorts it)
  sides        More… > Item sides, then ‹ Tasks > Workbench
  reopened     close the table, put oak saplings in the drawer, open it again: the search applies to them
  right_click  right-click the Find field: the search clears, Find stays open
  after_clear  close and reopen: the whole drawer, Find closed
  rejoined     Find "oak" again, Save and Quit, rejoin, open: the whole drawer, Find closed
Belt workbench, in survival: crouch-use the placed table holding a Project Table, then a Barrel Drawer, with a Work
Belt in the off hand; swap the belt to the main hand (F) and use it, which opens the belt's workbench, the same
table E opens when the belt is worn. Ctrl+Shift-click oak log, oak planks, stone and birch log into its drawer, Find
"oak", close, use the belt again:
  worn_typed, worn_reopened
Frames: P*-*.png. report.json holds every step.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import mcbotty  # noqa: E402
import ui  # noqa: E402
from field_manual import say  # noqa: E402
from origin_waypoint import quit_to_title  # noqa: E402
from storage_kit_repaint import rejoin  # noqa: E402

T = "0 -60 3"
STOCK = (("oak_log", 5), ("oak_planks", 12), ("stone", 20), ("birch_log", 3), ("dark_oak_planks", 4), ("cobblestone", 30))
AIM = "tp @s 0.5 -60 1.5 0 29.2"
TABLE = "ProjectTableScreen"


def widgets(session):
    return list(mcbotty.walk(session.screen()))


def find_box(session):
    return next((w for _, w in widgets(session) if mcbotty.label_of(w).startswith("Find drawer")), None)


def view(session):
    """Whether Find is open, the focused widget, and the items the drawer shows (short ids)."""
    screen = session.screen()
    box = next((w for _, w in mcbotty.walk(screen) if mcbotty.label_of(w).startswith("Find drawer")), None)
    return {"screen": (screen.get("class") or "").split(".")[-1],
            "find_open": bool(box and box.get("visible")),
            "focused": (screen.get("focused_class") or "").split(".")[-1],
            "shown": sorted({s["item"]["id"].split(":")[1] for s in screen.get("slots", [])
                             if s.get("active") and not s["item"]["empty"]})}


def close(session):
    for _ in range(3):
        if not session.screen_class():
            return
        session.act("close", "raw-key", "key.keyboard.escape", "click")
        time.sleep(0.6)


def open_table(session):
    session.act("open", "command", AIM)
    time.sleep(0.8)
    session.act("open", "key", "key.use", "click")
    time.sleep(1.5)
    if not session.screen_class().endswith(TABLE):
        raise SystemExit(f"the Project Table did not open: {session.screen_class()}")


def find(session, text):
    """Type text into Find: open it with its button, or, if a remembered search already shows it, select its text."""
    box = find_box(session)
    if box and box.get("visible"):
        session.act("find", "mouse", "click", "--x", box["x"] + 20, "--y", box["y"] + 6)
        time.sleep(0.3)
        session.act("find", "raw-key", "key.keyboard.left.control", "down")
        session.act("find", "raw-key", "key.keyboard.a", "click")
        session.act("find", "raw-key", "key.keyboard.left.control", "up")
    else:
        session.click("find", "Find")
    time.sleep(0.5)
    session.act("find", "text", text)
    time.sleep(0.8)


def slot_point(session, item):
    """GUI point over the first visible slot holding item. The Find field sits at the panel's (7, 2)."""
    box = find_box(session)
    left, top = box["x"] - 7, box["y"] - 2
    slot = next(s for s in session.screen().get("slots", []) if s.get("active") and s["item"]["id"] == item)
    return left + slot["x"] + 8, top + slot["y"] + 8


def store(session, item):
    """Ctrl+Shift-click: in the belt's workbench this stores into the drawer. A plain Shift-click there moves between
    the hotbar and the backpack instead (#132)."""
    x, y = slot_point(session, item)
    session.act("stock", "raw-key", "key.keyboard.left.control", "down")
    session.act("stock", "raw-key", "key.keyboard.left.shift", "down")
    session.act("stock", "mouse", "click", "--x", x, "--y", y)
    session.act("stock", "raw-key", "key.keyboard.left.shift", "up")
    session.act("stock", "raw-key", "key.keyboard.left.control", "up")
    time.sleep(0.4)


def placed(session, report):
    open_table(session)
    report["before"] = view(session)
    find(session, "oak")
    report["typed"] = view(session)
    session.frame("P1-typed", 3)

    session.act("jei", "raw-key", "key.keyboard.escape", "click")  # unfocus Find: JEI ignores keys while it has focus
    time.sleep(0.5)
    report["unfocused"] = view(session)
    # R over a menu slot is Coppermine's sort key (SortShortcut), so JEI's R works only over JEI's own ingredient list,
    # on the right of the screen. Its cells touch, so any point inside the grid is over an item; near the right edge
    # and below the page arrows is inside it on every layout seen so far.
    width = session.screen().get("gui_width", 640)
    session.act("jei", "mouse", "move", "--x", width - 60, "--y", 100)
    time.sleep(0.6)
    session.frame("P2-jei-hover", 3)
    session.act("jei", "raw-key", "key.keyboard.r", "click")
    time.sleep(1.2)
    report["jei_screen"] = session.screen_class().split(".")[-1]
    session.act("jei", "mouse", "move", "--x", 4, "--y", 4)
    session.frame("P2-jei", 3)
    if report["jei_screen"].endswith(TABLE):
        # JEI did not open, and Find is unfocused, so Escape would close the table.
        report["jei"] = "not opened"
    else:
        session.act("jei", "raw-key", "key.keyboard.escape", "click")
        time.sleep(1.2)
        report["jei"] = view(session)
        session.frame("P3-after-jei", 3)

    session.click("sides", "More…")
    time.sleep(0.5)
    session.click("sides", "Item sides")
    time.sleep(0.8)
    report["sides_open"] = view(session)
    session.click("sides", "‹ Tasks")
    time.sleep(0.5)
    session.click("sides", "Workbench")
    time.sleep(0.8)
    report["sides"] = view(session)

    close(session)
    session.act("away", "command", f"item replace block {T} container.15 with minecraft:oak_sapling 2")
    time.sleep(0.5)
    open_table(session)
    report["reopened"] = view(session)
    session.frame("P4-reopened", 3)

    box = find_box(session)
    session.act("clear", "mouse", "click", "--x", box["x"] + 20, "--y", box["y"] + 6, "--button", 1)
    time.sleep(0.8)
    report["right_click"] = view(session)
    session.frame("P5-right-clicked", 3)
    close(session)
    open_table(session)
    report["after_clear"] = view(session)

    find(session, "oak")
    report["before_rejoin"] = view(session)
    close(session)
    rejoin(session)
    open_table(session)
    report["rejoined"] = view(session)
    session.frame("P6-rejoined", 3)
    close(session)


def use_belt(session):
    """Use the belt held in the main hand, looking up: it opens the belt's workbench, the same table E opens when worn."""
    session.act("worn", "command", "tp @s 0.5 -60 -2.5 180 -60")
    time.sleep(0.6)
    session.act("worn", "key", "key.use", "click")
    time.sleep(1.5)


def worn(session, report):
    """Fit a workshop socket, Project Table and Barrel Drawer to an off-hand belt at the placed table, swap it to the main hand with F,
    and open its workbench. Survival, as fitting consumes the parts."""
    for command in ("gamemode survival", "clear @s", "item replace entity @s weapon.offhand with coppermine:work_belt",
                    "item replace entity @s hotbar.0 with coppermine:foldstone_fitting",
                    "item replace entity @s hotbar.1 with coppermine:project_table",
                    "item replace entity @s hotbar.2 with coppermine:barrel_drawer", AIM):
        session.act("worn", "command", command)
        time.sleep(0.3)
    replies = []
    for slot in (1, 2, 3):
        session.act("worn", "key", f"key.hotbar.{slot}", "click")
        time.sleep(0.3)
        session.act("worn", "key", "key.sneak", "down")
        time.sleep(0.3)
        log = Path(session.game_dir) / "logs" / "latest.log"
        mark = len(log.read_text(encoding="utf-8", errors="replace"))
        session.act("worn", "key", "key.use", "click")
        time.sleep(1)
        session.act("worn", "key", "key.sneak", "up")
        text = log.read_text(encoding="utf-8", errors="replace")[mark:]
        replies += [line.split("[CHAT] ", 1)[1] for line in text.splitlines() if "[CHAT] " in line]
    report["worn_fitting"] = replies
    for command in ("item replace entity @s hotbar.2 with minecraft:oak_log 6",
                    "item replace entity @s hotbar.3 with minecraft:oak_planks 9",
                    "item replace entity @s hotbar.4 with minecraft:stone 7",
                    "item replace entity @s hotbar.5 with minecraft:birch_log 2"):
        session.act("worn", "command", command)
        time.sleep(0.3)
    session.act("worn", "key", "key.hotbar.9", "click")
    time.sleep(0.3)
    session.act("worn", "key", "key.swapOffhand", "click")
    time.sleep(0.8)
    use_belt(session)
    report["worn_screen"] = session.screen_class().split(".")[-1]
    if not report["worn_screen"].endswith(TABLE):
        close(session)
        return
    for item in ("oak_log", "oak_planks", "stone", "birch_log"):
        store(session, f"minecraft:{item}")
    report["worn_stocked"] = view(session)
    find(session, "oak")
    report["worn_typed"] = view(session)
    session.frame("P7-worn-typed", 3)
    close(session)
    use_belt(session)
    report["worn_reopened"] = view(session)
    session.frame("P8-worn-reopened", 3)
    close(session)


def slot_count(session, item):
    """Count of item in the first visible menu slot holding it, or 0."""
    for slot in session.screen().get("slots", []):
        if slot.get("active") and slot["item"]["id"] == item:
            return slot["item"].get("count", 1)
    return 0


def worn_extras(session, report):
    """#390's right-click and tooltip lines, in the combined belt view, with "oak" remembered from worn():
      field_tip      the Find field's tooltip
      carried        holding a picked-up stack, right-click the field: the search clears, and the stack is neither
                     dropped nor split into a slot
      right_click    right-click the field: cleared, Find open and focused, the whole drawer back
      reopened       close and reopen: still cleared
      button_tip     the Find button's tooltip
      outside        right-click a backpack stack: it still picks up half, as usual"""
    from field_manual import say
    session.act("extras", "command", "item replace entity @s inventory.0 with minecraft:cobblestone 8")
    time.sleep(0.4)
    use_belt(session)
    report["extras_start"] = view(session)
    box = find_box(session)
    if not (box and box.get("visible")):
        report["extras"] = "Find was not open with the remembered search"
        close(session)
        return
    fx, fy = box["x"] + 20, box["y"] + 6
    session.act("tip", "mouse", "move", "--x", fx, "--y", fy)
    time.sleep(0.8)
    session.frame("P9-worn-field-tip", 3)

    # Pick the cobblestone up, right-click the field while carrying it, then put it back where it was.
    cx, cy = slot_point(session, "minecraft:cobblestone")
    session.act("carried", "mouse", "click", "--x", cx, "--y", cy)
    time.sleep(0.4)
    picked = slot_count(session, "minecraft:cobblestone") == 0
    session.act("carried", "mouse", "click", "--x", fx, "--y", fy, "--button", 1)
    time.sleep(0.6)
    report["carried_view"] = view(session)
    session.frame("P10-worn-carried-right-click", 3)
    session.act("carried", "mouse", "click", "--x", cx, "--y", cy)
    time.sleep(0.4)
    back = slot_count(session, "minecraft:cobblestone")
    dropped = "Test passed" in " ".join(say(session, "carried", "execute if entity @e[type=item,distance=..8]"))
    report["carried"] = {"picked_up": picked, "back_in_slot": back, "dropped_item": dropped,
                         "pass": picked and back == 8 and not dropped}

    # The search is already clear; type it again so this right-click is judged on its own.
    find(session, "oak")
    report["extras_typed"] = view(session)
    session.act("clear", "raw-key", "key.keyboard.escape", "click")  # unfocus, as a player clicking elsewhere would
    time.sleep(0.4)
    session.act("clear", "mouse", "click", "--x", fx, "--y", fy, "--button", 1)
    time.sleep(0.6)
    report["extras_right_click"] = view(session)
    session.frame("P11-worn-right-clicked", 3)
    close(session)
    use_belt(session)
    report["extras_reopened"] = view(session)

    button = next((w for _, w in widgets(session) if mcbotty.label_of(w) == "Find"), None)
    if button:
        session.act("tip", "mouse", "move", "--x", button["x"] + button["width"] // 2, "--y", button["y"] + 6)
        time.sleep(0.8)
        session.frame("P12-worn-find-button-tip", 3)
    report["find_button_seen"] = bool(button)

    cx, cy = slot_point(session, "minecraft:cobblestone")
    session.act("outside", "mouse", "click", "--x", cx, "--y", cy, "--button", 1)
    time.sleep(0.4)
    half_left = slot_count(session, "minecraft:cobblestone")
    session.act("outside", "mouse", "click", "--x", cx, "--y", cy)
    time.sleep(0.4)
    report["outside"] = {"left_after_right_click": half_left, "after_putting_back": slot_count(session, "minecraft:cobblestone"),
                         "pass": half_left == 4 and slot_count(session, "minecraft:cobblestone") == 8}
    close(session)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {}
    if session.status().get("in_world"):
        quit_to_title(session)
    session.create_world("390")
    for command in ("gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 6000",
                    "weather clear", "clear @s",
                    f'setblock {T} coppermine:project_table{{BarrelDrawerFittings:[{{id:"coppermine:barrel_drawer",count:1}}]}}'):
        session.act("setup", "command", command)
        time.sleep(0.3)
    for index, (item, count) in enumerate(STOCK):
        session.act("setup", "command", f"item replace block {T} container.{9 + index} with minecraft:{item} {count}")
    try:
        placed(session, report)
        worn(session, report)
        worn_extras(session, report)
    finally:
        out = Path(args.evidence) / "report.json"
        out.write_text(json.dumps(report, indent=1), encoding="utf-8")
    print("RESULT", json.dumps(report))


if __name__ == "__main__":
    main()
