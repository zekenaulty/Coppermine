"""Retrofit vanilla plains buildings into Copperline job houses. Developer dependencies: nbtlib 2, Pillow.

Every job house starts from a vanilla plains template in the Minecraft client resources, which the
NeoForge dev setup unpacks under build/moddev/artifacts. The house keeps its look. A small Create line
does its job, a bed and a crafting table make it a home, and one resident already holds the job.

Each edit names the vanilla block it replaces, so a changed source template stops the script instead of
writing a silently broken house. All machines run from the same water race: a small water wheel over a
two-cell trough sunk into the floor. The source cell under the wheel spills into the second cell, and
that one step of flow turns the wheel at 8 RPM. The trough is closed, so the water never moves.

Run from the repository root:  py -3.13 scripts/village_jobs.py
"""
import argparse
import gzip
import io
import json
import zipfile
from pathlib import Path
import tempfile

import nbtlib as n
from PIL import Image, ImageDraw

REPO = Path(__file__).resolve().parents[1]
ROOT = REPO / "coppermine/src/main/resources"
DATA = ROOT / "data/coppermine"
ASSETS = ROOT / "assets/coppermine"
CLIENT_NAME = "neoforge-21.1.268-client-extra-aka-minecraft-resources.jar"
CLIENT = next((p for p in (REPO / "build").glob("**/moddev/artifacts/" + CLIENT_NAME)),
              REPO / "build/moddev/artifacts" / CLIENT_NAME)
PLAINS = "data/minecraft/structure/village/plains/houses/"
FOLDER = "village/jobs"


