"""Offline check of the preserved #740 failure specimen. No game, network or writes."""
import json
from pathlib import Path
import re
import sys


def require(ok, message):
    if not ok:
        raise ValueError(message)


def unique(pairs):
    result = {}
    for k, v in pairs:
        require(k not in result, "duplicate field " + k)
        result[k] = v
    return result


def lines(root, name):
    f = root / name
    require(f.is_file() and not f.is_symlink() and f.stat().st_size <= 1_000_000, name)
    return f.read_text(encoding="utf-8").splitlines()


def number(s):
    require(re.fullmatch(r"0|[1-9][0-9]*", s), "invalid number")
    return int(s)


CASES = ("single", "merge", "full", "one", "swap", "remove", "quick")
BASE = "gear.0.320.0.0"
SINGLE = "gear.1.344.1.0"
BULK = "gear.4.391.4.0"
QUARTZ = "gear.1.320.0.1"
CU = "copper_block.1"
QZ = "quartz_block.1"
C_PREVIEW = SINGLE + "/" + BULK
Q_PREVIEW = QUARTZ + "/gear.2.320.0.2"
SPILL = "copper_ingot.1"


def server(root):
    """Check every checkpoint, including physical slot addresses. Ticks may coincide."""
    expected = {}

    def row(tag, case="-", action="see", *, free=36, dirt=0, stock="", loose="", menu="closed",
            state=0, rev=0, status=0, tool="-", mat="-", hand="-", preview="-/-", change="0/0"):
        values = dict(case=case, menu=str(menu), other="-", free=str(free), dirt=str(dirt), stock=stock, loose=loose)
        if menu != "closed":
            values.update(state=str(state), rev=str(rev), status=str(status), tool=tool, mat=mat,
                          preview=preview, cost="1/1" if status == 2 else "0/0", change=change, hand=hand)
        expected[tag] = action, values

    row("start", action="setup")
    for case, menu in zip(CASES, [2, 4, 6, 8, 10, 12, 2], strict=True):
        tight = case in ("merge", "full", "one")
        extra = ",11.copper_ingot.56" if case == "merge" else ",11." + QZ if case in ("swap", "quick") else ""
        dirt = 2112 if case == "merge" else 2176 if tight else 0
        start = 0 if tight else 33 if extra else 34
        material = "10.copper_block." + ("2" if tight else "1")
        initial = "9." + BASE + "," + material + extra
        row(case, case, case, free=start, dirt=dirt, stock=initial)

        def checkpoint(suffix, free, stock="", loose="", **fields):
            row(case + "." + suffix, case, free=free, dirt=dirt, stock=stock, loose=loose,
                menu=menu if fields else "closed", **fields)

        if case == "single":
            checkpoint("open", start, initial, state=1, rev=1)
        checkpoint("tool", start + 1, material + extra, state=3, rev=2, tool=BASE)
        bag = ("10." + CU + extra) if tight else extra.lstrip(",")
        quote = dict(tool=BASE, mat=CU, status=2, preview=C_PREVIEW, change="8/1")
        checkpoint("quote", 1 if tight else start + 2, bag, state=5 if tight else 7, rev=3, **quote)
        if case in ("one", "merge"):
            checkpoint("pre", 1, bag, state=5, rev=3, **quote)
            stock = "9." + BULK + ",10." + CU + (",11.copper_ingot.57" if case == "merge" else "")
            loose = SPILL if case == "one" else ""
            checkpoint("taken", 0, stock, loose, state=10 if loose else 11, rev=4)
            checkpoint("closed", 0, stock, loose)
            if loose:
                checkpoint("check", 0, stock, loose)
        elif case == "full":
            for tag in ("blocked", "after"):
                checkpoint(tag, 0, bag, state=7, rev=4, status=43, tool=BASE, mat=CU)
            checkpoint("space", 1, bag, state=9, rev=5, **quote)
            checkpoint("closed", 0, initial)
        elif case == "single":
            checkpoint("taken", 35, "0.copper_ingot.8", state=13, rev=4, hand=SINGLE)
            checkpoint("closed", 34, "0.copper_ingot.8,9." + SINGLE)
        elif case == "remove":
            checkpoint("rejoined", 36, loose=CU + "," + BASE)
            checkpoint("recovered", 34, "0." + CU + ",1." + BASE)
        else:
            checkpoint("swapped", 36, state=9, rev=4, status=2, tool=BASE,
                       mat=QZ, hand=CU, preview=Q_PREVIEW, change="3/1")
            if case == "swap":
                checkpoint("taken", 34, "0.quartz.3,11." + CU, state=15, rev=5, hand=QUARTZ)
                checkpoint("closed", 33, "0.quartz.3,9." + QUARTZ + ",11." + CU)
            else:
                checkpoint("back", 35, bag, state=11, rev=5, **quote)
                checkpoint("closed", 33, "0." + BASE + ",1." + CU + extra)
        row(case + ".escrow", action="stow")
        if case == "remove":
            row("quick.before")
    row("done")
    ticks = {}
    for raw, (tag, (action, want)) in zip(lines(root, "server.rows"), expected.items(), strict=True):
        name, kind, op, tick, *fields = raw.split()
        require((name, kind, op) == (tag, "N740", action), "operation " + tag)
        require(unique(f.split("=", 1) for f in fields) == want, "custody " + tag)
        ticks[tag] = number(tick)
    times = list(ticks.values())
    require(times == sorted(times) and ticks["one.check"] > ticks["one.closed"]
            and ticks["remove.rejoined"] > ticks["remove.quote"], "server clocks")
    return {tag: values for tag, (_, values) in expected.items()}, ticks


