"""Check the open reactor Channels or station Explorer screen at GUI scales 2 and 3 (#148, #232).

python tools/mcbotty/scenarios/compact_layout.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR

Use an English client at 960x720 and a separate evidence directory per run. Open Channels on a Compact
Reactor with a Work Belt worn. For the explorer, select the north barrel from the #232 evidence setup.
The script checks actual widget bounds and captures the gear panel or the N and S hover states.
Inspect the frames for the full gear panel, both gestures, and readable link details with a tooltip up.
"""
import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import mcbotty  # noqa: E402
import ui  # noqa: E402


def check(session):
    window = session.status()["window"]
    width, height = window["gui_width"], window["gui_height"]
    screen = session.screen()
    widgets = [w for _, w in mcbotty.walk(screen) if w.get("visible")]

    def button(label):
        matches = [w for w in widgets if mcbotty.label_of(w) == label]
        if len(matches) != 1:
            raise SystemExit(f"Expected one visible {label!r} on {screen['class']}, found {len(matches)}")
        w = matches[0]
        if not (0 <= w["x"] <= width - w["width"] and 0 <= w["y"] <= height - w["height"]):
            raise SystemExit(f"{label!r} outside {width}x{height}: {w}")
        return w

    if screen["class"].endswith(".StationChannelsScreen"):
        # The bridge can truncate the slot list before the gear slots. The '+ Belt' widget
        # sits inside the panel's lower right corner even when the cursor is empty.
        session.act("clear-hover", "mouse", "move", "--x", width - 1, "--y", height - 1)
        session.frame("reactor-gear")
        button("‹ Reactor")
        gear = button("+ Belt")
        if gear["x"] + gear["width"] + 2 > width or gear["y"] + gear["height"] + 7 > height:
            raise SystemExit(f"Worn gear edge outside {width}x{height}")
    elif screen["class"].endswith(".StationExplorerScreen"):
        button("Back")
        for label in ("N", "S"):
            w = button(label)
            if not w["active"]:
                raise SystemExit("Wait for a connected branch and select the barrel")
            x, y = w["x"] + w["width"] // 2, w["y"] + w["height"] // 2
            session.act(label, "mouse", "click", "--x", x, "--y", y)
            session.act(label, "mouse", "move", "--x", x, "--y", y)
            session.frame(f"explorer-{label}", settle=12)
    else:
        raise SystemExit("Open reactor Channels or the station Explorer first")
    if session.screen_class() != screen["class"]:
        raise SystemExit("Screen changed during capture")
    print(f"Checked widget bounds at {width}x{height}. Inspect the frames for clipping and overlap.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    check(ui.Session(args.game_dir, args.evidence))
