"""Compare two editions against the accepted, previously published #504 evidence.

Run with two directories containing the downloaded 0032 and 0033 ZIPs. Uses no source images.
"""
import csv
from hashlib import sha256
import json
from pathlib import Path
import sys
from zipfile import ZipFile


def require(condition, message):
    if not condition:
        raise ValueError(message)


def inventory(archive):
    names = archive.namelist()
    require(len(names) == len(set(names)), "Duplicate ZIP entry")
    return {key: sha256(archive.read(key)).hexdigest() for key in names}


def file_digest(path):
    h = sha256()
    with path.open("rb") as stream:
        for data in iter(lambda: stream.read(1 << 20), b""):
            h.update(data)
    return h.hexdigest()


def compare(before, after):
    evidence = Path(__file__).resolve().parents[1]
    with (evidence / "504-workshop/candidates.csv").open(encoding="utf-8", newline="") as f:
        rows = list(csv.DictReader(f))
    plants = json.loads((evidence / "504-botanical/measurements.json").read_bytes())
    baseline = json.loads((Path(__file__).parent / "coverage.json").read_bytes())["editions"]
    report = {}
    fitting = "assets/coppermine/textures/item/shotgun_double_barrel.png"
    for n in ("16", "32", "64"):
        old = before / f"Copper-and-Canvas-{n}x-0032.zip"
        new = after / f"Copper-and-Canvas-{n}x-0033.zip"
        require(file_digest(old) == baseline[n]["sha256"], "Unexpected 0032 input")
        expected = {row["entry"]: row["sha256"] for row in rows if row["size"] == n}
        require(len(expected) == 95, "Incomplete workshop evidence")
        expected.update(plants[n]["png_sha256"])
        require(len(expected) == 97, "Incomplete botanical evidence")
        with ZipFile(old) as stock, ZipFile(new) as release:
            a, b = inventory(stock), inventory(release)
            require(b.keys() - a.keys() == {fitting} and not a.keys() - b.keys(), "Unexpected entry changes")
            changed = {key for key, h in b.items() if a.get(key) != h}
            require(changed == expected.keys() | {"pack.mcmeta"}, "Unexpected changes or missing repairs")
            require(b.items() >= expected.items(), "Different from the approved PNGs")
            header = stock.read("pack.mcmeta").replace(b"test 0032", b"test 0033")
            require(release.read("pack.mcmeta") == header, "Unexpected pack metadata")
            report[n] = dict(sha256=file_digest(new), entries=len(b), approved=len(expected),
                             replaced=len(expected) - 1, added=[fitting], removed=[], unexpected=[],
                             unchanged=len(a) - len(expected), pngs=sum(k.endswith(".png") for k in b))
    return report


if __name__ == "__main__":
    print(json.dumps(compare(Path(sys.argv[1]), Path(sys.argv[2])), indent=2))
