"""Author Copperline's versioned village, dungeon and machine dictionary.

Usage: python scripts/village_schematics.py [--check]
The same palette and coordinates produce structure NBT, inspection rules and Ponder scenes.
Requires only Python 3.11+. Existing expedition templates are separate inputs.
"""
from __future__ import annotations

import argparse
import gzip
import json
import struct
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / "coppermine/src/main/resources"
DOMAIN = "coppermine"
VERSION = "village/v1"


def nbt(value):
    def string(s):
        data = s.encode("utf-8")
        return struct.pack(">H", len(data)) + data

    def kind(v):
        return {bool: 1, int: 3, float: 6, str: 8, list: 9, dict: 10}[type(v)]

    def payload(v):
        if isinstance(v, bool):
            return bytes([v])
        if isinstance(v, int):
            return struct.pack(">i", v)
        if isinstance(v, float):
            return struct.pack(">d", v)
        if isinstance(v, str):
            return string(v)
        if isinstance(v, list):
            tag = kind(v[0]) if v else 0
            assert all(kind(i) == tag for i in v)
            return bytes([tag]) + struct.pack(">i", len(v)) + b"".join(payload(i) for i in v)
        return b"".join(bytes([kind(i)]) + string(k) + payload(i) for k, i in v.items()) + b"\x00"

    return gzip.compress(b"\x0a\x00\x00" + payload(value), mtime=0)


def resource(id):
    return id if ":" in id else "minecraft:" + id


