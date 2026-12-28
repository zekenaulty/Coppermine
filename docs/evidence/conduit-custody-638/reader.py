"""Cold reader for the synthetic files made by cuts.py. No repair or replay."""
import hashlib
import json
from pathlib import Path
import sys

NAMES = {"maker", "recipient", "arm", "loose"}


def sealed(ticket, fingerprint):
    root = Path.cwd()
    files = NAMES | {"intent", "seal"}
    if {p.name for p in root.iterdir()} != files:
        return False
    if any(not p.is_file() or p.is_symlink() for p in root.iterdir()):
        return False
    raw = Path("intent").read_bytes()
    if hashlib.sha256(raw).hexdigest() != fingerprint:
        return False
    operation, before, after = json.loads(raw)
    if operation != ticket or json.loads(Path("seal").read_bytes()) != ["complete", ticket]:
        return False
    if set(before) != NAMES or set(after) != NAMES:
        return False
    changed = 0
    units = 0
    for name, expected in after.items():
        if Path(name).read_bytes() != expected.encode():
            return False
        domain, generation, value = json.loads(expected)
        moved = before[name] != expected
        if domain != name or generation != (ticket if moved else "prior"):
            return False
        changed += moved
        units += value[0] if name == "arm" else value
    return units == 4 and changed == 2


if __name__ == "__main__":
    try:
        ticket, fingerprint = json.load(sys.stdin)
        complete = sealed(ticket, fingerprint)
    except (OSError, ValueError, TypeError, KeyError, IndexError, AttributeError):
        complete = False
    print("SEALED" if complete else "HOLD")