# Shift is observed in both click callbacks, independently of the server's result.
LOAD = ["3.0.QUICK_MOVE", "4.0.QUICK_MOVE"]
SPLIT = ["3.0.QUICK_MOVE", "4.0.PICKUP", "1.1.PICKUP", "4.0.PICKUP"]
SWAP = ["5.0.PICKUP", "1.0.PICKUP", "5.0.PICKUP"]
TAKE = ["2.0.PICKUP", "3.0.PICKUP"]
SHIFT = ["2.0.QUICK_MOVE"]
CLICKS = {
    "single": LOAD + TAKE,
    "merge": SPLIT + SHIFT,
    "full": SPLIT + ["6.1.PICKUP", "3.0.PICKUP"] + SHIFT + ["3.0.PICKUP", "6.0.PICKUP"],
    "one": SPLIT + SHIFT,
    "swap": LOAD + SWAP + TAKE,
    "remove": LOAD + ["1.0.PICKUP"],
    "quick": LOAD + SWAP * 2,
}
FIELDS = "id state rev status tool mat hand family preview cost change bits shift".split()
FAMILY = {"-": "-", CU: "copper_ingot.9", QZ: "quartz.4"}
SHORT = {BASE: "gear.0.320", SINGLE: "gear.1.344", QUARTZ: "gear.1.320",
         C_PREVIEW: "gear.1.344/gear.4.391", Q_PREVIEW: "gear.1.320/gear.2.320"}


def arrival(row, expected, where, **changes):
    keys = "state rev status tool mat hand preview cost change".split()
    want = {k: SHORT.get(expected[k], expected[k]) for k in keys}
    want.update(changes)
    require(all(row[k] == v for k, v in want.items()) and row["id"] == expected["menu"], where)


def transition(rows, i, old, new, stale):
    # Material and cursor predict locally. Both result slots then revision then change arrive separately.
    at = "swap to " + new["mat"]
    amount = new["change"].split("/")[0]
    product = "Nether_Quartz" if new["mat"] == QZ else "Copper_Ingot"

    def display(n):
        return f"Returns_{n}_×_{product}"

    predicted = dict(mat=new["mat"], hand=old["mat"])
    arrival(rows[i], old, at, hand=new["mat"])
    arrival(rows[i+1], old, at, **predicted)
    j = i + 2
    if stale:
        require(rows[j]["event"] == "help" and rows[j+1]["display"] == display(old["change"][0]), at)
        arrival(rows[j+1], old, at, **predicted)
        j += 2
    first = int(old["state"]) + 1
    events = [f"slot.2.{first}", "slot.3451." + new["state"], "data.6." + new["rev"],
              "data.23." + amount, "help", "returned"]
    require([r["event"] for r in rows[j:j+6]] == events, "packet order " + at)
    first_preview = SHORT[new["preview"]].split("/")[0] + "/" + SHORT[old["preview"]].split("/")[1]
    arrival(rows[j], old, at, **predicted, state=str(first), preview=first_preview)
    arrival(rows[j+1], new, at, hand=old["mat"], rev=old["rev"], change=old["change"])
    arrival(rows[j+2], new, at, hand=old["mat"], change=old["change"])
    for r in rows[j+3:j+6]:
        arrival(r, new, at, hand=old["mat"])
    require(rows[j+5]["display"] == display(amount), "no convergence " + at)


