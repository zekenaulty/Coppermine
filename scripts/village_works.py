"""Build the Copperline works quarter: large village buildings of the pack's own design. Developer dependencies: nbtlib 2, Pillow.

A works building is a whole production line with a home inside it: one resident who already holds the job, a bed,
a crafting table and the job site. Unlike the retrofitted job houses, these are drawn from a blank lot. Each one is
also an industrial plan: the script writes its cells, its production proofs and its golem drop-off into
works_dictionary.json, so a player can commission a generated building through the village industry board.

Coordinates follow the industry plans: x is the width, z the depth away from the street, y = 0 the floor layer. The
entrance jigsaw sits in the floor layer on the z = 0 face and points north, at the street.

Run from the repository root:  py -3.13 scripts/village_works.py   (add --check to verify without writing)
"""
import argparse
import gzip
import io
import json
import sys
import tempfile
from pathlib import Path

import nbtlib as n
from PIL import Image, ImageDraw

REPO = Path(__file__).resolve().parents[1]
ROOT = REPO / "coppermine/src/main/resources"
PUBLISHED = ROOT  # shared tags are read from the committed resources, also under --check
TESTS = REPO / "coppermine/src/testmod/resources"
FOLDER = "village/works"
WORKS = ("lumber_mill", "dressing_works")


def resource(name):
    return name if ":" in name else "minecraft:" + name


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)


def write_json(path, obj):
    write(path, (json.dumps(obj, indent=2) + "\n").encode())


def item(name, count=1, slot=None, byte_slot=False):
    tag = n.Compound({"id": n.String(resource(name)), "count": n.Int(count)})
    if slot is not None:
        tag["Slot"] = n.Byte(slot) if byte_slot else n.Int(slot)
    return tag


DIRS = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}
ORDINAL = {"down": 0, "up": 1, "north": 2, "south": 3, "west": 4, "east": 5}
# Block states the world rewrites on its own. A plan compares only the block for these.
VOLATILE = {"coppermine:copperline_conduit": None, "minecraft:hopper": {"enabled"}, "minecraft:barrel": {"open"},
            "minecraft:water": None, "minecraft:lava": None}
SIDES = {"north", "south", "east", "west", "waterlogged"}


def volatile(block):
    """The properties a plan leaves alone: those a neighbor, a hand or the weather may change."""
    if block in VOLATILE:
        return VOLATILE[block]
    if block.endswith(("_door", "_trapdoor", "_fence_gate")):
        return {"open", "powered"}
    if block.endswith(("_pane", "_fence")) or block == "minecraft:iron_bars":
        return SIDES
    if block.endswith("_stairs"):
        return {"shape", "waterlogged"}
    if block.endswith(("_slab", "lantern", "lightning_rod", "chain")):
        return {"waterlogged", "powered"}
    if block.endswith("_bed"):
        return {"occupied"}
    if block == "create:chute":
        return {"shape"}
    if block == "minecraft:campfire":
        return {"lit", "signal_fire", "waterlogged"}
    return set()


# Blocks a pane or a fence does not join to its side. Everything else in a works building is a full block.
OPEN = ("air", "water", "lava", "lantern", "torch", "door", "slab", "stairs", "flower_pot", "potted_", "campfire",
        "chain", "lightning_rod", "_bed", "conduit", "hopper", "create:", "coppermine:", "jigsaw", "sapling", "rail")


