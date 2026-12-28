"""Cold reads of the fixed exercise, plus invalid synthetic evidence in memory. Python 3.10+."""
import contextlib
from hashlib import sha256
import io
import json
from pathlib import Path
import subprocess
import sys

import reopen as demo


def manifest():
    out = {}
    for base in (demo.CUSTODY, demo.PICKUP, demo.SAVE, Path(__file__).resolve().parent):
        for path in base.rglob("*"):
            demo.require(not path.is_symlink(), "unexpected link")
            if path.is_file():
                out[path] = sha256(path.read_bytes()).digest()
    return out


def run():
    before = manifest()
    command = [sys.executable, "-I", "-B", str(Path(demo.__file__).resolve())]
    first = subprocess.check_output(command)
    demo.require(first == subprocess.check_output(command[:3] + ["-O"] + command[3:]), "cold read differs")
    refused = subprocess.run(command + ["unused-input"], capture_output=True)
    demo.require(refused.returncode != 0 and b"No arguments" in refused.stderr, "accepted path")

    with contextlib.redirect_stdout(io.StringIO()):
        fitted = demo.observations()
    closed = demo.closing(fitted, demo.ROLES)
    other = demo.closing(fitted, demo.ROLES[::-1])
    a = demo.witness(fitted, demo.ROLES)
    b = demo.witness(fitted, demo.ROLES[::-1])
    demo.require(closed == other and a != b, "not a collision of observations")
    for receipt, role in zip((a, b), demo.ROLES, strict=True):
        demo.require(demo.inspect(fitted, closed, (receipt,)) == "OBSERVED credit to " + role, role)

    negatives = [(closed, refs) for refs in ((), (a, a), (a, b), (demo.encode(demo.DEBIT),), (a[:-1],))]
    for key in json.loads(a):
        value = json.loads(a)
        del value[key]
        negatives.append((closed, (demo.encode(value),)))
    for key, wrong in (
        ("source", ["other operation"]), ("debit", ["receipt-1", "recipient", "slot-b", 1]),
        ("opening", [2, 2, [0, "present"], 0]), ("closed", list(demo.GENERATIONS)[::-1]),
        ("complete", False), ("paid_credit", "intended"), ("local_seal", True),
    ):
        negatives.append((closed, (demo.encode({**json.loads(a), key: wrong}),)))
    for key, wrong in (
        ("stock", [2, 2, 0, 0]), ("stock", [4, 0, 0, 0]), ("stock", [3, 0, 0, 1]),
        ("stock", [3, 1, 1, 0]), ("stock", [3, 0, 0, 0]), ("stock", [3, True, 0, 0]),
        ("host", "present"), ("pending", ["return"]), ("at", ["prior", *demo.GENERATIONS[1:]]),
        ("local_receipt", json.loads(a)),
    ):
        negatives.append((demo.encode({**json.loads(closed), key: wrong}), (a,)))
    for image, records in negatives:
        demo.require(demo.inspect(fitted, image, records) == "HOLD", "unsafe inference")
    demo.require(manifest() == before, "fixture files changed")
    print(f"Two conditional attributions, {len(negatives)} holds. Cold reads matched. File names and bytes unchanged.")


if __name__ == "__main__":
    run()
