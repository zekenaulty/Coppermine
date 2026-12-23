"""#399 and #414's Seal hint: the Ceramic Seal's tooltip and JEI pages in every difficulty mode.

python scenarios/seal_hint.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start at the title screen or in any world. The scenario makes a Superflat world (seed 399). For each mode it runs
/coppermine difficulty set MODE, then Save and Quit and rejoin, because a mode applies on restart. It reads
/coppermine difficulty back, and hovers a Ceramic Seal in the creative hotbar to frame its tooltip. Then it presses R
over the seal for JEI's recipe view and frames each category: Compacting, then Information.

The tooltip's third line and JEI's Information page should both say to load 2 quartz chips per clay dust before
cranking, and to filter for Ceramic Seals when quantities are uneven or a running press is fed. The second line
names the active mode. The creative inventory adds the item's tab, "Ingredients", under its name. The bridge cannot
read tooltip text, so the frames are the record; tooltip.webp stacks the four tooltips and jei.webp
shows the JEI pages.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from field_manual import say  # noqa: E402
from origin_waypoint import join_latest, quit_to_title  # noqa: E402

MODES = ["normal", "easy", "expert", "extreme"]  # a new world starts on Normal
CREATIVE_W, CREATIVE_H = 195, 136  # the creative inventory's size in GUI pixels


def hotbar_slot(session):
    """The middle of the creative hotbar's first slot, in GUI pixels."""
    screen = session.screen()
    left = (screen.get("gui_width", 640) - CREATIVE_W) // 2
    top = (screen.get("gui_height", 360) - CREATIVE_H) // 2
    return left + 17, top + 120


def close(session):
    session.act("close", "raw-key", "key.keyboard.escape", "click")
    time.sleep(0.6)


def look(session, mode, report):
    entry = report.setdefault(mode, {})
    entry["difficulty"] = [line for line in say(session, mode, "coppermine difficulty") if line.startswith("Industry")]
    session.act(mode, "command", "gamemode creative")
    session.act(mode, "command", "clear @s")
    session.act(mode, "command", "item replace entity @s hotbar.0 with coppermine:ceramic_seal 8")
    time.sleep(0.5)
    session.act(mode, "key", "key.inventory", "click")
    time.sleep(1)
    entry["inventory_screen"] = (session.screen_class() or "").split(".")[-1]
    x, y = hotbar_slot(session)
    session.act(mode, "mouse", "move", "--x", x, "--y", y)
    time.sleep(0.6)
    session.frame(f"{mode}-tooltip", 2)
    session.act(mode, "raw-key", "key.keyboard.r", "click")
    time.sleep(1.2)
    entry["jei_screen"] = (session.screen_class() or "").split(".")[-1]
    session.act(mode, "mouse", "move", "--x", 4, "--y", 4)
    for page in range(2):  # Compacting, then Information; Shift+Page Down moves to the next category
        if page:
            session.act(mode, "raw-key", "key.keyboard.left.shift", "down")
            session.act(mode, "raw-key", "key.keyboard.page.down", "click")
            session.act(mode, "raw-key", "key.keyboard.left.shift", "up")
            time.sleep(0.8)
        session.frame(f"{mode}-jei-{page + 1}", 2)
    close(session)
    if session.screen_class():
        close(session)
    entry["pass_screens"] = entry["inventory_screen"].endswith("CreativeModeInventoryScreen") \
        and entry["jei_screen"] == "RecipesGui" and any(f"• {mode} " in line for line in entry["difficulty"])


def sheet(evidence):
    """The four tooltips side by side, cut from the frames around the hovered slot."""
    from PIL import Image, ImageDraw
    tiles = []
    for mode in MODES:
        image = Image.open(Path(evidence) / f"{mode}-tooltip.png").convert("RGB")
        w, h = image.size
        tile = image.crop((w // 2 - 150, h // 2 + 70, w, h // 2 + 255))  # the tooltip, at 1280x720
        ImageDraw.Draw(tile).text((720, 8), mode, fill=(255, 255, 0))
        tiles.append(tile)
    out = Image.new("RGB", (tiles[0].width, tiles[0].height * len(tiles)))
    for i, tile in enumerate(tiles):
        out.paste(tile, (0, i * tile.height))
    out.save(Path(evidence) / "tooltip.webp", quality=85)
    # JEI's two categories per mode: Compacting above, Information below, cut to the recipe panel.
    jei = Image.new("RGB", (360 * len(MODES), 720))
    for i, mode in enumerate(MODES):
        for row in range(2):
            image = Image.open(Path(evidence) / f"{mode}-jei-{row + 1}.png").convert("RGB")
            w, h = image.size
            jei.paste(image.crop((w * 19 // 64, 0, w * 55 // 64, h)).resize((360, 360)), (i * 360, row * 360))
    jei.save(Path(evidence) / "jei.webp", quality=82)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    out = Path(args.evidence) / "report.json"
    report = {}
    if session.status().get("in_world"):
        for _ in range(3):  # quit_to_title starts from the game, not from an open screen
            if session.screen_class():
                close(session)
        quit_to_title(session)
    session.create_world("399")
    time.sleep(3)
    for command in ("time set 6000", "gamerule doDaylightCycle false", "weather clear"):
        session.act("make", "command", command)
    for index, mode in enumerate(MODES):
        if index:
            report.setdefault(mode, {})["request"] = say(session, mode, f"coppermine difficulty set {mode}")[-1:]
            quit_to_title(session)
            join_latest(session)
            time.sleep(3)
        look(session, mode, report)
        out.write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
    sheet(args.evidence)
    print(json.dumps(report, indent=1))


if __name__ == "__main__":
    main()
