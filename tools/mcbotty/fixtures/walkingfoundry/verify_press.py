"""Check the bent press trial in a stopped McBotty world, independently of the server add-on."""
import argparse
import hashlib
import json
import sys
from itertools import product
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
import world_files  # noqa: E402

INGOT, SHEET, PLUG = "minecraft:copper_ingot", "create:copper_sheet", "minecraft:emerald"
SHORE = {"Feed": (10, -57, 6), "Straight": (22, -57, 12), "Bent": (24, -57, 12)}
STOPS = {"WAIT": (12, "PRESSED"), "DONE": (16, "DELIVERED")}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def packed(x, y, z):
    # Both the origin and the relative member offsets have nonnegative X and Z.
    return (x << 38) | (z << 12) | (y & 4095)


def check_track(world, pose, members, *, dy=0):
    states, blocks = world_files.area(world / "region", (9, -60+dy, 6), (29, -54+dy, 12))
    states = {(x, y-dy, z): state for (x, y, z), state in states.items()}
    require(not blocks, "unexpected block entity on track")
    x = 9 + pose
    route = {(1, 0): "green_concrete", (1, 1): "white_concrete", (1, 2): "waxed_copper_block",
             (2, 2): "white_concrete", (3, 2): "white_concrete", (3, 3): "white_concrete",
             (3, 4): "red_concrete"}
    expected = {(9, -60, 7): "lodestone", (25, -60, 7): "lodestone",
                (x, -58, 7): "gold_block", (x+1, -55, 9): "iron_block", (x+1, -56, 9): "air"}
    for i, _, k in SHORE.values():
        expected[i, -58, k] = "stone"
        expected[i, -57, k] = "air"
    for (dx, dz), block in route.items():
        expected[x+dx, -58, 7+dz] = block
        expected[x+dx, -57, 7+dz] = "air"
    for pos, block in expected.items():
        require(states[pos] == "minecraft:" + block, f"{pos} expected {block}, found {states[pos]}")
    require(list(states.values()).count("minecraft:gold_block") == 1, "ambiguous datum")

    # Recover members from the whole swept volume, including the empty return path and clearance.
    observed = {}
    for i, j, k in product(range(9, 30), range(-59, -53), range(7, 12)):
        state = states[i, j, k]
        if state != "minecraft:air":
            require(x <= i < x+5 and -58 <= j < -54, f"unexpected {state} at {(i, j, k)}")
            observed[packed(i-x, j+58, k-7)] = state
    saved = {entry["Offset"]: world_files.state(entry) for entry in members}
    require(len(saved) == len(members) and observed == saved, "member mismatch or duplicate")
    return observed


def stored_chunks(world):
    """Walk allocated slots in every dimension's block and entity regions, including negative regions."""
    for path in sorted(world.rglob("r.*.*.mca")):
        if path.parent.name not in ("region", "entities"):
            continue
        # Minecraft also creates zero-byte files for probed, unallocated regions.
        if path.stat().st_size == 0:
            continue
        require(path.stat().st_size >= 8192, f"truncated region {path}")
        _, rx, rz = path.stem.split(".")
        with path.open("rb") as f:
            header = f.read(4096)
        require(len(header) == 4096, f"short region header {path}")
        for slot in range(1024):
            if header[4*slot:4*slot+4] == bytes(4):
                continue
            cx, cz = int(rx)*32 + slot % 32, int(rz)*32 + slot // 32
            chunk = world_files.chunk(path.parent, cx, cz)
            require(chunk is not None, f"unreadable chunk {path} slot {slot}")
            yield path.parent, cx, cz, chunk


def count_items(tag, totals):
    # Include dropped stacks, equipment, nested containers and player attachments.
    if isinstance(tag, dict):
        item = tag.get("id")
        if isinstance(item, str) and item in totals:
            count = tag.get("count")
            require(type(count) is int and count > 0, f"invalid {item} stack")
            totals[item] += count
        for value in tag.values():
            count_items(value, totals)
    elif isinstance(tag, list):
        for value in tag:
            count_items(value, totals)


