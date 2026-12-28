"""Check the #749 physical bench receipts offline. No game, private markers or network."""
import json
from pathlib import Path

BASE, SINGLE, BULK = "gear.0.320.0.0", "gear.1.344.1.0", "gear.4.391.4.0"
BLOCK, INGOT = "copper_block", "copper_ingot"
# Final units, max durability, blocks and loose ingots in each case barrel.
STOCK = {
    "one": (0, 320, 2, 0), "merge": (4, 391, 1, 57), "two": (4, 391, 0, 1),
    "late": (4, 391, 0, 1), "full": (0, 320, 2, 0), "hotbar": (0, 320, 2, 0),
    "worn": (4, 391, 0, 1), "single": (1, 344, 1, 8),
}
# Slot gestures, in order. The worn Apply widget isn't a slot.
ATTEMPTS = {
    "one": [("pre", "QUICK_MOVE")], "merge": [("quote", "QUICK_MOVE")],
    "two": [("quote", "QUICK_MOVE")], "late": [("pre", "QUICK_MOVE"), ("restored", "QUICK_MOVE")],
    "full": [("blocked", "QUICK_MOVE")], "hotbar": [("quote", "SWAP")],
    "worn": [], "single": [("quote", "PICKUP")],
}


def require(ok, label):
    if not ok:
        raise ValueError(label)


def unique(pairs):
    result = {}
    for k, v in pairs:
        require(k not in result, "duplicate " + k)
        result[k] = v
    return result


def fields(tokens):
    return unique(token.split("=", 1) for token in tokens)


def saved(before, after):
    expected = {}
    for name, (units, maximum, blocks, ingots) in STOCK.items():
        items = {"minecraft:" + k: n for k, n in [(BLOCK, blocks), (INGOT, ingots)] if n}
        expected[name] = [units, maximum, items]
    for snap, extra in [(before, dict(unique=1, unpaid=True, dirt=2176, blocks=2)),
                        (after, dict(unique=8, stock=expected))]:
        size = snap["entity_region_bytes"]
        require(all(type(snap[k]) is int for k in ("world", "chunk", "entity_region_bytes"))
                and 0 <= snap["chunk"] <= snap["world"] and (size == 0 or size >= 8192), "region or clocks")
        want = dict(world=snap["world"], chunk=snap["chunk"], entity_region_bytes=size,
                    starter=1, tickets=0, loose=0, **extra)
        require(json.dumps(snap, sort_keys=True) == json.dumps(want, sort_keys=True), "stopped stock")


def live(lines, before, after):
    records = {}
    it = iter(lines)
    tick = -1

    def read(label, case="-", action="see", *, free=36, stock="", mode="closed", hand="-"):
        nonlocal tick
        name, kind, op, clock, *parts = next(it).split()
        require((name, kind, op) == (label, "N740", action) and tick <= int(clock), "order " + label)
        tick = int(clock)
        actual = fields(parts)
        dirt = {"single": 33, "merge": 33, "worn": 35, "-": 0}.get(case, 34) * 64
        want = dict(case=case, menu="closed", other="-", free=str(free), dirt=str(dirt), stock=stock, loose="")
        if mode != "closed":
            offered = mode in ("single", "bulk")
            bulk = mode == "bulk"
            loaded = mode in ("single", "bulk", "blocked")
            require(all(int(actual[k]) > 0 for k in ("menu", "rev", "state")), label)
            want.update(menu=actual["menu"], rev=actual["rev"], state=actual["state"], hand=hand,
                        tool="-" if case == "worn" or mode == "spent" else BASE,
                        mat=BLOCK + ".1" if loaded else "-", status="2" if offered else "43" if loaded else "0",
                        preview=(SINGLE + "/" + (BULK if bulk else "-")) if offered else "-/-",
                        change="8/1" if bulk else "8/0" if offered else "0/0",
                        cost="1/1" if bulk else "1/0" if offered else "0/0")
        require(actual == want, "custody " + label)
        if mode != "closed" and case + ".quote" in records:
            require(actual["menu"] == records[case + ".quote"]["menu"], "changed menu " + label)
        records[label] = actual

    read("start", action="setup")
    for case in STOCK:
        def see(tag, free, stock, mode="closed", hand="-"):
            read(case + "." + tag, case, free=free, stock=stock, mode=mode, hand=hand)

        worn = case == "worn"
        blocks = 1 if case in ("two", "late", "worn") else 2
        empty = 2 if case in ("two", "late") else 1
        extra = ",11.copper_ingot.56" if case == "merge" else ""
        gear = ("0." if case == "hotbar" else "9.") + BASE + ","
        initial = "10.copper_block." + str(blocks) + extra
        if worn:
            initial += ",38." + BASE
        read(case, case, case, free=0, stock=initial if worn else gear + initial)
        see("target" if worn else "tool", 0 if worn else 1, initial, "load")
        remaining = "38." + BASE if worn else "10.copper_block.1" + extra if blocks == 2 else ""
        see("quote", empty, remaining, "bulk" if STOCK[case][0] == 4 else "single")
        if case in ("one", "late", "hotbar"):
            if case != "hotbar":
                see("pre", 1, remaining, "single")
            see("refused", 1, remaining, "single")
            if case != "hotbar":
                require(records[case + ".pre"] == records[case + ".refused"], "refusal " + case)
            if case == "late":
                see("restored", 2, remaining, "bulk")
                revisions = [int(records["late." + k]["rev"]) for k in ("quote", "pre", "restored")]
                require(revisions[0] < revisions[1] < revisions[2], "unchanged late revision")
        if case == "full":
            see("blocked", 0, remaining, "blocked")
            see("after", 0, remaining, "blocked")
            require(records["full.blocked"] == records["full.after"], "full refusal")
            see("space", 1, remaining, "single")
        if case in ("one", "hotbar", "full"):
            closed = gear + initial
        elif case == "single":
            bag = "9.copper_ingot.8,10.copper_block.1"
            see("cursor", 0, bag, "spent", SINGLE)
            closed = bag + ",12." + SINGLE
        else:
            closed = {"merge": "9." + BULK + ",10.copper_block.1,11.copper_ingot.57",
                      "worn": "10.copper_ingot.1,38." + BULK}.get(case, "9.copper_ingot.1,10." + BULK)
            see("applied" if worn else "taken", 0, closed, "spent")
        see("closed", 0, closed)
        if case == "one":
            read("stop.before", case, free=0, stock=closed)
            require(tick <= before["world"], "stop ordering")
            read("restart.after", case, free=0, stock=closed)
            require(before["world"] <= tick, "rejoin ordering")
        read(case + ".escrow", action="stow")
    require(tick <= after["chunk"], "last stow")
    read("done")
    require(tick <= after["world"] and next(it, None) is None, "server tail")
    return records


