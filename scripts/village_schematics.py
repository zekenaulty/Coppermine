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

ROOT = Path(__file__).resolve().parents[1] / "demo/src/main/resources"
DOMAIN = "mycraft"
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
        w, h, d = self.size
        self.fill((0, 0, 0), (w - 1, 0, d - 1), material)
        top = h - 2
        for x, z in ((0, 1), (0, d - 2), (w - 1, 1), (w - 1, d - 2)):
            self.fill((x, 1, z), (x, top - 1, z), "stripped_spruce_log")
        self.fill((0, top, 1), (w - 1, top, d - 2), roof)
        self.at(1, top - 1, 2, "lantern", hanging="true")
        self.at(w - 2, top - 1, d - 3, "lantern", hanging="true")
        self.at(w // 2, 0, 0, "jigsaw", {
            "id": "minecraft:jigsaw", "pool": "minecraft:empty",
            "name": "minecraft:building_entrance", "target": "minecraft:building_entrance",
            "final_state": resource(material), "joint": "aligned",
        }, orientation="north_up")
        return self

    def mill(self, x, y, z):
        self.at(x, y, z, "mycraft:advanced_compact_water_mill",
                {"id": "mycraft:compact_water_mill", "MillOutputRpm": 64}, axis="x")

    def be(self, x, y, z, block, id=None, **props):
        self.at(x, y, z, block, {"id": resource(id or block)}, **props)

    def profession(self, profession, workstation, x=2, z=5):
        self.at(x, 1, z, workstation)
        self.be(x + 1, 1, z + 1, "red_bed", "bed", part="foot", facing="east")
        self.be(x + 2, 1, z + 1, "red_bed", "bed", part="head", facing="east")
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
                "template": f"mycraft:{VERSION}/{self.key}",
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
    p.be(x, top, z, "mycraft:cobble_crucible", facing="south")
    p.be(x, top - 1, z, "hopper", facing="down")
    p.mill(x + 1, top, z)
    p.at(x, top - 2, z, "mycraft:milling_column", {
        "id": "mycraft:milling_column",
        "CopperlineRefiner": {"Endpoint": "gravel"} if crushing else {},
    }, facing="south")
    p.mill(x + 1, top - 2, z)
    p.proofs += [{"at": [x, top, z], "stage": "quarry"}, {"at": [x, top - 2, z], "stage": "milling"}]
    p.be(x, top - 3, z, "hopper", facing="down")
    if crushing:
        p.be(x, top - 4, z, "mycraft:paired_roll_crusher", facing="south", integrated="true")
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
    p.at(x, 5, z, "mycraft:precision_chute", {
        "id": "mycraft:precision_extractor",
        "Policy": {"Amount": 8, "Ghosts": [
            {"Slot": n, "Stack": {"id": f"mycraft:{m}_fines", "count": 1}} for n, m in enumerate(metals)
        ]},
    }, facing="down")
    p.at(x, washer, z, "mycraft:hydraulic_washing_chamber", {
        "id": "mycraft:hydraulic_washing_chamber",
        "CopperlineModule": {"Reservoir": {"Fluid": {"id": "minecraft:water", "amount": 1000}}},
    }, facing="south")
    p.mill(x + 1, washer, z)
    p.be(x, 3, z, "hopper", facing="down")
    p.be(x, 2, z, "mycraft:integrated_kiln", facing="south")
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
            p.at(4, 1, 7, "mycraft:advanced_compact_water_mill",
                 {"id": "mycraft:compact_water_mill", "MillOutputRpm": 64}, axis="z")
    if role:
        p.profession(*role)
    if proof:
        p.proofs.append({"at": [4, 1, 5 if helper else 4], "stage": proof})
    return p


def dictionary():
    fitter = ("mycraft:line_fitter", "mycraft:fitters_vise")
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
        worksite("quarry_station", "Quarry refinery station", "industry", "mycraft:quarry_refinery", role=fitter, proof="refining"),
        worksite("refinery_crew", "Advanced refinery crew hall", "industry", "mycraft:advanced_refinery", "mycraft:artisan_golem", toolsmith, "workshop"),
        worksite("press_shed", "Press crew shed", "industry", "mycraft:project_table", "mycraft:press_golem", armorer, "workshop"),
        worksite("mixer_shed", "Mixer crew shed", "industry", "mycraft:project_table", "mycraft:mixer_golem", toolsmith, "workshop"),
        worksite("gardener_yard", "Gardener crew yard", "agriculture", "mycraft:project_table", "mycraft:gardener_golem", farmer, "garden"),
        worksite("dispatch_post", "Village dispatch post", "logistics", "mycraft:project_table", role=cartographer),
        worksite("freight_yard", "Freight receiving yard", "logistics", "mycraft:freight_station", role=cartographer),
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
    plans[8].at(6, 1, 3, "mycraft:crop_pot")
    plans[8].at(7, 1, 3, "mycraft:tree_pot")
    plans[9].at(4, 1, 4, "mycraft:project_table", {
        "id": "mycraft:project_table",
        "StationModules": [{"id": "mycraft:workshop_coordinator", "count": 1}],
    })
    plans[9].waypoint = [5, 1, 2]
    plans[10].waypoint = [5, 1, 2]
    for x, z in ((3, 3), (4, 3), (5, 3), (3, 4), (5, 4), (3, 5), (5, 5)):
        plans[14].fill((x, 1, z), (x, 2, z), "iron_bars")
    return plans


def outputs():
    plans = dictionary()
    for p in plans:
        yield f"data/mycraft/structure/{VERSION}/{p.key}.nbt", p.structure()
        yield f"assets/mycraft/ponder/{VERSION}/{p.key}.nbt", p.structure(preview=True)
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
    yield f"data/mycraft/structure/{VERSION}/{road.key}.nbt", road.structure()
    entries = []
    for p in plans:
        entry = p.dictionary()
        cells = entry.pop("cells")
        header = json.dumps(entry, ensure_ascii=False, indent=2)[:-2]
        rows = ",\n".join("    " + json.dumps(cell, ensure_ascii=False) for cell in cells)
        entries.append(header + ',\n  "cells": [\n' + rows + "\n  ]\n}")
    body = ",\n".join("\n".join("    " + line for line in entry.splitlines()) for entry in entries)
    yield "data/mycraft/copperline/schematic_dictionary.json", (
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
