"""Conservative walking proof on the actual dry floor. No jumps, mining or swimming assumed."""
from collections import deque
from itertools import product
import json

from .build import GATE, OUTLET, SEAL, build, center
from .contract import validate

START = (3, 15)
PRIZE = (36, 15)
STEPS = ((1, 0), (0, -1), (0, 1), (-1, 0))


def absolute(relative):
    return tuple(a + b for a, b in zip(SEAL, relative, strict=True))


def check(ok, message):
    if not ok:
        raise ValueError(message)


def flood(walkable):
    check(walkable(*START), "Obstructed entrance trigger")
    paths = {START: [START]}
    queue = deque([START])
    while queue:
        x, z = queue.popleft()
        for dx, dz in STEPS:
            p = x+dx, z+dz
            if p not in paths and walkable(*p):
                paths[p] = [*paths[x, z], p]
                queue.append(p)
    return paths


def inspect(plan, t, room):
    graph = validate(plan)

    def block(x, y, z):
        value = t.blocks.get((x, y, z))
        return str(value[0]["Name"]).removeprefix("minecraft:") if value else None

    check(not t.entities and [pos for pos in t.blocks if block(*pos) == "coppermine:survey_vault"] == [SEAL],
          "Expected a single survey vault and no pre-spawned entities")
    check(json.loads(str(t.blocks[SEAL][1]["Schematic"])) == room, "Mismatch in embedded encounter")
    check(absolute(room["outlet"]) == OUTLET and block(*OUTLET) == "waxed_chiseled_copper", "Missing outlet")
    for lamp in room["indicators"]:
        check(block(*absolute(lamp["offset"])) == "redstone_lamp", "Missing indicator")
    check(tuple(absolute(room["gate"][key]) for key in ("min", "max")) == GATE, "Wrong gate anchor")
    bars = set(product(*(range(a, b+1) for a, b in zip(*GATE))))
    check(all(block(*p) == "iron_bars" for p in bars), "Incomplete gate")
    for x, y, z in t.blocks:
        if block(x, y, z) == "water":
            check(all(block(x+dx, y, z+dz) not in (None, "air") for dx, dz in STEPS), "Leaking trough")

    def walk(x, z, opened=False):
        return block(x, 0, z) not in (None, "water", "air") and all(
            (opened and (x, y, z) in bars) or block(x, y, z) == "air" for y in (1, 2))

    closed = flood(walk)
    opened = flood(lambda x, z: walk(x, z, True))
    check((0, 15) in closed, "Sealed west entrance")
    check(PRIZE not in closed and PRIZE in opened, "Treasury bypass or blocked exit")
    check((31, 12) in closed and block(32, 2, 12) == "air", "No Peaceful compass access")
    check((34, 12) in opened, "No access to inner seal")
    locations = {center(c): c for c in graph}
    for (x, z), cell in locations.items():
        check((x, z) in closed, f"Unreachable bay {cell}")
        for dx, dz in ((1, 0), (0, 1)):
            other = locations.get((x+dx*8, z+dz*10))
            if other is None:
                continue
            declared = other in graph[cell]
            for i in range(-3, 4):
                xx, zz = x+dx*4+dz*i, z+dz*5+dx*i
                if declared and abs(i) <= 1:
                    check(walk(xx, zz) and block(xx, 3, zz) == "air", f"Obstructed link {cell}-{other}")
                if not declared:
                    check(not walk(xx, zz), f"Undeclared door {cell}-{other}")

    routes = {}
    for relay, switch in zip(room["inputs"], plan["puzzle"]["controls"], strict=True):
        x, y, z = absolute(relay["offset"])
        check(block(x, y, z) == "waxed_cut_copper" and block(x, y+1, z) == "lever", "Missing lever or support")
        near = [closed[x+dx, z+dz] for dx, dz in STEPS if (x+dx, z+dz) in closed]
        check(near, f"No dry approach to {switch['label']}")
        routes[switch["label"]] = min(near, key=len)
    routes["Seal"] = closed[31, 12]
    guards = 0
    for wave in room["waves"]:
        for actor in wave["guards"]:
            x, y, z = absolute(actor["offset"])
            check((x, z) in closed and y == 1, "Unreachable guard post")
            # The heavy warden is 1.4 wide by 2.7 high. Reserve the same pad for every role.
            check(all(walk(xx, zz) and block(xx, 3, zz) == "air"
                      for xx in range(x-1, x+2) for zz in range(z-1, z+2)),
                  f"Insufficient guard clearance at {actor['name']}")
            guards += 1
    return dict(bays=len(graph), openings=len(plan["links"]), guard_posts=guards, routes=routes,
                locked_before_win=True, exit_steps=len(opened[PRIZE])-1, treasury_route=opened[PRIZE])


def compile_room(plan):
    template, room = build(plan)
    return template, room, inspect(plan, template, room)
