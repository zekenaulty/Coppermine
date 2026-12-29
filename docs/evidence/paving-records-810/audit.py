"""Read only the scratch regions staged by replay.py. Verify all occupied slots."""

import json
from pathlib import Path
import sys
import zlib

from replay import digest, require


def check_region(reader, files, columns):
    regions = list((reader / "region").glob("*.mca"))
    require(len(regions) == 1, "expected one region")
    region, = regions
    raw = region.read_bytes()
    slots = {i for i in range(1024) if raw[i * 4 + 3]}
    require(len(slots) == len(files), "unexpected slot count")
    for key in files:
        x, z = columns[key]
        require(region.name == f"r.{x // 32}.{z // 32}.mca", "wrong region")
        index = (x % 32) + 32 * (z % 32)
        require(index in slots, "missing chunk")
        slots.remove(index)
        offset = int.from_bytes(raw[index * 4:index * 4 + 3], "big") * 4096
        size = int.from_bytes(raw[offset:offset + 4], "big")
        require(offset >= 8192 and raw[offset + 4] == 2, "expected internal zlib record")
        record = zlib.decompress(raw[offset + 5:offset + 4 + size])
        require(record == (reader / (key + ".nbt")).read_bytes(), "payload differs")
    return sorted((x % 32) + 32 * (z % 32) for x, z in columns.values())


def audit(work):
    results = json.loads((work / "results.json").read_bytes())
    readers = set(work.glob("reader-*"))
    require(len(readers) == 6 and len(results) == 2, "incomplete experiment")
    for group in results:
        source = work / group["layout"]
        truth = json.loads((source / "observation.json").read_bytes())
        for row in group["rows"]:
            files = row["inputs"]
            columns = {}
            for name, when in files.items():
                coords = truth["coordinates"][0 if name == "table" else 2]
                x, _, z = map(int, coords.split(", "))
                columns[name] = x // 16, z // 16
                require(digest(source / when / (name + ".nbt")) == group["sha256"][name + "_" + when],
                        "capture hash changed")
            reader, = [r for r in readers if {f.stem for f in r.glob("*.nbt")} == files.keys() and all(
                digest(r / (key + ".nbt")) == group["sha256"][key + "_" + when]
                for key, when in files.items()
            )]
            readers.remove(reader)
            observed = json.loads((reader / "observation.json").read_bytes())
            require(observed.pop("binding") == truth["binding"], "different assignment")
            require(dict(inputs=files, **observed) == row, "different observation")
            slots = check_region(reader, files, columns)
            print(group["layout"], slots, list(files.values()), row["quantity"], row["cell"])
    require(not readers, "unused staged input")


if __name__ == "__main__":
    audit(Path(sys.argv[1]))
