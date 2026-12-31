"""Compare the directed registration snapshots without opening a world."""
from pathlib import Path
import json


def record(name):
    workshops = json.loads(Path(__file__).with_name(f"save-939-{name}.json").read_text())
    assert list(workshops) == ["99390000-0000-4000-9000-000000000939"]
    return next(iter(workshops.values()))


water = record("ii")
automatic = record("iii")
assert (water["Stage"], water["Branch"]) == (2, "water")
assert water == record("refusal")
assert automatic == dict(water, Stage=3, Branch="automatic")
assert automatic == record("final") == record("candidate") == record("945")
print("Six records. Late signal refused. Only Stage and Branch changed on Finish. All subsequent restarts preserved Tier III.")
