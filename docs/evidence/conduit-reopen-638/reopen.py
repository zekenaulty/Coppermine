"""Read fixed #638 receipts and reason over detached synthetic copies. No world input or recovery action."""
from itertools import permutations
import json
from pathlib import Path
import runpy
import sys

EVIDENCE = Path(__file__).resolve().parent.parent
CUSTODY = EVIDENCE / "conduit-custody-638"
PICKUP = EVIDENCE / "conduit-pickup-638"
SAVE = EVIDENCE / "conduit-player-save-638"
ROLES = ("maker", "recipient")


def require(ok, detail):
    if not ok:
        raise ValueError(detail)


def encode(value):
    return json.dumps(value, sort_keys=True, separators=(",", ":")).encode("ascii")


def observations():
    """Reuse the three sibling verifiers. Keep their experiments independent."""
    stock = runpy.run_path(str(CUSTODY / "verify.py"))["observations"]()
    fitted = stock["REDIRECT"][4]
    loose, picked = stock["ORDINARY"][-2:]
    redirected = stock["REDIRECT"][-1]
    held = stock["BREAK_VETO"][-1]
    require(fitted == held and picked == redirected, "unexpected controls")
    print("Four stages (maker, recipient, fitted, loose, host)")
    for name, (a, b, (h, present), d) in (
        ("split", stock["REDIRECT"][2]), ("break refused", held), ("before pickup", loose),
        ("after pickup", picked), ("redirect", redirected), ("veto", stock["SPAWN_VETO"][-1])
    ):
        print(f"  {name:14} {a} {b} {h} {d} {present}   total {a+b+h+d}")

    folder = PICKUP / "receipts"
    runpy.run_path(str(PICKUP / "verify.py"))["verify"](folder)
    for phase in "ABCD":
        disk = json.loads((folder / (phase + ".saved")).read_bytes())
        print(f"  stop {phase}: maker {disk['maker']}, buddy {disk['buddy']}, loose {sum(disk['drops'].values())}")
    veto, redirect = (folder / "A.rows").read_text().splitlines()[3:5]
    received, limited, full = (folder / "B.rows").read_text().splitlines()
    for prior, later in ((veto, redirect), (received, limited), (limited, full)):
        start, end = prior.split(), later.split()
        print(f"  {end[1]:14} bag {int(end[3])-int(start[3]):+d}, loose {int(end[4])-int(start[4]):+d}")
    print("  HOLD the missing pair. The full retry moved zero. Neither authorizes a refund.")

    runpy.run_path(str(SAVE / "verify.py"))["verify"](SAVE)
    print("  HOLD the mixed player/host observation. A simulation tick cannot order durable writes.")
    return fitted


# Independent assumptions only for this two-unit thought experiment. No payment in the game.
# A recipient installed the transferred pair. One debit identifies the first installation.
SOURCE = ("trial-1", "split-1", "arm-7", "revision-5", "plain-stage", ("slot-a", "slot-b"))
DEBIT = ("receipt-1", "recipient", "slot-a", 1)
GENERATIONS = ("maker-2", "recipient-4", "arm-6", "loose-1")


def closing(fitted, destinations):
    """Predict a complete, quiescent view for a possible allocation of the two returns."""
    a, b, host, loose = fitted
    require(host == (2, "present") and loose == 0, "expected the fitted pair")
    return encode(dict(at=GENERATIONS, stock=[a + destinations.count("maker"),
                       b + destinations.count("recipient"), 0, 0], host="absent", pending=[]))


def witness(fitted, destinations):
    """One independent observed destination for slot-a before commingling. Test data only."""
    return encode(dict(source=SOURCE, opening=fitted, debit=DEBIT, complete=True,
                       closed=GENERATIONS, paid_credit=destinations[0]))


def inspect(fitted, reopened, outside=()):
    """The outside reference must be supplied independently of the stopped image."""
    if fitted != (2, 0, (2, "present"), 0):
        return "HOLD"
    valid = [(order, witness(fitted, order)) for order in permutations(ROLES)
             if closing(fitted, order) == reopened]
    # Only the two one-each alternatives are in scope. No local intent, debit or total selects one.
    if not valid or len(outside) != 1:
        return "HOLD"
    matches = [order for order, record in valid if outside[0] == record]
    if len(matches) != 1:
        return "HOLD"
    return "OBSERVED credit to " + matches[0][0]


def exercise():
    fitted = observations()
    left, right = ROLES, ROLES[::-1]
    a, b = closing(fitted, left), closing(fitted, right)
    require(a == b, "the reopened copies must be indistinguishable")
    print("Synthetic paid slot-a and ordinary slot-b. Both close at maker 3, recipient 1.")
    first, second = (json.loads(witness(fitted, order)) for order in (left, right))
    del first["paid_credit"], second["paid_credit"]
    require(first == second, "only one outcome field may distinguish these histories")
    for label, evidence in (("stopped only", ()), ("debit only", (encode(DEBIT),)),
                            ("context only", (encode(first),)), ("outside A", (witness(fitted, left),)), ("outside B", (witness(fitted, right),)),
                            ("conflict", (witness(fitted, left), witness(fitted, right)))):
        print(f"  {label:14} {inspect(fitted, a, evidence)}")
    print("Observation only. No authority to issue, remove, retry or refund.")


if __name__ == "__main__":
    if len(sys.argv) != 1:
        raise SystemExit("No arguments accepted. This exercise never opens a world.")
    try:
        exercise()
    except (OSError, ValueError, TypeError, KeyError, IndexError) as error:
        raise SystemExit("HOLD: inconsistent fixture evidence") from error
