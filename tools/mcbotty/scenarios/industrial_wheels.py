"""#484 / #239: run a native Create crushing line alongside the factory.

Use a fresh, loaded Overworld platform in the disposable QA server. Keep players
and other item drops out of the wheel area. cmd returns one English RCON reply,
wait advances by server ticks. No tick freezes, chunk tickets or background jobs.

    setup(cmd, wait)
    initial = start(cmd, 128)     # save this gated baseline with the run
    # ... sample snap(cmd, initial) while the rest of the factory runs ...
    final = drain(cmd, wait, initial)

Alternatively call stop(cmd) alongside the other lines, let the last batch clear
and call verify(cmd, initial). Never retry a partially completed seed.
"""
import re
from collections import Counter


# All moving parts share chunk (6, 6). The feed enters the controller from
# above. The depot below it drains east, independently of the redstone gate.
WEST, GAP, EAST = "108 101 110", "109 101 110", "110 101 110"
SOURCE, FEED, GATE = "109 102 109", "109 102 110", "109 103 110"
DEPOT, OUTLET, SINK = "109 100 110", "110 100 110", "111 100 110"
POWER = "minecraft:redstone_block"
CONDUIT = "coppermine:copperline_conduit"
SAND, CLAY, GOLD = "minecraft:sand", "minecraft:clay_ball", "coppermine:gold_fines"
MAX_SAND = 13 * 64  # 27 slots cover both products even if every gold roll succeeds.


def _expect(cmd, command, prefix):
    reply = cmd(command)
    if not reply.startswith(prefix):
        raise RuntimeError(f"Wheel line: {command} returned {reply[:200]!r}")
    return reply[len(prefix):].strip()


def _tick(cmd):
    return int(_expect(cmd, "time query gametime", "The time is "))


def _data(cmd, pos, path=""):
    return _expect(cmd, f"data get block {pos} {path}".rstrip(),
                   f"{pos.replace(' ', ', ')} has the following block data: ")


def _put(cmd, pos, block):
    _expect(cmd, f"setblock {pos} {block} keep", "Changed the block")


def _route(cmd, pos, src, dst):
    _put(cmd, pos, CONDUIT)
    ports = ("{item:{" + src + ":{Extract:1b,Insert:0b,Speed:1b},"
             + dst + ":{Insert:1b,Extract:0b}}}")
    _expect(cmd, f"data modify block {pos} Ports set value {ports}", "Modified block data")


def _check_drive(cmd):
    _expect(cmd, f"execute if block {GAP} create:crushing_wheel_controller[facing=down]", "Test passed")
    speeds = [float(_data(cmd, p, "Speed").removesuffix("f")) for p in (WEST, EAST, GAP)]
    if speeds[:2] != [-16, 16] or speeds[2] <= 0:
        raise RuntimeError(f"Expected inward wheels and active controller, got {speeds}")
    return speeds


def _no_drops(cmd):
    _expect(cmd, "execute if entity @e[type=item,x=107,y=99,z=108,dx=4,dy=4,dz=3]", "Test failed")


def setup(cmd, wait):
    """Build once in empty space. Redstone inhibits extraction during staging."""
    _expect(cmd, f"execute if loaded {GAP}", "Test passed")
    _expect(cmd, "execute if block 109 99 110 minecraft:stone", "Test passed")
    _no_drops(cmd)
    for pos in (GAP, WEST, EAST, "108 101 111", "110 101 109", SOURCE, GATE, FEED, DEPOT, SINK, OUTLET):
        _expect(cmd, f"execute if block {pos} minecraft:air", "Test passed")
    _put(cmd, DEPOT, "create:depot")
    for pos in (WEST, EAST):
        _put(cmd, pos, "create:crushing_wheel[axis=z]")
    _put(cmd, "108 101 111", "create:creative_motor[facing=north]")
    _put(cmd, "110 101 109", "create:creative_motor[facing=south]")
    _put(cmd, SOURCE, "minecraft:barrel")
    _put(cmd, GATE, POWER)
    _route(cmd, FEED, "north", "down")
    _put(cmd, SINK, "minecraft:barrel")
    _route(cmd, OUTLET, "west", "east")
    wait(12)
    speeds = _check_drive(cmd)
    return {**snap(cmd), "wheel_rpm": speeds[:2], "controller_speed": speeds[2]}


def _stacks(data, allowed):
    """Count component-free stacks, including held and buffered depot stock."""
    totals = Counter()
    seen = 0
    for entry in re.findall(r"\{([^{}]*)\}", data):
        count = re.search(r"\bcount: (\d+)(?=,|$)", entry)
        item = re.search(r'\bid: "([^"]+)"', entry)
        if count or (item and item[1] in allowed):
            if not count or not item or item[1] not in allowed:
                raise RuntimeError(f"Unexpected wheel stack: {entry[:150]}")
            totals[item[1]] += int(count[1])
            seen += 1
    if (seen != data.count("count:") or not data.endswith(("]", "}"))
            or data.count("{") != data.count("}") or data.count("[") != data.count("]")):
        raise RuntimeError(f"Unrecognized wheel inventory: {data[:150]}")
    return dict(totals)


