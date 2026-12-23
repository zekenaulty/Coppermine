"""#482: the belt workbench's storage key comes from Controls ("Belt storage", Coppermine Equipment).

python scenarios/belt_store_binding.py bind --game-dir runs/qa-client-NAME [--key key.keyboard.left.alt]
    Run while that client is stopped. Sets the binding in its options.txt; --key default resets it to Ctrl.
python scenarios/belt_store_binding.py run --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--key ...]
    Start it at the title screen, or in any world (it saves and quits first). It fits and opens the belt's workbench as
    belt_store_all.py does, with the storage key bound to --key (Left Alt unless given), then:
  hint      hover an oak log stack holding Shift: the tooltip names the bound key ("Alt+Shift-click: store in supplies")
  ctrl      Ctrl+Shift-click an oak log stack: nothing is stored, since Ctrl is no longer the storage key
  bound     hold the bound key and Shift, click an oak log stack: only that stack is stored
  bound_all hold the bound key and Shift, double-click another oak log stack: every oak log stack is stored
With --key bound to Shift, the hint says the shortcut is off, and Shift-click moves the stack between hotbar and
inventory as usual: nothing is stored.
Frames: R*-*.png. report.json holds the player's slot contents after every step.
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
from project_find_memory import TABLE, T, close, use_belt  # noqa: E402
from belt_store_all import first, fit_belt, point, record  # noqa: E402

OPTION = "key_key.coppermine.belt_store"


def bind(game_dir, key):
    """Write the binding into a stopped client's options.txt. The default key removes the line, as Reset does."""
    options = Path(game_dir) / "options.txt"
    lines = options.read_text(encoding="utf-8").splitlines() if options.is_file() else []
    lines = [line for line in lines if not line.startswith(OPTION + ":")]
    if key != "default":
        lines.append(f"{OPTION}:{key}")
    options.write_text("\n".join(lines) + "\n", encoding="utf-8")
    return lines[-1] if key != "default" else "default (Ctrl)"


def chord(session, menu_index, keys, clicks):
    """Hold these raw keys, click the slot once or twice in quick succession, then release them."""
    x, y = point(session, menu_index)
    session.act("chord", "mouse", "move", "--x", x, "--y", y)
    for key in keys:
        session.act("chord", "raw-key", key, "down")
    for _ in range(clicks):
        session.act("chord", "mouse", "click", "--x", x, "--y", y)
    for key in reversed(keys):
        session.act("chord", "raw-key", key, "up")
    time.sleep(0.8)


def run(session, report, key):
    fit_belt(session, report)
    use_belt(session)
    report["screen"] = session.screen_class().split(".")[-1]
    if not report["screen"].endswith(TABLE):
        raise SystemExit(f"the belt's workbench did not open: {report['screen']}")
    record(session, report, "before")

    x, y = point(session, first(session, "oak_log"))
    session.act("hint", "mouse", "move", "--x", x, "--y", y)
    session.act("hint", "raw-key", "key.keyboard.left.shift", "down")
    session.frame("R1-hint", 4)
    session.act("hint", "raw-key", "key.keyboard.left.shift", "up")

    chord(session, first(session, "oak_log"), ("key.keyboard.left.control", "key.keyboard.left.shift"), 1)
    record(session, report, "ctrl")
    session.frame("R2-ctrl", 3)

    chord(session, first(session, "oak_log"), (key, "key.keyboard.left.shift"), 1)
    record(session, report, "bound")
    session.frame("R3-bound", 3)

    chord(session, first(session, "oak_log"), (key, "key.keyboard.left.shift"), 2)
    record(session, report, "bound_all")
    session.frame("R4-bound-all", 3)
    close(session)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("mode", choices=("bind", "run"))
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence")
    parser.add_argument("--key", default="key.keyboard.left.alt")
    args = parser.parse_args()
    if args.mode == "bind":
        print("BOUND", bind(args.game_dir, args.key))
        return
    if not args.evidence:
        parser.error("run needs --evidence")
    session = ui.Session(args.game_dir, args.evidence)
    report = {"binding": args.key}
    if session.status().get("in_world"):
        quit_to_title(session)
    session.create_world("482")
    for command in ("gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 6000",
                    "weather clear", "clear @s", f"setblock {T} coppermine:project_table"):
        session.act("setup", "command", command)
        time.sleep(0.3)
    try:
        run(session, report, args.key)
    finally:
        out = Path(args.evidence) / "report.json"
        out.write_text(json.dumps(report, indent=1), encoding="utf-8")
    print("RESULT", json.dumps(report))


if __name__ == "__main__":
    main()
