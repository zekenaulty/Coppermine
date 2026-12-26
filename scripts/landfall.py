"""Copperline landfall hamlet and one-off island structures. Rebuild with nbtlib."""
import gzip
import json
import math
import nbtlib as n
from expedition_templates import DATA, Template

OUT = DATA/"structure/landfall"


def save(key,t):
    OUT.mkdir(parents=True,exist_ok=True)
    (OUT/(key+".nbt")).write_bytes(gzip.compress(t.encode(),mtime=0))


def resident(t,x,z,name,job):
    t.shopkeeper(x,1,z)
    tag=t.entities[-1]["nbt"]
    tag["CustomName"]=n.String(json.dumps({"text":name}))
    tag["VillagerData"]["profession"]=n.String("minecraft:"+job)


def house(t,x,z,job,name,station,roof):
    p,f=t.at,t.fill
    f(x-5,0,z-1,x+5,0,z+9,"stone_bricks")
    for a in range(-4,5):
        for b in range(9):
            if abs(a)!=4 and b not in (0,8): continue
            for h in range(1,6):
                m="stone_bricks" if h==1 else "oak_planks" if h==4 else "white_terracotta"
                if abs(a)==4 and b in (0,4,8) or a==0 and b==8: m="spruce_log"
                elif h in (2,3) and (abs(a) in (2,3) or b in (2,6)): m="glass"
                p(x+a,h,z+b,m)
    for a in range(-5,6):
        y=10-abs(a)
        for b in (0,8):
            if y>6: f(x+a,6,z+b,x+a,y-1,z+b,"oak_planks" if a else "spruce_log")
        if a:
            f(x+a,y,z-1,x+a,y,z+9,roof+"_stairs",facing="east" if a<0 else "west")
        else: f(x,y,z-1,x,y,z+9,"spruce_log",axis="z")
    for side in (-2,2):
        f(x+side,1,z+9,x+side,4,z+9,"spruce_fence")
        p(x+side,5,z+9,"spruce_planks")
        p(x+side,3,z+10,"spruce_fence")
        p(x+side,2,z+10,"lantern",hanging="true")
    f(x-2,5,z+9,x+2,5,z+10,"spruce_slab")
    f(x,1,z+8,x,2,z+8,"air")
    p(x,3,z+8,"spruce_log",axis="x")
    p(x,6,z+8,"glass")
    p(x,1,z+3,"lantern")
    p(x+3,1,z+5,station)
    for a in (-3,2):
        p(x+a,1,z+1,"white_bed",part="head",facing="north")
        p(x+a,1,z+2,"white_bed",part="foot",facing="north")
    resident(t,x,z+5,name,job)


