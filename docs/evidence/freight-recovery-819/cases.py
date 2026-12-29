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
WITHDRAWN = Image(48, "collected", 16)
USED = Image(48, "spent", 4)
RECALLED = Image(48, "recalled", 0)
RETURNED = Image(64, "returned", 0)
COHERENT = (HOME, PAID, ARRIVED, WITHDRAWN)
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
    held: int = 0      # inaccessible under original rights


# These rows specify what a trusted observer should see after reconciliation.
# An uncertain image permits zero withdrawals, even if it matches a row by count.
EXPECTED = {
    HOME:     Balance(4,  0,  0, 16,  0, 16,  0,  0,  0),
    PAID:     Balance(3, 16,  0,  0,  0,  0, 16,  0,  0),
    ARRIVED:  Balance(3,  0, 16,  0,  0,  0,  0, 16,  0),
    WITHDRAWN: Balance(3,  0, 16,  0,  0,  0,  0,  0, 16),
    USED:     Balance(3,  0, 16, 12, 12,  0,  0,  0,  4),
    RECALLED: Balance(3,  0,  0, 16,  0,  0,  0,  0,  0, 16),
    RETURNED: Balance(3,  0,  0, 16,  0, 16,  0,  0,  0),
}


class Edge(NamedTuple):
    name: str
    before: Image
    after: Image
    peer: str


# Peer includes its own generation/commitment. Room confirmed at receipt
# differs from booked room even though West's physical count stays zero.
EDGES = (
    Edge("send", HOME, PAID, "north"),
    Edge("arrive", PAID, ARRIVED, "west"),
    Edge("withdraw", ARRIVED, WITHDRAWN, "west"),
    Edge("spend", WITHDRAWN, USED, "west"),
    Edge("recall", PAID, RECALLED, "west"),
    Edge("release", RECALLED, RETURNED, "north"),
)


# Every combination of old/new local files and a retained command witness.
# Count only genuinely different images if a particular slot is byte-identical.
# A fully matching after-image may open even if the caller missed the reply.
FILES = ("north", "book", "west", "witness")
CUTS = tuple(frozenset(k for k, b in zip(FILES, bits) if b)
             for bits in product((False, True), repeat=4))


def total(image):
    """Observe stone, ignoring history and commitments. Deliberately insufficient."""
    row = next(b for i, b in EXPECTED.items() if i.book == image.book)
    return image.north + image.west + row.transit + row.account + row.held + row.spent


def mixed_saves(snapshots):
    """Yield (name, candidate files, permitted state or None) from real whole saves.

    snapshots[Image] maps each FILES name to opaque bytes. Start all snapshots
    from the same lot and branch at PAID for recall. No service code or decoding.
    """
    by_phase = {i.book: i for i in COHERENT}
    for image in K1:
        phase = by_phase[image.book]
        files = dict(snapshots[phase])
        # Change only a disagreeing physical end. Keep its generation intact
        # when the original matrix calls for the same balance.
        if image.north != phase.north:
            files["north"] = snapshots[HOME if image.north == 64 else PAID]["north"]
        if image.west != phase.west:
            files["west"] = snapshots[WITHDRAWN if image.west == 16 else HOME]["west"]
        yield f"K1 {image}", files, phase if phase == image else None

    for edge in EDGES:
        old, new = snapshots[edge.before], snapshots[edge.after]
        for changed in CUTS:
            files = {k: (new if k in changed else old)[k] for k in FILES}
            # A participant may have no change to publish in a given protocol.
            ready = edge.before if files == old else edge.after if files == new else None
            yield f"{edge.name} new={sorted(changed)}", files, ready
