"""Offline readback of packaged lots, worker identity and network coverage."""
import json
import unittest
import nbtlib as n
from village_astra import BASE, DOC, MODEL, batches, inventory
from village_astra_build import BOOK, OUTPUT
from village_studio import cells


class Atlas(unittest.TestCase):
    def test_cast(self):
        book=json.loads(BOOK.read_text())
        self.assertEqual(len(book["plots"]),37)
        self.assertEqual(len({v["resident"] for v in book["plots"].values()}),37)
        for key,d in book["plots"].items():
            template=n.load(OUTPUT/(key+".nbt"))
            e,=template["entities"]
            self.assertEqual(json.loads(e["nbt"]["CustomName"])["text"],d["resident"])
            self.assertTrue(d["daily"] and d["handoff"])
            blocks=cells(template)
            x,y,z=map(int,e["blockPos"])
            self.assertNotIn((x,y+1,z),blocks,key)
            for z in range(1,10):
                for y in (1,2):
                    self.assertNotIn((22,y+d["grade"],z),blocks,key)
        for name,region in book["regions"].items():
            self.assertEqual(set(region["plots"]),set(book["plots"]))
            self.assertEqual(len(set(map(tuple,region["plots"].values()))),37)
            self.assertEqual({v["role"] for v in region["towers"].values()},
                             {"archive","infirmary","bakehouse","granary","workshop","dormitory"})
            self.assertTrue(all(3<=max(abs(x),abs(z))<=4 for x,z in region["plots"].values()))
            self.assertTrue((OUTPUT/(name+".nbt")).is_file())

    def test_machinery(self):
        for row in inventory():
            old=n.load(BASE.parent/row["source"])
            new=n.load(OUTPUT/(row["id"]+".nbt"))
            source=cells(old)
            target=cells(new)
            door,=[p for p,(_,tag) in source.items() if tag and tag.get("name")=="minecraft:building_entrance"]
            for (x,y,z),cell in source.items():
                self.assertEqual(target.get((27+x,1-door[1]+y,14+z)),cell,(row["id"],x,y,z))
            if old["entities"]:
                self.assertEqual(old["entities"][0]["nbt"]["VillagerData"],new["entities"][0]["nbt"]["VillagerData"])
            for (x,y,z),cell in target.items():
                if 27<=x<27+row["size"][0] and 14<=z<14+row["size"][2] and 1-door[1]<=y<1-door[1]+row["size"][1]:
                    self.assertIn((x-27,y-1+door[1],z-14),source)

    def test_queue(self):
        for index,(kind,rows) in enumerate(batches(),1):
            receipt=json.loads((DOC/f"{index:02}_{kind}.receipt.json").read_text())
            self.assertEqual((receipt["model"],receipt["reasoning"],receipt["status"]),(MODEL,"xhigh","completed"))
            plans=json.loads((DOC/f"{index:02}_{kind}.json").read_text())["designs"]
            self.assertEqual(set(plans),{r["id"] for r in rows})


if __name__=="__main__":
    unittest.main()