def village(modular=False):
    t=Template(69,15,69)
    f,p=t.fill,t.at
    for x in (10,34,58):
        f(x-1,0,12 if modular else 10,x+1,0,17,"stone_bricks")
    f(5,0,16,63,0,18,"stone_bricks")
    f(35,0,18,36,0,29,"stone_bricks")
    for x in (5,47,63):
        f(x,1,16,x,3,16,"spruce_fence")
        p(x,4,16,"lantern")
    if modular:
        # The outer paths reach both new southern plots. Keep the pier axis open.
        f(1,0,17,4,0,18,"gravel")
        f(1,0,17,2,0,42,"gravel")
        f(1,0,42,6,0,45,"gravel")
        f(4,0,57,6,0,58,"gravel")
        f(64,0,17,66,0,18,"gravel")
        f(65,0,17,66,0,38,"gravel")
        f(62,0,37,65,0,38,"gravel")
        f(1,0,58,67,0,59,"gravel")
        for x in (2,8,59,65):
            f(x,1,59,x,2,59,"spruce_fence")
            p(x,3,59,"lantern")
    else:
        # Keep the original village available for saved structure starts.
        house(t,10,2,"farmer","Perrin Field","composter","spruce")
        house(t,34,1,"cartographer","Tess Way","cartography_table","deepslate_tile")
        house(t,58,2,"fisherman","Brin Dock","barrel","spruce")
    # The square sits north of the starter work yards. The bell has a solid base.
    f(30,0,12,39,0,20,"polished_andesite")
    p(34,1,15,"bell",attachment="floor",facing="south")
    for x,color in ((21,"green"),(45,"yellow")):
        for a in (x-2,x+2):
            for b in (10,14): f(a,1,b,a,3,b,"spruce_fence")
        for a in range(x-3,x+4):
            f(a,4,9,a,4,15,color+"_wool" if a%2 else "white_wool")
        f(x-2,1,13,x+2,1,13,"oak_planks")
        p(x,2,13,"potted_poppy")
        p(x+1,3,11,"lantern",hanging="true")
    # Orchards flank the southern green. Keep the workshop, gate and build plots clear.
    for x,z in ((5,40),(6,56),(19,63),(43,64),(60,56),(64,36),(61,20)):
        if modular and (x,z)==(6,56): continue
        f(x-2,4,z-2,x+2,5,z+2,"oak_leaves",persistent="true")
        f(x-1,6,z-1,x+1,6,z+1,"flowering_azalea_leaves",persistent="true")
        f(x,1,z,x,5,z,"oak_log")
        p(x+1,1,z,"poppy")
    # A farmstead on the far green, outside the shared workshop clearing.
    f(9,0,58,58,0,59,"gravel")
    f(33,0,51,35,0,58,"gravel")
    for cx in ((16,52) if modular else (13,54)):
        # The Ocean workshop clears its southeastern edge up to z = 16.
        row = 51 if modular and cx == 52 else 49
        for x in range(cx-4,cx+5):
            for z in range(row,57):
                if x==cx:
                    p(x,0,z,"water")
                else:
                    p(x,0,z,"farmland",moisture="7")
                    p(x,1,z,"wheat",age=str(3+(x+z)%5))
        for x in (cx-5,cx+5):
            f(x,1,row-1,x,1,57,"oak_fence")
            for z in (row-1,57): p(x,2,z,"lantern")
    # An open-sided threshing barn with a raised cupola and hay loft.
    f(27,0,60,41,0,68,"cobblestone")
    for x in (28,32,36,40):
        for z in (61,67): f(x,1,z,x,5,z,"spruce_log")
    for x in range(27,42):
        for z in range(60,69):
            y=5+min(z-60,68-z)
            if z==64: p(x,y,z,"spruce_log",axis="x")
            else: p(x,y,z,"brick_stairs",facing="south" if z<64 else "north")
    f(28,5,61,40,5,67,"oak_planks")
    for x in (33,35):
        for z in (63,65): f(x,9,z,x,11,z,"spruce_fence")
    p(34,10,64,"lantern",hanging="true")
    p(34,11,64,"oak_planks")
    f(32,12,62,36,12,66,"brick_slab")
    f(33,12,63,35,12,65,"bricks")
    p(34,13,64,"lightning_rod",facing="up")
    for x in (30,38):
        f(x-1,1,64,x+1,2,66,"hay_block")
        p(x,4,62,"lantern",hanging="true")
    return t


# Resident, work block, Astra palette, roof profile, trim, interior detail.
# Each template owns exactly one POI and a spare bed for village growth.
HOMES = {
    "farmer": ("Perrin Field", "composter", "river", "gable", "green", "hay_block"),
    "fisherman": ("Brin Dock", "barrel", "slate", "dormer", "light_blue", "prismarine"),
    "cartographer": ("Tess Way", "cartography_table", "river", "hip", "yellow", "bookshelf"),
    "toolsmith": ("Hollis Gauge", "smithing_table", "highland", "dormer", "orange", "polished_andesite"),
    "mason": ("Del Quarry", "stonecutter", "slate", "hip", "blue", "chiseled_stone_bricks"),
    "shepherd": ("Robin Moss", "loom", "orchard", "dormer", "pink", "pink_wool"),
    "librarian": ("Arden Reed", "lectern", "slate", "gable", "purple", "bookshelf"),
    "fletcher": ("Vale Finch", "fletching_table", "orchard", "gable", "cyan", "target"),
    "armorer": ("Nell Bellows", "blast_furnace", "highland", "gable", "red", "bricks"),
}

# Compact versions of the Astra river, slate, highland and orchard styles.
STYLES = {
    "river": ("brick", "stone_bricks", "spruce", "white_terracotta"),
    "slate": ("deepslate_tile", "stone_bricks", "spruce", "calcite"),
    "highland": ("spruce", "deepslate_bricks", "dark_oak", "packed_mud"),
    "orchard": ("dark_prismarine", "stone_bricks", "oak", "white_terracotta"),
}


