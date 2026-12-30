"""Check the #784 staged Survival mill captures, drop controls and inventory ledger offline."""
import csv
import hashlib
from pathlib import Path


ROOT = Path(__file__).resolve().parents[3] / "docs/evidence/mill-access-784"


def rows(name):
    with (ROOT / name).open(encoding="utf-8", newline="") as stream:
        yield from csv.DictReader(stream, delimiter="\t")


def check():
    controls = list(rows("controls.tsv"))
    captures = list(rows("frames.tsv"))
    for frame in captures:
        name = frame["frame"]
        if not any(r["input"] == "frame" and r["detail"] == name and r["tick"] == frame["before"]
                   for r in controls):
            raise ValueError(f"Missing capture action for {name}")
        image = ROOT / "frames" / (name + ".png")
        if hashlib.sha256(image.read_bytes()).hexdigest() != frame["sha256"]:
            raise ValueError(f"Changed image {name}")

    drops = 0
    wheel = False
    for row in controls:
        kind, detail = row["input"], row["detail"]
        if kind == "command":
            if detail.startswith("setblock 181 88 -24 create:water_wheel"):
                if drops != 8:
                    raise ValueError("Expected eight hand mill attempts before the wheel")
                wheel = True
            if detail.startswith(("tp ", "teleport ", "summon ", "data modify ", "item replace block ")):
                raise ValueError(detail)
        if kind == "look" and not detail.startswith("relative "):
            raise ValueError(detail)
        if "jump" in detail or (wheel and detail == "key.use down"):
            raise ValueError(detail)
        if kind == "key" and detail == "key.drop click":
            drops += 1

    samples = list(rows("mill.tsv"))
    if drops != 14 or not wheel or len(samples) != 22:
        raise ValueError("Incomplete run")
    for row in samples:
        if int(row["grinds"]) + int(row["input"]) + int(row["wheat_in_bag"]) != 12:
            raise ValueError(f"Wheat discrepancy at {row['sample']}")
    stamps = {r["stamp"] for r in samples if int(r["grinds"])}
    if len(stamps) != 1 or "-" in stamps:
        raise ValueError("Machine changed")
    phases = {r["sample"]: r for r in samples}
    for name, speed, grinds, collected in (
            ("one-turn", -32, 0, 0), ("c1", 0, 1, 1), ("c2", 0, 2, 2), ("retry", 0, 2, 2),
            ("take", 0, 6, 9), ("wc1", 8, 7, 10), ("wc2", 8, 8, 13), ("wc3", 8, 9, 16),
            ("final", 8, 12, 17)):
        row = phases[name]
        if (float(row["rpm"]), int(row["grinds"]), int(row["flour_in_bag"])) != (speed, grinds, collected):
            raise ValueError(f"Inconsistent reading at {name}")
    if (phases["final"]["flour"], phases["final"]["seeds"]) != ("3", "1"):
        raise ValueError("Final output inventory changed")
    print(f"{len(captures)} captures, {drops} drops, 12 grinds, 17 flour collected, 3 flour and 1 seed left")


if __name__ == "__main__":
    check()
