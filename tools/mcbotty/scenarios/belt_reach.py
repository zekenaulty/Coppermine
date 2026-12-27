"""#484: what every Work Belt and station screen offers, and two defects found by playing it.

python scenarios/belt_reach.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--world] [CONFIG ...]
Start it at the title screen with --world (it makes a Superflat world, seed 484), or in that world without it.
Configs, all by default:
  none, offhand     no belt, and a starter belt only in the offhand: E must open Minecraft's own inventory
  starter, magnet   worn belts without a workshop
  table, refinery   worn belts with a Project Table, then with an Advanced Refinery, an engine and a docked Press Golem
  full              the refinery belt with a Workshop Coordinator and mechanical crafting
  held              the refinery belt used from the main hand
  creative          the refinery belt worn in Creative: E must keep the item tabs
  placed_table, placed_refinery   stations in the world with the refinery belt worn
For each screen it visits every lit tab and task and records: whether the bag, the hotbar, the lower Inventory/Belt pane
(which carries Worn gear) and the belt's stock can be reached, and any of the mod's visible buttons that overlap.
Checks, which count towards the verdict:
  entry      each config opens the expected screen
  sides      placed_table: on Item sides, clicking where a Workbench grid button shows through must not empty the grid
  queue      refinery: after the one allowed order is placed, the Request page must not still say it is checking
             (read from the frame Q2-*.png; the bridge cannot read drawn text, so this one is recorded, not judged)
The bridge returns 256 slots at most, so worn gear is judged by the pane's own buttons, never by its slots.
Frames: CONFIG-*.png. report.json holds every screen.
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
from project_find_memory import AIM, T, close  # noqa: E402

MOD = "dev.zythis.coppermine"
BASE = ["foldstone_fitting", "project_table", "barrel_drawer", "belt_magnet", "toolmaking_module", "advanced_refinery",
        "advanced_compact_water_mill"]
PARTS = {"offhand": [], "starter": [], "magnet": ["barrel_drawer", "belt_magnet"], "table": BASE[:3], "refinery": BASE,
         "full": BASE + ["mechanical_crafting_module", "workshop_coordinator"], "held": BASE, "creative": BASE,
         "placed_table": BASE, "placed_refinery": BASE}
CONFIGS = ["none"] + list(PARTS)
TOP = ["Reserves", "Fluids", "Engines", "Production"]
TASKS = ["Workbench", "Supplies", "Belt", "Refine", "Smelt", "Craft grid", "Golems"]
EXTRA = ["Equipment", "Components", "Item sides", "Channels", "Companion"]
BAG, BAR = "minecraft:compass", "minecraft:clock"  # markers: one in the bag, one on the hotbar


def command(session, *lines):
    for line in lines:
        session.act("setup", "command", line)
        time.sleep(0.2)


def shown(session):
    return [w for w in session.widgets() if w.get("visible") and w.get("width") and w.get("height")
            and (w.get("class") or "").startswith(MOD)]


def named(session, label, width=None):
    """The visible button with exactly this label; the rail's Belt task (62 wide) is not the pane's Belt tab (30)."""
    return next((w for w in shown(session) if mcbotty.label_of(w) == label and (width is None or w["width"] == width)), None)


def click(session, x, y, button=0):
    session.act("click", "mouse", "click", "--x", x, "--y", y, *(["--button", button] if button else []))
    time.sleep(0.35)


def press(session, label, width=None):
    w = named(session, label, width)
    if not w or w.get("active") is False:
        return False
    click(session, w["x"] + w["width"] / 2, w["y"] + w["height"] / 2)
    time.sleep(0.25)
    return True


def origin(session):
    """The menu's top left corner, from the tabs above it and the task rail left of it (GUI scale 2 layout)."""
    tab = named(session, "Reserves")
    if tab is None:
        # Compact Workbench omits the upper tabs. Inventory stays at (+7, +145).
        inventory = named(session, "Inventory", 56)
        if inventory is None:
            raise RuntimeError("cannot locate the Workbench tabs")
        return inventory["x"] - 7, inventory["y"] - 145
    rail = next(w for w in session.widgets() if mcbotty.label_of(w) == "Workbench" and w["width"] == 62)
    return rail["x"] + 68, tab["y"] + 18


