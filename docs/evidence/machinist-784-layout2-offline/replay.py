"""#784 offline authoring witness. Run with Python 3.11+, JDK 21 and a local NBT_CP."""
from collections import Counter
from hashlib import sha256
from pathlib import Path
from tempfile import mkdtemp
import csv
import gzip
import json
import os
import re
import subprocess
import sys

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
PIN = "196745556e1b8bc4983dbc78ac030bf7dcb91bbf"
JAVA = ROOT / "coppermine/src/main/java/dev/zythis/coppermine"
SCRIPTS = ROOT / "scripts"
ROOF = (0, 4, 0)  # right, up from ground, forward
SIZE = (4, 5, 4)
if not __debug__:
    raise RuntimeError("Assertions must be enabled")
sys.path.insert(0, str(SCRIPTS))
from village_schematics import Plan


def digest(data):
    return sha256(data).hexdigest()


def source(path):
    raw = path.read_bytes()
    pinned = subprocess.check_output(["git", "show", f"{PIN}:{path.relative_to(ROOT).as_posix()}"], cwd=ROOT)
    assert raw == pinned, path
    print(path.name, digest(raw))
    return raw.decode()


def original():
    # Extract the landed layer strings directly. Keep the symbols separate from NBT.
    text = source(JAVA / "VillageBlueprint.java")
    source(SCRIPTS / "village_schematics.py")
    assert 'tag.getInt("LayoutVersion") == 2' in source(JAVA / "WorkshopLot.java")
    assert 'works.cells(BlockPos.ZERO.above(), Direction.SOUTH, floorMill)' in source(JAVA / "ConstructionPlan.java")
    assert "floorMill && this == MILL_HOUSE ? FLOOR_MILL" in text
    layers = text.split("FLOOR_MILL = List.of(", 1)[1].split(";", 1)[0]
    rows = re.findall(r'"([A-Z.]{4})"', layers)
    assert len(rows) == 20
    symbols = {(x, i // 4, i % 4): s for i, row in enumerate(rows) for x, s in enumerate(row)}
    assert Counter(symbols.values()) == Counter({"F": 16, "P": 12, "A": 25, "M": 1, "G": 1, "Y": 1, "R": 16, ".": 8})
    assert symbols[ROOF] == "R" and symbols[1, 2, 2] == "A"

    # Read the sample block constants and explicit properties, including the F/T control.
    sample = text.split("static BlockState sample(char symbol", 1)[1].split("default ->", 1)[0]
    names = {}
    for cases, owner, block, expr in re.findall(
            r"case (.*?) -> (Blocks|AllBlocks)\.(\w+)\.(.*?);", sample):
        for letter in re.findall(r"'(.)'", cases):
            if letter in "AFPRMGYT":
                names[letter] = ("minecraft:" if owner == "Blocks" else "create:") + block.lower()
                if letter == "Y":
                    assert 'BlockStateProperties.FACING, Direction.UP' in expr
                if letter == "G":
                    assert 'BlockStateProperties.AXIS, Direction.Axis.Y' in expr
    assert names["T"] == names["F"] == "minecraft:stone_bricks"
    assert "case 'T', 'J', 'E' -> state.equals(expected)" in text
    assert "state.is(Blocks.COBBLESTONE)" in text
    # Default properties are explicit here, without bootstrapping any block registry.
    dry = {"waterlogged": "false"}
    props = {"P": dict.fromkeys(("east", "north", "south", "waterlogged", "west"), "false"),
             "R": dict(dry, type="bottom"), "Y": dict(dry, facing="up"), "G": dict(dry, axis="y")}
    samples = {s: (name, props.get(s, {})) for s, name in names.items()}
    return symbols, samples


def encode(drawing):
    plan = Plan("mill_house", "Milling house", "offline", SIZE)
    # South is +Z, right is -X. Translate the ground corner to template (3,0,0).
    for (right, up, forward), (name, props) in drawing.items():
        plan.at(3 - right, up, forward, name, **dict(sorted(props.items())))
    return plan.structure()


def readback(work, cp, label, data):
    path = work / (label + ".nbt")
    path.write_bytes(data)
    result = subprocess.check_output(["java", "-cp", cp, "ReadStructure", path.name,
                                      label + ".native.nbt"], cwd=work)
    tag = json.loads(result)
    assert set(tag) == {"size", "palette", "blocks", "entities", "DataVersion"}
    assert tuple(tag["size"]) == SIZE and tag["DataVersion"] == 3955 and tag["entities"] == []
    decoded = {}
    for row in tag["blocks"]:
        assert set(row) == {"pos", "state"} and 0 <= row["state"] < len(tag["palette"])
        state = tag["palette"][row["state"]]
        assert set(state) <= {"Name", "Properties"}
        x, y, z = row["pos"]
        pos = (3 - x, y, z)
        assert pos not in decoded and all(0 <= v < lim for v, lim in zip(pos, SIZE))
        decoded[pos] = (state["Name"], state.get("Properties", {}))
    assert encode(decoded) == data, "authoring round trip"
    print(label, "palette", len(tag["palette"]), "cells", len(decoded))
    print("  writer gzip", digest(data), "raw", digest(gzip.decompress(data)))
    print("  native tag reread equal, canonical writer bytes equal")
    return decoded


def check_geometry(symbols, decoded):
    assert set(decoded) == {p for p, s in symbols.items() if s != "."}
    assert {p for p, (n, _) in decoded.items() if n == "minecraft:air"} == {
        p for p, s in symbols.items() if s == "A"}
    assert decoded[1, 1, 2] == ("create:millstone", {})
    assert decoded[1, 1, 3] == ("create:cogwheel", {"axis": "y", "waterlogged": "false"})
    assert decoded[1, 2, 3] == ("create:hand_crank", {"facing": "up", "waterlogged": "false"})


def main():
    print("mill_house LayoutVersion=2", PIN)
    symbols, samples = original()
    scratch = ROOT / ".local"
    scratch.mkdir(exist_ok=True)
    work = Path(mkdtemp(prefix="layout2-", dir=scratch))
    cp = os.pathsep.join([str(work), os.environ["NBT_CP"]])
    reader = work / "ReadStructure.java"
    reader.write_bytes((HERE / "ReadStructure.java.txt").read_bytes())
    subprocess.run(["javac", "-proc:none", "-cp", cp, reader.name], cwd=work, check=True)

    def project(rules):
        return {p: samples[s] for p, s in rules.items() if s != "."}

    expected = project(symbols)
    baseline = encode(expected)
    unchanged = readback(work, cp, "unchanged", baseline)
    assert unchanged == expected
    check_geometry(symbols, unchanged)
    print("explicit air 25, omitted 8, dry inlet sample (1,2,2) air")
    print("M (1,1,2) millstone, G (1,1,3) axis=y, Y (1,2,3) facing=up")

    # Same material example, two different real inspection rules. No second block edit.
    control = symbols.copy()
    assert control[0, 0, 0] == "F"
    control[0, 0, 0] = "T"
    assert encode(project(control)) == baseline
    print("first lost rule (0,0,0) F vs T, identical structure bytes")

    before = unchanged[ROOF]
    assert before[0] == "minecraft:spruce_slab"
    edit = unchanged.copy()
    edit[ROOF] = ("minecraft:brick_slab", before[1])
    changed = readback(work, cp, "edited", encode(edit))
    assert changed == edit and {p for p in expected if expected[p] != changed[p]} == {ROOF}
    check_geometry(symbols, changed)
    print("delta 1 at local (0,4,0), NBT (3,4,0), spruce_slab -> brick_slab, same properties")
    # Undo on the decoded edit, without copying the original template.
    undo = changed.copy()
    undo[ROOF] = before
    restored = encode(undo)
    reverted = readback(work, cp, "reverted", restored)
    check_geometry(symbols, reverted)
    assert reverted == expected and restored == baseline
    print("unchanged and reverted vs original: 0 state or omission differences, writer bytes equal")
    print("NBT has no per-cell rule, cost instruction or layout revision in any case")
    with (work / "cells.tsv").open("w", newline="") as out:
        rows = csv.writer(out, delimiter="\t", lineterminator="\n")
        rows.writerow(["right,up,forward", "nbtXYZ", "sourceRule", "unchanged", "edited", "reverted"])
        for pos, rule in symbols.items():
            x, y, z = pos
            states = []
            for drawing in (unchanged, changed, reverted):
                name, props = drawing.get(pos, ("omitted", {}))
                detail = ",".join(f"{k}={v}" for k, v in sorted(props.items()))
                states.append(name + ("[" + detail + "]" if detail else ""))
            rows.writerow([f"{x},{y},{z}", f"{3-x},{y},{z}", rule, *states])
    print("files", work.relative_to(ROOT))


if __name__ == "__main__":
    main()
