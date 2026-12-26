"""End-to-end refinery sensitivity at one shared input contact and one product contact per machine."""

from bench import SPEEDS
from model import Face, Rule, divide


def line(machines, feed, export):
    # No machine timings invented. Max 320 raw per machine per 20 ticks, two ingots per raw.
    # FIFOs and production phases are collapsed into five-tick service opportunities.
    inlet = Face("item", {0: feed}, [Rule(0)])
    outputs = [Face("item", {0: export}, [Rule(0)]) for _ in range(machines)]
    remaining = 1_000_000
    queue = [0] * machines
    out, raw, turns = 0, 0, 0
    windows = []
    for step in range(280):
        if step in (40, 120, 200):
            before = raw, out, sum(queue)
        # Each simulated machine accepts at most 80 raw in a five-tick interval.
        needed = 80 * machines
        charge = inlet.pulse(step, remaining, room={0: (needed, 0)})[0]
        portions, turns = divide(charge, dict.fromkeys(range(machines), 80), turns)
        assert portions.total() == charge and max(portions.values()) <= 80
        remaining -= charge
        raw += charge
        for i, face in enumerate(outputs):
            queue[i] += 2 * portions[i]
            credit = face.pulse(step, queue[i])[0]
            queue[i] -= credit
            out += credit
        assert min(queue) >= 0 and 2 * (1_000_000 - remaining) == sum(queue) + out
        if step in (119, 199, 279):
            windows.append(tuple((a-b)//20 for a,b in zip((raw,out,sum(queue)), before)))
    assert windows[0] == windows[1] == windows[2]
    taken, shipped, backlog = windows[0]
    assert taken == min(machines * 320, feed * 256)
    assert shipped == min(2*taken, machines * export * 256)
    assert backlog == 2*taken - shipped
    return dict(machines=machines, feed_tier=feed, export_tier=export, raw20=taken, produced20=taken*2,
                idle_production20=640*machines - taken*2, shipped20=shipped, backlog20=backlog,
                raw_used=raw, shipped=out, outstanding=sum(queue))


def sensitivity():
    return [line(n, f, e) for n in (1,4) for f in SPEEDS for e in SPEEDS]
