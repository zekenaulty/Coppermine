"""#534: refused actions on the Work Belt say why.

python scenarios/belt_notices.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it in belt_reach.py's world. The bridge can't read drawn text or tooltips, so the frames are the evidence for
those; the script itself judges the chat lines and that no refused item moved.
  fit      crouch-use a Resonant Belt Magnet and an Industrial Storage Matrix with the refinery belt in the offhand:
           each refusal names the next step, not a fitted table
  tabs     N1 hovers the grey Production tab, N2 a grey tab while carrying a log
  belt     N3 clicks the worn belt while carrying another belt: they swap (#544), and swapping again restores the first
  open     N4 Shift-clicks the worn belt: it stays
  full     N5 stores a new kind into a full belt with the storage key: it stays in the bag
           N6 presses + Belt with it: it stays on the cursor
           N7 shows the Request page for a sheet the full belt has no room for
  request  Q2 orders a sheet, then looks at the Request page while the order book is full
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
from belt_reach import (BASE, click, command, dock, fit, holding, inventory_key, named, press, queue, shift_use,  # noqa: E402
                        slot_at, station, wear)
from project_find_memory import close  # noqa: E402

BELT, COAL = "coppermine:work_belt", "minecraft:coal"


def kinds(session, cells):
    """Item ids for the belt's cells: plain blocks and items that stack and that nothing here uses."""
    colors = ("white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black").split()
    names = [f"minecraft:{c}_{kind}" for kind in ("wool", "concrete", "terracotta", "stained_glass", "dye", "carpet")
             for c in colors]
    return names[:cells]


def keys(session, action, *names):
    for name in names:
        session.act("keys", "raw-key", f"key.keyboard.left.{name}", action)
        time.sleep(0.05)


def store(session, index):
    keys(session, "down", "control", "shift")
    click(session, *slot_at(session, index))
    keys(session, "up", "shift", "control")


def hover(session, widget):
    session.act("hover", "mouse", "move", "--x", widget["x"] + widget["width"] / 2, "--y", widget["y"] + widget["height"] / 2)
    time.sleep(0.6)


def frame(session, name):
    session.act(name, "frame", name, "--settle", 0)


def worn_slot(session):
    insert = next(w for w in session.widgets() if mcbotty.label_of(w) == "+ Belt")
    return insert["x"] + 23, insert["y"] - 46


def bag(session, item):
    return sum(i["count"] for i in session.state()["player"]["inventory"] if not i["empty"] and i["id"] == item)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {}
    station(session, "project_table")
    fit(session, report, BASE)
    mark = session.chat_mark()
    for part in ("resonant_belt_magnet", "industrial_storage_matrix"):
        command(session, f"item replace entity @s hotbar.0 with coppermine:{part}")
        shift_use(session)
    said = [line for line in session.chat_since(mark) if "Fit " in line]
    report["fit"] = {"said": said, "pass": len(said) == 2 and "Focused Belt Magnet first" in said[0]
                     and "Storage Matrix first" in said[1]}
    wear(session)
    command(session, "clear @s", f"item replace entity @s inventory.0 with {BELT}",
            f"item replace entity @s inventory.1 with minecraft:oak_log")
    inventory_key(session)
    hover(session, named(session, "Production"))
    frame(session, "N1-production")
    click(session, *slot_at(session, holding(session, "minecraft:oak_log")[0]))
    hover(session, named(session, "Fluids"))
    frame(session, "N2-carrying")
    close(session)
    inventory_key(session)
    before = session.screen_class()
    click(session, *slot_at(session, holding(session, BELT)[0]))
    click(session, *worn_slot(session))
    time.sleep(0.6)
    frame(session, "N3-swap")
    after = session.screen_class()
    close(session)
    row = {"screens": [before, after], "bag": bag(session, BELT)}
    inventory_key(session)
    row["screens"].append(session.screen_class())
    frame(session, "N3-new-belt")
    click(session, *slot_at(session, holding(session, BELT)[0]))
    click(session, *worn_slot(session))
    time.sleep(0.6)
    close(session)
    row["pass"] = (row["bag"] == bag(session, BELT) == 1
                   and [name.split(".")[-1] for name in row["screens"]] == ["ProjectTableScreen", "InventoryScreen", "BeltScreen"])
    report["belt"] = row
    inventory_key(session)
    keys(session, "down", "shift")
    click(session, *worn_slot(session))
    keys(session, "up", "shift")
    frame(session, "N4-open")
    report["open"] = {"pass": session.screen_class().endswith("ProjectTableScreen")}
    close(session)

    # Fill every cell but the last three with one of each kind, then dock a press and fill the rest.
    command(session, "clear @s", "item replace entity @s hotbar.1 with coppermine:press_golem",
            "item replace entity @s hotbar.2 with minecraft:iron_ingot 5")
    inventory_key(session)
    dock(session)
    store(session, holding(session, "minecraft:iron_ingot")[0])
    close(session)
    names = kinds(session, 96)
    for start in range(0, len(names), 27):
        for i, name in enumerate(names[start:start + 27]):
            session.act("fill", "command", f"item replace entity @s inventory.{i} with {name}")
        time.sleep(0.6)
        inventory_key(session)
        before = len(holding_bag(session))
        for index in holding_bag(session):
            store(session, index)
        left = len(holding_bag(session))
        close(session)
        report.setdefault("filled", []).append([before, left])
        if left:
            break
    command(session, "clear @s", f"item replace entity @s inventory.0 with {COAL} 12")
    inventory_key(session)
    coal = [i for i in holding(session, COAL) if i >= 37][0]
    store(session, coal)
    frame(session, "N5-full")
    click(session, *slot_at(session, coal))
    press(session, "+ Belt")
    frame(session, "N6-insert")
    close(session)
    time.sleep(0.4)
    report["full"] = {"filled": report["filled"][-1][1] > 0, "bag": bag(session, COAL)}
    report["full"]["pass"] = report["full"]["filled"] and report["full"]["bag"] == 12

    command(session, "clear @s", "item replace entity @s hotbar.2 with create:iron_sheet")
    inventory_key(session)
    press(session, "Request")
    time.sleep(0.5)
    sheet = slot_at(session, holding(session, "create:iron_sheet")[0])
    click(session, *sheet)
    ghost = next(w for w in session.widgets() if mcbotty.label_of(w) == "Quantity")
    click(session, ghost["x"] - 14, ghost["y"] + 2)
    click(session, *sheet)
    time.sleep(1.2)
    session.act("room", "mouse", "move", "--x", 4, "--y", 340)
    frame(session, "N7-no-room")
    close(session)

    station(session, "project_table")
    fit(session, report, BASE)
    wear(session)
    command(session, "item replace entity @s hotbar.1 with coppermine:press_golem",
            "item replace entity @s hotbar.2 with create:iron_sheet", "item replace entity @s hotbar.3 with minecraft:iron_ingot 16")
    inventory_key(session)
    dock(session)
    queue(session, report)
    report["queue"]["pass"] = report["queue"]["could_order"]
    close(session)
    (Path(args.evidence) / "report.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    steps = {k: v["pass"] for k, v in report.items() if isinstance(v, dict) and "pass" in v}
    print("RESULT", "PASS" if len(steps) == 5 and all(steps.values()) else "FAIL", json.dumps(steps), flush=True)


def holding_bag(session):
    """Menu indices of the bag and hotbar slots that hold anything, read once per call."""
    return [s["menu_index"] for s in session.screen()["slots"]
            if 37 <= s["menu_index"] < 73 and s.get("active") and not s["item"]["empty"]]


if __name__ == "__main__":
    main()