class Works:
    """A blank lot. Cells outside the size are refused, and nothing is placed twice."""

    def __init__(self, key, title, size):
        self.key, self.title = key, title
        self.size = list(size)
        self.blocks = {}
        self.entities = []
        self.proofs = []
        self.dropoff = None
        self.dynamic = set()  # cells the line itself changes, such as a generator's next block

    def _pos(self, x, y, z):
        assert all(0 <= p < s for p, s in zip((x, y, z), self.size)), (self.key, (x, y, z))
        return x, y, z

    def name(self, x, y, z):
        found = self.blocks.get((x, y, z))
        return found[0] if found else None

    def put(self, x, y, z, block, nbt=None, **props):
        self.blocks[self._pos(x, y, z)] = (resource(block), {k: str(v).lower() if isinstance(v, bool) else str(v)
                                                            for k, v in props.items()}, nbt)

    def fresh(self, x, y, z, block, nbt=None, **props):
        assert self.name(x, y, z) is None, (self.key, (x, y, z), self.name(x, y, z), block)
        self.put(x, y, z, block, nbt, **props)

    def fill(self, a, b, block, **props):
        for x in range(min(a[0], b[0]), max(a[0], b[0]) + 1):
            for y in range(min(a[1], b[1]), max(a[1], b[1]) + 1):
                for z in range(min(a[2], b[2]), max(a[2], b[2]) + 1):
                    self.put(x, y, z, block, **props)

    def clear(self, a, b):
        for x in range(min(a[0], b[0]), max(a[0], b[0]) + 1):
            for y in range(min(a[1], b[1]), max(a[1], b[1]) + 1):
                for z in range(min(a[2], b[2]), max(a[2], b[2]) + 1):
                    self.blocks.pop((x, y, z), None)

    def machine(self, x, y, z, block, **props):
        """A Create block. No saved data: the block makes its own block entity when the chunk loads."""
        self.put(x, y, z, "create:" + block, **props)

    def barrel(self, x, y, z, facing="up", items=()):
        tag = n.Compound({"id": n.String("minecraft:barrel")})
        if items:
            tag["Items"] = n.List[n.Compound]([item(name, count, slot, byte_slot=True) for slot, (name, count) in enumerate(items)])
        self.put(x, y, z, "barrel", tag, facing=facing, open=False)

    def hopper(self, x, y, z, facing):
        self.put(x, y, z, "hopper", n.Compound({"id": n.String("minecraft:hopper")}), facing=facing, enabled=True)

    def conduit(self, x, y, z, closed=(), **faces):
        """A Copperline Conduit. Each keyword is a face, set to a dict of item port settings."""
        ports = n.Compound()
        for face, settings in faces.items():
            port = n.Compound()
            for key, value in settings.items():
                if key in ("Insert", "Extract", "RoundRobin"):
                    port[key] = n.Byte(1 if value else 0)
                elif key == "Priority":
                    port[key] = n.Int(value)
                elif key in ("InsertFilter", "ExtractFilter"):
                    names, deny, limit = value.get("items", ()), value.get("deny", False), value.get("limit", False)
                    f = n.Compound()
                    if deny:
                        f["Deny"] = n.Byte(1)
                    if limit:
                        f["Limit"] = n.Byte(1)
                    f["Items"] = n.List[n.Compound]([item(name, count, slot, byte_slot=True)
                                                     for slot, (name, count) in enumerate(names)])
                    port[key] = f
            ports[face] = port
        tag = n.Compound({"id": n.String("coppermine:copperline_conduit"), "Ports": n.Compound({"item": ports})})
        mask = sum(1 << ORDINAL[face] for face in closed)
        if mask:
            tag["ClosedSides"] = n.Int(mask)
        self.put(x, y, z, "coppermine:copperline_conduit", tag)

    def tree_pot(self, x, y, z, sapling="oak_sapling", meal=16):
        tag = n.Compound({"id": n.String("coppermine:garden_pot"), "Water": n.Int(1000),
                          "Pot": n.Compound({"Size": n.Int(9), "Items": n.List[n.Compound]([
                              item("dirt", 1, 0), item(sapling, 1, 1), item("bone_meal", meal, 2)])})})
        self.put(x, y, z, "coppermine:tree_pot", tag)

    def bed(self, x, y, z, color, facing):
        """Foot at (x, y, z), head one block toward 'facing'."""
        dx, _, dz = DIRS[facing]
        tag = n.Compound({"id": n.String("minecraft:bed")})
        self.put(x, y, z, color + "_bed", tag, part="foot", facing=facing, occupied=False)
        self.put(x + dx, y, z + dz, color + "_bed", tag, part="head", facing=facing, occupied=False)

    def door(self, x, y, z, wood, facing, hinge="left"):
        for half, dy in (("lower", 0), ("upper", 1)):
            self.put(x, y + dy, z, wood + "_door", half=half, facing=facing, hinge=hinge, open=False, powered=False)

    def race(self, x, z, facing, toward, wall="stone_bricks"):
        """A raised millrace: a wheel over a two-cell flume that stands on the floor.

        'facing' turns the wheel's axle. 'toward' runs from the source cell to its one-step spill and must cross the
        axle, so the flow meets the rim. The flume is closed on every side, so the water never moves.
        """
        dx, _, dz = DIRS[toward]
        axle = "x" if facing in ("east", "west") else "z"
        assert axle != ("x" if toward in ("east", "west") else "z"), "flow must cross the axle"
        side = (dz, dx)
        for (cx, cz), level in (((x, z), 0), ((x + dx, z + dz), 1)):
            self.put(cx, 0, cz, wall)
            self.put(cx, 1, cz, "water", level=level)
            for s in (1, -1):
                if self.name(cx + side[0] * s, 1, cz + side[1] * s) is None:
                    self.put(cx + side[0] * s, 1, cz + side[1] * s, wall)
        for cx, cz in ((x - dx, z - dz), (x + 2 * dx, z + 2 * dz)):
            if self.name(cx, 1, cz) is None:
                self.put(cx, 1, cz, wall)
        self.machine(x, 2, z, "water_wheel", facing=facing)

    def stairs(self, x, y, z, block, facing, half="bottom"):
        self.put(x, y, z, block, facing=facing, half=half, shape="straight", waterlogged=False)

    def slab(self, x, y, z, block, half="bottom"):
        self.put(x, y, z, block, type=half, waterlogged=False)

    def lantern(self, x, y, z, hanging=False):
        """A lantern standing on a full block or a fence, or hanging under a full block."""
        support = self.name(x, y + (1 if hanging else -1), z)
        assert support is not None and not any(o in support for o in OPEN), (self.key, (x, y, z), support)
        self.put(x, y, z, "lantern", hanging=hanging, waterlogged=False)

    def joins(self, block, other):
        if other is None:
            return False
        if block.endswith("_fence"):
            return other.endswith("_fence") or not any(o in other for o in OPEN) and not other.endswith(("_pane", "iron_bars"))
        return other.endswith("_pane") or other == "minecraft:iron_bars" or not any(o in other for o in OPEN) \
            and not other.endswith("_fence")

    def connect(self):
        """Join every pane, bar and fence to its neighbors as the world would. Templates keep the shapes they are given."""
        for (x, y, z), (block, props, tag) in list(self.blocks.items()):
            if block.endswith(("_pane", "_fence")) or block == "minecraft:iron_bars":
                for side, (dx, _, dz) in DIRS.items():
                    if side in ("up", "down"):
                        continue
                    props[side] = "true" if self.joins(block, self.name(x + dx, y, z + dz)) else "false"
                props["waterlogged"] = "false"

    def resident(self, x, y, z, profession):
        tag = n.Compound({"id": n.String("minecraft:villager"), "PersistenceRequired": n.Byte(1), "Xp": n.Int(1),
                          "VillagerData": n.Compound({"type": n.String("minecraft:plains"),
                                                      "profession": n.String("coppermine:" + profession),
                                                      "level": n.Int(1)})})
        self.entities.append(n.Compound({"pos": n.List[n.Double]([x + .5, float(y), z + .5]),
                                         "blockPos": n.List[n.Int]([x, y, z]), "nbt": tag}))

    def entrance(self, x, final_state):
        self.put(x, 0, 0, "jigsaw", n.Compound({
            "name": n.String("minecraft:building_entrance"), "target": n.String("minecraft:building_entrance"),
            "pool": n.String("minecraft:village/plains/streets"), "final_state": n.String(resource(final_state)),
            "joint": n.String("aligned")}), orientation="north_up")

    def check(self, site, profession):
        names = [v[0] for v in self.blocks.values()]
        assert names.count(resource(site)) == 1, (self.key, "job site")
        assert names.count("minecraft:crafting_table") == 1, (self.key, "crafting table")
        beds = [v for v in self.blocks.values() if v[0].endswith("_bed")]
        assert sorted(b[1]["part"] for b in beds) == ["foot", "head"], (self.key, "one whole bed")
        entrances = [pos for pos, v in self.blocks.items() if v[0] == "minecraft:jigsaw"]
        assert len(entrances) == 1 and entrances[0][1] == 0 and entrances[0][2] == 0, (self.key, entrances)
        assert [str(e["nbt"]["VillagerData"]["profession"]) for e in self.entities] == ["coppermine:" + profession]
        for proof in self.proofs:
            assert self.name(*proof["at"]) is not None, (self.key, proof)
        if self.dropoff:
            assert self.name(*self.dropoff) == "minecraft:barrel", (self.key, "drop-off barrel")

    def structure(self, preview=False):
        """The template. Every empty cell is written as air, so the building clears the ground it stands in."""
        palette, ids, rows = [], {}, []
        cells = dict(self.blocks)
        for x in range(self.size[0]):
            for y in range(self.size[1]):
                for z in range(self.size[2]):
                    cells.setdefault((x, y, z), ("minecraft:air", {}, None))
        for pos, (block, props, tag) in sorted(cells.items(), key=lambda e: (e[0][1], e[0][0], e[0][2])):
            if preview and block == "minecraft:jigsaw":
                block, props, tag = str(tag["final_state"]), {}, None
            key = (block, tuple(sorted(props.items())))
            if key not in ids:
                ids[key] = len(palette)
                state = n.Compound({"Name": n.String(block)})
                if props:
                    state["Properties"] = n.Compound({k: n.String(v) for k, v in sorted(props.items())})
                palette.append(state)
            row = n.Compound({"pos": n.List[n.Int](pos), "state": n.Int(ids[key])})
            if tag is not None:
                row["nbt"] = tag
            rows.append(row)
        file = n.File({"size": n.List[n.Int](self.size), "entities": n.List[n.Compound]([] if preview else self.entities),
                       "palette": n.List[n.Compound](palette), "blocks": n.List[n.Compound](rows),
                       "DataVersion": n.Int(3955)})
        out = io.BytesIO()
        file.write(out)
        return gzip.compress(out.getvalue(), mtime=0)

    def dictionary(self):
        cells = []
        for pos, (block, props, tag) in sorted(self.blocks.items()):
            if pos in self.dynamic:
                continue
            if block == "minecraft:jigsaw":
                block, props = str(tag["final_state"]), {}
            loose = volatile(block)
            kept = {} if loose is None else {k: v for k, v in props.items() if k not in loose}
            cells.append({"at": list(pos), "block": block, "state": kept})
        return {"id": self.key, "title": self.title, "district": "works", "size": self.size,
                "template": f"coppermine:{FOLDER}/{self.key}", "proof": self.proofs, "dropoff": self.dropoff}, cells


