"""Offline audit of the recorded run, including action order, component custody and the saved outcome."""
import json
from pathlib import Path
import re
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "find"))
from check import groups

if not __debug__:
    raise RuntimeError("Run without -O")


def named(name, case, count):
    return dict(id="minecraft:sand", count=count, components={
        "minecraft:custom_name": json.dumps(name), "minecraft:custom_data": {"Case": case}})


OLD, RED, BLUE = named("Red28", 1, 6), named("Red29", 2, 5), named("Blue29", 3, 4)
BELT = "coppermine:work_belt"
ID = [484, 13, 250, 1]
HELD = [dict(Slot=0, Type=dict(id="minecraft:gold_ingot", count=1), Quantity=1)]
FIXED = groups(True, 14)
FIRST = [[i, 8 + 18 * (k % 9), 90 + 18 * (k // 9), "minecraft:sand", 1]
         for k, i in enumerate([*range(11, 37), 82])]


def cell(n, physical=False):
    return [108, 152 if physical else 8, 126 if physical else 90, "minecraft:sand" if n else "", n]


def stock(row, mirror, item, state):
    # B keeps the unused replacement. At reset or start both replacements are in B's hotbar.
    red = item == RED
    other = [dict(BLUE, Slot=1)] if red else [dict(RED, Slot=0)]
    if state == "base":
        other = [dict(RED, Slot=0), dict(BLUE, Slot=1)]
    if state == "bag":
        other.append(dict(OLD, Slot=2))
    a = item if state == "lift" else None
    b = item if state == "ready" else OLD if state in ("swap", "lift") else None
    group = OLD if state in ("base", "ready") else item if state == "swap" else None
    table = FIXED.copy()
    if group:
        table.append(dict(Slot=53, Type=dict(group, count=1), Quantity=group["count"]))
    assert row["table"] == table and row["other"] == other + [mirror]
    assert row["loose"] == ([dict(item, Slot=1)] if state == "bag" else [])
    assert row["cursor"] == a and row["live"] == (a["count"] if a else 0)
    assert row["otherCursor"] == b and row["drops"] == []
    assert row["belt"] == ID and row["held"] == HELD
    sand = sum(x["Quantity"] for x in table if x["Type"]["id"] == "minecraft:sand")
    assert sand + sum(x["count"] for x in other + row["loose"] + [a, b] if x) == 42
    physical = [[82 + i, 8 + 18 * (i % 9), 90 + 18 * (i // 9),
                 "minecraft:sand" if i == 0 else "", int(i == 0)] for i in range(26)]
    return physical + [cell(group["count"] if group else 0, True)]


def inputs(folder, actor, sequence):
    clicks = [json.loads(s) for s in (folder / (actor + "-clicks.jsonl")).read_text().splitlines()]
    trace = (folder / (actor + "-trace.txt")).read_text().splitlines()
    coords = {-2: (277.5, 26), -1: (209, 99), 64: (123, 242), 65: (141, 242),
              66: (159, 242), 108: (267, 152), "result": (123, 116)}
    assert len(clicks) == sum(len(seq) for seq in sequence)
    i, j, relevant = 0, 0, []
    for menu, seq in enumerate(sequence, 1):
        for index in seq:
            row = clicks[i]
            i += 1
            x, y = coords[index]
            assert row["status"] == 200 and row["request"] == dict(action="click", x=x, y=y, button=0)
            reply = row["reply"]
            assert all(reply[k] for k in ("ok", "handled", "pressed", "released"))
            assert (reply["x"], reply["y"], reply["button"]) == (x, y, 0)
            if index == -2:  # Close Find is local.
                continue
            slot = 108 if index == "result" else index
            action = "PICKUP button=0" if slot != -1 else "action=1025"
            assert f"remote ProjectTableMenu menu={menu} {action} slot={slot} " in trace[j]
            if (actor == "a" and index == "result") or (actor == "b" and index == 108):
                relevant.append(row["game_time_before"])
            j += 1
    assert j == len(trace)
    return relevant


def verify(folder):
    def read(label):
        return json.loads((folder / (label + ".json")).read_text())

    a_ticks = inputs(folder, "a", [["result", 65]] + [[-2, -1, 65, 108, "result", 65]] * 3)
    b_ticks = inputs(folder, "b", [[-1, 64, 108, 66]] + [[-1, 66, 108, 64, 64, 108, 66]] * 2
                     + [[-1, 66, 108, 64, 65, 108, 108, 65, 65, 108, 66], [-1]])
    full = (folder / "full.txt").read_text()
    assert re.findall(r"ProjectTableMenu menu=(\d+)", full) == ["2", "3", "4"]
    changes = iter((folder / "delay.txt").read_text().splitlines())
    mirror, = [v for v in read("initial")["other"] if v["Slot"] == 94]
    assert mirror["id"] == BELT and mirror["count"] == 1
    assert not mirror["components"]["minecraft:custom_data"].get("Stock")
    last_tick = last_ns = count = 0

    def ordered(event):
        nonlocal last_tick, last_ns
        first, last = event["ticks"]
        assert last_tick <= first <= last <= event.get("end", last)
        assert last_ns < event["ns"][0] < event["ns"][1]
        last_ns, last_tick = event["ns"][1], event.get("end", last)

    def row(label, menu, item, state, visible, focus, delay=0):
        nonlocal count
        r = read(label)
        assert label == r["label"] and r["delay"] == delay
        ordered(r)
        physical = stock(r, mirror, item, state)
        a, b = r["a"], r["b"]
        assert a["menu"] == b["menu"] == menu
        assert b["field"] == [False, False] and b["cells"] == physical
        assert b["arrows"] == [not r["otherCursor"], False]
        assert a["field"] == [visible != "physical", focus] and (a["focus"] == "EditBox") == focus
        if visible == "physical":
            assert a["cells"] == physical
        elif visible == "first":
            assert a["cells"] == FIRST
            assert a["arrows"] == ([False, True] if label == "blue-back" else [])
        else:
            assert a["cells"] == [cell(visible)]
            assert a["arrows"] == [focus or state == "bag", False]
        count += 1
        return r

    row("initial", 1, RED, "base", 6, True)
    for menu, case in enumerate(("settled", "stale", "flight", "outside"), 1):
        item = BLUE if case == "outside" else RED
        if item == BLUE:
            row("blue-ready", 4, BLUE, "ready", 6, True)
            row("blue-hidden", 4, BLUE, "swap", "first", True)
            row("blue-back", 4, BLUE, "base", "first", True)
        order = read(case + "-order")
        assert order["mode"] == {"settled": "settled", "flight": "inflight"}.get(case, "stale")
        events = iter(order["events"])

        def action(name):
            event = next(events)
            assert event["action"] == name
            ordered(event)
            if name in ("delay", "direct"):
                stamp, value = next(changes).split()
                assert event["ns"][0] <= float(stamp) * 1e9 <= event["ns"][1]
                assert int(value) == (5 if name == "delay" else 0)
            else:
                client_tick = a_ticks[menu - 1] if name == "A" else b_ticks[[0, 2, 4, 8][menu - 1]]
                assert event["ticks"][0] <= client_tick <= event["ticks"][1]
            return event

        def sample(step, *args):
            return row(case + "-" + step, menu, item, *args)

        sample("ready", "ready", 6, True)
        lag = 0 if menu == 1 else 5
        if lag:
            started = action("delay")
        if case == "flight":
            take = action("A")
            sample("waiting", "ready", 0, False, lag)
        exchange = action("B")
        shown = {"settled": 5, "flight": 0}.get(case, 6)
        mid = sample("swapped", "swap", shown, case != "flight", lag)
        if case != "flight":
            take = action("A")
        if case in ("stale", "outside"):
            sample("pending", "swap", 0, False, lag)
            assert take["ns"][1] - exchange["ns"][0] < 5_000_000_000
        if lag:
            action("direct")
            assert started["ns"][1] <= take["ns"][0] and mid["ns"][1] - started["ns"][0] < 5_000_000_000
        assert next(events, None) is None
        shown = "first" if item == BLUE else 0
        paid = sample("paid", "lift", shown, False)
        sample("parked", "bag", shown, False)
        row(case + "-reopen", menu + 1, item, "bag", "first", False)
        if item == RED:
            row(case + "-reset", menu + 1, item, "base", "physical", False)
        print(case, "server at swap", mid["ticks"], "paid", paid["ticks"], paid["cursor"]["components"])
    assert next(changes, None) is None
    last = row("names", 5, BLUE, "bag", "first", False)
    saved = read("stopped")
    assert saved["block"] == "coppermine:project_table" and saved["grid"] == [] and saved["table"] == last["table"]
    assert set(saved["players"]) == {"a", "b"}
    a, b = saved["players"]["a"], saved["players"]["b"]
    assert a["cursor"] is None and a["worn"] == [] and a["inventory"][1:] == last["loose"]
    belt = a["inventory"][0]
    assert (belt["Slot"], belt["id"], belt["count"]) == (0, BELT, 1)
    tag = belt["components"]["minecraft:custom_data"]
    assert tag["BeltId"] == ID and tag["Stock"] == HELD and not tag["BeltTable"]
    assert b == dict(inventory=last["other"][:-1], worn=[dict(mirror, Slot=0)], cursor=None)
    print(count, "paired views, 50 clicks, 47 traces and both saved players agree. 42 sand, four gold.")


if __name__ == "__main__":
    verify(Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("records"))