def cottage(job):
    t = Template(13, 15, 12)
    p, f = t.at, t.fill
    name, station, style, profile, trim, detail = HOMES[job]
    roof, stone, frame, plaster = STYLES[style]
    log = frame + "_log"
    f(1, 0, 0, 11, 0, 10, stone)
    f(3, 0, 2, 9, 0, 7, "oak_planks")
    f(5, 0, 9, 7, 0, 11, "stone_bricks")
    # Deep timber-framed windows over masonry courses and a walk-in street arch.
    for x in range(2, 11):
        for z in range(1, 9):
            if x not in (2, 10) and z not in (1, 8):
                continue
            f(x, 1, z, x, 4, z, plaster)
            p(x, 1, z, stone)
            if (x in (2, 10) and z in (1, 4, 8)) or (x in (5, 7) and z in (1, 8)):
                f(x, 1, z, x, 4, z, log)
            elif (z in (1, 8) and x in (3, 4, 8, 9)) or (x in (2, 10) and z in (3, 5, 6)):
                f(x, 2, z, x, 3, z, "glass")
    f(6, 1, 8, 6, 3, 8, "air")
    f(5, 4, 8, 7, 4, 8, log, axis="x")
    for x in (3, 8):
        f(x, 1, 9, x+1, 1, 9, frame+"_planks")
        p(x, 2, 9, "potted_fern" if style == "highland" else "potted_dandelion")
        p(x+1, 2, 9, "potted_poppy")
    # A jetty above the arcade.
    f(1, 5, 0, 11, 5, 9, "oak_planks")
    for z in (0, 9):
        f(1, 5, z, 11, 5, z, log, axis="x")
    for x in (1, 11):
        f(x, 5, 1, x, 5, 8, log, axis="z")
        for z in (1, 4, 8):
            p(x, 4, z, frame+"_stairs", facing="east" if x == 1 else "west", half="top")
    for x in (4, 8):
        f(x, 1, 10, x, 3, 10, frame+"_fence")
        p(x, 3, 11, frame+"_fence")
        p(x, 2, 11, "lantern", hanging="true")
    for x in range(3, 10):
        f(x, 4, 10, x, 4, 11, trim+"_wool" if x % 2 else "white_wool")
    # Distinct ridgelines and wall profiles, including an overlooking dormer.
    for x in range(13):
        for z in range(11):
            ex, ez = min(x, 12-x), min(z, 10-z)
            rise = {"gable": ex, "dormer": ez, "hip": min(ex, ez)}[profile]
            y = 7 + rise
            if 1 <= x <= 11 and 1 <= z <= 9 and (ex == 1 or ez == 1):
                fill = log if x in (1, 6, 11) or z == 5 else plaster
                f(x, 6, z, x, y-1, z, fill)
                if x in (3, 4, 8, 9) or z in (3, 7):
                    p(x, 6, z, "glass")
                    p(x, 7, z, "glass")
                if y >= 10:
                    p(x, 8, z, log, axis="x" if ez == 1 else "z")
            if (profile == "gable" and ex == 6) or (profile != "gable" and rise == 5):
                p(x, y, z, log, axis="z" if profile == "gable" else "x")
            else:
                across = profile == "gable" or (profile == "hip" and ex < ez)
                facing = ("east" if x < 6 else "west") if across else ("south" if z < 5 else "north")
                edge = (profile == "gable" and z in (0, 10)) or (profile == "dormer" and x in (0, 12))
                p(x, y, z, (frame if edge else roof)+"_stairs", facing=facing)
    if profile == "dormer":
        for x in range(4, 9):
            height = 11 - abs(6-x)
            f(x, 7, 9, x, height-1, 9, log if x in (4, 8) else plaster)
            for z in range(8, 12):
                if x == 6:
                    p(x, height, z, log, axis="z")
                else:
                    p(x, height, z, frame+"_stairs", facing="east" if x < 6 else "west")
            if x in (5, 6, 7):
                f(x, 8, 9, x, 9, 9, "glass")
                p(x, 7, 10, frame+"_slab", type="top")
                p(x, 7, 11, frame+"_stairs", facing="north")
                p(x, 8, 10, "air")
    elif profile == "gable":
        f(5, 9, 9, 7, 9, 9, "glass")
        p(6, 10, 9, "glass")
        p(6, 12, 10, "lantern", hanging="true")
    if job in ("armorer", "toolsmith", "mason", "farmer"):
        f(3, 6, 4, 3, 12, 4, "bricks")
        p(3, 11, 4, "stone_bricks")
        p(3, 13, 4, "brick_slab")
    # Rise along the back wall. Open the deck one tread early so the body
    # clears its edge while stepping up. Glaze the side above the stringer.
    f(5, 5, 2, 7, 5, 2, "air")
    for y in range(1, 6):
        x = 3 + y
        f(x, 1, 2, x, y-1, 3, frame+"_planks")
        p(x, y, 2, frame+"_stairs", facing="east", half="bottom", shape="straight")
        if 5 <= x <= 7:
            f(x, y, 3, x, 4, 3, "glass")
    for x in (4, 8):
        f(x, 1, 3, x, 4, 3, log)
    # Guard the well on the loft side, leaving the east landing open.
    f(4, 6, 3, 8, 6, 3, frame+"_fence")
    p(4, 6, 2, frame+"_fence")
    # Both beds still open onto a common aisle downstairs.
    for x in (7, 9):
        p(x, 1, 4, trim+"_bed", part="head", facing="north")
        p(x, 1, 5, trim+"_bed", part="foot", facing="north")
    p(3, 1, 6, station)
    p(9, 1, 6, detail)
    p(9, 2, 6, "lantern")
    p(6, 4, 4, "lantern", hanging="true")
    p(6, 6, 4, "lantern")
    for x, z in ((4, 5), (5, 5), (4, 4)):
        p(x, 1, z, trim+"_carpet")
    resident(t, 6, 5, name, job)
    return t


