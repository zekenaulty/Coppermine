"""Rebuild expedition v1 structure templates. Developer dependencies: nbtlib 2, Pillow."""
import gzip
import io
import json
from pathlib import Path

import nbtlib as n
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1] / "demo/src/main/resources"
DATA = ROOT / "data/mycraft"
ASSETS = ROOT / "assets/mycraft"
VERSION = "expedition/v1"


def write_json(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes((json.dumps(obj, indent=2) + "\n").encode())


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
                                                      "profession": n.String("mycraft:line_fitter"), "level": n.Int(1)})})
        self.entities.append(n.Compound({"pos": pos, "blockPos": n.List[n.Int]([x, y, z]), "nbt": tag}))

    def save(self, name):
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
        path = DATA / "structure" / VERSION / (name + ".nbt")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(gzip.compress(out.getvalue(), mtime=0))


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
    t.at(5, 1, 2, "mycraft:fitters_vise")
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
    t.fill(21, 1, 23, 21, 2, 24, "air")
    t.fill(24, 1, 22, 25, 2, 22, "air")
    t.fill(24, 1, 16, 25, 3, 17, "air")
    # Two steps up; landing and vault at y=3 share a clear 11 by 13 chamber.
    for step in (0, 1):
        t.fill(26 + step, 1, 12, 26 + step, step + 1, 16, deck)
        t.fill(26 + step, 1 + step, 13, 26 + step, 1 + step, 15, "stone_brick_stairs", facing="east")
    t.fill(28, 1, 8, 39, 2, 20, deck)
    t.fill(28, 3, 13, 28, 5, 15, "air")
    t.at(35, 3, 14, "mycraft:survey_vault")
    t.fill(35, 2, 13, 35, 2, 15, "chiseled_copper")
    for z in (10, 18):
        t.at(37, 3, z, "lantern")
    for x in (2, 6):
        t.fill(x, 6, 10, x, 6, 19, "waxed_cut_copper")
    for z in (11, 18):
        t.fill(9, 3, z, 9, 4, z, "iron_bars")
    if name == "tide_pump":
        for x in (11, 19):
            # Recesses are enclosed in solid wall and floor; trapdoors defend the edge of the walkway.
            t.fill(x, 1, 10, x, 1, 18, "polished_andesite")
            t.fill(x, 1, 11, x, 1, 17, "water")
            for z in (10, 18):
                t.at(x, 2, z, "iron_trapdoor", open="false")
            for side in (x-1, x+1):
                t.fill(side, 1, 10, side, 1, 18, "waxed_cut_copper")
            t.fill(x, 2, 3, x, 3, 6, "waxed_oxidized_cut_copper")
        t.fill(13, 1, 24, 13, 2, 27, "barrel", facing="up")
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
        for x in (13, 18):
            t.at(x, 1, 3, "lectern", facing="south")
            t.fill(x, 1, 26, x, 2, 26, "bookshelf")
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
    # Flagstones and a different window pattern identify each ruin from the approach.
    for z in (11, 17):
        t.fill(0, 1, z, 0, 3, z, "chiseled_copper")
    for x in range(10 + direction, 20, 3):
        for z in (8, 21):
            if 15 <= x <= 17:
                continue
            t.at(x, 4, z, "waxed_exposed_copper_grate")
    t.save(name)


def pools():
    base = "minecraft:village/plains/"
    groups = {
        "squares": [(base + "town_centers/" + name, 1) for name in ("plains_meeting_point_1", "plains_meeting_point_2", "plains_fountain_01")],
        "homes": [(base + "houses/plains_" + name, 1) for name in ("small_house_1", "small_house_2", "small_house_4", "small_house_6", "small_house_7", "medium_house_1")],
        "workshops": [(base + "houses/plains_" + name, 1) for name in ("tool_smith_1", "library_1", "tannery_1", "fletcher_house_1", "armorer_house_1")],
        "dungeons": [("mycraft:" + VERSION + "/" + name, 1) for name in ("tide_pump", "relay_archive", "lost_foundry")]
    }
    for group, entries in groups.items():
        elements = []
        for location, weight in entries:
            processors = "minecraft:mossify_10_percent" if group in ("homes", "workshops") else "minecraft:empty"
            elements.append({"weight": weight, "element": {"element_type": "minecraft:legacy_single_pool_element" if group != "dungeons" else "minecraft:single_pool_element",
                "location": location, "processors": processors, "projection": "rigid"}})
        write_json(DATA / ("worldgen/template_pool/" + VERSION) / (group + ".json"), {"fallback": "minecraft:empty", "elements": elements})


