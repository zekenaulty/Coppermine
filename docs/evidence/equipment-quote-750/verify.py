"""Offline #750 cross-check of sanitized server observations and client callback snapshots."""
from pathlib import Path
import re

BASE, ONE, FOUR, GEM = "gear.0.320.0.0", "gear.1.344.1.0", "gear.4.391.4.0", "gear.1.320.0.1"
CU, QZ = "copper_block.1", "quartz_block.1"
# Material -> payment family, both server previews, both change counts, display name
QUOTES = {
    "-": ("-", "-/-", "0/0", ""),
    CU: ("copper_ingot.9", ONE + "/" + FOUR, "8/1", "Copper_Ingot"),
    QZ: ("quartz.4", GEM + "/gear.2.320.0.2", "3/1", "Nether_Quartz"),
}
# Positive slots are left clicks. Negative slots are Shift-left. Apply is a widget, not a slot.
GESTURES = {
    "remove": [-3, -4, 1, 4],
    "swap": [-3, -4, 5, 1, 5, 2, 3],
    "quick": [-3, -4, 5, 1, 5, 5, 1, 5],
    "single": [-3, -4, 2, 3],
    "wornremove": [-4, 1, 4],
    "wornswap": [-4, 5, 1, 5],
    "worn": [-4],
}


def check(ok, context):
    if not ok:
        raise ValueError(context)


def fields(parts):
    values = dict(pair.split("=", 1) for pair in parts)
    check(len(values) == len(parts), "duplicate field")
    return values


def short(item):
    return re.sub(r"(gear\.\d+\.\d+)\.\d+\.\d+", r"\1", item)


def checkpoints():
    """Label, physical inventory, open menu fields (tool, material, cursor) or None."""
    yield "start", {}, None
    for case in GESTURES:
        worn = case.startswith("worn")
        swap = case in ("swap", "quick", "wornswap")
        gear = {38: BASE} if worn else {}
        extra = {11: QZ} if swap else {}
        stock = gear | extra | {10: CU}
        tool = "-" if worn else BASE
        yield case, stock if worn else stock | {9: BASE}, None
        yield case + (".target" if worn else ".tool"), stock, (tool, "-", "-")
        yield case + ".quote", gear | extra, (tool, CU, "-")
        if swap:
            yield case + ".swapped", gear, (tool, QZ, CU)
        if case.endswith("remove"):
            yield case + (".lift" if worn else ".inhand"), gear, (tool, "-", CU)
            closed = stock if worn else stock | {0: BASE}
        elif case == "quick":
            yield "quick.back", extra, (tool, CU, "-")
            closed = extra | {0: BASE, 1: CU}
        elif worn:
            closed = {0: "quartz.3", 11: CU, 38: GEM} if swap else {0: "copper_ingot.1", 38: FOUR}
            yield case + ".applied", closed, ("-", "-", "-")
        else:
            bag = {0: "quartz.3", 11: CU} if swap else {0: "copper_ingot.8"}
            result = GEM if swap else ONE
            yield case + ".taken", bag, ("-", "-", result)
            closed = bag | {9: result}
        yield case + ".closed", closed, None
        yield case + ".escrow", {}, None
    yield "check", {}, None
    yield "done", {}, None


def server(rows):
    menus = {name: {} for name in GESTURES}
    last = -1
    for line, (label, stock, inputs) in zip(rows, checkpoints(), strict=True):
        tag, marker, op, clock, *parts = line.split()
        name = tag.split(".")[0]
        action = "setup" if tag == "start" else "stow" if tag.endswith(".escrow") else tag if tag in menus else "see"
        check((tag, marker, op) == (label, "N740", action) and int(clock) >= last, label)
        last = int(clock)
        actual = fields(parts)
        want = dict(case=name if name in menus and action != "stow" else "-", menu="closed", other="-",
                    free=str(36 - sum(slot < 36 for slot in stock)), dirt="0", loose="",
                    stock=",".join(f"{i}.{stock[i]}" for i in sorted(stock)))
        if inputs:
            tool, mat, hand = inputs
            index = menus[name]
            rev = str(2 + len(index))
            check(int(actual["state"]) > 0 and int(actual["menu"]) > 0, label)
            want.update(menu=actual["menu"], state=actual["state"], rev=rev, tool=tool, mat=mat, hand=hand,
                        status="0" if mat == "-" else "2", cost="0/0" if mat == "-" else "1/1",
                        preview=QUOTES[mat][1], change=QUOTES[mat][2])
            index[rev] = want
        check(actual == want, "server disposition " + label)
    return menus


def client(rows):
    menus = {}
    last = -1
    schema = "id state rev status seq ready equipped tool mat hand family active raw preview cost change bits shift"
    for line_no, line in enumerate(rows, 1):
        n, tick, event, *parts = line.split()
        check(int(n) == line_no and int(tick) >= last, "client order " + n)
        last = int(tick)
        r = fields(parts)
        check(list(r) == (schema + (" display" if event == "returned" else "")).split(), "schema " + n)
        check(re.fullmatch(r"content\.\d+|slot\.-?\d+\.\d+|data\.\d+\.\d+|help|returned|"
                           r"(before|after)\.\d+\.0\.(PICKUP|QUICK_MOVE)", event), event)
        if event.startswith("content."):
            check(r["id"] not in menus, "reused menu")
            menus[r["id"]] = []
        check(menus and next(reversed(menus)) == r["id"], "unbound event " + n)
        menus[r["id"]].append(dict(r, event=event, tick=tick, n=n))
    return menus


