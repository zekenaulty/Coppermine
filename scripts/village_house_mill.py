"""The village mill house retrofit; called by village_jobs.py.

All coordinates below are the unlifted vanilla coordinates. The dwelling and
industrial mechanism are deliberately separate: the former stays recognizable,
the latter stays at the proven coordinates used by the live production fixture.
"""


def build(v):
    """Keep the mason's home and dress its working mill as a small stone-lined barn.

    The existing wheel, gearing, generator and collection barrel keep their exact
    coordinates. A separate roof and service porch give the work its own silhouette
    without turning the resident's vanilla house into an anonymous machine box.
    """
    House, n = v.House, v.n
    h = House("plains_masons_house_1")
    h.sink()
    h.extend(13)
    h.size[1] = 9  # one extra roof course above the original cottage
    # Home: the stonecutter becomes the quern, the clay pile becomes the kitchen corner and the bed.
    h.swap(4, 1, 6, "stonecutter", "coppermine:millers_quern")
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
    for x in range(7, 13):
        for z in range(0, 9):
            h.fresh(x, 0, z, "cobblestone")
    h.race(9, 2, "south", "east")                         # trough (9,0,2)-(10,0,2)
    # Tower body. Column x = 9 carries the work, the cells around it hold the water and the lava.
    for y in range(1, 5):
        for x in range(8, 11):
            h.fresh(x, y, 8, "stone_bricks")
        h.fresh(8, y, 7, "stone_bricks")
        h.fresh(10, y, 7, "stone_bricks")
        h.fresh(8, y, 6, "stone_bricks")
        h.fresh(10, y, 6, "stone_bricks")
        h.fresh(11, y, 5, "stone_bricks")
    for y in (1, 2, 3):
        h.fresh(9, y, 7, "stone_bricks")
    for y in (1, 2):
        h.fresh(9, y, 6, "stone_bricks")
        h.fresh(9, y, 4, "stone_bricks")
        h.fresh(10, y, 5, "stone_bricks")
    h.fresh(8, 3, 5, "stone_bricks")                       # lintel over the barrel nook
    h.fresh(10, 3, 5, "stone_bricks")                      # under the lava
    h.fresh(8, 4, 5, "stone_bricks")                       # west of the gap
    h.fresh(10, 4, 4, "stone_bricks")                      # north of the lava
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
            h.fresh(x, 5, z, "stone_bricks")

    # The annex has the cottage's plaster panels and oak frame, with a masonry
    # plinth and a nonflammable roof over the generator. Its west service arches
    # stay open beside the new house door and the barrel's collection nook.
    for z in range(3, 9):
        for y in range(1, 6):
            if z in (3, 8):
                h.fresh(12, y, z, "stripped_oak_log", axis="y")
            else:
                h.fresh(12, y, z, "stone_bricks" if y == 1 else "white_terracotta")
    for y in range(1, 5):
        h.fresh(11, y, 8, "stone_bricks" if y == 1 else "white_terracotta")
    for y in (2, 3):
        for z in (4, 6):
            h.put(12, y, z, "glass_pane")
        h.put(11, y, 8, "glass_pane")
    for x in (8, 10, 11):
        h.fresh(x, 3, 3, "polished_andesite")
        h.fresh(x, 4, 3, "glass_pane" if x == 10 else "white_terracotta")

    # Five-wide gable; the stone ceiling beneath it remains intact around the
    # lava. No roof, trim or pane substitutes for a required fluid containment cell.
    for x in range(8, 13):
        y = 5 + min(x - 8, 12 - x)
        for z in range(2, 9):
            if x == 10:
                h.put(x, y, z, "deepslate_tile_slab", type="bottom", waterlogged="false")
            else:
                h.put(x, y, z, "deepslate_tile_stairs", facing="east" if x < 10 else "west",
                      half="bottom", shape="straight", waterlogged="false")
    for z in (3, 8):
        h.fresh(10, 6, z, "stripped_oak_log", axis="y")

    # A narrow loft porch overlooks the visible wheel. The ladder and protected
    # standing space let a player reach the upper gearing without entering the
    # generator. Keep the complete three-block wheel rim clear at z = 2.
    for x in (8, 12):
        for y in (1, 2):
            h.fresh(x, y, 0, "stripped_oak_log", axis="y")
    for x in range(8, 13):
        for z in (0, 1):
            h.fresh(x, 3, z, "stone_brick_slab", type="top", waterlogged="false")
        if x != 11:
            h.fresh(x, 4, 0, "oak_fence")
    for x in (8, 12):
        h.fresh(x, 4, 1, "oak_fence")
    h.put(12, 3, 0, "stripped_oak_log", axis="y")  # full-face backing for the top ladder rung
    for y in range(1, 4):
        h.put(11, y, 0, "ladder", facing="west", waterlogged="false")
    h.fresh(7, 1, 7, "lantern", hanging="false", waterlogged="false")

    h.check("coppermine:millers_quern", "miller")
    h.save("sand_mill")