class Plan:
    def __init__(self, key, title, district, size=(9, 6, 9)):
        self.key = key
        self.title = title
        self.district = district
        self.size = size
        self.parts = {}
        self.proofs = []
        self.entities = []
        self.waypoint = None

    def at(self, x, y, z, block, data=None, **properties):
        pos = x, y, z
        assert all(0 <= p < limit for p, limit in zip(pos, self.size)), (self.key, pos)
        state = {"Name": resource(block)}
        if properties:
            state["Properties"] = properties
        self.parts[pos] = state, data

    def fill(self, first, last, block):
        for y in range(first[1], last[1] + 1):
            for z in range(first[2], last[2] + 1):
                for x in range(first[0], last[0] + 1):
                    self.at(x, y, z, block)

    def shelter(self, material, roof):
        """Build a village workshop around the existing machine coordinates.

        The nine-block lot and its street connector are stable. Tall plants borrow the
        timber frame, plaster panels and steep roof of a plains village house; their
        upper gallery is reachable without walking through the production column.
        Underground rooms use a corbelled masonry vault inside their low envelope.
        """
        w, h, d = self.size
        self.fill((0, 0, 0), (w - 1, 0, d - 1), material)
        if self.district == "dungeon":
            cache = self.key == "dungeon_cache"
            wall = "deepslate_tiles" if cache else "deepslate_bricks"
            trim = "chiseled_polished_blackstone" if cache else "polished_andesite"
            stair = "polished_blackstone_brick_stairs" if cache else "stone_brick_stairs"
            slab = "polished_blackstone_brick_slab" if cache else "stone_brick_slab"

            # Carve a real room when the template is embedded in underground stone.
            # Its established workbench, barrels and cage are fitted afterward.
            self.fill((1, 1, 2), (w - 2, h - 2, d - 3), "air")
            for x in range(w):
                ceiling = min(h - 1, 3 + min(x, w - 1 - x))
                for z in range(1, d - 1):
                    if x in (0, w - 1) or z in (1, d - 2):
                        for y in range(1, ceiling):
                            self.at(x, y, z, trim if x in (0, w - 1) and z in (1, d - 2) else wall)
                    if 3 <= x <= w - 4:
                        self.at(x, ceiling, z, slab, type="top")
                    else:
                        self.at(x, ceiling, z, wall)
                    if x in (1, 2, w - 3, w - 2):
                        self.at(x, ceiling - 1, z, stair, half="top",
                                facing="east" if x < w // 2 else "west")

            # Dressed entries have full-height jambs and a keyed lintel. The cache
            # needs a wider opening to reach its side aisle around the front bench
            # and receiving barrel; its barred cage has a separate rear approach.
            left = 2 if cache else 3
            right = w - 1 - left
            for x in (left - 1, right + 1):
                self.fill((x, 1, 1), (x, 3, 1), trim)
            for x in range(left, right + 1):
                self.fill((x, 1, 1), (x, 2, 1), "air")
                self.at(x, 3, 1, "air")
            self.at(left, 3, 1, stair, half="top", facing="east")
            self.at(right, 3, 1, stair, half="top", facing="west")
            for x in range(left - 1, right + 2):
                self.at(x, 4, 1, trim)
            self.at(w // 2, 4, 1, "chiseled_polished_blackstone" if cache else "chiseled_stone_bricks")
            for x in (1, w - 2):
                self.at(x, 1, 0, "polished_blackstone_brick_wall" if cache else "stone_brick_wall")
                self.at(x, 2, 0, "lantern", hanging="false")
                if not cache:
                    self.at(x, 2, 1, "chiseled_stone_bricks")
            self.at(1, 3, 2, "lantern", hanging="true")
            self.at(w - 2, 3, d - 3, "lantern", hanging="true")

            if cache:
                # The cage opens to the south. Mark the unobstructed left aisle
                # and rear approach instead of suggesting entry through its bars.
                for x, z in ((4, 1), (3, 1), (2, 1), (2, 2), (2, 3), (2, 4),
                             (2, 5), (2, 6), (3, 6), (4, 6), (4, 5)):
                    self.at(x, 0, z, "polished_andesite")
                for x in range(3, 6):
                    for z in range(3, 6):
                        self.at(x, 3, z, slab, type="top")
            else:
                # A masonry packing counter and shallow shelf make this a supply
                # room. They remain against the side wall, clear of both benches.
                for z in (4, 5):
                    self.at(1, 1, z, "polished_andesite")
                    self.at(1, 3, z, slab, type="top")
                for z in range(1, d - 2):
                    self.at(w // 2, 0, z, "smooth_stone")
        else:
            h = max(h, 9)
            self.size = w, h, d
            eave = h - 5
            trim = "stripped_spruce_log" if self.district == "industry" else "stripped_oak_log"
            wall = {"civic": "calcite", "logistics": "oak_planks"}.get(self.district, "white_terracotta")
            roof_kind = {"waxed_cut_copper": "waxed_cut_copper", "glass": "birch",
                         "dark_oak_planks": "dark_oak"}.get(roof, "spruce")

            # Keep the front and rear aisles open. The frame is on the lot edge, not
            # in the footprint of any machine, bed, station or delivery barrel.
            perimeter = {(x, z) for x in range(w) for z in (1, d - 2)}
            perimeter |= {(x, z) for x in (0, w - 1) for z in range(1, d - 1)}
            for x, z in perimeter:
                for y in range(1, eave + 1):
                    post = x in (0, w - 1) and z in (1, d // 2, d - 2)
                    beam = y == eave or y % 4 == 0
                    self.at(x, y, z, trim if post or beam else material if y == 1 else wall,
                            **({"axis": "y" if post else "x" if z in (1, d - 2) else "z"}
                               if post or beam else {}))

            for y in range(2, eave, 4):
                for dy in (0, 1):
                    if y + dy >= eave:
                        continue
                    for x in (0, w - 1):
                        for z in (3, d - 4):
                            self.at(x, y + dy, z, "glass_pane")
                    for z in (1, d - 2):
                        for x in (2, w - 3):
                            self.at(x, y + dy, z, "glass_pane")

            # A true gable with an overhanging eave, a solid framed end and a ridge.
            # Copper roofing identifies the washing tier; the gardener gets glazing.
            middle = w // 2
            for x in range(w):
                roof_y = eave + min(x, w - 1 - x)
                for z in (1, d - 2):
                    for y in range(eave + 1, roof_y):
                        self.at(x, y, z, trim if x == middle else wall,
                                **({"axis": "y"} if x == middle else {}))
                for z in range(d):
                    if x == middle:
                        self.at(x, roof_y, z, roof_kind + "_slab", type="bottom")
                    elif self.district == "agriculture" and x in (2, w - 3) and 2 <= z <= d - 3:
                        self.at(x, roof_y, z, "glass")
                    else:
                        self.at(x, roof_y, z, roof_kind + "_stairs",
                                facing="east" if x < middle else "west", half="bottom")

            # Door state is intentionally not part of inspection: villagers may open
            # their doors without making an otherwise completed building fail.
            for x, z, facing in ((middle, 1, "north"),
                                  (w - 3 if h > 9 else 5, d - 2, "south")):
                for y, half in ((1, "lower"), (2, "upper")):
                    self.at(x, y, z, "spruce_door", facing=facing, half=half, hinge="left")
                self.at(x, 3, z, trim, axis="x")
            if self.district == "logistics":
                # The registered receiving face is north of the barrel at (5,1,2).
                # Delivery golems cannot open doors, so keep a real loading arch
                # between the street and that face instead of walling it in.
                for x in (middle, middle + 1):
                    for y in (1, 2):
                        self.at(x, y, 1, "air")
                    self.at(x, 3, 1, trim, axis="x")
            for x, z in ((1, 2), (w - 2, d - 3)):
                self.at(x, eave, z, "chain", axis="y")
                self.at(x, eave - 1, z, "lantern", hanging="true")
            self.at(1, 1, 0, "lantern", hanging="false")
            self.at(w - 2, 1, 0, "lantern", hanging="false")

            if h > 9:
                for y in range(4, eave, 4):
                    for x in (1, 2):
                        for z in range(2, d - 2):
                            self.at(x, y, z, "spruce_slab", type="top")
                    for z in range(3, d - 2):
                        self.at(2, y + 1, z, "spruce_fence")
                for y in range(1, eave):
                    self.at(1, y, 2, "ladder", facing="east")
        self.at(w // 2, 0, 0, "jigsaw", {
            "id": "minecraft:jigsaw", "pool": "minecraft:empty",
            "name": "minecraft:building_entrance", "target": "minecraft:building_entrance",
            "final_state": resource(material), "joint": "aligned",
        }, orientation="north_up")
        return self

    def mill(self, x, y, z):
        self.at(x, y, z, "coppermine:advanced_compact_water_mill",
                {"id": "coppermine:compact_water_mill", "MillOutputRpm": 64}, axis="x")

    def be(self, x, y, z, block, id=None, **props):
        self.at(x, y, z, block, {"id": resource(id or block)}, **props)

    def profession(self, profession, workstation, x=2, z=5, bed=None):
        self.at(x, 1, z, workstation)
        bx, bz = bed if bed is not None else (x + 1, z + 1)
        self.be(bx, 1, bz, "red_bed", "bed", part="foot", facing="east")
        self.be(bx + 1, 1, bz, "red_bed", "bed", part="head", facing="east")
        self.entities.append({
            "pos": [x + 1.5, 1.0, z - .5], "blockPos": [x + 1, 1, z - 1],
            "nbt": {"id": "minecraft:villager", "PersistenceRequired": True, "Xp": 1,
                    "VillagerData": {"type": "minecraft:plains", "profession": profession, "level": 1}},
        })

    def structure(self, preview=False):
        palette, blocks = [], []
        for pos, (state, tag) in sorted(self.parts.items()):
            if state["Name"] == "minecraft:jigsaw" and preview:
                state, tag = {"Name": tag["final_state"]}, None
            if state not in palette:
                palette.append(state)
            row = {"pos": list(pos), "state": palette.index(state)}
            if tag is not None:
                row["nbt"] = tag
            blocks.append(row)
        return nbt({"size": list(self.size), "palette": palette, "blocks": blocks,
                    "entities": [] if preview else self.entities, "DataVersion": 3955})

    def dictionary(self):
        return {"id": self.key, "title": self.title, "district": self.district, "size": self.size,
                "template": f"coppermine:{VERSION}/{self.key}",
                "cells": [
                    {"at": pos, "block": tag["final_state"] if state["Name"] == "minecraft:jigsaw" else state["Name"],
                     "state": state.get("Properties", {}) if state["Name"] != "minecraft:jigsaw" else {}}
                    for pos, (state, tag) in sorted(self.parts.items())
                ],
                "proof": self.proofs, "dropoff": self.waypoint}


def plant(key, title, crushing, advanced):
    p = Plan(key, title, "industry", (9, 16 if advanced else 12, 9))
    p.shelter("deepslate_bricks", "waxed_cut_copper" if advanced else "spruce_planks")
    x, z = 4, 4
    top = 12 if advanced else 8
    washer = 4
    p.be(x, top, z, "coppermine:cobble_crucible", facing="south")
    p.be(x, top - 1, z, "hopper", facing="down")
    p.mill(x + 1, top, z)
    p.at(x, top - 2, z, "coppermine:milling_column", {
        "id": "coppermine:milling_column",
        "CopperlineRefiner": {"Endpoint": "gravel"} if crushing else {},
    }, facing="south")
    p.mill(x + 1, top - 2, z)
    p.proofs += [{"at": [x, top, z], "stage": "quarry"}, {"at": [x, top - 2, z], "stage": "milling"}]
    p.be(x, top - 3, z, "hopper", facing="down")
    if crushing:
        p.be(x, top - 4, z, "coppermine:paired_roll_crusher", facing="south", integrated="true")
        p.mill(x + 1, top - 4, z)
        p.proofs.append({"at": [x, top - 4, z], "stage": "crushing"})
        p.be(x, top - 5, z, "hopper", facing="down")
    else:
        p.be(x, top - 4, z, "barrel", facing="south")
        if advanced:
            p.be(x, top - 5, z, "hopper", facing="down")
    if not advanced:
        if crushing:
            p.be(x, top - 6, z, "barrel", facing="south")
        return p

    # A side port preserves the gravel circuit's byproducts in the staging barrel.
    # Only matching fines fall through the filter into the water chamber.
    p.be(x, 6, z, "barrel", facing="south")
    metals = ("iron", "copper", "zinc") if crushing else ("iron",)
    p.at(x, 5, z, "coppermine:precision_chute", {
        "id": "coppermine:precision_extractor",
        "Policy": {"Amount": 8, "Ghosts": [
            {"Slot": n, "Stack": {"id": f"coppermine:{m}_fines", "count": 1}} for n, m in enumerate(metals)
        ]},
    }, facing="down")
    p.at(x, washer, z, "coppermine:hydraulic_washing_chamber", {
        "id": "coppermine:hydraulic_washing_chamber",
        "CopperlineModule": {"Reservoir": {"Fluid": {"id": "minecraft:water", "amount": 1000}}},
    }, facing="south")
    p.mill(x + 1, washer, z)
    p.be(x, 3, z, "hopper", facing="down")
    p.be(x, 2, z, "coppermine:integrated_kiln", facing="south")
    p.be(x, 1, z, "hopper", facing="down")
    p.be(x, 0, z, "barrel", facing="south")
    p.be(x - 1, 2, z, "hopper", facing="east")
    p.be(x - 1, 3, z, "barrel", facing="south")
    p.proofs += [{"at": [x, washer, z], "stage": "washing"}, {"at": [x, 2, z], "stage": "smelting"}]
    return p


def worksite(key, title, district, machine, helper=None, role=None, proof=None):
    floor, roof = {"industry": ("deepslate_bricks", "waxed_cut_copper"),
                   "logistics": ("stone_bricks", "spruce_planks"),
                   "agriculture": ("mossy_stone_bricks", "glass"),
                   "civic": ("polished_andesite", "dark_oak_planks"),
                   "dungeon": ("polished_blackstone_bricks", "chiseled_deepslate"),
                   "contraptions": ("cut_copper", "spruce_planks")}[district]
    p = Plan(key, title, district).shelter(floor, roof)
    p.at(4, 1, 4, machine, facing="south") if machine == "barrel" else p.at(4, 1, 4, machine)
    p.be(5, 1, 2, "barrel", facing="south")
    p.be(6, 1, 6, "barrel", facing="south")
    p.at(3, 1, 2, "crafting_table")
    if helper:
        p.at(4, 1, 5, helper, facing="north")
        p.at(5, 1, 4, "create:shaft", axis="x")
        p.mill(6, 1, 4)
        if helper.endswith("_golem"):
            p.at(4, 1, 6, "create:shaft", axis="z")
            p.at(4, 1, 7, "coppermine:advanced_compact_water_mill",
                 {"id": "coppermine:compact_water_mill", "MillOutputRpm": 64}, axis="z")
    if role:
        # The golem's rear axle occupies (4,1,6). Keep its two bed halves by
        # the side wall, clear of that shaft and the rear service doorway.
        p.profession(*role, bed=(1, 6) if helper and helper.endswith("_golem") else None)
    if proof:
        p.proofs.append({"at": [4, 1, 5 if helper else 4], "stage": proof})
    return p


def dictionary():
    fitter = ("coppermine:line_fitter", "coppermine:fitters_vise")
    armorer = ("minecraft:armorer", "blast_furnace")
    toolsmith = ("minecraft:toolsmith", "smithing_table")
    farmer = ("minecraft:farmer", "composter")
    cartographer = ("minecraft:cartographer", "cartography_table")
    mason = ("minecraft:mason", "stonecutter")
    plans = [
        plant("ore_mill", "Cobble feed ore mill", False, False),
        plant("wash_mill", "Wash and kiln mill", False, True),
        plant("ore_crusher", "Cobble feed crushing plant", True, False),
        plant("wash_crusher", "Wash and kiln crushing plant", True, True),
        worksite("quarry_station", "Quarry refinery station", "industry", "coppermine:quarry_refinery", role=fitter, proof="refining"),
        worksite("refinery_crew", "Advanced refinery crew hall", "industry", "coppermine:advanced_refinery", "coppermine:artisan_golem", toolsmith, "workshop"),
        worksite("press_shed", "Press crew shed", "industry", "coppermine:project_table", "coppermine:press_golem", armorer, "workshop"),
        worksite("mixer_shed", "Mixer crew shed", "industry", "coppermine:project_table", "coppermine:mixer_golem", toolsmith, "workshop"),
        worksite("gardener_yard", "Gardener crew yard", "agriculture", "coppermine:project_table", "coppermine:gardener_golem", farmer, "garden"),
        worksite("dispatch_post", "Village dispatch post", "logistics", "coppermine:project_table", role=cartographer),
        worksite("freight_yard", "Freight receiving yard", "logistics", "coppermine:freight_station", role=cartographer),
        worksite("watch_store", "Mason's watch store", "civic", "stonecutter", role=mason),
        worksite("assay_archive", "Assay archive", "civic", "lectern", role=cartographer),
        worksite("dungeon_supply", "Underground supply shelter", "dungeon", "crafting_table"),
        worksite("dungeon_cache", "Dungeon salvage cage", "dungeon", "barrel"),
        worksite("contraption_bench", "Contraption fitting bench", "contraptions", "create:mechanical_crafter"),
        worksite("power_gallery", "Transmission gallery", "contraptions", "create:gearbox"),
    ]
    for plant_plan in plans[:4]:
        plant_plan.profession(*(armorer if "wash_" in plant_plan.key else fitter), x=1, z=5)
    plans[4].mill(5, 1, 4)
    plans[8].at(6, 1, 3, "coppermine:crop_pot")
    plans[8].at(7, 1, 3, "coppermine:tree_pot")
    plans[9].at(4, 1, 4, "coppermine:project_table", {
        "id": "coppermine:project_table",
        "StationModules": [{"id": "coppermine:workshop_coordinator", "count": 1}],
    })
    plans[9].waypoint = [5, 1, 2]
    plans[10].waypoint = [5, 1, 2]
    for x, z in ((3, 3), (4, 3), (5, 3), (3, 4), (5, 4), (3, 5), (5, 5)):
        plans[14].fill((x, 1, z), (x, 2, z), "iron_bars")
    return plans


def outputs():
    plans = dictionary()
    for p in plans:
        yield f"data/coppermine/structure/{VERSION}/{p.key}.nbt", p.structure()
        yield f"assets/coppermine/ponder/{VERSION}/{p.key}.nbt", p.structure(preview=True)
    road = Plan("industrial_road", "Service road", "logistics", (9, 1, 5))
    road.fill((1, 0, 0), (7, 0, 4), "stone_bricks")
    for z, face in ((0, "north_up"), (4, "south_up")):
        road.at(4, 0, z, "jigsaw", {"id":"minecraft:jigsaw", "pool":"minecraft:empty",
            "name":"minecraft:street", "target":"minecraft:street", "final_state":"minecraft:stone_bricks",
            "joint":"aligned"}, orientation=face)
    for x, face in ((0, "west_up"), (8, "east_up")):
        road.at(x, 0, 2, "jigsaw", {"id":"minecraft:jigsaw", "pool":"minecraft:village/plains/houses",
            "name":"minecraft:building_entrance", "target":"minecraft:building_entrance",
            "final_state":"minecraft:stone_bricks", "joint":"aligned"}, orientation=face)
    yield f"data/coppermine/structure/{VERSION}/{road.key}.nbt", road.structure()
    entries = []
    for p in plans:
        entry = p.dictionary()
        cells = entry.pop("cells")
        header = json.dumps(entry, ensure_ascii=False, indent=2)[:-2]
        rows = ",\n".join("    " + json.dumps(cell, ensure_ascii=False) for cell in cells)
        entries.append(header + ',\n  "cells": [\n' + rows + "\n  ]\n}")
    body = ",\n".join("\n".join("    " + line for line in entry.splitlines()) for entry in entries)
    yield "data/coppermine/copperline/schematic_dictionary.json", (
        '{\n  "version": 1,\n  "schematics": [\n' + body + "\n  ]\n}\n").encode()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    for filename, data in outputs():
        path = ROOT / filename
        if args.check:
            actual = path.read_bytes()
            # Compare NBT content, since gzip header metadata can differ across Python builds.
            if path.suffix == ".nbt":
                assert gzip.decompress(actual) == gzip.decompress(data), filename
            else:
                assert actual.replace(b"\r\n", b"\n") == data, filename
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
