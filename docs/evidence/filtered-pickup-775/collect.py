"""Export the QA-only decision rows, game records and selected original frames after launcher exit."""
from pathlib import Path
import json
import os
import shutil
import sys

from stopped import readback

server, data, logs = (Path(os.environ[k]) for k in ("S", "OUT", "Z"))
dest = Path(sys.argv[1])
dest.mkdir()
(dest / "stopped.json").write_text(json.dumps(readback(server)) + "\n")
for p in data.glob("*.json"):
    if p.stem.startswith("a-"):
        continue
    if p.stem.endswith(("-saved", "-order")) or "label" in json.loads(p.read_text()):
        shutil.copyfile(p, dest / p.name)
for frame in ("a-baseline-intervened", "a-count-pending", "a-count-first", "a-case-first",
              "a-name-intervened", "a-name-visible", "a-outside-intervened", "a-outside-pending",
              "a-outside-first", "a-outside-visible", "a-outside-reopen", "b-outside-reopen"):
    src = data if frame.startswith("a-") else data / "peer"
    shutil.copyfile(src / (frame + ".png"), dest / (frame + ".png"))
with (dest / "server.txt").open("x") as out:
    for line in (logs / "server.log").read_text(errors="replace").splitlines():
        if "PICKUP775 " in line or "INVENTORY FULL (#250) ProjectTableMenu " in line:
            print(line, file=out)
for client, log in (("a", logs), ("b", logs / "peer")):
    with (dest / (client + "-trace.txt")).open("x") as out:
        for line in (log / "client.log").read_text(errors="replace").splitlines():
            if "INVENTORY INPUT (#250) remote ProjectTableMenu " in line:
                print(line, file=out)
shutil.copyfile(logs / "relay.log", dest / "delay.txt")
