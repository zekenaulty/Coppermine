"""Use only after save-all flush on the isolated deepprint fixture."""
import json
from pathlib import Path
import sys

from world_files import read

server = Path("runs/qa-server-deepprint")
assert (server / ".mcbotty-disposable").is_file()
phase = sys.argv[1]
assert phase in ("before", "pair", "boot", "up", "end", "last")
data = read(server / "world/data/coppermine_village_commissions.dat")
records = data["data"]["Workshops"]
assert "98730000-0000-4000-9000-000000000873" in records
print(json.dumps(records, sort_keys=True, indent=2))
