"""Check public pickup receipts, independent of a live game or UUIDs."""
import json
from pathlib import Path
import sys

RECEIPTS = {
    "A": [
        ("craft", 1, 63, "craft64 gift63"),
        ("merge", 0, 66, "seed2 attempt2 admitted stale2"),
        ("partial", 0, 68, "seed2 attempt2 admitted stale2"),
        ("veto", 0, 68, "seed2 attempt2 veto stale2"),
        ("redirect", 2, 68, "seed2 attempt2 veto stale2"),
        ("held", 2, 68, "merge3 gift63 pair2"),
    ],
    "B": [
        ("receive", 63, 5, "pre=1 post=1 original=63 remainder=0"),
        ("limited", 64, 4, "pre=1 post=0 original=-1 remainder=-1"),
        ("full", 64, 4, "pre=1 post=0 original=-1 remainder=-1"),
    ],
    "C": [
        ("free", 65, 3, "pre=1 post=1 original=1 remainder=0"),
        ("walk", 65, 3, "armed"),
        ("taken", 68, 0, "pre=1 post=1 original=3 remainder=0"),
    ],
    "D": [("again", 68, 0, "stable")],
}

DROPS = {
    "A": {"gift": 63, "merge-drop": 3, "partial-drop": 2},
    "B": {"merge-drop": 3, "partial-drop": 1},
    "C": {},
    "D": {},
}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def unique(pairs):
    data = dict(pairs)
    require(len(data) == len(pairs), "duplicate saved field")
    return data


def verify(folder):
    last_world = 0
    last_chunk = 0
    for phase, expected in RECEIPTS.items():
        rows = (folder / (phase + ".rows")).read_text().splitlines()
        last = last_world
        for row, (step, stock, loose, extra) in zip(rows, expected, strict=True):
            prefix, actual, clock, fields = row.split(" ", 3)
            require(prefix == "P638" and actual == step and clock.isdecimal(), "unexpected operation")
            require(last <= int(clock) and last_world < int(clock), "out-of-order receipt")
            require(fields == f"{stock} {loose} {extra}", "wrong balance or event at " + step)
            last = int(clock)
        data = json.loads((folder / (phase + ".saved")).read_text(), object_pairs_hook=unique)
        require(set(data) == {"phase", "last", "world", "chunk", "maker", "buddy", "paper", "forced", "teams", "drops"},
                "unexpected saved fields")
        require(data["phase"] == phase and data["last"] == last and type(data["last"]) is int, phase)
        require(all(type(data[key]) is int for key in ("world", "chunk", "maker", "buddy", "paper", "forced", "teams")),
                "wrong field type")
        require(last <= data["world"] and last_chunk <= data["chunk"] <= data["world"], "stopped clocks")
        require(phase != "A" or data["chunk"] >= int(rows[4].split()[2]), "chunk predates removal")
        require(data["paper"] == 1 and data["forced"] == 0 and data["teams"] == (1 if phase == "A" else 2),
                "sentinel, force ticket or team")
        require(data["drops"] == DROPS[phase] and all(type(n) is int for n in data["drops"].values()),
                "wrong live entity identities or counts")
        require(data["maker"] == 2 and data["buddy"] == (0 if phase == "A" else expected[-1][1]), "wrong player")
        require(data["maker"] + data["buddy"] + sum(data["drops"].values()) == 70, "wrong total")
        last_world, last_chunk = data["world"], data["chunk"]
    print("Four checkpoints, two personal teams, 13 operations. 70 of 72 accounted for after the injected veto.")


if __name__ == "__main__":
    require(len(sys.argv) <= 2, "usage: python3 verify.py [receipt-directory]")
    verify(Path(sys.argv[1]) if len(sys.argv) == 2 else Path(__file__).resolve().parent / "receipts")
