"""Reconcile the archived server reads and local tool states. No Minecraft process required."""
from pathlib import Path
import json

HERE = Path(__file__).resolve().parent
KEYS = ("ai", "af", "bi", "bf", "ci", "cf")
STAGES = ("empty", "tiers-0", "tiers-1", "tiers-2", "tiers-3", "nearest",
          "nearest-0", "nearest-1", "nearest-2", "cold", "reload", "enabled",
          "resume-0", "resume-1", "resume-2", "resume-3", "stopped")


def verify():
    snapshots = [json.loads(line) for line in (HERE / "snapshots.jsonl").read_text().splitlines()]
    assert [(r["stage"], r["line"]) for r in snapshots] == [(s, k) for s in STAGES for k in KEYS]
    ticks = {}
    for r in snapshots:
        name = r["stage"]
        assert ticks.setdefault(name, r["tick"]) == r["tick"]
        assert (r["tick"] is None) == (name in ("cold", "stopped"))
    for prefix, count in (("tiers", 3), ("nearest", 2), ("resume", 3)):
        for i in range(count):
            assert ticks[f"{prefix}-{i + 1}"] - ticks[f"{prefix}-{i}"] == 5

    for key in KEYS:
        rows = {r["stage"]: r for r in snapshots if r["line"] == key}
        item = key.endswith("i")
        batch, capacity, spare = (64, 1728, 8) if item else (500, 8000, 100)
        group = key[0]
        x, z = 40 + 8 * "abc".index(group), 40 if item else 46
        priority = [0, int(group == "b")]
        receivers = {"a": [0, 0], "b": [0, capacity - 2 * batch],
                     "c": [capacity, capacity - batch - spare]}[group]
        source, cursor, loaded, size = 0, 0, 0, 64
        # Each tuple is (near credit, far credit, cursor delta) for a five-tick window.
        moves = {
            "a": {"tiers-1": (batch, 0, 1), "nearest-1": (batch, 0, 0),
                  "nearest-2": (batch, 0, 0), "resume-1": (0, batch, 1),
                  "resume-2": (batch, 0, 1), "resume-3": (0, batch, 1)},
            "b": {"tiers-1": (0, batch, 1), "tiers-2": (0, batch, 1), "tiers-3": (batch, 0, 1)},
            "c": {"tiers-1": (0, batch, 2), "tiers-2": (0, spare, 2)},
        }[group]
        for name, row in rows.items():
            if name == "tiers-0" or (group == "a" and name in ("nearest-0", "resume-0")):
                assert source == 0
                source = batch * ({"tiers-0": 1, "nearest-0": 2, "resume-0": 3}[name] if group == "a" else 3)
                if item:
                    loaded = source
                    size = 64 if name == "tiers-0" else 32
                    assert row["slots"][0] == [[i, size] for i in range(source // size)]
            near, far, advance = moves.get(name, (0, 0, 0))
            source -= near + far
            receivers[0] += near
            receivers[1] += far
            cursor += advance
            assert row["positions"] == [f"{x-1} -59 {z}", f"{x+1} -59 {z-1}", f"{x+4} -59 {z-1}"]
            assert row["stocks"] == [source, *receivers], (key, name, row["stocks"])
            assert all(0 <= n <= capacity for n in row["stocks"])
            assert row["priority"] == priority and row["cursor"] == cursor
            if item:
                # Offer slots drain in ascending order. Receiver slots pack from zero.
                removed = loaded - source
                assert row["slots"][0] == [[i, min(size, (i + 1) * size - removed)]
                                           for i in range(removed // size, loaded // size)]
                for slots, total in zip(row["slots"][1:], receivers, strict=True):
                    assert slots == [[i // 64, min(64, total - i)] for i in range(0, total, 64)]
                for slots, total in zip(row["slots"], row["stocks"], strict=True):
                    assert all(0 <= i < 27 and 0 < n <= 64 for i, n in slots)
                    assert len({i for i, n in slots}) == len(slots) and sum(n for i, n in slots) == total
            else:
                assert row["slots"] == []
            rotating = group != "a" or name not in ("nearest", "nearest-0", "nearest-1", "nearest-2", "cold", "reload")
            assert row["roundRobin"] is rotating
            extract = {"Extract": 1, "Insert": 0}
            if item:
                extract["Speed"] = 7
            if cursor:
                extract["Cursor"] = cursor
            if not rotating:
                extract["RoundRobin"] = 0
            insert = {"Extract": 0, "Insert": 1}
            assert row["ports"] == [extract, insert, dict(insert, Priority=1) if group == "b" else insert]
        for before, after in (("nearest-2", "cold"), ("cold", "reload"), ("resume-3", "stopped")):
            for field in ("positions", "slots", "stocks", "ports"):
                assert rows[before][field] == rows[after][field]
        print(key, rows["stopped"]["stocks"], "cursor", cursor)
        if group == "a":
            for label in ("initial", "nearest", "restored", "enabled"):
                prefix = key + "-" + label
                meta = json.loads((HERE / (prefix + ".json")).read_text())
                assert meta["image"] == prefix + ".png" and (HERE / meta["image"]).is_file()
                controls = json.loads((HERE / (prefix + "-widgets.json")).read_text())
                active = [w[0] for w in controls if w[-1]]
                mode = "round robin" if label in ("initial", "enabled") else "nearest first"
                assert "Routing: " + mode in active and "Extract: on" in active
                assert "Extraction rate: " + ("256 items/s" if item else "100 mB/t") in active
                assert "West · " + ("Barrel" if item else "Fluid Tank") + " · From block" in active
    print(len(snapshots), "saved line observations and 8 local control states verified")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run with assertions enabled")
    verify()
