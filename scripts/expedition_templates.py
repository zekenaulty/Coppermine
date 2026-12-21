"""Rebuild expedition v1 structure templates and pools. Developer dependencies: nbtlib 2, Pillow.

The script owns everything it writes, including every entry of the pools it writes and the Lootr-ready loot
chests from scripts/structure_loot.py, so a rebuild reproduces the committed files. It writes only files whose
content changed. With --check it writes nothing, lists every file that differs from what it would write, and
exits with 1 when any does (#273).
"""
import gzip
import io
import json
import sys
from pathlib import Path

import nbtlib as n
from PIL import Image, ImageDraw

import structure_loot

ROOT = Path(__file__).resolve().parents[1] / "coppermine/src/main/resources"
DATA = ROOT / "data/coppermine"
ASSETS = ROOT / "assets/coppermine"
VERSION = "expedition/v1"
CHECK = "--check" in sys.argv[1:]
DRIFT = []


def write_json(path, obj):
    # Equal content is left alone, so a rebuild never churns formatting or line endings.
    if path.exists() and json.loads(path.read_text(encoding="utf-8")) == obj:
        return
    if CHECK:
        DRIFT.append(path)
        return
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes((json.dumps(obj, indent=2) + "\n").encode())


def save_image(image, path):
    if path.exists() and Image.open(path).convert("RGBA").tobytes() == image.convert("RGBA").tobytes():
        return
    if CHECK:
        DRIFT.append(path)
        return
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


def state(name, props):
    if ":" not in name:
        name = "minecraft:" + name
    val = n.Compound({"Name": n.String(name)})
    if props:
        val["Properties"] = n.Compound({k: n.String(str(v)) for k, v in props.items()})
    return val


class Template:
    def __init__(self, width, height, depth):
        self.size = (width, height, depth)
        self.blocks = {}
        self.entities = []

    def at(self, x, y, z, name, nbt=None, **props):
        pos = x, y, z
        assert all(0 <= i < limit for i, limit in zip(pos, self.size)), pos
        self.blocks[pos] = (state(name, props), nbt)

    def fill(self, x1, y1, z1, x2, y2, z2, name, **props):
        for x in range(x1, x2 + 1):
            for y in range(y1, y2 + 1):
                for z in range(z1, z2 + 1):
                    self.at(x, y, z, name, **props)

    def shopkeeper(self, x, y, z):
        pos = n.List[n.Double]([x + .5, y, z + .5])
        tag = n.Compound({"id": n.String("minecraft:villager"), "PersistenceRequired": n.Byte(1), "Xp": n.Int(1),
                          "VillagerData": n.Compound({"type": n.String("minecraft:plains"),
                                                      "profession": n.String("coppermine:line_fitter"), "level": n.Int(1)})})
        self.entities.append(n.Compound({"pos": pos, "blockPos": n.List[n.Int]([x, y, z]), "nbt": tag}))

    def sign(self, x, y, z, lines, facing="south", standing=False):
        assert len(lines) <= 4 and all(line.isascii() and len(line) <= 15 for line in lines), lines
        messages = n.List[n.String]([n.String(json.dumps({"text": text})) for text in [*lines, *[""] * (4-len(lines))]])
        text = n.Compound({"messages": messages, "color": n.String("black"), "has_glowing_text": n.Byte(0)})
        data = n.Compound({"id": n.String("minecraft:sign"), "front_text": text, "is_waxed": n.Byte(1)})
        if standing:
            self.at(x, y, z, "spruce_sign", data, rotation={"south": 0, "west": 4, "north": 8, "east": 12}[facing])
        else:
            self.at(x, y, z, "spruce_wall_sign", data, facing=facing)

    def encode(self):
        """Return raw structure NBT, also used for isolated dungeon review bundles."""
        palette, ids, blocks = [], {}, []
        for pos, (value, data) in sorted(self.blocks.items(), key=lambda entry: (entry[0][1], entry[0][0], entry[0][2])):
            key = value.snbt()
            if key not in ids:
                ids[key] = len(palette)
                palette.append(value)
            block = n.Compound({"pos": n.List[n.Int](pos), "state": n.Int(ids[key])})
            if data is not None:
                block["nbt"] = data
            blocks.append(block)
        file = n.File({"size": n.List[n.Int](self.size), "entities": n.List[n.Compound](self.entities),
                       "palette": n.List[n.Compound](palette), "blocks": n.List[n.Compound](blocks),
                       "DataVersion": n.Int(3955)})
        out = io.BytesIO()
        file.write(out)
        return out.getvalue()

    def save(self, name):
        path = DATA / "structure" / VERSION / (name + ".nbt")
        payload = self.encode()
        placements = structure_loot.PLACEMENTS.get(VERSION + "/" + name)
        if placements:
            # The loot chests belong to the template, so this script alone reproduces it.
            file = n.File.parse(io.BytesIO(payload))
            structure_loot.place_into(file, placements)
            out = io.BytesIO()
            file.write(out)
            payload = out.getvalue()
        # Python versions emit different gzip OS header bytes for identical structure NBT.
        if path.exists() and gzip.decompress(path.read_bytes()) == payload:
            return
        if CHECK:
            DRIFT.append(path)
            return
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(gzip.compress(payload, mtime=0))