def case_trace(case, rows, states):
    seq = 0
    pending = True
    controls, shown = [], set()
    predictions = 0
    predicted = None
    equipped = False
    for i, r in enumerate(rows):
        event, where = r["event"], case + " row " + r["n"]
        family, preview, change, product = QUOTES[r["mat"]]
        check(r["family"] == family and r["bits"] == "0/0" and r["shift"] in ("true", "false"), where)
        if event.startswith("data."):
            _, index, value = event.split(".")
            if index == "3":
                check(value == "0" or value == "4" and case.startswith("worn"), where)
                equipped = value == "4"
            mirrors = {"6": r["rev"], "23": r["change"].split("/")[0], "29": r["seq"]}
            check(value == mirrors.get(index, value), where)
        check(r["equipped"] == str(equipped).lower(), where)
        # Slot changes or a material prediction suppress both previews until the commit data field.
        if event.startswith("data.29."):
            seq += 1
            check(event == "data.29." + str(seq), where)
            if predicted:
                check((r["hand"], r["mat"]) == predicted, where)
                predicted = None
            pending = False
            if seq > 1:
                anchor = states[str(seq)]
                # The reverse exchange commits before the final click parks the quartz block.
                hand = QZ if case == "quick" and seq == 5 else anchor["hand"]
                check(anchor["menu"] == r["id"] and short(hand) == r["hand"]
                      and all(short(anchor[key]) == r[key] for key in
                              ("state", "rev", "status", "tool", "mat", "preview", "cost", "change")), where)
        elif event.startswith(("slot.", "data.", "after.1.")):
            pending = True
        check(r["seq"] == str(seq) and r["active"] == r["ready"] == str(not pending).lower(), where)
        if pending:
            if predicted:
                check((r["hand"], r["mat"]) == predicted, where)
            check(r["preview"] == "-/-" and event not in ("help", "returned"), "exposed stale quote " + where)
        else:
            check(r["rev"] == r["seq"] and r["preview"] == short(preview)
                  and r["raw"] == short(preview).split("/")[0] and r["change"] == change
                  and r["equipped"] == str(case.startswith("worn") and seq >= 2).lower()
                  and r["cost"] == ("0/0" if family == "-" else "1/1")
                  and r["status"] == ("0" if family == "-" else "2"), where)
        if event == "help":
            check(rows[i+1]["event"] == "returned", where)
        if event == "returned":
            prev = rows[i-1]
            amount = change.split("/")[int(r["shift"] == "true")]
            check(prev["event"] == "help" and all(prev[k] == r[k] for k in prev if k not in ("n", "event"))
                  and product and r["display"] == f"Returns_{amount}_×_{product}", where)
            shown.add(seq)
        if event.startswith("before."):
            _, slot, _, kind = event.split(".")
            after = rows[i+1]
            shift = kind == "QUICK_MOVE"
            controls.append(-int(slot) if shift else int(slot))
            check(not pending and after["event"] == event.replace("before.", "after.")
                  and after["tick"] == r["tick"] and after["shift"] == r["shift"] == str(shift).lower(), where)
            if slot == "1":
                check(r["mat"] != "-" and r["hand"] != r["mat"]
                      and (after["hand"], after["mat"]) == (r["mat"], r["hand"])
                      and all(after[k] == r[k] for k in ("rev", "raw", "change", "state")), where)
                check(not predicted and seq in shown, where)
                predicted = after["hand"], after["mat"]
                predictions += 1
            if slot == "2":
                check(product and r["hand"] == "-" and seq in shown, where)
        if event.startswith("after."):
            check(i and rows[i-1]["event"] == event.replace("after.", "before."), where)
    check(controls == GESTURES[case] and not pending and seq == len(states) + 1
          and rows[-1]["hand"] == "-" and not predicted, case)
    check(shown == {int(k) for k, s in states.items() if s["mat"] != "-"}, "missing return " + case)
    if case in ("worn", "wornswap"):
        # The widget isn't a slot click. Check the modifier at the transition and the actual server settlement.
        first = next(i for i, r in enumerate(rows) if r["event"].startswith("slot.1.") and r["mat"] == "-")
        previous = rows[first-1]
        check(previous["event"] == "returned" and previous["hand"] == "-"
              and previous["shift"] == rows[first]["shift"] == str(case == "worn").lower(), case + " Apply")
    return predictions


def verify(server_lines, client_lines):
    cases, traces = server(server_lines), client(client_lines)
    transitions = sum(case_trace(name, rows, cases[name])
                      for name, rows in zip(cases, traces.values(), strict=True))
    print(f"{len(cases)} menus, {transitions} material predictions hidden until convergence. Server outcomes match.")


if __name__ == "__main__":
    root = Path(__file__).resolve().parent
    verify(*((root / name).read_text(encoding="utf-8").splitlines() for name in ("server.rows", "trace.rows")))
