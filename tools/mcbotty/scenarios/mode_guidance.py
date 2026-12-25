"""#391: item tooltips and Ada's Supply Shelf notes in JEI, in every difficulty mode.

python scenarios/mode_guidance.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start at the title screen, or in a world with commands, with the client's guiScale already set in
options.txt. Needs a bridge built with bridge/jei-controls.patch. The scenario makes a Superflat world, then for each mode runs
/coppermine difficulty set MODE and rejoins, because a mode applies on restart. It frames each industrial part's
tooltip, then opens JEI's recipes for a sample of shop items and frames each one's Supply Shelf page. The sample has
the two longest notes, which fill the page's eight lines, one item each mode treats differently, and an item sold
from the start. JEI drops lines past the eighth without a sign, so check that every note ends with how to buy, or with
"Factory only on MODE".
Before each rejoin it also frames a part with the next mode queued: the tooltip must still name the active one.
The bridge cannot read tooltips, so the frames are the record. tooltips-MODE.webp and shelf-MODE.webp gather them.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parent))
import jei  # noqa: E402
import ui  # noqa: E402
from field_manual import say  # noqa: E402
from origin_waypoint import join_latest, quit_to_title  # noqa: E402
from seal_hint import MODES, close, hotbar_slot  # noqa: E402

PARTS = ["pressure_frame", "mill_bushing", "ceramic_seal", "thermal_regulator", "frame_bank", "regulator_bank"]
SHOP = ["coppermine:refinery_works", "coppermine:advanced_refinery", "create:mechanical_drill",
        "coppermine:solar_heat_receiver", "coppermine:copperline_conduit", "minecraft:bread"]
SHELF = "coppermine:supply_shelf"


def industry(session, step):
    """The line that names the active mode, such as "Industry • normal — ..."."""
    return next((line for line in say(session, step, "coppermine difficulty") if line.startswith("Industry")), "")


def open_inventory(session, step, items):
    session.act(step, "command", "clear @s")
    for slot, item in enumerate(items):
        session.act(step, "command", f"item replace entity @s hotbar.{slot} with {item}")
    time.sleep(0.6)
    session.act(step, "key", "key.inventory", "click")
    time.sleep(1)


def hover(session, step, slot):
    x, y = hotbar_slot(session)
    session.act(step, "mouse", "move", "--x", x + slot * 18, "--y", y)
    time.sleep(0.6)


def tooltips(session, mode, parts, suffix="tooltip"):
    open_inventory(session, mode, [f"coppermine:{part}" for part in parts])
    for slot, part in enumerate(parts):
        hover(session, mode, slot)
        session.frame(f"{mode}-{part}-{suffix}", 2)
    close(session)


def shelf_page(session, step):
    """Turn JEI's categories until the Supply Shelf shows. False after twenty turns without it."""
    for _ in range(20):
        if SHELF in jei.categories(session):
            return True
        if jei.find(session, "next_category")["state"] != "enabled":
            return False
        jei.press(session, step, "next_category")
        session.act(step, "settle", 4)
    return False


def shelf(session, mode, entry):
    entry["shelf_pages"] = {}
    for item in SHOP:
        open_inventory(session, mode, [item])
        hover(session, mode, 0)
        session.act(mode, "raw-key", "key.keyboard.r", "click")
        time.sleep(1.2)
        entry["shelf_pages"][item] = shelf_page(session, f"{mode} {item.split(':')[1]}")
        session.act(mode, "mouse", "move", "--x", 4, "--y", 4)
        time.sleep(0.3)
        session.frame(f"{mode}-{item.split(':')[1]}-shelf", 2)
        for _ in range(3):
            if session.screen_class():
                close(session)


def sheets(evidence):
    """Each mode's six tooltips, and its six shelf pages, on one sheet each."""
    from PIL import Image
    evidence = Path(evidence)
    for mode in MODES:
        for kind, names, columns in (("tooltip", PARTS, 2), ("shelf", [i.split(":")[1] for i in SHOP], 3)):
            images = [Image.open(evidence / f"{mode}-{name}-{kind}.png").convert("RGB") for name in names]
            w, h = images[0].size
            box = (w * 7 // 25, h * 21 // 40, w, h) if kind == "tooltip" else (w // 5, 0, w * 4 // 5, h)
            tiles = [image.crop(box) for image in images]
            tw, th = tiles[0].size
            out = Image.new("RGB", (tw * columns, th * ((len(tiles) + columns - 1) // columns)))
            for i, tile in enumerate(tiles):
                out.paste(tile, (i % columns * tw, i // columns * th))
            out.save(evidence / f"{'tooltips' if kind == 'tooltip' else kind}-{mode}.webp", quality=82)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    report = {}
    if not session.status().get("in_world"):
        session.create_world("391")
        time.sleep(3)
    session.act("make", "command", "gamemode creative")
    active = industry(session, "start")
    for mode in MODES:
        entry = report.setdefault(mode, {})
        if f"• {mode} " not in active:
            entry["request"] = say(session, mode, f"coppermine difficulty set {mode}")[-1:]
            entry["queued_over"] = active
            tooltips(session, mode, ["mill_bushing"], "queued")
            quit_to_title(session)
            join_latest(session)
            time.sleep(3)
        entry["difficulty"] = active = industry(session, mode)
        if f"• {mode} " not in active:
            raise SystemExit(f"{mode} did not apply: {active}")
        tooltips(session, mode, PARTS)
        shelf(session, mode, entry)
        (Path(args.evidence) / "report.json").write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    sheets(args.evidence)
    print(json.dumps(report, indent=1))


if __name__ == "__main__":
    main()
