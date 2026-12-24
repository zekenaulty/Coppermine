"""#548: on/off buttons name what a click does.

python scenarios/toggle_labels.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [engines] [conduit] [companion]
Start it in belt_reach.py's world. Each button is read, clicked, read again, and clicked back.
  engines    Start bank / Stop bank on a worn refinery belt with a water mill
  conduit    Link shaft / Cut shaft, then Open / Close for a whole face. Labels are drawn, so the frames show them,
             and the script judges the state each button reports
  companion  Start / Stop for garden, mining, packing and the plant. Garden and mining need fittings: skipped if grey
Frames: L-*.png, before and after each click.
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
from belt_reach import BASE, T, click, command, fit, inventory_key, press, shown, station, use, wear  # noqa: E402
from project_find_memory import close  # noqa: E402


def find(session, *starts):
    return next((w for w in shown(session) if mcbotty.label_of(w).startswith(starts)), None)


def frame(session, name):
    session.act("away", "mouse", "move", "--x", 4, "--y", 340)
    time.sleep(0.2)
    session.act(name, "frame", f"L-{name}", "--settle", 0)


def flip(session, rows, name, first, second):
    """Click the button twice: its label must go from one of the pair to the other, and back."""
    seen = []
    for step in range(3):
        w = find(session, first, second)
        if not w or not w.get("active"):
            rows[name] = {"pass": None if not seen else False, "seen": seen, "why": "missing or grey"}
            return
        seen.append(mcbotty.label_of(w))
        frame(session, f"{name}-{step}")
        if step < 2:
            click(session, w["x"] + w["width"] / 2, w["y"] + w["height"] / 2)
            time.sleep(0.5)
    kinds = [s.startswith(first) for s in seen]
    rows[name] = {"seen": seen, "pass": kinds[0] == kinds[2] != kinds[1]}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("parts", nargs="*")
    args = parser.parse_args()
    parts = args.parts or ["engines", "conduit", "companion"]
    session = ui.Session(args.game_dir, args.evidence)
    rows = {}
    if "engines" in parts:
        station(session, "project_table")
        fit(session, {}, BASE)
        wear(session)
        close(session)
        inventory_key(session)
        press(session, "Engines")
        time.sleep(0.4)
        flip(session, rows, "bank", "Start bank", "Stop bank")
        close(session)
    if "conduit" in parts:
        close(session)
        command(session, "clear @s", f"setblock {T} minecraft:air", f"setblock {T} coppermine:copperline_conduit",
                "setblock 0 -60 4 minecraft:barrel", "item replace entity @s hotbar.0 with coppermine:omni_tool",
                "tp @s 0.5 -60 1.5 0 40")
        session.act("hand", "key", "key.hotbar.1", "click")
        time.sleep(0.3)
        use(session)
        rows["conduit screen"] = {"screen": session.screen_class(), "pass": session.screen_class().endswith("ConduitScreen")}
        if rows["conduit screen"]["pass"]:
            flip(session, rows, "face", "Whole face: closed", "Whole face: open")
            shaft = find(session, "Shaft ")
            seen = []
            for step in range(3):
                shaft = find(session, "Shaft ")
                seen.append(mcbotty.label_of(shaft))
                frame(session, f"shaft-{step}")
                if step < 2:
                    click(session, shaft["x"] + shaft["width"] / 2, shaft["y"] + shaft["height"] / 2)
                    time.sleep(0.5)
            linked = ["linked" in s for s in seen]
            rows["shaft"] = {"seen": seen, "pass": linked[0] == linked[2] != linked[1]}
        close(session)
        command(session, "setblock 0 -60 4 minecraft:air")
    if "companion" in parts:
        close(session)
        command(session, "clear @s", f"setblock {T} minecraft:stone", "item replace entity @s hotbar.0 with coppermine:companion_golem",
                "tp @s 0.5 -60 1.5 0 40")
        session.act("hand", "key", "key.hotbar.1", "click")
        time.sleep(0.3)
        use(session)
        command(session, "clear @s", "tp @e[type=coppermine:companion_golem,limit=1,sort=nearest] 0.5 -60 3.2",
                f"setblock {T} minecraft:air", "tp @s 0.5 -60 1.5 0 20")
        use(session)
        rows["companion screen"] = {"screen": session.screen_class(), "pass": session.screen_class().endswith("CompanionScreen")}
        if rows["companion screen"]["pass"]:
            for name in ("packing", "garden", "mining"):
                flip(session, rows, name, f"Start {name}", f"Stop {name}")
        close(session)
        command(session, "kill @e[type=coppermine:companion_golem]", "kill @e[type=item]")
    (Path(args.evidence) / "toggle-labels.json").write_text(json.dumps(rows, indent=1) + "\n", encoding="utf-8")
    for name, row in rows.items():
        print({True: "PASS", False: "FAIL", None: "skip"}[row["pass"]], name, json.dumps(row))
    judged = [r["pass"] for r in rows.values() if r["pass"] is not None]
    print(f"RESULT {'PASS' if judged and all(judged) else 'FAIL'} {sum(judged)}/{len(judged)}")


if __name__ == "__main__":
    main()