def road():
    """The works road: a three-wide lane from a street doorway to one large building at its head."""
    length = 19
    r = Works("works_road", "Works road", (3, 1, length))
    r.fill((0, 0, 0), (2, 0, length - 1), "dirt_path")
    for x in (0, 2):
        for z in range(0, length, 3):
            r.put(x, 0, z, "gravel")
    r.put(1, 0, 0, "jigsaw", n.Compound({
        "name": n.String("minecraft:street"), "target": n.String("minecraft:street"), "pool": n.String("minecraft:empty"),
        "final_state": n.String("minecraft:dirt_path"), "joint": n.String("aligned")}), orientation="north_up")
    r.put(1, 0, length - 1, "jigsaw", n.Compound({
        "name": n.String("minecraft:building_entrance"), "target": n.String("minecraft:building_entrance"),
        "pool": n.String("minecraft:village/plains/houses"), "final_state": n.String("minecraft:dirt_path"),
        "joint": n.String("aligned")}), orientation="south_up")
    return r


def street():
    """One works street segment: a paved three-wide way outward from a road end, a works doorway on each side."""
    length = 17
    r = Works("works_street", "Works street", (3, 1, length))
    r.fill((0, 0, 0), (2, 0, length - 1), "dirt_path")
    for x in (0, 2):
        for z in range(0, length, 4):
            r.put(x, 0, z, "cobblestone")
    for z, facing in ((0, "north_up"), (length - 1, "south_up")):
        r.put(1, 0, z, "jigsaw", n.Compound({
            "name": n.String("minecraft:street"), "target": n.String("minecraft:street"), "pool": n.String("minecraft:empty"),
            "final_state": n.String("minecraft:dirt_path"), "joint": n.String("aligned")}), orientation=facing)
    for x, facing in ((0, "west_up"), (2, "east_up")):
        r.put(x, 0, length // 2, "jigsaw", n.Compound({
            "name": n.String("minecraft:building_entrance"), "target": n.String("minecraft:building_entrance"),
            "pool": n.String("minecraft:village/plains/houses"), "final_state": n.String("minecraft:dirt_path"),
            "joint": n.String("aligned")}), orientation=facing)
    return r


