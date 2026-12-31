from seed873 import *
server=Path("runs/qa-server-deepprint")
assert (server/".mcbotty-disposable").is_file()
player=uuid.UUID(bytes=hashlib.md5(b"OfflinePlayer:DeepPrint").digest(), version=3)
p = server / "world/playerdata" / (str(player)+".dat")
raw = gzip.decompress(p.read_bytes())
old = compound("VillageCommissions")
assert raw.count(old)==1
new = compound("VillageCommissions",compound("Schematics",tag(1,"mill_house",bytes([1]))))
p.write_bytes(gzip.compress(raw.replace(old,new), mtime=0))
