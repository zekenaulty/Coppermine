"""Finite distance experiment. One saved order, at most three loads in either direction."""

from dataclasses import asdict, dataclass, field
import json
from pathlib import Path
import sqlite3

MINUTE = 1_200
BUDGET = 3
OWNER = "Northbank guild"
RECEIVER = "Westgate guild"


class Refused(ValueError):
    """A rejected command commits nothing."""


@dataclass(frozen=True)
class Plan:
    name: str
    stamps: int = 4
    room: int = 48
    stock: int = 64
    whole_loads: bool = False
    second_order: bool = False
    observed: bool = True  # Availability of the Westgate reading, independent of service.
    use_pass: bool = True
    mason: bool = False
    shifts: int = 0
    recall_at: int | None = None
    # Negative control. Hold back the last leg's receipt until homecoming.
    release: int = 0

    def __post_init__(self):
        if self.recall_at is not None and (type(self.recall_at) is not int or self.recall_at < 0):
            raise ValueError("invalid recall tick")
        if type(self.stock) is not int or not 16 <= self.stock <= 64:
            raise ValueError("keep 16, supply at most 64")
        for n in (self.stamps, self.room, self.shifts, self.release):
            if type(n) is not int or n < 0:
                raise ValueError("nonnegative integer fixture balances required")

    @property
    def departures(self):
        spacing = 30 if self.mason else 10
        return (0, spacing * MINUTE, 2 * spacing * MINUTE)


@dataclass(frozen=True)
class Quote:
    book: str
    revision: int
    order: int
    grant: int
    source: int
    destination: int
    owner: str
    receiver: str
    trip: str
    route: str
    amount: int
    fee: int
    departure: int
    due: int


@dataclass
class Trip:
    paid: Quote
    arrived: int | None = None
    held: str = ""

    @property
    def pending(self):
        return self.arrived is None and not self.held

    @property
    def to_mason(self):
        return self.paid.route == "inbound"


