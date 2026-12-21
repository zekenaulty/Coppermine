"""Compile a reviewed vocabulary of bays, doorways and actors into native Copperline data."""
import json
from dataclasses import dataclass

import nbtlib as n

from expedition_templates import Template
from .contract import CELLS, MOBS, validate

SEAL = (33, 2, 12)
GATE = ((32, 1, 14), (32, 4, 16))
OUTLET = (39, 2, 15)
HEIGHTS = {"low": 6, "vault": 9, "lantern": 11}


@dataclass(frozen=True)
class Kit:
    wall: str
    pier: str
    floor: str
    roof: str
    edge: str
    pane: str
    lamp: str


KITS = {
    "verdigris": Kit("tuff_bricks", "polished_deepslate", "polished_tuff", "dark_prismarine",
                     "waxed_weathered_cut_copper", "cyan_stained_glass", "ochre_froglight"),
    "ivory": Kit("calcite", "polished_diorite", "smooth_stone", "deepslate_tiles",
                 "waxed_exposed_cut_copper", "blue_stained_glass", "sea_lantern"),
    "ember": Kit("polished_blackstone_bricks", "polished_basalt", "deepslate_bricks", "nether_bricks",
                 "red_nether_bricks", "orange_stained_glass", "shroomlight"),
}


def center(cell):
    col, row = CELLS[cell]
    return 4 + col * 8, 5 + row * 10


def offset(x, y, z):
    return [x-SEAL[0], y-SEAL[1], z-SEAL[2]]


def shell(t, cx, cz, bay, k):
    # Each bay owns its interior. Edges are compiled exactly once, after both neighbours are known.
    top = HEIGHTS[bay["roof"]]
    t.fill(cx-3, 1, cz-4, cx+3, top-1, cz+4, "air")
    for x in range(cx-3, cx+4):
        for z in range(cz-4, cz+5):
            a, b = abs(x-cx), abs(z-cz)
            path = "deepslate_tiles" if a == 3 or b == 4 else k.floor
            if a == 2 and b == 3:
                path = "waxed_chiseled_copper"
            t.at(x, 0, z, path)
            # Corbelled roof. Raised lanterns have a second band of glazed clerestory windows.
            ring = max(a, b-1)
            y = top - max(0, ring-1)
            if bay["roof"] == "lantern" and ring == 1:
                t.at(x, y-1, z, k.pane)
            t.at(x, y, z, k.edge if ring == 2 else k.roof)
            if b in (3, 4) and a == 3:
                t.fill(x, 1, z, x, y-1, z, k.pier)
                t.at(x, 2, z, k.edge)
                t.at(x, y-1, z, k.lamp)
            if ring == 1 and bay["roof"] == "lantern":
                t.at(x, y+1, z, "waxed_cut_copper_slab", type="bottom")
    for dz in (-3, 3):
        t.fill(cx-2, top-2, cz+dz, cx+2, top-2, cz+dz, k.pier)
        t.at(cx, top-2, cz+dz, k.lamp)


def edge(t, one, two, cells, graph, k):
    x, z = center(one)
    vx, vz = two
    other = next((c for c in cells if center(c) == (x+8*vx, z+10*vz)), None)
    entrance = one == "A2" and vx == -1
    gate = {one, other} == {"D2", "E2"}
    joined = entrance or gate or other in graph.get(one, ())
    heights = [HEIGHTS[cells[c]["roof"]] for c in (one, other) if c]
    top = max(5, max(heights) - 2)
    radius = 5 if vx else 4
    for i in range(1-radius, radius):
        xx, zz = x + 4*vx + i*vz, z + 5*vz + i*vx
        a = abs(i)
        t.at(xx, 0, zz, "waxed_cut_copper" if joined and a <= 2 else k.pier)
        for y in range(1, top+1):
            block = k.wall
            if a == radius-1:
                block = k.edge if y in (2, top-1) else k.pier
            elif y == top:
                block = k.roof
            elif not other and a == 2:
                block = k.lamp if y == 3 else k.pane if y > 1 else k.pier
            if joined:
                if gate:
                    if a <= 1 and y <= 4:
                        block = "iron_bars"
                    elif a == 2:
                        block = k.edge
                elif a <= 2 and y <= 3 + (a < 2):
                    block = "air"
                elif y == 4 + (a < 2) and a <= 2:
                    block = "waxed_cut_copper"
                elif a == 3 and y == 3:
                    block = k.lamp
            t.at(xx, y, zz, block)
        if not other and a == 0 and not entrance:
            t.at(xx, top-1, zz, "waxed_chiseled_copper")


