"""Independent K3 predictions. One withdrawal, stable Westgate holder, no service code."""

from collections import Counter
from typing import NamedTuple


class Benefit(NamedTuple):
    request: str
    holder: str
    units: tuple[int, ...]


WEST = "Westgate guild"
A = Benefit("A", WEST, tuple(range(12)))
B = Benefit("B", WEST, tuple(range(12)))     # new ID, same entitlement
D = Benefit("D", WEST, (10, 11, 12, 13))    # fits by count, overlaps two
C = Benefit("C", WEST, (12, 13, 14, 15))    # the legitimate remainder


class Result(NamedTuple):
    # effects come from a separate consumer observation, including hidden grants
    effects: tuple[Benefit, ...]
    available: int | None     # None means no permission to spend, even if disk says 16
    room: int | None
    covers_eight: int | None
    timely: int = 16          # historical fact, never a second spendable balance


FULL = Result((), 16, 0, 8)
UNCERTAIN_ZERO = Result((), None, None, None)
UNCERTAIN_ONE = Result((A,), None, None, None)
FOUR_A = Result((A,), 4, 12, 4)
FOUR_B = Result((B,), 4, 12, 4)
EMPTY = Result((A, C), 0, 16, 0)


# Sealed observations describe a cut BEFORE completion of local repair.
# The final publication may lose its reply and still expose the repaired result.
CASES = {
    "surviving grant": (
        ("withdraw", FULL),
        ("commit A, drop reply, rewind locals", UNCERTAIN_ONE),
        ("interrupt local repair, reopen again", UNCERTAIN_ONE),
        ("competing B during incomplete repair", UNCERTAIN_ONE),
        ("finish local debit only", FOUR_A),
        ("retry A", FOUR_A),
        ("submit B", FOUR_A),
        ("submit D", FOUR_A),
        ("satisfy four of eight with C", EMPTY),
        ("late repair and retry C", EMPTY),
    ),
    "split before effect": (
        ("intent survives, outcome unknown", UNCERTAIN_ZERO),
        ("B after restart", UNCERTAIN_ZERO),
    ),
    "split after effect": (
        ("intent survives, outcome unknown", UNCERTAIN_ONE),
        ("B after restart", UNCERTAIN_ONE),
    ),
    "delay before commit": (
        ("A still able to commit", UNCERTAIN_ZERO),
        ("B while A unresolved", UNCERTAIN_ZERO),
        ("definite non-grant, exclude A permanently, reconcile", FULL),
        ("old A arrives before B", FULL),
        ("fresh B", FOUR_B),
        ("old A arrives again", FOUR_B),
    ),
    "commit wins": (
        ("A commits before cancellation, reply lost", UNCERTAIN_ONE),
        ("cancel cannot prove non-grant", UNCERTAIN_ONE),
        ("repair and retry B", FOUR_A),
    ),
    "record unavailable": (
        ("consumer granted A, no readable outcome", UNCERTAIN_ONE),
        ("retry A and try B", UNCERTAIN_ONE),
        ("authoritative grant restored, reconcile", FOUR_A),
    ),
}


# A is already pending. G is delivery of the old consumer command, F is
# a conditional fence of A, B is an independent claim (retry B at the end).
# A fence can succeed only before G. An unresolved claim excludes B.
RACES = {
    # order: (winner before retry or None, final winner)
    "GFB": (A, A),
    "GBF": (A, A),
    "FGB": (B, B),
    "FBG": (B, B),
    "BGF": (A, A),
    "BFG": (None, B),
}


def check(expected, effects, available, room, covers_eight, timely):
    """Compare exact grants, retaining multiplicity. Never derive grants from replies."""
    actual = Counter(effects), available, room, covers_eight, timely
    wanted = Counter(expected.effects), *expected[1:]
    if actual != wanted:
        raise AssertionError(f"expected {wanted}, got {actual}")