def lumber_mill():
    """A timber sawmill. A tree pot under the skylight feeds two saw lanes through a conduit: one shaves logs, one planks them.

    The hall is a spruce frame on a cobble plinth with a gable roof. A golem drops bone meal in the barrel by the
    door; a ceiling conduit carries it back to the pot, so the tree keeps growing while the village is supplied.
    """
    w = Works("lumber_mill", "Lumber mill", (13, 13, 22))
    W, H, D = w.size
    F, B = 3, D - 1                                  # front and back walls; the yard is z < F
    # --- Ground: a log yard with a cobbled path, then the hall floor.
    w.fill((0, 0, 0), (W - 1, 0, F - 1), "coarse_dirt")
    w.fill((5, 0, 0), (7, 0, F - 1), "cobblestone")
    w.fill((0, 0, F), (W - 1, 0, D - 1), "cobblestone")
    w.fill((1, 0, 4), (3, 0, 9), "spruce_planks")   # the Sawyer's room
    w.entrance(6, "cobblestone")

    # --- The line. Both saws face up on one axle along x, so a turning saw moves its work north, toward the front.
    # The barker (east) shaves every log. The plank saw (west) cuts shaved logs into planks.
    w.machine(10, 1, 12, "gearbox", axis="y")
    w.machine(9, 1, 12, "mechanical_saw", facing="up", axis_along_first=True, flipped=False)
    w.machine(8, 1, 12, "shaft", axis="x")
    w.machine(7, 1, 12, "shaft", axis="x")
    w.machine(6, 1, 12, "mechanical_saw", facing="up", axis_along_first=True, flipped=False)
    w.hopper(9, 1, 11, "down")                       # catches the barker's shaved logs; it pushes nowhere
    w.hopper(6, 1, 11, "north")                      # catches planks
    w.barrel(8, 1, 10, "north")                      # the shelf of shaved logs
    w.barrel(6, 1, 10, "north")                      # planks
    # Feed conduit behind the saws: it unloads the pot's tray, sends oak logs to the barker and everything else
    # (saplings, sticks, apples) to the by-product barrel.
    logs = {"items": [("oak_log", 1)]}
    w.conduit(7, 1, 13, south={"Insert": True, "InsertFilter": {**logs, "deny": True}})
    w.conduit(8, 1, 13, south={"Extract": True})
    w.conduit(9, 1, 13, north={"Insert": True, "InsertFilter": logs})
    w.tree_pot(8, 1, 14)
    w.barrel(7, 1, 14, "up")                         # by-products
    # Shelf conduit over the axle: it takes shaved logs from the barker's hopper and shares them in turn between
    # the shelf, which it keeps at 32, and the plank saw.
    w.conduit(8, 1, 11, east={"Extract": True},
              north={"Insert": True, "InsertFilter": {"items": [("stripped_oak_log", 32)], "limit": True}})
    w.conduit(8, 2, 11)
    w.conduit(8, 2, 12)
    w.conduit(7, 2, 12)
    w.conduit(6, 2, 12, down={"Insert": True})
    # Bone meal: the golem's barrel inside the door, a conduit up to the ceiling, along it, and down into the pot.
    w.barrel(5, 1, 9, "north")
    w.conduit(5, 2, 9, down={"Extract": True})
    for z in range(9, 16):
        w.conduit(5, 3, z)
    for x in (6, 7, 8):
        w.conduit(x, 3, 15)
    w.conduit(8, 2, 15)
    w.conduit(8, 1, 15, north={"Insert": True, "InsertFilter": {"items": [("bone_meal", 1)]}})
    # Drive: the wheel turns a gearbox above the flume, down to the floor, then forward along x = 10 to the saw row.
    w.race(11, 17, "west", "north")                  # flume (11,1,17)-(11,1,16)
    w.machine(10, 2, 17, "gearbox", axis="z")
    w.machine(10, 1, 17, "gearbox", axis="x")
    for z in range(13, 17):
        w.machine(10, 1, z, "shaft", axis="z")
    w.proofs.append({"at": [6, 1, 12], "stage": "sawing"})
    w.dropoff = [5, 1, 9]

    # --- The frame: a cobble plinth, spruce infill, oak posts and stripped-oak beams.
    def wall(x, z):
        if w.name(x, 1, z) is None:
            w.put(x, 1, z, "cobblestone")
        for y in range(2, 5):
            w.put(x, y, z, "spruce_planks")
    for x in range(W):
        wall(x, F)
        wall(x, B)
    for z in range(F, D):
        wall(0, z)
        wall(W - 1, z)
    for x, z in ((0, F), (4, F), (8, F), (W - 1, F), (0, B), (4, B), (8, B), (W - 1, B), (0, 9), (W - 1, 9), (0, 15), (W - 1, 15)):
        for y in range(1, 5):
            w.put(x, y, z, "oak_log", axis="y")
    for x in range(W):
        w.put(x, 5, F, "stripped_oak_log", axis="x")
        w.put(x, 5, B, "stripped_oak_log", axis="x")
    for z in range(F + 1, B):
        w.put(0, 5, z, "stripped_oak_log", axis="z")
        w.put(W - 1, 5, z, "stripped_oak_log", axis="z")
    for z in (9, 15):                                # tie beams across the hall
        for x in range(1, W - 1):
            w.put(x, 5, z, "stripped_oak_log", axis="x")
    # Doorway, three wide, and windows.
    w.clear((5, 1, F), (7, 3, F))
    for x in (5, 6, 7):
        w.put(x, 4, F, "stripped_oak_log", axis="x")
    windows = [(2, F), (10, F), (6, B), (0, 6), (0, 12), (0, 13), (0, 18), (W - 1, 6), (W - 1, 7),
               (W - 1, 16), (W - 1, 17), (W - 1, 18)]
    for x, z in windows:
        for y in (2, 3):
            w.put(x, y, z, "glass_pane")

    # --- Roof: a spruce gable along the hall, one row over the yard, with a glass skylight over the pot.
    for z in range(F - 1, D):
        for i in range(6):
            w.stairs(i, 6 + i, z, "spruce_stairs", "east")
            w.stairs(W - 1 - i, 6 + i, z, "spruce_stairs", "west")
        w.slab(6, 12, z, "spruce_slab")
    for z in (F, B):                                 # gable ends
        for i in range(6):
            for x in range(i + 1, W - 1 - i):
                w.put(x, 6 + i, z, "spruce_planks")
    for y in (8, 9):
        w.put(6, y, F, "glass_pane")
    for z in range(13, 16):
        for x, y in ((7, 11), (8, 10), (9, 9)):
            w.put(x, y, z, "glass")
    # Chimney over the Sawyer's room.
    for y in range(6, 10):
        w.put(1, y, 4, "cobblestone")
    w.put(1, 10, 4, "campfire", facing="south", lit=True, signal_fire=False, waterlogged=False)

    # --- The Sawyer's room: front left, behind a plank partition, with a storage loft over it.
    for z in range(F + 1, 11):
        for y in range(1, 5):
            w.put(4, y, z, "spruce_planks")
    for x in range(1, 4):
        for y in range(1, 5):
            w.put(x, y, 10, "spruce_planks")
    w.door(4, 1, 6, "spruce", "east")
    w.fill((1, 5, F + 1), (3, 5, 9), "spruce_planks")
    w.bed(1, 1, 8, "brown", "south")
    w.put(1, 1, 5, "crafting_table")
    w.put(2, 1, 5, "coppermine:sawbench")
    w.lantern(1, 2, 5)
    w.put(3, 1, 4, "potted_oak_sapling")
    w.lantern(2, 4, 7, hanging=True)
    w.resident(2, 1, 7, "sawyer")
    for x, z in ((1, 4), (2, 4)):                    # loft stores, above the room
        w.put(x, 6, z + 1, "oak_log", axis="x")
    w.barrel(3, 6, 5, "up")

    # --- Hall stores and light.
    for z in (4, 5, 6):                              # log pile along the east wall
        for y in (1, 2):
            w.put(11, y, z, "oak_log", axis="z")
        w.put(10, 1, z, "oak_log", axis="z")
    w.put(11, 1, 7, "stripped_oak_log", axis="z")
    w.put(10, 1, 8, "stripped_oak_log", axis="y")   # chopping block
    w.lantern(11, 3, 6)
    for x, z in ((6, 9), (10, 9), (3, 15), (6, 15)):
        w.lantern(x, 4, z, hanging=True)
    for x in range(1, 5):                            # back store: stacked logs
        for y in (1, 2):
            w.put(x, y, 19, "oak_log", axis="x")
            w.put(x, y, 20, "oak_log", axis="x")
    for x in (6, 7):
        w.put(x, 1, 20, "stripped_oak_log", axis="x")
    w.lantern(4, 3, 20)
    w.lantern(7, 2, 20)

    # --- Yard: a porch canopy on lamp posts, a log stack and a sapling.
    for x in range(4, 9):
        for z in range(0, F):
            w.put(x, 4, z, "spruce_planks")
    for x in (4, 8):
        for y in (1, 2):
            w.put(x, y, 0, "spruce_fence")
        w.lantern(x, 3, 0)
    for x in (0, 1):
        for z in (0, 1):
            for y in (1, 2):
                w.put(x, y, z, "oak_log", axis="z")
    w.put(11, 1, 0, "potted_oak_sapling")
    w.put(10, 1, 1, "stripped_oak_log", axis="y")

    w.connect()
    w.check("coppermine:sawbench", "sawyer")
    return w


