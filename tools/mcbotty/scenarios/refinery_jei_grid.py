"""#484. Check the JEI transfer affordance for Create's 5x5 Crushing Wheel in a fitted Craft grid.

python tools/mcbotty/scenarios/refinery_jei_grid.py --game-dir runs/qa-client-astra \
    --server runs/qa-server-belts --evidence EVIDENCE_DIR

Start in-world on a dedicated disposable flat server. Reserve a factory-empty Advanced Refinery at
3 -60 3 and use an empty ordinary inventory. Leaves the fitted station and ingredients for inspection.
"""
import argparse
import json
from pathlib import Path
import sys
import time

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client  # noqa: E402
import jei  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402
from belt_jei_mixed import bag_empty, counts, require, server_bag  # noqa: E402
from belt_reach import named, press, use  # noqa: E402
from project_find_memory import close  # noqa: E402

POS = "3 -60 3"
OUTPUT = "create:crushing_wheel"
STOCK = {"create:andesite_alloy": 16, "minecraft:oak_planks": 4, "minecraft:stone": 1, OUTPUT: 1}


def inspect(s, cmd, row):
    close(s)
    require(bag_empty(s), "empty the ordinary inventory first")
    cmd(f"tp {s.name} 3.5 -60 1.5 0 29.2")
    time.sleep(.6)
    block = cmd(f"data get block {POS}")
    require('id: "coppermine:advanced_refinery"' in block and 'CopperlineRefiner: {Overflow: "EXCESS"}' in block,
            "reserve a factory-empty refinery")
    cmd(f'data merge block {POS} {{CopperlineRefiner:{{Crafters:25,SharedTable:{{StationModules:'
        '[{id:"coppermine:mechanical_crafting_module",count:1}]}}}')
    for i, (item, n) in enumerate(STOCK.items()):
        slot = "hotbar.8" if item == OUTPUT else f"inventory.{i}"
        cmd(f"item replace entity {s.name} {slot} with {item} {n}")
    s.act("empty", "key", "key.hotbar.1", "click")
    time.sleep(.4)
    server_bag(s, cmd, row, "before", STOCK)
    block = cmd(f"data get block {POS}")
    require("Crafters: 25" in block and "mechanical_crafting_module" in block, "missing grid")
    use(s)
    require(press(s, "Craft grid", 62), "missing Craft grid")
    s.wait_for("grid", lambda st: (st.get("screen") or {}).get("class", "").endswith("GridScreen"), 20)
    s.frame("grid-before")
    craft = named(s, "Craft all")
    marker = next(v for v in s.screen()["slots"] if v.get("active") and v["item"].get("id") == OUTPUT)
    x, y = craft["x"] - 178 + marker["x"] + 8, craft["y"] - 36 + marker["y"] + 8
    s.act("wheel", "mouse", "move", "--x", x, "--y", y)
    s.act("wheel", "settle", 3)
    s.act("wheel", "raw-key", "key.keyboard.r", "click")
    time.sleep(.8)
    # Supply Shelf can be the first recipe for the same output.
    row["categories"] = []
    for _ in range(8):
        cats = sorted(jei.categories(s))
        if not cats or cats in row["categories"]:
            break
        row["categories"].append(cats)
        if "create:mechanical_crafting" in cats:
            break
        jei.press(s, "category", "next_category")
        s.act("category", "settle", 3)
    report = jei.report(s)
    require(report, "expected a JEI recipe page")
    row["recipes"] = report["recipes"]
    require(any(recipe.get("recipe") == "create:mechanical_crafting/crushing_wheel"
                and recipe.get("category") == "create:mechanical_crafting"
                and OUTPUT in recipe.get("outputs", []) for recipe in row["recipes"]),
            "check the category and output before interpreting the controls")
    row["transfer"] = jei.find(s, "transfer")
    s.frame("wheel-recipe")
    require(row["transfer"]["state"] in ("absent", "disabled"), "transfer available, test it separately")
    close(s)
    server_bag(s, cmd, row, "after", STOCK)
    require(cmd(f"data get block {POS}") == block, "refinery changed")
    drops = cmd(f"execute positioned {POS} as @e[type=item,distance=..16] run data get entity @s Item")
    row["loose"] = counts(drops, STOCK)
    require(not row["loose"], "loose stock")
    row["conserved"] = True


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for arg in ("game-dir", "server", "evidence"):
        parser.add_argument("--" + arg, type=Path, required=True)
    args = parser.parse_args()
    user = coppermine_client.client_user(args.game_dir)
    session = ui.Session(args.game_dir, args.evidence, user)
    require(user and session.status().get("in_world"), "join with a named client first")
    server = rcon.Rcon.for_server(args.server)
    row = {"conserved": False}
    try:
        inspect(session, server.command, row)
    finally:
        server.close()
        (args.evidence / "wheel.json").write_text(json.dumps(row, indent=2) + "\n", encoding="utf-8")
