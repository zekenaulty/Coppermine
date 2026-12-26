"""Walk the east inn tower in the authoring cells and the four shipped Astra copies."""
import json
import unittest

import nbtlib as n
from village_astra_build import DOC, LANDMARKS, OUTPUT
from village_landmarks import OPTIONS, Site
from village_studio import cells


class InnStairs(unittest.TestCase):
    def assert_clear(self, blocks, x, y, z, height=2):
        for h in range(y+1, y+height+1):
            self.assertFalse((x,h,z) in blocks, (x,h,z))

    def assert_level(self, blocks, x, y, z):
        floor = blocks.get((x,y,z), ({}, None))[0].get("Name", "")
        self.assertIn(floor, ("minecraft:oak_planks", "minecraft:polished_andesite",
                              "minecraft:andesite", "minecraft:stone_bricks", "minecraft:jigsaw"), (x,y,z))
        self.assert_clear(blocks, x, y, z)

    def assert_approach(self, blocks):
        # Use the hall's side passage. The north tower arch has no street.
        for z in range(19):
            self.assert_level(blocks, 22, 0, z)
        for x in range(22, 30):
            self.assert_level(blocks, x, 0, 18)
        for z in range(18, 22):
            self.assert_level(blocks, 29, 0, z)
        for x in range(29, 38):
            self.assert_level(blocks, x, 0, 21)

    def assert_tower(self, blocks, cz=24, deck=False):
        ladders = {p for p,(s,_) in blocks.items() if s["Name"] == "minecraft:ladder"}
        self.assertEqual(ladders, {(37,y,cz+2) for y in range(16,19)} if deck else set())
        for base, rise in ((0,6), (6,6), (12,3), (15,0)):
            # Each return aisle links the landing, both bed halves and the barrel.
            for z in range(cz-4, cz+(4 if base < 15 else 2)):
                self.assert_level(blocks, 37, base, z)
            for z, part in ((cz-2,"head"), (cz-1,"foot")):
                self.assert_level(blocks, 36, base, z)
                bed = blocks[35,base+1,z][0]
                self.assertEqual(bed["Name"], "minecraft:green_bed")
                self.assertEqual((bed["Properties"]["part"], bed["Properties"]["facing"]), (part,"north"))
            self.assertEqual(blocks[38,base+1,cz][0]["Name"], "minecraft:barrel")
            if not rise:
                break
            for x in range(37,41):
                self.assert_level(blocks, x, base, cz-4)
                self.assert_level(blocks, x, base+rise, cz+(3 if rise == 6 else 1))
            for x in (39,40):
                self.assert_level(blocks, x, base+rise, cz-3+rise)
                for step in range(1,rise+1):
                    y,z = base+step,cz-4+step
                    tread = blocks.get((x,y,z), ({}, None))[0]
                    self.assertEqual(tread.get("Name"), "minecraft:oak_stairs", (x,y,z))
                    self.assertEqual(tread["Properties"], dict(facing="south",half="bottom",shape="straight"))
                    self.assertEqual(blocks[x,y-1,z][0]["Name"], "minecraft:oak_planks")
                    # In both directions a body straddles each riser. The lower
                    # cell needs one more block clear, including at the first step.
                    self.assert_clear(blocks, x, y-1, z-1, 3)
                    self.assert_clear(blocks, x, y, z)
        guards = {(x,y,z) for x in (38,41) for y in range(1,15) for z in range(cz-3,cz+3)}
        for y in (16,17):
            guards.update((x,y,z) for x in (38,41) for z in range(cz-4,cz))
            guards.update((x,y,cz-5) for x in (39,40))
        for p in guards:
            self.assertIn(blocks.get(p, ({}, None))[0].get("Name"),
                          ("minecraft:oak_planks","minecraft:light_blue_stained_glass","minecraft:barrel"), p)

    def test_shipped_estate_and_fort_centres(self):
        inn = cells(n.load(OUTPUT/"inn.nbt"))
        self.assert_approach(inn)
        self.assert_tower(inn)
        for region in ("crown","highland","river"):
            with self.subTest(region=region):
                lot = json.loads((DOC/f"{region}_layout.json").read_text())["inn"]
                self.assertEqual(lot["turns"], 0)
                dx,dy,dz = lot["origin"]
                blocks = {(x-dx,y-dy,z-dz): cell for (x,y,z),cell in cells(n.load(OUTPUT/f"{region}.nbt")).items()
                          if dx <= x < dx+45 and dz <= z < dz+39}
                self.assert_approach(blocks)
                self.assert_tower(blocks)

    def test_all_tower_variants(self):
        for cap in OPTIONS["east_tower"]:
            for siting,cz in (("forward",17), ("recessed",24)):
                with self.subTest(cap=cap, siting=siting):
                    site = Site("inn", dict(LANDMARKS["inn"], east_tower=cap, tower_siting=siting))
                    site.tower()
                    self.assert_tower(site.blocks, cz, cap == "battlements")

    def test_bad_step_low_beam_blocked_landings_and_missing_guard(self):
        for pos,block,props in (((39,8,22),"oak_stairs",dict(facing="north",half="bottom",shape="straight")),
                                ((40,15,20),"oak_planks",{}), ((39,1,20),"barrel",{}),
                                ((40,16,24),"barrel",{}), ((38,16,22),None,{})):
            with self.subTest(pos=pos):
                site = Site("inn", LANDMARKS["inn"])
                site.tower()
                site.put(*pos, block, **props)
                with self.assertRaises(AssertionError):
                    self.assert_tower(site.blocks)


if __name__ == "__main__":
    unittest.main()
