"""Read the stationary trial via vanilla commands. Run between manual steps."""
import argparse
import json
import sys
from itertools import product
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
from rcon import Rcon  # noqa: E402

# Only deliberate interventions. None may stand in for an expected deck member.
CONTROLS = {
    "roof": ((11, -55, 9), "stone"),
    "wall": ((9, -58, 6), "wall_torch[facing=north]"),
    "fifth": ((16, -58, 9), "stone"),
    "return": ((9, -58, 7), "stone"),
    "missing": ((9, -60, 7), "air"),
    "duplicate": ((25, -58, 7), "gold_block"),
}


def observe(cmd, pose, controls):
    """Check the whole swept volume, fixed markers, obstacles and loaded item entities."""
    label = ",".join(controls) or "clear"
    if type(pose) is not int or not 0 <= pose <= 16:
        raise ValueError(f"Invalid pose {pose!r}")
    # Server coordinates from the approved stock drawing, independent of the add-on.
    x = 9 + pose
    payload = {
        (x, -58, 7): "gold_block", (x+1, -58, 7): "oak_log[axis=x]", (x+2, -58, 7): "blue_wool",
        (x, -58, 8): "iron_block", (x+1, -58, 8): "glass", (x+2, -58, 8): "oak_planks",
        (x+1, -58, 9): "iron_block", (x+2, -58, 9): "red_concrete",
        (x, -57, 7): "yellow_concrete", (x+2, -57, 9): "white_wool",
        (x+2, -56, 9): "orange_concrete",
    }
    # Include the gap underneath and the entire roof contact plane.
    route = dict.fromkeys(product(range(9, 28), range(-59, -54), range(7, 10)), "air")
    route.update(payload)
    anchors = {(9, -60, 7): "lodestone", (25, -60, 7): "lodestone"}
    # Surround the entire route with one additional cell on each face.
    expected = dict.fromkeys(product(range(8, 29), range(-60, -53), range(6, 11)), "air")
    expected.update(route)
    expected.update(anchors)
    obstacles = []
    for name in controls:
        pos, block = CONTROLS[name]
        if pos in payload:
            raise ValueError(f"{name} would hide a member at {pos}")
        expected[pos] = block
        obstacles.append([*pos, block])

    # Bound each RCON packet. A failed intermediate condition can return an empty reply.
    # Split only on failure so the original label, coordinates and expected state survive.
    groups = []
    for (i, j, k), block in expected.items():
        clause = f"if block {i} {j} {k} minecraft:{block}"
        if not groups or len(" ".join(groups[-1])) + len(clause) > 1080:
            groups.append([])
        groups[-1].append(clause)

    def check(group):
        reply = cmd("execute " + " ".join(group))
        if reply.strip() == "Test passed":
            return
        if len(group) > 1:
            mid = len(group) // 2
            check(group[:mid])
            check(group[mid:])
        raise AssertionError(f"{label} pose {pose}: {group[0]} [{len(group)} checks] returned {reply!r}")

    for group in groups:
        check(group)
    check(["unless entity @e[type=minecraft:item]"])
    return dict(label=label, pose=pose, ok=True, cells=len(expected),
                payload=sum(expected[p] == block for p, block in payload.items()),
                air=sum(expected[p] == "air" for p in route),
                markers=sum(expected[p] == "lodestone" for p in anchors),
                datums=sum(expected[p] == "gold_block" for p in route),
                extra=obstacles, loose=0, calls=len(groups)+1)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("server", type=Path, help="Marked disposable QA server directory")
    parser.add_argument("pose", type=int, choices=range(17))
    parser.add_argument("--control", choices=CONTROLS, action="append", default=[])
    args = parser.parse_args()
    if not (args.server / ".mcbotty-disposable").is_file():
        parser.error("expected a disposable McBotty server")
    r = Rcon.for_server(args.server)
    try:
        print(json.dumps(observe(r.command, args.pose, args.control)))
    finally:
        r.close()


if __name__ == "__main__":
    main()
