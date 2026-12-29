"""Independent K2 expectations for one identified 16-stone lot. No book or recovery logic."""

from itertools import product
from typing import NamedTuple


class Image(NamedTuple):
    north: int
    book: str
    west: int


# The two physical balances exclude the book's transit and uncollected credit.
# No other activity. Receipt, reservation and acknowledgment never add units.
K1 = tuple(Image(*row) for row in product((64, 48),
           ("none", "outbound", "confirmed", "collected"), (0, 16)))
HOME = Image(64, "none", 0)
PAID = Image(48, "outbound", 0)
ARRIVED = Image(48, "confirmed", 0)
RELEASED = Image(48, "collected", 16)
USED = Image(48, "spent", 4)
COHERENT = (HOME, PAID, ARRIVED, RELEASED)
BALANCED_HOLDS = (Image(64, "collected", 0), Image(48, "none", 16))


class Balance(NamedTuple):
    """Economics after a complete, authenticated transition. Receiver capacity 16."""

    stamps: int
    booked: int
    received: int      # historical
    free: int
    spent: int         # historical
    source_lot: int    # only these 16, excluding the unrelated 48
    transit: int
    account: int       # uncollected
    local: int         # collected, still available


# These rows specify what a trusted observer should see after reconciliation.
# An uncertain image permits zero withdrawals, even if it matches a row by count.
EXPECTED = {
    HOME:     Balance(4,  0,  0, 16,  0, 16,  0,  0,  0),
    PAID:     Balance(3, 16,  0,  0,  0,  0, 16,  0,  0),
    ARRIVED:  Balance(3,  0, 16,  0,  0,  0,  0, 16,  0),
    RELEASED: Balance(3,  0, 16,  0,  0,  0,  0,  0, 16),
    USED:     Balance(3,  0, 16, 12, 12,  0,  0,  0,  4),
}


class Edge(NamedTuple):
    name: str
    before: Image
    after: Image
    peer: str


# Peer includes its own generation/commitment. Room confirmed at receipt
# differs from booked room even though West's physical count stays zero.
EDGES = (
    Edge("debit and book", HOME, PAID, "north"),
    Edge("receive", PAID, ARRIVED, "west"),
    Edge("release", ARRIVED, RELEASED, "west"),
    Edge("use twelve", RELEASED, USED, "west"),
)


# At every step try a source withdrawal, a claim on the account and a local
# spend from a fresh handle AND a handle opened before the interruption.
# A successful repair needs *matching* evidence about the command and both
# generations. Knowing only the newest total cannot authorize it.
CHALLENGES = (
    "reopen with only the first write",
    "interrupt repair before the missing write",
    "reopen with both writes but no final acknowledgment",
    "retry repair after a second restart",
    "retry the original command after a lost reply",
    "restart once more and try a competing command",
)
