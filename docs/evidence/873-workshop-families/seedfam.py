"""Synthetic registrations for an empty deepfamilies disposable fixture only."""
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


server = Path("runs/qa-server-deepfamilies")
world = server / "world"
builder = uuid.UUID(bytes=hashlib.md5(b"OfflinePlayer:DeepFamily").digest(), version=3)
drives = {}
for line in Path(__file__).with_name("parts.txt").read_text().splitlines():
    if line.startswith("FDRIVE"):
        _,family,*coords = line.split()
        drives[family] = list(map(int,coords))
families = list(drives)

def seed():
    assert (server / ".mcbotty-disposable").is_file() and not world.exists()
    sites = []
    for i,family in enumerate(families):
        project = uuid.UUID(int=0x98730000000040009000000000000000+i)
        x,z = 32,32+14*i
        dx,dy,dz = drives[family]
        sites.append(compound(str(project),
            tag(11, "BuildingId", pack(">i",4)+project.bytes),
            tag(11, "Builder", pack(">i",4)+builder.bytes),
            tag(8, "Dimension", string("minecraft:overworld")),
            tag(8, "Village", string("")), tag(1,"Commissioned",bytes(1)),
            tag(8, "Family", string(family)), tag(8,"Branch",string("automatic")),
            tag(3, "Stage", pack(">i",3)), tag(3,"LayoutVersion",pack(">i",1)),
            pos("Ground",x,-60,z), tag(8,"Facing",string("south")),
            pos("Entrance",x-2,-60,z),pos("Drive",x+dx,-60+dy,z+dz),
            pos("IndustrialOrigin",x-6,-60,z),pos("Min",x-6,-60,z),pos("Max",x+2,-52,z+8)))
    data = compound("",compound("data",compound("Villages"),compound("Workshops",*sites)),
                    tag(3,"DataVersion",pack(">i",3955)))
    (world / "data").mkdir(parents=True)
    (world / "data/coppermine_village_commissions.dat").write_bytes(gzip.compress(data,mtime=0))

def learn():
    assert (server / ".mcbotty-disposable").is_file()
    path=world / "playerdata" / (str(builder)+".dat")
    raw=gzip.decompress(path.read_bytes())
    old=compound("VillageCommissions")
    assert raw.count(old)==1
    new=compound("VillageCommissions",compound("Schematics",*(tag(1,f.lower(),bytes([1])) for f in families)))
    path.write_bytes(gzip.compress(raw.replace(old,new),mtime=0))

if __name__=="__main__":
    import sys
    {"seed":seed,"learn":learn}[sys.argv[1]]()
