"""Independent checks of the recipe workbook. Run from a checkout with the four recipe profiles."""
from collections import Counter
import json
import unittest

import profile_costs as costs


class ProfileCostTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.orders = costs.audit(costs.ROOT)

    def test_published_tables_are_current(self):
        report = costs.REPORT.read_text(encoding="utf-8")
        self.assertTrue(report.endswith(costs.tables(self.orders)), "Review and regenerate profile cost tables")

    def test_first_fitting_and_workshop_stay_within_the_peaceful_budget(self):
        """#270. Apply each pack to the same first rinse, then pay for a belt and one or two tables."""
        data = costs.ROOT / "coppermine/src/main/resources/data"
        base = dict(costs.authored(data))
        for profile in costs.PROFILES:
            recipes = base | dict(costs.overrides(data, profile))
            with self.subTest(profile=profile):
                def pay(path, kind="minecraft:crafting_shapeless"):
                    raw = recipes["coppermine:" + path]
                    self.assertEqual(raw["type"], kind, path)
                    step = costs.step(raw)
                    need = Counter(step.need)
                    self.assertFalse(need - stock, f"{path} still needs {need - stock}")
                    stock.subtract(need)
                    stock.update(step.make)

                stock = Counter({"minecraft:stick": 4, "minecraft:string": 4})
                pay("fiber_mesh", "minecraft:crafting_shaped")
                self.assertEqual(stock, Counter({"coppermine:fiber_mesh": 1}))

                stock = Counter({"minecraft:stick": 4, "minecraft:wheat": 4, "minecraft:cobblestone": 4})
                pay("fiber_mesh_from_straw", "minecraft:crafting_shaped")
                sift = "sifting/fiber_mesh_from_cobblestone"
                self.assertEqual(recipes["coppermine:" + sift]["mesh"], "coppermine:fiber_mesh")
                self.assertEqual(stock["coppermine:fiber_mesh"], 1)
                pay(sift, "coppermine:refinery_sifting")
                # The hand-sift hook supplies the grain. Ignore chance drops and Ada's copper.
                stock["coppermine:foldstone_grain"] += 1
                pay("foldstone_fitting")
                self.assertEqual(stock, Counter({"coppermine:fiber_mesh": 1, "coppermine:foldstone_fitting": 1}))

                # Default and The Last Siding can get flax from leaves. A homestead already has seed.
                stock = Counter({"minecraft:wheat_seeds": 1, "#minecraft:leaves": 1})
                pay("sort_flax_seeds")
                self.assertEqual(stock, Counter({"coppermine:flax_seeds": 1}))
                stock = Counter({"coppermine:flax_fibre": 10, "minecraft:dried_kelp": 2, "minecraft:copper_ingot": 3})
                pay("spin_flax")
                for _ in range(2):
                    pay("uncured_leather_from_flax")
                    pay("smelting/cured_leather", "minecraft:smelting")
                pay("work_belt", "minecraft:crafting_shaped")
                self.assertEqual(stock, Counter({"coppermine:work_belt": 1, "minecraft:string": 1}))
                for tables in (1, 2):
                    stock.update({"minecraft:oak_planks": 2, "minecraft:crafting_table": 1,
                                  "minecraft:barrel": 1, "minecraft:copper_ingot": 1})
                    pay("project_table", "minecraft:crafting_shaped")
                    self.assertEqual(stock, Counter({"coppermine:work_belt": 1, "minecraft:string": 1,
                                                     "coppermine:project_table": tables}))

    def test_part_tooltips_name_every_machine_that_uses_them(self):
        """#391: each part's active-mode line names the kinds of machine whose recipe takes it in that mode."""
        kinds = {
            "mill_gear_stage": "gear stage", "mechanical_crafter": "Mechanical Crafter",
            "mechanical_pump": "Mechanical Pump", "copperline_conduit": "conduits", "remote_conduit": "conduits",
            "solar_heat_receiver": "solar", "solar_thermal_panel": "solar", "thermal_exchanger": "xchangers",
            "integrated_kiln": "ilns", "paired_roll_crusher": "crushers", "quarry_refinery": "Works",
            "refinery_works": "Works", "steam_engine": "ngines", "hydraulic_washing_chamber": "washers",
        }
        # The tooltip has no room for the Ender Cog. JEI lists it.
        unnamed = {"remote_cog"}
        text = json.loads((costs.ROOT / "coppermine/src/main/resources/assets/coppermine/lang/en_us.json")
                          .read_text(encoding="utf-8"))
        fallbacks = (costs.ROOT / "coppermine/src/main/java/dev/zythis/coppermine/IndustrialParts.java").read_text(encoding="utf-8")
        data = costs.ROOT / "coppermine/src/main/resources/data"
        parts = ("pressure_frame", "mill_bushing", "ceramic_seal", "thermal_regulator", "frame_bank", "regulator_bank")
        for mode in costs.PROFILES:
            used = {part: set() for part in parts}
            for _, recipe in costs.overrides(data, mode):
                body = json.dumps({key: value for key, value in recipe.items() if key != "result"})
                made = recipe.get("assembly", recipe)
                result = (made.get("result") or made["results"][0])["id"].split(":")[1]
                for part in parts:
                    if f'"coppermine:{part}"' in body:
                        used[part].add(result)
            foundry = json.loads((data / "coppermine/recipe/integration/industrial_foundry.json").read_text(encoding="utf-8"))
            fixed = {v["item"] for v in foundry["assembly"]["key"].values()}
            for part, results in used.items():
                line = text[f"item.coppermine.{part}.mode.{mode}"]
                with self.subTest(part=part, mode=mode):
                    self.assertTrue(line.split(" • ", 1)[1] + '"' in fallbacks, f"IndustrialParts' fallback differs: {line}")
                    self.assertEqual(not results and "coppermine:" + part not in fixed, "for stock" in line or "Not required by machines" in line)
                    for result in results - unnamed:
                        kind = "gearbox" if result.startswith("compound_gearbox") else kinds[result]
                        self.assertIn(kind, line, result)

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
