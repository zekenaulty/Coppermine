"""#482: the belt's store gestures while its drawer shows a full page, a second page or a filtered view.

python scenarios/belt_store_views.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--server ADDRESS]
Start it at the title screen, or in any world (it saves and quits first). It makes a Superflat world (seed 482), fits a
Project Table and a Barrel Drawer to a Work Belt as belt_store_all.py does, and opens the belt's workbench in survival.
Its drawer then has more than one page of 27 cells, and holds four stacks of an item. In order:
  fill        Ctrl+Shift-click 26 different items: they take the first 26 cells of page 1, leaving one free
  last_cell   Ctrl+Shift+double-click birch logs: every birch log goes into page 1's last cell
  next_page   Ctrl+Shift+double-click oak logs while page 1 is shown and full: every oak log goes to page 2's first cell
  from_page_2 with page 2 shown, Ctrl+Shift+double-click new birch logs: they join the birch logs on page 1, not page 2
  filtered    Filters hides Building, so neither log shows. Ctrl+Shift+double-click new oak logs: they join the hidden
              oak logs, nothing else moves and the view stays filtered
  capacity    still filtered, more oak logs than the cell has room for: it fills to 256 and the rest stays put
  reset       Reset the filters: every stack is where it was put
  reopened    close and reopen the workbench: the same cells, now as the server sends them afresh. Page 2's frame shows the
              full cell's 256
  rapid       six fast Ctrl+Shift-clicks on one of five glass stacks: all 100 are stored once, in page 2's next cell
  resynced    close and reopen again: the server agrees
With --server it joins that flat-world QA server instead, where the player must be an operator, so every gesture is a
round trip and each reopening shows the server's own copy.
Every step checks the player's stacks, the exact cells and the loose stack no gesture may take (stone). The bridge
reports a drawer cell's count only up to one stack, so larger amounts are read from the frames and from what left the
player's slots.
Frames: V*-*.png. report.json holds every step and its verdict.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import mcbotty  # noqa: E402
import ui  # noqa: E402
from belt_store_all import first, fit_belt, player_slots, point, store_click, totals  # noqa: E402
from origin_waypoint import quit_to_title  # noqa: E402
from project_find_memory import TABLE, T, close, use_belt  # noqa: E402

PAGE = 27  # ProjectTableEntity.PAGE
CAPACITY = 256  # four stacks of 64, a drawer cell without Storage Matrices
# ProjectTableMenu.drawerMenuSlot: page 1 is menu slots 10-36, and later pages start at 82.
FILLERS = ("cobblestone", "dirt", "sand", "gravel", "andesite", "diorite", "granite", "tuff", "calcite", "clay_ball",
           "coal", "iron_ingot", "gold_ingot", "copper_ingot", "diamond", "emerald", "redstone", "lapis_lazuli",
           "quartz", "flint", "string", "feather", "leather", "bone", "gunpowder", "paper")


def ordinal(menu_index):
    return menu_index - 10 if menu_index < 37 else menu_index - 82 + PAGE


def drawer(session):
    """Drawer cell -> (item, count, at most one stack) for every occupied cell of every page, shown or not."""
    return {ordinal(s["menu_index"]): (s["item"]["id"].split(":")[1], s["item"].get("count", 1)) for s in session.screen().get("slots", [])
            if (10 <= s["menu_index"] < 37 or 82 <= s["menu_index"] < 82 + PAGE * 3) and not s["item"]["empty"]}


def shown(session):
    return sorted(s["item"]["id"].split(":")[1] for s in session.screen().get("slots", [])
                  if (10 <= s["menu_index"] < 37 or s["menu_index"] >= 82) and s.get("active")
                  and not s["item"]["empty"] and s["item"]["id"].split(":")[1] in FILLERS + ("birch_log", "oak_log"))


def give(session, stacks):
    for slot, item, count in stacks:
        session.act("give", "command", f"item replace entity @s {slot} with minecraft:{item} {count}")
        time.sleep(0.2)


def check(session, report, step, player, birch=0, oak=0, glass=0):
    """Record a step and compare the logs' cells and the player's stacks with what it should leave: birch in page 1's
    last cell, oak in page 2's first and glass in its second."""
    time.sleep(0.6)
    found = drawer(session)
    held = totals(player_slots(session))
    held.pop("work_belt", None)  # the open belt itself, in the hand
    cells = {cell: (item, min(count, 64)) for cell, item, count in
             ((PAGE - 1, "birch_log", birch), (PAGE, "oak_log", oak), (PAGE + 1, "glass", glass)) if count}
    logs = {cell: value for cell, value in found.items() if value[0].endswith("_log") or value[0] == "glass"}
    fillers = [found.get(i) for i in range(len(FILLERS))] == [(item, 1) for item in FILLERS]
    report[step] = {"logs": logs, "player": held, "fillers_in_place": fillers, "cells_used": len(found),
                    "shown": shown(session), "pass": logs == cells and held == player and fillers}
    print(step, "PASS" if report[step]["pass"] else "FAIL", json.dumps(report[step]))


def fill(session, report):
    session.act("fill", "command", "clear @s minecraft:oak_log")
    session.act("fill", "command", "clear @s minecraft:birch_log")
    session.act("fill", "command", "clear @s minecraft:stone")
    slots = [f"inventory.{i}" for i in range(26)]
    give(session, [(slot, item, 1) for slot, item in zip(slots, FILLERS)] + [("hotbar.4", "stone", 20)])
    use_belt(session)
    report["screen"] = session.screen_class().split(".")[-1]
    if not report["screen"].endswith(TABLE):
        raise SystemExit(f"the belt's workbench did not open: {report['screen']}")
    for button in ("Filters", "Reset", "Done"):  # the client remembers filters, so an earlier run's may still be on
        press(session, "fill", button)
    for item in FILLERS:
        store_click(session, first(session, item), 1)
    check(session, report, "fill", {"stone": 20})
    session.frame("V1-fill", 3)


