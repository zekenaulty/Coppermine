"""Copy selected evidence after launcher exits. No save, bridge secrets, raw connection data or full logs."""
from pathlib import Path
import json
import os
import shutil
import sys

ROOT = Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT.parent / "concurrent-find"))
from stopped import readback

source = Path(os.environ["OUT"])
logs = Path(os.environ["Z"])
dest = Path(sys.argv[1])
dest.mkdir()
(dest / "stopped.json").write_text(json.dumps(readback(Path(os.environ["S"]))) + "\n")
for path in source.glob("*.json"):
    if path.name.startswith("a-") or path.name == "stopped.json":
        continue
    row = json.loads(path.read_text())
    if "label" in row or "events" in row:
        shutil.copyfile(path, dest / path.name)
for name in ("a-settled-ready", "a-settled-swapped", "a-stale-swapped", "a-stale-pending", "a-stale-paid",
             "a-flight-ready", "a-flight-waiting", "a-blue-hidden", "a-outside-swapped", "b-outside-swapped",
             "a-outside-pending", "a-outside-paid", "a-names", "b-names"):
    folder = source / "peer" if name.startswith("b-") else source
    shutil.copyfile(folder / (name + ".png"), dest / (name + ".png"))
for key, folder, log in (("a", source, logs), ("b", source / "peer", logs / "peer")):
    with (dest / (key + "-clicks.jsonl")).open("x") as f:
        for line in (folder / "actions.jsonl").read_text().splitlines():
            row = json.loads(line)
            if (row["cmd"] == "mouse" and row["request"]["action"] == "click"
                    and row["reply"]["screen"].endswith("ProjectTableScreen")):
                f.write(line + "\n")
    with (dest / (key + "-trace.txt")).open("x") as f:
        for line in (log / "client.log").read_text().splitlines():
            if "INVENTORY INPUT (#250) remote ProjectTableMenu " in line:
                f.write(line + "\n")
with (dest / "full.txt").open("x") as f:
    for line in (logs / "server.log").read_text().splitlines():
        if "INVENTORY FULL (#250) ProjectTableMenu " in line:
            f.write(line + "\n")
shutil.copyfile(logs / "relay.log", dest / "delay.txt")