def write_json(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes((json.dumps(obj, indent=2) + "\n").encode())


def resource(name):
    return name if ":" in name else "minecraft:" + name


class House:
    """A vanilla template opened for retrofit. Coordinates are always the vanilla ones."""

    def __init__(self, source):
        raw = zipfile.ZipFile(CLIENT).read(PLAINS + source + ".nbt")
        tag = n.File.parse(io.BytesIO(gzip.decompress(raw)))
        self.source = source
        self.size = [int(v) for v in tag["size"]]
        palette = [(str(p["Name"]), {str(k): str(v) for k, v in p.get("Properties", {}).items()}) for p in tag["palette"]]
        self.blocks = {}
        for block in tag["blocks"]:
            name, props = palette[int(block["state"])]
            self.blocks[tuple(int(v) for v in block["pos"])] = (name, props, block.get("nbt"))
        assert not tag["entities"], source
        self.entities = []
        self.lift = 0

    def sink(self):
        """Add one layer below the floor, for trough beds. The entrance stays at street level."""
        self.blocks = {(x, y + 1, z): value for (x, y, z), value in self.blocks.items()}
        self.size[1] += 1
        self.lift = 1

    def extend(self, x):
        """Grow the lot away from the street. The entrance is on the x = 0 face."""
        self.size[0] = x

    def _pos(self, x, y, z):
        pos = x, y + self.lift, z
        assert all(0 <= p < limit for p, limit in zip(pos, self.size)), (self.source, (x, y, z))
        return pos

    def name(self, x, y, z):
        found = self.blocks.get(self._pos(x, y, z))
        return found[0] if found else None

    def expect(self, x, y, z, *names):
        found = self.name(x, y, z)
        wanted = [v and resource(v) for v in names]
        assert found in wanted, f"{self.source} {(x, y, z)}: expected {wanted}, found {found}"

    def put(self, x, y, z, block, nbt=None, **props):
        self.blocks[self._pos(x, y, z)] = (resource(block), {k: str(v) for k, v in props.items()}, nbt)

    def swap(self, x, y, z, old, block, nbt=None, **props):
        """Replace one known vanilla block. 'old' may be a tuple of acceptable names."""
        self.expect(x, y, z, *(old if isinstance(old, tuple) else (old,)))
        self.put(x, y, z, block, nbt, **props)

    def fresh(self, x, y, z, block, nbt=None, **props):
        """Place into a cell the vanilla template leaves empty: air, or outside its old size."""
        self.expect(x, y, z, "air", None)
        self.put(x, y, z, block, nbt, **props)

    def machine(self, x, y, z, block, **props):
        """A Create block. No saved data: the block makes its own block entity when the chunk loads."""
        self.fresh(x, y, z, block, **props)

    def bed(self, x, y, z, color, facing):
        """Foot at (x, y, z), head one block toward 'facing'."""
        dx, dz = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}[facing]
        tag = n.Compound({"id": n.String("minecraft:bed")})
        self.fresh(x, y, z, color + "_bed", tag, part="foot", facing=facing, occupied="false")
        self.fresh(x + dx, y, z + dz, color + "_bed", tag, part="head", facing=facing, occupied="false")

    def race(self, x, z, facing, toward):
        """The water race: a wheel at floor level over a two-cell trough sunk into the floor.

        'facing' turns the wheel's axle toward the machine it drives. 'toward' is the direction from
        the source cell to the spill cell, across the axle so the flow meets the wheel's rim.
        """
        dx, dz = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}[toward]
        side = (dz, dx)
        axle = {"north": "z", "south": "z", "east": "x", "west": "x"}[facing]
        assert axle != {"north": "z", "south": "z", "east": "x", "west": "x"}[toward], "flow must cross the axle"
        cells = [(x, z), (x + dx, z + dz)]
        for (cx, cz), level in zip(cells, (0, 1)):
            self.put(cx, 0, cz, "water", level=level)
            self.put(cx, -1, cz, "cobblestone")
            for s in (1, -1):
                self.wall(cx + side[0] * s, 0, cz + side[1] * s)
        self.wall(x - dx, 0, z - dz)
        self.wall(x + 2 * dx, 0, z + 2 * dz)
        self.machine(x, 1, z, "create:water_wheel", facing=facing)

    def wall(self, x, y, z):
        """Containment. Keep a solid vanilla block, otherwise lay cobblestone."""
        if self.name(x, y, z) in (None, "minecraft:air") or "fence" in (self.name(x, y, z) or "") \
                or "cauldron" in (self.name(x, y, z) or ""):
            self.put(x, y, z, "cobblestone")

    def resident(self, x, y, z, profession):
        tag = n.Compound({"id": n.String("minecraft:villager"), "PersistenceRequired": n.Byte(1), "Xp": n.Int(1),
                          "VillagerData": n.Compound({"type": n.String("minecraft:plains"),
                                                      "profession": n.String("coppermine:" + profession),
                                                      "level": n.Int(1)})})
        y += self.lift
        self.entities.append(n.Compound({"pos": n.List[n.Double]([x + .5, float(y), z + .5]),
                                         "blockPos": n.List[n.Int]([x, y, z]), "nbt": tag}))

    def check(self, site, profession):
        names = [v[0] for v in self.blocks.values()]
        assert names.count(resource(site)) == 1, (self.source, "job site")
        assert names.count("minecraft:crafting_table") == 1, (self.source, "crafting table")
        beds = [v for v in self.blocks.values() if v[0].endswith("_bed")]
        assert sorted(b[1]["part"] for b in beds) == ["foot", "head"], (self.source, "one whole bed")
        entrances = [pos for pos, v in self.blocks.items() if v[0] == "minecraft:jigsaw"
                     and str(v[2]["name"]) == "minecraft:building_entrance"]
        assert len(entrances) == 1 and entrances[0][0] == 0 and entrances[0][1] == self.lift, (self.source, entrances)
        assert [str(e["nbt"]["VillagerData"]["profession"]) for e in self.entities] == ["coppermine:" + profession]
        wheels = [pos for pos, v in self.blocks.items() if v[0] == "create:water_wheel"]
        assert len(wheels) == 1, (self.source, "one water wheel")
        x, y, z = wheels[0]
        assert self.blocks[(x, y - 1, z)][0] == "minecraft:water", (self.source, "wheel over its trough")

    def save(self, name):
        palette, ids, rows = [], {}, []
        for pos, (block, props, tag) in sorted(self.blocks.items(), key=lambda e: (e[0][1], e[0][0], e[0][2])):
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
        file = n.File({"size": n.List[n.Int](self.size), "entities": n.List[n.Compound](self.entities),
                       "palette": n.List[n.Compound](palette), "blocks": n.List[n.Compound](rows),
                       "DataVersion": n.Int(3955)})
        out = io.BytesIO()
        file.write(out)
        path = DATA / "structure" / FOLDER / (name + ".nbt")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(gzip.compress(out.getvalue(), mtime=0))