def matches(row, anchor):
    def compact(s):
        return s.replace(BASE, "gear.0.320").replace(SINGLE, "gear.1.344").replace(BULK, "gear.4.391")
    return row["id"] == anchor["menu"] and all(row[k] == compact(anchor[k]) for k in
            ("state", "rev", "status", "tool", "mat", "hand", "preview", "cost", "change"))


def controls(lines, records):
    # Menu identifiers can repeat after the server restart. Bind by ordered content packets.
    groups = []
    for i, line in enumerate(lines, 1):
        seq, clock, event, *tokens = line.split()
        require(int(seq) == i, "client sequence")
        if event == "content.1":
            groups.append([])
        row = fields(tokens)
        groups[-1].append((event, clock, row))
    for (case, expected), group in zip(ATTEMPTS.items(), groups, strict=True):
        quote = records[case + ".quote"]
        require(all(row["id"] == quote["menu"] for _, _, row in group), "menu " + case)
        attempts = [(i, event) for i, (event, _, _) in enumerate(group) if event.startswith("before.2.")]
        require(sum(event.startswith("after.2.") for event, _, _ in group) == len(expected), "pair " + case)
        for (i, event), (tag, kind) in zip(attempts, expected, strict=True):
            _, tick, row = group[i]
            end, at, later = group[i+1]
            require(event == "before.2.0." + kind and end == "after.2.0." + kind and tick == at
                    and row["shift"] == later["shift"] == str(kind == "QUICK_MOVE").lower()
                    and row == later and row["equipped"] == "false"
                    and matches(row, records[case + "." + tag]), "gesture " + case)
        if case == "hotbar":
            require(any(event == "before.30.0.QUICK_MOVE" for event, _, _ in group[:attempts[0][0]]),
                    "hotbar slot not vacated")
            refusal = records["hotbar.refused"]
            require(int(refusal["state"]) > int(quote["state"]) and refusal["rev"] == quote["rev"]
                    and any(event == "content." + refusal["state"] and matches(r, refusal)
                            for event, _, r in group[attempts[0][0]+2:]), "hotbar resync")
        start = attempts[-1][0] + 2 if attempts else 0
        if case == "worn":
            # Apply has no slot callback. Require the observed Shift quote and the subsequent server settlement.
            start = next(i+1 for i, (event, _, r) in enumerate(group) if event == "returned"
                         and r["equipped"] == r["shift"] == "true" and matches(r, quote)
                         and r["display"] == "Returns_1_×_Copper_Ingot")
        if STOCK[case][0]:
            result = "applied" if case == "worn" else "cursor" if case == "single" else "taken"
            require(any(event.startswith("data.") and matches(r, records[case + "." + result])
                        for event, _, r in group[start:]),
                    "client settlement " + case)
        if case == "single":
            gestures = [(event, r["hand"]) for event, _, r in group[start:]
                        if event.startswith(("before.", "after."))]
            require(gestures == [("before.6.0.PICKUP", "gear.1.344"), ("after.6.0.PICKUP", "dirt.32"),
                                 ("before.7.0.PICKUP", "dirt.32"), ("after.7.0.PICKUP", "-")], "cursor stow")


def verify(server_rows, trace, before, after):
    saved(before, after)
    records = live(server_rows, before, after)
    controls(trace, records)
    print("Unpaid restart and eight final barrel counts matched. Checked result gestures including hotbar SWAP.")


if __name__ == "__main__":
    root = Path(__file__).resolve().parent
    def read(name):
        return (root / name).read_text(encoding="utf-8")
    verify(read("server.rows").splitlines(), read("trace.rows").splitlines(),
           json.loads(read("before.json"), object_pairs_hook=unique),
           json.loads(read("saved.json"), object_pairs_hook=unique))
