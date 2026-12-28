"""Verify the combined #754/#758 observations with the original #749 stock checks."""
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT.parent))
from verify import ATTEMPTS, STOCK, fields, live, matches, require, saved, unique


def controls(lines, records):
    groups = []
    for expected, line in enumerate(lines, 1):
        seq, tick, event, *tokens = line.split()
        require(expected == int(seq), "trace order")
        if event == "content.1":
            groups.append([])
        groups[-1].append((event, tick, fields(tokens)))
    for (case, gestures), group in zip(ATTEMPTS.items(), groups, strict=True):
        quote = records[case + ".quote"]
        require(all(r["id"] == quote["menu"] for _, _, r in group), "wrong menu")
        clicks = [i for i, (e, _, _) in enumerate(group) if e.startswith("before.2.")]
        require(sum(e.startswith("after.2.") for e, _, _ in group) == len(gestures), "pairs")
        payments = [i for i, (e, _, _) in enumerate(group) if e.startswith("send.") and int(e[5:]) >= 64]
        require(len(payments) == int(STOCK[case][0] > 0), "send count " + case)
        for i, (tag, kind) in zip(clicks, gestures, strict=True):
            event, tick, row = group[i]
            anchor = records[case + "." + tag]
            require(event == "before.2.0." + kind and matches(row, anchor)
                    and row["shift"] == str(kind == "QUICK_MOVE").lower()
                    and row["equipped"] == "false", "click " + case)
            send = case in ("merge", "two", "single") or tag == "restored"
            end = i + 1 + int(send)
            require(group[end] == ("after.2.0." + kind, tick, row), "return " + case)
            if send:
                require(payments == [i+1] and group[i+1][1:] == (tick, row), "dispatch " + case)
            elif kind == "QUICK_MOVE":
                message = "Make_room_for_1_stack_of_change" if case == "full" else "Make_room_for_change"
                require(any(e == "status" and r["shift"] == "true" and matches(r, anchor)
                            and r["display"] == message
                            for e, _, r in group[:i]), "refusal feedback " + case)
        if case == "hotbar":
            require(any(e == "before.30.0.QUICK_MOVE" for e, _, _ in group[:clicks[0]]), "hotbar full")
            refusal = records["hotbar.refused"]
            require(int(refusal["state"]) > int(quote["state"]) and refusal["rev"] == quote["rev"],
                    "invalid resync")
            after = group[clicks[0]+2:]
            content = next(i for i, (e, _, _) in enumerate(after) if e == "content." + refusal["state"])
            require(after[content][2]["preview"] == "-/-", "preview exposed during full sync")
            marker = next(i for i, (e, _, _) in enumerate(after) if i > content and e.startswith("data.29."))
            require(all(r["preview"] == "-/-" for _, _, r in after[content:marker])
                    and matches(after[marker][2], refusal), "hotbar convergence")
        if not payments:
            continue
        position, = payments
        event, _, row = group[position]
        anchor = records["late.restored"] if case == "late" else quote
        action = 64 + int(anchor["rev"])
        if case != "single":
            action |= 1 << 29
        if case != "worn":
            action |= 1 << 30
        require(event == "send." + str(action) and matches(row, anchor)
                and row["shift"] == str(case != "single").lower(), "wrong revision or mode " + case)
        if case == "worn":
            require(any(e == "returned" and r["shift"] == r["equipped"] == "true"
                        and matches(r, quote) and r["display"] == "Returns_1_×_Copper_Ingot"
                        for e, _, r in group[:position]), "Apply preview")
        result = "applied" if case == "worn" else "cursor" if case == "single" else "taken"
        require(any(e.startswith("data.") and matches(r, records[case + "." + result])
                    for e, _, r in group[position+1:]), "settlement " + case)
        if case == "single":
            moves = [(e, r["hand"]) for e, _, r in group[position+2:] if e.startswith(("before.", "after."))]
            require(moves == [("before.6.0.PICKUP", "gear.1.344"), ("after.6.0.PICKUP", "dirt.32"),
                              ("before.7.0.PICKUP", "dirt.32"), ("after.7.0.PICKUP", "-")], "cursor stow")


def verify(root):
    def read(name):
        return (root / name).read_text(encoding="utf-8")
    before = json.loads(read("before.json"), object_pairs_hook=unique)
    after = json.loads(read("saved.json"), object_pairs_hook=unique)
    saved(before, after)
    records = live(read("server.rows").splitlines(), before, after)
    controls(read("trace.rows").splitlines(), records)
    print("Eight controls, three withheld Shift actions, one SWAP correction and five confirmed payments.")


if __name__ == "__main__":
    verify(ROOT)
