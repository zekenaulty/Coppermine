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
import gzip
import io
import json
import zipfile
from pathlib import Path

import nbtlib as n
from PIL import Image, ImageDraw

REPO = Path(__file__).resolve().parents[1]
ROOT = REPO / "demo/src/main/resources"
DATA = ROOT / "data/mycraft"
ASSETS = ROOT / "assets/mycraft"
CLIENT = REPO / "build/moddev/artifacts/neoforge-21.1.268-client-extra-aka-minecraft-resources.jar"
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
                                                      "profession": n.String("mycraft:" + profession),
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
        assert [str(e["nbt"]["VillagerData"]["profession"]) for e in self.entities] == ["mycraft:" + profession]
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
    h.swap(5, 1, 2, "water_cauldron", "mycraft:wash_tub")
    h.swap(4, 1, 2, "smooth_stone", "crafting_table")
    h.bed(5, 1, 4, "light_blue", "north")
    h.expect(5, 1, 7, "chest")
    h.resident(4, 1, 5, "washer")
    h.check("mycraft:wash_tub", "washer")
    h.save("washhouse")


def blast_house():
    """The weaponsmith's lava forge gets a fan in its back wall. It blows through the lava onto a depot in its front wall."""
    h = House("plains_weaponsmith_1")
    h.sink()
    h.extend(10)
    h.swap(7, 1, 1, "cobblestone", "create:encased_fan", facing="west")
    h.expect(6, 1, 1, "lava")
    h.swap(5, 1, 1, "cobblestone", "create:depot")
    h.expect(4, 1, 1, "air")                              # the depot faces the open forge yard
    h.swap(8, 2, 1, "wall_torch", "air")                  # the torch would sit on the wheel
    h.race(8, 1, "east", "south")                         # trough (8,0,1)-(8,0,2) along the forge's back wall
    for z in range(0, 4):
        h.fresh(9, 0, z, "cobblestone") if h.name(9, 0, z) is None else None
    h.swap(2, 1, 1, "grindstone", "mycraft:casting_bench")
    h.bed(2, 1, 8, "orange", "east")
    h.fresh(4, 1, 8, "crafting_table")
    h.expect(4, 2, 3, "furnace")
    h.resident(3, 1, 7, "smelter")
    h.check("mycraft:casting_bench", "smelter")
    h.save("blast_house")


