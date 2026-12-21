"""Native Underworks fight halls. Coordinates are shared with the embedded encounter stencils."""
import json

import nbtlib as n


def bell_foundry(t):
    # Three ranks of copper seats frame the ring. The back row is reachable from the ends.
    for z, step, face in ((3, 1, "north"), (27, -1, "south")):
        for i in range(3):
            row = z + i * step
            for x in range(12, 28):
                if x in (18, 19):
                    continue
                height = 3 - i
                t.fill(x, 1, row, x, height, row, "cut_copper")
                t.at(x, height, row, "cut_copper_stairs", facing=face)
    # A cast bell hangs high over the main lane. Its flared skirt leaves the clapper visible below.
    for x in (15, 25):
        t.fill(x, 9, 4, x, 9, 26, "stripped_dark_oak_log", axis="z")
    t.fill(15, 9, 15, 25, 9, 15, "waxed_exposed_cut_copper")
    t.at(20, 8, 15, "chain", axis="y")
    t.fill(19, 7, 14, 21, 7, 16, "waxed_cut_copper")
    for x in range(18, 23):
        for z in range(13, 18):
            if x in (18, 22) or z in (13, 17):
                t.at(x, 6, z, "waxed_cut_copper_slab", type="top")
    t.at(20, 6, 15, "chain", axis="y")
    t.at(20, 5, 15, "raw_iron_block")
    for x, z in ((13, 9), (13, 21), (26, 9), (26, 21)):
        t.fill(x, 1, z, x, 2, z, "waxed_exposed_cut_copper")
        t.at(x, 3, z, "cut_copper_slab", type="bottom")


def cinder_market(t):
    for x, z in ((11, 4), (27, 24)):
        t.fill(x - 1, 1, z - 1, x + 1, 2, z + 1, "polished_blackstone_bricks")
        t.at(x, 2, z, "chiseled_polished_blackstone")
    # Rooftops of the abandoned bidding stalls give cover from the two fire balconies.
    for x, z, awning in ((13, 6, "red_terracotta"), (21, 22, "yellow_terracotta")):
        for dx in range(5):
            for dz in range(3):
                t.at(x + dx, 4, z + dz, awning if dx % 2 == 0 else "smooth_sandstone")
        for dx in (0, 4):
            for dz in (0, 2):
                t.fill(x + dx, 1, z + dz, x + dx, 3, z + dz, "polished_blackstone_wall")
        t.fill(x + 1, 1, z, x + 3, 1, z, "polished_basalt", axis="x")
    for x, z in ((17, 4), (26, 26)):
        t.fill(x - 1, 1, z - 1, x + 1, 1, z + 1, "polished_blackstone_bricks")
        for dx, dz in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            t.at(x + dx, 2, z + dz, "iron_bars")
        t.at(x, 2, z, "shroomlight")
        t.at(x, 3, z, "iron_trapdoor", half="bottom", facing="north", open="false")
    for x in (14, 22, 28):
        t.fill(x, 8, 3, x, 8, 27, "polished_basalt", axis="z")
        for z in (9, 20):
            t.at(x, 7, z, "chain", axis="y")
            t.at(x, 6, z, "soul_lantern", hanging="true")


