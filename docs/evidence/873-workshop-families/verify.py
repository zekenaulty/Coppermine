"""Offline receipts only. Run from any directory with python3 verify.py."""
import json
from pathlib import Path
import re
import struct
import uuid

root = Path(__file__).resolve().parent
families = ["PRESS_HOUSE","MIX_HOUSE","SAWMILL","WASH_HOUSE","BLAST_HOUSE"]
branches = ["forge","brass","timber","assay","smeltery"]
products = ["create:copper_sheet","minecraft:dirt","minecraft:stripped_oak_log","coppermine:washed_iron_grain","minecraft:glass"]
names = ["Arch","Birch","Cedar","Dune","Elm"]
outputs = [1,2,1,2,1]

def read(name):
    return json.loads((root / (name + ".json")).read_text())

ops = read("observations")
def check_goods(i, x, stage, multiplier):
    data = ops[f"ops-{stage}-{i}-{x}"]
    item = products[i]
    count = multiplier * outputs[i]
    assert float(data["speed"].split(": ")[-1].rstrip("f")) != 0, data
    assert item in data["filter"] and data["input"].endswith("[]"), data
    assert item in data["product"] and re.findall(r"count: (\d+)",data["product"]) == [str(count)], data
    assert "oak_planks" in data["cover"] and data["red_terracotta"] == "Test passed", data

sites = read("save-fam-paired")
assert len(sites) == 10 and sites == read("save-fam-restart")
after = read("save-fam-up")
assert sites.keys() == after.keys() and after == read("save-fam-refresh")
matrix = (root / "matrix.txt").read_text().splitlines()
expected_cases = set()
for family, specialty in zip(families + ["MILL_HOUSE"], branches + ["ore"]):
    for tier, branch in enumerate(["manual", "water", "automatic", specialty, specialty],1):
        expected_cases.add(f"{family} {branch} tier {tier}")
expected_cases.update(["MILL_HOUSE crusher tier 4","MILL_HOUSE crusher tier 5"])
assert len(matrix) == 32 and set(matrix) == expected_cases
for i, family in enumerate(families):
    check_goods(i,32,"original",1)
    paid = ops[f"ops-paid-{i}-32"]
    for k in ("paper","ink_sac"):
        assert f"Found {5-i} matching" in paid[k]
    assert paid["revision"] == paid["active"] and names[i] + " · r1" in paid["revision"]
    new = ops[f"ops-new-{i}-46"]
    assert all(new[k].endswith("[]") for k in ("input","product","filter"))
    if i == 3:
        assert new["active"] == paid["active"] and "Found no" in ops["ops-fitted-3-46"]["active"]
    else:
        assert "Found no" in new["active"]
    for x in (32,46):
        pos = (x << 38) | ((32 + i*14) << 12) | (-60 & 4095)
        uid, = [key for key, row in sites.items() if row["Ground"] == pos]
        row = sites[uid]
        assert uuid.UUID(uid).bytes == struct.pack(">4i",*row["BuildingId"])
        assert row["Family"] == family and row["Branch"] == "automatic" and row["Stage"] == 3
        assert not row["Commissioned"] and row["Builder"] == next(iter(sites.values()))["Builder"]
        expected = row if x == 32 else dict(row,Stage=4,Branch=branches[i])
        assert expected == after[uid], (expected,after[uid])
        for tag, n in [("paired",1),("boot",1),("restart",2),("up",3),("refresh",3)]:
            check_goods(i,x,tag,n)
            data = ops[f"ops-{tag}-{i}-{x}"]
            assert paid["revision"] == data["revision"] and "Found no" in data["active"]
        for tag in ["paired","boot","up","refresh"]:
            assert ops["metal-"+tag][f"{i}-{x}"] == ("exposed_copper" if i == 3 else "copper_block")
    revised = ops[f"ops-revised-{i}-46"]
    assert names[i] + " · r2" in revised["revision"] and "Found no" in revised["active"]
    assert all("Found 1 matching" in revised[k] for k in ("paper","ink_sac"))
    check_goods(i,46,"revised",3)
    print(f"{family}: III + III to III + IV, {3*outputs[i]} {products[i]} per site")
print("Verified five private prints, ten independent sites, restart and upgrades.")