def _stock(cmd):
    return {
        "source": _stacks(_data(cmd, SOURCE, "Items"), (SAND,)).get(SAND, 0),
        "gap": _stacks(_data(cmd, GAP, "Inventory"), (SAND, CLAY, GOLD)),
        "depot": _stacks(_data(cmd, DEPOT), (CLAY, GOLD)),
        "out": _stacks(_data(cmd, SINK, "Items"), (CLAY, GOLD)),
    }


def snap(cmd, initial=None):
    """Bound sampling races without pausing the other lines. Reads span ticks."""
    tick = _tick(cmd)
    previous = _stock(cmd)
    for _ in range(4):
        state = _stock(cmd)
        if previous == state:
            break
        previous = state
    else:
        raise RuntimeError(f"Wheel stock kept changing during sampling: {previous}")
    _no_drops(cmd)
    products = Counter(state["gap"]) + Counter(state["depot"]) + Counter(state["out"])
    state.update(tick=tick, through_tick=_tick(cmd), clay=products[CLAY], gold_fines=products[GOLD],
                 sand_in_flight=products[SAND])
    if initial is not None:
        # crushing/sand rolls one clay and at most one additional gold fine per
        # sand. The unprocessed controller stack has already left the source.
        paid = initial["source"] - state["source"]
        consumed = paid - state["sand_in_flight"]
        state.update(paid=paid, consumed=consumed)
        if consumed != state["clay"] or state["gold_fines"] > consumed:
            raise RuntimeError(f"Unbalanced wheel line from {initial['source']} sand: {state}")
    return state


def check_progress(before, after):
    """Fines already rolled must survive, including across a restart with sand in the gap."""
    processed = after["consumed"] - before["consumed"]
    if after["paid"] < before["paid"] or not 0 <= after["gold_fines"] - before["gold_fines"] <= processed:
        raise RuntimeError(f"Wheel ledger changed outside the new rolls: {before} -> {after}")


def start(cmd, n):
    """Load exactly n ordinary sand into the isolated barrel, check and release."""
    if type(n) is not int or not 1 <= n <= MAX_SAND:
        raise ValueError(f"Expected 1..{MAX_SAND} sand")
    _expect(cmd, f"execute if block {GATE} {POWER}", "Test passed")
    _expect(cmd, f"execute if block {SOURCE} minecraft:barrel", "Test passed")
    _check_drive(cmd)
    if any(_stock(cmd).values()):
        raise RuntimeError("Expected a fresh empty wheel line")
    for slot, offset in enumerate(range(0, n, 64)):
        count = min(64, n - offset)
        _expect(cmd, f"item replace block {SOURCE} container.{slot} with {SAND} {count}", "Replaced a slot")
    initial = snap(cmd)
    if initial["source"] != n or any(initial[k] for k in ("gap", "depot", "out")):
        raise RuntimeError(f"Gated source did not retain {n} sand: {initial}")
    _expect(cmd, f"execute if block {GATE} {POWER} run setblock {GATE} air", "Changed the block")
    initial["released_by_tick"] = _tick(cmd)
    return initial


def stop(cmd, initial=None):
    """Gate only the feed. A batch already in the controller keeps processing."""
    _expect(cmd, f"execute if block {FEED} {CONDUIT}", "Test passed")
    if not cmd(f"execute if block {GATE} {POWER}").startswith("Test passed"):
        _put(cmd, GATE, POWER)
    return snap(cmd, initial)


def verify(cmd, initial):
    """Require a stopped or exhausted source and every product in the sink."""
    _check_drive(cmd)
    state = snap(cmd, initial)
    if state["source"]:
        _expect(cmd, f"execute if block {GATE} {POWER}", "Test passed")
    if state["gap"] or state["depot"] or not state["consumed"]:
        raise RuntimeError(f"Expected a productive, drained line: {state}")
    return state


def drain(cmd, wait, initial):
    """Stop and allow up to 600 requested ticks for one final batch."""
    stopped = state = stop(cmd, initial)
    for _ in range(15):
        if not state["gap"] and not state["depot"]:
            break
        wait(40)
        state = snap(cmd, initial)
    final = verify(cmd, initial)
    # Only sand still in the controller can roll new fines after gate closure.
    gained = final["gold_fines"] - stopped["gold_fines"]
    if final["source"] != stopped["source"] or not 0 <= gained <= stopped["sand_in_flight"]:
        raise RuntimeError(f"Unexpected movement after gating: {stopped} -> {final}")
    return final