def shop():
    t = Template(9, 7, 9)
    t.fill(1, 0, 1, 7, 0, 7, "cobblestone")
    t.fill(1, 1, 1, 7, 3, 7, "oak_planks")
    t.fill(2, 1, 2, 6, 3, 6, "air")
    for x in (1, 7):
        for z in (1, 7):
            t.fill(x, 1, z, x, 4, z, "stripped_spruce_log")
    for z in (2, 5):
        t.at(7, 2, z, "glass_pane", north="true", south="true")
    t.fill(1, 1, 3, 1, 3, 5, "air")  # open workshop frontage, for NPCs and customers
    t.at(0, 0, 4, "jigsaw", n.Compound({k: n.String(v) for k, v in {
        "id": "minecraft:jigsaw", "pool": "minecraft:village/plains/streets",
        "name": "minecraft:building_entrance", "target": "minecraft:building_entrance",
        "final_state": "minecraft:oak_stairs[facing=east]", "joint": "aligned"
    }.items()}), orientation="west_up")
    for z in range(9):
        rise = min(z, 8 - z) // 2
        t.fill(0, 4 + rise, z, 8, 4 + rise, z, "waxed_exposed_cut_copper_slab", type="top" if z in (1, 3, 5, 7) else "bottom")
    t.at(5, 1, 2, "coppermine:fitters_vise")
    t.at(2, 1, 6, "blue_bed", part="foot", facing="east")
    t.at(3, 1, 6, "blue_bed", part="head", facing="east")
    t.at(5, 3, 4, "lantern", hanging="true")
    t.at(3, 1, 2, "barrel", facing="up")
    t.at(6, 1, 6, "crafting_table")
    t.shopkeeper(4, 1, 4)
    t.save("fitters_shop")


def lighting():
    t = Template(7, 5, 9)
    # Sparse overlay follows the vanilla farm's rotation. Its two beams straddle the irrigation trench.
    for z in (2, 6):
        for x in (0, 6):
            t.fill(x, 1, z, x, 3, z, "oak_fence")
        t.fill(0, 4, z, 6, 4, z, "spruce_log", axis="x")
        t.at(3, 3, z, "lantern", hanging="true")
    t.save("farm_lights")
    t = Template(1, 4, 2)
    t.at(0, 0, 0, "cobblestone_wall")
    t.at(0, 1, 0, "spruce_fence")
    t.fill(0, 2, 0, 0, 2, 1, "spruce_slab", type="top")
    t.at(0, 1, 1, "lantern", hanging="true")
    t.save("street_lamp")


def room(t, rect, height, wall, deck, roof):
    x1, z1, x2, z2 = rect
    t.fill(x1, 0, z1, x2, 0, z2, deck)
    t.fill(x1, 1, z1, x2, height, z2, "air")
    for x in (x1, x2):
        t.fill(x, 1, z1, x, height, z2, wall)
    for z in (z1, z2):
        t.fill(x1, 1, z, x2, height, z, wall)
    t.fill(x1, height + 1, z1, x2, height + 1, z2, roof)
    for x in (x1, x2):
        for z in (z1, z2):
            t.fill(x, 0, z, x, height + 1, z, "polished_deepslate")
    for x in (x1 + 2, x2 - 2):
        t.at(x, height, z1 + 2, "lantern", hanging="true")


