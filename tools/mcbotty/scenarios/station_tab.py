"""#546: from the other top tabs, Station reopens the task last used.

python scenarios/station_tab.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [belt] [placed]
Start it in belt_reach.py's world.
  belt    a worn belt with every fitting: each task, then two of the top tabs, then Station. Golems also leaves by Orders
  placed  a placed Project Table: Item sides and the Workbench, by way of Reserves
A row passes when Station leads back to the task it started from, read from the greyed button on the left.
Frames: S-*.png, taken after Station.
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
from belt_reach import (AIM, EXTRA, PARTS, TASKS, TOP, command, dock, fit, inventory_key, named, press,  # noqa: E402
                        shown, station, use, wear)
from project_find_memory import close  # noqa: E402


def task(session):
    """The open task: the one button on the left that is greyed."""
    lit = [mcbotty.label_of(w) for w in shown(session)
           if w["width"] == 62 and mcbotty.label_of(w) in TASKS + EXTRA and not w.get("active")]
    return lit[0] if len(lit) == 1 else lit


def go(session, label):
    if named(session, label, 62) is None:
        press(session, "‹ Tasks" if label in TASKS else "More…")
    if not press(session, label, 62):
        return False
    time.sleep(0.4)
    return True


def row(session, rows, where, label, route):
    if task(session) != label and not go(session, label):
        rows[f"{where}: {label}"] = {"pass": None, "why": "not on this station"}
        return
    start, ends = task(session), []
    for tab in route:
        pressed = press(session, tab)
        time.sleep(0.4)
        ends.append(task(session) == [] if pressed else f"no {tab}")
    press(session, "Station")
    time.sleep(0.4)
    back = task(session)
    name = f"{where}-{label}-{'-'.join(route)}".lower().replace(" ", "-")
    session.act(name, "frame", f"S-{name}", "--settle", 0)
    rows[f"{where}: {label} > {' > '.join(route)}"] = {"start": start, "left": ends, "back": back,
                                                       "pass": start == back == label and all(e is True for e in ends)}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("where", nargs="*", default=[])
    args = parser.parse_args()
    evidence = Path(args.evidence)
    evidence.mkdir(parents=True, exist_ok=True)
    session = ui.Session(args.game_dir, args.evidence)
    rows, report = {}, {}
    station(session, "project_table")
    if "belt" in (args.where or ["belt"]):
        fit(session, report, PARTS["full"])
        wear(session)
        close(session)
        command(session, "item replace entity @s hotbar.1 with coppermine:press_golem")
        inventory_key(session)
        dock(session)
        tabs = [t for t in TOP if (named(session, t) or {}).get("active")]
        for i, label in enumerate(TASKS + EXTRA):
            row(session, rows, "belt", label, [tabs[i % len(tabs)], tabs[(i + 1) % len(tabs)]])
        row(session, rows, "belt", "Golems", ["Orders"])
        close(session)
    if "placed" in (args.where or ["placed"]):
        command(session, AIM)
        session.act("open", "key", "key.hotbar.9", "click")
        time.sleep(0.2)
        use(session)
        for label in ("Item sides", "Workbench"):
            row(session, rows, "placed", label, ["Reserves"])
        close(session)
    (evidence / "station-tab.json").write_text(json.dumps(rows, indent=1) + "\n")
    for name, result in rows.items():
        print({True: "PASS", False: "FAIL", None: "skip"}[result["pass"]], name, json.dumps(result))
    judged = [r["pass"] for r in rows.values() if r["pass"] is not None]
    print(f"RESULT {'PASS' if judged and all(judged) else 'FAIL'} {sum(judged)}/{len(judged)}")
    return 0 if judged and all(judged) else 1


if __name__ == "__main__":
    raise SystemExit(main())