def slot_at(session, index):
    left, top = origin(session)
    slot = next(s for s in session.screen()["slots"] if s["menu_index"] == index)
    return left + slot["x"] + 8, top + slot["y"] + 8


def holding(session, item):
    """Menu indices of the active slots that hold this item."""
    return [s["menu_index"] for s in session.screen().get("slots", [])
            if s.get("active") and not s["item"]["empty"] and s["item"]["id"] == item]


def use(session):
    session.act("use", "key", "key.use", "click")
    time.sleep(0.9)


def shift_use(session):
    session.act("fit", "key", "key.sneak", "down")
    time.sleep(0.25)
    use(session)
    session.act("fit", "key", "key.sneak", "up")
    time.sleep(0.15)


def station(session, block):
    """A fresh station with a Toolmaking Module, fitted by hand with nothing in the offhand."""
    close(session)
    command(session, "gamemode survival", "clear @s", "curios clear @s", f"setblock {T} minecraft:air",
            f"setblock {T} coppermine:{block}", AIM, "item replace entity @s hotbar.0 with coppermine:toolmaking_module")
    session.act("fit", "key", "key.hotbar.1", "click")
    time.sleep(0.2)
    shift_use(session)


def fit(session, report, parts):
    """Fit a new belt in the offhand at the placed table. Returns with the belt still there."""
    command(session, "clear @s", "curios clear @s", "item replace entity @s weapon.offhand with coppermine:work_belt")
    mark = session.chat_mark()
    for part in parts:
        command(session, f"item replace entity @s hotbar.0 with coppermine:{part}")
        shift_use(session)
    said = [line for line in session.chat_since(mark) if "Fit" in line]
    report["fitting"] = said
    if len([line for line in said if "Fitted" in line]) != len(parts):
        raise SystemExit(f"fitting failed: {said}")


def wear(session):
    """Move the belt from the offhand to its Curios slot through the placed station's Worn gear card."""
    session.act("wear", "key", "key.hotbar.9", "click")
    time.sleep(0.2)
    session.act("wear", "key", "key.swapOffhand", "click")
    time.sleep(0.4)
    command(session, "item replace entity @s hotbar.0 from entity @s hotbar.8", "item replace entity @s hotbar.8 with air", AIM)
    use(session)
    belt = holding(session, "coppermine:work_belt")
    if not belt:
        raise SystemExit(f"no belt to wear on {session.screen_class()}")
    click(session, *slot_at(session, belt[0]))
    insert = next(w for w in session.widgets() if mcbotty.label_of(w) == "+ Belt")
    click(session, insert["x"] + 23, insert["y"] - 46)
    if holding(session, "coppermine:work_belt"):
        raise SystemExit("the belt did not go on")
    close(session)


def markers(session):
    command(session, f"item replace entity @s inventory.26 with {BAG}", f"item replace entity @s hotbar.7 with {BAR}")


def overlaps(widgets):
    out = []
    for i, a in enumerate(widgets):
        for b in widgets[i + 1:]:
            if a["x"] < b["x"] + b["width"] and b["x"] < a["x"] + a["width"] and a["y"] < b["y"] + b["height"] \
                    and b["y"] < a["y"] + a["height"]:
                out.append([mcbotty.label_of(a), mcbotty.label_of(b)])
    return out


def look(session, report, config, name):
    session.act("look", "mouse", "move", "--x", 4, "--y", 340)
    time.sleep(0.15)
    widgets = shown(session)
    pane = named(session, "Inventory") is not None
    tab = named(session, "Belt", 30)
    view = {"screen": session.screen_class().rsplit(".", 1)[-1], "bag": bool(holding(session, BAG)),
            "hotbar": bool(holding(session, BAR)), "pane": pane, "belt_tab": tab is not None,
            "find": named(session, "Find") is not None, "overlaps": overlaps(widgets),
            "lit": [mcbotty.label_of(w) for w in widgets if w.get("active")]}
    frame = f"{config}-{name.lower().replace(' ', '-')}"
    session.act(name, "frame", frame, "--settle", 0)
    report["views"][name] = view
    print(config, name, json.dumps({k: v for k, v in view.items() if k != "lit"}))