@dataclass
class State:
    plan: Plan
    now: int = 0
    revision: int = 0
    order: int = 1
    grant: int = 1
    source: int = 1
    destination: int = 1
    stopped: str = ""
    home: int = 64
    stamps: int = 0
    stone: int = 0
    bricks: int = 0
    worked: int = 0
    next_shift: int | None = None
    remaining: int = BUDGET
    trips: dict[str, Trip] = field(default_factory=dict)

    @classmethod
    def start(cls, plan):
        return cls(plan, home=plan.stock, stamps=plan.stamps)

    @classmethod
    def decode(cls, data):
        fields = json.loads(data)
        fields["plan"] = Plan(**fields["plan"])
        for key, trip in fields["trips"].items():
            trip["paid"] = Quote(**trip["paid"])
            fields["trips"][key] = Trip(**trip)
        state = cls(**fields)
        state.audit()
        return state

    def encode(self):
        return json.dumps(asdict(self), sort_keys=True)

    @property
    def received(self):
        return sum(t.paid.amount for t in self.trips.values() if not t.to_mason and t.arrived is not None)

    def booked(self, to_mason=False):
        # A pending trip *is* its booking. There is no second balance to forget to release.
        return sum(t.paid.amount for t in self.trips.values() if t.pending and t.to_mason == to_mason)

    @property
    def held(self):
        return sum(t.paid.amount for t in self.trips.values() if t.held)

    def audit(self):
        """Reconstruct each balance from the bounded journal, including intermediate goods."""
        cargo = list(self.trips.values())
        inbound = sum(t.paid.amount for t in cargo if t.to_mason and t.arrived is not None)
        sent = sum(t.paid.amount for t in cargo if t.paid.route == "outbound")
        if (len(cargo) > (6 if self.plan.mason else 3)
                or min(self.stamps, self.stone, self.bricks, self.worked, self.remaining, self.now) < 0
                or self.remaining > BUDGET
                or self.next_shift is not None and (self.stopped or self.stone < 4 or self.worked >= self.plan.shifts)
                or self.home < 16 or self.worked > self.plan.shifts
                or self.stamps + sum(t.paid.fee for t in cargo) != self.plan.stamps
                or self.stone != inbound - 4 * self.worked or self.bricks != 4 * self.worked - sent
                or self.stone + self.bricks + self.booked(True) > 48
                or self.received + self.booked() > self.plan.room
                or self.home + self.stone + self.bricks + self.received + self.held
                + self.booked() + self.booked(True) != self.plan.stock):
            raise ValueError("unbalanced freight book")
        for key, trip in self.trips.items():
            q = trip.paid
            if (q.trip != key or q.book != self.plan.name or q.owner != OWNER or q.receiver != RECEIVER
                    or not 0 < q.amount <= 16 or not 0 <= q.departure <= self.now
                    or q.route not in (("inbound", "outbound") if self.plan.mason else ("ford", "pass"))
                    or q.fee != (2 if q.route == "pass" else 1) or q.due != q.departure + q.fee * 5 * MINUTE
                    or (self.plan.mason or self.plan.whole_loads) and q.amount != 16
                    or (trip.arrived is not None and (trip.held or not self.due(trip) <= trip.arrived <= self.now))
                    or (trip.pending and (self.stopped or q.source != self.source
                        or q.destination != self.destination or q.grant != self.grant or q.order != self.order))):
                raise ValueError("invalid trip or custody")

    def authorize(self, actor):
        if actor != OWNER or self.stopped not in ("", "recall"):
            raise Refused("access denied")

    def quote(self, actor, *, outbound=False, second=False):
        self.authorize(actor)
        if self.stopped:
            raise Refused(self.stopped)
        if outbound:
            if not self.plan.mason or self.bricks < 16:
                raise Refused("no complete brick load")
            goods, route = self.bricks, "outbound"
            slot = sum(t.paid.route == route for t in self.trips.values())
        else:
            if self.now not in self.plan.departures:
                raise Refused("missed departure")
            slot = self.plan.departures.index(self.now)
            goods = self.home - 16
            if self.plan.mason:
                route = "inbound"
            elif 8 * MINUTE <= self.now < 18 * MINUTE:
                if not self.plan.use_pass:
                    raise Refused("ford closed")
                route = "pass"
            else:
                route = "ford"
        key = f"{'return' if outbound else 'load'}-{slot}"
        if second:
            if not self.plan.second_order or self.plan.mason or slot != 0:
                raise Refused("unknown order")
            key = "second-0"
        if key in self.trips:
            raise Refused("duplicate departure")
        if goods <= 0:
            raise Refused("reserve")
        fee = 2 if route == "pass" else 1
        if self.stamps < fee:
            raise Refused("postage")
        room = (48 - self.stone - self.bricks - self.booked(True) if route == "inbound"
                else self.plan.room - self.received - self.booked())
        amount = min(16, goods, room)
        if amount <= 0 or ((self.plan.mason or self.plan.whole_loads) and amount < 16):
            raise Refused("capacity")
        return Quote(self.plan.name, self.revision, self.order, self.grant, self.source, self.destination,
                     actor, RECEIVER, key, route, amount, fee, self.now, self.now + fee * 5 * MINUTE)

    def dispatch(self, actor, offer):
        live = self.quote(actor, outbound=offer.route == "outbound", second=offer.trip == "second-0")
        if live != offer:
            raise Refused("stale quote")
        if live.route == "outbound":
            self.bricks -= live.amount
        else:
            self.home -= live.amount
        self.stamps -= live.fee
        self.trips[live.trip] = Trip(live)

    def stop(self, actor, revision, reason):
        self.authorize(actor)
        if self.stopped or revision != self.revision:
            raise Refused("stale order")
        if reason not in ("recall", "revoked", "replaced", "denied", "disputed", "source replaced",
                          "unsigned", "foreign"):
            raise Refused("unknown stop")
        if reason == "recall" and not any(t.pending for t in self.trips.values()):
            raise Refused("no outstanding custody")
        if reason == "revoked":
            self.grant += 1
        else:
            self.order += 1
        if reason in ("replaced", "unsigned", "foreign"):
            self.destination += 1
        if reason == "source replaced":
            self.source += 1
        self.stopped = reason
        self.next_shift = None
        for trip in self.trips.values():
            if trip.pending:
                trip.held = reason

    def revise(self, actor, revision):
        self.authorize(actor)
        if self.stopped or self.revision != revision or self.trips:
            raise Refused("cannot revise a stale or funded order")
        self.order += 1

    def restore(self, actor, revision):
        # Only the owner may renew a withdrawn grant. Old cargo stays held.
        if actor != OWNER or self.stopped != "revoked" or revision != self.revision:
            raise Refused("cannot renew grant")
        self.grant += 1
        self.stopped = ""

    def receive(self, receiver, paid):
        trip = self.trips.get(paid.trip)
        if receiver != RECEIVER or self.stopped or trip is None or not trip.pending:
            raise Refused("no authorized booking")
        q = trip.paid
        if (q != paid or q.destination != self.destination or q.source != self.source
                or q.grant != self.grant or q.order != self.order or q.receiver != receiver or q.owner != OWNER):
            raise Refused("stale receipt")
        if self.now < self.due(trip) or not self.remaining:
            raise Refused("not due or budget exhausted")
        self.remaining -= 1
        trip.arrived = self.now
        if trip.to_mason:
            self.stone += q.amount
            if self.next_shift is None and self.worked < self.plan.shifts:
                self.next_shift = self.now + 3 * MINUTE

    def due(self, trip):
        return trip.paid.due if trip.to_mason else max(trip.paid.due, self.plan.release)

    def advance(self, tick, *, budget=BUDGET, service=True):
        """Only the synthetic server supplies an absolute advancing tick. Never backdate work."""
        if type(tick) is not int or tick <= self.now or type(budget) is not int or not 0 <= budget <= BUDGET:
            raise Refused("invalid tick or budget")
        self.now, self.remaining = tick, budget
        if not service:
            return  # The fixture may deliver callbacks individually within this same budget.
        jobs = [(self.due(t), key) for key, t in self.trips.items() if t.pending]
        if self.next_shift is not None:
            jobs.append((self.next_shift, "shift"))
        for due, key in sorted(jobs)[:budget]:
            if due > tick:
                break
            if key == "shift":
                self.stone -= 4
                self.bricks += 4
                self.worked += 1
                self.remaining -= 1
                self.next_shift = (tick + 3 * MINUTE if self.stone >= 4 and self.worked < self.plan.shifts
                                   else None)
            else:
                self.receive(RECEIVER, self.trips[key].paid)


