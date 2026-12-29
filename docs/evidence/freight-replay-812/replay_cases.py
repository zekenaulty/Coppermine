"""Independent observations for #812. No dispatch, clock, persistence or runner here."""

from dataclasses import dataclass, replace


@dataclass(frozen=True)
class Lot:
    """One 16-stone record, including terminal records. Keys are logical aliases."""

    key: str
    due: int
    fee: int
    state: str = "outbound"
    rights: str = "Northbank"


@dataclass(frozen=True)
class Frame:
    source: int
    wallet: int
    booked: int
    transit: int
    west: int
    recovery: int
    records: tuple[Lot, ...]
    grant: int = 1

    def stone(self):
        return self.source + self.transit + self.west + self.recovery


@dataclass(frozen=True)
class Step:
    tick: int
    event: str
    expect: Frame


FORD = Lot("a", 6_000, 1)
PASS = Lot("b", 24_000, 2)
CREDIT = replace(FORD, state="received", rights="Westgate")

OPEN = Frame(64, 4, 0, 0, 0, 0, ())
PAID = Frame(48, 3, 16, 16, 0, 0, (FORD,))
RECEIVED = Frame(48, 3, 0, 0, 16, 0, (CREDIT,))
RECALLED = Frame(48, 3, 0, 0, 0, 16, (replace(FORD, state="held"),))
REVOKED = replace(RECALLED, grant=2)
DENIED = replace(OPEN, grant=2)
RESTORED = replace(OPEN, grant=3)
POOR = replace(OPEN, wallet=1)
BOTH = Frame(32, 1, 16, 16, 16, 0, (CREDIT, PASS))
STOP = Frame(32, 1, 0, 0, 16, 16, (CREDIT, replace(PASS, state="held")))

DEPART = (Step(0, "quote a", OPEN), Step(0, "send a", PAID))
RECEIVE = DEPART + (Step(6_000, "due a", RECEIVED),)


def last_load(winner, loser):
    # Serialize the two pre-quoted requests in each server order. Distinct
    # orders each have a slot and plenty of money/room. Only stock is scarce.
    start = replace(OPEN, source=32)
    won = replace(PAID, source=16, records=(replace(FORD, key=winner),))
    end = replace(RECEIVED, source=16, records=(replace(CREDIT, key=winner),))
    return (
        Step(0, "quote a", start), Step(0, "quote c", start),
        Step(0, f"send {winner}", won), Step(0, "restart", won),
        Step(0, f"send {loser}", won), Step(0, f"fresh {loser}", won),
        Step(6_000, f"due {loser}", won), Step(6_000, f"due {winner}", end),
        Step(6_000, "restart", end), Step(6_000, f"due {winner}", end),
    )


# (room, ordered events). Setup is the first quote's frame, reserve 16.
# Tick is the observed advancing clock. Only a due event services that key.
CASES = {
    "lost replies": (48, DEPART + (
        Step(0, "restart", PAID), Step(0, "send a", PAID),
        Step(0, "change payload a", PAID), Step(0, "due c", PAID),
        Step(5_999, "due a", PAID), Step(5_999, "restart", PAID),
        Step(5_999, "visit", PAID), Step(5_999, "restart", PAID),
        Step(6_000, "due a", RECEIVED), Step(6_000, "restart", RECEIVED),
        Step(6_000, "due a", RECEIVED), Step(6_000, "send a", RECEIVED),
        Step(6_000, "recall a", RECEIVED), Step(6_000, "restart", RECEIVED),
    )),
    "late service": (48, DEPART + (
        Step(7_201, "restart", PAID), Step(7_201, "due a", RECEIVED),
        Step(7_201, "restart", RECEIVED), Step(7_201, "due a", RECEIVED),
    )),
    "missed slot": (48, (
        Step(0, "quote a", OPEN), Step(1, "restart", OPEN),
        Step(1, "send a", OPEN), Step(6_000, "due a", OPEN),
    )),
    "stale grant": (48, (
        Step(0, "quote a", OPEN), Step(0, "revoke", DENIED),
        Step(0, "restart", DENIED), Step(0, "fresh c", DENIED),
        Step(0, "restore", RESTORED), Step(0, "restart", RESTORED),
        Step(0, "send a", RESTORED), Step(6_000, "due a", RESTORED),
    )),
    "one stamp for pass": (48, (
        Step(12_000, "quote b", POOR), Step(12_000, "fresh b", POOR),
        Step(12_000, "restart", POOR), Step(24_000, "due b", POOR),
    )),
    "24 room": (24, DEPART + (
        Step(0, "restart", PAID), Step(0, "fresh c", PAID),
        Step(6_000, "due a", RECEIVED), Step(12_000, "fresh b", RECEIVED),
        Step(12_000, "restart", RECEIVED),
    )),
    "recall at 12": (48, RECEIVE + (
        Step(12_000, "fresh b", BOTH), Step(14_400, "restart", BOTH),
        Step(14_400, "recall b", STOP), Step(14_400, "restart", STOP),
        Step(14_400, "recall b", STOP), Step(24_000, "due b", STOP),
        Step(24_000, "restart", STOP), Step(24_000, "send b", STOP),
    )),
    "recall before receipt": (48, DEPART + (
        Step(5_999, "recall a", RECALLED), Step(5_999, "restart", RECALLED),
        Step(6_000, "due a", RECALLED), Step(6_000, "recall a", RECALLED),
    )),
    "revoke": (48, DEPART + (
        Step(5_999, "revoke", REVOKED), Step(5_999, "restart", REVOKED),
        Step(6_000, "due a", REVOKED), Step(6_000, "restart", REVOKED),
        Step(12_000, "fresh b", REVOKED), Step(12_000, "due a", REVOKED),
    )),
    "last a first": (48, last_load("a", "c")),
    "last c first": (48, last_load("c", "a")),
}


def verify(name, observations):
    """Compare a complete sequence of (observed tick, projected Frame) pairs."""
    _, steps = CASES[name]
    for index, (step, observed) in enumerate(zip(steps, observations, strict=True)):
        wanted = (step.tick, step.expect)
        if wanted != observed:
            raise AssertionError(f"{name} [{index}] {step.event}: expected {wanted}, got {observed}")