def client(root, filename, cases, receipts):
    groups = {}
    last = 0
    raw = lines(root, filename)
    require(len(raw) == {"a.rows": 443, "b.rows": 86}[filename], "incomplete baseline " + filename)
    for seq, line in enumerate(raw, 1):
        n, clock, event, *fields = line.split()
        require(number(n) == seq and number(clock) >= last, "client order " + n)
        last = int(clock)
        r = unique(field.split("=", 1) for field in fields)
        require(list(r) == FIELDS + (["display"] if event == "returned" else []), "client fields " + n)
        require(r["bits"] == "0/0" and r["shift"] in ("true", "false")
                and r["family"] == FAMILY[r["mat"]], "client state " + n)
        require(re.fullmatch(r"content\.1|slot\.-?\d+\.\d+|data\.\d+\.\d+|help|returned|"
                             r"(?:before|after)\.\d+\.[01]\.(?:PICKUP|QUICK_MOVE)", event), event)
        if event == "content.1":
            require(r["id"] not in groups, "duplicate menu")
            groups[r["id"]] = []
        require(groups and next(reversed(groups)) == r["id"], "wrong menu " + n)
        rows = groups[r["id"]]
        if event.startswith("data."):
            _, index, value = event.split(".")
            fields = {0: r["status"], 5: r["cost"].split("/")[0], 6: r["rev"],
                      19: r["cost"].split("/")[1], 20: r["change"].split("/")[1],
                      23: r["change"].split("/")[0]}
            require(number(index) <= 28 and value == fields.get(int(index), value), "data mirror " + n)
        if event == "returned":
            product = {CU: "Copper_Ingot", QZ: "Nether_Quartz"}[r["mat"]]
            amount = r["change"].split("/")[int(r["shift"] == "true")]
            require(r["display"] == f"Returns_{amount}_×_{product}", "return amount " + n)
            require(rows[-1]["event"] == "help" and all(rows[-1][k] == r[k] for k in FIELDS), "unpaired return")
        rows.append(dict(r, event=event, tick=last))
    for case, rows in zip(cases, groups.values(), strict=True):
        clicks = [i for i, r in enumerate(rows) if r["event"].startswith("before.")]
        require(len(clicks) == sum(r["event"].startswith("after.") for r in rows), "extra click")
        quote = receipts[case + ".quote"]
        require(rows[0]["id"] == quote["menu"], "wrong case " + case)
        for i, action in zip(clicks, CLICKS[case], strict=True):
            before, after = rows[i:i+2]
            for label, r in (("before", before), ("after", after)):
                require(r["event"] == label + "." + action and r["tick"] == before["tick"]
                        and r["shift"] == str(action.endswith("QUICK_MOVE")).lower(), "click " + case)
            if action.startswith("2."):
                key = {"swap": ".swapped", "full": ".blocked"}.get(case, ".quote")
                for r in (before, after):
                    arrival(r, receipts[case + key], "result " + case, hand="-")
            if action == "1.1.PICKUP":
                require(before["hand"] == "copper_block.2" and after["hand"] == after["mat"] == CU, "split")
        arrival(rows[clicks[1]], receipts[case + ".tool"], "tool " + case)
        if case in ("swap", "quick"):
            swapped = receipts[case + ".swapped"]
            transition(rows, clicks[3], quote, swapped, case == "swap")
            if case == "quick":
                transition(rows, clicks[6], swapped, receipts["quick.back"], True)
                arrival(rows[-1], receipts["quick.back"], "quick final")
        if case == "remove":
            require(clicks[-1] == len(rows)-3 and rows[-1]["event"] == "help", "lift boundary")
            require(all(r["shift"] == "false" for r in rows[-3:]), "lift modifier")
            arrival(rows[-3], quote, "before lift")
            for r in rows[-2:]:
                arrival(r, quote, "after lift", mat="-", hand=CU)
        elif case != "quick":
            if case == "full":
                arrival(rows[-1], receipts["full.space"], "restored quote")
            key = ".space" if case == "full" else ".taken"
            pos = clicks[-1] if case in ("single", "swap", "full") else -1
            arrival(rows[pos], receipts[case + key], "settlement " + case,
                    **({"hand": "dirt.32"} if case == "full" else {}))
    return len(raw)


