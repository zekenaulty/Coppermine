"""Independent K3 inputs and answers. Load with runpy.run_path, without importing Trial."""

from typing import NamedTuple

WEST = "Westgate guild"
NORTH = "Northbank guild"
OUTSIDERS = (NORTH, "Fixture registrar", "stranger")
LOT = "ford"
FIRST = tuple(range(12))
LAST = (12, 13, 14, 15)
A = {"key": "A", "units": FIRST}
B = {"key": "B", "units": FIRST}
FINAL = {"key": "C", "units": LAST, "revision": 1}
RETURN = {**FINAL, "access": 3}

# Each row is one actual tile, including which claim benefited whom. Preserve duplicates.
TWELVE = tuple((LOT, WEST, "A", u) for u in FIRST)
SIXTEEN = TWELVE + tuple((LOT, WEST, "C", u) for u in LAST)


class Checkpoint(NamedTuple):
    tiles: tuple
    local: int             # physical image of Westgate's K2 file, even during rewind
    west: str              # K3 view by the original guild
    units: tuple | None    # None: cannot quote any units or space, even zero
    available: int | None
    room: int | None
    demand8: tuple | None  # covered, missing for a NEW request


# The private receipt below and denied outsider views apply to every row.
# Cut at reply for A, then rewind only north, book, west and witness to withdrawn.
STATES = {
    "withdrawn":  Checkpoint((),      16, "ready",  tuple(range(16)), 16,  0, (8, 0)),
    "lost":       Checkpoint(TWELVE,   4, "ready",  LAST,              4, 12, (4, 4)),
    "rewound":    Checkpoint(TWELVE,  16, "sealed", None,           None, None, None),
    "replaced":   Checkpoint(TWELVE,  16, "sealed", None,           None, None, None),
    "suspended":  Checkpoint(TWELVE,  16, "denied", None,           None, None, None),
    "restored":   Checkpoint(TWELVE,  16, "sealed", None,           None, None, None),
    "no-proof-0": Checkpoint((),      16, "sealed", None,           None, None, None),
    "no-proof-A": Checkpoint(TWELVE,  16, "sealed", None,           None, None, None),
    "repaired":   Checkpoint(TWELVE,   4, "ready",  LAST,              4, 12, (4, 4)),
    "revoked":    Checkpoint(TWELVE,   4, "denied", None,           None, None, None),
    "returned":   Checkpoint(TWELVE,   4, "ready",  LAST,              4, 12, (4, 4)),
    "used":       Checkpoint(SIXTEEN,  0, "ready",  (),                0, 16, (0, 8)),
}

RECEIPT = dict(lot=LOT, holder=WEST, received=16, tick=6000, timely=16,
               booked=0, confirmed=0, home=48, stamps=3)


class Probe(NamedTuple):
    before: str
    actor: str
    request: dict
    after: str


# Independent copies. Each negative changes a single binding where possible.
# The last two rows are positive controls on each route back to a usable four.
PROBES = (
    Probe("repaired", WEST, A, "repaired"),
    Probe("repaired", WEST, B, "repaired"),
    Probe("repaired", WEST, {**B, "revision": 1}, "repaired"),
    Probe("repaired", WEST, {**FINAL, "units": (11, 12, 13, 14)}, "repaired"),
    Probe("repaired", WEST, {**FINAL, "revision": 0}, "repaired"),
    Probe("repaired", WEST, {**FINAL, "terminal": 2}, "repaired"),
    Probe("repaired", WEST, {**FINAL, "lot": "other-ford"}, "repaired"),
    Probe("repaired", WEST, {**FINAL, "beneficiary": NORTH}, "repaired"),
    Probe("repaired", WEST, {**FINAL, "key": "A"}, "repaired"),
    Probe("repaired", NORTH, FINAL, "repaired"),
    Probe("repaired", "stranger", FINAL, "repaired"),
    Probe("revoked", WEST, FINAL, "revoked"),
    Probe("returned", WEST, FINAL, "returned"),
    Probe("returned", WEST, {**RETURN, "access": 2}, "returned"),
    Probe("returned", WEST, {**RETURN, "beneficiary": NORTH}, "returned"),
    Probe("used", WEST, RETURN, "used"),
    Probe("used", WEST, {**RETURN, "key": "D", "revision": 2}, "used"),
    Probe("repaired", WEST, FINAL, "used"),
    Probe("returned", WEST, RETURN, "used"),
)

# Parent, single input, child. A valid access restoration needs both a current
# grant and a matching original terminal. No replacement inherits the old lot.
ROUTES = (
    ("withdrawn", "A cut at reply", "lost"),
    ("lost", "rewind four", "rewound"),
    ("rewound", "replace west 1->2", "replaced"),
    ("rewound", "suspend 1->2", "suspended"),
    ("suspended", "restore 2->3", "restored"),
    ("restored", "recover", "returned"),
    ("withdrawn", "withhold evidence", "no-proof-0"),
    ("rewound", "withhold evidence", "no-proof-A"),
    ("no-proof-A", "return matching evidence", "rewound"),
    ("rewound", "recover", "repaired"),
    ("repaired", "suspend 1->2", "revoked"),
    ("revoked", "restore 2->3", "returned"),
)

# Cross every outsider with each state for view, recover, submit A and a
# current claim. Also challenge WEST in these states with no usable authority.
BLOCKED = ("replaced", "suspended", "revoked", "no-proof-0", "no-proof-A")