def audit_cottage(job, t):
    """Check the fixed, reversible walk from the open street arch to both floors."""
    _, station, style, _, trim, detail = HOMES[job]
    _, stone, frame, _ = STYLES[style]

    def require(pos, *names, **props):
        block = t.blocks.get(pos)
        state = block[0] if block else {}
        name = state.get("Name", "minecraft:air").removeprefix("minecraft:")
        actual = state.get("Properties", {})
        if name not in names or any(actual.get(k) != v for k, v in props.items()):
            raise ValueError(f"{job} at {pos} expected {names} {props}, found {name} {actual}")

    def floor(x, y, z, carpet=False):
        require((x, y, z), "oak_planks", "stone_bricks", stone)
        feet = ("air", trim+"_carpet") if carpet else ("air",)
        require((x, y+1, z), *feet)
        require((x, y+2, z), "air")
        require((x, y+3, z), "air")

    # Street to resident, then west past the workstation and north to the first tread.
    for z in range(11, 4, -1):
        floor(6, 0, z)
    for x in (5, 4, 3):
        floor(x, 0, 5, carpet=x in (4, 5))
    for z in (4, 3, 2):
        floor(3, 0, z)
    require((3, 1, 6), station)
    require((9, 1, 6), detail)
    floor(7, 0, 6)
    for z in (6, 5, 4):
        floor(8, 0, z)
    for x in (7, 9):
        for z, part in ((4, "head"), (5, "foot")):
            require((x, 0, z), "oak_planks")
            require((x, 1, z), trim+"_bed", part=part, facing="north")
            for y in (2, 3):
                require((x, y, z), "air")
    # A body still overlaps this tread as it rises another half block.
    # Reserve three cells above each high edge, including the cut through the deck.
    for x in range(4, 9):
        y = x - 3
        require((x, y, 2), frame+"_stairs", facing="east", half="bottom", shape="straight")
        require((x, y-1, 2), "oak_planks", frame+"_planks")
        for dy in (1, 2, 3):
            require((x, y+dy, 2), "air")
        for h in range(1, 5):
            require((x, h, 3), frame+"_log", frame+"_planks", "glass")
        require((x, 5, 3), "oak_planks")
        require((x, 6, 3), frame+"_fence")
    require((4, 5, 2), "oak_planks")
    require((4, 6, 2), frame+"_fence")
    # Head landing, turn south, then cross the loft away from the stairwell.
    for z in range(2, 7):
        floor(9, 5, z)
    for x in range(8, 2, -1):
        floor(x, 5, 6)


