"""The shared catalog must produce exact personal gates and identical quest-book purchases."""

import copy
import json
import unittest

import quests


class MaterialsShelf(unittest.TestCase):
    def setUp(self):
        self.shop = quests.load(quests.RES / "mycraft/copperline/shop.json")

    def test_every_metal_form_has_an_independent_native_discovery(self):
        materials = [o for o in self.shop["offers"] if o["shelf"] == "materials"]
        expected = {
            "minecraft:copper_ingot", "create:copper_sheet",
            "minecraft:iron_ingot", "create:iron_sheet",
            "minecraft:gold_ingot", "create:golden_sheet",
            "minecraft:netherite_ingot", "mycraft:netherite_sheet",
            "create:zinc_ingot", "mycraft:zinc_sheet",
            "create:brass_ingot", "create:brass_sheet",
            "mycraft:tin_ingot", "mycraft:tin_sheet",
            "mycraft:bronze_ingot", "mycraft:bronze_sheet",
            "mycraft:rose_gold_ingot", "mycraft:rose_gold_sheet",
            "mycraft:steel_ingot", "mycraft:steel_sheet",
            "minecraft:diamond", "minecraft:emerald",
        }
        self.assertEqual({o["item"] for o in materials}, expected)
        self.assertEqual(len(materials), len(expected))
        generated = quests.shop_advancements(self.shop)
        for offer in materials:
            with self.subTest(item=offer["item"]):
                self.assertEqual(offer["count"], 1)
                self.assertGreater(offer["cost"], 0)
                path = "mycraft/advancement/" + quests.discovery_fact(offer["item"]).split(":", 1)[1] + ".json"
                if offer["item"] == "minecraft:emerald":
                    self.assertFalse(offer.get("unlock"))
                    self.assertNotIn(path, generated)
                    self.assertNotIn(f"mycraft/advancement/shop/offer/{offer['id']}.json", generated)
                    continue
                self.assertEqual(offer["unlock"], ["obtained:" + offer["item"]])
                fact = json.loads(generated[path])
                self.assertEqual(fact, {"criteria": {"witnessed": {
                    "trigger": "minecraft:inventory_changed",
                    "conditions": {"items": [{"items": [offer["item"]]}]},
                }}})
                self.assertTrue(offer.get("requirement"))

    def test_book_cards_use_server_purchase_routes_and_only_stock_gates(self):
        lang = {}
        book = quests.shelf_chapter(self.shop, quests.stable_id, lang)
        cards = {q["id"]: q for q in book["quests"]}
        header = cards[quests.stable_id("quest/supply_shelf.materials")]
        self.assertEqual(header["tasks"][0]["advancement"], quests.SHOP_FACT)
        self.assertIn("/copperline shop materials", "".join(lang[f"quest.{header['id']}.quest_desc"]))
        for offer in (o for o in self.shop["offers"] if o["shelf"] == "materials"):
            card = cards[quests.stable_id("quest/supply_shelf.offer." + offer["id"])]
            self.assertNotIn("rewards", card)
            self.assertEqual(card["tasks"][0]["type"], "advancement")
            self.assertEqual(card["tasks"][0]["advancement"],
                             quests.stock_fact(offer) if offer.get("unlock") else quests.SHOP_FACT)
            self.assertEqual(card.get("invisible", False), bool(offer.get("unlock")))
            components = json.loads(lang[f"quest.{card['id']}.quest_desc"][0])
            commands = [c["clickEvent"]["value"] for c in components if "clickEvent" in c]
            base = "/copperline shop buy " + offer["id"]
            self.assertEqual(commands, [base, base + " 4", base + " stack"])

    def test_discovery_deduplicates_exact_items_and_rejects_invalid_paths(self):
        sample = {"offers": [
            {"id": "one", "unlock": ["obtained:mycraft:bronze_ingot"]},
            {"id": "two", "unlock": ["obtained:mycraft:bronze_ingot+building:3"]},
        ]}
        files = quests.shop_advancements(sample)
        self.assertEqual(sum("/discovered/" in path for path in files), 1)
        for bad in ("bronze_ingot", "mycraft:../escape", "..:escape", "minecraft:", "minecraft:Iron_Ingot"):
            with self.subTest(item=bad), self.assertRaises(quests.Invalid):
                malformed = copy.deepcopy(sample)
                malformed["offers"][0]["unlock"] = ["obtained:" + bad]
                quests.shop_advancements(malformed)

    def test_existing_cobblestone_anchor_stays_unchanged(self):
        offer = next(o for o in self.shop["offers"] if o["id"] == "cobble")
        self.assertEqual((offer["item"], offer["count"], offer["cost"]), ("minecraft:cobblestone", 16, 24))
        self.assertFalse(offer.get("unlock"))


if __name__ == "__main__":
    unittest.main()
