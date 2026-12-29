"""Independent K2 observations for #819. No ledger, clock, file or game access."""

from typing import NamedTuple


class Stock(NamedTuple):
    north: int
    stamps: int          # remaining
    transit: int
    booked: int          # space, never additional cargo
    intake: int          # received, still awaiting withdrawal
    local: int           # withdrawn and unspent
    spent: int
    held: int
    held_for: str | None
    received: int        # historical credit, never extra stock
    received_at: int | None
    free: int            # remaining room in a 16-place Westgate berth


# Literal observations at stable checkpoints, independent of publication order.
#                  north stamps trip book in loc use held holder    credit tick room
EXPECTED = {
    "start":    Stock(64,  4,    0,   0,   0,  0,  0,  0, None,          0, None, 16),
    "paid":     Stock(48,  3,   16,  16,   0,  0,  0,  0, None,          0, None,  0),
    "arrived":  Stock(48,  3,    0,   0,  16,  0,  0,  0, None,         16, 6000,  0),
    "local":    Stock(48,  3,    0,   0,   0, 16,  0,  0, None,         16, 6000,  0),
    "spent12":  Stock(48,  3,    0,   0,   0,  4, 12,  0, None,         16, 6000, 12),
    "spent16":  Stock(48,  3,    0,   0,   0,  0, 16,  0, None,         16, 6000, 16),
    "held":     Stock(48,  3,    0,   0,   0,  0,  0, 16, "Northbank",   0, None, 16),
    "released": Stock(64,  3,    0,   0,   0,  0,  0,  0, None,          0, None, 16),
}


class Probe(NamedTuple):
    before: str
    actor: str
    token_from: str      # saved before reopen, never regenerated for a stale attempt
    action: str
    amount: int          # zero for whole-lot operations
    after: str           # unchanged means no new effect


# Start each row from a separate copy. Reopen before the attempt and after it.
# Use the original recipient's token for other actors attempting withdrawal,
# and the original sender's token for attempts to release a held lot.
PROBES = (
    Probe("arrived", "Westgate",  "paid",      "withdraw", 0, "arrived"),
    Probe("arrived", "Westgate",  "other_lot", "withdraw", 0, "arrived"),
    Probe("arrived", "Northbank", "arrived",   "withdraw", 0, "arrived"),
    Probe("arrived", "stranger",  "arrived",   "withdraw", 0, "arrived"),
    Probe("arrived", "Westgate",  "arrived",   "withdraw", 0, "local"),
    Probe("local",   "Westgate",  "arrived",   "withdraw", 0, "local"),
    Probe("local",   "Westgate",  "local",     "spend",   12, "spent12"),
    Probe("spent12", "Westgate",  "arrived",   "withdraw", 0, "spent12"),
    Probe("spent12", "Westgate",  "local",     "spend",    4, "spent12"),
    Probe("spent12", "Westgate",  "spent12",   "spend",    4, "spent16"),
    Probe("held",    "Westgate",  "held",      "release",  0, "held"),
    Probe("held",    "stranger",  "held",      "release",  0, "held"),
    Probe("held",    "Northbank", "paid",      "release",  0, "held"),
    Probe("held",    "Northbank", "held",      "release",  0, "released"),
    Probe("released", "Northbank", "held", "release", 0, "released"),
)


def check_stock(phase, **observed):
    """Compare a trusted fixture projection, never a redacted player view."""
    expected = EXPECTED[phase]._asdict()
    if observed.keys() != expected.keys():
        raise AssertionError(f"{phase} fields differ: {observed.keys() ^ expected.keys()}")
    for key, value in expected.items():
        got = observed[key]
        if type(got) is not type(value) or got != value:
            raise AssertionError(f"{phase}.{key}: expected {value!r}, got {got!r}")


def check_denied(public_denial, *responses):
    """Compare complete serialized replies against a fixed public value, even on a warm handle."""
    if not isinstance(public_denial, bytes) or len(responses) < 2:
        raise ValueError("supply fixed denial bytes and at least two observations")
    for index, reply in enumerate(responses):
        if type(reply) is not bytes or reply != public_denial:
            raise AssertionError(f"denied reply {index} differs from the public denial")


def check_demand_eight(*, available, covered, missing):
    """Read an authorized quote at spent12. Do not execute an eight-unit spend."""
    if (available, covered, missing) != (4, 4, 4):
        raise AssertionError("eight requested after spending twelve must show four available and four missing")
