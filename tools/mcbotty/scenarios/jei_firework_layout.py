"""#705. Inspect JEI's firework layouts and transfer previews without pressing +.

python tools/mcbotty/scenarios/jei_firework_layout.py --game-dir runs/qa-client-NAME \
    --server runs/qa-server-NAME --evidence EVIDENCE_DIR [--baseline]

Join alone in Survival on a disposable flat server. English, both bridge patches, 960x720,
GUI 2, default R/U and Page Down, vanilla recipe book collapsed. Unequip the Work Belt into a
spare slot so E opens vanilla inventory. Use an empty starter bag apart from the belt and book.
Leave the top inventory row and last two hotbar slots empty. Reserve (6,-60,3) for a bare
Advanced Refinery. QA supplies the samples and leaves them for inspection. --baseline requires
the old caught exceptions and empty layouts. The normal run requires populated cards. Compare
the red and faded ingredient pictures in bag-5-1 and bag-6-1 manually. JEI reports item IDs only.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import sys
import time

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client  # noqa: E402
import jei  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402
from belt_jei_mixed import require  # noqa: E402
from belt_reach import inventory_key, slot_at, use  # noqa: E402
from project_find_memory import close  # noqa: E402

SITE = "6 -60 3"
STAR = "minecraft:firework_star"
# JEI's pinned sample IDs describe the number of colors, shape modifier, trail and twinkle.
BASE_RECIPES = {STAR, STAR + "_fade"}
FIREWORKS = BASE_RECIPES | {
    "minecraft:/firework_star_fade/jei_samples/2_false_false_false",
    "minecraft:/firework_star/jei_samples/1_true_false_false",
    "minecraft:/firework_star/jei_samples/1_false_true_false",
    "minecraft:/firework_star/jei_samples/1_false_false_true",
    "minecraft:/firework_star/jei_samples/2_false_false_false",
    "minecraft:/firework_star/jei_samples/2_false_true_true",
}
RED = STAR + "[minecraft:firework_explosion={shape:small_ball,colors:[I;11743532]}]"
FADE = RED[:-2] + ",fade_colors:[I;2437522]}]"
SAMPLES = ("coppermine:advanced_refinery", "coppermine:one_piece_bedplate", "minecraft:crafting_table",
           STAR, "minecraft:white_dye", RED, FADE, "minecraft:gunpowder")
CATALYSTS = (0, 2)
STAR_OUTPUTS = (3, 5, 6)


def prepare(s, cmd):
    status = s.status()
    require(status.get("in_world") and not s.screen_class(), "join the QA server alone, close all menus")
    window = status.get("window", {})
    require((window.get("gui_width"), window.get("gui_height"), window.get("gui_scale")) == (480, 360, 2),
            "use 960x720 GUI scale 2")
    require(re.fullmatch(rf"There are 1 of .* players online: {re.escape(s.name)}\s*", cmd("list")),
            "reserve the QA server for this client alone")
    require("Test passed" in cmd(f"execute if entity @a[name={s.name},gamemode=survival]"), "need Survival")
    player = s.state()["player"]
    for item in player["inventory"]:
        if not item["empty"] and item["slot"] in range(36):
            require(item["id"] in ("minecraft:written_book", "coppermine:work_belt")
                    and not 7 <= item["slot"] <= 17, "clear sample slots and unrelated stock first")
    require(player["offhand"]["empty"], "empty the offhand")
    require("Test passed" in cmd(f"execute if block {SITE} minecraft:air"), "reserve air for a fresh refinery")
    inventory_key(s)
    require(s.screen_class().endswith(".InventoryScreen"), "unequip the Work Belt first")
    close(s)
    bag = cmd(f"data get entity {s.name} Inventory")
    occupied = {int(i) for i in re.findall(r"\bSlot: (-?\d+)b", bag)}
    require("has the following entity data" in bag and occupied.isdisjoint(range(7, 18)),
            "reserved slots occupied on the server")
    cmd(f"tp {s.name} 6.5 -60 1.5 0 29.2")
    require("Changed the block" in cmd(f"setblock {SITE} coppermine:advanced_refinery keep"),
            "cannot place a fresh refinery")
    for i, item in enumerate(SAMPLES):
        reply = cmd(f"item replace entity {s.name} inventory.{i} with {item}")
        require("Replaced" in reply, reply)
    s.act("empty-hand", "key", "key.hotbar.8", "click")
    time.sleep(1)


def snapshot(s, cmd):
    bag = cmd(f"data get entity {s.name} Inventory")
    table = cmd(f"data get block {SITE}")
    require("has the following entity data" in bag and "coppermine:advanced_refinery" in table,
            "missing player or station")
    require("Test passed" in cmd(f"execute positioned {SITE} unless entity @e[type=item,distance=..12]"),
            "cannot confirm fixture is clear of loose items")
    return {k: hashlib.sha256(v.encode()).hexdigest() for k, v in (("inventory", bag), ("refinery", table))}


def point(s, index, station):
    menu = s.screen()
    slot = (37 if station else 9) + index
    target = next(v for v in menu["slots"] if v["menu_index"] == slot)
    require(target["active"] and target["item"]["id"] == SAMPLES[index].split("[")[0],
            f"wrong sample in slot {slot}")
    if station:
        return slot_at(s, slot)
    # Vanilla InventoryScreen centers the 176x166 panel with its recipe book collapsed.
    return (menu["gui_width"] - 176) // 2 + target["x"] + 8, (menu["gui_height"] - 166) // 2 + target["y"] + 8


def inspect(s, cmd, row, label, index, station, baseline):
    parent = s.screen_class()
    require(parent.endswith(".ProjectTableScreen" if station else ".InventoryScreen"), parent)
    row["before"] = snapshot(s, cmd)
    x, y = point(s, index, station)
    s.act(label, "mouse", "move", "--x", x, "--y", y)
    s.frame(label + "-source", 3)
    key = "r" if index in STAR_OUTPUTS else "u"
    log = Path(s.game_dir) / "logs/latest.log"
    offset = log.stat().st_size
    cards = row["pages"] = []
    try:
        s.act(label, "raw-key", "key.keyboard." + key, "click")
        time.sleep(.35)
        # Keep the repeated empty-card trace short, even on the broken build.
        for page in range(4 if station and index in CATALYSTS else 1):
            if page:
                s.act(label, "raw-key", "key.keyboard.page.down", "click")
                time.sleep(.35)
            view = jei.report(s)
            require(view and view["parent_screen"] == parent and view["page"] == page, f"{label}: wrong view")
            cards.append(view)
            s.frame(f"{label}-{page + 1}", 0 if key == "r" else 2)
    finally:
        if s.screen_class().endswith(".RecipesGui"):
            s.act(label, "raw-key", "key.keyboard.escape", "click")
    time.sleep(.6)
    require(s.screen_class() == parent, f"{label}: failed to return")
    row["after"] = snapshot(s, cmd)
    with log.open("rb") as stream:
        require(stream.seek(0, 2) >= offset, "client log rotated")
        stream.seek(offset)
        segment = stream.read()
    row["filterSlots"] = segment.count(b"PlayerRecipeTransferHandler.filterSlots")
    row["transferErrors"] = segment.count(b"Recipe transfer handler 'class ")
    validate(row, label, index, station, baseline)


def validate(row, label, index, station, baseline):
    cards = row["pages"]
    failures, reports = row["filterSlots"], row["transferErrors"]
    star_lookup = index in STAR_OUTPUTS
    require(row["before"] == row["after"], f"{label}: inventory or station changed")
    recipes = [r for page in cards for r in page["recipes"]]
    require(recipes, f"{label}: no recipes")
    if index == 1:
        require(len(recipes) == 1 and recipes[0]["category"] == "coppermine:refinery_hall"
                and "coppermine:copperline_conduit" in recipes[0]["outputs"], "lost direct Hall display")
    else:
        require(all(r["category"] == "minecraft:crafting" for r in recipes), "expected Crafting")
    blank = [r["recipe"] for r in recipes if not r["outputs"]]
    active = [c["context"]["recipe"] for page in cards for c in page["controls"]
              if c["role"] == "transfer" and c["visible"] and c["active"] and not c["context"]["outputs"]]
    if station and index in CATALYSTS:
        controls = [c for page in cards for c in page["controls"] if c["role"] == "transfer"
                    and c["visible"] and c["context"]["recipe"] in FIREWORKS]
        enabled = {c["context"]["recipe"] for c in controls if c["active"]}
        require(len(controls) == len(FIREWORKS) and {c["context"]["recipe"] for c in controls} == FIREWORKS,
                f"{label}: lost a firework example or its transfer control")
        if baseline:
            require(sorted(blank) == sorted(active) == sorted(FIREWORKS), f"{label}: expected eight active blanks")
        else:
            require(not blank and not active and enabled == BASE_RECIPES,
                    f"{label}: empty {blank}, enabled {enabled}")
            require(all(STAR in c["context"]["outputs"] for c in controls), f"{label}: wrong star output")
    elif baseline and star_lookup:
        require(blank == [STAR if index == 6 else STAR + "_fade"] and not active,
                f"{label}: missing negative control")
    else:
        require(not blank and not active, f"{label}: empty cards {blank}, active {active}")
    if baseline and not station and (index in CATALYSTS or star_lookup):
        require(failures == reports and (failures > 0 if star_lookup else failures == 8),
                f"{label}: expected preview failure")
    else:
        require(not failures and not reports, f"{label}: unexpected JEI preview errors")
    if star_lookup:
        require(sorted(r["recipe"] for r in recipes) == [STAR, STAR + "_fade"],
                f"{label}: lost a star recipe")
        require(all(STAR in r["outputs"] for r in recipes if r["outputs"]), f"{label}: wrong star output")
    if index in (4, 7):
        expected = STAR + "_fade" if index == 4 else STAR
        require(any(r["recipe"] == expected and STAR in r["outputs"] for r in recipes),
                f"{label}: missing populated {expected}")
    print(f"{label}: {len(recipes)} cards, {len(blank)} blank, {failures} caught", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--game-dir", required=True, type=Path)
    parser.add_argument("--server", required=True, type=Path)
    parser.add_argument("--evidence", required=True, type=Path)
    parser.add_argument("--baseline", action="store_true")
    args = parser.parse_args()
    for root, prefix in ((args.game_dir, "qa-client-"), (args.server, "qa-server-")):
        require(root.resolve().name.startswith(prefix) and (root / coppermine_client.MARKER).is_file(),
                f"need a disposable McBotty {prefix} directory")
    require(rcon.properties(args.server).get("level-type", "").replace("\\:", ":") == "minecraft:flat",
            "use a disposable flat server")
    args.evidence.mkdir(exist_ok=True, parents=True)
    user = coppermine_client.client_user(args.game_dir)
    require(user, "use a named client")
    s = ui.Session(args.game_dir, args.evidence, user)
    server = rcon.Rcon.for_server(args.server)
    report = {"baseline": args.baseline, "cases": {}}
    try:
        prepare(s, server.command)
        for station, samples in ((False, range(len(SAMPLES))), (True, (0, 1, 2))):
            if station:
                use(s)
            else:
                inventory_key(s)
            for index in samples:
                label = ("station-" if station else "bag-") + str(index)
                row = report["cases"][label] = {}
                inspect(s, server.command, row, label, index, station, args.baseline)
            close(s)
    finally:
        server.close()
        (args.evidence / "firework.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