def crash_and_recovery(root, ticks):
    prefix = "dev.zythis.coppermine."
    stack = lines(root, "client.txt")
    require(len(stack) == 6 and stack[0].startswith("First client process, exit 1.")
            and stack[1] == ('Caused by: java.lang.NullPointerException: Cannot invoke "'
                + prefix + 'Metalwork$Payment.item()" because the return value of "'
                + prefix + 'Metalwork.payment(net.minecraft.world.item.ItemStack)" is null'), "lift failure")
    frames = [("quoteLines", 292), ("operationHelp", 314), ("syncChoice", 154), ("containerTick", 157)]
    for line, (method, n) in zip(stack[2:], frames, strict=True):
        require(line.strip() == f"at {prefix}client.ToolmakingClient$Bench.{method}(ToolmakingClient.java:{n})",
                "exception frame")
    items = ["minecraft:copper_block", "coppermine:clockwork_chestplate"]
    require(lines(root, "identity.rows") == [
        items[0] + " owner=absent thrower=absent",
        items[1] + " owner=absent thrower=absent original_id=matched",
    ], "ground identity")
    for row, name in zip(lines(root, "dropped.rows"), items, strict=True):
        match = re.fullmatch(re.escape(name) + r" Item.count=1 Age=(\d+)s PickupDelay=0s "
                             r"Pos=\[([0-9.]+)d, ([0-9.]+)d, ([0-9.]+)d\]", row)
        require(match is not None, "ground stock")
        age, x, y, z = map(float, match.groups())
        require(0 < age < ticks["remove.rejoined"] - ticks["remove.quote"]
                and 800 <= x < 816 and 99 <= y < 106 and 320 <= z < 336, "ground clock or position")


def stopped(root, ticks):
    saved = json.loads("\n".join(lines(root, "saved.json")), object_pairs_hook=unique)
    require(set(saved) == {"world", "chunk", "unique", "starter", "loose", "tickets", "stock"}
            and all(type(saved[k]) is int for k in saved if k != "stock"), "stopped fields")
    require(saved["world"] >= ticks["done"] and ticks["quick.escrow"] <= saved["chunk"] <= saved["world"]
            and saved["unique"] == 7 and saved["starter"] == 1 and saved["loose"] == saved["tickets"] == 0,
            "stopped custody")
    block, ingot = "minecraft:copper_block", "minecraft:copper_ingot"
    expected = {
        "single": [1, 344, {ingot: 8}],
        "merge": [4, 391, {block: 1, ingot: 57}],
        "full": [0, 320, {block: 2}],
        "one": [4, 391, {block: 1, ingot: 1}],
        "swap": [1, 320, {block: 1, "minecraft:quartz": 3}],
        "remove": [0, 320, {block: 1}],
        "quick": [0, 320, {block: 1, "minecraft:quartz_block": 1}],
    }
    require(json.dumps(saved["stock"], sort_keys=True) == json.dumps(expected, sort_keys=True), "barrels")


def verify(root):
    receipts, ticks = server(root)
    first = client(root, "a.rows", CASES[:6], receipts)
    second = client(root, "b.rows", CASES[6:], receipts)
    crash_and_recovery(root, ticks)
    stopped(root, ticks)
    print(f"Failure specimen matched. {len(receipts)} server checkpoints, {first}+{second} client rows.")
    print("One loose ingot, two stale return amounts, one lift crash, recovered pair and seven stowed pieces.")


if __name__ == "__main__":
    require(len(sys.argv) <= 2, "usage: python3 -B verify.py [receipts]")
    verify(Path(sys.argv[1]) if len(sys.argv) == 2 else Path(__file__).resolve().parent / "receipts")