def washhouse():
    """The tannery's washing yard gets a fan. It blows through a water basin onto a depot under the awning."""
    h = House("plains_tannery_1")
    h.sink()
    # The yard was bare ground. Pave it level with the house floor, around the trough and the basin.
    for x, z in ((0, 2), (0, 3), (0, 4), (1, 3), (1, 4), (1, 5), (2, 5)):
        h.fresh(x, 0, z, "cobblestone")
    h.swap(0, 0, 1, "oak_fence", "cobblestone")          # awning post footing, also the trough's end
    h.swap(2, 0, 2, "water_cauldron", "cobblestone")     # the trough's south side
    h.race(1, 1, "south", "east")                        # trough (1,0,1)-(2,0,1); its far end is the house wall
    h.expect(3, 0, 1, "oak_log")
    h.machine(1, 1, 2, "create:encased_fan", facing="south")
    h.fresh(1, 1, 3, "water", level=0)                   # the wash basin, closed on every side but the top
    h.fresh(0, 1, 3, "cobblestone")
    h.fresh(2, 1, 3, "cobblestone")
    h.machine(1, 1, 4, "create:depot")
    # A two-wide home: tub and bench by the window, the bed beside them.
    h.swap(5, 1, 2, "water_cauldron", "coppermine:wash_tub")
    h.swap(4, 1, 2, "smooth_stone", "crafting_table")
    h.bed(5, 1, 4, "light_blue", "north")
    h.expect(5, 1, 7, "chest")
    h.resident(4, 1, 5, "washer")
    import sys
    from village_house_press import refine_washhouse
    refine_washhouse(h, sys.modules[__name__])
    h.check("coppermine:wash_tub", "washer")
    h.save("washhouse")


def blast_house():
    """Replace both open lava cells. Keep the fan, depot and wheel on their original axis."""
    h = House("plains_weaponsmith_1")
    h.sink()
    h.extend(10)
    h.swap(7, 1, 1, "cobblestone", "create:encased_fan", facing="west")
    h.swap(6, 1, 1, "lava", "coppermine:blast_grate")
    h.swap(6, 1, 2, "lava", "stone_bricks")
    h.swap(5, 1, 1, "cobblestone", "create:depot")
    # End the hot draft before the porch. The narrow slot above the depot admits
    # a click on its top face from the aisle, but not a standing villager.
    h.swap(4, 1, 1, "air", "stone_bricks")
    h.swap(5, 2, 1, "air", "stone_brick_slab", type="top", waterlogged="false")
    h.swap(8, 2, 1, "wall_torch", "air")                  # the torch would sit on the wheel
    h.race(8, 1, "east", "south")                         # trough (8,0,1)-(8,0,2) along the forge's back wall
    for z in range(0, 4):
        h.fresh(9, 0, z, "cobblestone") if h.name(9, 0, z) is None else None
    h.swap(2, 1, 1, "grindstone", "coppermine:casting_bench")
    h.bed(2, 1, 8, "orange", "east")
    h.fresh(4, 1, 8, "crafting_table")
    h.expect(4, 2, 3, "furnace")
    h.resident(3, 1, 7, "smelter")
    import sys
    from village_house_press import refine_blast_house
    refine_blast_house(h, sys.modules[__name__])
    h.check("coppermine:casting_bench", "smelter")
    assert not any(name in ("minecraft:lava", "minecraft:fire") for name, _, _ in h.blocks.values())
    h.save("blast_house")


def sand_mill():
    """The mason's home and its water-powered mill annex share a proper gabled roofline."""
    import sys
    from village_house_mill import build
    build(sys.modules[__name__])


def crushing_house():
    import sys
    from village_house_crusher import build
    build(sys.modules[__name__])


def pressing_house():
    import sys
    from village_house_press import build
    build(sys.modules[__name__])


def pools():
    elements = [{"weight": 1, "element": {"element_type": "minecraft:legacy_single_pool_element",
                                          "location": f"coppermine:{FOLDER}/{name}", "processors": "minecraft:empty",
                                          "projection": "rigid"}}
                for name in ("sand_mill", "washhouse", "blast_house", "crushing_house", "pressing_house")]
    write_json(DATA / "worldgen/template_pool/expedition/v1/jobs.json", {"fallback": "minecraft:empty", "elements": elements})


