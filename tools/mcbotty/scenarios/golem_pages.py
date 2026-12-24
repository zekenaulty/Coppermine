"""#484, #551: the pages of golems docked on a Work Belt, with the belt stopped and then turning.

python scenarios/golem_pages.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR
Start it in belt_reach.py's world. Docks an Artisan, an Assembly Golem and a Gardener on a fitted belt, opens each page
and checks its screen, that no buttons overlap and that Golems leads back. The Assembly Golem then gets a product, and
the pages are opened again before and after the belt starts. Status lines are drawn, so read them in the frames.
Frames: A-*.png (idle), B-*.png (product chosen, belt stopped), C-*.png (belt turning),
D-assembly.png (working on a step) and E-assembly.png (belt stopped during a step),
with D-hover*.png and E-hover0.png over the status line.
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
from belt_notices import store  # noqa: E402
from belt_reach import BASE, click, command, fit, holding, inventory_key, overlaps, press, shown, slot_at, station, wear  # noqa: E402
from project_find_memory import close  # noqa: E402

GOLEMS = {"artisan_golem": "ArtisanGolemScreen", "mechanical_assembly_golem": "AssemblyGolemScreen",
          "gardener_golem": "GardenerGolemScreen"}
PRODUCT = "create:precision_mechanism"
PARTS = {"create:golden_sheet": 1, "create:cogwheel": 5, "create:large_cogwheel": 5, "minecraft:iron_nugget": 5}


def frame(session, name):
    session.act("away", "mouse", "move", "--x", 4, "--y", 340)
    time.sleep(0.3)
    session.act(name, "frame", name, "--settle", 0)


def pages(session, rows, letter, choose=False):
    frame(session, f"{letter}-docks")
    for i, (golem, screen) in enumerate(GOLEMS.items()):
        opener = [w for w in shown(session) if mcbotty.label_of(w) == "Open"][i]
        click(session, opener["x"] + 4, opener["y"] + 4)
        time.sleep(0.6)
        if choose and "assembly" in golem:
            back = next(w for w in shown(session) if mcbotty.label_of(w) == "Golems")
            click(session, back["x"] - 41, back["y"] + 84)  # the fifth hotbar slot, which holds the product
            time.sleep(0.6)
        frame(session, f"{letter}-{golem.split('_')[-2]}")
        seen, clash = session.screen_class().rsplit(".", 1)[-1], overlaps(shown(session))
        press(session, "Golems")
        time.sleep(0.5)
        back = session.screen_class().rsplit(".", 1)[-1]
        rows[f"{letter} {golem}"] = {"screen": seen, "overlaps": clash, "back": back,
                                     "pass": seen == screen and not clash and back == "BeltDockScreen"}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    rows = {}
    close(session)
    station(session, "project_table")
    fit(session, {}, BASE)
    wear(session)
    command(session, *[f"item replace entity @s hotbar.{i + 1} with coppermine:{g}" for i, g in enumerate(GOLEMS)],
            f"item replace entity @s hotbar.5 with {PRODUCT}")
    inventory_key(session)
    press(session, "Golems", 62)
    time.sleep(0.4)
    for i, golem in enumerate(GOLEMS):
        click(session, *slot_at(session, holding(session, f"coppermine:{golem}")[0]))
        click(session, *slot_at(session, i))
        time.sleep(0.3)
    pages(session, rows, "A")
    pages(session, rows, "B", choose=True)
    press(session, "Fluids")
    time.sleep(0.5)
    print("Fluids buttons:", [mcbotty.label_of(w) for w in shown(session)])
    rows["start"] = {"pass": bool(press(session, "Start belt") or press(session, "Start"))}
    time.sleep(1)
    frame(session, "C-fluids")
    press(session, "Station")
    time.sleep(0.5)
    if not session.screen_class().endswith("BeltDockScreen"):
        press(session, "Golems", 62)
        time.sleep(0.5)
    pages(session, rows, "C")
    close(session)
    command(session, *[f"item replace entity @s inventory.{i} with {part} {n}" for i, (part, n) in enumerate(PARTS.items())])
    inventory_key(session)
    for part in PARTS:
        store(session, [i for i in holding(session, part) if i >= 37][0])
    for letter in "DE":
        if letter == "E":
            press(session, "Fluids")
            time.sleep(0.5)
            rows["stop"] = {"pass": bool(press(session, "Pause"))}
            time.sleep(0.5)
            press(session, "Station")
            time.sleep(0.5)
        press(session, "Golems", 62)
        time.sleep(0.4)
        opener = [w for w in shown(session) if mcbotty.label_of(w) == "Open"][1]
        click(session, opener["x"] + 4, opener["y"] + 4)
        time.sleep(1)
        frame(session, f"{letter}-assembly")
        clear = next(w for w in shown(session) if mcbotty.label_of(w) == "Clear")
        session.act("hover", "mouse", "move", "--x", clear["x"] - 100, "--y", clear["y"] + 26)  # the status line
        time.sleep(0.3)
        for n in range(6 if letter == "D" else 1):  # a cut step name comes round within a few seconds
            session.act("hover", "frame", f"{letter}-hover{n}", "--settle", 0)
            time.sleep(0.7)
        press(session, "Golems")
        time.sleep(0.4)
    close(session)
    (Path(args.evidence) / "golem-pages.json").write_text(json.dumps(rows, indent=1) + "\n", encoding="utf-8")
    for name, row in rows.items():
        print("PASS" if row["pass"] else "FAIL", name, json.dumps(row))
    good = [r["pass"] for r in rows.values()]
    print(f"RESULT {'PASS' if all(good) else 'FAIL'} {sum(good)}/{len(good)}")


if __name__ == "__main__":
    main()
