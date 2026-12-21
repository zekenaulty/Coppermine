"""The armorer's stone house, extended into a small working crushing mill.

Imported by village_jobs.py. Keep the vanilla dwelling and its entrance, then add a
narrow gabled hall behind it. The mechanism uses ordinary Create parts throughout;
there is no saved speed, generated stock, or compact replacement for the wheels.
"""


def build(v):
    h = v.House("plains_armorer_house_1")
    h.sink()
    h.extend(16)
    h.size[1] = max(h.size[1], 10)

    # The added volume is an authored room, not a sparse decoration overlay:
    # clear grass and foliage that could otherwise remain inside a new hall.
    for x in range(8, 16):
        for y in range(1, 9):
            for z in range(8):
                if h.name(x, y, z) is None:
                    h.put(x, y, z, "air")

    # Preserve the armorer's double entrance, windows, chimney and oak roof. The
    # old furnace niche becomes a sample-breaking bench beside the living room.
    h.swap(4, 1, 6, "blast_furnace", "coppermine:crushers_anvil")
    h.swap(2, 1, 2, "smooth_stone", "crafting_table")
    for z in (3, 4, 5):
        h.swap(6, 1, z, "smooth_stone", "air")
    h.bed(6, 1, 5, "gray", "north")
    h.swap(7, 1, 3, "cobblestone", "oak_door", facing="east", half="lower",
           hinge="left", open="false", powered="false")
    h.swap(7, 2, 3, "glass_pane", "oak_door", facing="east", half="upper",
           hinge="left", open="false", powered="false")
    h.resident(4, 1, 3, "crusher")

    # The frontage stays eight blocks wide. Extend away from the street instead
    # of stealing the neighboring house's plot. A little covered passage joins
    # the new hall to the original back door.
    for x in range(8, 16):
        for z in range(8):
            h.fresh(x, 0, z, "stone_bricks" if z in (0, 7) or x == 15 else "cobblestone")
    for z in (3, 4):
        h.fresh(8, 4, z, "spruce_slab", type="bottom", waterlogged="false")

    # Masonry plinth, timber corner posts and glazed inspection windows. Both
    # long elevations expose the wheels and the return shaft through the walls.
    for x in range(9, 16):
        for z in (0, 7):
            h.fresh(x, 1, z, "stone_bricks")
            for y in (2, 3):
                h.fresh(x, y, z, "stripped_spruce_log" if x in (9, 12, 15) else "glass",
                        **({"axis": "y"} if x in (9, 12, 15) else {}))
            h.fresh(x, 4, z, "stripped_spruce_log", axis="x")
    for x in (9, 15):
        for z in range(1, 7):
            for y in range(1, 4):
                if x == 9 and z == 1 and y < 3:
                    h.fresh(x, y, z, "spruce_door", facing="west",
                            half="lower" if y == 1 else "upper", hinge="left",
                            open="false", powered="false")
                else:
                    h.fresh(x, y, z, "glass" if y > 1 and z in (3, 4) else "stone_bricks")
            h.fresh(x, 4, z, "stripped_spruce_log", axis="z")

    # A full pitched roof, with closed gables and a two-slab ridge. Its height
    # clears the input hopper and makes the crushing hall readable from outside.
    for x in range(9, 16):
        for z in range(8):
            rise = min(z, 7 - z)
            if rise == 3:
                h.fresh(x, 8, z, "spruce_slab", type="bottom", waterlogged="false")
            else:
                h.fresh(x, 5 + rise, z, "spruce_stairs",
                        facing="south" if z < 4 else "north", half="bottom",
                        shape="straight", waterlogged="false")
    for x in (9, 15):
        for y, zs in ((5, range(1, 7)), (6, range(2, 6)), (7, range(3, 5))):
            for z in zs:
                h.fresh(x, y, z, "glass" if y == 6 and z in (3, 4) else "spruce_planks")
    for x in (10, 14):
        h.fresh(x, 5, 1, "chain", axis="y", waterlogged="false")
        h.fresh(x, 4, 1, "lantern", hanging="true", waterlogged="false")

    # A closed two-cell race supplies the entire line. Eastward water under the
    # Z axle produces +8 RPM. Two vertical turns lift it to the rear drive row.
    h.race(11, 6, "north", "east")
    h.machine(11, 1, 5, "create:gearbox", axis="x")
    h.machine(11, 2, 5, "create:shaft", axis="y")
    h.machine(11, 3, 5, "create:gearbox", axis="x")
    h.machine(11, 3, 4, "create:gearbox", axis="y")
    h.machine(12, 3, 4, "create:shaft", axis="x")
    h.machine(13, 3, 4, "create:gearbox", axis="y")

    # The first gearbox drives straight through to the left wheel while its
    # side branch turns into the right wheel. That extra turn gives -8/+8 RPM
    # and a downward working nip. The controller cell must remain empty: Create
    # makes and validates it from the actual wheels once rotation propagates.
    h.machine(11, 3, 3, "create:crushing_wheel", axis="z")
    h.machine(13, 3, 3, "create:crushing_wheel", axis="z")
    h.machine(12, 4, 3, "hopper", facing="down", enabled="true")
    h.machine(12, 2, 3, "hopper", facing="north", enabled="true")
    h.machine(12, 2, 2, "hopper", facing="down", enabled="true")
    h.fresh(12, 1, 2, "barrel", v.n.Compound({"id": v.n.String("minecraft:barrel")}),
            facing="north", open="false")

    # Keep a two-block-high customer aisle along the north window. The barrel
    # opens at its guard rail; nobody needs to stand under the wheel nip to
    # collect products. The high input hopper is reachable from this same aisle.
    for x in (10, 11, 13, 14):
        h.fresh(x, 1, 2, "spruce_fence", east="true", west="true",
                north="false", south="false", waterlogged="false")
    h.check("coppermine:crushers_anvil", "crusher")
    h.save("crushing_house")