SITES = {
    # site id: (profession, mineable tool, recipe)
    "millers_quern": ("miller", "pickaxe", {
        "pattern": [" T ", "SAS", "PPP"],
        "key": {"T": {"item": "minecraft:stick"}, "S": {"item": "minecraft:smooth_stone"},
                "A": {"item": "create:andesite_alloy"}, "P": {"tag": "minecraft:planks"}}}),
    "wash_tub": ("washer", "axe", {
        "pattern": ["P P", "PWP", "SSS"],
        "key": {"P": {"tag": "minecraft:planks"}, "W": {"item": "minecraft:water_bucket"},
                "S": {"tag": "minecraft:wooden_slabs"}}}),
    "casting_bench": ("smelter", "pickaxe", {
        "pattern": ["CBC", "SSS", "S S"],
        "key": {"C": {"item": "minecraft:copper_ingot"}, "B": {"item": "minecraft:bucket"},
                "S": {"item": "minecraft:smooth_stone"}}}),
    "crushers_anvil": ("crusher", "pickaxe", {
        "pattern": ["SIS", " A ", "CCC"],
        "key": {"S": {"item": "minecraft:smooth_stone_slab"}, "I": {"item": "minecraft:iron_ingot"},
                "A": {"item": "create:andesite_alloy"}, "C": {"item": "minecraft:cobblestone"}}}),
    "presswrights_bench": ("presswright", "axe", {
        "pattern": [" T ", "CAC", "PPP"],
        "key": {"T": {"item": "minecraft:stick"}, "C": {"item": "minecraft:copper_ingot"},
                "A": {"item": "create:andesite_alloy"}, "P": {"tag": "minecraft:planks"}}}),
}


def box(parts, a, b, texture, faces=("down", "up", "north", "south", "east", "west"), **per_face):
    parts.append({"from": a, "to": b, "faces": {f: {"texture": "#" + per_face.get(f, texture)} for f in faces}})


def site_models():
    quern = []
    box(quern, [2, 0, 2], [14, 6, 14], "stand")
    box(quern, [1, 6, 1], [15, 10, 15], "stone_side", up="stone", down="stone")
    box(quern, [2, 10, 2], [14, 14, 14], "runner", up="runner_top")
    box(quern, [7, 14, 7], [9, 15, 9], "iron")
    box(quern, [11, 14, 11], [13, 19, 13], "handle")
    box(quern, [6, 7, 0], [10, 9, 1], "stand")
    tub = []
    box(tub, [1, 0, 1], [15, 2, 15], "hoop", up="bottom", down="bottom")
    box(tub, [1, 2, 1], [15, 11, 2], "stave", up="rim")
    box(tub, [1, 2, 14], [15, 11, 15], "stave", up="rim")
    box(tub, [1, 2, 2], [2, 11, 14], "stave", up="rim")
    box(tub, [14, 2, 2], [15, 11, 14], "stave", up="rim")
    box(tub, [2, 2, 2], [14, 9, 14], "suds", faces=("up",))
    box(tub, [3, 6, 11], [13, 16, 12], "board")
    bench = []
    box(bench, [1, 0, 1], [15, 10, 15], "body")
    box(bench, [0, 10, 0], [16, 12, 16], "slab_side", up="top", down="top")
    box(bench, [2, 12, 3], [7, 13, 13], "mold")
    box(bench, [3, 12, 4], [6, 14, 12], "copper")
    box(bench, [9, 12, 3], [14, 13, 13], "mold")
    box(bench, [10, 12, 4], [13, 14, 12], "iron")
    anvil = []
    box(anvil, [2, 0, 2], [14, 4, 14], "base")
    box(anvil, [4, 4, 4], [12, 10, 12], "body")
    box(anvil, [1, 10, 1], [15, 14, 15], "jaw")
    for x in (2, 5, 8, 11):
        box(anvil, [x, 14, 3], [x + 2, 16, 13], "teeth")
    press = []
    for x in (1, 12):
        for z in (1, 12):
            box(press, [x, 0, z], [x + 3, 10, z + 3], "wood")
    box(press, [0, 9, 0], [16, 12, 16], "top")
    box(press, [3, 12, 4], [13, 13, 13], "sheet")
    for x in (2, 12):
        box(press, [x, 12, 2], [x + 2, 16, 4], "iron")
    box(press, [2, 15, 2], [14, 16, 4], "iron")
    box(press, [7, 13, 5], [9, 15, 11], "iron")
    return {
        "millers_quern": ({"stand": "minecraft:block/spruce_planks", "stone": "minecraft:block/smooth_stone",
                           "stone_side": "minecraft:block/smooth_stone_slab_side", "runner": "minecraft:block/stone",
                           "runner_top": "minecraft:block/chiseled_stone_bricks", "iron": "minecraft:block/iron_block",
                           "handle": "minecraft:block/stripped_spruce_log", "particle": "minecraft:block/smooth_stone"}, quern),
        "wash_tub": ({"hoop": "minecraft:block/barrel_side", "bottom": "minecraft:block/barrel_bottom",
                      "stave": "minecraft:block/barrel_side", "rim": "minecraft:block/spruce_planks",
                      "suds": "minecraft:block/white_concrete_powder", "board": "minecraft:block/stripped_birch_log",
                      "particle": "minecraft:block/barrel_side"}, tub),
        "casting_bench": ({"body": "minecraft:block/polished_deepslate", "top": "minecraft:block/smooth_stone",
                           "slab_side": "minecraft:block/smooth_stone_slab_side", "mold": "minecraft:block/polished_blackstone",
                           "copper": "minecraft:block/cut_copper", "iron": "minecraft:block/iron_block",
                           "particle": "minecraft:block/polished_deepslate"}, bench),
        "crushers_anvil": ({"base": "minecraft:block/cobblestone", "body": "minecraft:block/polished_andesite",
                             "jaw": "minecraft:block/stone", "teeth": "minecraft:block/iron_block",
                             "particle": "minecraft:block/polished_andesite"}, anvil),
        "presswrights_bench": ({"wood": "minecraft:block/stripped_oak_log", "top": "minecraft:block/spruce_planks",
                                "sheet": "minecraft:block/cut_copper", "iron": "minecraft:block/iron_block",
                                "particle": "minecraft:block/spruce_planks"}, press),
    }