def dressing_works():
    """An ore mill tower and its washing plant under one roof.

    A drill takes cobblestone from a contained generator at the top of the tower. Three millstones grind it down the
    tower: cobblestone to sand, sand to gravel, gravel to iron fines. A conduit under the last millstone sorts the
    product: fines to the wash depot in the fan's splashing stream, flint and coal dust to the by-product barrel, and
    washed iron grain from the depot to the grain barrel.

    The wash hall in front has a low slate roof; the mill keep behind it stands taller, and the tower rises out of the
    keep to a lightning rod. The Ore Dresser lives in the front corner; spoil heaps fill the fenced yard.
    """
    w = Works("dressing_works", "Ore dressing works", (16, 16, 24))
    W, H, D = w.size
    F, K, B = 2, 15, D - 1                           # hall front wall, keep front, back wall
    stone, trim, roof = "stone_bricks", "polished_andesite", "deepslate_tile"
    # --- Ground.
    w.fill((0, 0, 0), (W - 1, 0, F - 1), "gravel")
    w.fill((6, 0, 0), (8, 0, F - 1), "cobblestone")
    w.fill((0, 0, F), (W - 1, 0, D - 1), "polished_andesite")
    w.fill((1, 0, 3), (3, 0, 6), "spruce_planks")   # the Ore Dresser's room
    w.fill((0, 0, K), (4, 0, D - 1), "gravel")      # spoil yard
    w.entrance(7, "cobblestone")

    c, t = 10, 18                                    # the tower's work column
    # Tower masonry around the column, from the floor to the cap. Cells the work needs are cleared below.
    for y in range(1, 9):
        for x in range(c - 1, c + 3):
            for z in range(t - 1, t + 3):
                w.put(x, y, z, stone)
    w.put(c, 7, t + 3, stone)                        # behind the generator's water source
    # Generator at the top: the drill (south of its gearbox) takes the cobblestone that lava and a spill of water
    # make in the cell above the first millstone.
    w.put(c, 7, t, "cobblestone")
    w.dynamic.add((c, 7, t))
    w.put(c + 1, 7, t, "lava", level=0)
    w.put(c, 7, t + 1, "water", level=1)             # spill, over the drain
    w.put(c, 6, t + 1, "water", level=8)             # the drain, closed at the bottom
    w.put(c, 7, t + 2, "water", level=0)
    w.machine(c, 7, t - 1, "mechanical_drill", facing="south")
    # The three millstones, joined by chutes.
    w.machine(c, 6, t, "millstone")
    w.machine(c, 5, t, "chute", facing="down", shape="normal")
    w.machine(c, 4, t, "millstone")
    w.machine(c, 3, t, "chute", facing="down", shape="normal")
    w.machine(c, 2, t, "millstone")
    # Drive column two cells in front of the work column: cogwheels mesh a cogwheel beside each millstone.
    for y in (2, 4, 6):
        w.machine(c, y, t - 1, "cogwheel", axis="y")
        w.machine(c, y, t - 2, "cogwheel", axis="y")
    for y in (3, 5):
        w.put(c, y, t - 1, stone)
        w.machine(c, y, t - 2, "shaft", axis="y")
    w.machine(c, 7, t - 2, "gearbox", axis="x")       # turns the drill
    w.machine(c, 1, t - 2, "gearbox", axis="z")       # takes the line shaft's branch up the column
    w.clear((c, 1, t - 1), (c, 1, t - 1))
    # Line shaft along the east wall at y = 1, from the wheel at the back to the fan at the front.
    w.race(13, 21, "north", "east")                  # flume (13,1,21)-(14,1,21); this way the fan pushes
    w.machine(13, 2, 20, "gearbox", axis="x")
    w.machine(13, 1, 20, "gearbox", axis="x")
    for z in range(13, 20):
        w.machine(13, 1, z, "shaft", axis="z")
    w.machine(13, 1, t - 2, "gearbox", axis="y")      # branch west to the tower
    w.machine(12, 1, t - 2, "shaft", axis="x")
    w.machine(11, 1, t - 2, "shaft", axis="x")
    w.machine(13, 1, 12, "gearbox", axis="y")         # branch west to the fan
    # Washing plant: fan, water, and a depot in the splashing stream.
    w.machine(12, 1, 12, "encased_fan", facing="west")
    w.put(11, 1, 12, "water", level=0)
    w.put(11, 1, 11, stone)
    w.slab(11, 2, 12, "stone_brick_slab")
    w.machine(10, 1, 12, "depot")                    # the stream ends at the depot, so one bay keeps up with the mill
    w.put(9, 1, 12, stone)
    # Sorting conduit from the last millstone to the depot and barrels.
    fines = {"items": [("coppermine:iron_fines", 1)]}
    grain = {"items": [("coppermine:washed_iron_grain", 1)]}
    w.conduit(c, 1, t, up={"Extract": True})
    for z in range(14, t):
        w.conduit(9, 1, z)
    w.conduit(9, 1, t)
    w.conduit(9, 1, 13, west={"Insert": True, "InsertFilter": {"items": [("flint", 1), ("coppermine:coal_dust", 1)]}})
    w.conduit(10, 1, 13, north={"Insert": True, "Extract": True, "InsertFilter": fines, "ExtractFilter": grain},
              east={"Insert": True, "InsertFilter": grain})
    w.barrel(8, 1, 13, "up")                          # flint and coal dust
    w.barrel(11, 1, 13, "up")                         # washed iron grain
    w.proofs += [{"at": [c, 2, t], "stage": "grinding"}, {"at": [10, 1, 12], "stage": "sluicing"}]

    # --- The wash hall: stone on a cobble plinth, andesite pilasters, and a low slab roof with stepped gables.
    def wall(x, z, top):
        if w.name(x, 1, z) is None:
            w.put(x, 1, z, "cobblestone")
        for y in range(2, top + 1):
            if w.name(x, y, z) is None:
                w.put(x, y, z, stone)
    for x in range(W):
        wall(x, F, 5)
    for z in range(F, K):
        wall(0, z, 5)
        wall(W - 1, z, 5)
    for x in range(0, 5):
        wall(x, K - 1, 5)                           # the hall's back wall, beside the yard
    for x, z in ((0, F), (5, F), (9, F), (W - 1, F), (0, 8), (W - 1, 8), (0, K - 1), (4, K - 1)):
        for y in range(1, 6):
            w.put(x, y, z, trim)
    w.clear((6, 1, F), (8, 3, F))                    # doorway
    for x in (6, 7, 8):
        w.put(x, 4, F, trim)
    w.clear((2, 1, K - 1), (2, 2, K - 1))            # to the yard
    for x, z in ((2, F), (11, F), (12, F), (13, F), (0, 4), (0, 10), (0, 11), (W - 1, 5), (W - 1, 6), (W - 1, 10),
                 (W - 1, 11)):
        for y in (2, 3):
            w.put(x, y, z, "glass_pane")
    # Roof rows from z = 1 (over the yard) to the keep, in half steps: bottom slab, top slab, one block up.
    for z in range(1, K):
        r = min(z - 1, K - 1 - z)
        y, half = 6 + r // 2, ("bottom", "top")[r % 2]
        for x in range(W):
            w.slab(x, y, z, roof + "_slab", half)
        if z >= F:                                   # stepped gable parapets
            for x in (0, W - 1):
                for gy in range(6, y + 1):
                    w.put(x, gy, z, stone)
    for x in range(1, W - 1):                        # a stone beam to hang the hall's lights from
        w.put(x, 5, 8, trim)
    for x in (3, 7, 12):
        w.lantern(x, 4, 8, hanging=True)

    # --- The mill keep: taller stone walls, a flat roof with battlements, open to the hall below its front wall.
    for z in range(K, D):
        for x in (5, W - 1):
            wall(x, z, 8)
    for x in range(5, W):
        wall(x, B, 8)
        for y in range(6, 9):
            w.put(x, y, K, stone)
    for x, z in ((5, K), (W - 1, K), (5, B), (W - 1, B)):
        for y in range(1, 9):
            w.put(x, y, z, trim)
    for x, z in ((W - 1, 20), (W - 1, 21), (W - 1, 22), (5, 18), (5, 19), (7, B), (8, B)):
        for y in (3, 4):
            w.put(x, y, z, "glass_pane")
    for x in range(5, W):
        for z in range(K, D):
            w.put(x, 9, z, stone)
    for x in range(5, W):
        for z in (K, B):
            if (x + z) % 2 == 0:
                w.put(x, 10, z, stone)
    for z in range(K, D):
        for x in (5, W - 1):
            if (x + z) % 2 == 0:
                w.put(x, 10, z, stone)
    # The tower above the keep: a lantern room with barred windows, a slate pyramid and a copper lightning rod.
    for y in range(10, 13):
        for x in range(c - 1, c + 3):
            for z in range(t - 1, t + 3):
                if x in (c - 1, c + 2) or z in (t - 1, t + 2):
                    corner = x in (c - 1, c + 2) and z in (t - 1, t + 2)
                    w.put(x, y, z, trim if corner else stone)
    for x, z in ((c, t - 1), (c + 1, t - 1), (c, t + 2), (c + 1, t + 2), (c - 1, t), (c - 1, t + 1), (c + 2, t),
                 (c + 2, t + 1)):
        w.put(x, 11, z, "iron_bars")
    w.lantern(c, 10, t)
    for x in range(c - 1, c + 3):
        for z in range(t - 1, t + 3):
            if z == t - 1:
                w.stairs(x, 13, z, roof + "_stairs", "south")
            elif z == t + 2:
                w.stairs(x, 13, z, roof + "_stairs", "north")
            elif x == c - 1:
                w.stairs(x, 13, z, roof + "_stairs", "east")
            elif x == c + 2:
                w.stairs(x, 13, z, roof + "_stairs", "west")
            else:
                w.put(x, 13, z, roof + "s")
                w.put(x, 14, z, roof + "s")
    w.put(c, 15, t, "lightning_rod", facing="up", powered=False, waterlogged=False)
    # Keep stores and light.
    for x, z in ((6, 16), (7, 16), (6, 17)):
        w.put(x, 1, z, "gravel")
    w.put(6, 2, 16, "gravel")
    for x, z in ((6, 21), (7, 21), (6, 22), (7, 22), (8, 22)):
        w.put(x, 1, z, "cobblestone")
    w.put(6, 2, 22, "cobblestone")
    for x, z in ((7, 18), (13, 16), (12, 22)):
        w.lantern(x, 8, z, hanging=True)

    # --- The Ore Dresser's room: front left, behind a plank partition, under a loft.
    for z in range(F + 1, 8):
        for y in range(1, 5):
            w.put(4, y, z, "spruce_planks")
    for x in range(1, 4):
        for y in range(1, 5):
            w.put(x, y, 7, "spruce_planks")
    w.door(4, 1, 6, "spruce", "east")
    w.fill((1, 5, F + 1), (4, 5, 7), "spruce_planks")
    w.bed(1, 1, 5, "gray", "south")
    w.put(1, 1, 3, "crafting_table")
    w.put(2, 1, 3, "coppermine:dressers_buddle")
    w.lantern(1, 2, 3)
    w.put(3, 1, 3, "potted_fern")
    w.lantern(2, 4, 5, hanging=True)
    w.resident(3, 1, 5, "ore_dresser")

    # --- Spoil yard behind the hall, fenced against the keep.
    for z in range(K, D):
        w.put(0, 1, z, "spruce_fence")
    for x in range(1, 5):
        w.put(x, 1, B, "spruce_fence")
    w.lantern(0, 2, K)
    w.lantern(4, 2, B)
    for x, z, y in ((1, 17, 1), (2, 17, 1), (1, 18, 1), (1, 17, 2), (3, 21, 1), (3, 22, 1), (2, 22, 1), (3, 22, 2)):
        w.put(x, y, z, "gravel" if z < 20 else "cobblestone")

    # --- Front: lamp posts by the door.
    for x in (5, 9):
        w.put(x, 1, 0, "spruce_fence")
        w.lantern(x, 2, 0)

    w.connect()
    w.check("coppermine:dressers_buddle", "ore_dresser")
    return w


