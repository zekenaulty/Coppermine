"""Exact prices must survive recipe, quantity, alternative and container changes."""

import copy
import json
import tempfile
import unittest
from fractions import Fraction
from pathlib import Path

import shop_pricing


class SupplyShelfPricing(unittest.TestCase):
    def test_every_new_machine_and_component_has_exact_minimal_parcel_pricing(self):
        pricing = shop_pricing.Pricing().audit()
        expected = {
            "mill_gear_stage": (2, 17),
            "five_stage_gear_train": (2, 85),
            "six_stage_gear_train": (1, 51),
            "compound_gearbox": (1, 19),
            "compound_gearbox_2": (2, 55),
            "compound_gearbox_3": (1, 36),
            "compound_gearbox_4": (2, 89),
            "compound_gearbox_5": (1, 53),
            "compound_gearbox_6": (2, 123),
            "omni_gearbox": (1, 48),
            "advanced_compact_water_mill": (1, 680),
            "advanced_heavy_water_mill": (1, 872),
            "industrial_compact_water_mill": (1, 2824),
            "industrial_heavy_water_mill": (1, 3560),
        }
        self.assertEqual({r["offer"] for r in pricing.policy["offers"]}, set(expected))
        for offer_id, parcel in expected.items():
            with self.subTest(offer=offer_id):
                offer = pricing.offers[offer_id]
                self.assertEqual((offer["count"], offer["cost"]), parcel)
                self.assertEqual(pricing.unit(offer["item"]), Fraction(offer["cost"], offer["count"]))
        baseline = shop_pricing.load(shop_pricing.ROOT / "scripts/fixtures/shop-baseline-11607c8.json")
        additions = set(pricing.offers) - {o["id"] for o in baseline["offers"]}
        self.assertEqual(additions, set(expected) | {"oak_sapling", "wheat_seeds", "dirt", "water_bucket",
                                                       "brass_casing", "copper_casing", "tool_drive_bearing"})
        self.assertEqual(len(pricing.costs), 23)

    def test_water_mills_credit_only_the_actual_returned_bucket_value(self):
        pricing = shop_pricing.Pricing().audit()
        self.assertEqual(pricing.unit("minecraft:bucket"), 3 * pricing.anchors["minecraft:iron_ingot"])
        self.assertEqual(pricing.policy["returned_containers"], {"minecraft:water_bucket": "minecraft:bucket"})
        expected = {
            "advanced_compact_water_mill": (704, 24, 680, 1),
            "advanced_heavy_water_mill": (944, 72, 872, 3),
            "industrial_compact_water_mill": (2848, 24, 2824, 1),
            "industrial_heavy_water_mill": (3632, 72, 3560, 3),
        }
        for item, (gross, credit, net, buckets) in expected.items():
            cost = pricing.costs["coppermine:integration/" + item]
            self.assertEqual((cost.gross, cost.credit, cost.unit), (gross, credit, net))
            self.assertEqual(cost.returned, {"minecraft:bucket": buckets})

    def test_changed_ingredient_or_output_count_cannot_silently_change_parity(self):
        mutations = [
            ("coppermine:integration/compound_gearbox", lambda recipe: recipe["assembly"].update(pattern=["SS ", "LAC", " S "])),
            ("coppermine:six_stage_gear_train", lambda recipe: recipe["result"].update(count=2)),
            ("coppermine:integration/advanced_heavy_water_mill", lambda recipe: recipe["assembly"].update(pattern=["MGM", "GWG", "MGM"])),
            ("minecraft:bucket", lambda recipe: recipe["result"].update(count=3)),
        ]
        for recipe_id, mutate in mutations:
            with self.subTest(recipe=recipe_id):
                pricing = shop_pricing.Pricing()
                document = copy.deepcopy(pricing.recipe(recipe_id))
                mutate(document)
                pricing.documents[recipe_id] = document
                with self.assertRaises(shop_pricing.Invalid):
                    pricing.audit()

    def test_fractional_prices_cannot_round_down_or_use_oversized_parcels(self):
        for count, cost in [(2, 54), (4, 110)]:
            with self.subTest(count=count, cost=cost):
                pricing = shop_pricing.Pricing()
                pricing.offers["compound_gearbox_2"].update(count=count, cost=cost)
                with self.assertRaises(shop_pricing.Invalid):
                    pricing.audit()

    def test_an_unpriced_reagent_never_receives_an_invented_value(self):
        pricing = shop_pricing.Pricing()
        plan = pricing.recipe("coppermine:integration/compound_gearbox")["assembly"]
        plan["key"]["R"] = {"item": "minecraft:redstone"}
        plan["pattern"] = [" SR", "LAC", " S "]
        with self.assertRaisesRegex(shop_pricing.Invalid, "No existing shop anchor.*minecraft:redstone"):
            pricing.audit()

    def test_new_recipe_alternatives_require_an_explicit_pricing_review(self):
        pricing = shop_pricing.Pricing()
        with tempfile.TemporaryDirectory() as directory:
            resources = Path(directory)
            for rule in pricing.rules.values():
                for recipe_id in rule["recipes"]:
                    if recipe_id in pricing.policy.get("external_recipes", {}):
                        continue
                    namespace, name = recipe_id.split(":", 1)
                    path = resources / namespace / "recipe" / (name + ".json")
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_text(json.dumps(pricing.recipe(recipe_id)))
            (resources / "coppermine/recipe/integration/compound_gearbox_unreviewed.json").write_text(
                json.dumps(pricing.recipe("coppermine:integration/compound_gearbox")))
            with self.assertRaisesRegex(shop_pricing.Invalid, "Recipe coverage changed for coppermine:compound_gearbox"):
                shop_pricing.Pricing(resources=resources).audit()


if __name__ == "__main__":
    unittest.main()