def outfits():
    """Profession overlays, painted on the villager robe (jacket) and hat, which cover the body."""
    def miller(d):
        d.rectangle((6, 45, 13, 60), fill="#e6dfcc")          # flour apron, robe front
        d.rectangle((6, 45, 13, 45), fill="#b8ab8f")
        d.rectangle((7, 52, 12, 53), fill="#b8ab8f")           # apron pocket
        d.point((8, 48), fill="#f7f3e8"); d.point((11, 56), fill="#f7f3e8")
        d.rectangle((40, 0, 47, 7), fill="#e6dfcc")            # cap crown
        d.rectangle((32, 8, 63, 9), fill="#d9d0b8")            # cap band

    def washer(d):
        d.rectangle((6, 45, 13, 62), fill="#3f6f9f")           # oilcloth apron
        d.rectangle((6, 58, 13, 62), fill="#5f8fbf")           # wet hem
        d.rectangle((0, 45, 5, 50), fill="#3f6f9f"); d.rectangle((14, 45, 19, 50), fill="#3f6f9f")
        d.rectangle((40, 0, 47, 7), fill="#2f5f8f")            # headscarf
        d.rectangle((32, 8, 63, 10), fill="#2f5f8f")
        d.point((9, 49), fill="#9fc6e8"); d.point((11, 55), fill="#9fc6e8")

    def smelter(d):
        d.rectangle((6, 44, 13, 63), fill="#4a3326")           # heavy leather apron
        d.rectangle((0, 44, 5, 55), fill="#4a3326"); d.rectangle((14, 44, 19, 55), fill="#4a3326")
        d.rectangle((6, 50, 13, 50), fill="#2b211b")           # soot band
        d.rectangle((7, 53, 9, 55), fill="#c26a2a"); d.point((8, 54), fill="#f0a040")   # scorched patch
        d.rectangle((9, 11, 10, 12), fill="#2b2b2b"); d.rectangle((13, 11, 14, 12), fill="#2b2b2b")  # goggles
        d.rectangle((8, 10, 15, 10), fill="#c27a4a"); d.point((11, 11), fill="#c27a4a"); d.point((12, 11), fill="#c27a4a")

    def crusher(d):
        d.rectangle((6, 44, 13, 63), fill="#53545a")
        d.rectangle((6, 50, 13, 51), fill="#b18547")
        d.rectangle((7, 54, 12, 58), fill="#35383e")
        for point in ((7, 46), (12, 47), (8, 61), (10, 57)):
            d.point(point, fill="#b2aaa0")
        d.rectangle((40, 0, 47, 7), fill="#79766d")
        d.rectangle((32, 8, 63, 10), fill="#a7997b")

    def presswright(d):
        d.rectangle((6, 44, 13, 62), fill="#865137")
        d.rectangle((6, 49, 13, 50), fill="#c38b57")
        d.rectangle((7, 53, 12, 57), fill="#54352b")
        d.rectangle((8, 53, 9, 56), fill="#d0c7a9")
        d.rectangle((11, 53, 11, 55), fill="#b5b6ab")
        d.rectangle((40, 0, 47, 7), fill="#4b6658")
        d.rectangle((32, 8, 63, 9), fill="#374b40")

    for profession, paint in (("miller", miller), ("washer", washer), ("smelter", smelter),
                              ("crusher", crusher), ("presswright", presswright)):
        for entity in ("villager", "zombie_villager"):
            image = Image.new("RGBA", (64, 64))
            paint(ImageDraw.Draw(image))
            path = ASSETS / "textures/entity" / entity / "profession" / (profession + ".png")
            path.parent.mkdir(parents=True, exist_ok=True)
            if path.exists():
                with Image.open(path) as current:
                    if current.size == image.size and current.convert("RGBA").tobytes() == image.tobytes():
                        continue
            image.save(path)