def plans():
    return [lumber_mill(), dressing_works()]


def pool():
    return {"fallback": "minecraft:empty", "elements": [
        {"weight": 1, "element": {"element_type": "minecraft:single_pool_element", "location": f"coppermine:{FOLDER}/{key}",
                                  "processors": "coppermine:works", "projection": "rigid"}} for key in WORKS]}


def dictionary(built):
    entries = []
    for w in built:
        entry, cells = w.dictionary()
        header = json.dumps(entry, ensure_ascii=False, indent=2)[:-2]
        rows = ",\n".join("    " + json.dumps(cell, ensure_ascii=False) for cell in cells)
        entries.append(header + ',\n  "cells": [\n' + rows + "\n  ]\n}")
    body = ",\n".join("\n".join("    " + line for line in entry.splitlines()) for entry in entries)
    return ('{\n  "version": 1,\n  "schematics": [\n' + body + "\n  ]\n}\n").encode()


SITES = {
    # site id: (profession, mineable tool, recipe)
    "sawbench": ("sawyer", "axe", {
        "pattern": [" I ", "LLL", "S S"],
        "key": {"I": {"item": "minecraft:iron_ingot"}, "L": {"tag": "minecraft:logs"}, "S": {"item": "minecraft:stick"}}}),
    "dressers_buddle": ("ore_dresser", "pickaxe", {
        "pattern": [" T ", "CWC", "SAS"],
        "key": {"T": {"item": "minecraft:stick"}, "C": {"item": "minecraft:cobblestone"}, "W": {"item": "minecraft:water_bucket"},
                "S": {"item": "minecraft:smooth_stone"}, "A": {"item": "create:andesite_alloy"}}}),
}


