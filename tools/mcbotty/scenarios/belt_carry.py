"""#484: a stack picked up from the belt is never lost, whatever ends the carry.

python scenarios/belt_carry.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [SURFACE ...]
Start it in belt_reach.py's world. Rows and counting follow belt_gestures.py: each starts with exactly 64 dirt in the belt,
on the Workbench or on the lower Belt tab of Engines, and passes when the bag, the belt and anything dropped hold 64 again.
  escape      carry the 64 and press Escape: all 64 go back to the belt (#542)
  escape_full the same with a full bag
  wheel       scroll up and down over the cell, with and without Shift, nothing carried
  spread      carry the 64, drag them with the left button over three belt cells
  ones        the same with the right button
  outside     carry the 64, left-click outside the window
  outside_one the same with the right button
  nether      carry the 64 into another dimension
  belt_gone   carry the 64 while the worn belt is taken away: the carried stack stays
  die_keep    carry the 64 and die with keepInventory on
  die_drop    carry the 64 and die with it off, then collect what dropped
Frames: C-*.png, taken right after the gesture. About a minute and a half per surface.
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
from belt_gestures import bag, drawer, raw, stock, surface  # noqa: E402
from belt_reach import AIM, BASE, click, command, fit, inventory_key, station, wear  # noqa: E402
from project_find_memory import close  # noqa: E402

ROWS = ("escape", "escape_full", "wheel", "spread", "ones", "outside", "outside_one", "nether", "belt_gone", "die_keep", "die_drop")


def drag(session, x, y, button):
    extra = ["--button", button] if button else []
    session.act("drag", "mouse", "down", "--x", x, "--y", y, *extra)
    for step in (18, 36):
        time.sleep(0.1)
        session.act("drag", "mouse", "move", "--x", x + step, "--y", y)
    time.sleep(0.1)
    session.act("drag", "mouse", "up", "--x", x + 36, "--y", y, *extra)


def respawn(session):
    for _ in range(20):
        button = next((w for w in session.widgets() if mcbotty.label_of(w) == "Respawn" and w.get("active")), None)
        if button:
            click(session, button["x"] + 100, button["y"] + 10)
            time.sleep(1)
        if not session.screen_class():
            return
        time.sleep(0.3)
    raise SystemExit(f"did not respawn: {session.screen_class()}")


def make(session, row, x, y):
    if row == "wheel":
        session.act("aim", "mouse", "move", "--x", x, "--y", y)
        for shift in (False, True):
            if shift:
                raw(session, "left.shift", "down")
            for way in (1, 1, -1, -1):
                session.act("wheel", "mouse", "scroll", "--x", x, "--y", y, "--scroll", way)
                time.sleep(0.15)
            if shift:
                raw(session, "left.shift", "up")
        return
    click(session, x, y)
    if row in ("spread", "ones"):
        drag(session, x, y, 1 if row == "ones" else 0)
    elif row in ("outside", "outside_one"):
        click(session, 100, 340, 1 if row == "outside_one" else 0)
    elif row == "escape_full":
        command(session, "give @s minecraft:cobblestone 2304")
    elif row == "nether":
        command(session, "execute in minecraft:the_nether run tp @s 0.5 128 0.5")
        time.sleep(3)
    elif row == "belt_gone":
        command(session, "curios clear @s")
    elif row.startswith("die"):
        command(session, f"gamerule keepInventory {'true' if row == 'die_keep' else 'false'}", "kill @s")
    time.sleep(0.6)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--rows", nargs="*", default=ROWS)
    parser.add_argument("surfaces", nargs="*", default=["Workbench", "Engines"])
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {}
    out = Path(args.evidence) / f"carry-{'-'.join(args.surfaces)}.json"
    fresh = False
    for name in args.surfaces:
        for row in args.rows:
            if not fresh:
                station(session, "project_table")
                fit(session, report, [p for p in BASE if p != "belt_magnet"])
                wear(session)
                fresh = True
            stock(session)
            x, y = surface(session, name)
            make(session, row, x, y)
            session.act(row, "frame", f"C-{name.lower()}-{row}", "--settle", 0)
            result = {}
            if row.startswith("die"):
                respawn(session)
            close(session)
            if row == "escape_full":
                command(session, "clear @s minecraft:cobblestone")
            if row == "nether":
                command(session, "execute at @s run tp @e[type=item,distance=..30] @s")
                time.sleep(2.5)
                command(session, "execute in minecraft:overworld run " + AIM)
                time.sleep(3)
            command(session, AIM, "tp @e[type=item] @s")
            time.sleep(2.5)
            result["bag_after"] = bag(session)
            if row in ("belt_gone", "die_drop"):  # the belt is off, and its 64 dirt were on the cursor
                fresh = False
                result["pass"] = result["bag_after"] == 64
            else:
                inventory_key(session)
                result["belt_after"] = drawer(session)
                result["pass"] = result["bag_after"] + result["belt_after"] == 64
                if row.startswith("escape"):  # closing returns the stack to its belt (#542)
                    result["pass"] = result["belt_after"] == 64
            report[f"{name} {row}"] = result
            print(name, row, json.dumps(result), flush=True)
            out.write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    close(session)
    command(session, "gamerule keepInventory false")
    rows = [r["pass"] for key, r in report.items() if key != "fitting"]
    print("RESULT", "PASS" if all(rows) else "FAIL", f"{sum(rows)}/{len(rows)}")


if __name__ == "__main__":
    main()
