"""The shared catalog must produce exact personal gates and identical quest-book purchases."""

from collections import Counter
import copy
import hashlib
import json
import re
import unittest

import quests


def committed(path):
    """A file's bytes as Git stores them (LF), whatever line endings the checkout uses."""
    return path.read_bytes().replace(b"\r\n", b"\n")


def discovery(offer):
    """Sheets also need one pressing by the player or team. A sheet already on sale to a player stays on sale (#935)."""
    held = "obtained:" + offer["item"]
    return [held + "+fact:works/pressing", "fact:shop/offer/" + offer["id"]] if offer["id"].endswith("_sheet") else [held]


class MaterialsShelf(unittest.TestCase):
    def setUp(self):
        self.shop = quests.load(quests.RES / "coppermine/copperline/shop.json")

    def test_every_metal_form_has_an_independent_native_discovery(self):
        materials = [o for o in self.shop["offers"] if o["shelf"] == "materials"]
        expected = {
            "minecraft:copper_ingot", "create:copper_sheet",
            "minecraft:iron_ingot", "create:iron_sheet",
            "minecraft:gold_ingot", "create:golden_sheet",
            "minecraft:netherite_ingot", "coppermine:netherite_sheet",
            "create:zinc_ingot", "coppermine:zinc_sheet",
            "create:brass_ingot", "create:brass_sheet",
            "coppermine:tin_ingot", "coppermine:tin_sheet",
            "coppermine:bronze_ingot", "coppermine:bronze_sheet",
            "coppermine:rose_gold_ingot", "coppermine:rose_gold_sheet",
            "coppermine:steel_ingot", "coppermine:steel_sheet",
            "minecraft:diamond", "minecraft:emerald",
        }
        self.assertEqual({o["item"] for o in materials}, expected)
        self.assertEqual(len(materials), len(expected))
        generated = quests.shop_advancements(self.shop)
        for offer in materials:
            with self.subTest(item=offer["item"]):
                self.assertEqual(offer["count"], 1)
                self.assertGreater(offer["cost"], 0)
                path = "coppermine/advancement/" + quests.discovery_fact(offer["item"]).split(":", 1)[1] + ".json"
                if offer["item"] == "minecraft:emerald":
                    self.assertFalse(offer.get("unlock"))
                    self.assertNotIn(path, generated)
                    self.assertNotIn(f"coppermine/advancement/shop/offer/{offer['id']}.json", generated)
                    continue
                self.assertEqual(offer["unlock"], discovery(offer))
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

        def shelf_link(card, shelf):
            chat = json.loads(lang[f"quest.{card['id']}.quest_desc"][-1])[0]
            self.assertEqual(chat["clickEvent"], {"action": "run_command", "value": "/coppermine shop " + shelf})

        for shelf in self.shop["shelves"]:
            header = cards[quests.stable_id("quest/supply_shelf." + shelf["id"])]
            self.assertEqual(header["tasks"][0]["advancement"], quests.SHOP_FACT)
            shelf_link(header, shelf["id"])
        for offer in self.shop["offers"]:
            card = cards[quests.stable_id("quest/supply_shelf.offer." + offer["id"])]
            self.assertNotIn("rewards", card)
            self.assertEqual(card["tasks"][0]["type"], "advancement")
            self.assertEqual(card["tasks"][0]["advancement"],
                             quests.stock_fact(offer) if offer.get("unlock") else quests.SHOP_FACT)
            self.assertEqual(card.get("invisible", False), bool(offer.get("unlock")))
            components = json.loads(lang[f"quest.{card['id']}.quest_desc"][0])
            shelf_link(card, offer["shelf"])
            clicks = [c["clickEvent"] for c in components if "clickEvent" in c]
            self.assertTrue(all(click["action"] == "run_command" for click in clicks))
            commands = [click["value"] for click in clicks]
            base = "/coppermine shop buy " + offer["id"]
            self.assertEqual(commands, [base, base + " 4", base + " stack"])

    def test_all_81_offer_identities_retained_and_targeted_regating_and_repricing_only(self):
        fixture = quests.ROOT / "scripts/fixtures/shop-baseline-11607c8.json"
        baseline = json.loads(committed(fixture).replace(b"mycraft:", b"coppermine:"))
        identities = quests.load(quests.ROOT / "scripts/fixtures/shop-identities-11607c8.json")
        self.assertEqual(hashlib.sha256(committed(fixture)).hexdigest(), identities["catalog_sha256"])
        self.assertEqual(len(baseline["offers"]), 81)
        current = {o["id"]: o for o in self.shop["offers"]}
        self.assertEqual(len(current), len(self.shop["offers"]))
        for old in baseline["offers"]:
            with self.subTest(offer=old["id"]):
                self.assertIn(old["id"], current)
                expected = dict(old)
                key = old["id"]
                if key == "conduit":
                    # Only the display name changed. The stock and discovery identifiers stay fixed.
                    expected["name"] = "Coppermine Conduit"
                if key in {"casing", "conduit", "solar_panel", "solar_receiver", "crushing_wheels"}:
                    expected["unlock"] = [c + "+obtained:" + expected["item"] for c in old["unlock"]]
                    expected["requirement"] = old["requirement"].split(" · ")[0] + " and obtain this item"
                if key in {"refinery_works", "advanced_refinery"}:
                    expected["requirement"] += " and complete the Works production trials (except Easy or recognized older factories)"
                if key.endswith("_sheet"):
                    expected["unlock"] = discovery(expected)
                    expected["requirement"] += ", and press any item in your or your team's press or by golem order"
                expected["cost"] = {"conduit": 56, "fluid_pipe": 44, "chute": 56}.get(key, expected["cost"])
                self.assertEqual({k: v for k, v in current[key].items() if k != "shelf"},
                                 {k: v for k, v in expected.items() if k != "shelf"})

    def test_replacement_prices_track_ingredient_and_recipe_costs(self):
        unit = {o["id"]: o["cost"] / o["count"] for o in self.shop["offers"]}
        substrate = unit["casing"] - unit["alloy"]
        for metal in ("brass", "copper"):
            self.assertEqual(unit[metal + "_casing"], substrate + unit[metal + "_ingot"])
        self.assertEqual(unit["tool_drive_bearing"], 2 * (unit["brass_sheet"] + unit["cogwheel"]) + unit["shaft"])
        for part, metal in (("chute", "iron"), ("fluid_pipe", "copper")):
            self.assertEqual(4 * unit[part], 2 * unit[metal + "_sheet"] + unit[metal + "_ingot"])

        prices = quests.shop_terms(self.shop)
        self.assertEqual(prices["conduit"], {"easy": (32, 0), "normal": (56, 0),
                                             "expert": (102, 64), "extreme": (330, 512)})
        self.assertEqual(prices["solar_panel"], {"easy": (40, 0), "normal": (64, 0),
                                                "expert": (129, 24), "extreme": (346, 192)})

    def test_parcel_basis_tracks_live_assembly_recipes(self):
        unit = {o["item"]: o["cost"] / o["count"] for o in self.shop["offers"]}
        # Cobblestone to stone to smooth stone. Exclude fuel, glass, redstone and unpriced seals.
        unit.update({"minecraft:smooth_stone": unit["minecraft:cobblestone"], "minecraft:glass": 0,
                     "minecraft:redstone": 0, "coppermine:ceramic_seal": 0})

        def batch(path, smooth=None):
            recipe = quests.load(quests.RES / "coppermine" / (path + ".json"))
            items = Counter(recipe["key"][c]["item"] for row in recipe["pattern"] for c in row if c != " ")
            if smooth is not None:
                self.assertEqual(items["minecraft:smooth_stone"], smooth)
            return sum(unit[key] * count for key, count in items.items())

        for part, smooth in (("pressure_frame", 0), ("frame_bank", 2), ("thermal_regulator", 1)):
            unit["coppermine:" + part] = batch("recipe/industry/" + part, smooth)
        for item, expected in (("copperline_conduit", [33, 49, 61, 157.5]),
                               ("solar_thermal_panel", [26, 40, 61.5, 148.5])):
            paths = ("industrial_profiles/easy/coppermine", "recipe",
                     "industrial_profiles/expert/coppermine", "industrial_profiles/extreme/coppermine")
            self.assertEqual([batch(path + "/" + item) for path in paths], expected)

    def test_industrial_cards_use_each_profile_once_and_factory_only_items_have_no_price(self):
        prices = quests.shop_terms(self.shop)
        self.assertEqual(prices["brass_casing"], {"easy": (20, 0), "normal": (24, 0),
                                                  "expert": (36, 8), "extreme": (48, 256)})
        self.assertNotIn("water_bucket", prices)
        for key in ("refinery_works", "crushing_wheels", "six_stage_gear_train", "brass_sheet"):
            self.assertEqual(prices[key]["expert"], (0, 0))
            self.assertEqual(prices[key]["extreme"], (0, 0))
        language = {}
        quests.shelf_chapter(self.shop, quests.stable_id, language)
        key = quests.stable_id("quest/supply_shelf.offer.brass_casing")
        self.assertIn("Extreme · 48 XP · produce 256 in this mode first", language[f"quest.{key}.quest_desc"])
        for delta in ("missing", "duplicate", "typo"):
            bad = copy.deepcopy(self.shop)
            rules = bad["industrial"]["rules"]
            if delta == "missing":
                rules.pop()
            elif delta == "duplicate":
                rules.append(rules[0])
            else:
                rules[0]["offers"].append("unknown")
            with self.assertRaises(quests.Invalid):
                quests.shop_terms(bad)

    def test_reorganizing_keeps_old_quest_task_and_persistent_stock_identity(self):
        # Keep the original audit fixture and compare identities across the namespace change.
        source = committed(quests.ROOT / "scripts/fixtures/shop-identities-11607c8.json")
        old = json.loads(source.replace(b"mycraft:", b"coppermine:").replace(b"mycraft/", b"coppermine/"))
        book = quests.shelf_chapter(self.shop, quests.stable_id, {})
        self.assertEqual(book["id"], old["chapter_id"])
        cards = {q["id"]: q for q in book["quests"]}
        for entry in [*old["offers"].values(), *old["headers"].values()]:
            with self.subTest(quest=entry["id"]):
                self.assertIn(entry["id"], cards)
                expected = {k: v for k, v in entry.items() if k not in ("x", "y", "icon")}
                actual = {k: v for k, v in cards[entry["id"]].items() if k not in ("x", "y", "icon")}
                self.assertEqual(actual, expected)
        for entry in old["offers"].values():
            self.assertEqual(cards[entry["id"]]["icon"], entry["icon"])
        generated = quests.shop_advancements(self.shop)
        for path, digest in old["advancements"].items():
            with self.subTest(advancement=path):
                content = generated.get(path) or committed(quests.RES / path)
                self.assertEqual(hashlib.sha256(content.replace(b"coppermine:", b"mycraft:")).hexdigest(), digest)

    def test_sections_are_complete_and_match_chat_and_jei_navigation(self):
        expected = ["supplies", "growing", "building", "parts", "tools", "machines", "golems", "materials"]
        self.assertEqual([s["id"] for s in self.shop["shelves"]], expected)
        self.assertEqual({o["shelf"] for o in self.shop["offers"]}, set(expected))
        java = (quests.ROOT / "coppermine/src/main/java/dev/zythis/coppermine/MiningShop.java").read_text()
        enum = java.split("enum Shelf {", 1)[1].split(";", 1)[0]
        navigation = [(name.lower(), label) for name, label in re.findall(r'([A-Z]+)\("([^"]+)"\)', enum)]
        self.assertEqual(navigation, [(s["id"], s["label"]) for s in self.shop["shelves"]])
        language = {}
        book = quests.shelf_chapter(self.shop, quests.stable_id, language)
        self.assertEqual(len(book["quests"]), len(self.shop["offers"]) + 8)
        for shelf in self.shop["shelves"]:
            key = f"quest.{quests.stable_id('quest/supply_shelf.' + shelf['id'])}"
            self.assertEqual(language[key + ".title"], shelf["label"])
            self.assertIn(shelf["description"], language[key + ".quest_desc"])

    def test_recovery_supplies_are_immediate_with_exact_small_parcels(self):
        expected = {
            "oak_sapling": ("minecraft:oak_sapling", "growing", 4),
            "wheat_seeds": ("minecraft:wheat_seeds", "growing", 2),
            "dirt": ("minecraft:dirt", "growing", 2),
            "water_bucket": ("minecraft:water_bucket", "supplies", 32),
        }
        offers = {o["id"]: o for o in self.shop["offers"]}
        generated = quests.shop_advancements(self.shop)
        for key, (item, shelf, cost) in expected.items():
            offer = offers[key]
            self.assertEqual((offer["item"], offer["shelf"], offer["count"], offer["cost"]), (item, shelf, 1, cost))
            self.assertFalse(offer.get("unlock"))
            self.assertNotIn("requirement", offer)
            self.assertNotIn(f"coppermine/advancement/shop/offer/{key}.json", generated)
        self.assertFalse(any(o["item"] == "minecraft:lava_bucket" for o in self.shop["offers"]))

    def test_new_mills_need_their_exact_own_first_acquisition(self):
        generated = quests.shop_advancements(self.shop)
        for offer in self.shop["offers"]:
            if not (offer["id"].startswith(("advanced_", "industrial_")) and offer["id"].endswith("water_mill")):
                continue
            self.assertEqual(offer["unlock"], discovery(offer))
            path = "coppermine/advancement/" + quests.discovery_fact(offer["item"]).split(":", 1)[1] + ".json"
            native = json.loads(generated[path])
            self.assertEqual(native["criteria"]["witnessed"]["conditions"]["items"], [{"items": [offer["item"]]}])

    def test_discovery_deduplicates_exact_items_and_rejects_invalid_paths(self):
        sample = {"offers": [
            {"id": "one", "unlock": ["obtained:coppermine:bronze_ingot"]},
            {"id": "two", "unlock": ["obtained:coppermine:bronze_ingot+building:3"]},
        ]}
        files = quests.shop_advancements(sample)
        self.assertEqual(sum("/discovered/" in path for path in files), 1)
        for bad in ("bronze_ingot", "coppermine:../escape", "..:escape", "minecraft:", "minecraft:Iron_Ingot"):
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