def street_fronts(t, bell):
    """Carved arcades on the two long elevations. The glass always fills the original wall."""
    stone = "polished_tuff" if bell else "polished_basalt"
    cap = "chiseled_tuff_bricks" if bell else "chiseled_polished_blackstone"
    metal = "waxed_exposed_cut_copper" if bell else "red_nether_bricks"
    coping = "waxed_weathered_cut_copper" if bell else "polished_blackstone_bricks"
    stairs = "waxed_weathered_cut_copper_stairs" if bell else "polished_blackstone_brick_stairs"
    lamp = "ochre_froglight" if bell else "shroomlight"
    glass = "cyan_stained_glass" if bell else "orange_stained_glass"
    # Six-block enamel panels read from the other end of the cavern, even under the upper viaduct.
    emblem = ("..**..", ".++++.", ".+**+.", ".+**+.", ".+**+.", "++++++", "..**..") if bell else (
        "...+..", "..++..", ".+++.+", ".+*+++", "++**++", "+****+", ".++++.")
    enamel = {".": "deepslate_tiles", "+": "waxed_cut_copper" if bell else "red_nether_bricks", "*": lamp}
    for z, outer, inward in ((1, 0, "south"), (29, 30, "north")):
        # Project the bases, ribs and eaves one block beyond the window plane.
        t.fill(8, 0, outer, 31, 1, outer, "deepslate_bricks")
        t.fill(8, 2, outer, 31, 2, outer, stairs, facing=inward)
        t.fill(8, 10, outer, 31, 10, outer, stairs, facing=inward, half="top")
        t.fill(8, 11, outer, 31, 11, outer, coping)
        for x in (8, 13, 16, 23, 26, 31):
            t.fill(x, 1, outer, x, 10, outer, stone)
            for y in (1, 9, 11):
                t.at(x, y, outer, cap)
            for y in (2, 8, 10):
                t.at(x, y, outer, metal)
        for x in (10, 14, 24, 28):
            # A paired lancet with a luminous sill, arched transom and a projecting hood.
            for dx in (0, 1):
                t.fill(x + dx, 3, z, x + dx, 8, z, glass)
                for y in (3, 7):
                    t.at(x + dx, y, z, lamp)
                    t.at(x + dx, y, outer, "waxed_copper_grate")
                t.at(x + dx, 9, outer, stairs, facing="east" if dx == 0 else "west", half="top")
                t.at(x + dx, 9, z, metal)
            if x in (10, 28):
                for edge in (x - 1, x + 2):
                    t.fill(edge, 3, z, edge, 8, z, stone)
                    t.at(edge, 8, outer, cap)
        for row, line in enumerate(emblem):
            for col, pixel in enumerate(line):
                t.at(17 + col, 9 - row, z, enamel[pixel])
        for x in (16, 23):
            t.at(x, 12, outer, coping + "_slab" if bell else "polished_blackstone_brick_slab")
        # Low shoulders carry smaller versions of the lit shop windows around each wing.
        for left, right, front, top in ((0, 7, 9, 5), (32, 40, 6, 7)):
            side = front if z == 1 else 30 - front
            face = side + outer - z
            t.fill(left, 0, face, right, 1, face, "deepslate_bricks")
            t.fill(left, top, face, right, top, face, stairs, facing=inward, half="top")
            for x in (left, (left + right) // 2, right):
                t.fill(x, 2, face, x, top, face, stone)
                t.at(x, top, face, cap)
            for x in (left + 2, right - 2):
                t.fill(x, 2, side, x, top - 1, side, glass)
                t.at(x, top - 1, side, lamp)
                t.at(x, top - 1, face, "waxed_copper_grate")

    # Break up the wings from the entrance and rear approaches. Keep the five-wide doorway clear.
    for z in (9, 12, 18, 21):
        t.fill(0, 1, z, 0, 5, z, stone)
        t.at(0, 4, z, cap)
        t.at(0, 5, z, metal)
    for z in (10, 11, 19, 20):
        t.fill(0, 2, z, 0, 4, z, glass)
        t.at(0, 3, z, lamp)
    for z in range(9, 22):
        rise = min(3, (z - 9) // 2, (21 - z) // 2)
        t.fill(0, 6 + rise, z, 7, 6 + rise, z, coping)
        t.fill(0, 5, z, 0, 5 + rise, z, metal)
    t.at(0, 6, 15, lamp)
    for z in (6, 10, 14, 16, 20, 24):
        t.fill(40, 1, z, 40, 7, z, stone)
        t.at(40, 6, z, cap)
    for z in (8, 12, 18, 22):
        t.fill(40, 3, z, 40, 6, z, glass)
        t.at(40, 5, z, lamp)
    # Buttresses return around the tall end walls, then terminate in low ribs on the roof.
    for x, outside, top in ((8, 7, 6), (31, 32, 8)):
        for z in (1, 5, 25, 29):
            t.fill(outside, 0, z, outside, 10, z, stone)
            t.at(outside, 2, z, metal)
            t.at(outside, 8, z, cap)
            t.at(outside, 10, z, lamp)
        for z in (3, 27):
            t.fill(x, 3, z, x, 8, z, glass)
            t.at(x, 6, z, lamp)
        for z in (11, 15, 19):
            t.fill(x, top + 1, z, x, 10, z, metal)
            t.at(x, 10, z, lamp)
        t.fill(outside, 11, 1, outside, 11, 29, coping)
    for x in (8, 13, 16, 23, 26, 31):
        t.fill(x, 12, 1, x, 12, 29, "waxed_weathered_cut_copper_slab" if bell else "polished_blackstone_brick_slab")


def generate(Template, room, content):
    for name in ("bellfoundry_ring", "cinder_exchange"):
        definition = json.loads((content / (name + ".json")).read_text(encoding="utf-8"))
        bell = name == "bellfoundry_ring"
        wall = "tuff_bricks" if bell else "polished_blackstone_bricks"
        floor = "polished_tuff" if bell else "deepslate_tiles"
        trim = "waxed_exposed_cut_copper" if bell else "red_nether_bricks"
        t = Template(41, 13, 31)
        room(t, (0, 9, 9, 21), 5, wall, floor, trim)
        room(t, (8, 1, 31, 29), 10, wall, floor, "deepslate_tiles")
        room(t, (31, 6, 40, 24), 7, wall, floor, trim)
        for x in (0, 8, 9):
            t.fill(x, 1, 13, x, 4, 17, "air")
        for x in (0, 8):
            t.fill(x, 5, 12, x, 5, 18, trim)
        # A floor line guides a retreat. Each marked lane has room for the widest guardian.
        for x in range(9, 31):
            for z in (10, 20):
                t.at(x, 0, z, trim if x % 4 else "chiseled_copper")
        for x in (12, 26):
            t.fill(x, 0, 10, x, 0, 20, trim)
        for x in (14, 20, 26):
            for z in (10, 20):
                t.at(x, 0, z, "ochre_froglight" if bell else "shroomlight")
        if bell:
            bell_foundry(t)
        else:
            cinder_market(t)
        for x in (9, 30):
            for z in (3, 27):
                t.fill(x, 1, z, x, 8, z, wall)
                t.at(x, 9, z, "ochre_froglight", axis="y")
        # Raised strongroom. The bars are its only exit to the ring; the entrance behind the crew stays open.
        t.fill(31, 0, 7, 39, 2, 23, floor)
        t.fill(31, 3, 13, 31, 6, 17, "air")
        for x, height in ((29, 1), (30, 2)):
            t.fill(x, 1, 13, x, height, 17, floor)
            t.fill(x, height, 13, x, height, 17, "polished_blackstone_stairs", facing="east")
        t.fill(31, 3, 13, 31, 5, 17, "iron_bars")
        t.fill(31, 6, 13, 31, 6, 17, trim)
        for z in (8, 11, 19, 22):
            t.fill(36, 3, z, 38, 3, z, "waxed_cut_copper" if bell else "gilded_blackstone")
            t.at(38, 4, z, "chiseled_copper")
            t.at(37, 4, z, "lightning_rod", facing="up")
        for z in (9, 21):
            t.at(34, 4, z, "chain", axis="y")
            t.fill(34, 5, z, 34, 7, z, "chain", axis="y")
            t.at(34, 3, z, "lantern", hanging="true")
        # Two assay windows frame the trophy plinth. The lamps in the middle light on victory.
        for z in (10, 20):
            t.fill(39, 4, z-1, 39, 6, z+1, "cut_copper" if bell else "gilded_blackstone")
            t.at(39, 5, z, "ochre_froglight")
            t.at(38, 5, z, "yellow_stained_glass" if bell else "orange_stained_glass")
            t.at(37, 4, z, "decorated_pot")
        street_fronts(t, bell)
        seal = (35, 3, 14)
        def at(offset):
            return tuple(a + b for a, b in zip(seal, offset))
        for wave in definition["waves"]:
            for guard in wave["guards"]:
                x, y, z = at(guard["offset"])
                t.at(x, y - 1, z, "chiseled_copper" if bell else "chiseled_polished_blackstone")
        x, y, z = at(definition["inputs"][0]["offset"])
        t.at(x, y, z, trim)
        t.at(x, y + 1, z, "lever", face="floor", facing="south", powered="false")
        t.sign(x - 1, y, z, ["RING BRAKE" if bell else "AUCTION LAMPS", "Raise the lever", "to call the", "second round."], facing="west")
        t.sign(2, 1, 12, ["BELLFOUNDRY" if bell else "CINDER EXCHANGE", "A hosted bout", "Speak with the", "ring steward."], facing="west", standing=True)
        t.sign(6, 1, 18, ["RING CONTRACT", "Use: hear terms", "Sneak + use:", "accept the bout"], facing="west", standing=True)
        t.sign(33, 3, 16, ["CHAMPION'S CUT", "Open the seal.", "Take the purse", "and the trophy."], standing=True)
        for indicator in definition["indicators"]:
            t.at(*at(indicator["offset"]), "redstone_lamp", lit="false")
        t.at(*at(definition["outlet"]), "waxed_chiseled_copper")
        for z in (15, 17):
            t.at(37, 3, z, "redstone_lamp", lit="false")
        t.at(37, 4, 16, "redstone_lamp", lit="false")
        data = n.Compound({"id": n.String("coppermine:survey_vault"),
                           "Schematic": n.String(json.dumps(definition, separators=(",", ":")))})
        t.at(*seal, "coppermine:survey_vault", data, facing="north")
        t.save(name)