def profession():
    name = "fitters_vise"
    write_json(DATA / "recipe/fitters_vise.json", {"type":"minecraft:crafting_shaped","category":"building",
        "pattern":["I I","CSC","PPP"], "key":{"I":{"item":"minecraft:iron_ingot"}, "C":{"item":"minecraft:copper_ingot"},
        "S":{"item":"create:shaft"},"P":{"tag":"minecraft:planks"}}, "result":{"id":"mycraft:fitters_vise"}})
    for path, value in [("tags/point_of_interest_type/acquirable_job_site", "mycraft:fitters_vise"), ("tags/block/mineable/axe", "mycraft:fitters_vise")]:
        file = ROOT / ("data/minecraft/" + path + ".json")
        data = json.loads(file.read_text()) if file.exists() else {"replace": False, "values":[]}
        if value not in data["values"]: data["values"].append(value)
        write_json(file, data)
    write_json(DATA / "loot_table/blocks/fitters_vise.json", {"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"mycraft:fitters_vise"}],"conditions":[{"condition":"minecraft:survives_explosion"}]}]})
    write_json(ASSETS / "blockstates/fitters_vise.json", {"variants":{"":{"model":"mycraft:block/fitters_vise"}}})
    write_json(ASSETS / "models/item/fitters_vise.json", {"parent":"mycraft:block/fitters_vise"})
    parts=[]
    def box(a,b,tex):
        parts.append({"from":a,"to":b,"faces":{f:{"texture":"#"+tex} for f in ("down","up","north","south","east","west")}})
    box([1,0,1],[15,10,15],"base");box([0,10,0],[16,12,16],"top")
    box([3,12,4],[6,16,12],"iron");box([9,12,4],[12,16,12],"iron")
    box([10,13,7],[16,15,9],"copper");box([13,12,7],[15,16,9],"iron")
    write_json(ASSETS / "models/block/fitters_vise.json", {"parent":"minecraft:block/block","textures":{"base":"minecraft:block/smithing_table_front","top":"minecraft:block/stripped_spruce_log_top","iron":"minecraft:block/iron_block","copper":"minecraft:block/cut_copper","particle":"minecraft:block/spruce_planks"},"elements":parts})
    for entity in ("villager","zombie_villager"):
        image=Image.new("RGBA",(64,64));d=ImageDraw.Draw(image)
        # Short split leather apron, copper buckles and a vertical pocket for calipers.
        d.rectangle((16,25,39,35),fill="#584637");d.rectangle((16,30,39,31),fill="#302f31")
        d.rectangle((20,26,26,29),fill="#86654b");d.rectangle((21,24,22,27),fill="#c99165")
        d.rectangle((26,24,27,27),fill="#c99165");d.rectangle((22,30,24,31),fill="#e3ab71")
        d.rectangle((25,32,27,34),fill="#b5835f");d.point((26,32),fill="#c3d0ce")
        p=ASSETS/"textures/entity"/entity/"profession/line_fitter.png";p.parent.mkdir(parents=True,exist_ok=True);image.save(p)


if __name__ == "__main__":
    shop();lighting()
    dungeon("tide_pump", "weathered_cut_copper", "stone_bricks", "dark_prismarine", 0)
    dungeon("relay_archive", "mud_bricks", "polished_andesite", "dark_oak_planks", 1)
    dungeon("lost_foundry", "polished_blackstone_bricks", "deepslate_tiles", "waxed_cut_copper", 2)
    pools();profession()
