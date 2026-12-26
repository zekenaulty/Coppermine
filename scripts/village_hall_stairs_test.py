"""Read back the occupied Site.hall flights after estate assembly and the workshop Y shift."""
import unittest

import nbtlib as n
from village_astra_build import OUTPUT
from village_studio import cells


# Plot, street Y, east tread X, south landing Z, western bed head X/Z.
HALLS = (
    ("barracks", 0, 28, 26, 15, 17),
    ("mayor", 0, 21, 26, 15, 17),
    ("gate", 0, 9, 26, 4, 17),
    ("inn", 0, 9, 28, 4, 19),
    ("inn", 0, 21, 25, 15, 16),
    ("crushing_house", 1, 16, 29, 5, 18),
    ("dungeon_supply", 1, 16, 25, 5, 16),
    ("freight_yard", 1, 16, 29, 7, 18),
    ("gardener_yard", 1, 16, 29, 7, 16),
    ("lumber_mill", 1, 16, 29, 3, 18),
    ("ore_mill", 1, 16, 25, 5, 16),
    ("refinery_crew", 1, 16, 29, 7, 18),
    ("wash_crusher", 1, 16, 29, 7, 16),
    ("wash_mill", 1, 16, 25, 5, 16),
    ("washhouse", 1, 16, 29, 7, 16),
)


def name(blocks, x, y, z):
    return blocks.get((x,y,z), ({}, None))[0].get("Name", "")


def level_walk(blocks, y, start):
    """Reversible floor connections only. Never step onto furniture or use a ladder."""
    todo, seen = [start], set()
    while todo:
        x,z = todo.pop()
        if (x,z) in seen:
            continue
        floor = name(blocks,x,y,z)
        if not (floor.endswith("_planks") or floor in ("minecraft:andesite", "minecraft:polished_andesite",
                    "minecraft:stone_bricks", "minecraft:deepslate_bricks", "minecraft:jigsaw")):
            continue
        feet = name(blocks,x,y+1,z)
        if feet and not feet.endswith("_carpet"):
            continue
        if (x,y+2,z) in blocks or (feet and (x,y+3,z) in blocks):
            continue
        seen.add((x,z))
        todo.extend(((x-1,z), (x+1,z), (x,z-1), (x,z+1)))
    return seen


class HallStairs(unittest.TestCase):
    def assert_hall(self, blocks, grade, east, landing, bed_x, bed_z):
        # The wide sleeping halls rise north towards the bedroom.
        reverse = east != 9
        bottom, landing = (landing,landing-7) if reverse else (landing-7,landing)
        top = grade+6
        street = level_walk(blocks, grade, (22,0))
        room = level_walk(blocks, top, (east,landing))
        for x in (east-1,east):
            self.assertTrue((x,bottom) in street, (x,grade,bottom))
            self.assertTrue((x,landing) in room, (x,top,landing))
            for step in range(7):
                y,z = grade+step,bottom-step if reverse else bottom+step
                # Include the low side of each transition in both directions.
                for dy in range(1, 3 if step == 6 else 4):
                    self.assertFalse((x,y+dy,z) in blocks, (x,y+dy,z))
                if not step:
                    continue
                pos = x,y,z
                self.assertTrue(name(blocks,*pos).endswith("_stairs"), pos)
                props = blocks[pos][0]["Properties"]
                self.assertEqual(props["facing"], "north" if reverse else "south", pos)
                self.assertEqual(props.get("half","bottom"), "bottom", pos)
                self.assertEqual(props.get("shape","straight"), "straight", pos)
                self.assertTrue(name(blocks,x,y-1,z).endswith(("_planks","polished_andesite")), pos)
        for z in range(bottom,landing,-1 if reverse else 1):
            for x in range(east-2,east+2) if z == bottom else (east-2,east+1):
                self.assertEqual(name(blocks,x,top+1,z), "minecraft:spruce_fence", (x,top+1,z))
        if reverse:
            for y in range(1,6):
                for z in range(landing+1,bottom):
                    self.assertTrue(name(blocks,east-2,grade+y,z).endswith(("_planks",":glass")))
        for z,part in ((bed_z,"head"), (bed_z+1,"foot")):
            self.assertTrue((bed_x+1,z) in room, (bed_x+1,top,z))
            for x in (bed_x,bed_x+2):
                self.assertEqual(name(blocks,x,top+1,z), "minecraft:red_bed")
                bed = blocks[x,top+1,z][0]["Properties"]
                self.assertEqual((bed["part"],bed["facing"]), (part,"north"))
        if grade:
            # The ten workshop halls keep a separate ladder to the service attic.
            centre = (bed_x-1+18)//2
            x,z = centre+1,bed_z+3
            self.assertTrue((x,z+1) in room, (x,top,z+1))
            for y in range(8,14):
                self.assertEqual(name(blocks,x,y,z), "minecraft:ladder")
                self.assertEqual(blocks[x,y,z][0]["Properties"]["facing"], "south")
                self.assertTrue(name(blocks,x,y,z-1).endswith("_log"))
            self.assertIn((x,z+1), level_walk(blocks, 13, (x,z+1)))
            for y in (14,15):
                self.assertFalse((x,y,z) in blocks, (x,y,z))

    def test_street_to_beds_and_back(self):
        for key,*hall in HALLS:
            with self.subTest(plot=key, hall=hall):
                self.assert_hall(cells(n.load(OUTPUT/(key+".nbt"))), *hall)

    def test_barracks_worksurfaces_clear_of_partition(self):
        blocks = cells(n.load(OUTPUT/"barracks.nbt"))
        room = level_walk(blocks, 0, (22,0))
        for x,work in enumerate(("smoker", "crafting_table", "barrel"), 23):
            self.assertEqual(name(blocks,x,1,24), "minecraft:"+work)
            self.assertTrue((x,23) in room)
            self.assertTrue((x,22) in room)
            self.assertTrue(name(blocks,x,1,21).endswith("_planks"))
            self.assertTrue(name(blocks,x,1,20).endswith("_stairs"))

    def test_blocked_join_is_not_a_route_to_the_gate_west_wing(self):
        blocks = cells(n.load(OUTPUT/"gate.nbt"))
        for z in range(20,23):
            for y in (3,4):
                self.assertEqual(name(blocks,15,y,z), "minecraft:barrel")
            for y in (1,2):
                self.assertEqual(name(blocks,15,y,z), "")
                blocks[15,y,z] = ({"Name":"minecraft:barrel"}, None)
        with self.assertRaises(AssertionError):
            self.assert_hall(blocks, 0, 9, 26, 4, 17)

    def test_rejects_damaged_workshop_routes(self):
        original = cells(n.load(OUTPUT/"ore_mill.nbt"))
        for pos,replacement in (((14,8,20),None), ((15,7,19),original[15,6,19]),
                                ((16,4,25),original[16,1,25]), ((15,8,18),original[15,1,18]),
                                ((12,11,19),None), ((12,14,20),original[12,13,20])):
            with self.subTest(pos=pos):
                blocks = original.copy()
                if replacement is None:
                    del blocks[pos]
                else:
                    blocks[pos] = replacement
                with self.assertRaises(AssertionError):
                    self.assert_hall(blocks, 1, 16, 25, 5, 16)


if __name__ == "__main__":
    unittest.main()