def tour(session, report, config, first):
    look(session, report, config, first)
    for group, opener in ((TASKS, None), (EXTRA, "More…"), (TOP, None)):
        for label in group:
            if label == first:
                continue
            width = 62 if group is not TOP else None
            if named(session, label, width) is None:
                press(session, "Station")
                press(session, "‹ Tasks" if group is TASKS else "More…")
            if not press(session, label, width):
                continue
            time.sleep(0.4)
            look(session, report, config, label)
            if label == "Golems":
                if press(session, "Open"):
                    time.sleep(0.4)
                    look(session, report, config, "Golem page")
                    press(session, "Golems")
                    time.sleep(0.4)
                if press(session, "Orders"):
                    time.sleep(0.4)
                    look(session, report, config, "Orders")


def dock(session):
    """Put a Press Golem in the belt's first dock."""
    if not press(session, "Golems", 62):
        raise SystemExit("no Golems task")
    time.sleep(0.4)
    golem = holding(session, "coppermine:press_golem")
    click(session, *slot_at(session, golem[0]))
    click(session, *slot_at(session, 0))
    press(session, "Workbench", 62)
    time.sleep(0.4)


def queue(session, report):
    """Order one iron sheet with room in the belt, then look at the Request page again before it can finish."""
    ingots = slot_at(session, holding(session, "minecraft:iron_ingot")[0])  # golems use belt supplies, never the bag
    for key in ("control", "shift"):
        session.act("queue", "raw-key", f"key.keyboard.left.{key}", "down")
    click(session, *ingots)
    for key in ("shift", "control"):
        session.act("queue", "raw-key", f"key.keyboard.left.{key}", "up")
    time.sleep(0.4)
    if not press(session, "Request"):
        raise SystemExit("no Request button with a golem docked")
    time.sleep(0.5)
    sheet = holding(session, "create:iron_sheet")
    click(session, *slot_at(session, sheet[0]))
    ghost = next(w for w in session.widgets() if mcbotty.label_of(w) == "Quantity")
    click(session, ghost["x"] - 14, ghost["y"] + 2)
    click(session, *slot_at(session, sheet[0]))
    time.sleep(1.2)
    session.act("queue", "mouse", "move", "--x", 4, "--y", 340)
    session.act("queue", "frame", "Q1-before-order", "--settle", 0)
    lit = [w for w in shown(session) if mcbotty.label_of(w) == "Request" and w.get("active")]
    report["queue"] = {"could_order": bool(lit)}
    if lit:
        click(session, lit[0]["x"] + 30, lit[0]["y"] + 7)
        time.sleep(3)
        session.act("queue", "mouse", "move", "--x", 4, "--y", 340)
        session.act("queue", "frame", "Q2-after-order", "--settle", 0)


def sides(session, report):
    """One log in the crafting grid, then a click on the visible strip of Empty grid while Item sides is open."""
    log = holding(session, "minecraft:oak_log")[0]
    click(session, *slot_at(session, log))
    click(session, *slot_at(session, 1), 1)
    click(session, *slot_at(session, log))
    before = holding(session, "minecraft:oak_log")
    press(session, "More…")
    press(session, "Item sides")
    time.sleep(0.4)
    stray = [w for w in shown(session) if "CraftingGridButtons" in w["class"]]
    session.act("sides", "frame", "sides-stray", "--settle", 0)
    empty = next((w for w in stray if mcbotty.label_of(w) == "Empty grid"), None)
    if empty:
        click(session, empty["x"] + 1.5, empty["y"] + 6)
    press(session, "‹ Tasks")
    press(session, "Workbench", 62)
    time.sleep(0.4)
    after = holding(session, "minecraft:oak_log")
    report["sides"] = {"buttons_showing": [mcbotty.label_of(w) for w in stray], "grid_before": 1 in before,
                       "grid_after": 1 in after, "pass": 1 in before and not stray and 1 in after}
    print("sides", "PASS" if report["sides"]["pass"] else "FAIL", json.dumps(report["sides"]))


