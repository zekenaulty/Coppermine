"""Seed a single Tier I Wash House registration in a fresh disposable fixture."""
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
    server = Path("runs/qa-server-deepshaft")
    world = server / "world"
    if not (server / ".mcbotty-disposable").is_file() or world.exists():
        raise SystemExit("Use a fresh, stopped McBotty deepshaft fixture")
    project = uuid.UUID("99390000-0000-4000-9000-000000000939")
    builder = uuid.UUID(bytes=hashlib.md5(b"OfflinePlayer:DeepShaft").digest(), version=3)
    site = compound(str(project),
        tag(11, "BuildingId", pack(">i", 4) + project.bytes),
        tag(11, "Builder", pack(">i", 4) + builder.bytes),
        tag(8, "Dimension", string("minecraft:overworld")),
        tag(8, "Village", string("")), tag(1, "Commissioned", bytes(1)),
        tag(8, "Family", string("WASH_HOUSE")), tag(8, "Branch", string("manual")),
        tag(3, "Stage", pack(">i", 1)), tag(3, "LayoutVersion", pack(">i", 1)),
        pos("Ground", 32, -60, 32), tag(8, "Facing", string("south")),
        pos("Entrance", 30, -60, 32), pos("Drive", 28, -59, 34),
        pos("IndustrialOrigin", 26, -60, 32), pos("Min", 26, -60, 32), pos("Max", 34, -52, 40))
    data = compound("", compound("data", compound("Villages"), compound("Workshops", site)),
                    tag(3, "DataVersion", pack(">i", 3955)))
    (world / "data").mkdir(parents=True)
    with (world / "data/coppermine_village_commissions.dat").open("xb") as out:
        out.write(gzip.compress(data, mtime=0))


if __name__ == "__main__":
    main()