def check_stock(world, ids, pose, waiting, *, dy=0, carrier_z=11):
    players = list((world / "playerdata").glob("*.dat"))
    require(len(players) == 1, "expected one saved player")
    player = world_files.read(players[0])
    require(player["UUID"] == ids["Owner"], "wrong saved player")
    totals = {INGOT: 0, SHEET: 0, PLUG: 0}
    count_items(player, totals)
    positions = {**SHORE, "Carrier": (12+pose, -57, carrier_z)}
    held = {}
    chunks = {"region": 0, "entities": 0}
    for folder, cx, cz, chunk in stored_chunks(world):
        chunks[folder.name] += 1
        if folder.name == "region":
            count_items(chunk.get("block_entities", []), totals)
            continue
        for entity in chunk["Entities"]:
            count_items(entity, totals)
            role = next((r for r in positions if entity.get("UUID") == ids[r]), None)
            if not role and entity["id"] not in ("minecraft:glow_item_frame", "minecraft:item_frame"):
                continue
            require(role and role not in held, "unbound or duplicate frame")
            x, y, z = positions[role]
            y += dy
            require(folder == world / "entities" and (cx, cz) == (x >> 4, z >> 4)
                    and tuple(entity["Tile"+axis] for axis in "XYZ") == (x, y, z)
                    and entity["Pos"] == [x+0.5, y+0.03125, z+0.5], f"wrong {role} location")
            require(entity["id"] == "minecraft:glow_item_frame" and entity.get("Fixed") == 1
                    and entity["Facing"] == 1, f"wrong {role} frame")
            held[role] = entity["Item"]["id"] if "Item" in entity else None
    expected = dict(Feed=None, Straight=None, Bent=PLUG if waiting else SHEET, Carrier=SHEET if waiting else None)
    require(held == expected, f"wrong custody {held}")
    require(totals == {INGOT: 0, SHEET: 1, PLUG: int(waiting)}, f"wrong stock {totals}")
    return dict(holders=held, totals=totals, chunks=chunks, players=len(players))


def digest(data):
    return hashlib.sha256(json.dumps(data, sort_keys=True, separators=(",", ":")).encode()).hexdigest()


def verify(server, stop, previous=None):
    require((server / ".mcbotty-disposable").is_file(), "expected disposable server directory")
    world = server / "world"
    receipt = world_files.read(world / "data/walking_pilot_719.dat")["data"]
    pose, phase = STOPS[stop]
    for key, value in dict(Version=2, Origin=packed(9, -58, 7), Pose=pose, Steps=pose, X=5, Y=4, Z=5).items():
        require(receipt.get(key) == value, f"wrong receipt {key}")
    press = receipt["Press"]
    require(press["Bend"] == 1 and press["Phase"] == phase, "wrong route or phase")
    ids = {"Owner": receipt["Owner"], **{role: press[role] for role in (*SHORE, "Carrier")}}
    require(all(len(uid) == 4 and any(uid) and all(type(n) is int for n in uid) for uid in ids.values())
            and len(set(map(tuple, ids.values()))) == len(ids), "invalid or duplicate UUID")
    members = check_track(world, pose, receipt["Members"])
    row = dict(stop=stop, phase=phase, pose=pose, members=len(members), uuid_sha256=digest(ids),
               deck_sha256=digest(members), **check_stock(world, ids, pose, stop == "WAIT"))
    if previous:
        before = json.loads(previous.read_text(encoding="utf-8"))
        for key in ("uuid_sha256", "deck_sha256"):
            require(row[key] == before[key], f"changed {key}")
    return row


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("server", type=Path)
    parser.add_argument("stop", choices=STOPS)
    parser.add_argument("--previous", type=Path, help="Compare holder and owner UUIDs and deck to an earlier JSON result")
    args = parser.parse_args()
    print(json.dumps(verify(args.server, args.stop, args.previous), sort_keys=True))
