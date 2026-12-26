"""#504: Coppermine's station screens and a tooltip, framed for the station kit's sprites and theme.

python scenarios/station_gallery.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [BLOCK ...]
Start it at the title screen or in a world where commands are allowed: it opens the most recently played world. On a
stone platform at y 100 it places each station block in turn (all of STATIONS by default) and frames its screen as
BLOCK.png, then frames one of the screen's tooltip buttons under the cursor (BLOCK-hover.png, the button lit and its
tooltip shown), a drawer's filter menu where the screen has one (BLOCK-filters.png) and, in the game's own
inventory, an item's tooltip (item-tooltip.png). Run it once with each jar and
pack to compare: StationUi's own sprites must match the old flat fills, and a pack's must take over.
report.json records each block's screen class and the buttons it found.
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
from origin_waypoint import join_latest  # noqa: E402
from project_find_memory import close  # noqa: E402

STATIONS = ["project_table", "advanced_refinery", "compact_reactor", "integrated_kiln", "precision_chute",
            "garden_pot", "quarry_refinery", "village_noticeboard"]
T, AIM = "2 100 4", "tp @s 2.5 100 2.5 0 30"
MOD = "dev.zythis.coppermine"


def command(session, *lines):
    for line in lines:
        session.act("setup", "command", line)
        time.sleep(0.25)


def buttons(session):
    return [w for w in session.widgets() if w.get("visible") and (w.get("class") or "").startswith(MOD)
            and w.get("width") and w.get("height")]


def hover(session, x, y, wait=1.0):
    session.act("hover", "mouse", "move", "--x", x, "--y", y)
    time.sleep(wait)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("blocks", nargs="*", default=STATIONS)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    close(session)
    command(session, "gamemode survival", "clear @s", "time set noon", "weather clear", "fill -2 99 -2 8 99 10 stone",
            "fill -2 100 -2 8 104 10 air", AIM, "give @s minecraft:copper_ingot 32", "give @s minecraft:iron_pickaxe")
    report = {}
    for block in args.blocks:
        close(session)
        command(session, f"setblock {T} minecraft:air", f"setblock {T} coppermine:{block}", AIM)
        session.act("use", "key", "key.use", "click")
        time.sleep(1.5)
        cls = session.screen_class() or ""
        found = buttons(session)
        report[block] = {"screen": cls, "buttons": [mcbotty.label_of(w) for w in found]}
        if not cls:
            continue
        hover(session, 2, 2, 0.4)
        session.frame(block, 0)
        lit = next((w for w in found if w.get("active") is not False and mcbotty.label_of(w)), None)
        if lit:
            hover(session, lit["x"] + lit["width"] // 2, lit["y"] + lit["height"] // 2, 1.2)
            session.frame(f"{block}-hover", 0)
        funnel = next((w for w in found if mcbotty.label_of(w) == "Filters"), None)
        if funnel:  # the drawer's filter menu, opened over its slots
            session.act("filters", "mouse", "click", "--x", funnel["x"] + funnel["width"] // 2,
                        "--y", funnel["y"] + funnel["height"] // 2)
            time.sleep(0.8)
            hover(session, 2, 2, 0.4)
            session.frame(f"{block}-filters", 0)
    close(session)
    session.act("inventory", "key", "key.inventory", "click")
    time.sleep(1.0)
    screen = session.screen()
    width, height = screen.get("gui_width", 640), screen.get("gui_height", 360)
    left, top = (width - 176) // 2, (height - 166) // 2
    hover(session, left + 8 + 8, top + 142 + 8, 1.0)
    session.frame("item-tooltip", 0)
    close(session)
    command(session, f"setblock {T} minecraft:air", "gamemode creative")
    session.act("done", "release-all")
    Path(args.evidence, "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
