"""Verify the captures offline with the Python standard library."""
import json
from pathlib import Path
import re
import sys

if not __debug__:
    raise RuntimeError("Use Python without -O")

SAND, BELT = "minecraft:sand", "coppermine:work_belt"
GOLD = dict(id="minecraft:gold_ingot", count=1)
ID = [484, 13, 250, 1]
HELD = [dict(Slot=0, Type=GOLD, Quantity=1)]
TABLE = [dict(Slot=0, Type=GOLD, Quantity=3)]
for i in range(1, 28):
    key = dict(id=SAND, count=1, components={"minecraft:custom_name": json.dumps("Red" + str(i))})
    TABLE.append(dict(Slot=i, Type=key, Quantity=1))


def stack(name, case, n):
    return dict(id=SAND, count=n, components={"minecraft:custom_name": json.dumps(name),
                                             "minecraft:custom_data": {"Case": case}})


OLD, HALF = stack("Red28", 1, 6), stack("Red28", 1, 3)
CASE, BLUE, NAME = stack("Red28", 4, 6), stack("Blue29", 3, 4), stack("Red29", 1, 6)
BAG = [CASE, BLUE, NAME]
TRIALS = {"baseline": CASE, "ordinary": OLD, "count": HALF, "case": CASE, "name": NAME, "outside": BLUE}
VETO = {"case", "name", "outside"}


def desc(v):
    data = v["components"]
    return "/".join([json.loads(data["minecraft:custom_name"]), str(data["minecraft:custom_data"]["Case"]),
                     str(v["count"])])


def custody(row, mirror, item, phase):
    idle = phase == "base"
    taking = phase in ("lift", "bag")
    replaced = phase == "swap"
    b_has_original = item != OLD and (taking or replaced)
    b_holds = (HALF if item == HALF else OLD) if b_has_original else None
    b_bag = [dict(v, Slot=i) for i, v in enumerate(BAG) if idle or item != v]
    if phase == "ready" and item in BAG:
        b_holds = item
    if phase == "bag" and b_holds:
        b_bag.append(dict(b_holds, Slot=3))
        b_holds = None
    a_holds = item if phase == "lift" else None
    a_bag = [dict(item, Slot=1)] if phase == "bag" else []
    table = TABLE.copy()
    if not taking:
        g = item if replaced else OLD
        table.append(dict(Slot=53, Type=dict(g, count=1), Quantity=g["count"]))
    assert row["table"] == table and row["held"] == HELD and row["belt"] == ID
    assert row["other"] == b_bag + [mirror] and row["loose"] == a_bag
    assert row["cursor"] == a_holds and row["live"] == (a_holds["count"] if a_holds else 0)
    assert row["otherCursor"] == b_holds and row["drops"] == []
    drawer = sum(v["Quantity"] for v in table if v["Type"]["id"] == SAND)
    assert drawer + sum(v["count"] for v in a_bag + b_bag + [a_holds, b_holds] if v) == 49


def saved(players, row):
    assert set(players) == {"a", "b"}
    a, b = players["a"], players["b"]
    belt, *loose = a["inventory"]
    assert a["cursor"] is None and not a["worn"] and loose == row["loose"]
    assert (belt["id"], belt["Slot"], belt["count"]) == (BELT, 0, 1)
    tag = belt["components"]["minecraft:custom_data"]
    assert tag["BeltId"] == ID and tag["Stock"] == HELD and not tag["BeltTable"]
    assert b == dict(inventory=row["other"][:-1], worn=[dict(row["other"][-1], Slot=0)], cursor=None)


def trace(folder):
    events = []
    for line in (folder / "server.txt").read_text().splitlines():
        match = re.search(r"PICKUP775 ([AB]) (\d+) (.*)", line)
        if match:
            actor, tick, fields = match.groups()
            event = dict(field.split("=") for field in fields.split())
            assert event["slot"] == "108" and event["active"] == "true"
            assert event["button"] in ("0", "1")
            events.append(dict(actor=actor, tick=int(tick), **event))
    for actor in "AB":
        lines = (folder / (actor.lower() + "-trace.txt")).read_text()
        slots = re.findall(r"ProjectTableMenu menu=(\d+) PICKUP button=(\d+) slot=108 ", lines)
        assert slots == [(v["menu"], v["button"]) for v in events if v["actor"] == actor]
    assert [v["tick"] for v in events] == sorted(v["tick"] for v in events)
    return events


