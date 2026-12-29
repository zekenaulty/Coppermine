"""Check the five dedicated processes and emit only the K3 observations."""
import csv
import re
import sys
from pathlib import Path

PHASES = ("seed", "early", "late", "locked", "approach")
DELAYED = PHASES[2:]


def require(value, detail):
    if not value:
        raise ValueError(detail)


def one(rows, prefix):
    matches = [row for row in rows if row.startswith(prefix)]
    require(len(matches) == 1, f"expected one {prefix!r}, got {len(matches)}")
    return matches[0][len(prefix):]


def physical(rows, phase, event):
    line = one(rows, f"K3 {phase} {event} ")
    return line.split(" du=")[1].split()[0], line.split(" body=")[1].split(" pref=")[0].split()[-1]


def read(directory):
    rows = []
    for phase in PHASES:
        log = (directory / f"{phase}.log").read_text(encoding="utf-8")
        for outcome in (f"K3 PASS {phase}", "All dimensions are saved", "BUILD SUCCESSFUL"):
            require(outcome in log, f"missing {phase} {outcome}")
        require("K3 FAILED" not in log, f"{phase} failed")
        rows.extend(re.findall(r"^.*?PaidDeparture825/\]: (K3 .+)$", log, flags=re.M))
        one(rows, f"K3 PASS {phase}")
        if phase == "seed":
            continue
        require((directory / phase / "cut.txt").read_bytes() == (directory / "seed/cut.txt").read_bytes(),
                f"different cut in {phase}")
        require(physical(rows, phase, "cold-pre") == physical(rows, "seed", "logout"), f"cold state {phase}")
        for event in ("cold-pre", "last-away-pre", "return-pre", "idle"):
            ticket = one(rows, f"K3 ticket {phase} {event} spawnRadius=2 ")
            fields = next(csv.reader([ticket]))
            require(fields[5] == "ENTITY_TICKING", f"{phase} site changed at {event}")
            if event in ("cold-pre", "last-away-pre"):
                require(all(fields[i].startswith("Ticket[start ") for i in (9, 12)),
                        f"{phase} unexpected ticket while absent at {event}")
        require(physical(rows, phase, "last-away-pre") == physical(rows, phase, "return-pre"),
                f"rejoin changed stock or DU in {phase}")
        require(physical(rows, phase, "idle") == physical(rows, phase, "settled"), f"drift in {phase}")
    return rows


def compare(rows):
    require(physical(rows, "seed", "logout") == ("24000", "0/64/64/0/4/4/4/0/0/0000"), "cut")
    require(one(rows, "K3 view seed departure ") == one(rows, "K3 view early return-pre "),
            "early Trip differs from departure")
    require(physical(rows, "early", "idle")[1] == "0/64/64/0/0/0/0/4/0/1111", "early disposition")
    charges = {}
    for phase in DELAYED:
        for event in ("return-pre", "settled", "idle"):
            require(one(rows, f"K3 view {phase} {event} ") == one(rows, f"K3 view late {event} "),
                    f"{phase} Trip differs at {event}")
        charge, ledger = physical(rows, phase, "return-pre")
        require(ledger == "0/72/64/8/0/0/0/0/4/0000", f"{phase} return")
        require(physical(rows, phase, "idle")[1] == "0/68/64/4/0/0/0/0/4/1111", f"{phase} idle")
        charges[phase] = charge
        turn = "Returning to workstation" if phase == "late" else "Port unavailable"
        require(any(line.startswith(f"K3 {phase} post ") and " RETURNING " in line and turn in line
                    for line in rows), f"missing {phase} turn")
    print("Trip snapshots match across delayed returns. DU by branch", charges, file=sys.stderr)


if __name__ == "__main__":
    trace = read(Path(sys.argv[1]))
    compare(trace)
    print(*trace, sep="\n")
