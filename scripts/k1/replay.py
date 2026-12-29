"""Run the finite fixture. No expected traces, game clocks or save paths are inputs."""

from contextlib import closing
from dataclasses import asdict
import json
from pathlib import Path
from tempfile import TemporaryDirectory

from .book import Book, MINUTE, OWNER, Plan, Refused, State

CROSSING = {
    "pass": Plan("pass"),
    "wait": Plan("wait", use_pass=False),
    "three": Plan("three", stamps=3),
    "room24": Plan("room24", room=24),
    "recall": Plan("recall", recall_at=12 * MINUTE),
}
DEADLINES = {
    "continuous": Plan("continuous", stamps=6, mason=True, shifts=12),
    "late": Plan("late", stamps=6, mason=True, shifts=12, release=90 * MINUTE),
    "ten_shifts": Plan("ten_shifts", stamps=6, mason=True, shifts=10),
    "five_fees": Plan("five_fees", stamps=5, mason=True, shifts=12),
}


def simulate(state, commit, *, visit=None):
    """Drive the same finite schedule against a scratch copy or a persisted fixture."""
    plan = state.plan
    recall = plan.recall_at
    end = (90 if plan.mason else 30) * MINUTE
    stops = []

    def apply(method, *args):
        nonlocal state
        state = commit(state, method, *args)
        state.audit()

    def send(outbound):
        try:
            quote = state.quote(OWNER, outbound=outbound)
        except Refused as err:
            stops.append([state.now, str(err)])
        else:
            apply("dispatch", OWNER, quote)

    while state.now <= end:
        if not state.stopped:
            if state.now == recall and any(t.pending for t in state.trips.values()):
                apply("stop", OWNER, state.revision, "recall")
            elif state.now in plan.departures:
                index = plan.departures.index(state.now)
                if f"load-{index}" not in state.trips:
                    send(False)
            if state.bricks >= 16 and not state.stopped and not any(s[1] == "postage" for s in stops):
                send(True)
        if visit:
            visit()
        if state.now == end:
            break
        # Skip only idle modeled ticks. A late service records the actual tick of receipt.
        events = [end, *plan.departures]
        if recall:
            events.append(recall)
        if state.next_shift is not None:
            events.append(max(state.now + 1, state.next_shift))
        events.extend(max(state.now + 1, state.due(t)) for t in state.trips.values() if t.pending)
        apply("advance", min(t for t in events if t > state.now))
    return state, stops


def shortfall(state, stops, minute, missing):
    plan = state.plan
    if state.stopped:
        reason, remedy = state.stopped, "Resolve custody under the original rights before placing a new order."
    elif plan.release > minute * MINUTE:
        reason, remedy = "late receipt", "Serve the paid arrival when due. A return visit cannot satisfy this deadline."
    elif plan.room < 48:
        reason, remedy = "capacity", f"Make room for {48 - plan.room} more at Westgate before dispatch."
    elif plan.mason and state.stone >= 4 and state.worked == plan.shifts:
        reason, remedy = "shifts", f"Fund {state.stone // 4} more mason shifts before the last departure."
    elif any(reason == "postage" for _, reason in stops):
        reason, remedy = "postage", "Supply one more stamp before the blocked departure."
    elif any(reason == "ford closed" for _, reason in stops):
        reason, remedy = "ford closed", "Survey the pass and budget two stamps for minute 10."
    else:
        reason, remedy = "missed departure", "Reserve another departure. Do not backdate a trip."
    return dict(minute=minute, missing=missing, reason=reason, remedy=remedy)


def report(state, stops):
    deliveries = sorted((t.arrived, t.paid.amount) for t in state.trips.values()
                        if t.arrived is not None and not t.to_mason)
    checkpoints = (25, 55, 85) if state.plan.mason else (30,)
    counts = [sum(n for tick, n in deliveries if tick <= minute * MINUTE) for minute in checkpoints]
    gap = None
    for index, (minute, count) in enumerate(zip(checkpoints, counts), 1):
        need = 16 * index if state.plan.mason else 48
        if count < need:
            gap = shortfall(state, stops, minute, need - count)
            break
    return {
        "receipts": [[tick / MINUTE, n] for tick, n in deliveries],
        "at_deadlines": counts, "shortfall": gap,
        "home": state.home, "spent": state.plan.stamps - state.stamps,
        "stone": state.stone, "bricks": state.bricks, "shifts": state.worked,
        "held": state.held, "west": state.received, "booked": state.booked(),
        "blocked": stops,
        "trips": [asdict(t) for t in sorted(state.trips.values(), key=lambda t: t.paid.departure)],
    }


def forecast(book, actor):
    """Westgate stock now, the paid subset still coming and a conditional final total."""
    gate, current = book.inspect(actor)
    if current is None:
        return {"status": gate}

    def dry_run(state, method, *args):
        getattr(state, method)(*args)
        state.revision += 1
        return state

    projected, stops = simulate(State.decode(current.encode()), dry_run)
    return dict(tick=current.now, confirmed=current.received, expected_paid=current.booked(),
                booked=current.booked(), projected_total=projected.received,
                shortfall=report(projected, stops)["shortfall"])


def run(book, *, visits=False):
    def persist(_, method, *args):
        getattr(book, method)(*args)
        return book.snapshot()

    return report(*simulate(book.snapshot(), persist, visit=(lambda: forecast(book, OWNER)) if visits else None))


def replay():
    with TemporaryDirectory() as root:
        traces = {}
        for group, cases in (("crossing", CROSSING), ("deadlines", DEADLINES)):
            traces[group] = {}
            for name, plan in cases.items():
                with closing(Book(Path(root) / name, plan)) as book:
                    traces[group][name] = run(book)
        return traces


if __name__ == "__main__":
    print(json.dumps(replay(), indent=2, sort_keys=True))