def box(parts, a, b, texture, faces=("down", "up", "north", "south", "east", "west"), **per_face):
    parts.append({"from": a, "to": b, "faces": {f: {"texture": "#" + per_face.get(f, texture)} for f in faces}})


def site_models():
    bench = []
    for x in (1, 13):
        for z in (3, 11):
            box(bench, [x, 0, z], [x + 2, 10, z + 2], "leg")
    box(bench, [1, 4, 5], [15, 6, 6], "leg")                       # stretchers
    box(bench, [1, 4, 10], [15, 6, 11], "leg")
    box(bench, [0, 10, 5], [16, 14, 11], "bark", east="ring", west="ring")
    box(bench, [3, 14, 7], [13, 15, 9], "blade")                   # bow saw resting on the log
    box(bench, [3, 15, 7.5], [4, 19, 8.5], "frame")
    box(bench, [12, 15, 7.5], [13, 19, 8.5], "frame")
    box(bench, [3, 19, 7.5], [13, 20, 8.5], "frame")
    buddle = []
    box(buddle, [1, 0, 1], [15, 3, 15], "stone", up="stone_top")
    box(buddle, [1, 3, 1], [15, 8, 2], "rim", up="rim_top")
    box(buddle, [1, 3, 14], [15, 8, 15], "rim", up="rim_top")
    box(buddle, [1, 3, 2], [2, 8, 14], "rim", up="rim_top")
    box(buddle, [14, 3, 2], [15, 8, 14], "rim", up="rim_top")
    box(buddle, [2, 3, 2], [14, 6, 14], "slurry", faces=("up",))
    box(buddle, [7, 3, 7], [9, 13, 9], "post")
    box(buddle, [2, 11, 7.5], [14, 12, 8.5], "sweep")
    box(buddle, [7.5, 11, 2], [8.5, 12, 14], "sweep")
    return {
        "sawbench": ({"leg": "minecraft:block/stripped_oak_log", "bark": "minecraft:block/oak_log",
                      "ring": "minecraft:block/oak_log_top", "blade": "minecraft:block/iron_block",
                      "frame": "minecraft:block/spruce_planks", "particle": "minecraft:block/oak_log"}, bench),
        "dressers_buddle": ({"stone": "minecraft:block/smooth_stone_slab_side", "stone_top": "minecraft:block/smooth_stone",
                             "rim": "minecraft:block/stone_bricks", "rim_top": "minecraft:block/chiseled_stone_bricks",
                             "slurry": "minecraft:block/clay", "post": "minecraft:block/stripped_spruce_log",
                             "sweep": "minecraft:block/spruce_planks", "particle": "minecraft:block/stone_bricks"}, buddle),
    }


