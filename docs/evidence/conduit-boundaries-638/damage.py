"""Mutation controls for the detached measurement and GameTest log verifier."""

from pathlib import Path
import sys

from verify import BATCHES, check


def damaged(text):
    for line in text.splitlines():
        if not line.startswith("BOUNDARY "):
            continue
        yield text.replace(line, "", 1)
        yield text + "\n" + line
        label, cells = line[:-1].split("[")
        values = cells.split(", ")
        for i, cell in enumerate(values):
            altered = values.copy()
            altered[i] = str((int(cell) + 1) % 3)
            yield text.replace(line, label + "[" + ", ".join(altered) + "]", 1)
    for batch in BATCHES:
        marker = f"Running test batch '{batch}'"
        yield text.replace(marker, "missing", 1)
        yield text.replace(marker, marker + " (99 tests)\n" + marker, 1)
    yield text.replace("All 27 required tests passed", "All 26 required tests passed")
    yield text.replace("All 27 required tests passed", "")
    yield text + "\nAll 27 required tests passed"
    yield text + "\n1 required tests failed"


if __name__ == "__main__":
    completed = Path(sys.argv[1]).read_text()
    check(completed, True)
    count = 0
    for invalid in damaged(completed):
        try:
            check(invalid, True)
        except ValueError:
            count += 1
        else:
            sys.exit("Accepted damaged evidence")
    if count != 82:
        sys.exit("Did not run every mutation")
    print(f"Rejected {count} damaged copies in memory")
