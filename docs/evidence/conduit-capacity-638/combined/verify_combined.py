"""Validate one combined_cost run and summarize server-thread samples by workload and phase."""
import csv
import math
import re
import sys
from pathlib import Path

ORDER = ((0, 1, 2), (1, 2, 0), (2, 0, 1), (0, 2, 1), (2, 1, 0), (1, 0, 2))
WARM, SAMPLES = 12, 50
PER_LOAD = (WARM + SAMPLES) * 15
PATTERN = re.compile(
    r"COMBINED shape=(mixed|fragmented) stage=(warm|measured) variant=([012]) round=(\d+) phase=([0-4])"
    r" tick=(\d+) calls=(\d+) moved=(\d+) wallNs=(\d+) cpuNs=(\d+) bytes=(\d+)"
)


def parse(lines):
    records = []
    for line in lines:
        if not line.startswith("COMBINED "):
            continue
        match = PATTERN.fullmatch(line.rstrip())
        if not match:
            raise ValueError("Malformed sample")
        shape, stage, *data = match.groups()
        variant, turn, phase, tick, calls, moved, wall, cpu, size = map(int, data)
        n = len(records)
        expected = n % PER_LOAD // 15
        if (shape != ("mixed" if n < PER_LOAD else "fragmented")
                or stage != ("warm" if expected < WARM else "measured")
                or variant != ORDER[expected % 6][n // 5 % 3] or turn != expected or phase != n % 5
                or n and tick != records[-1][4] + 1):
            raise ValueError(f"Unexpected order or tick gap at {n}")
        amount = 129 if shape == "mixed" else 256
        if (calls, moved) != ((4, amount) if phase == 0 else (0, 0)):
            raise ValueError(f"Lost delivery or extra work at tick {tick}")
        if not wall or not cpu or not size:
            raise ValueError(f"Unavailable counters at tick {tick}")
        records.append((shape, stage, variant, phase, tick, moved, wall, cpu, size))
    if len(records) != 2 * PER_LOAD:
        raise ValueError(f"Expected {2 * PER_LOAD} rows, got {len(records)}")
    return records


def summarize(records, output):
    writer = csv.writer(output, lineterminator="\n")
    writer.writerow(("shape", "variant", "ticks", "n", "items", "p50_ns", "p95_ns", "max_ns",
                     "p95_cpu_ns", "p95_bytes", "over_50ms"))
    for shape in ("mixed", "fragmented"):
        for variant, name in enumerate(("parent", "live", "native")):
            pool = [r for r in records if r[:3] == (shape, "measured", variant)]
            for group in ("due", "idle", "all"):
                rows = [r for r in pool if group == "all" or (group == "due") == (r[3] == 0)]
                def percentile(index, fraction):
                    return sorted(r[index] for r in rows)[math.ceil(fraction * len(rows)) - 1]
                writer.writerow((shape, name, group, len(rows), sum(r[5] for r in rows),
                                 percentile(6, .5), percentile(6, .95), max(r[6] for r in rows),
                                 percentile(7, .95), percentile(8, .95), sum(r[6] > 50_000_000 for r in rows)))


if __name__ == "__main__":
    with Path(sys.argv[1]).open(encoding="utf-8") as stream:
        summarize(parse(stream), sys.stdout)