def dungeon(name, wall, deck, roof, direction):
    t = Template(41, 13, 31)
    definition = json.loads((ROOT.parents[2] / "content/dungeons" / (name + ".json")).read_text())
    seal = (35, 3, 14)

    def absolute(offset):
        return tuple(a + b for a, b in zip(seal, offset))

    sign = t.sign

    def pendant(x, z, ceiling, length=1):
        for y in range(ceiling-length+1, ceiling+1):
            t.at(x, y, z, "chain", axis="y")
        t.at(x, ceiling-length, z, "lantern", hanging="true")

    def lever(input_id):
        source = next(i for i in definition["inputs"] if i["id"] == input_id)
        x, y, z = absolute(source["offset"])
        t.at(x, y, z, "waxed_cut_copper")
        t.at(x, y+1, z, "lever", face="floor", facing="north", powered="false")

    # A gatehouse opens on a crossing hall, with a side workroom, service gallery and raised vault.
    room(t, (0, 10, 8, 19), 5, wall, deck, roof)
    room(t, (8, 8, 21, 21), 7, wall, deck, roof)
    room(t, (11, 0, 21, 8), 4, wall, deck, roof)
    room(t, (13, 21, 21, 29), 5, wall, deck, roof)
    room(t, (21, 11, 28, 17), 5, wall, deck, roof)
    room(t, (28, 7, 40, 21), 7, wall, deck, roof)
    for x in (0, 8, 21):
        t.fill(x, 1, 13, x, 3, 15, "air")
    for z in (8, 21):
        t.fill(15, 1, z, 17, 3, z, "air")
    # A maintenance route loops back to the gallery. The passage has its own window onto the nave.
    room(t, (21, 22, 25, 26), 3, wall, deck, roof)
    room(t, (23, 16, 26, 22), 4, wall, deck, roof)
    t.fill(21, 1, 23, 21, 3, 24, "air")
    t.fill(24, 1, 22, 25, 3, 22, "air")
    t.fill(24, 1, 16, 25, 3, 17, "air")
    # Two steps up; the final chamber keeps a broad dry route back to the entrance.
    for step in (0, 1):
        t.fill(26 + step, 1, 12, 26 + step, step + 1, 16, deck)
        t.fill(26 + step, 1 + step, 13, 26 + step, 1 + step, 15, "stone_brick_stairs", facing="east")
    t.fill(28, 1, 8, 39, 2, 20, deck)
    t.fill(28, 3, 13, 28, 5, 15, "air")
    t.fill(35, 2, 13, 35, 2, 15, "chiseled_copper")
    for z in (10, 18):
        t.at(37, 3, z, "lantern")
    for x in (2, 6):
        t.fill(x, 6, 10, x, 6, 19, "waxed_cut_copper")
    for z in (11, 18):
        t.fill(9, 3, z, 9, 4, z, "iron_bars")

    # Repeated ribs and hanging lights give the crossing hall a readable center and side destinations.
    for z in (9, 20):
        for x in (10, 19):
            t.fill(x, 1, z, x, 5, z, "polished_andesite")
        t.fill(10, 6, z, 19, 6, z, "waxed_exposed_cut_copper")
    for x, z in ((15, 11), (17, 18)):
        pendant(x, z, 7, 1)
    pendant(16, 4, 4, 1)
    pendant(18, 26, 5, 1)
    for z in (12, 18):
        t.fill(1, 0, z, 7, 0, z, "polished_andesite")
    sign(7, 2, 12, [definition["title"].upper(), "Keep exit clear", "Guards stay", "defeated."], "west")
    sign(7, 2, 16, ["SURVEY CACHE", "Restore relays.", "Beat the guards", "Then use seal."], "west")

    if name == "tide_pump":
        for x in (11, 19):
            # Water stays in raised copper troughs; the crosswalk is a dry, railed bridge.
            t.fill(x, 1, 10, x, 1, 18, "polished_andesite")
            t.fill(x, 1, 11, x, 1, 17, "water")
            for side in (x-1, x+1):
                t.fill(side, 1, 10, side, 1, 18, "waxed_cut_copper")
            for z in range(11, 18):
                t.at(x, 2, z, "iron_trapdoor", open="false", half="bottom", facing="north", powered="false")
            # Overhead delivery lines return to the valve chambers without blocking their doors.
            t.fill(x, 4, 3, x, 4, 20, "waxed_oxidized_cut_copper")
            for z in (4, 19):
                t.fill(x, 2, z, x, 3, z, "chiseled_copper")
        for x in (9, 17):
            t.fill(x, 1, 13, x, 1, 15, "stone_brick_stairs", facing="east")
        for x in (13, 21):
            t.fill(x, 1, 13, x, 1, 15, "stone_brick_stairs", facing="west")
        for x in (10, 18):
            t.fill(x, 1, 13, x+2, 1, 15, "waxed_exposed_cut_copper")
            t.fill(x+1, 2, 13, x+1, 2, 15, "air")
        # Twin pump bodies and the central governor make two-high cover with clear side lanes.
        t.fill(15, 1, 15, 15, 2, 16, "dark_prismarine")
        t.at(15, 3, 15, "lightning_rod", facing="up")
        t.fill(12, 1, 2, 13, 2, 5, "dark_prismarine")
        t.fill(19, 1, 2, 20, 2, 5, "dark_prismarine")
        for x in (13, 19):
            t.at(x, 3, 3, "chiseled_copper")
        lever("intake")
        lever("return")
        sign(16, 2, 2, ["UPPER INTAKE", "Open this valve", "Its lamp shows", "water admitted."], "south", True)
        t.at(16, 1, 2, "polished_andesite")
        t.fill(14, 1, 25, 14, 2, 27, "waxed_oxidized_cut_copper")
        sign(17, 2, 26, ["RETURN INTAKE", "Both valves on.", "Header stays", "primed."], "north", True)
        t.at(17, 1, 26, "polished_andesite")
        t.fill(15, 0, 22, 17, 0, 28, "dark_prismarine")
        for z in (23, 27):
            t.at(20, 1, z, "barrel", facing="west")
        # Prismarine buttresses and slotted copper windows frame the dry accumulator chamber.
        for z in (9, 19):
            t.fill(38, 3, z, 38, 5, z, "dark_prismarine")
        t.fill(29, 6, 9, 38, 6, 9, "waxed_oxidized_cut_copper")
        t.fill(29, 6, 19, 38, 6, 19, "waxed_oxidized_cut_copper")
    elif name == "relay_archive":
        for x in (10, 19):
            for z in (10, 11, 17, 18, 19):
                t.fill(x, 1, z, x, 3, z, "bookshelf")
        # The catalogue is read from a raised mezzanine. The stairs run along the stacks.
        t.fill(10, 4, 11, 13, 4, 18, "dark_oak_planks")
        t.fill(13, 5, 12, 13, 5, 17, "dark_oak_fence")
        for i in range(4):
            t.fill(10, 1, 12+i, 11, 1+i, 12+i, "dark_oak_planks")
            t.fill(10, 1+i, 12+i, 11, 1+i, 12+i, "dark_oak_stairs", facing="south")
            t.fill(10, 2+i, 12+i, 11, 4+i, 12+i, "air")
        t.at(12, 5, 17, "lectern", facing="north")
        t.at(11, 5, 17, "lantern")
        # A clerestory lights the reading deck.
        t.fill(10, 8, 12, 12, 8, 18, "glass")
        # A freestanding catalogue is cover, not a wall across the reading hall.
        t.fill(15, 1, 15, 15, 2, 16, "bookshelf")
        t.at(15, 3, 15, "spruce_slab", type="bottom")
        t.fill(18, 1, 12, 18, 1, 14, "dark_oak_slab", type="top")
        t.at(18, 2, 13, "lantern")
        for source in definition["inputs"]:
            x, y, z = absolute(source["offset"])
            t.fill(x, 1, z, x, 2, z, "waxed_cut_copper")
            t.at(x, y, z+1, "stone_button", face="wall", facing="south", powered="false")
            sign(x, 1, z+1, [source["id"].upper(), "Press once.", "Let it release."], "south")
        t.at(16, 1, 5, "dark_oak_planks")
        sign(16, 2, 5, ["OLD CATALOGUE", "First READ", "Then INDEX", "Last SEAL"], "south", True)
        for x in (13, 18):
            t.fill(x, 1, 26, x, 2, 26, "bookshelf")
        t.at(16, 1, 27, "lectern", facing="north")
        sign(16, 2, 28, ["ARCHIVE NOTE", "A wrong entry", "resets order.", "Start with READ"], "north")
        for z in (9, 19):
            t.fill(38, 3, z, 38, 5, z, "bookshelf")
            t.fill(29, 6, z, 38, 6, z, "dark_oak_log", axis="x")
        for x in (30, 37):
            t.at(x, 7, 14, "waxed_copper_grate")
        for z in (10, 19):
            t.at(14, 8, z, "lightning_rod", facing="up")
    else:
        for x in (12, 18):
            for z in (10, 18):
                t.at(x, 1, z, "blast_furnace", facing="west", lit="false")
                t.fill(x, 2, z, x, 4, z, "polished_blackstone_wall")
            t.at(x, 1, 3, "cauldron")
        # The furnace occupies the direct path. Workers take the side passage around it.
        t.fill(21, 1, 13, 21, 3, 15, "polished_blackstone_bricks")
        t.fill(20, 1, 13, 20, 2, 15, "blast_furnace", facing="west")
        t.fill(20, 3, 13, 20, 5, 15, "polished_blackstone")
        # The return passage crosses an open lower slag trough on a railed bridge.
        t.fill(22, 0, 23, 24, 0, 25, "magma_block")
        t.fill(22, 1, 23, 24, 1, 24, "stone_brick_slab", type="bottom")
        t.fill(22, 1, 25, 23, 1, 25, "iron_bars")
        t.fill(15, 0, 23, 15, 0, 27, "magma_block")
        t.fill(15, 1, 23, 15, 1, 27, "iron_bars")
        for x in (12, 18):
            t.at(x, 1, 5, "anvil", facing="west")
        # The draft bench has a visible live lamp, a delayed heat gauge and one durable ready lamp.
        lever("draft")
        t.fill(15, 1, 1, 17, 2, 1, "polished_basalt", axis="y")
        t.fill(15, 0, 2, 17, 0, 4, "waxed_cut_copper")
        t.at(16, 1, 6, "polished_blackstone")
        sign(16, 2, 6, ["HOLD THE DRAFT", "Lever on for", "3 full seconds.", "Heat will hold."], "south", True)
        sign(16, 2, 2, ["HEAT GAUGE", "The upper lamp", "lights when the", "draft settles."], "south")
        t.fill(14, 1, 15, 14, 2, 16, "polished_basalt", axis="y")
        t.at(14, 3, 15, "anvil", facing="north")
        # Covered slag glows through the workshop floor without harming the return walkway.
        for x in (16, 18):
            t.at(x, 0, 25, "shroomlight")
            t.at(x, 1, 25, "waxed_copper_grate")
        for z in (9, 19):
            t.fill(38, 3, z, 38, 5, z, "polished_basalt", axis="y")
            t.fill(29, 6, z, 38, 6, z, "polished_blackstone_brick_slab", type="top")

    # A small sealed niche protects only the cache. Neither this gate nor the guards close the escape.
    for z in (12, 16):
        t.fill(33, 3, z, 38, 5, z, wall)
    t.fill(38, 3, 12, 38, 5, 16, wall)
    t.fill(33, 6, 12, 38, 6, 16, roof)
    for z in (12, 16):
        t.fill(33, 3, z, 33, 5, z, "chiseled_copper")
    t.fill(33, 3, 13, 33, 5, 15, "iron_bars", north="true", south="true")
    # Substantial cover protects the approach while both flanks remain connected.
    t.fill(30, 3, 12, 30, 4, 12, "polished_andesite")
    t.fill(31, 3, 16, 31, 4, 16, "polished_andesite")
    for x, z in ((30, 10), (31, 18), (37, 19)):
        pendant(x, z, 7, 1)
    t.at(36, 5, 14, "lantern", hanging="true")
    sign(32, 4, 12, ["SURVEY SEAL", "High lamp means", "the relays are", "restored."], "west")
    sign(32, 4, 16, ["SHARED CACHE", "Guards first.", "Use the seal.", "No refills."], "west")
    t.fill(38, 3, 18, 38, 3, 19, "polished_andesite")
    t.at(*absolute(definition["outlet"]), "chiseled_copper")
    t.at(38, 4, 18, "redstone_lamp", lit="false")
    sign(37, 4, 19, ["RESTORED OUTPUT", "Power remains", "after the watch", "is defeated."], "west")
    for indicator in definition["indicators"]:
        t.at(*absolute(indicator["offset"]), "redstone_lamp", lit="false")
    data = n.Compound({"id": n.String("coppermine:survey_vault"),
                       "Schematic": n.String(json.dumps(definition, separators=(",", ":")))})
    t.at(*seal, "coppermine:survey_vault", data, facing="north")

    # Flagstones and a different window pattern identify each ruin from the approach.
    for z in (11, 17):
        t.fill(0, 1, z, 0, 3, z, "chiseled_copper")
    for x in range(10 + direction, 20, 3):
        for z in (8, 21):
            if 15 <= x <= 17:
                continue
            t.at(x, 4, z, "waxed_exposed_copper_grate")

    # The works stand in a broad court. Give their outer shell depth at walking distance,
    # and a useful silhouette above it; every original interior, door and mechanism stays put.
    shells = ((0, 10, 8, 19, 5), (8, 8, 21, 21, 7), (11, 0, 21, 8, 4),
              (13, 21, 21, 29, 5), (21, 11, 28, 17, 5), (28, 7, 40, 21, 7),
              (21, 22, 25, 26, 3), (23, 16, 26, 22, 4))
    frame = {"tide_pump": "dark_prismarine", "relay_archive": "stone_bricks",
             "lost_foundry": "polished_basalt"}[name]
    glazing = {"tide_pump": "cyan_stained_glass_pane", "relay_archive": "orange_stained_glass_pane",
               "lost_foundry": "light_gray_stained_glass_pane"}[name]
    cap = "waxed_weathered_cut_copper" if name == "tide_pump" else "waxed_exposed_cut_copper"

    def exterior(x, y, z, block, **props):
        # An eave on one wing must not intrude into the next wing's room or passage.
        if not (0 <= x < 41 and 0 <= y < 13 and 0 <= z < 31):
            return
        if any(a <= x <= c and b <= z <= d and y <= h + 1 for a, b, c, d, h in shells):
            return
        t.at(x, y, z, block, **props)

    def bay(axis, plane, first, last, bottom, top, outward):
        def pos(u, y, offset=0):
            return (u, y, plane + offset) if axis == "z" else (plane + offset, y, u)
        def on_wall(u, y, block, **props):
            at = pos(u, y)
            old = t.blocks.get(at)
            if old and str(old[0]["Name"]) in ("minecraft:" + wall, "minecraft:polished_deepslate"):
                t.at(*at, block, **props)
        # Thin glazing sits a full block behind the projecting piers and hood.
        for u in range(first, last + 1):
            for y in range(bottom, top + 1):
                on_wall(u, y, glazing, east=str(axis == "z").lower(), west=str(axis == "z").lower(),
                        north=str(axis == "x").lower(), south=str(axis == "x").lower())
            on_wall(u, bottom - 1, cap)
            on_wall(u, top + 1, frame)
            exterior(*pos(u, top + 1, outward), "waxed_exposed_cut_copper_slab", type="top")
        for u in (first - 1, last + 1):
            for y in range(bottom - 1, top + 2):
                on_wall(u, y, frame)
            # Real masonry piers support the projecting window hood, never freestanding clutter.
            for y in range(top + 2):
                exterior(*pos(u, y, outward), frame)
            exterior(*pos(u, top + 2, outward), "stone_brick_slab", type="bottom")
        middle = (first + last) // 2
        header = t.blocks.get(pos(middle, top + 1))
        if header and str(header[0]["Name"]) == "minecraft:" + frame:
            t.at(*pos(middle, top + 1), "shroomlight")

    # Recessed bays punctuate the long elevations; higher ones overlook the lower attached roofs.
    for z, out in ((10, -1), (19, 1)):
        bay("z", z, 2, 5, 2, 3, out)
    for x, out in ((11, -1), (21, 1)):
        bay("x", x, 3, 5, 2, 3, out)
    bay("x", 13, 24, 27, 3, 4, -1)
    bay("z", 29, 15, 19, 3, 4, 1)
    bay("z", 8, 13, 19, 6, 6, -1)
    bay("x", 8, 11, 17, 7, 7, -1)
    bay("x", 21, 12, 16, 7, 7, 1)
    for z, out in ((7, -1), (21, 1)):
        for x in (31, 37):
            bay("z", z, x - 1, x + 1, 4, 6, out)
    for z in (10, 18):
        bay("x", 40, z - 1, z + 1, 4, 6, 1)

    # Projecting eaves and alternating corbels follow the actual footprint and its changes of height.
    for x1, z1, x2, z2, height in shells:
        for z, outward, face in ((z1, -1, "south"), (z2, 1, "north")):
            for x in range(x1, x2 + 1):
                exterior(x, height + 1, z + outward, "waxed_exposed_cut_copper_slab", type="bottom")
                if (x - x1) % 3 == 0:
                    exterior(x, height, z + outward, "stone_brick_stairs", facing=face, half="top", shape="straight")
        for x, outward, face in ((x1, -1, "east"), (x2, 1, "west")):
            for z in range(z1, z2 + 1):
                exterior(x + outward, height + 1, z, "waxed_exposed_cut_copper_slab", type="bottom")
                if (z - z1) % 3 == 0:
                    exterior(x + outward, height, z, "stone_brick_stairs", facing=face, half="top", shape="straight")

    def roof_lantern(x1, z1, x2, z2, base, roof_material):
        # A lit glazed monitor under a stepped gable, not another solid box on the roof.
        for x in range(x1, x2 + 1):
            rise = min(x - x1, x2 - x, 2)
            peak = base + 2 + rise
            face = "east" if x < (x1 + x2) / 2 else "west"
            for z in range(z1, z2 + 1):
                if x in (x1, x2) or z in (z1, z2):
                    for y in range(base + 1, peak):
                        t.at(x, y, z, glazing, east=str(z in (z1, z2)).lower(), west=str(z in (z1, z2)).lower(),
                             north=str(x in (x1, x2)).lower(), south=str(x in (x1, x2)).lower())
                if rise < 2:
                    t.at(x, peak, z, roof_material + "_stairs", facing=face, half="bottom", shape="straight")
                else:
                    t.at(x, peak, z, roof_material + "_slab", type="bottom")
        for x in (x1, x2):
            for z in (z1, z2):
                t.at(x, base + 1, z, frame)
        for z in (z1 + 2, z2 - 2):
            pendant((x1 + x2) // 2, z, base + 3, 1)

    if name == "relay_archive":
        roof_lantern(11, 10, 18, 19, 8, "dark_oak")
        roof_lantern(31, 9, 37, 19, 8, "waxed_exposed_cut_copper")
        roof_lantern(14, 23, 20, 28, 6, "dark_oak")
    elif name == "tide_pump":
        # Two insulated header tanks align with the actual pump lines below. Their shared pipe
        # spans between supported bodies; dry inspection glass avoids introducing free-flowing water.
        for x in (11, 19):
            t.fill(x - 1, 9, 12, x + 1, 10, 16, "waxed_weathered_cut_copper")
            for y in (9, 10):
                t.at(x, y, 12, "cyan_stained_glass")
            t.at(x, 9, 13, "shroomlight")
            t.fill(x - 1, 11, 12, x + 1, 11, 16, "dark_prismarine_slab", type="bottom")
            for z in (12, 16):
                t.fill(x - 1, 8, z, x + 1, 8, z, "waxed_exposed_cut_copper")
            t.at(x, 11, 14, "waxed_copper_grate")
        t.fill(12, 10, 15, 18, 10, 15, "waxed_oxidized_cut_copper")
        roof_lantern(31, 9, 37, 19, 8, "dark_prismarine")
    else:
        # Hooded exhausts stand above the real furnace positions, with a visible warm inspection core.
        for x, z in ((12, 10), (18, 18)):
            t.fill(x - 1, 9, z - 1, x + 1, 10, z + 1, "polished_blackstone_bricks")
            t.at(x, 9, z - 1, "waxed_copper_grate")
            t.at(x, 9, z, "shroomlight")
            t.at(x, 10, z, "iron_bars")
            t.fill(x - 1, 11, z - 1, x + 1, 11, z + 1, "waxed_exposed_cut_copper_slab", type="bottom")
            t.at(x, 11, z, "polished_blackstone_wall")
        roof_lantern(30, 9, 38, 19, 8, "waxed_exposed_cut_copper")

    # A shallow copper arch gives the unchanged three-wide entrance a clear, lit crown.
    t.fill(0, 4, 12, 0, 4, 16, "waxed_exposed_cut_copper")
    for z, face in ((12, "south"), (16, "north")):
        t.at(0, 4, z, "stone_brick_stairs", facing=face, half="top", shape="straight")
    t.at(0, 5, 14, "shroomlight")
    t.save(name)


def pools():
    """The pools this script owns, every entry of them. Add a building here, not in the JSON, or a rebuild drops it."""
    base = "minecraft:village/plains/"
    houses = lambda *names: [(base + "houses/plains_" + name, 1) for name in names]
    groups = {
        "squares": [(base + "town_centers/" + name, 1) for name in ("plains_meeting_point_1", "plains_meeting_point_2", "plains_fountain_01")],
        "homes": houses("small_house_1", "small_house_2", "small_house_4", "small_house_6", "small_house_7", "medium_house_1",
                        "small_house_3", "small_house_5", "small_house_8", "medium_house_2", "big_house_1"),
        "workshops": houses("tool_smith_1", "library_1", "tannery_1", "fletcher_house_1", "armorer_house_1",
                            "butcher_shop_1", "butcher_shop_2", "cartographer_1", "fisher_cottage_1", "library_2",
                            "masons_house_1", "shepherds_house_1", "weaponsmith_1", "temple_3", "temple_4"),
        "dungeons": [("coppermine:" + VERSION + "/" + name, 1) for name in ("tide_pump", "relay_archive", "lost_foundry")]
    }
    groups["underworks_courts"] = groups["dungeons"] + [
        ("coppermine:" + VERSION + "/" + name, 1)
        for name in ("bellfoundry_ring", "cinder_exchange", "counterweight_gallery")]
    # The shepherd's wool would come out mossy, so that house keeps its blocks as they are.
    unprocessed = {base + "houses/plains_shepherds_house_1"}
    for group, entries in groups.items():
        elements = []
        for location, weight in entries:
            processors = "minecraft:mossify_10_percent" if group in ("homes", "workshops") else "minecraft:empty"
            if location in unprocessed:
                processors = {"processors": []}
            elements.append({"weight": weight, "element": {"element_type": "minecraft:single_pool_element" if group in ("dungeons", "underworks_courts") else "minecraft:legacy_single_pool_element",
                "location": location, "processors": processors, "projection": "rigid"}})
        write_json(DATA / ("worldgen/template_pool/" + VERSION) / (group + ".json"), {"fallback": "minecraft:empty", "elements": elements})


def profession():
    name = "fitters_vise"
    write_json(DATA / "recipe/fitters_vise.json", {"type":"minecraft:crafting_shaped","category":"building",
        "pattern":["I I","CSC","PPP"], "key":{"I":{"item":"minecraft:iron_ingot"}, "C":{"item":"minecraft:copper_ingot"},
        "S":{"item":"create:shaft"},"P":{"tag":"minecraft:planks"}}, "result":{"id":"coppermine:fitters_vise"}})
    for path, value in [("tags/point_of_interest_type/acquirable_job_site", "coppermine:fitters_vise"), ("tags/block/mineable/axe", "coppermine:fitters_vise")]:
        file = ROOT / ("data/minecraft/" + path + ".json")
        data = json.loads(file.read_text()) if file.exists() else {"replace": False, "values":[]}
        if value not in data["values"]: data["values"].append(value)
        write_json(file, data)
    write_json(DATA / "loot_table/blocks/fitters_vise.json", {"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"coppermine:fitters_vise"}],"conditions":[{"condition":"minecraft:survives_explosion"}]}]})
    write_json(ASSETS / "blockstates/fitters_vise.json", {"variants":{"":{"model":"coppermine:block/fitters_vise"}}})
    write_json(ASSETS / "models/item/fitters_vise.json", {"parent":"coppermine:block/fitters_vise"})
    parts=[]
    def box(a,b,tex):
        parts.append({"from":a,"to":b,"faces":{f:{"texture":"#"+tex} for f in ("down","up","north","south","east","west")}})
    box([1,0,1],[15,10,15],"base");box([0,10,0],[16,12,16],"top")
    box([3,12,4],[6,16,12],"iron");box([9,12,4],[12,16,12],"iron")
    box([10,13,7],[16,15,9],"copper");box([13,12,7],[15,16,9],"iron")
    write_json(ASSETS / "models/block/fitters_vise.json", {"parent":"minecraft:block/block","textures":{"base":"minecraft:block/smithing_table_front","top":"minecraft:block/stripped_spruce_log_top","iron":"minecraft:block/iron_block","copper":"minecraft:block/cut_copper","particle":"minecraft:block/spruce_planks"},"elements":parts})
    # Both models cover the torso with an 8x20x6 robe. Its front starts at
    # (6,44), with the folded arms covering the upper part on living villagers.
    image = Image.new("RGBA", (64, 64))
    d = ImageDraw.Draw(image)
    d.rectangle((6, 45, 13, 60), fill="#584637")
    d.rectangle((7, 46, 12, 51), fill="#86654b")
    for x in (7, 12):
        d.rectangle((x, 44, x, 48), fill="#c99165")
    # Wrap the belt around all four vertical faces. Keep buckle and calipers
    # below the arms and leave the lower hem split.
    d.rectangle((0, 52, 27, 53), fill="#302f31")
    d.rectangle((9, 52, 10, 53), fill="#e3ab71")
    d.rectangle((11, 55, 13, 58), fill="#b5835f")
    d.rectangle((12, 54, 12, 56), fill="#c3d0ce")
    d.rectangle((9, 59, 9, 60), fill=(0, 0, 0, 0))
    for entity in ("villager", "zombie_villager"):
        save_image(image, ASSETS/"textures/entity"/entity/"profession/line_fitter.png")


if __name__ == "__main__":
    import dungeon_arenas
    import dungeon_puzzle

    shop();lighting()
    dungeon("tide_pump", "weathered_cut_copper", "stone_bricks", "dark_prismarine", 0)
    dungeon("relay_archive", "mud_bricks", "polished_andesite", "dark_oak_planks", 1)
    dungeon("lost_foundry", "polished_blackstone_bricks", "deepslate_tiles", "waxed_cut_copper", 2)
    content = ROOT.parents[2] / "content/dungeons"
    dungeon_arenas.generate(Template, room, content)
    dungeon_puzzle.generate(Template, room, content)
    pools();profession()
    if CHECK:
        for path in DRIFT:
            print("differs:", path.relative_to(ROOT.parents[3]).as_posix())
        print(f"{len(DRIFT)} file(s) differ from what this script writes." if DRIFT else "Every file matches.")
        sys.exit(1 if DRIFT else 0)
