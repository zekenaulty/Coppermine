"""Verify a live storage observation against three clean-stop receipts. No world access."""
import csv
from pathlib import Path
import re
import sys

FIELDS = "phase,tick,chunkLastUpdate,finalWorldTime,inventory,installed,pending,stageTotal".split(",")
OBSERVATION = re.compile(
    r"(prior|committed|playerSaved) tick=(\d+) playerFile=(\d+) storedFitted=(\d+) chunkTime=(\d+)"
)


def require(ok, why):
    if not ok:
        raise ValueError(why)


def verify(folder):
    with (folder / "recovery.csv").open(newline="", encoding="utf-8") as source:
        header, install, recover, check = csv.reader(source)
    require(header == FIELDS, "unexpected summary")
    for row, phase, counts in (
        (install, "install", ["1", "1", "1", "2"]),
        (recover, "recover", ["2", "0", "0", "2"]),
        (check, "check", ["2", "0", "0", "2"]),
    ):
        require(row[0] == phase and row[4:] == counts, phase)
    require(install[3] == recover[3] == "", "unexpected stop field")
    start, first_save = map(int, install[1:3])
    returned, second_save = map(int, recover[1:3])
    refused, final_save, stopped = map(int, check[1:4])
    require(0 < start <= first_save < returned <= second_save < refused <= stopped, "simulation tick order")
    require(second_save <= final_save <= stopped, "rolled back final chunk")

    lines = (folder / "storage-observed.txt").read_text(encoding="utf-8").splitlines()
    times = set()
    for line, name, stock in zip(lines, ["prior", "committed", "playerSaved"], [1, 1, 2], strict=True):
        m = OBSERVATION.fullmatch(line)
        require(m and m[1] == name and int(m[2]) == returned, "wrong step or observation tick")
        require(int(m[3]) == stock and int(m[4]) == 1, "observed a different persistence order")
        times.add(int(m[5]))
    require(len(times) == 1 and first_save <= next(iter(times)) < returned, "stored chunk changed")
    print(f"Player file advanced at {returned} while storage reported chunk LastUpdate {times.pop()}.")
    print(f"After the clean stop, chunk LastUpdate was {second_save}. Repeat refused at {refused}. Final total 2.")


if __name__ == "__main__":
    require(len(sys.argv) <= 2, "usage: python3 verify.py [receipt-directory]")
    verify(Path(sys.argv[1]) if len(sys.argv) == 2 else Path(__file__).resolve().parent)
