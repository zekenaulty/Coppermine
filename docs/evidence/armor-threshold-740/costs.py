"""On the original Linux QA export after all six servers exit. Use only disposable fixture paths."""
import csv
from pathlib import Path
import subprocess
import sys

from verify import require, verify


def stamp(path):
    birth = int(subprocess.check_output(["stat", "-c", "%W", path]))
    require(birth > 0, "birth time unavailable")
    return birth


def measure(index):
    key = f"t{index}"
    folder = Path("runs") / ("qa-server-edge" + key)
    proof = Path("receipts") / key
    verify(index, proof)
    birth = stamp(folder / ".mcbotty-disposable")
    setup = stamp(folder / "edge740" / "actor")
    hit = stamp(folder / "edge740" / "events.rows")
    disk = stamp(proof / "saved.json")
    require(birth < setup < hit <= disk, "timestamp order")
    blocks = int(subprocess.check_output(["du", "-sk", folder]).split()[0])
    return [key, setup - birth, hit - setup, disk - hit, disk - birth, blocks]


if __name__ == "__main__":
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow("run,provision_s,settle_and_hit_s,stop_and_inspect_s,total_s,server_KiB".split(","))
    for n in range(6):
        writer.writerow(measure(n))