def sites():
    models = site_models()
    for site, (profession, tool, recipe) in SITES.items():
        write_json(DATA / f"recipe/{site}.json", {"type": "minecraft:crafting_shaped", "category": "building",
                                                  **recipe, "result": {"id": "coppermine:" + site}})
        write_json(DATA / f"loot_table/blocks/{site}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "entries": [{"type": "minecraft:item", "name": "coppermine:" + site}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
        write_json(ASSETS / f"blockstates/{site}.json", {"variants": {"": {"model": "coppermine:block/" + site}}})
        write_json(ASSETS / f"models/item/{site}.json", {"parent": "coppermine:block/" + site})
        textures, parts = models[site]
        write_json(ASSETS / f"models/block/{site}.json", {"parent": "minecraft:block/block", "textures": textures, "elements": parts})
        for path, value in ((f"tags/point_of_interest_type/acquirable_job_site", "coppermine:" + site),
                            (f"tags/block/mineable/{tool}", "coppermine:" + site)):
            file = ROOT / ("data/minecraft/" + path + ".json")
            data = json.loads(file.read_text()) if file.exists() else {"replace": False, "values": []}
            if "coppermine:" + site not in data["values"]:
                data["values"].append("coppermine:" + site)
            write_json(file, data)


def generate():
    washhouse()
    blast_house()
    sand_mill()
    crushing_house()
    pressing_house()
    pools()
    sites()
    outfits()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Verify committed assets without changing them")
    args = parser.parse_args()
    if args.check:
        published = ROOT
        with tempfile.TemporaryDirectory(prefix="copperline-village-jobs-") as directory:
            ROOT = Path(directory)
            DATA, ASSETS = ROOT / "data/coppermine", ROOT / "assets/coppermine"
            # Shared tags also contain unrelated blocks; retain those existing registrations.
            for source in (published / "data/minecraft/tags").rglob("*.json"):
                target = ROOT / source.relative_to(published)
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(source.read_bytes())
            generate()
            for generated in ROOT.rglob("*"):
                if not generated.is_file():
                    continue
                target = published / generated.relative_to(ROOT)
                assert target.is_file(), f"Missing generated asset: {target}"
                expected, actual = generated.read_bytes(), target.read_bytes()
                if generated.suffix == ".nbt":
                    expected, actual = gzip.decompress(expected), gzip.decompress(actual)
                elif generated.suffix == ".png":
                    with Image.open(generated) as new_image, Image.open(target) as old_image:
                        assert new_image.size == old_image.size, f"Stale generated asset: {target}"
                        expected, actual = new_image.convert("RGBA").tobytes(), old_image.convert("RGBA").tobytes()
                else:
                    # Git stores text assets with LF; a Windows checkout (core.autocrlf) has CRLF.
                    expected, actual = expected.replace(b"\r\n", b"\n"), actual.replace(b"\r\n", b"\n")
                assert expected == actual, f"Stale generated asset: {target}"
        print("Village house structures, job sites, pools and profession assets match their authoring sources.")
    else:
        generate()