def windmill():
    t = Template(11, 20, 11)
    p, f = t.at, t.fill
    f(3, 0, 0, 7, 0, 10, "stone_bricks")
    # Octagonal taper, two walkable floors and a sail over the pier road.
    for y in range(13):
        r = 4 if y <= 5 else 3
        for x in range(5-r, 6+r):
            for z in range(5-r, 6+r):
                a, b = abs(x-5), abs(z-5)
                if a+b > 2*r-2:
                    continue
                if y in (0, 5, 12):
                    p(x, y, z, "stone_bricks" if y == 0 else "spruce_planks")
                elif max(a, b) == r or a+b == 2*r-2:
                    m = "stone_bricks" if y < 4 else "white_terracotta"
                    if min(a, b) == r-2:
                        m = "spruce_log"
                    elif y in (2, 3, 8, 9) and min(a, b) == 0:
                        m = "glass"
                    p(x, y, z, m)
    for y in range(13, 18):
        r = 17-y
        for x in range(5-r, 6+r):
            for z in range(5-r, 6+r):
                if abs(x-5)+abs(z-5) <= r+max(0, r-1):
                    p(x, y, z, "deepslate_tiles")
    f(5, 1, 1, 5, 3, 1, "air")
    f(5, 1, 9, 5, 3, 9, "air")
    for x in (3, 7):
        p(x, 2, 0, "wall_torch", facing="north")
        p(x, 1, 5, "hay_block")
    f(3, 1, 4, 3, 6, 4, "spruce_log")
    f(4, 1, 4, 4, 6, 4, "ladder", facing="east")
    p(5, 4, 6, "lantern", hanging="true")
    p(5, 6, 6, "lantern")
    f(5, 10, 0, 5, 10, 2, "stripped_oak_log", axis="z")
    for dx, dy in ((1, 0), (0, 1), (-1, 0), (0, -1)):
        for step in range(1, 6):
            x, y = 5+dx*step, 10+dy*step
            p(x, y, 0, "spruce_log", axis="x" if dx else "y")
            if step >= 2:
                p(x-dy, y+dx, 0, "white_wool" if step < 5 else "red_wool")
    p(5, 18, 5, "lightning_rod", facing="up")
    return t


def boathouse():
    t = Template(11, 20, 11)
    p, f = t.at, t.fill
    f(0, 0, 0, 10, 0, 10, "spruce_planks")
    for x in (0, 10):
        for z in (0, 3, 7, 10):
            f(x, 1, z, x, 5, z, "dark_oak_log")
        f(x, 5, 0, x, 5, 10, "stripped_dark_oak_log", axis="z")
        for z in (1, 4, 8):
            f(x, 1, z, x, 2, z+1, "oak_planks")
            f(x, 3, z, x, 4, z+1, "glass")
    for x in range(11):
        y = 5 + min(x, 10-x)
        if x == 5:
            f(x, y, 0, x, y, 10, "dark_oak_log", axis="z")
        else:
            f(x, y, 0, x, y, 10, "brick_stairs", facing="east" if x < 5 else "west")
        if 0 < x < 10:
            f(x, 5, 1, x, y-1, 1, "stripped_oak_log", axis="x")
            f(x, 5, 9, x, y-1, 9, "oak_planks")
    for x in (3, 7):
        f(x, 1, 1, x, 5, 1, "spruce_log")
        f(x, 1, 9, x, 5, 9, "spruce_log")
        p(x, 4, 0, "lantern", hanging="true")
        p(x, 5, 0, "spruce_fence")
        f(x, 1, 3, x, 1, 7, "spruce_slab")
    f(4, 7, 1, 6, 7, 1, "glass")
    f(5, 6, 1, 5, 8, 1, "glass")
    # A clinker hull on trestles with ribs and a folded sail.
    for z in range(2, 9):
        r = min(2, z-2, 8-z)
        f(5-r, 1, z, 5+r, 1, z, "dark_oak_planks")
        for x in (5-r, 5+r):
            p(x, 2, z, "oak_stairs", facing="east" if x > 5 else "west")
    for z in (4, 6):
        f(4, 2, z, 6, 2, z, "spruce_slab", type="top")
    f(5, 2, 5, 5, 6, 5, "spruce_log")
    f(5, 5, 3, 5, 5, 7, "white_wool")
    for x in (1, 9):
        p(x, 1, 8, "lantern")
        p(x, 1, 3, "spruce_planks")
        p(x, 2, 3, "potted_fern")
    return t