def inventory_key(session):
    session.act("open", "key", "key.inventory", "click")
    time.sleep(1)


def run(session, config):
    report = {"config": config, "views": {}}
    if config == "none":
        command(session, "clear @s", "curios clear @s", "gamemode survival")
        markers(session)
        inventory_key(session)
        want = "InventoryScreen"
    else:
        fit(session, report, PARTS[config])
        if config == "offhand":
            markers(session)
            inventory_key(session)
            want = "InventoryScreen"
        elif config == "held":
            session.act("held", "key", "key.hotbar.9", "click")
            time.sleep(0.2)
            session.act("held", "key", "key.swapOffhand", "click")
            markers(session)
            command(session, "tp @s 0.5 -60 -2.5 180 -60")
            use(session)
            want = "ProjectTableScreen"
        else:
            if config == "placed_refinery":
                command(session, f"setblock {T} coppermine:advanced_refinery")
            wear(session)
            markers(session)
            if config in ("refinery", "full"):
                command(session, "item replace entity @s hotbar.1 with coppermine:press_golem",
                        "item replace entity @s hotbar.2 with create:iron_sheet",
                        "item replace entity @s hotbar.3 with minecraft:iron_ingot 16")
            command(session, "item replace entity @s hotbar.4 with minecraft:oak_log 4")
            if config.startswith("placed"):
                command(session, AIM)
                session.act("open", "key", "key.hotbar.9", "click")
                time.sleep(0.2)
                use(session)
                want = "ProjectTableScreen"
            else:
                if config == "creative":
                    command(session, "gamemode creative")
                inventory_key(session)
                want = {"creative": "CreativeModeInventoryScreen", "starter": "BeltScreen", "magnet": "BeltScreen"}.get(
                    config, "ProjectTableScreen")
    opened = session.screen_class().rsplit(".", 1)[-1]
    report["entry"] = {"opened": opened, "expected": want, "pass": opened == want}
    print(config, "entry", report["entry"])
    if want in ("ProjectTableScreen", "BeltScreen") and opened == want:
        if config in ("refinery", "full"):
            dock(session)
        tour(session, report, config, "Supplies" if want == "BeltScreen" else "Workbench")
        if config == "refinery":
            close(session)
            inventory_key(session)
            queue(session, report)
        if config == "placed_table":
            close(session)
            use(session)
            sides(session, report)
    else:
        session.act(config, "frame", f"{config}-entry", "--settle", 0)
    close(session)
    return report


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--world", action="store_true", help="make the test world first")
    parser.add_argument("configs", nargs="*", metavar="CONFIG", help=", ".join(CONFIGS))
    args = parser.parse_args()
    unknown = set(args.configs) - set(CONFIGS)
    if unknown:
        parser.error(f"unknown config: {', '.join(sorted(unknown))}")
    session = ui.Session(args.game_dir, args.evidence)
    if args.world:
        session.create_world("484")
        command(session, "gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 6000",
                "weather clear", "gamerule doMobSpawning false")
    out = Path(args.evidence) / "report.json"
    reports = json.loads(out.read_text(encoding="utf-8")) if out.is_file() else {}
    for config in args.configs or CONFIGS:
        station(session, "project_table")
        reports[config] = run(session, config)
        out.write_text(json.dumps(reports, indent=1) + "\n", encoding="utf-8")
    checks = [r[k]["pass"] for r in reports.values() for k in ("entry", "sides") if k in r]
    print("RESULT", "PASS" if checks and all(checks) else "FAIL", f"{sum(checks)}/{len(checks)}")


if __name__ == "__main__":
    main()