def restock(session, stacks):
    """Commands need the chat screen closed, so close the workbench, hand over the stacks and open it again."""
    close(session)
    give(session, stacks)
    use_belt(session)


def run(session, report):
    fit_belt(session, report)
    fill(session, report)

    restock(session, [("inventory.0", "birch_log", 10), ("inventory.9", "birch_log", 7), ("hotbar.6", "birch_log", 2),
                      ("inventory.2", "oak_log", 40), ("inventory.14", "oak_log", 30), ("hotbar.2", "oak_log", 6)])
    store_click(session, first(session, "birch_log"), 2)
    check(session, report, "last_cell", {"stone": 20, "oak_log": 76}, birch=19)
    session.frame("V2-last-cell", 3)
    store_click(session, first(session, "oak_log"), 2)
    check(session, report, "next_page", {"stone": 20}, birch=19, oak=76)
    session.frame("V3-next-page", 3)

    restock(session, [("inventory.3", "birch_log", 12), ("hotbar.5", "birch_log", 5)])
    page_wheel(session)
    report["page_2_shows"] = shown(session)
    store_click(session, first(session, "birch_log"), 2)
    check(session, report, "from_page_2", {"stone": 20}, birch=36, oak=76)
    report["from_page_2"]["pass"] &= report["page_2_shows"] == ["oak_log"]
    session.frame("V4-from-page-2", 3)

    restock(session, [("inventory.5", "oak_log", 50), ("hotbar.1", "oak_log", 9)])
    press(session, "filter", "Filters")
    for _ in range(2):  # Any, Only, Hide
        press(session, "filter", "Building")
    session.frame("V5-filter-panel", 3)
    press(session, "filter", "Done")
    time.sleep(0.6)
    report["filtered_shows"] = shown(session)
    store_click(session, first(session, "oak_log"), 2)
    check(session, report, "filtered", {"stone": 20}, birch=36, oak=135)
    hidden = not any(i.endswith("_log") for i in report["filtered_shows"] + report["filtered"]["shown"])
    report["filtered"]["pass"] &= hidden and bool(report["filtered_shows"])
    session.frame("V6-filtered", 3)

    stored = 40 + 30 + 6 + 50 + 9
    extra = [("inventory.6", "oak_log", 64), ("inventory.7", "oak_log", 64), ("hotbar.7", "oak_log", 30)]
    restock(session, extra)
    left = stored + 158 - CAPACITY
    store_click(session, first(session, "oak_log"), 2)
    check(session, report, "capacity", {"stone": 20, "oak_log": left}, birch=36, oak=CAPACITY)
    session.frame("V7-capacity", 3)

    press(session, "reset", "Filters")
    press(session, "reset", "Reset")
    press(session, "reset", "Done")
    check(session, report, "reset", {"stone": 20, "oak_log": left}, birch=36, oak=CAPACITY)
    session.frame("V8-reset", 3)
    close(session)
    use_belt(session)
    check(session, report, "reopened", {"stone": 20, "oak_log": left}, birch=36, oak=CAPACITY)
    page_wheel(session)
    session.act("page", "mouse", "move", "--x", 4, "--y", 4)  # no tooltip over the count
    session.frame("V9-reopened-page-2", 3)

    restock(session, [("inventory.1", "glass", 20), ("inventory.8", "glass", 20), ("inventory.17", "glass", 20),
                      ("inventory.23", "glass", 20), ("hotbar.3", "glass", 20)])
    store_click(session, first(session, "glass"), 6)
    held = {"stone": 20, "oak_log": left}
    check(session, report, "rapid", held, birch=36, oak=CAPACITY, glass=100)
    close(session)
    use_belt(session)
    check(session, report, "resynced", held, birch=36, oak=CAPACITY, glass=100)
    page_wheel(session)
    session.act("page", "mouse", "move", "--x", 4, "--y", 4)
    session.frame("V10-resynced-page-2", 3)
    close(session)


def press(session, step, text):
    """Click a visible button by the last word of its label (a chosen filter gains a mark); the closed filter panel's buttons stay on the screen, hidden."""
    w = next((w for w in session.widgets() if w.get("visible") and mcbotty.label_of(w).split()[-1:] == [text]), None)
    if not w:
        raise SystemExit(f"{step}: no visible {text!r} button")
    session.act(step, "mouse", "click", "--x", w["x"] + w["width"] / 2, "--y", w["y"] + w["height"] / 2)
    time.sleep(0.5)


def page_wheel(session):
    """One notch down over the drawer turns to the next page."""
    x, y = point(session, 10)  # the drawer's first cell
    session.act("page", "mouse", "move", "--x", x, "--y", y)
    session.act("page", "mouse", "scroll", "--x", x, "--y", y, "--scroll", -1)
    time.sleep(0.8)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--server", help="address of a running flat-world QA server to join instead")
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {}
    if args.server:
        session.join_server(args.server)
        close(session)
    else:
        if session.status().get("in_world"):
            close(session)
            quit_to_title(session)
        session.create_world("482")
    for command in ("gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 6000",
                    "weather clear", "clear @s", f"setblock {T} coppermine:project_table"):
        session.act("setup", "command", command)
        time.sleep(0.3)
    try:
        run(session, report)
    finally:
        steps = [v["pass"] for v in report.values() if isinstance(v, dict) and "pass" in v]
        report["pass"] = len(steps) == 10 and all(steps)
        out = Path(args.evidence) / "report.json"
        out.write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    print("RESULT", "PASS" if report["pass"] else "FAIL")


if __name__ == "__main__":
    main()
