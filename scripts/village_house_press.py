"""The toolsmith's L-shaped house becomes a small, inhabited pressing shop.

Keep the vanilla double entrance, timber walls and crossed gables. The new line fits
inside the existing tall room; only a one-block-deeper lot is needed for the water
race outside the back wall. Coordinates below remain vanilla coordinates, before
House.sink() adds the trough bed under the house.
"""
import json


def _sign(v, lines):
    messages = v.n.List[v.n.String]([v.n.String(json.dumps({"text": line})) for line in lines])
    text = v.n.Compound({"messages": messages, "color": v.n.String("black"),
                         "has_glowing_text": v.n.Byte(0)})
    return v.n.Compound({"id": v.n.String("minecraft:sign"), "front_text": text,
                         "is_waxed": v.n.Byte(1)})


def build(v):
    h = v.House("plains_tool_smith_1")
    h.sink()
    h.extend(10)

    # The old smith's bench and timber shelf become the resident's two worktops.
    # Leave the entire x=5 aisle clear between the double doors and the workbench.
    h.swap(6, 1, 2, "smithing_table", "coppermine:presswrights_bench")
    h.swap(5, 1, 2, "oak_planks", "crafting_table")
    h.bed(6, 1, 8, "cyan", "south")
    h.resident(4, 1, 8, "presswright")

    # One ordinary wheel turns a vertical transmission recessed in the existing
    # wall. The upper gearbox drives the press's horizontal shaft at the same RPM.
    # A depot, two blocks below the press, remains directly reachable from the aisle.
    h.race(8, 5, "west", "south")
    h.swap(7, 1, 5, "oak_planks", "create:gearbox", axis="z")
    h.swap(7, 2, 5, "oak_log", "create:shaft", axis="y")
    h.swap(7, 3, 5, "oak_planks", "create:gearbox", axis="z")
    h.machine(6, 3, 5, "create:mechanical_press", facing="east")
    h.machine(6, 1, 5, "create:depot")

    # The short stone race is visibly contained and has a low guard at its back.
    # It uses the original oak eave as a weather cover instead of a second box roof.
    for z in range(4, 8):
        h.wall(9, 0, z)
        h.fresh(9, 1, z, "cobblestone_wall" if z in (4, 7) else "oak_fence")

    # A shop window makes the moving head and depot readable from the village lane.
    for z, old in ((5, "oak_log"), (6, "oak_planks")):
        h.swap(4, 2, z, old, "glass_pane", north="true", south="true", east="false",
               west="false", waterlogged="false")
    h.swap(7, 2, 6, "oak_log", "glass_pane", north="true", south="true", east="false",
           west="false", waterlogged="false")

    # Copper shoes and a narrow ridge cap identify this metalworking house while
    # preserving the toolsmith's recognizable silhouette and oak roof courses.
    for z in (7, 10):
        h.swap(2, 1, z, "oak_log", "waxed_exposed_cut_copper")
    for (x, y, z), (name, properties, tag) in list(h.blocks.items()):
        if name == "minecraft:oak_stairs" and y == 5 + h.lift and x in (5, 6):
            h.put(x, 5, z, "waxed_exposed_cut_copper_stairs", tag, **properties)
    h.fresh(3, 3, 8, "lantern", hanging="true", waterlogged="false")

    # A visible instruction belongs at the entrance, not in implementation details.
    lines = ["PRESSWRIGHT", "Ingots to sheets", "Use the depot", ""]
    h.swap(1, 2, 7, "wall_torch", "spruce_wall_sign", _sign(v, lines), facing="west", waterlogged="false")

    h.check("coppermine:presswrights_bench", "presswright")
    h.save("pressing_house")
    return h


def refine_washhouse(h, v):
    """Keep the tannery conversion's proven wet line; give its frontage an identity."""
    h.swap(3, 2, 4, "cobblestone", "glass_pane", north="true", south="true", east="false",
           west="false", waterlogged="false")
    # A patinated drip edge distinguishes the wet yard from the dry workshops.
    for z in range(1, 6):
        h.swap(0, 3, z, "oak_slab", "waxed_oxidized_cut_copper_slab", type="bottom", waterlogged="false")
    h.fresh(1, 2, 4, "lantern", hanging="true", waterlogged="false")
    h.fresh(1, 2, 6, "spruce_wall_sign", _sign(v, ["WASH HOUSE", "Wash fines", "on the depot", ""]),
            facing="west", waterlogged="false")


def refine_blast_house(h, v):
    """Retain the weaponsmith's forge and fan, with masonry piers and a brick flue."""
    for z in (0, 4):
        for y in (1, 2, 3):
            h.swap(1, y, z, "oak_fence", "stone_brick_wall")
    for x, z in {(1, z) for z in range(5)} | {(x, 0) for x in range(1, 8)}:
        h.swap(x, 5, z, "smooth_stone_slab", "stone_brick_slab", type="bottom", waterlogged="false")
    for z in (1, 2):
        h.swap(6, 5, z, "cobblestone", "bricks")
    h.swap(6, 6, 1, "cobblestone_wall", "brick_wall")
    h.fresh(2, 3, 2, "lantern", hanging="true", waterlogged="false")
    h.swap(3, 2, 5, "wall_torch", "spruce_wall_sign",
           _sign(v, ["BLAST HOUSE", "Use the depot", "Collect output", ""]), facing="north", waterlogged="false")