def verify(folder):
    def read(label):
        return json.loads((folder / (label + ".json")).read_text())

    mirror, = [s for s in read("initial")["other"] if s["Slot"] == 94]
    assert mirror["id"] == BELT and mirror["count"] == 1 and not mirror["components"]["minecraft:custom_data"].get("Stock")
    events = trace(folder)
    a_clicks = iter(e for e in events if e["actor"] == "A" and e["cursor"] == "empty")
    delay = iter((folder / "delay.txt").read_text().splitlines())
    last = clock = count = 0

    def timed(record):
        nonlocal last, clock
        lo, hi = record["ticks"]
        assert last <= lo <= hi <= record.get("end", hi)
        last = record.get("end", hi)
        assert clock < record["ns"][0] < record["ns"][1]
        clock = record["ns"][1]

    def sample(label, menu, item, phase, visible, lag=0):
        nonlocal count
        row = read(label)
        timed(row)
        assert (row["label"], row["delay"]) == (label, lag)
        assert row["a"]["menu"] == row["b"]["menu"] == menu
        custody(row, mirror, item, phase)
        group = row["table"][-1]
        qty = group["Quantity"] if group["Slot"] == 53 else 0
        physical = [[82 + i, 8 + 18 * (i % 9), 90 + 18 * (i // 9), SAND if i == 0 else "", int(i == 0)]
                    for i in range(26)] + [[108, 152, 126, SAND if qty else "", qty]]
        assert row["b"]["cells"] == physical
        assert row["a"]["field"][0] == (visible != "physical")
        if visible == "physical":
            assert row["a"]["cells"] == physical
        elif visible == "first":
            assert row["a"]["cells"] == [[idx, 8 + 18 * (i % 9), 90 + 18 * (i // 9), SAND, 1]
                                         for i, idx in enumerate([*range(11, 37), 82])]
        elif visible == "none":
            assert row["a"]["cells"] == []
        else:
            assert row["a"]["cells"] == [[108, 8, 90, SAND if visible else "", visible]]
        count += 1
        return row

    sample("initial", 1, CASE, "base", 6)
    for menu, (case, item) in enumerate(TRIALS.items(), 1):
        stale, veto = case != "ordinary", case in VETO
        order = iter(read(case + "-order"))

        def act(name):
            action = next(order)
            assert action["action"] == name
            timed(action)
            if name in ("delay", "direct"):
                stamp, value = next(delay).split()
                assert float(stamp) * 1e9 >= action["ns"][0] and float(stamp) * 1e9 <= action["ns"][1]
                assert int(value) == (5 if name == "delay" else 0)
            return action

        def check_click(low, high, prediction, decision):
            e = next(a_clicks)
            assert low <= e["tick"] <= high and int(e["menu"]) == menu and e["button"] == "0"
            assert e["changes"] == "1" and e["projectedSlot"] == "empty"
            assert e["predicted"] == desc(prediction) and e["source"] == desc(item)
            assert e["decision"] == decision
            assert (e["packet"] != e["server"]) == (stale and prediction == OLD)
            print(case, e["tick"], e["predicted"], "vs", e["source"], e["decision"])

        prefix = case + "-"
        sample(prefix + "ready", menu, item, "ready", 6)
        if stale:
            act("delay")
            other = act("B")
            before = sample(prefix + "intervened", menu, item, "swap", 6, 5)
            peer, = [e for e in events if e["actor"] == "B" and other["ticks"][0] <= e["tick"] <= before["ticks"][0]]
            assert int(peer["menu"]) == menu and peer["source"] == desc(OLD)
            assert peer["cursor"] == ("empty" if item == HALF else desc(item))
            assert peer["button"] == ("1" if item == HALF else "0")
        a = act("A")
        if stale:
            assert a["ns"][1] - other["ns"][0] < 5_000_000_000
            sample(prefix + "pending", menu, item, "swap", 0, 5)
            act("direct")
        assert next(order, None) is None
        low = last if stale else a["ticks"][0]
        first = sample(prefix + "first", menu, item, "swap" if veto else "lift",
                       "first" if item == BLUE else 6 if veto else 0)
        check_click(low, first["ticks"][0], OLD, "refuse" if veto else "baseline" if case == "baseline" else "continue")
        if veto:
            sample(prefix + "visible", menu, item, "swap", item["count"])
            low = last
            retry = sample(prefix + "retry", menu, item, "lift", 0)
            check_click(low, retry["ticks"][0], item, "continue")
        sample(prefix + "parked", menu, item, "bag", 0)
        reopened = sample(prefix + "reopen", menu + 1, item, "bag", "none" if item == BLUE else "first")
        save = read(prefix + "saved")
        assert save["tick"] >= last
        last = save["tick"]
        saved(save["players"], reopened)
        if item != BLUE:
            sample(prefix + "reset", menu + 1, item, "base", "physical")
    assert next(a_clicks, None) is None and next(delay, None) is None
    stopped = read("stopped")
    assert stopped["block"] == "coppermine:project_table" and not stopped["grid"] and stopped["table"] == TABLE
    saved(stopped["players"], reopened)
    print(count, "paired readings,", len(events), "slot 108 receipts, six saves and shutdown agree. 49 sand, four gold.")


if __name__ == "__main__":
    verify(Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("records"))