def sand_mill():
    """The mason's house gets a mill tower in its back yard.

    A cobblestone generator at the top of the tower: lava on one side of the gap and, on the other,
    water spilling down a drain so it never reaches the gap. The drill breaks each new block. The
    cobblestone falls onto the millstone. A chute under the millstone fills a barrel with sand.
    """
    h = House("plains_masons_house_1")
    h.sink()
    h.extend(12)
    # Home: the stonecutter becomes the quern, the clay pile becomes the kitchen corner and the bed.
    h.swap(4, 1, 6, "stonecutter", "mycraft:millers_quern")
    h.swap(5, 1, 2, "clay", "crafting_table")
    h.swap(4, 1, 2, "clay", "furnace", facing="south")
    h.swap(5, 2, 2, "clay", "air")
    h.swap(5, 1, 3, "clay", "air")
    h.swap(5, 1, 4, "terracotta", "air")
    h.bed(5, 1, 4, "light_gray", "south")
    h.swap(6, 1, 3, "white_terracotta", "oak_door", half="lower", facing="east", hinge="left", open="false", powered="false")
    h.swap(6, 2, 3, "glass_pane", "oak_door", half="upper", facing="east", hinge="left", open="false", powered="false")
    h.resident(4, 1, 4, "miller")
    # Yard floor, level with the house floor.
    for x in range(7, 12):
        for z in range(0, 9):
            h.fresh(x, 0, z, "cobblestone")
    h.race(9, 2, "south", "east")                         # trough (9,0,2)-(10,0,2)
    # Tower body. Column x = 9 carries the work, the cells around it hold the water and the lava.
    for y in range(1, 5):
        for x in range(8, 11):
            h.fresh(x, y, 8, "cobblestone")
        h.fresh(8, y, 7, "cobblestone")
        h.fresh(10, y, 7, "cobblestone")
        h.fresh(8, y, 6, "cobblestone")
        h.fresh(10, y, 6, "cobblestone")
        h.fresh(11, y, 5, "cobblestone")
    for y in (1, 2, 3):
        h.fresh(9, y, 7, "cobblestone")
    for y in (1, 2):
        h.fresh(9, y, 6, "cobblestone")
        h.fresh(9, y, 4, "cobblestone")
        h.fresh(10, y, 5, "cobblestone")
    h.fresh(8, 3, 5, "cobblestone")                       # lintel over the barrel nook
    h.fresh(10, 3, 5, "cobblestone")                      # under the lava
    h.fresh(8, 4, 5, "cobblestone")                       # west of the gap
    h.fresh(10, 4, 4, "cobblestone")                      # north of the lava
    # Power column: gearbox, shaft, cogwheel, gearbox. The lower cogwheel turns a second one under the
    # drill, and that one turns the millstone.
    h.machine(9, 1, 3, "create:gearbox", axis="x")
    h.fresh(9, 2, 3, "create:shaft", axis="y")
    h.machine(9, 3, 3, "create:cogwheel", axis="y")
    h.machine(9, 4, 3, "create:gearbox", axis="x")
    h.machine(9, 3, 4, "create:cogwheel", axis="y")
    h.machine(9, 4, 4, "create:mechanical_drill", facing="south")
    # Product column: barrel, chute, millstone, the generator gap.
    h.fresh(9, 1, 5, "barrel", n.Compound({"id": n.String("minecraft:barrel")}), facing="up", open="false")
    h.machine(9, 2, 5, "create:chute", facing="down", shape="normal")
    h.machine(9, 3, 5, "create:millstone")
    h.fresh(9, 4, 5, "cobblestone")                       # the first block for the drill
    h.fresh(10, 4, 5, "lava", level=0)
    h.fresh(9, 4, 6, "water", level=1)                    # spill from the source, over the drain
    h.fresh(9, 3, 6, "water", level=8)                    # the drain, closed at the bottom
    h.fresh(9, 4, 7, "water", level=0)
    # Cap: solid stone over every cell around the lava, so it can never light the roof or the house.
    for x in range(8, 12):
        for z in range(3, 9):
            h.fresh(x, 5, z, "cobblestone")
    h.check("mycraft:millers_quern", "miller")
    h.save("sand_mill")


def pools():
    elements = [{"weight": 1, "element": {"element_type": "minecraft:legacy_single_pool_element",
                                          "location": f"mycraft:{FOLDER}/{name}", "processors": "minecraft:empty",
                                          "projection": "rigid"}}
                for name in ("sand_mill", "washhouse", "blast_house")]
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

    for profession, paint in (("miller", miller), ("washer", washer), ("smelter", smelter)):
        for entity in ("villager", "zombie_villager"):
            image = Image.new("RGBA", (64, 64))
            paint(ImageDraw.Draw(image))
            path = ASSETS / "textures/entity" / entity / "profession" / (profession + ".png")
            path.parent.mkdir(parents=True, exist_ok=True)
            image.save(path)


def sites():
    models = site_models()
    for site, (profession, tool, recipe) in SITES.items():
        write_json(DATA / f"recipe/{site}.json", {"type": "minecraft:crafting_shaped", "category": "building",
                                                  **recipe, "result": {"id": "mycraft:" + site}})
        write_json(DATA / f"loot_table/blocks/{site}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "entries": [{"type": "minecraft:item", "name": "mycraft:" + site}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
        write_json(ASSETS / f"blockstates/{site}.json", {"variants": {"": {"model": "mycraft:block/" + site}}})
        write_json(ASSETS / f"models/item/{site}.json", {"parent": "mycraft:block/" + site})
        textures, parts = models[site]
        write_json(ASSETS / f"models/block/{site}.json", {"parent": "minecraft:block/block", "textures": textures, "elements": parts})
        for path, value in ((f"tags/point_of_interest_type/acquirable_job_site", "mycraft:" + site),
                            (f"tags/block/mineable/{tool}", "mycraft:" + site)):
            file = ROOT / ("data/minecraft/" + path + ".json")
            data = json.loads(file.read_text()) if file.exists() else {"replace": False, "values": []}
            if "mycraft:" + site not in data["values"]:
                data["values"].append("mycraft:" + site)
            write_json(file, data)


if __name__ == "__main__":
    washhouse()
    blast_house()
    sand_mill()
    pools()
    sites()
    outfits()
