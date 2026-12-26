"""#484. Drag two different stacks across the lower Belt tabs of one placed Project Table.

python tools/mcbotty/scenarios/belt_lower_drag.py --alpha runs/qa-client-astra --bravo runs/qa-client-bravo \
    --server runs/qa-server-belts --evidence EVIDENCE_DIR

Use two named survival clients on the same disposable flat server, GUI scales 2 or 3. Start in-world with
empty one-page worn starter belts, empty last hotbar slots, no dirt or sand in either player's inventory or
on the ground, and an empty Project Table at 0 -60 3. Leaves the items in place for inspection.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import ui  # noqa: E402
from belt_reach import click, holding, named, press, use  # noqa: E402
from belt_two_players import Run  # noqa: E402
from project_find_memory import close  # noqa: E402

POS = "0 -60 3"


def require(ok, why):
    if not ok:
        raise RuntimeError(why)


def lower(s):
    use(s)
    require(s.screen_class().endswith("ProjectTableScreen"), f"{s.name} missed the table")
    require(press(s, "Belt", 30), f"{s.name} needs a worn belt")


def inventory(run, s, item):
    # A filtered NBT command fails when two separate stacks match the same id.
    bag = run.cmd(f"data get entity {s.name} Inventory")
    require("has the following entity data" in bag, f"cannot read {s.name} inventory")
    count = sum(int(re.search(r"count: (\d+)", part)[1]) for part in re.findall(r"\{[^{}]+\}", bag)
                if f'id: "{item}"' in part and "Slot:" in part)
    all_held = run.cmd(f"clear {s.name} {item} 0")
    match = re.search(r"Found (\d+)", all_held)
    require(match or "No items were found" in all_held, all_held)
    belt = run.cmd(f'data get entity {s.name} Inventory[{{id:"coppermine:work_belt"}}]')
    require(re.search(r"Pages: 1\b", belt), f"{s.name} needs a one-page belt in the QA gear slot")
    types = re.findall(r'Type: \{[^{}]*id: "([^"]+)"', belt)
    amounts = list(map(int, re.findall(r'Quantity: (\d+)', belt)))
    require(len(types) == len(amounts) and len(set(types)) == len(types), "need plain distinct belt groups")
    return {"bag": count, "cursor": (int(match[1]) if match else 0) - count,
            "belt": dict(zip(types, amounts)).get(item, 0)}


def trial(run, row):
    a, b = run.players
    tests = {a: ("minecraft:dirt", 10, 0), b: ("minecraft:sand", 11, 1)}
    run.both(close)
    require("Test passed" in run.cmd(f"execute if block {POS} coppermine:project_table"), "reserve a table")
    for s, z, yaw in [(a, 1.5, 0), (b, 5.5, 180)]:
        run.cmd(f"gamemode survival {s.name}", f"tp {s.name} 0.5 -60 {z} {yaw} 29.2")
        slots = {i["slot"] for i in s.state()["player"]["inventory"] if not i["empty"]}
        require(8 not in slots, "empty hotbar slot 9 first")
        s.act("empty", "key", f"key.hotbar.{next(i + 1 for i in range(8) if i not in slots)}", "click")

    def snapshot(phase, expected, opened=False):
        table = run.cmd(f"data get block {POS}")
        ground = run.cmd(f"execute positioned {POS} as @e[type=item,distance=..16] run data get entity @s Item")
        out = row[phase] = {}
        for s, (item, count, _) in tests.items():
            other = b if s == a else a
            record = out[s.name] = inventory(run, s, item)
            require(item not in table + ground and not any(inventory(run, other, item).values()),
                    f"{phase}: {item} outside its owner")
            require(sum(record.values()) == sum(expected[s]), f"{phase}: {s.name} {record}")
            if opened:
                menu = s.screen()["slots"]
                stock = [v for v in menu if v.get("active") and v["item"].get("id") == item]
                record["visible"] = {v["menu_index"]: v["item"]["count"] for v in stock}
                # The bridge truncates the menu at 256 slots, before the lower Belt cells.
                # Check the player state separately and inspect the numbered groups in the frames.
                player = s.state()["player"]
                bar = {v["slot"]: None if v["empty"] else [v["id"], v["count"]]
                       for v in player["inventory"] if v["slot"] < 9}
                record["hotbar"] = [bar[i] for i in range(9)]
                record["selected"] = player["selected_slot"]
                # With the lower Belt selected, only the hotbar should show this marker
                # among the result, grid, drawer and player slots through index 72.
                visible = {i: n for i, n in record["visible"].items() if i <= 72}
                expected_bar = {64 + i: stack[1] for i, stack in bar.items() if stack and stack[0] == item}
                require(visible == expected_bar, f"{phase}: menu {visible} differs from hotbar {expected_bar}")
                visible_bag = sum(v["count"] for v in player["inventory"]
                                  if not v["empty"] and v["id"] == item)
                require(visible_bag == record["bag"], f"{phase}: stale bag {record}")
        for s in tests:
            record = out[s.name]
            require(tuple(record[k] for k in ("bag", "cursor", "belt")) == expected[s],
                    f"{phase}: {s.name} {record}")

    snapshot("initial", {s: (0, 0, 0) for s in tests})
    for s, (item, count, _) in tests.items():
        run.cmd(f"item replace entity {s.name} hotbar.8 with {item} {count}")
    run.both(lower)
    snapshot("opened", {s: (count, 0, 0) for s, (_, count, _) in tests.items()}, True)
    points = {}
    for s, (item, _, _) in tests.items():
        # Compact screens omit Reserves. Anchor the lower rows to their own tab.
        tab = named(s, "Inventory")
        require(tab and holding(s, item) == [72], "expected the marker in the last hotbar slot")
        left, top = tab["x"] - 7, tab["y"] - 145
        # Vanilla adds cells on a drag event. Include movement inside the first cell before crossing.
        points[s] = [(left + offset, top + 166) for offset in (15, 17, 34, 52)]
        click(s, left + 160, top + 224)
    snapshot("held", {s: (0, count, 0) for s, (_, count, _) in tests.items()}, True)
    start = time.monotonic()
    times = row["gestures"] = {}

    def drag(s):
        window = times[s.name] = {"button": tests[s][2], "held_ms": []}

        def note(index, hold):
            window["held_ms"].append(round((time.monotonic() - start) * 1000))
            if index == len(points[s]) - 1:
                s.act("drag", "frame", "held", "--settle", 0)

        result = s.drag("lower", points[s], button=tests[s][2], moves=1, at=note)
        window["events"] = result["drag_events"]

    run.both(drag)
    require(max(v["held_ms"][0] for v in times.values()) < min(v["held_ms"][-1] for v in times.values()),
            "no measured overlap between holds")
    time.sleep(1)
    run.both(lambda s: s.act("park", "mouse", "move", "--x", 226, "--y", 25))
    run.both(lambda s: s.frame("released"))
    split = inventory(run, b, tests[b][0])["belt"]
    require(split in (1, 3), f"unexpected right drag amount {split}")
    row["right_drag"] = "one per cell" if split == 3 else "single pickup fallback"
    snapshot("released", {a: (0, 0, 10), b: (0, 11 - split, split)}, True)
    run.both(close)
    time.sleep(.7)
    settled = {a: (0, 0, 10), b: (11 - split, 0, split)}
    snapshot("closed", settled)
    run.both(lower)
    snapshot("reopened", settled, True)
    run.both(lambda s: s.act("park", "mouse", "move", "--x", 226, "--y", 25))
    run.both(lambda s: s.frame("reopened"))
    run.both(close)
    row["conserved"] = True
    row["pass"] = split == 3
    require(row["pass"], "right drag deposited once instead of once per crossed cell")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("alpha", "bravo", "server", "evidence"):
        parser.add_argument("--" + key, required=True)
    run = Run(parser.parse_args())
    row = {"pass": False}
    try:
        trial(run, row)
    finally:
        (run.out / "report.json").write_text(json.dumps(row, indent=2) + "\n", encoding="utf-8")
