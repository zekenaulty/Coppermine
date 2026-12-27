"""Check the baseline receipts even when the test plot changes the first due tick."""

from collections import Counter
from pathlib import Path
import re
import sys

BATCHES = {
    "conduit_clip_638:0": 8, "conduit_hardware:0": 6, "conduit_hardware_claim:0": 1,
    "conduit_hardware_edit:0": 17, "conduit_schedule:0": 8, "conduit_schedule_sparse:0": 8,
    "conduit_stage:0": 11, "explorer_claim:0": 1, "explorer_clipboard:0": 10,
    "explorer_edits:0": 11, "explorer_supply:0": 7, "stage_delay_638:0": 8, "stage_poll_638:0": 4,
}


def fixed_rows():
    rows = ["COLD configured=true signalUnknown=true install=UNAVAILABLE"] * 5
    for interval, delays in ((5, [1, 5]), (10, [1, 10]), (20, [1, 19, 20])):
        for delay in delays:
            ok = delay == interval
            result, split = ("CHANGED", "0/3") if ok else ("UNAVAILABLE", "1/2")
            rows.append(f"DELAY direct=false interval={interval} elapsed={delay} result={result} "
                        f"replay=STALE split={split} changedStamp=false")
    rows.append("DELAY direct=true interval=20 elapsed=1 result=CHANGED replay=STALE split=0/3 changedStamp=false")
    for install, split in (("true", "0/3"), ("false", "2/1")):
        label = f"PAIRED install={install}"
        rows.append(label + " undo=false localFirst=false local=STALE clipboard=APPLIED revised=1 beforeRefresh=1/2")
        rows.append(label + " undo=false localFirst=true local=CHANGED clipboard=STALE revised=1 beforeRefresh=" + split)
        rows.append(label + " undo=true localFirst=true local=CHANGED clipboard=STALE revised=2 beforeRefresh=1/2")
    rows.extend(["PAIRED cancel clip=STALE local=CHANGED split=2/1", "PAIRED refusal local=NO_SPACE clip=APPLIED split=64/2"])
    return Counter(rows)


def verify(text, log=False):
    expected = {(-1, 20), (5, 5), (5, 10), (5, 20)}
    fixed = Counter()
    for line in text.splitlines():
        if line.startswith("TIMING "):
            row = re.fullmatch(r"TIMING channel=(-?\d+) interval=(\d+) inside=([Y-]{40}) after=([Y-]{40}) "
                               r"paired1_5_10_20=(\d+/\d+/\d+/\d+)", line)
            if not row:
                raise ValueError("Malformed timing row")
            key = channel, interval = int(row[1]), int(row[2])
            if key not in expected:
                raise ValueError("Unexpected or repeated timing row")
            expected.remove(key)
            inside, after = row[3], row[4]
            period = 1 if channel == -1 else interval
            if (after.count("Y") != 40 // period or after[period:] != after[:-period]
                    or inside != after[-1] + after[:-1]):
                raise ValueError("Missing observation, wrong phase or interval")
            counts = [sum(after[i] == after[i + lag] == "Y" for i in range(20)) for lag in (1, 5, 10, 20)]
            if counts != [int(n) for n in row[5].split("/")]:
                raise ValueError("Wrong paired availability")
        elif not log or line.startswith(("COLD ", "DELAY ", "PAIRED ")):
            fixed[line] += 1
    if expected or fixed != fixed_rows():
        raise ValueError("Incomplete observations or different settlement")
    if log:
        batches = re.findall(r"Running test batch '([^']+)' \((\d+) tests?\)", text)
        if len(batches) != len(BATCHES) or {k: int(n) for k, n in batches} != BATCHES:
            raise ValueError("Unexpected GameTest batches")
        verdicts = re.findall(r"All (\d+) required tests passed", text)
        if verdicts != [str(sum(BATCHES.values()))] or "required tests failed" in text or "LogTestReporter" in text:
            raise ValueError("Missing or failed GameTest result")


if __name__ == "__main__":
    if len(sys.argv) not in (2, 3) or len(sys.argv) == 3 and sys.argv[2] != "--log":
        sys.exit("Use verify.py observed.txt or verify.py test.log --log")
    verify(Path(sys.argv[1]).read_text(), len(sys.argv) == 3)
    print("Verified 25 receipts" + (" and all 100 required tests" if len(sys.argv) == 3 else ""))