class Book:
    """One SQLite row per disposable file. Readers get detached snapshots only."""

    def __init__(self, path: Path, plan: Plan | None = None):
        uri = Path(path).resolve().as_uri()
        mode = "rwc" if plan is not None else "rw"
        self.db = sqlite3.connect(f"{uri}?mode={mode}", uri=True, isolation_level=None)
        if plan is not None:
            try:
                with self.db:
                    self.db.execute("BEGIN IMMEDIATE")
                    # Derive the visibility gate at write time, atomically with the payload.
                    self.db.execute("""
                        CREATE TABLE ledger (
                            id INTEGER PRIMARY KEY CHECK(id=1), payload TEXT NOT NULL,
                            gate TEXT GENERATED ALWAYS AS (
                                CASE
                                    WHEN json_extract(payload, '$.stopped') IN ('replaced', 'source replaced')
                                        THEN 'replaced'
                                    WHEN json_extract(payload, '$.stopped') NOT IN ('', 'recall') THEN 'denied'
                                    WHEN NOT json_extract(payload, '$.plan.observed') THEN 'unknown'
                                    ELSE 'allowed'
                                END
                            ) STORED NOT NULL
                        )
                    """)
                    self.db.execute("INSERT INTO ledger VALUES (1, ?)", (State.start(plan).encode(),))
            except BaseException:
                self.db.close()
                raise

    def close(self):
        self.db.close()

    def snapshot(self):
        # Trusted fixture inspection, never a player-facing read.
        return State.decode(self.db.execute("SELECT payload FROM ledger WHERE id=1").fetchone()[0])

    def inspect(self, actor):
        # Test visibility and return the authorized snapshot in the same read.
        if actor != OWNER:
            raise Refused("access denied")
        gate, data = self.db.execute(
            "SELECT gate, CASE WHEN gate='allowed' THEN payload END FROM ledger WHERE id=1"
        ).fetchone()
        if gate == "denied":
            raise Refused("access denied")
        return gate, State.decode(data) if data is not None else None

    def _commit(self, change, *args, **kwargs):
        self.db.execute("BEGIN IMMEDIATE")
        try:
            state = self.snapshot()
            change(state, *args, **kwargs)
            state.revision += 1
            state.audit()
            self.db.execute("UPDATE ledger SET payload=? WHERE id=1", (state.encode(),))
            self.db.commit()
        except BaseException:
            self.db.rollback()
            raise

    def dispatch(self, actor, offer):
        self._commit(State.dispatch, actor, offer)

    def advance(self, tick, *, budget=BUDGET, service=True):
        self._commit(State.advance, tick, budget=budget, service=service)

    def receive(self, receiver, paid):
        self._commit(State.receive, receiver, paid)

    def stop(self, actor, revision, reason):
        self._commit(State.stop, actor, revision, reason)

    def revise(self, actor, revision):
        self._commit(State.revise, actor, revision)

    def restore(self, actor, revision):
        self._commit(State.restore, actor, revision)
