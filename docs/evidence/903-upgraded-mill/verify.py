"""Verify the synthetic registration snapshots in this directory."""
import json
from pathlib import Path


def snapshot(name):
    sites = json.loads(Path(__file__).with_name(f"mill-{name}.json").read_text())
    assert list(sites) == ["99030000-0000-4000-9000-000000000903"]
    return next(iter(sites.values()))


old = snapshot("old")
raised = (31 << 38) | (34 << 12) | (-59 & 4095)
floor = (31 << 38) | (35 << 12) | (-58 & 4095)
assert old["Drive"] == raised and old["Stage"] == 2 and old["Branch"] == "water" and old["LayoutVersion"] == 1
used = dict(old, Drive=floor, LayoutVersion=2)
assert snapshot("used") == used
automatic = dict(used, Stage=3, Branch="automatic")
assert snapshot("automatic") == automatic
assert snapshot("final") == snapshot("board") == dict(automatic, Drive=raised, LayoutVersion=1)
print("Five matching site snapshots. Only layout and drive changed during either recovery.")
assert snapshot("omni-flushed") == old and snapshot("omni-after") == used
print("Smart Engineering first use matched the ordinary recovery exactly.")