def watch(ruin):
    t = Template(11, 20, 10)
    p, f = t.at, t.fill
    f(3, 0, 0, 6, 0, 9, "stone_bricks")
    for x in range(1, 10):
        for z in range(1, 9):
            dx, dz = abs(5-x), min(z-1, 8-z)
            if dx == 4 and dz == 0:
                continue
            p(x, 0, z, "cobblestone")
            if dx != 4 and dz != 0 and not (dx == 3 and dz == 1):
                continue
            h = 11 if not ruin else 2 + ((x*5 + z*11) % 4) + (3 if x <= 4 else 0)
            for y in range(1, h+1):
                brick = "stone_bricks"
                if ruin and (x+y+z) % 3 == 0:
                    brick = "mossy_stone_bricks" if x % 2 else "cracked_stone_bricks"
                if y in (3, 4, 8, 9) and (x == 5 or z == 4):
                    brick = "iron_bars"
                p(x, y, z, brick)
            if ruin and (x+z)%3 == 0:
                p(x, h+1, z, "azalea_leaves", persistent="true")
    f(5, 1, 1, 5, 3, 1, "air")
    f(5, 1, 8, 5, 3, 8, "air")
    for x in (4, 6):
        f(x, 1, 1, x, 3, 1, "chiseled_stone_bricks")
        p(x, 2, 0, "wall_torch", facing="north")
    if ruin:
        for x, z in ((2, 3), (7, 6), (6, 4)):
            p(x, 1, z, "moss_block")
            p(x, 2, z, "azalea")
        p(3, 1, 5, "moss_block")
        p(3, 2, 5, "flowering_azalea")
    else:
        for y in (5, 11):
            f(2, y, 2, 8, y, 7, "spruce_planks")
            p(5, y-1, 5, "lantern", hanging="true")
        f(2, 1, 3, 2, 11, 3, "ladder", facing="east")
        for x in range(11):
            for z in range(10):
                if x in (0, 10) or z in (0, 9):
                    p(x, 11, z, "polished_andesite")
                    p(x, 12, z, "stone_bricks")
                    if (x+z) % 2 == 0:
                        p(x, 13, z, "chiseled_stone_bricks")
        f(7, 12, 6, 7, 17, 6, "spruce_fence")
        f(8, 15, 6, 10, 17, 6, "red_wool")
        f(10, 15, 6, 10, 17, 6, "yellow_wool")
    return t


def build_landfall():
    green = village(modular=True)
    homes = {job:cottage(job) for job in HOMES}
    regional = {"boathouse":boathouse(), "windmill":windmill()}
    rare = {"watchtower":watch(False), "ruin":watch(True)}
    # Verify every legal combination against the same anchor contract used in Java.
    cells = {(x-34, z-34) for x, _, z in green.blocks}
    def reserve(dx, dz, w, d):
        lot = {(x, z) for x in range(dx, dx+w) for z in range(dz, dz+d)}
        assert all(-34 <= x <= 34 and -34 <= z <= 34 for x, z in lot)
        assert not (cells & lot), (dx, dz, cells & lot)
        cells.update(lot)
    for x in (-30, -6, 18):
        reserve(x, -34, 13, 12)
    reserve(-34, 12, 11, 11)
    reserve(24, 5, 11, 10)
    for x in (-34, 24):
        reserve(x, 26, 11, 9)
    for job, t in homes.items():
        assert t.size == (13, 15, 12) and len(t.entities) == 1
        names = [str(state["Name"]) for state, _ in t.blocks.values()]
        assert sum(s.endswith("_bed") for s in names) == 4
        assert names.count("minecraft:"+HOMES[job][1]) == 1
        audit_cottage(job, t)
    assert all(t.size == (11, 20, 11) for t in regional.values())
    assert all(t.size == (11, 20, 10) for t in rare.values())
    for key, t in {"green":green, **homes, **regional, **rare}.items():
        save(key, t)


def cache(t,x,y,z,table):
    t.at(x,y,z,"chest",n.Compound(id=n.String("minecraft:chest"),
        LootTable=n.String("coppermine:chests/landfall/"+table)),facing="south",type="single")


