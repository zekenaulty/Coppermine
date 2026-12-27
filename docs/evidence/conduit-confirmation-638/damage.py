"""Change every sample bit and check that missing or altered receipts fail in memory."""

from pathlib import Path
import re
import sys

from verify import BATCHES, verify


def altered(text):
    for line in text.splitlines():
        if not line.startswith(("TIMING ", "DELAY ", "COLD ", "PAIRED ")):
            continue
        yield text.replace(line, "", 1)
        yield text + "\n" + line
        if line.startswith("TIMING "):
            for trace in re.finditer(r"(?:inside|after)=([Y-]{40})", line):
                for p in range(*trace.span(1)):
                    change = "-" if line[p] == "Y" else "Y"
                    yield text.replace(line, line[:p] + change + line[p + 1:], 1)
            yield text.replace(line, line[:-1] + "8", 1)
        else:
            yield text.replace(line, line + "!", 1)
    for key in BATCHES:
        yield text.replace(f"Running test batch '{key}'", "missing", 1)
    yield text + "\n1 required tests failed"
    yield text.replace("All 100 required tests passed", "All 99 required tests passed")


if __name__ == "__main__":
    original = Path(sys.argv[1]).read_text()
    verify(original, True)
    count = 0
    for bad in altered(original):
        try:
            verify(bad, True)
        except ValueError:
            count += 1
        else:
            sys.exit("Accepted altered evidence")
    if count != 410:
        sys.exit(f"Unexpected number of controls {count}")
    print(f"Rejected {count} altered logs")
