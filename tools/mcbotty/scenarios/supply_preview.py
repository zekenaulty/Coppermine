"""#484. Compare the held drag preview to actual placement on Workbenches and the lower Belt tab.

python tools/mcbotty/scenarios/supply_preview.py --client runs/qa-client-NAME --server runs/qa-server-NAME \
    --evidence DIR [--views upper refinery lower bag] [--cases left right partial partial-right mixed mixed-right]

One named Survival client with screen-hold.patch, already joined to its own disposable flat server.
Reserve air or an empty Project Table at 0 -60 3. Each case replaces the player's inventory and worn
belt. Repeat at GUI scales 2 and 3. Launch with -Dcopperline.traceInventory=true to check destination
against the actual QUICK_CRAFT order. The first slot reported can differ from travel order.

Compare *-held.png, *-clear.png (still held, pointer away), *-release.png and *-reopen.png manually.
report.json checks server placement, carried remainder, conservation and the visible bridge slots.
The bridge's first 256 slots exclude the lower Belt cells and never expose the preview overlay.
Run again with just --compare --evidence DIR for a pixel check of clear against release (Pillow,
default art and font). This read-only check also accepts a directory containing multiple runs.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402
from belt_lower_drag import POS, lower, require  # noqa: E402
from belt_reach import click, inventory_key, named, press  # noqa: E402
from project_find_memory import close  # noqa: E402

SAND = "minecraft:sand"
VIEWS = ("upper", "refinery", "lower", "bag")
CASES = ("left", "right", "partial", "partial-right", "mixed", "mixed-right")
TRACE = re.compile(r"INVENTORY INPUT \(#250\) remote ProjectTableMenu menu=\d+ QUICK_CRAFT button=(\d+) slot=(-?\d+)")


def stock_and_bag(text):
    """Only the plain fixture sand is admitted. The Stock Type is an exemplar, not an extra item."""
    stock, bag = {}, {}
    for entry in re.findall(r"\{[^{}]*Type: \{[^{}]*\}[^{}]*\}", text):
        require(f'id: "{SAND}"' in entry, f"unexpected group: {entry}")
        slot = int(re.search(r"Slot: (\d+)", entry)[1])
        require(slot not in stock, "duplicate group")
        stock[slot] = int(re.search(r"Quantity: (\d+)", entry)[1])
    for entry in re.findall(r"\{[^{}]*\}", text):
        if f'id: "{SAND}"' in entry and "Slot:" in entry:
            slot = int(re.search(r"Slot: (-?\d+)", entry)[1])
            bag[slot] = int(re.search(r"count: (\d+)", entry)[1])
    require(text.count(f'id: "{SAND}"') == len(stock) + len(bag), "sand outside bag and counted stock")
    return stock, bag


def read_state(s, cmd, view, identity, phase, total):
    text = cmd(f"data get entity {s.name} Inventory")
    require(f"{s.name} has the following entity data" in text and f"BeltId: [I; {identity}]" in text,
            f"{phase}: missing player or changed belt")
    stock, bag = stock_and_bag(text)
    reply = cmd(f"clear {s.name} {SAND} 0")
    found = re.search(r"Found (\d+)", reply)
    require(found or "No items were found" in reply, reply)
    carried = (int(found[1]) if found else 0) - sum(bag.values())
    table = cmd(f"data get block {POS}")
    require('id: "coppermine:project_table"' in table and SAND not in table, f"{phase}: table changed")
    ground = cmd(f"execute positioned {POS} if entity @e[type=item,distance=..16]")
    require(ground.strip() == "Test failed", f"{phase}: drops or unexpected response: {ground}")
    state = dict(stock=stock, bag=bag, carried=carried, ground=0, table=0)
    require(carried >= 0 and sum(bag.values()) + carried + sum(stock.values()) == total, f"{phase}: {state}")
    if phase != "closed":
        screen = s.screen()
        require(screen["class"].endswith("ProjectTableScreen"), f"{phase}: lost Workbench")
        shown = {v["menu_index"]: v["item"]["count"] for v in screen["slots"]
                 if v.get("active") and v["item"].get("id") == SAND}
        expected = {i + (64 if i < 9 else 28): n for i, n in bag.items() if view != "lower" or i < 9}
        if view != "lower":
            expected.update({10 + i: min(64, n) for i, n in stock.items()})
        require(shown == expected, f"{phase}: menu {shown}, expected {expected}")
        state["shown"] = shown
    return state


def open_view(s, view):
    if view == "lower":
        lower(s)
    else:
        inventory_key(s)
        if not s.screen_class().endswith("ProjectTableScreen"):
            require(press(s, "Workbench", 62), "cannot reach Workbench")
    s.act("open", "settle", 4)
    require(s.screen_class().endswith("ProjectTableScreen"), "expected Workbench")
    # The compact layout has no Reserves tab. Both layouts keep the Inventory tab.
    tab = named(s, "Inventory", 56)
    require(tab, "missing Inventory tab")
    return tab["x"] - 7, tab["y"] - 145


def crossed(s, mark, button, view, mixed):
    """An optional trace disambiguates which selected empty cell got the group."""
    slots = [int(i) for b, i in TRACE.findall(s._log()[mark:]) if int(b) == 4 * button + 1]
    if slots:
        # The lower Belt starts after registry-sized extra pages. Derive its first index from
        # the selected contiguous cells instead of assuming a fixed registry size.
        first = {"upper": 10, "refinery": 10, "bag": 37}.get(view)
        if first is None:
            first = min(i for i in slots if i > 72)
        expected = [first, first + 1, 65 if mixed else first + 2]
        require(sorted(slots) == sorted(expected), f"unexpected drag selection {slots}")
    return slots


def verify_release(view, case, state, order):
    right, mixed = case.endswith("right"), case.startswith("mixed")
    if view == "bag":
        each = 1 if right else 3
        expected = {9 + i: each for i in range(3)}
        require(state["bag"] == expected and not state["stock"], f"ordinary split: {state}")
        return
    require(state["bag"] == ({1: 63 if right else 64} if mixed else {}), f"bag: {state}")
    if case.startswith("partial"):
        require(state["stock"] == {4: 256}, f"partial group: {state}")
        return
    # Mixed left shares 3 per cell, with only 2 fitting in the ordinary slot.
    amount = (2 if right else 6) if mixed else (3 if right else 11)
    targets = [i for i in order if not mixed or i != 65]
    valid = [targets[0] - min(targets)] if targets else range(2 if mixed else 3)
    require(any(state["stock"] == {i: amount} for i in valid), f"storage: {state}, sent {order}")


def trial(s, cmd, row, view, case):
    label = f"{view}-{case}"
    partial, mixed = case.startswith("partial"), case.startswith("mixed")
    button = int(case.endswith("right"))
    identity = f"484, {VIEWS.index(view)}, {CASES.index(case)}, 11"
    fit = 'Pages:4,BeltRefinery:{Overflow:"EXCESS"}' if view == "refinery" else "Pages:2,BeltTable:{}"
    seed = ',Stock:[{Slot:4,Type:{id:"minecraft:sand",count:1},Quantity:254}]' if partial else ""
    belt = f"coppermine:work_belt[minecraft:custom_data={{BeltFormat:1,BeltId:[I;{identity}],{fit}{seed}}}]"
    cmd(f"clear {s.name}")
    reply = cmd(f"curios replace belt 0 {s.name} with {belt}")
    require("Replaced slot belt" in reply, reply)
    cmd(f"item replace entity {s.name} hotbar.8 with {SAND} 11")
    if mixed:
        cmd(f"item replace entity {s.name} hotbar.1 with {SAND} 62")
    s.act("empty", "key", "key.hotbar.8", "click")
    time.sleep(.6)
    left, top = open_view(s, view)
    reserve = {4: 254} if partial else {}
    initial = {1: 62} if mixed else {}
    total = 11 + sum(initial.values()) + sum(reserve.values())

    def check(phase):
        state = row[phase] = read_state(s, cmd, view, identity, phase, total)
        if phase in ("opened", "pickup", "held"):
            expected = initial | ({8: 11} if phase == "opened" else {})
            require(state["bag"] == expected and state["stock"] == reserve, f"{phase}: {state}")
        return state

    check("opened")
    click(s, left + 160, top + 224)
    check("pickup")
    y = top + (166 if view in ("lower", "bag") else 98)
    third = (left + 34, top + 224) if mixed else (left + 52, y)
    park = (left + 94, top + 8)
    # Move inside cell 1 before crossing. One move per leg avoids selecting intervening cells.
    points = [(left + 15, y), (left + 17, y), (left + 34, y), third, park, third]

    def look(index, hold):
        if index == 3:
            s.frame(label + "-held")
        if index == 4:
            s.frame(label + "-clear")
            check("held")

    mark = s.chat_mark()
    row["points"] = points
    row["drag"] = s.drag(label, points, button=button, moves=1, at=look)
    time.sleep(.8)
    s.act("park", "mouse", "move", "--x", park[0], "--y", park[1])
    s.frame(label + "-release", 3)
    released = check("release")
    row["reported_slots"] = crossed(s, mark, button, view, mixed)
    verify_release(view, case, released, row["reported_slots"])
    close(s)
    closed = check("closed")
    open_view(s, view)
    s.act("park", "mouse", "move", "--x", park[0], "--y", park[1])
    s.frame(label + "-reopen", 3)
    reopened = check("reopen")
    require(closed["stock"] == released["stock"] == reopened["stock"] and not closed["carried"]
            and not reopened["carried"] and closed["bag"] == reopened["bag"], f"reopen: {reopened}")
    close(s)
    row["ledger_pass"] = True
    print("LEDGER PASS", label, released, row["reported_slots"])


def compare_frames(folder, label, row):
    """Check the fixture's opaque sand pixels and count shapes, ignoring selection tint and yellow caps."""
    from PIL import Image

    require(row["ledger_pass"], f"{label}: no verified release")
    x, y = row["points"][4]
    left, top = x - 94, y - 8
    cells = {f"cell {i + 1}": (left + 8 + 18 * i, row["points"][0][1] - 8) for i in (0, 1, 2, 4)}
    if "mixed" in label:
        cells["hotbar"] = (left + 26, top + 216)
    cells["cursor"] = (x - 8, y - 8)

    def marks(image, scale, cx, cy):
        def pixel(i, j):
            return image.getpixel((cx * scale + i, cy * scale + j))[:3]

        # Empty cells change tint under selection and the parchment under an empty cursor
        # varies a little. Only compare the textured sand itself (light top and dark side).
        centre = tuple(pixel(i, j) for i in range(6 * scale, 10 * scale) for j in range(3 * scale, 7 * scale))
        textured = any(max(channel) - min(channel) >= 32 for channel in zip(*centre))
        digits = set()
        for i in range(17 * scale):
            for j in range(17 * scale):
                r, g, b = pixel(i, j)
                if min(r, g) > 244 and (b > 244 or b < 100):
                    digits.add((i, j))
        return (centre if textured else ()), digits

    frames = []
    for phase in ("clear", "release"):
        stem = folder / f"{label}-{phase}"
        meta = json.loads(stem.with_suffix(".json").read_text(encoding="utf-8"))["window"]
        scale = int(meta["gui_scale"])
        with Image.open(stem.with_suffix(".png")) as image:
            require(scale in (2, 3) and image.size == (meta["width"], meta["height"]), f"{label}: window")
            frames.append({key: marks(image, scale, *pos) for key, pos in cells.items()})
    return [key for key in cells if frames[0][key] != frames[1][key]]


