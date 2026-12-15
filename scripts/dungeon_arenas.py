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
        data = n.Compound({"id": n.String("mycraft:survey_vault"),
                           "Schematic": n.String(json.dumps(definition, separators=(",", ":")))})
        t.at(*seal, "mycraft:survey_vault", data, facing="north")
        t.save(name)