def dress(t, x, z, feature, h, k):
    # Keep a three-wide cross and the central spawn plinth dry. The southwest post belongs to a relay.
    t.at(x, 0, z, "waxed_chiseled_copper")
    if feature == "bell":
        t.fill(x-2, h-1, z, x+2, h-1, z, "stripped_dark_oak_log", axis="x")
        t.at(x, h-2, z, "chain")
        skirt = max(4, h-4)
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                t.at(x+dx, skirt, z+dz, "waxed_cut_copper_slab", type="top")
        t.at(x, skirt+1, z, "waxed_cut_copper")
        t.at(x, skirt, z, "raw_iron_block")
        if skirt >= 5:
            t.at(x, skirt-1, z, k.lamp)
    for dx, dz in ((2,-2), (-2,-2), (2,2)):
        xx, zz = x+dx, z+dz
        if (xx, zz) == (30, 13):
            continue  # Keep the compass sightline and its approach clear of props and water.
        if feature == "columns":
            t.fill(xx, 1, zz, xx, h-1, zz, k.pier)
            t.at(xx, 2, zz, k.edge)
            t.at(xx, h-2, zz, k.lamp)
        elif feature == "stacks":
            t.fill(xx, 1, zz, xx, 2 if dx == 2 else 1, zz, "waxed_cut_copper")
            t.at(xx, 1, zz+1, "stripped_spruce_log", axis="x")
        elif feature == "pool":
            # Water on layer 0 would leak in an elevated rehearsal. Use a sealed, raised trough.
            t.at(xx, 1, zz, "water")
            for ux, uz in ((1,0),(-1,0),(0,1),(0,-1)):
                t.at(xx+ux, 1, zz+uz, k.edge)
            t.at(xx, 0, zz, "sea_lantern")
        elif feature == "forge":
            t.at(xx, 1, zz, "shroomlight")
            t.at(xx, 2, zz, "waxed_copper_grate")
            t.fill(xx, 3, zz, xx, h-1, zz, "polished_basalt")
            t.at(xx, 1, zz+1, "polished_blackstone_bricks")


def circuits(t, plan, k):
    logic = plan["puzzle"]
    inputs, lamps = [], []
    labels = []
    for i, switch in enumerate(logic["controls"], 1):
        x, z = center(switch["cell"])
        x, z = x-2, z+2
        key = f"relay_{i}"
        t.at(x, 1, z, "waxed_cut_copper")
        t.at(x, 2, z, "lever", face="floor", facing="north", powered="false")
        quiet = logic["rule"] == "quiet_last" and i == len(logic["controls"])
        t.sign(x, 1, z-1, [switch["label"], "Leave off" if quiet else "Raise lever"], facing="north")
        t.at(x, 1, z+1, "redstone_lamp", lit="false")
        inputs.append(dict(id=key, offset=offset(x, 1, z)))
        lamps.append(dict(offset=offset(x, 1, z+1), signal=key))
        labels.append(switch["label"])

    # The two plates flank the foyer's central aisle, facing arrivals from the west.
    rule = logic["rule"]
    header = {"all":"RAISE ALL", "sequence":"IN ORDER", "quiet_last":"LAST STAYS OFF"}[rule]
    for z, lines in ((12, [header, *labels]), (18, logic["inscription"])):
        t.fill(6, 1, z, 6, 3, z, k.pier)
        t.at(6, 3, z, k.lamp)
        t.sign(5, 2, z, lines, facing="west")
    keys = [v["id"] for v in inputs]
    nodes = []
    if rule == "quiet_last":
        nodes.append(dict(id="silence", op="not", inputs=[keys[-1]]))
        keys[-1] = "silence"
    nodes.append(dict(id="restored", op="sequence" if rule == "sequence" else "and", inputs=keys))
    t.at(32, 5, 15, "redstone_lamp", lit="false")
    lamps.append(dict(offset=offset(32, 5, 15), signal="restored"))
    return inputs, nodes, lamps


