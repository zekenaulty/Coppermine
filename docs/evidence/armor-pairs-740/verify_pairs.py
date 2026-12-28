"""Compare #740 visual predicates and classify eligible captures. No game or save access."""
from pathlib import Path
import argparse
import csv
from itertools import product

BASE = ("helmet", "chestplate", "leggings", "boots")
HISTORY = ("unpaid", "iron", "steel", "prepaid", "direct", "both", "legacy")
CORES = {"copper": 0, "bronze": 2, "steel": 2, "iron": 2, "diamond": 4, "netherite": 6}
MARKS = ("I", "II", "III", "IV", "V")


def read(path):
    records = {}
    with path.open(encoding="utf-8") as data:
        for row in csv.reader(data, delimiter="\t", quoting=csv.QUOTE_NONE):
            if len(row) != 11 or row[0] in records or not row[-1].startswith("{components:"):
                raise ValueError("invalid fixture row")
            records[row[0]] = row[1:]
    return records


def require(ok, key):
    if not ok:
        raise ValueError(key)


def verify(before, after):
    expected = {"history-" + key for key in HISTORY} | {"promotion"}
    for rank, core, fit, wear, kind in product((2, 4, 6, 9, 12), CORES, ("plain", "fit"), ("worn", "ready"), BASE):
        if rank < CORES[core]:
            continue
        key = f"r{rank}-{core}-{fit}-{wear}-clockwork_{kind}"
        expected.add(key)
        row = before[key]
        mark = rank // 3
        parts = [f"base_{mark}"]
        if fit == "fit":
            parts.extend(("laminate_1", "lining_1", "damper_1")[:1+mark])
        if wear == "worn":
            parts.append("worn")
        require(row[:3] == ["coppermine:clockwork_"+kind, str(rank), "Mark "+MARKS[mark]], key)
        require(row[3].split(":")[1].removesuffix("_ingot") == core, key)
        require(row[5] == ",".join(parts) and row[6] == f"coppermine:textures/models/armor/clockwork_{mark}.png", key)
        require(int(row[7]) == (int(row[8])-1 if wear == "worn" else 17), key)
    require(len(expected) == 440 and expected == before.keys() == after.keys(), "fixture set")
    for key in expected:
        old, new = before[key], after[key]
        require("ArmorCredits" not in old[-1] and "ArmorCredits" in new[-1] and old[-1] != new[-1], key)
        if key == "promotion":
            require(old[:3] == new[:3] and old[5:8] == new[5:8] and old[4] != new[4]
                    and old[3] == "minecraft:copper_ingot" and new[3] == "minecraft:iron_ingot"
                    and int(new[8]) > int(old[8]), key)
        else:
            require(old[:-1] == new[:-1], key)
    print("439 matched appearance states and one earned promotion")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", nargs="?", type=Path, default=Path(__file__).parent)
    parser.add_argument("--sample", help="Print the two complete item records for one checked key.")
    args = parser.parse_args()
    before = read(args.directory / "baseline.tsv")
    after = read(args.directory / "candidate.tsv")
    verify(before, after)
    if args.sample:
        for name, side in (("baseline", before), ("candidate", after)):
            print(name, side[args.sample][-1], sep="\t")