def treasure():
    from structure_loot import item,pool
    folder=DATA/"loot_table/chests/landfall"
    folder.mkdir(parents=True,exist_ok=True)
    for key,prizes in {
        "pilot":["minecraft:feather","minecraft:leather","minecraft:phantom_membrane","minecraft:spyglass"],
        "tinker":["create:shaft","create:cogwheel","create:andesite_alloy","create:copper_sheet"],
        "reef":["minecraft:prismarine_shard","minecraft:nautilus_shell","minecraft:kelp","minecraft:heart_of_the_sea"],
        "garden":["minecraft:sweet_berries","minecraft:cocoa_beans","minecraft:melon_seeds","minecraft:cherry_sapling"],
        "scribe":["minecraft:paper","minecraft:ink_sac","minecraft:book","minecraft:compass"]
    }.items():
        data=dict(type="minecraft:chest",pools=[
            pool(2,3,item("minecraft:bread",6,1,3),item("minecraft:torch",5,2,6),item("minecraft:iron_nugget",4,3,9)),
            pool(1,2,*(item(v,w,1,1 if i>1 else 3) for i,(v,w) in enumerate(zip(prizes,[10,8,5,1]))))])
        (folder/(key+".json")).write_text(json.dumps(data,indent=2)+"\n")


def wreck(sky):
    t=Template(23,20,23)
    p,f=t.at,t.fill
    for z in range(1,22):
        r=min(8,2+min(z,22-z)*2)
        f(11-r,0,z,11+r,0,z,"spruce_planks")
        for x in (11-r,11+r):
            p(x,1,z,"dark_oak_planks")
            if z%3==0: p(x,2,z,"spruce_fence")
    for x in (5,17):
        f(x,1,11,x,15,11,"spruce_log")
        f(x,12,7,x,12,15,"spruce_log",axis="z")
        for y in range(6,12):
            f(x+(1 if y in (8,9) else 0),y,8,x+(1 if y in (8,9) else 0),y,14,
              "red_wool" if y in (7,10) else "white_wool")
        f(x,14,12,x,15,16,"black_wool")
        p(x,14,14,"white_wool")
        if sky:
            for h in range(6):
                r=min(3,1+min(h,5-h))
                f(x-r,13+h,11-r,x+r,13+h,11+r,"orange_wool" if h==2 else "yellow_wool")
    f(5,1,3,17,4,3,"dark_oak_planks")
    f(5,1,6,17,4,6,"spruce_planks")
    for x in (5,17): f(x,1,3,x,4,6,"spruce_log")
    f(4,5,2,18,5,7,"dark_oak_slab")
    f(10,1,6,12,3,6,"iron_bars",east="true",west="true")
    p(11,2,6,"air")  # Peaceful players can show the seal a compass through this slit.
    for x in (7,15):
        p(x,2,7,"lever",face="wall",facing="south")
        p(x,3,6,"redstone_lamp")
    p(14,1,4,"waxed_chiseled_copper")
    p(11,4,6,"redstone_lamp")
    f(9,0,16,13,0,18,"red_wool")
    t.sign(8,1,19,["PIRATE WATCH","Cross red deck","Raise both","deck levers"],standing=True)
    title="The Kite Corsairs" if sky else "Blackwake Salvage"
    definition=dict(schema=1,id="coppermine:"+("kite_corsairs" if sky else "blackwake"),title=title,
        bounds=[-11,-1,-4,11,17,18],trigger=[-3,0,11,3,3,14],
        inputs=[dict(id="port",offset=[-4,1,2]),dict(id="starboard",offset=[4,1,2])],
        nodes=[dict(id="open",op="and",inputs=["port","starboard"])],solution="open",
        waves=[dict(delay=50,guards=[dict(mob="minecraft:husk",offset=[x,0,7],name="Kite Raider" if sky else "Blackwake Deckhand") for x in (-2,2)]),
               dict(delay=50,guards=[dict(mob="minecraft:vindicator",offset=[0,0,5],name="Captain Kestrel" if sky else "Captain Brine")])],
        gate=dict(min=[-1,0,2],max=[1,2,2]),outlet=[3,0,0],
        indicators=[dict(offset=[x,2,2],signal=s) for x,s in ((-4,"port"),(4,"starboard"))]+[dict(offset=[0,3,2],signal="open")])
    p(11,1,4,"coppermine:survey_vault",n.Compound(id=n.String("coppermine:survey_vault"),
      Schematic=n.String(json.dumps(definition,separators=(",",":")))),facing="north")
    save("corsair" if sky else "blackwake",t)


