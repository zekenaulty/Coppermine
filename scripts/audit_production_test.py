"""Focused static checks. No live factory, workshop or world runs."""
import unittest

from audit_production import (BED, CLOSED, FOUNDRY, MOLD, PROFILES, REFINERY, SUPPORT,
                              Route, check, evaluate, foundry, git, workshop)


class BootstrapTest(unittest.TestCase):
    # Hypothetical foundry only. No industrial castings, machines, migrated
    # knowledge or free commissions in the initial state.
    supplies = {x: "starter stock" for x in ("bench", "sheet", "hammer", "mold", "power", "coolant", "ore")}
    closed = {"controller", "frame", "formed", "commissioned", "casting", "unlock", "gantry"}
    base = (
        Route("formed", ("controller", "sheet", "hammer"), "build and inspect shell"),
        Route("commissioned", ("formed", "power", "coolant"), "commission"),
        Route("unlock", ("commissioned",), "first valid commissioning"),
        Route("casting", ("formed", "commissioned", "unlock", "mold", "ore"), "first pour"),
        Route("gantry", ("casting", "sheet"), "downstream assembly"),
    )
    starter = Route("controller", ("sheet", "bench", "hammer"), "starter recipe")

    def test_direct_and_indirect_bootstrap_and_repair(self):
        direct = (Route("controller", ("casting",), "cast controller"),)
        indirect = (Route("controller", ("frame",), "controller assembly"),
                    Route("frame", ("casting",), "cast frame"))
        for case in (direct, indirect):
            with self.subTest(case=case):
                routes = self.base + case
                failed = check("casting", "expert", self.supplies, self.closed, routes)
                self.assertEqual(failed["status"], "blocked")
                self.assertEqual(failed["profile"], "expert")
                for rule in case:
                    self.assertEqual(failed["chain"][rule.output]["routes"],
                                     [{"source": rule.source, "needs": list(rule.needs)}])
                for target in ("casting", "gantry"):
                    passed = check(target, "expert", self.supplies, self.closed, routes + (self.starter,))
                    self.assertEqual(passed["status"], "reachable")
                    self.assertEqual(passed["chain"]["controller"]["routes"][0]["source"], self.starter.source)
                    self.assertTrue({"commissioned", "unlock", "formed", "hammer", "casting"} <= passed["chain"].keys())

    def test_cut_each_starter_supply(self):
        for missing in self.supplies:
            with self.subTest(missing=missing):
                supplies = self.supplies.copy()
                del supplies[missing]
                result = check("casting", "easy", supplies, self.closed | {missing}, self.base + (self.starter,))
                self.assertEqual(result["status"], "blocked")
                self.assertIn(missing, result["chain"])

    def test_external_routes_and_tags_are_unknown_until_checked(self):
        for alternative in ("#c:plates/steel", "native:alternate", "import"):
            with self.subTest(alternative=alternative):
                routes = self.base + (Route("controller", ("casting",), "cycle"),
                                      Route("controller", (alternative,), "outside option"))
                result = check("casting", "easy", self.supplies, self.closed, routes)
                self.assertEqual(result["status"], "unknown")
                self.assertEqual(result["chain"][alternative]["status"], "unknown")
                supplies = self.supplies | {alternative: "confirmed supply"}
                self.assertEqual(check("casting", "easy", supplies, self.closed, routes)["status"], "reachable")

    def test_native_iron_pair_needs_first_iron(self):
        # Minecraft 1.21.1. Edges encode availability, counts document the
        # actual native batches. Conservation and order progress need live QA.
        ingot, block = "minecraft:iron_ingot", "minecraft:iron_block"
        pair = (Route(block, ("bench", ingot), "minecraft:iron_block (9 ingots to 1 block)"),
                Route(ingot, ("bench", block), "minecraft:iron_ingot_from_iron_block (1 block to 9 ingots)"))
        for target in (ingot, block):
            with self.subTest(target=target):
                self.assertEqual(check(target, "normal", self.supplies, {ingot, block}, pair)["status"], "blocked")
                self.assertEqual(check(target, "normal", self.supplies, set(), pair)["status"], "unknown")
                for seed in ({ingot: "nine ingots"}, {block: "one block"}):
                    result = check(target, "normal", self.supplies | seed, {ingot, block}, pair)
                    self.assertEqual(result["status"], "reachable")

    def test_first_pour_cannot_depend_on_its_own_output_or_a_refinery(self):
        ref = git("rev-parse", "HEAD").strip()
        for profile in PROFILES:
            supplies, recipes = workshop(ref, profile)
            routes = recipes + foundry()
            for part in (FOUNDRY, SUPPORT, MOLD, "coppermine:kiln_liner"):
                for forbidden in (BED, REFINERY):
                    with self.subTest(profile=profile, part=part, forbidden=forbidden):
                        altered = [Route(r.output, (*r.needs, forbidden), r.source) if r.output == part else r
                                   for r in routes]
                        result = check(BED, profile, supplies, CLOSED, altered)
                        self.assertEqual(result["status"], "blocked")
                        self.assertIn(forbidden, result["chain"])
                        self.assertIn(part, result["chain"])
            cold = [r for r in routes if r.output != "metered melt"]
            self.assertEqual(check("commissioned", profile, supplies, CLOSED, cold)["status"], "reachable")
            self.assertEqual(check(BED, profile, supplies, CLOSED, cold)["status"], "blocked")

    def test_committed_kiln_uses_profile_parts_and_personal_proof(self):
        ref = git("rev-parse", "HEAD").strip()
        for profile in PROFILES:
            with self.subTest(profile=profile):
                result, pour = evaluate(ref, profile)
                self.assertEqual(pour["status"], "reachable", pour)
                self.assertTrue({"drive", "press", "kindled", "formed", "commissioned", "mold fitted",
                                 "coppermine:kiln_liner", "coppermine:casting_bench", "coppermine:solar_hearth",
                                 "coppermine:copper_mesh", "minecraft:brick"} <= pour["chain"].keys())
                self.assertNotIn(REFINERY, pour["chain"])
                for item, stem in ((FOUNDRY, "integration/industrial_foundry"), (SUPPORT, "foundry_support"),
                                   (MOLD, "bed_mold")):
                    route = pour["chain"][item]["routes"][0]
                    self.assertTrue(route["source"].endswith("/recipe/" + stem + ".json"), route)
                self.assertIn("proof:coppermine:field/kiln", pour["chain"][FOUNDRY]["routes"][0]["needs"])
                self.assertNotIn("coppermine:stone_crucible", pour["chain"])
                prefix = "/recipe/" if profile == "normal" else f"/industrial_profiles/{profile}/coppermine/"
                for report, name in ((result, "integration/integrated_kiln"), (pour, "solar_thermal_panel"),
                                     (pour, "solar_heat_receiver")):
                    row = report["chain"]["coppermine:" + name.split("/")[-1]]
                    self.assertTrue(row["routes"][0]["source"].endswith(prefix + name + ".json"), row)
                self.assertEqual("coppermine:frame_bank" in pour["chain"], profile == "extreme")
                self.assertEqual(result["status"], "reachable", result)
                chain = result["chain"]
                self.assertTrue({"proof:coppermine:field/kiln", "armed", "inspector",
                                 "coppermine:project_table"} <= chain.keys())
                self.assertEqual("coppermine:ceramic_seal" in chain, profile in ("expert", "extreme"))
                self.assertEqual("coppermine:regulator_bank" in chain, profile == "extreme")


if __name__ == "__main__":
    unittest.main()
