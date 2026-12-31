"""Seed the pre-#836 personal workshop geometry with a Tier II record in a new disposable deepmill world."""
import gzip
import hashlib
from pathlib import Path
from struct import pack
import uuid


def string(s):
    return pack(">H", len(s)) + s.encode("ascii")


def tag(kind, key, payload):
    return bytes([kind]) + string(key) + payload


def compound(key, *entries):
    return tag(10, key, b"".join(entries) + bytes(1))


def pos(key, x, y, z):
    return tag(4, key, pack(">Q", (x << 38) | (z << 12) | (y & 4095)))


def main():
    server = Path("runs/qa-server-deepmill")
    world = server / "world"
    if not (server / ".mcbotty-disposable").is_file() or world.exists():
        raise SystemExit("Use a fresh, stopped McBotty deepmill fixture")
    project = uuid.UUID("99030000-0000-4000-9000-000000000903")
    builder = uuid.UUID(bytes=hashlib.md5(b"OfflinePlayer:DeepMill").digest(), version=3)
    site = compound(str(project),
        tag(11, "BuildingId", pack(">i", 4) + project.bytes),
        tag(11, "Builder", pack(">i", 4) + builder.bytes),
        tag(8, "Dimension", string("minecraft:overworld")),
        tag(8, "Village", string("")), tag(1, "Commissioned", bytes(1)),
        tag(8, "Family", string("MILL_HOUSE")), tag(8, "Branch", string("water")),
        tag(3, "Stage", pack(">i", 2)), tag(3, "LayoutVersion", pack(">i", 1)),
        pos("Ground", 32, -60, 32), tag(8, "Facing", string("south")),
        pos("Entrance", 30, -60, 32), pos("Drive", 31, -59, 34),
        pos("IndustrialOrigin", 26, -60, 32), pos("Min", 26, -60, 32), pos("Max", 34, -45, 40))
    data = compound("", compound("data", compound("Villages"), compound("Workshops", site)),
                    tag(3, "DataVersion", pack(">i", 3955)))
    (world / "data").mkdir(parents=True)
    with (world / "data/coppermine_village_commissions.dat").open("xb") as out:
        out.write(gzip.compress(data, mtime=0))


if __name__ == "__main__":
    main()
