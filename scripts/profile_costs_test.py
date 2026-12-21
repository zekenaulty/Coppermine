"""Independent checks of the recipe workbook. Run from a checkout with the four recipe profiles."""
from collections import Counter
import unittest

import profile_costs as costs


class ProfileCostTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.orders = costs.audit(costs.ROOT)

    def test_published_tables_are_current(self):
        report = costs.REPORT.read_text(encoding="utf-8")
        self.assertTrue(report.endswith(costs.tables(self.orders)), "Review and regenerate profile cost tables")

    def test_shared_outputs_and_exact_payments(self):
        # Two branches consume nine cases, crossing the eight-case batch boundary.
        book = {
            "s1": costs.Step("refinery_sifting", {"minecraft:sand": 4}, {"s1": 2, "s2": 1}),
            "seal": costs.Step("compacting", {"s1": 2, "s2": 1}, {"seal": 1}),
            "case": costs.Step("crafting_shaped", {"seal": 2}, {"case": 8}),
            "frame": costs.Step("crafting_shaped", {"case": 3}, {"frame": 1}),
            "line": costs.Step("crafting_shaped", {"frame": 2, "case": 3}, {"line": 1}),
        }
        book["s2"] = book["s1"]
        order = costs.expand(book, "line", 1)
        self.assertEqual(order.materials, {"minecraft:sand": 16})
        self.assertEqual(+order.stock, Counter({"case": 7}))
        self.assertEqual(order.ticks["Rinse"], 160)
        self.assertEqual(order.depth, 5)

    def test_normal_kiln_matches_direct_expansion(self):
        # Three chests plus three chested hoppers, furnace and two ingots.
        normal = self.orders["integrated_kiln"]["normal"]
        self.assertEqual(normal.materials, {"minecraft:oak_log": 12, "minecraft:cobblestone": 8,
                                            "minecraft:iron_ingot": 15, "minecraft:copper_ingot": 2})
        self.assertEqual(normal.runs.total(), 12 + 6 + 3 + 1 + 1)

    def test_master_panel_reuses_top_level_leftovers(self):
        for order in self.orders["master_solar_panel"].values():
            self.assertEqual(order.batches["coppermine:solar_thermal_panel"], 22)
            self.assertEqual(order.stock["coppermine:solar_thermal_panel"], 2)

    def test_master_hearth_pays_for_every_upgrade(self):
        for mode, order in self.orders["master_solar_hearth"].items():
            with self.subTest(mode=mode):
                for part, batches in {
                    "radiant_solar_hearth": 4, "concentrated_solar_hearth": 16, "solar_hearth": 64,
                    "solar_thermal_panel": 64 * 6 // 3, "insulated_thermal_cell": 64,
                    "solar_heat_receiver": 64, "glowstone_core": 64 + 16 * 2 + 4 * 2,
                }.items():
                    self.assertEqual(order.batches["coppermine:" + part], batches)
                self.assertEqual(order.stock["coppermine:solar_thermal_panel"], 0)
                self.assertEqual(order.materials["minecraft:glowstone_dust"], 104 * 4 + 4 * 4)
                self.assertEqual(order.materials["minecraft:lapis_lazuli"], 17 * 9)
                self.assertEqual(order.materials["minecraft:quartz"], 8 * 4)
                self.assertEqual(order.materials["minecraft:redstone"], 16 * 2)
                self.assertEqual(order.materials["minecraft:diamond"], 4)

    def test_extreme_hearth_uses_single_regulators(self):
        order = self.orders["master_solar_hearth"]["extreme"]
        for part in ("thermal_regulator", "frame_bank"):
            self.assertEqual(order.batches["coppermine:" + part], 64 + 128)
        self.assertEqual(order.batches["coppermine:regulator_bank"], 0)
        self.assertEqual(order.runs["smelting"], 2664)
        self.assertEqual(order.ticks["Furnace"], 2664 * 200)
        self.assertLess(order.ticks["Furnace"] / 5, order.ticks["Press"])
        self.assertGreater(order.ticks["Furnace"] / 4, order.ticks["Press"])

    def test_external_recipe_and_unrolled_stage_costs(self):
        pumps = self.orders["create:mechanical_pump"]
        self.assertEqual(pumps["normal"].runs["compacting"], 0)
        self.assertEqual(pumps["expert"].runs["compacting"], 1)
        self.assertEqual(pumps["extreme"].runs["cutting"], 1)
        routes = costs.recipes(costs.ROOT, "expert")
        book = costs.producers(routes)
        direct = book["coppermine:compound_gearbox"]
        del direct.need["coppermine:mill_bushing"]
        with self.assertRaisesRegex(ValueError, "Unequal stage payment"):
            costs.check_gears(routes, book)

    def test_self_dependency_and_missing_inputs(self):
        bad = costs.Step("crafting_shaped", {"a": 1}, {"b": 1})
        with self.assertRaisesRegex(ValueError, "Unknown supply"):
            costs.expand({"b": bad}, "b", 1)
        with self.assertRaisesRegex(ValueError, "Cyclic supply"):
            costs.expand({"b": bad, "a": costs.Step("crafting_shaped", {"b": 1}, {"a": 1})}, "b", 1)
        with self.assertRaisesRegex(ValueError, "alternative"):
            costs.producers({"same": bad, "double": bad})

    def test_press_may_not_require_its_own_plate(self):
        routes = costs.recipes(costs.ROOT, "extreme")
        book = costs.producers(routes)
        book["create:mechanical_press"].need["create:iron_sheet"] = 1
        with self.assertRaisesRegex(ValueError, "mechanical_press"):
            costs.check_bootstrap(routes, book)

    def test_reject_off_route_recycling_loop(self):
        def recipe(source, target):
            return {"ingredients": [{"item": source}], "results": [{"id": target}]}

        graph = {"a": recipe("case", "shell"), "b": recipe("shell", "iron")}
        costs.check_recycling(graph, {"case"})
        graph["c"] = recipe("iron", "case")
        with self.assertRaisesRegex(ValueError, "recycling"):
            costs.check_recycling(graph, {"case"})

    def test_growth_check_catches_compounded_cost(self):
        orders = {m: costs.Order(materials=Counter({"ore": count}))
                  for m, count in zip(costs.PROFILES, (100, 100, 150, 759))}
        with self.assertRaisesRegex(ValueError, "compound materials"):
            costs.check_growth({"advanced_refinery": orders})


if __name__ == "__main__":
    unittest.main()