def discoveries():
    treasure()
    for sky in (False,True): wreck(sky)
    for key,table in (("beacon","reef"),("balloon","pilot"),("signal","tinker"),("glasshouse","garden"),
                      ("archive","scribe"),("reef","reef"),("camp","pilot"),("quarry","tinker")):
        t=Template(19,26,19)
        f,p=t.fill,t.at
        if key=="beacon":
            for h in range(17):
                r=3 if h<6 else 2 if h<13 else 3 if h in (13,16) else 2
                for x in range(-r,r+1):
                    for z in range(-r,r+1):
                        if abs(x)+abs(z)>r*2-1: continue
                        if max(abs(x),abs(z))==r or h in (0,13,16):
                            p(9+x,h,9+z,"dark_prismarine" if h in (13,16) else "glass" if h>=14 else
                                "bricks" if h//3%2 else "calcite")
            f(8,1,12,10,3,12,"air")
            f(9,1,7,9,12,7,"ladder",facing="south")
            f(9,6,6,9,12,6,"stone_bricks")
            p(9,13,7,"ladder",facing="south")
            f(9,14,9,9,15,9,"sea_lantern")
            cache(t,10,1,8,table)
        elif key=="balloon":
            f(7,1,7,11,1,11,"spruce_slab",type="top")
            for x in (7,11):
                for z in (7,11): f(x,2,z,x,9,z,"chain")
            for h in range(12):
                radius=math.sqrt(36-(h-5.5)**2)
                for dx in range(-6,7):
                    for dz in range(-6,7):
                        if radius-1.3<math.hypot(dx,dz)<=radius:
                            p(9+dx,8+h,9+dz,"orange_wool" if abs(dx)%3 else "white_wool")
            p(9,7,9,"shroomlight")
            cache(t,9,2,8,table)
        elif key=="signal":
            for x in (6,12):
                for z in (6,12): f(x,1,z,x,12,z,"spruce_log")
            for h in (5,11):
                f(5,h,5,13,h,13,"oak_planks")
                p(9,h,6,"air")
            f(9,1,5,9,12,5,"spruce_log")
            f(9,1,6,9,12,6,"ladder",facing="south")
            f(12,13,12,12,19,12,"spruce_fence")
            f(13,17,12,17,19,12,"red_wool")
            for x in (6,12): p(x,13,6,"lantern")
            cache(t,8,12,10,table)
        elif key in ("glasshouse","archive"):
            for x in (3,15):
                for z in (4,14): f(x,1,z,x,5,z,"stripped_spruce_log")
            for x in range(3,16):
                h=5+min(x-3,15-x)//2
                f(x,h,3,x,h,15,"waxed_cut_copper" if x%3==0 or key=="archive" else "glass")
            for x in (4,14):
                for z in range(5,14,2):
                    f(x,1,z,x,3,z,"bookshelf" if key=="archive" else "moss_block")
                    p(x,4,z,"lantern" if key=="archive" else "flowering_azalea")
            p(9,1,10,"lectern" if key=="archive" else "composter")
            cache(t,9,1,5,table)
        elif key=="reef":
            for i,(x,z) in enumerate(((4,5),(4,13),(14,5),(14,13),(9,4))):
                f(x,1,z,x,4+i,z,"prismarine_bricks")
                p(x,5+i,z,"sea_lantern")
            f(5,0,6,13,0,12,"water")
            f(8,0,8,10,0,10,"dark_prismarine")
            cache(t,9,1,9,table)
        elif key=="camp":
            for x in range(4,13):
                h=1+min(x-4,12-x)
                f(x,h,4,x,h,10,"white_wool" if x%2 else "cyan_wool")
            p(8,1,12,"campfire",lit="true")
            f(11,1,12,11,1,15,"spruce_log",axis="z")
            cache(t,8,1,5,table)
        else:
            for x in range(3,16):
                for z in range(3,11):
                    h=max(0,7-abs(8-x)-abs(5-z))
                    f(x,0,z,x,h,z,"tuff" if x%3 else "andesite")
            f(6,1,5,10,3,12,"air")
            for z in (7,10):
                for x in (6,10): f(x,1,z,x,3,z,"spruce_log")
                f(6,4,z,10,4,z,"spruce_log",axis="x")
                p(8,3,z,"lantern",hanging="true")
            cache(t,8,1,5,table)
        save(key,t)


if __name__=="__main__":
    save("commons",village())
    build_landfall()
    discoveries()
