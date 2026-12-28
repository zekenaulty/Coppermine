"""Read a stationary bent press from an isolated QA server via English vanilla commands."""
import argparse
import json
import re
from itertools import product
from pathlib import Path

from verify_press import INGOT, PLUG, SHEET, SHORE, digest, require
from rcon import Rcon

PATH = [(10, 7), (10, 8), (10, 9), (11, 9), (12, 9), (12, 10), (12, 11)]


def check_deck(cmd, pose, down):
    blocks = dict.fromkeys(product(range(9, 30), range(-59, -53), range(7, 12)), "air")
    for i, k in product(range(9, 14), range(7, 12)):
        if i != 10 or k < 10:
            blocks[i+pose, -58, k] = "spruce_planks"
    for i, k in PATH:
        blocks[i+pose, -58, k] = "white_concrete"
    blocks[9+pose, -58, 7] = "gold_block"
    blocks[10+pose, -58, 7] = "green_concrete"
    blocks[10+pose, -58, 9] = "waxed_copper_block"
    blocks[12+pose, -58, 11] = "red_concrete"
    for y in range(-57, -54):
        blocks[9+pose, y, 9] = "iron_block"
        blocks[11+pose, y, 10] = "white_wool" if y == -56 else "orange_concrete"
    blocks[10+pose, -56 if down else -55, 9] = "iron_block"
    blocks[9, -60, 7] = blocks[25, -60, 7] = "lodestone"
    for x, y, z in SHORE.values():
        blocks[x, y-1, z] = "stone"
        blocks[x, y, z] = "air"
    checks = [f"if block {x} {y} {z} minecraft:{b}" for (x, y, z), b in blocks.items()]
    for start in range(0, len(checks), 20):
        group = checks[start:start+20]
        if cmd("execute " + " ".join(group)) != "Test passed":
            for clause in group:
                require(cmd("execute " + clause) == "Test passed", f"failed {clause}")
            raise ValueError("partial block response")
    return len(blocks)


def observe(cmd, pose, phase, plug):
    """Input expectations are explicit. The pilot's status never supplies a location or a stack."""
    require(0 <= pose <= 16, "invalid pose")
    require(cmd("execute if entity @a") == "Test passed, count: 1", "expected one player")
    require(cmd("execute if entity @e[type=glow_item_frame]") == "Test passed, count: 4", "expected four trays")
    for kind in ("item", "item_frame"):
        require(cmd(f"execute if entity @e[type={kind}]") == "Test failed", f"unexpected {kind}")

    def read(target, key):
        return cmd(f"data get entity {target} {key}").split("entity data: ")[-1]

    def uuid(target):
        raw = read(target, "UUID")
        require(re.fullmatch(r"\[I;\s*-?\d+(,\s*-?\d+){3}\]", raw), f"missing UUID on {target}")
        return [int(n) for n in raw[3:-1].split(",")]

    ids = {"Owner": uuid("@a[limit=1]")}
    for key in ("Inventory", "EnderItems"):
        require(read("@a[limit=1]", key) == "[]", f"nonempty {key}")
    i, k = PATH[min(pose, len(PATH)-1)]
    tray = (i+pose, -57, k)
    held = {}
    for role, (x, y, z) in {**SHORE, "Carrier": tray}.items():
        target = f"@e[type=glow_item_frame,tag={role},limit=1]"
        ids[role] = uuid(target)
        require(read(target, "Pos") == f"[{x+.5}d, {y+.03125}d, {z+.5}d]", f"wrong {role} position")
        for key, value in dict(Fixed="1b", Facing="1b", TileX=x, TileY=y, TileZ=z).items():
            require(read(target, key) == str(value), f"wrong {role} {key}")
        item = read(target, "Item")
        if item == "Found no elements matching Item":
            held[role] = None
        else:
            require(read(target, "Item.count") == "1", f"wrong {role} quantity")
            held[role] = json.loads(read(target, "Item.id"))
    expected = dict.fromkeys(held)
    if plug:
        expected["Bent"] = PLUG
    if phase == "READY":
        expected["Feed"] = INGOT
    elif phase == "DELIVERED":
        require(not plug, "plug and delivery cannot coexist")
        expected["Bent"] = SHEET
    else:
        expected["Carrier"] = INGOT if phase == "INGOT" else SHEET
    require(held == expected, f"wrong custody {held}")
    cells = check_deck(cmd, pose, phase == "DOWN")
    strokes, deliveries = int(phase in ("DOWN", "PRESSED", "DELIVERED")), int(phase == "DELIVERED")
    status = cmd("execute as @a at @s run walk719 status")
    require(status == f"Deck {pose}/16 | 30 blocks | {pose} steps | stopped | bend | {phase} | "
            f"presses {strokes} deliveries {deliveries}", f"receipt disagrees: {status}")
    return dict(pose=pose, phase=phase, presses=strokes, deliveries=deliveries, holders=held,
                carrier=tray, cells=cells, uuid_sha256=digest(ids))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("server", type=Path)
    parser.add_argument("pose", type=int)
    parser.add_argument("phase", choices=("READY", "INGOT", "DOWN", "PRESSED", "DELIVERED"))
    parser.add_argument("--plug", action="store_true")
    args = parser.parse_args()
    require((args.server / ".mcbotty-disposable").is_file(), "expected disposable server")
    rcon = Rcon.for_server(args.server)
    print(json.dumps(observe(lambda c: rcon.command("execute in minecraft:overworld run " + c).strip(),
                             args.pose, args.phase, args.plug), sort_keys=True))