def treasury(t, k):
    t.fill(32, 1, 14, 32, 4, 16, "iron_bars")
    t.fill(32, 5, 13, 32, 5, 17, k.edge)
    # On Peaceful the compass must reach the seal before the gate has opened.
    t.at(32, 2, 12, "air")
    t.at(32, 1, 12, k.pier)
    t.at(32, 3, 12, k.lamp)
    t.at(33, 1, 12, k.edge)
    t.at(33, 3, 12, "air")
    t.at(31, 1, 12, "air")
    t.at(31, 2, 12, "air")
    t.at(31, 3, 12, "air")
    t.at(31, 1, 13, "air")
    t.at(31, 2, 13, "air")
    t.at(31, 3, 13, "air")
    t.sign(31, 3, 12, ["PEACEFUL", "Show compass", "through slit"], facing="west")
    t.at(*OUTLET, "waxed_chiseled_copper")
    for z in (12, 18):
        for x in (37,38):
            t.at(x, 1, z, "gilded_blackstone")
            t.at(x, 2 if x == 38 else 1, z, "waxed_exposed_cut_copper")
        t.at(38, 3, z, k.lamp)
    for z in (14, 16):
        t.at(39, 2, z, "redstone_lamp", lit="false")


def build(plan):
    graph = validate(plan)
    k = KITS[plan["palette"]]
    t = Template(41, 13, 31)
    bays = {b["cell"]: b for b in plan["bays"]}
    bays["E2"] = dict(roof="vault", feature="clear")
    seen = set()
    corners = {}
    for cell in sorted(bays):
        x, z = center(cell)
        shell(t, x, z, bays[cell], k)
        for dx in (-4, 4):
            for dz in (-5, 5):
                corner = x+dx, z+dz
                corners[corner] = max(corners.get(corner, 5), HEIGHTS[bays[cell]["roof"]]-2)
        for dx, dz in ((-1,0), (1,0), (0,-1), (0,1)):
            key = (x+dx*4,z+dz*5)
            if key not in seen:
                edge(t, cell, (dx,dz), bays, graph, k)
                seen.add(key)
        dress(t, x, z, bays[cell]["feature"], HEIGHTS[bays[cell]["roof"]], k)
    for (x, z), height in corners.items():
        t.fill(x, 0, z, x, height-1, z, k.pier)
        t.at(x, height, z, k.edge)
    treasury(t, k)
    inputs, nodes, lamps = circuits(t, plan, k)
    waves = []
    for wave in plan["waves"]:
        guards = []
        for actor in wave["cast"]:
            x, z = center(actor["post"])
            guards.append(dict(mob=MOBS[actor["role"]], offset=offset(x, 1, z), name=actor["name"]))
        waves.append(dict(delay=wave["warning"], guards=guards))
    room = dict(schema=1, id="coppermine:studio/" + plan["slug"], title=plan["title"],
                bounds=offset(0,0,0)+offset(40,12,30), trigger=offset(1,1,13)+offset(6,4,17),
                inputs=inputs, nodes=nodes, solution="restored", waves=waves,
                gate=dict(min=offset(*GATE[0]), max=offset(*GATE[1])), indicators=lamps, outlet=offset(*OUTLET))
    be = n.Compound({"id": n.String("coppermine:survey_vault"),
                     "Schematic": n.String(json.dumps(room, separators=(",", ":")))})
    t.at(*SEAL, "coppermine:survey_vault", be, facing="north")
    return t, room
