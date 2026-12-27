"""Verify all eight independent record choices per transition and all required batches."""

from pathlib import Path
import re
import sys

# Per-domain count changes in bit order. Begin with exactly one injected stage.
CHANGES = {
    "preview": (0, 0, 0), "stale": (0, 0, 0), "refusal": (0, 0, 0),
    "install": (-1, 1, 0), "return": (1, -1, 0), "break": (0, -1, 1), "pickup": (1, 0, -1),
}
BATCHES = {
    "conduit_hardware:0": 6, "conduit_hardware_edit:0": 17,
    "conduit_hardware_claim:0": 1, "stage_boundaries_638:0": 3,
}


def check(text, log=False):
    seen = set()
    for line in text.splitlines():
        if log and not line.startswith("BOUNDARY "):
            continue
        row = re.fullmatch(r"BOUNDARY (\w+) totals=\[([012](?:, [012]){7})\]", line)
        if not row or row[1] not in CHANGES or row[1] in seen:
            raise ValueError("Missing, repeated or malformed transition")
        seen.add(row[1])
        changes = CHANGES[row[1]]
        expected = [1 + sum(delta for bit, delta in enumerate(changes) if mask & (1 << bit))
                    for mask in range(8)]
        if [int(n) for n in row[2].split(", ")] != expected:
            raise ValueError(f"Wrong totals for {row[1]}")
    if seen != CHANGES.keys():
        raise ValueError("Incomplete measurement")
    if log:
        runs = re.findall(r"Running test batch '([^']+)' \((\d+) tests?\)", text)
        if len(runs) != len(BATCHES) or {k: int(n) for k, n in runs} != BATCHES:
            raise ValueError("Unexpected batches")
        results = re.findall(r"All (\d+) required tests passed", text)
        if results != [str(sum(BATCHES.values()))] or "required tests failed" in text or "LogTestReporter" in text:
            raise ValueError("Incomplete or failed test run")


if __name__ == "__main__":
    if len(sys.argv) not in (2, 3) or len(sys.argv) == 3 and sys.argv[2] != "--log":
        sys.exit("Use verify.py observed.txt or verify.py test.log --log")
    check(Path(sys.argv[1]).read_text(), len(sys.argv) == 3)
    print("Checked 7 transitions and 56 totals" + (" across 27 required tests" if len(sys.argv) == 3 else ""))