def site_outputs():
    models = site_models()
    for site, (profession, tool, recipe) in SITES.items():
        yield ROOT / f"data/coppermine/recipe/{site}.json", {"type": "minecraft:crafting_shaped", "category": "building",
                                                          **recipe, "result": {"id": "coppermine:" + site}}
        yield ROOT / f"data/coppermine/loot_table/blocks/{site}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "entries": [{"type": "minecraft:item", "name": "coppermine:" + site}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]}]}
        yield ROOT / f"assets/coppermine/blockstates/{site}.json", {"variants": {"": {"model": "coppermine:block/" + site}}}
        yield ROOT / f"assets/coppermine/models/item/{site}.json", {"parent": "coppermine:block/" + site}
        textures, parts = models[site]
        yield ROOT / f"assets/coppermine/models/block/{site}.json", {"parent": "minecraft:block/block", "textures": textures,
                                                                  "elements": parts}
    # Shared vanilla tags keep their other entries; the works sites are added once.
    for path, members in (("tags/point_of_interest_type/acquirable_job_site", list(SITES)),
                          ("tags/block/mineable/axe", [s for s, v in SITES.items() if v[1] == "axe"]),
                          ("tags/block/mineable/pickaxe", [s for s, v in SITES.items() if v[1] == "pickaxe"])):
        file = PUBLISHED / ("data/minecraft/" + path + ".json")
        data = json.loads(file.read_text()) if file.exists() else {"replace": False, "values": []}
        for site in members:
            if "coppermine:" + site not in data["values"]:
                data["values"].append("coppermine:" + site)
        yield ROOT / ("data/minecraft/" + path + ".json"), data


def outfits():
    """Profession overlays, painted on the villager robe (jacket) and hat, which cover the body."""
    def sawyer(d):
        d.rectangle((6, 44, 13, 62), fill="#6b4a2b")          # leather apron
        d.rectangle((6, 47, 13, 48), fill="#c9a26b")           # sawdust band
        d.rectangle((7, 52, 12, 56), fill="#4e3520")           # tool pocket
        d.rectangle((8, 51, 8, 57), fill="#b8b8b0")            # folding rule
        d.point((11, 53), fill="#d9c08a")                      # pencil
        for point in ((7, 59), (12, 46), (9, 61)):
            d.point(point, fill="#e6cf9c")                     # sawdust
        d.rectangle((40, 0, 47, 7), fill="#7a2f22")            # red flat cap
        d.rectangle((32, 8, 63, 9), fill="#5c2219")

    def ore_dresser(d):
        d.rectangle((6, 44, 13, 63), fill="#3d4a4f")           # oilskin smock
        d.rectangle((6, 57, 13, 63), fill="#566a72")           # wet hem
        d.rectangle((0, 44, 5, 52), fill="#3d4a4f")
        d.rectangle((14, 44, 19, 52), fill="#3d4a4f")
        d.rectangle((7, 49, 12, 49), fill="#b0743c")           # copper buckle strap
        for point in ((8, 53), (11, 55), (9, 60)):
            d.point(point, fill="#9a9a92")                     # grit
        d.rectangle((40, 0, 47, 7), fill="#5a5e52")            # felt hat
        d.rectangle((32, 8, 63, 10), fill="#3f4238")

    for profession, paint in (("sawyer", sawyer), ("ore_dresser", ore_dresser)):
        for entity in ("villager", "zombie_villager"):
            image = Image.new("RGBA", (64, 64))
            paint(ImageDraw.Draw(image))
            out = io.BytesIO()
            image.save(out, "PNG")
            yield ROOT / f"assets/coppermine/textures/entity/{entity}/profession/{profession}.png", out.getvalue()


def lot(x, y, z):
    """An empty GameTest lot of the given size."""
    file = n.File({"size": n.List[n.Int]([x, y, z]), "entities": n.List[n.Compound]([]), "palette": n.List[n.Compound]([]),
                   "blocks": n.List[n.Compound]([]), "DataVersion": n.Int(3955)})
    out = io.BytesIO()
    file.write(out)
    return gzip.compress(out.getvalue(), mtime=0)


def outputs():
    built = plans()
    for w in built + [road(), street()]:
        yield ROOT / f"data/coppermine/structure/{FOLDER}/{w.key}.nbt", w.structure()
    for w in built:
        yield ROOT / f"assets/coppermine/ponder/{FOLDER}/{w.key}.nbt", w.structure(preview=True)
    yield ROOT / "data/coppermine/copperline/works_dictionary.json", dictionary(built)
    yield ROOT / "data/coppermine/worldgen/template_pool/expedition/v1/works.json", (json.dumps(pool(), indent=2) + "\n").encode()
    # Conduit ports are saved by face, so a turned works building turns them too.
    yield ROOT / "data/coppermine/worldgen/processor_list/works.json", \
        (json.dumps({"processors": [{"processor_type": "coppermine:conduit_turn"}]}, indent=2) + "\n").encode()
    yield TESTS / "data/coppermine/structure/works_lot.nbt", lot(24, 18, 28)
    for w in built:                                  # the industry fact a finished contract records
        yield ROOT / f"data/coppermine/advancement/village_industry/{w.key}.json", \
            (json.dumps({"criteria": {"witnessed": {"trigger": "minecraft:impossible"}}}, indent=2) + "\n").encode()
    for path, obj in site_outputs():
        yield path, (json.dumps(obj, indent=2) + "\n").encode()
    yield from outfits()


def same(path, data):
    if not path.is_file():
        return False
    actual = path.read_bytes()
    if path.suffix == ".nbt":
        return gzip.decompress(actual) == gzip.decompress(data)
    if path.suffix == ".png":
        with Image.open(path) as old, Image.open(io.BytesIO(data)) as new:
            return old.size == new.size and old.convert("RGBA").tobytes() == new.convert("RGBA").tobytes()
    return actual.replace(b"\r\n", b"\n") == data


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Verify committed assets without changing them")
    args = parser.parse_args()
    stale = []
    for path, data in outputs():
        if args.check:
            if not same(path, data):
                stale.append(path)
        elif not same(path, data):
            write(path, data)
    if args.check:
        assert not stale, "Stale generated assets: " + ", ".join(str(p) for p in stale)
        print("Works quarter structures, plans and pool match their authoring source.")
