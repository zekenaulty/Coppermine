"""Check this observation's claim offline. A different schedule need not show it."""

import json
from pathlib import Path

HERE = Path(__file__).resolve().parent


def require(ok, msg):
    if not ok:
        raise ValueError(msg)


def check(trace):
    def rows(name):
        return [r for r in trace if r["event"] == name]

    def one(name):
        row, = rows(name)
        return row

    def detail(name):
        return one(name)["detail"]

    require(trace == sorted(trace, key=lambda r: r["us"]), "clock order")
    require(not rows("unreadable") and not rows("overlapping write"), "lost a sample")
    require(detail("stocked")["count"] == 68 and detail("stocked")["available"] == 4, "starting supply")
    require(detail("paid")["count"] == 67 and detail("finish")["paid"], "missing debit")
    require(detail("advance")["tick"] == detail("paid")["tick"], "action spans ticks")

    writes = [r for r in trace if r["event"].startswith("write ")]
    require(all(r["detail"] is True for r in writes), "unexpected slot clear")
    for r in trace:
        if r["event"] in ("disk", "before", "end of observation", "server stopped"):
            require(r["detail"]["writes"] == sum(w["us"] < r["us"] for w in writes), "write count")
    finish = one("finish")["us"]
    require([r["event"] for r in writes if r["us"] < finish] ==
            ["write X", "write T", "write X", "write T"], "incremental order")
    require([r["event"] for r in trace if r["event"].startswith("selected ")] ==
            ["selected X", "selected T", "selected X", "selected T"], "selection order")
    x0, t0, x1, t1 = writes[:4]
    baseline, mixed, settled = rows("disk")[1:]
    air = "minecraft:air"
    empty = dict(count=68, floor=air, gap=air)
    paved = dict(count=67, floor="minecraft:stone_bricks", gap=air)
    require(baseline["detail"]["pair"] == detail("before")["pair"] == empty, "baseline")
    require(mixed["detail"]["pair"] == dict(paved, count=68), "mixed record")
    require(settled["detail"]["pair"] == detail("end of observation")["pair"] ==
            detail("server stopped")["pair"] == paved, "settlement or final flush")
    require(x0["us"] < one("stocked")["us"] < t0["us"] < baseline["us"] < one("before")["us"]
            < one("advance")["us"] < one("paid")["us"] < x1["us"] < mixed["us"]
            < t1["us"] < settled["us"] < one("end of observation")["us"] < finish, "sample order")

    for column, write in (("X", x1), ("T", t1)):
        start, selected = rows("selected " + column)
        gates = [r["detail"] for r in rows("consider " + column)
                 if one("paid")["us"] < r["us"] < selected["us"]]
        require([g["gate"]["due"] for g in gates] == [False, True], "missing cooldown transition")
        for g in gates:
            gate = g["gate"]
            require(all(gate[key] for key in ("accessible", "ready", "full", "dirty")), "holder state")
            require(gate["deadline"] == start["detail"]["nextMs"]
                    and gate["due"] == (g["ms"] >= gate["deadline"]), "deadline")
        require(selected["us"] < write["us"], "write before selection")
    require(rows("selected X")[1]["detail"]["ms"] < rows("selected T")[0]["detail"]["nextMs"]
            and mixed["us"] < rows("selected T")[1]["us"], "table already eligible or selected")
    flushes = [r["us"] for r in rows("saveAllChunks") if r["detail"]["flush"]]
    require(flushes and finish < min(flushes) <= max(flushes) < one("server stopped")["us"], "flush order")
    print("68 + air -> 68 + paved -> 67 + paved -> 67 + paved after shutdown")
    print("Write return separation (us)", t1["us"] - x1["us"])


if __name__ == "__main__":
    check(json.loads((HERE / "trace.json").read_bytes()))
