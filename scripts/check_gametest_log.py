"""Validate the unfiltered NeoForge server log captured by CI, before log upload."""
import re
import sys
from pathlib import Path

# Full run on PR #331. Review this floor when retiring tests or adding optional tests.
MIN_REQUIRED = 1254
MARKERS = (
    re.compile(r"(\d+) tests are now running at position "),
    re.compile(r"=+ (\d+) GAME TESTS COMPLETE IN "),
    re.compile(r"All (\d+) required tests passed(?: :\))?$"),
)


def check(lines):
    counts = []
    for line in lines:
        _, marker, message = line.partition("[minecraft/GameTestServer]: ")
        if not marker:
            continue
        if "required tests failed" in message or "Game test server crashed" in message:
            raise ValueError(message.strip())
        for index, pattern in enumerate(MARKERS):
            match = pattern.match(message.strip())
            if match:
                if index != len(counts):
                    raise ValueError(f"Repeated or out-of-order GameTest summary: {message.strip()}")
                counts.append(int(match[1]))
                break
    if len(counts) != len(MARKERS) or len(set(counts)) != 1 or counts[0] < MIN_REQUIRED:
        raise ValueError(f"Expected one full run of at least {MIN_REQUIRED} required tests. "
                         f"Observed counts (started, completed, passed): {counts}")
    return counts[0]


if __name__ == "__main__":
    try:
        with Path(sys.argv[1]).open(encoding="utf-8", errors="replace") as log:
            print(f"Verified {check(log)} required GameTests from start to finish.")
    except ValueError as error:
        sys.exit(str(error))
