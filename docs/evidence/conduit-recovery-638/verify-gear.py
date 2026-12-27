"""Verify interrupted exchange receipts without reading a save or a live server."""

import csv
import json
from pathlib import Path
import re
import sys


def require(ok, description):
    if not ok:
        raise ValueError(description)


def main(root):
    player = None
    digest = None
    previous = 0
    rows = []
    for phase, owned, fitted, pending in (("install", 1, 1, True), ("recover", 2, 0, False), ("check", 2, 0, False)):
        def evidence(kind):
            row = json.loads((root / f"{phase}-{kind}.json").read_text(encoding="utf-8"))
            require(row["phase"] == phase, "wrong phase")
            return row
        live, disk = evidence("live"), evidence("disk")
        require(live["removed"] is True, "ticket left in place")
        expected = (rf"GEAR638 {phase} tick=(\d+) inventory={owned} fitted={fitted} "
                    rf"pending={str(pending).lower()} loose=0")
        receipt = re.fullmatch(expected, live["receipt"])
        require(receipt, "wrong live split")
        tick = int(receipt[1])
        if phase == "check":
            # A refused repeat dirties no block. Require at least the recovery chunk, and
            # independently prove the world reached this receipt before closing.
            require(type(disk.get("stopped")) is int and type(disk.get("forced")) is int,
                    "missing final world time or forced chunk count in check-disk.json")
            require(previous < tick <= disk["stopped"] and previous <= disk["saved"] <= disk["stopped"],
                    "read-only check rolled back")
            require(disk["forced"] == 0, "forced chunks retained")
        else:
            require(previous < tick <= disk["saved"], "changed chunk predates commit")
        previous = disk["saved"]
        require(disk["host"] == "coppermine:copperline_conduit", "host changed")
        require((disk["inventory"], disk["installed"]) == (owned, fitted), "disk split")
        if player is None:
            player, digest = disk["player"], disk["digest"]
        require(player and disk["player"] == player and digest == disk["digest"] and
                re.fullmatch(r"[a-f0-9]{64}", digest), "player or build changed")
        rows.append([phase, tick, previous, disk.get("stopped", ""), owned, fitted, int(pending), owned + fitted])
    output = csv.writer(sys.stdout, lineterminator="\n")
    output.writerow(["phase", "tick", "chunkLastUpdate", "finalWorldTime", "inventory", "installed", "pending", "stageTotal"])
    output.writerows(rows)


if __name__ == "__main__":
    main(Path(sys.argv[1]))