def compare(root):
    results = []
    for path in sorted(root.rglob("report.json")):
        for label, row in json.loads(path.read_text(encoding="utf-8")).items():
            different = compare_frames(path.parent, label, row)
            print(path.parent.relative_to(root), label, "DIFF " + ", ".join(different) if different else "MATCH")
            results.append(not different)
    require(results, "no trials to compare")
    if not all(results):
        raise SystemExit(f"{results.count(False)} of {len(results)} previews differ from release")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--client", type=Path)
    parser.add_argument("--server", type=Path)
    parser.add_argument("--evidence", type=Path, required=True)
    parser.add_argument("--compare", action="store_true", help="compare saved frames only")
    parser.add_argument("--views", nargs="+", choices=VIEWS, default=VIEWS)
    parser.add_argument("--cases", nargs="+", choices=CASES, default=CASES)
    args = parser.parse_args()
    if args.compare:
        return compare(args.evidence)
    if not args.client or not args.server:
        parser.error("provide --client and --server for a live run")
    for path in (args.client, args.server):
        require((path / coppermine_client.MARKER).is_file(), f"not disposable: {path}")
    name = coppermine_client.client_user(args.client)
    require(name, "prepare the client with --user")
    s = ui.Session(args.client, args.evidence, name)
    server = rcon.Rcon.for_server(args.server)
    cmd = server.command
    require(s.status()["in_world"] and s.state()["player"]["name"] == name, "join as the prepared player first")
    require(re.search(rf"There are 1 .*: {name}\s*$", cmd("list")), "expected one matching QA player")
    close(s)
    cmd("difficulty peaceful")
    cmd(f"gamemode survival {name}")
    cmd(f"tp {name} 0.5 -60 1.5 0 29.2")
    time.sleep(2)
    if "Test passed" in cmd(f"execute if block {POS} minecraft:air"):
        cmd(f"setblock {POS} coppermine:project_table")
    require('id: "coppermine:project_table"' in cmd(f"data get block {POS}"), "reserve air or the test table")
    rows = {}
    try:
        for view in args.views:
            for case in args.cases:
                if view == "bag" and case not in ("left", "right"):
                    continue
                row = rows[f"{view}-{case}"] = {"ledger_pass": False}
                trial(s, cmd, row, view, case)
        require(rows, "no applicable cases for selected view")
    finally:
        server.close()
        (args.evidence / "report.json").write_text(json.dumps(rows, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
