"""Offline tests for authoring syntax and rendering. Run with py -3 scripts/quests_test.py."""

import copy
from collections import Counter
import json
import tempfile
import unittest
import unittest.mock
import zipfile
from pathlib import Path

import quests
from audit_quest_graph import compare, geometry


class Authoring(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.data = Path(self.temp.name)
        self.fact = "coppermine:field/survey"
        p = quests.data_path(self.data, self.fact)
        p.parent.mkdir(parents=True)
        p.write_text(json.dumps({"criteria": {"fixture": {"trigger": "minecraft:impossible"}}}))
        self.q = dict(id="inspect", title="Visit the site", text=["Reach the marker."],
                      icon="minecraft:map", x=0, y=0, tasks=[dict(type="advancement", value=self.fact)])
        self.note = dict(id="note", title="Field note", text=["The crew marked the site."],
                         icon="minecraft:book", x=0, y=0, requires=["survey.inspect"], optional=True,
                         facts=[self.fact], journal="I visited the site.", tasks=[dict(type="checkmark")])
        self.book = [dict(id="survey", title="Survey", description="Visit a place.", order=0,
                          icon="minecraft:map", quests=[self.q]),
                     dict(id="journal", title="Journal", description="Keep notes.", order=1,
                          icon="minecraft:book", quests=[self.note])]

    def build(self):
        return quests.compile_book(self.book, self.data)

    def test_jei_routes_follow_real_plans_and_visible_advancement_cards(self):
        lang = quests.load(quests.RES.parent / "assets/coppermine/lang/en_us.json")
        prefix = "jei.coppermine.guide."
        labels = {k.removeprefix(prefix): v for k, v in lang.items() if k.startswith(prefix)}
        cards = {}
        for path in quests.CHAPTERS.glob("*.json"):
            chapter = quests.load(path)
            for q in chapter["quests"]:
                if q.get("hidden"):
                    continue
                for task in q["tasks"]:
                    if task["type"] == "advancement":
                        key = task["value"].removeprefix("coppermine:").replace("/", ".")
                        cards.setdefault(key, set()).add(chapter["title"] + " → " + q["title"])
        for key, text in labels.items():
            if key.startswith("book."):
                fact = key.removeprefix("book.")
                self.assertIn(text, cards[fact], key)
                self.assertTrue(labels["do." + fact].strip())
        self.assertIn("Chalk on the rim", labels["wheel_page"])
        self.assertIn("Freight for the other address", labels["return_page"])
        self.assertNotIn("book.works.pressing", labels)
        self.assertIn("Press Golem", labels["do.works.pressing"])
        for key in ("geared_line", "heavy_line"):
            action = labels["do.hydraulics." + key]
            self.assertIn("%s RPM", action)
            self.assertNotIn("256", action)
        for offer in quests.load(quests.RES / "coppermine/copperline/shop.json")["offers"]:
            for alternative in offer.get("unlock", []):
                for condition in alternative.split("+"):
                    if condition.startswith("fact:") and not condition.startswith("fact:shop/offer/"):
                        fact = condition.removeprefix("fact:").replace("/", ".")
                        self.assertTrue(labels["do." + fact].strip(), offer["id"])
                        if fact != "works.pressing":
                            self.assertIn("book." + fact, labels, offer["id"])
        for profile in quests.PROFILES:
            plans = quests.plans(quests.RES, profile)
            requirements = {name: req for name, (_, _, req) in plans.items() if req}
            self.assertEqual(60, len(requirements), profile)
            self.assertEqual(8, sum(len(req) == 2 for req in requirements.values()), profile)
            active = {key for req in requirements.values() for key in req}
            self.assertEqual(active, {k.removeprefix("name.") for k in labels if k.startswith("name.")}, profile)
            self.assertEqual(13, len(active))

    def test_equipment_pages_are_free_and_use_runtime_maps(self):
        chapter = quests.load(quests.CHAPTERS / "08-toolmaking.json")
        chapter["quests"] = [q for q in chapter["quests"] if q["id"].endswith("_reference")]
        files, _ = quests.compile_book([chapter])
        nodes = json.loads(files["chapters/toolmaking.snbt"])["quests"]
        lang = json.loads(files["lang/en_us.snbt"])
        self.assertEqual(len(nodes), 3)
        for node in nodes:
            self.assertTrue(node["optional"])
            self.assertNotIn("dependencies", node)
            self.assertNotIn("rewards", node)
            self.assertEqual([task["type"] for task in node["tasks"]], ["checkmark"])
        def reference(gear):
            ident = quests.stable_id("quest/toolmaking." + gear + "_reference")
            return lang[f"quest.{ident}.quest_desc"]
        self.assertIn("Bronze • 4 units for 8 items • Mining 2", reference("omni"))
        self.assertIn("Diamond • 3 units for 5 items • Rank 4", reference("armor"))
        self.assertIn("Bronze • 4 units for 8 items • Rank 3", reference("flintlock"))
        self.assertIn("Haste • 16 × redstone", reference("flintlock"))
        self.assertIn("Clockwork Blade • 1 × clockwork blade", reference("omni"))
        self.assertFalse(any("Clockwork Blade" in line for line in reference("flintlock")))

    def card(self, files, key):
        ident = quests.stable_id("quest/" + key)
        chapter = "chapters/" + key.split(".")[0] + ".snbt"
        node = next(q for q in json.loads(files[chapter])["quests"] if q["id"] == ident)
        return node, json.loads(files["lang/en_us.snbt"]), ident

    def test_profile_bundles_share_cards_and_change_only_their_overrides(self):
        self.q["rewards"] = ["survey_compass"]
        self.q["profiles"] = {"expert": {"text": ["Expert crews reach the marker."], "rewards": []},
                              "extreme": {"hints": ["Bring a compass."]}}
        bundles = quests.compile_bundles(self.book, self.data)
        self.assertEqual(set(bundles), set(quests.PROFILES))
        normal, lang, ident = self.card(bundles["normal"][0], "survey.inspect")
        expert, expert_lang, _ = self.card(bundles["expert"][0], "survey.inspect")
        extreme, extreme_lang, _ = self.card(bundles["extreme"][0], "survey.inspect")
        self.assertEqual(bundles["easy"][0], bundles["normal"][0])
        self.assertEqual(len(normal["rewards"]), 1)
        self.assertNotIn("rewards", expert)
        self.assertEqual((expert["tasks"], expert.get("dependencies")), (normal["tasks"], normal.get("dependencies")))
        self.assertEqual(expert_lang[f"quest.{ident}.quest_desc"], ["Expert crews reach the marker."])
        self.assertEqual(lang[f"quest.{ident}.quest_desc"], ["Reach the marker."])
        self.assertEqual(extreme_lang[f"quest.{ident}.quest_desc"], ["Reach the marker.", "Hint 1. Bring a compass."])
        self.assertEqual(extreme["rewards"], normal["rewards"])
        self.assertEqual({p: pages for p, (_, pages) in bundles.items()}, {p: bundles["normal"][1] for p in quests.PROFILES})

    def test_a_reward_keeps_its_claim_key_when_a_profile_changes_its_amount(self):
        catalog = quests.load(quests.REWARDS)
        catalog["survey_compass"]["profiles"] = {"extreme": {"count": 3, "title": "Three compasses"}}
        path = self.data / "rewards.json"
        path.write_bytes(quests.dump(catalog))
        self.q["rewards"] = ["survey_compass"]
        with unittest.mock.patch.object(quests, "REWARDS", path):
            bundles = quests.compile_bundles(self.book, self.data)
        normal, lang, _ = self.card(bundles["normal"][0], "survey.inspect")
        extreme, extreme_lang, _ = self.card(bundles["extreme"][0], "survey.inspect")
        self.assertEqual(normal["rewards"][0]["id"], extreme["rewards"][0]["id"])
        self.assertEqual((normal["rewards"][0]["count"], extreme["rewards"][0]["count"]), (1, 3))
        key = "reward." + normal["rewards"][0]["id"] + ".title"
        self.assertEqual(extreme_lang[key], "Three compasses")
        self.assertNotEqual(lang[key], "Three compasses")

    def plan(self, profile, pattern, key, requires=("kiln",)):
        folder = (self.data / "coppermine/recipe/integration" if profile == "normal"
                  else self.data / f"coppermine/industrial_profiles/{profile}/coppermine/integration")
        folder.mkdir(parents=True, exist_ok=True)
        (folder / "small_kiln.json").write_text(json.dumps({
            "type": "coppermine:integration", "requires": list(requires), "receipt": "coppermine:integration/made_kiln",
            "assembly": {"pattern": pattern, "key": key, "result": {"id": "coppermine:integrated_kiln", "count": 1}}}))

    def glance(self, files):
        lang = json.loads(files["lang/en_us.snbt"])
        desc = lang["quest." + quests.stable_id("quest/survey.inspect") + ".quest_desc"]
        lines = [line for line in desc if line.startswith("{")]
        return ["".join(part["text"] for part in json.loads(line)["extra"]) for line in lines], desc

    def test_the_glance_shows_what_each_profiles_payout_covers_and_opens(self):
        chest, furnace = {"item": "minecraft:chest"}, {"item": "minecraft:furnace"}
        self.plan("normal", ["CC", "F "], {"C": chest, "F": furnace})
        self.plan("expert", ["CB", "F "], {"C": chest, "F": furnace, "B": {"item": "coppermine:pressure_frame"}})
        catalog = quests.load(quests.REWARDS)
        catalog["two_chests"] = {"title": "Two chests", "item": "minecraft:chest", "count": 2, "team": True}
        path = self.data / "rewards.json"
        path.write_bytes(quests.dump(catalog))
        self.q.update(rewards=["two_chests"], glance={"builds": "small_kiln", "lesson": "kiln", "benefit": "One block."})
        self.q["tasks"][0]["title"] = "Reach the marker"
        with unittest.mock.patch.object(quests, "REWARDS", path):
            bundles = quests.compile_bundles(self.book, self.data)
        normal, desc = self.glance(bundles["normal"][0])
        self.assertEqual(normal, ["Do: Reach the marker.", "Rewards (once per team): 2\u00a0×\u00a0Chest.",
                                  "Covers for this Integrated Kiln: 2\u00a0×\u00a0Chest.",
                                  "Still to supply: Furnace. JEI shows how each is made.",
                                  "Opens for you: Integrated Kiln at the Project Table.", "Why: One block."])
        # The story follows the glance, unchanged.
        self.assertEqual(desc[len(normal):], ["", "", "Reach the marker."])
        expert, _ = self.glance(bundles["expert"][0])
        self.assertIn("Covers for this Integrated Kiln: Chest.", expert)
        self.assertIn("Still to supply: Furnace, Pressure Frame. JEI shows how each is made.", expert)
        self.assertIn("Not used by this recipe: Chest.", expert)
        easy, _ = self.glance(bundles["easy"][0])
        self.assertEqual(easy, normal)

    def test_a_glance_without_rewards_adds_no_claim_line(self):
        self.q["glance"] = {"benefit": "A place to start."}
        lines, _ = self.glance(quests.compile_bundles(self.book, self.data)["normal"][0])
        self.assertFalse([line for line in lines if line.startswith(("Claim", "Rewards"))])

    def test_quantities_and_machine_tiers_read_as_one_name(self):
        names = {}
        self.assertEqual(quests.amounts({"minecraft:chest": 3, "create:crushing_wheel": 1}, names),
                         "3\u00a0×\u00a0Chest, Crushing Wheel")
        plans = ["mod:master_battery", "mod:reinforced_battery", "mod:heavy_mill", "mod:advanced_heavy_mill", "mod:advanced_lamp"]
        self.assertEqual(quests.plan_names(plans, names),
                         ["Battery (Reinforced, Master)", "Heavy Mill (also Advanced)", "Advanced Lamp"])

    def test_automatic_gains_follow_the_games_own_milestones(self):
        marks = quests.builder_marks()
        self.assertGreater(len(marks), 40)
        self.assertIsNone(quests.milestone_gain("coppermine:tools/graded", quests.RES))
        self.assertEqual(quests.milestone_gain("coppermine:field/kiln", quests.RES),
                         "16 builder marks, 10 XP and an engineering dividend, once per player.")
        # An achievement that pays its own XP pays no milestone XP on top.
        self.assertEqual(quests.milestone_gain("coppermine:quarry/roll_trial", quests.RES),
                         "16 builder marks, 20 XP and an engineering dividend, once per player.")

    def test_every_approved_card_has_a_summary_and_says_what_to_do(self):
        for chapter in quests.approved(quests.CHAPTERS):
            for q in chapter["quests"]:
                with self.subTest(card=chapter["id"] + "." + q["id"]):
                    g = q.get("glance", {})
                    self.assertTrue(g.get("benefit"))
                    self.assertTrue(g.get("info") or all(t.get("title") for t in q["tasks"]))
                    self.assertFalse([t["title"] for t in q["tasks"] if t.get("title", "").endswith(".")])

    def test_a_do_line_opens_with_an_action_a_player_can_take(self):
        """#905: the Do line has to work with the story covered. Add a verb here only if it names an in-game action."""
        actions = set("""Blast Break Build Charge Choose Chop Clear Collect Cook Craft Crouch-use Crush Decide Defeat Do Enter
            Find Finish Fit Free Hand-sift Harvest Heat Invest Leave Load Make Mark Mesh Mill Mine Open Pin Place Power Press
            Raise Reach Read Return Run Send Sift Smelt Solve Take Turn Use Wash""".split())
        for chapter in quests.approved(quests.CHAPTERS):
            for q in chapter["quests"]:
                for t in q["tasks"]:
                    if title := t.get("title"):
                        with self.subTest(card=chapter["id"] + "." + q["id"]):
                            self.assertIn(title.split()[0], actions)
                            self.assertLessEqual(len(title), 100, "a Do line has to read at a glance")
                            if t["type"] == "checkmark":
                                self.assertIn("then tick this card", title)
                            if t.get("count", 1) > 1:
                                self.assertRegex(title, rf"\b{t['count']}\b")

    def test_the_shed_card_says_what_to_mill_and_lists_both_requirements_in_every_profile(self):
        chapters = quests.approved(quests.CHAPTERS)
        ident = quests.stable_id("quest/assay.wheel_commission")
        for profile, (files, _) in quests.compile_bundles(chapters).items():
            line = json.loads(json.loads(files["lang/en_us.snbt"])[f"quest.{ident}.quest_desc"][0])
            self.assertEqual("".join(part["text"] for part in line["extra"]), "Do: Mill gravel to collect 9 Iron Fines.", profile)
            self.assertIn("Existing stock counts", " ".join(json.loads(files["lang/en_us.snbt"])[f"quest.{ident}.quest_desc"]))
        needs = json.loads(quests.glance_index(chapters))[ident]["needs"]
        self.assertEqual([n["criteria"] for n in needs], [["mill_credited"], ["held_nine_together", "held_dry_pile"]])
        self.assertEqual({n["advancement"] for n in needs}, {"coppermine:assay/mill_batch"})

    def test_a_task_that_checks_several_things_must_list_each_one(self):
        path = quests.data_path(self.data, self.fact)
        path.write_text(json.dumps({"criteria": {c: {"trigger": "minecraft:impossible"} for c in "abc"},
                                    "requirements": [["a", "b"], ["c"]]}))
        task = self.q["tasks"][0]
        with self.assertRaisesRegex(quests.Invalid, "checks 2 separate things"):
            self.build()
        either, last = {"title": "Do either", "criteria": ["b", "a"]}, {"title": "Do the last", "criteria": ["c"]}
        for wrong in ([either, either], [either, {"title": "Unknown", "criteria": ["d"]}],
                      [either, {"title": "Elsewhere", "advancement": self.fact}], [either], [either, {"title": "Neither"}],
                      [either, last | {"advancement": self.fact}]):
            task["needs"] = wrong
            with self.subTest(needs=wrong), self.assertRaises(quests.Invalid):
                self.build()
        task["needs"] = [either, last]
        files, _ = self.build()
        # The list is for the reader. FTB still gets the one task it always had.
        self.assertEqual(set(json.loads(files["chapters/survey.snbt"])["quests"][0]["tasks"][0]), {"id", "type", "advancement"})

    def test_a_card_whose_achievement_pays_xp_says_so(self):
        for chapter in quests.approved(quests.CHAPTERS):
            for q in chapter["quests"]:
                for t in q["tasks"]:
                    path = quests.RES / "coppermine/advancement" / (t.get("value", "").split(":")[-1] + ".json")
                    if t["type"] != "advancement" or not path.is_file():
                        continue
                    if xp := quests.load(path).get("rewards", {}).get("experience"):
                        told = " ".join(q["glance"].get("gains", []) + [quests.milestone_gain(t["value"], quests.RES) or ""])
                        self.assertIn(f"{xp} XP", told, q["id"])

    def test_a_glance_cannot_name_a_missing_plan_or_change_its_lesson_by_profile(self):
        self.plan("normal", ["C"], {"C": {"item": "minecraft:chest"}})
        self.q["glance"] = {"builds": "large_kiln"}
        with self.assertRaisesRegex(quests.Invalid, "no such Project Table plan"):
            quests.compile_bundles(self.book, self.data)
        self.q["glance"] = {"lesson": "press"}
        with self.assertRaisesRegex(quests.Invalid, "requires the press lesson"):
            quests.compile_bundles(self.book, self.data)
        self.q["glance"] = {"lesson": "kiln"}
        self.q["profiles"] = {"expert": {"glance": {"lesson": "press"}}}
        with self.assertRaises(quests.Invalid):
            quests.compile_bundles(self.book, self.data)
        with self.assertRaisesRegex(quests.Invalid, "cannot change the lesson"):
            quests.for_profile(self.q, quests.QUEST_OVERRIDES, "expert", "survey.inspect")

    def test_the_lesson_fixture_lists_every_card_that_teaches_one(self):
        chapters = quests.approved(quests.CHAPTERS)
        expected = {c["id"] + "." + q["id"]: q["glance"]["lesson"] for c in chapters for q in c["quests"]
                    if "lesson" in q.get("glance", {})}
        self.assertTrue(expected)
        self.assertEqual(json.loads(quests.lesson_fixture(chapters)), expected)
        self.assertEqual(quests.LESSONS.read_bytes().replace(b"\r\n", b"\n"), quests.lesson_fixture(chapters))

    def test_profiles_cannot_change_which_card_it_is(self):
        self.q["profiles"] = {"expert": {"tasks": [dict(type="checkmark")]}}
        with self.assertRaisesRegex(quests.Invalid, "unknown keys"):
            quests.compile_bundles(self.book, self.data)
        self.q["profiles"] = {"hard": {"text": ["Harder."]}}
        with self.assertRaisesRegex(quests.Invalid, "unknown keys"):
            quests.compile_bundles(self.book, self.data)
        catalog = quests.load(quests.REWARDS)
        for change, reason in (({"item": "minecraft:diamond"}, "cannot override"), ({"count": 0}, "count must be positive"),
                               ({}, "empty")):
            catalog["survey_compass"]["profiles"] = {"expert": change}
            with self.subTest(change=change), self.assertRaisesRegex(quests.Invalid, reason):
                quests.check_rewards(catalog)

    def test_each_profile_bundle_sits_beside_the_normal_book(self):
        out = Path("config/ftbquests/quests")
        self.assertEqual(quests.bundle_dir(out, "normal"), out)
        self.assertEqual([quests.bundle_dir(out, p).as_posix() for p in ("easy", "expert", "extreme")],
                         ["config/ftbquests/quests-easy", "config/ftbquests/quests-expert", "config/ftbquests/quests-extreme"])
        with self.assertRaises(quests.Invalid):
            quests.bundle_dir(out, "hard")

    def test_mesh_cards_climb_every_tier_with_lines_from_their_recipes(self):
        files, _ = quests.compile_book(quests.approved(quests.CHAPTERS))
        lang = json.loads(files["lang/en_us.snbt"])
        nodes = {q["id"]: q for q in json.loads(files["chapters/quarryworks.snbt"])["quests"]}
        for i, tier in enumerate(quests.MESHES):
            ident = quests.stable_id("quest/quarryworks." + tier + "_mesh")
            node, text = nodes[ident], lang[f"quest.{ident}.quest_desc"]
            self.assertEqual(node["tasks"][0]["item"]["id"], f"coppermine:{tier}_mesh")
            self.assertEqual(node.get("dependencies", []),
                             [quests.stable_id(f"quest/quarryworks.{quests.MESHES[i - 1]}_mesh")] if i else [])
            self.assertNotIn("rewards", node)
            generated = quests.mesh_reference(f"quarryworks.{tier}_mesh", quests.RES)
            self.assertEqual(text[len(text) - len(generated):], generated)
            self.assertEqual(any(line.startswith("Upgrade at a crafting table: ") for line in text), i > 0)
        netherite = lang["quest." + quests.stable_id("quest/quarryworks.netherite_mesh") + ".quest_desc"]
        self.assertIn("Gravel: 1% Netherite Fleck.", netherite)
        self.assertIn("Upgrade at a crafting table: Diamond Mesh + 2 × Netherite Sheet. The recipe is the same in every profile.", netherite)
        self.assertTrue(any("nine flecks craft one Ancient Debris" in line for line in netherite))

    def test_hidden_discoveries_need_a_passive_advancement_and_are_optional(self):
        self.q["hidden"] = True
        with self.assertRaisesRegex(quests.Invalid, "hidden discoveries"):
            self.build()
        del self.q["hidden"]
        self.note["hidden"] = True
        with self.assertRaisesRegex(quests.Invalid, "hidden discoveries"):
            self.build()

    def test_foldstone_finds_and_workshop_notes_stay_independent_in_every_profile(self):
        chapters = quests.approved(quests.CHAPTERS)
        for profile in quests.PROFILES:
            files, pages = quests.compile_book(chapters, profile=profile)
            lang = json.loads(files["lang/en_us.snbt"])
            for chapter, name, path in (("quarryworks", "foldstone_grain", "quarry"),
                                        ("toolmaking", "belt_socket", "toolmaking"),
                                        ("toolmaking", "belt_workshop", "toolmaking")):
                key = chapter + "." + name
                fact = f"coppermine:{path}/{name}"
                ident = quests.stable_id("quest/" + key)
                with self.subTest(card=key, profile=profile):
                    nodes = json.loads(files[f"chapters/{chapter}.snbt"])["quests"]
                    node = next(q for q in nodes if q["id"] == ident)
                    self.assertTrue(node["optional"] and node["invisible"])
                    self.assertNotIn("dependencies", node)
                    self.assertNotIn("rewards", node)
                    self.assertEqual([t["advancement"] for t in node["tasks"]], [fact])
                    self.assertEqual(next(p["requires"] for p in pages if p["id"] == key), [fact])
                    description = lang[f"quest.{ident}.quest_desc"]
                    text = json.dumps(description)
                    if name == "belt_socket":
                        self.assertIn("first grain", text)
                        self.assertIn("another grain", text)
                    if name == "foldstone_grain":
                        self.assertIn("Foldstone Grain", lang[f"quest.{ident}.title"])
                        action = "".join(part["text"] for part in json.loads(description[0])["extra"])
                        self.assertEqual(action, "Do: Hand-sift 4 cobblestone, sand or gravel for your first Foldstone Grain.")
                        self.assertIn("Four copper nuggets", text)
                        self.assertIn("Stabilized Foldstone Fitting", text)
                        self.assertIn("Crouch and rinse four cobblestone", text)
                        for clue in ("both hands", "Copper Barrel", "open chat", "Step inside", "either light"):
                            self.assertIn(clue, text)
            first = quests.stable_id("quest/quarryworks.fiber_mesh")
            hint = json.dumps(lang[f"quest.{first}.quest_desc"])
            self.assertIn("four cobblestone", hint)
            self.assertIn("flowing water", hint)
            self.assertNotIn("Foldstone", hint)

    def test_world_fact_and_party_book(self):
        files, pages = self.build()
        node = json.loads(files["chapters/journal.snbt"])["quests"][0]
        self.assertEqual(node["dependencies"], [quests.stable_id("quest/survey.inspect")])
        self.assertTrue(node["hide_details_until_startable"])
        self.assertTrue(node["optional"])
        self.assertEqual(pages, [{"id": "journal.note", "requires": [self.fact],
                                  "title": "Field note", "text": "I visited the site."}])
        self.assertNotIn("rewards", node)
        self.assertNotIn("I visited the site.", files["lang/en_us.snbt"].decode())

    def test_ids_and_output_stability(self):
        self.q["tasks"].append(dict(type="item", value="minecraft:stone", count=4))
        self.q["tasks"].append(dict(type="checkmark", title="I made a note."))
        self.q["hints"] = ["Read the sign.", "Look down."]
        files, pages = self.build()
        self.book.reverse()
        self.assertEqual(self.build(), (files, pages))
        node = json.loads(files["chapters/survey.snbt"])["quests"][0]
        task_ids = {t["type"]: t["id"] for t in node["tasks"]}
        self.assertTrue(all(0 < int(i, 16) < (1 << 63) for i in task_ids.values()))
        self.assertEqual(node["tasks"][1]["count"], 4)
        self.assertEqual(node["tasks"][1]["item"]["count"], 1)
        self.q.update(title="New headline", x=4, y=8)
        self.q["tasks"].reverse()
        newer = json.loads(self.build()[0]["chapters/survey.snbt"])["quests"][0]
        self.assertEqual(node["id"], newer["id"])
        self.assertEqual(task_ids, {t["type"]: t["id"] for t in newer["tasks"]})

    def test_unverified_facts_and_missing_definitions(self):
        self.q["tasks"] = [dict(type="checkmark")]
        with self.assertRaisesRegex(quests.Invalid, "no advancement evidence"):
            self.build()
        self.q["tasks"] = [dict(type="advancement", value=self.fact)]
        quests.data_path(self.data, self.fact).unlink()
        with self.assertRaisesRegex(quests.Invalid, "missing advancement"):
            self.build()

    def test_malformed_graph(self):
        self.q["requires"] = ["journal.note"]
        with self.assertRaisesRegex(quests.Invalid, "Dependency cycle"):
            self.build()
        self.q["requires"] = ["lost.page"]
        with self.assertRaisesRegex(quests.Invalid, "Unknown quest link"):
            self.build()
        self.q["requires"] = []
        self.book[0]["quests"].append(copy.deepcopy(self.q))
        with self.assertRaisesRegex(quests.Invalid, "Duplicate quest"):
            self.build()

    def test_external_advancement_needs_an_actual_definition(self):
        self.q["tasks"] = [dict(type="advancement", value="outside:example")]
        self.note["facts"] = ["outside:example"]
        with self.assertRaisesRegex(quests.Invalid, "missing advancement definition"):
            self.build()
        source = self.data / "fixture.zip"
        with zipfile.ZipFile(source, "w") as z:
            z.writestr("data/outside/advancement/example.json",
                       json.dumps({"criteria": {"fixture": {"trigger": "minecraft:impossible"}}}))
        files, pages = quests.compile_book(self.book, self.data, packs=[source])
        self.assertEqual(pages[0]["requires"], ["outside:example"])

    def test_task_contract(self):
        for task in [dict(type="checkmark", value=self.fact), dict(type="item"),
                     dict(type="advancement", value=self.fact, count=3),
                     dict(type="command", value="minecraft:stone")]:
            with self.subTest(task=task):
                self.q["tasks"] = [task]
                with self.assertRaises(quests.Invalid):
                    self.build()

    def test_only_approved_named_supplies_are_emitted(self):
        self.note["rewards"] = ["survey_compass"]
        with self.assertRaisesRegex(quests.Invalid, "belongs on the direct"):
            self.build()
        self.note["rewards"] = []
        self.q["rewards"] = ["survey_compass"]
        node = json.loads(self.build()[0]["chapters/survey.snbt"])["quests"][0]
        reward = node["rewards"][0]
        self.assertEqual(reward["item"]["id"], "coppermine:survey_compass")
        name = json.loads(reward["item"]["components"]["minecraft:custom_name"])
        self.assertEqual(name["text"], "Ada’s Survey Compass")
        self.assertEqual(reward["count"], 1)
        self.assertTrue(reward["team_reward"])
        self.note["rewards"] = ["free_diamond"]
        with self.assertRaisesRegex(quests.Invalid, "unknown named reward"):
            self.build()

    def test_commissions_match_workshop_recipes_and_existing_survey_claim(self):
        compiled, _ = quests.compile_book(quests.approved(quests.CHAPTERS))
        nodes = {q["id"]: q for filename, data in compiled.items() if filename.startswith("chapters/")
                 for q in json.loads(data)["quests"]}
        def node(key):
            return nodes[quests.stable_id("quest/" + key)]
        def issued(key, requires, advance, *also):
            q = node(key)
            self.assertTrue(q["optional"])
            self.assertEqual(q["dependencies"], [quests.stable_id("quest/" + r) for r in (requires, *also)])
            self.assertEqual([(t["type"], t["advancement"]) for t in q["tasks"]], [("advancement", advance)])
            self.assertFalse(q.get("can_repeat", False))
            parts = Counter()
            for r in q["rewards"]:
                self.assertTrue(r["team_reward"])
                self.assertEqual(r["type"], "item")
                self.assertEqual(set(r["item"]), {"id", "count"})  # ordinary, stackable parts
                self.assertEqual(r["item"]["count"], 1)
                self.assertNotIn("random_bonus", r)
                parts[r["item"]["id"]] += r["count"]
            return parts
        def bill(recipe):
            return Counter((recipe["key"][c].get("item") or "#" + recipe["key"][c]["tag"])
                           for row in recipe["pattern"] for c in row if c != " ")

        bench = issued("fieldwork.bench_commission", "fieldwork.origin", "coppermine:field/origin")
        bench += Counter({"minecraft:crafting_table": 1, "#minecraft:planks": 2})
        self.assertEqual(bench, bill(quests.load(quests.RES / "coppermine/recipe/project_table.json")))
        drawer = issued("fieldwork.drawer_fittings", "fieldwork.project_table", "coppermine:field/project_table")
        self.assertEqual(drawer + Counter({"minecraft:barrel": 1}), bill(quests.load(quests.RES / "coppermine/recipe/barrel_drawer.json")))
        kiln = issued("fieldwork.kiln_commission", "fieldwork.kiln", "coppermine:field/kiln")
        plan = quests.load(quests.RES / "coppermine/recipe/integration/integrated_kiln.json")
        self.assertEqual(kiln, bill(plan["assembly"]))
        notes = issued("resonance.tuning_commission", "resonance.pressed", "coppermine:resonance/pressed", "fieldwork.age_two")
        self.assertEqual(notes, Counter({"minecraft:paper": 3}))
        self.assertEqual(nodes["52B79795A7F5FAD1"]["tasks"], [{
            "id": "329957D809398118", "type": "advancement", "advancement": "coppermine:field/survey"
        }])
        compass = nodes["52B79795A7F5FAD1"]["rewards"]
        self.assertEqual([(r["id"],r["item"]["id"]) for r in compass], [("526FF64504FD033A","coppermine:survey_compass")])
        intro = node("fieldwork.project_table")
        self.assertFalse(intro.get("hide_until_deps_complete",False))
        self.assertFalse(intro.get("dependencies",[]))
        self.assertTrue(node("fieldwork.open_ledger")["optional"])

    def test_the_second_kiln_card_pays_each_profiles_own_recipe(self):
        # #432: every profile's card funds that profile's Integrated Kiln. Easy's spare chest and two hoppers are the one
        # intentional surplus. The plan still needs only the kiln lesson, so only the witness can fabricate it.
        chapters = quests.approved(quests.CHAPTERS)
        card = quests.stable_id("quest/fieldwork.kiln_commission")
        claims = {}
        for profile in quests.PROFILES:
            files, _ = quests.compile_book(chapters, profile=profile)
            q = next(q for name, data in files.items() if name.startswith("chapters/")
                     for q in json.loads(data)["quests"] if q["id"] == card)
            paid = Counter()
            for r in q["rewards"]:
                self.assertTrue(r["team_reward"], profile)
                paid[r["item"]["id"]] += r["count"]
                claims.setdefault(r["id"], set()).add(r["item"]["id"])
            result, parts, requires = quests.plans(quests.RES, profile)["integrated_kiln"]
            self.assertEqual((result, requires), ("coppermine:integrated_kiln", ("kiln",)), profile)
            self.assertEqual(paid - parts, Counter({"minecraft:chest": 1, "minecraft:hopper": 2}) if profile == "easy" else Counter(), profile)
            self.assertEqual(parts - paid, Counter(), profile)
        # A swapped part is a new claim: no claim key pays two different items across the profiles.
        self.assertTrue(all(len(items) == 1 for items in claims.values()), claims)

    def test_independent_routes_and_shared_plans_in_the_shipped_book(self):
        files, pages = quests.compile_book(quests.approved(quests.CHAPTERS))
        nodes = {q["id"]: q for name, raw in files.items() if name.startswith("chapters/")
                 for q in json.loads(raw)["quests"]}
        journal = {p["id"]: p["requires"] for p in pages}

        def check(key, *parents):
            with self.subTest(card=key):
                q = nodes[quests.stable_id("quest/" + key)]
                self.assertCountEqual(q.get("dependencies", []),
                                      [quests.stable_id("quest/" + p) for p in parents])
                self.assertEqual(q.get("hide_until_deps_complete", False), bool(parents))
                self.assertEqual(q.get("hide_details_until_startable", False), bool(parents))

        for key in ("homestead.compost", "homestead.spring", "homestead.pots",
                    "toolmaking.golemwork", "toolmaking.assembly_golem", "toolmaking.flintlock",
                    "toolmaking.clockwork_shotgun", "toolmaking.flintlock_ammunition",
                    "toolmaking.bronze", "toolmaking.steel", "toolmaking.rose_gold", "toolmaking.toolmaking_module",
                    "power_line.sun_cell", "power_line.red_wire", "power_line.first_light", "power_line.banked",
                    "power_line.dynamo", "power_line.turned_shaft", "power_line.power_plant",
                    "end_journey.wild_gate", "end_journey.eye_supply", "end_journey.entered"):
            check(key)
        check("homestead.gardener", "homestead.pots")
        check("toolmaking.treated", "toolmaking.omni_tool")
        check("toolmaking.engineering", "toolmaking.omni_tool")
        check("toolmaking.flintlock_barrel", "toolmaking.bronze")
        check("toolmaking.flintlock_action", "toolmaking.toolmaking_module")
        check("toolmaking.flintlock_sight", "toolmaking.toolmaking_module", "toolmaking.steel")
        check("toolmaking.shotgun_double_barrel", "toolmaking.clockwork_shotgun",
              "toolmaking.toolmaking_module", "toolmaking.bronze")
        for worker in ("mixer_golem", "press_golem"):
            check("toolmaking." + worker, "toolmaking.golemwork")
        check("toolmaking.artisan_golem", "toolmaking.assembly_golem", "toolmaking.mixer_golem", "toolmaking.press_golem")
        check("quarryworks.made_refinery", "quarryworks.mill_trial", "quarryworks.made_crusher")
        check("quarryworks.made_crusher", "quarryworks.roll_trial")
        check("quarryworks.coarse_sample")
        check("quarryworks.lamp_sample", "quarryworks.coarse_sample")
        check("quarryworks.blue_sample", "quarryworks.coarse_sample")
        check("power_line.night_shift", "power_line.sun_cell")
        check("power_line.concentrated", "power_line.sun_cell", "quarryworks.solar_foundry")
        check("power_line.more_cells", "quarryworks.solar_foundry")
        for milestone in ("dragon", "gateway", "returned", "resummoned"):
            check("end_journey." + milestone, "end_journey.entered")
            self.assertEqual(journal["end_journey." + milestone], ["coppermine:journey/" + milestone])
        gate = nodes[quests.stable_id("quest/end_journey.wild_gate")]
        self.assertEqual(gate["tasks"][0]["advancement"], "coppermine:journey/wild_gate")
        self.assertEqual({r["item"]["id"]: (r["count"], r["team_reward"]) for r in gate["rewards"]},
                         {"coppermine:toasted_seedcake": (6, True), "minecraft:torch": (16, True)})

    def test_chapter_lines_clear_other_cards(self):
        for chapter in quests.approved(quests.CHAPTERS):
            with self.subTest(chapter=chapter["id"]):
                nodes = {chapter["id"] + "." + q["id"]: q for q in chapter["quests"]}
                edges = [(p, k) for k, q in nodes.items() for p in q.get("requires", []) if p in nodes]
                self.assertEqual(geometry(nodes, edges), {"crossings": [], "through_nodes": []})

    def test_route_comparison_allows_shortcuts_but_protects_existing_players(self):
        def card(key, depth, *parents):
            return dict(id=key, depth=depth, requires=list(parents), x=depth, y=0, journal=None,
                        tasks=[{"id": key + ".task"}])

        before = dict(commit="old", chapters={"foo": {"id": "foo"}},
                      nodes={"a": card("a", 0), "b": card("b", 1, "a"), "c": card("c", 2, "b")})
        after = copy.deepcopy(before)
        after["nodes"]["c"] = card("c", 1, "a")
        after["nodes"]["d"] = card("d", 0)
        result = compare(before, after)
        self.assertEqual(result["added"], ["d"])
        self.assertEqual(result["moved"], ["c"])
        for edit in ({"id": "renamed"}, {"tasks": []}, {"rewards": [{"id": "bonus"}]},
                     {"journal": {"requires": []}}, {"requires": ["d"]}):
            with self.subTest(edit=edit), self.assertRaises(quests.Invalid):
                bad = copy.deepcopy(after)
                bad["nodes"]["c"].update(edit)
                compare(before, bad)

    def test_ampersands_are_escaped_for_ftb(self):
        self.q["title"] = "Rods & reels"
        self.q["text"] = ["Bring a rod & a reel.", '[{"text": "Raw & JSON"}]']
        lang = json.loads(self.build()[0]["lang/en_us.snbt"])
        q_id = quests.stable_id("quest/survey.inspect")
        self.assertEqual(lang[f"quest.{q_id}.title"], r"Rods \& reels")
        self.assertEqual(lang[f"quest.{q_id}.quest_desc"], [r"Bring a rod \& a reel.", '[{"text": "Raw & JSON"}]'])

    def test_draft_is_rehearsed_without_publishing(self):
        before = copy.deepcopy(self.book)
        proposal = copy.deepcopy(self.note)
        proposal.update(id="field_note", x=2)
        draft = {"status": "draft", "author": "Terra", "chapter": "journal", "quest": proposal}
        quests.review_draft(self.book, draft, self.data)
        self.assertEqual(before, self.book)
        proposal["rewards"] = [{"type": "command"}]
        with self.assertRaises(quests.Invalid):
            quests.review_draft(self.book, draft, self.data)
        self.assertEqual(before, self.book)

    def test_difficulty_mode_guidance_and_control_numbers(self):
        chapters = {c["id"]: {q["id"]: " ".join(q["text"]) for q in c["quests"]}
                    for c in quests.approved(quests.CHAPTERS)}
        lang = quests.load(quests.RES.parent / "assets/coppermine/lang/en_us.json")

        milling = quests.load(quests.RES / "create/recipe/milling/gravel.json")
        crushing = quests.load(quests.RES / "create/recipe/crushing/gravel.json")
        mill_coal = next(r["chance"] for r in milling["results"] if r.get("id") == "coppermine:coal_dust")
        crush_coal = next(r["chance"] for r in crushing["results"] if r.get("id") == "coppermine:coal_dust")
        self.assertEqual(mill_coal, 0.1875)
        self.assertEqual(crush_coal, 0.7)
        self.assertIn("18.75% (3 in 16)", lang["item.coppermine.assay.coal_source"])
        self.assertIn("70%", lang["item.coppermine.assay.coal_wheels"])
        self.assertIn("18.75% (three-in-sixteen)", chapters["assay"]["first_sample"])
        self.assertIn("70%", chapters["assay"]["wheel_trial"])

        terms = quests.shop_terms(quests.load(quests.RES / "coppermine/copperline/shop.json"))["drill"]
        self.assertEqual([terms[m] for m in ("easy", "normal", "expert", "extreme")], [(39, 0), (48, 0), (72, 1), (0, 0)])
        drill_text = chapters["quarryworks"]["mill_trial"]
        for snippet in ("39 XP on Easy", "48 XP on Normal", "72 XP on Expert after crafting one drill", "factory-only on Extreme"):
            self.assertIn(snippet, drill_text)

        self.assertIn("next world start", chapters["fieldwork"]["open_ledger"])
        self.assertIn("half of that 1.5× bench rate", chapters["fieldwork"]["project_table"])
        self.assertIn("Mechanical Pump", chapters["fanworks"]["made_chamber"])
        self.assertIn("Solar Heat Receiver", chapters["quarryworks"]["solar_foundry"])
        self.assertIn("milling and crushing lessons, on every difficulty", chapters["quarryworks"]["refinery_works"])
        self.assertIn("Redstone Grit", chapters["quarryworks"]["crusher_grit"])
        for run in ("crusher_grit", "quarry_fines"):
            self.assertIn("This run is optional", chapters["quarryworks"][run])
        # The two runs reward curiosity. No later card, fabrication plan or shop offer may wait for them.
        runs = {"crusher_grit", "quarry_fines"}
        for path in quests.CHAPTERS.glob("*.json"):
            for q in quests.load(path)["quests"]:
                self.assertFalse({f"quarryworks.{r}" for r in runs} & set(q.get("requires", [])), q["id"])
        for profile in quests.PROFILES:
            for plan, (_, _, lessons) in quests.plans(quests.RES, profile).items():
                self.assertFalse(runs & set(lessons), (profile, plan))
        for offer in quests.load(quests.RES / "coppermine/copperline/shop.json")["offers"]:
            self.assertFalse(any(f"quarry/{r}" in c for r in runs for c in offer.get("unlock", [])), offer["id"])
        for profile in quests.PROFILES:
            self.assertEqual(quests.plans(quests.RES, profile)["refinery_works"][2], ("quarry_mill", "quarry_rolls"), profile)
        self.assertIn("Geared Tool Bearing", chapters["quarryworks"]["advanced_refinery"])

        gearbox_jei = lang["jei.coppermine.compound_gearbox.crafting"]
        for snippet in ("Project Table", "two-stage gear train", "Mill Bushing"):
            self.assertIn(snippet, gearbox_jei)
        self.assertNotIn("no drawing", gearbox_jei.lower())

        geared_line = chapters["hydraulics"]["geared_line"]
        for snippet in ("Four times as fast", "Mill Bushing"):
            self.assertIn(snippet, geared_line)
        self.assertNotIn("no drawing", geared_line.lower())

        for part in ("pressure_frame", "mill_bushing", "ceramic_seal", "thermal_regulator", "frame_bank", "regulator_bank"):
            self.assertIn(f"item.coppermine.{part}.tooltip", lang)
            for mode in ("easy", "normal", "expert", "extreme"):
                line = lang[f"item.coppermine.{part}.mode.{mode}"]
                self.assertTrue(line.startswith(f"Active mode: {mode} • "), line)


if __name__ == "__main__":
    unittest.main()
