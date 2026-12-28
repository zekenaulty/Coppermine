"""Read Linux file timestamps from this disposable export after all trials finish."""
from pathlib import Path
import csv
import subprocess
import sys
from verify_arena import ORDER, check


def stamp(path):
    # GNU stat returns zero if birth time is unavailable. Whole seconds only.
    result = int(subprocess.check_output(["stat", "-c", "%W", path]))
    check(result > 0, "birth time unavailable")
    return result


def cost(writer, run):
    folder = Path("runs") / ("qa-server-arena" + run)
    proof = Path("receipts") / run
    birth = stamp(folder / ".mcbotty-disposable")
    setup = stamp(folder / "arena740" / "events.rows")
    begin = stamp(proof / "inputs.rows")
    end = int((proof / "inputs.rows").stat().st_mtime)
    disk = stamp(proof / "saved.json")
    check(birth < setup <= begin < end <= disk, "clock order")
    blocks = subprocess.check_output(["du", "-sk", folder]).split()[0]
    writer.writerow([run, setup-birth, begin-setup, end-begin, disk-end, disk-birth, int(blocks)])


if __name__ == "__main__":
    out = csv.writer(sys.stdout, lineterminator="\n")
    out.writerow("run,provision_s,qualify_s,drive_s,stop_s,total_s,server_KiB".split(","))
    for case in ORDER:
        cost(out, case)
