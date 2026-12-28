"""Check the detached #638 fixture receipts. No world access or replay."""
from pathlib import Path

ROOT = Path(__file__).resolve().parent
DOMAINS = ("maker", "recipient", "arm", "loose")


def require(ok, reason):
    if not ok:
        raise ValueError(reason)


def collect(lines):
    trials, pending = {}, []
    for raw in lines:
        if raw.startswith("STOCK638 "):
            _, label, maker, recipient, fitted, loose, state = raw.split()
            require(state in {"absent", "present"}, raw)
            pending.append((label, (int(maker), int(recipient), (int(fitted), state), int(loose))))
        elif raw.startswith("BREAK638 "):
            _, mode, *receipt = raw.split()
            require(mode not in trials, raw)
            trials[mode] = pending, receipt
            pending = []
    require(not pending, "unterminated trial")
    return trials


def check(lines):
    trials = collect(lines)
    present, absent = "present", "absent"
    common = [
        ("crafted", (4, 0, (0, present), 0)),
        ("toss", (2, 0, (0, present), 2)),
        ("split", (2, 2, (0, present), 0)),
        ("one", (2, 1, (1, present), 0)),
        ("two", (2, 0, (2, present), 0)),
    ]
    expected = {
        "RECOVER": [
            ("singleBack", common[3][1]), ("bothBack", common[2][1]),
            ("toss", common[1][1]), ("regifted", common[0][1]),
        ],
        "ORDINARY": [("after", (2, 0, (0, absent), 2)), ("picked", (4, 0, (0, absent), 0))],
        "BREAK_VETO": [("after", common[4][1])],
        "SPAWN_VETO": [("after", (2, 0, (0, absent), 0))],
        "REDIRECT": [("after", (4, 0, (0, absent), 0))],
    }
    require(trials.keys() == expected.keys(), "wrong cases")
    for mode, tail in expected.items():
        rows, receipt = trials[mode]
        require(rows == common + tail, (mode, rows))
        mined = mode not in {"RECOVER", "BREAK_VETO"}
        total = 2 if mode == "SPAWN_VETO" else 4
        require(receipt == [f"mined={str(mined).lower()}", f"attempts={int(mined)}",
                            f"attemptedUnits={2 * int(mined)}", f"observedUnits={total}"], receipt)
    return {mode: [values for _, values in rows] for mode, (rows, _) in trials.items()}


def observations():
    return check((ROOT / "observed.txt").read_text().splitlines())


if __name__ == "__main__":
    import sys
    require(len(sys.argv) <= 2, "usage: python3 verify.py [game-test.log]")
    actual = observations()
    if len(sys.argv) == 2:
        lines = Path(sys.argv[1]).read_text().splitlines()
        totals = [line for line in lines if " required tests passed" in line]
        require(len(totals) == 1 and "All 5 required tests passed" in totals[0], "test count")
        require(check(lines) == actual, "receipt mismatch")
    print(f"{len(actual)} cases, {sum(map(len, actual.values()))} stock images")
