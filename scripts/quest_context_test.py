import unittest
from quest_context import context


class ContextTests(unittest.TestCase):
    def test_focus_includes_both_directions(self):
        c=context("resonance.delivery")
        self.assertEqual(c["nodes"].keys(), {"resonance.tuned","resonance.delivery","resonance.return_trip","resonance.linekeeper"})
        self.assertEqual(c["nodes"]["resonance.return_trip"]["requires"], ["resonance.delivery"])

    def test_deterministic_approved_only(self):
        all_cards=context()
        self.assertEqual(all_cards,context())
        self.assertEqual(all_cards["approved_sha256"],context("fieldwork.survey")["approved_sha256"])
        self.assertNotIn("fieldwork.compare_torch_lines",all_cards["known_quest_ids"])
        self.assertIn("coppermine:postmark/signal", all_cards["available_advancements"])
        self.assertEqual(all_cards["reward_catalog"]["survey_compass"]["item"], "coppermine:survey_compass")

    def test_passenger_journal_requires_a_real_crossing(self):
        c=context("resonance.return_trip")
        self.assertEqual(set(c["nodes"]["resonance.return_trip"]["opens"]), {"resonance.passage", "resonance.made_station"})
        q=c["nodes"]["resonance.passage"]
        self.assertTrue(q["optional"])
        self.assertEqual(q["requires"], ["resonance.return_trip"])
        self.assertEqual([(t["type"], t["value"]) for t in q["tasks"]], [("advancement", "coppermine:resonance/passage")])
        self.assertEqual(q["facts"], ["coppermine:resonance/passage"])
        self.assertTrue(q["journal"].strip())

    def test_field_kit_instructions_start_open_and_journal_waits_for_use(self):
        for action in ("first_supper", "measure_route"):
            with self.subTest(action=action):
                key = "fieldwork." + action
                q = context(key)["nodes"][key]
                fact = "coppermine:field/" + action
                self.assertTrue(q["optional"])
                self.assertEqual(q["requires"], [])
                self.assertEqual([(t["type"], t["value"]) for t in q["tasks"]], [("advancement", fact)])
                self.assertEqual(q["facts"], [fact])
                self.assertTrue(q["journal"].strip())

    def test_compact_blueprints_are_optional_and_record_fabrication(self):
        for key, shown_after in (
            ("fieldwork.made_kiln", "fieldwork.kiln"),
            ("fieldwork.made_liner", "fieldwork.made_kiln"),
            ("resonance.made_station", "resonance.return_trip"),
        ):
            with self.subTest(blueprint=key):
                q = context(key)["nodes"][key]
                fact = "coppermine:integration/" + key.split(".")[1]
                self.assertTrue(q["optional"])
                self.assertEqual(q["requires"], [shown_after])
                self.assertEqual([(t["type"], t["value"]) for t in q["tasks"]], [("advancement", fact)])
                self.assertEqual(q["facts"], [fact])

    def test_assay_options_are_independent_and_rewards_stay_on_the_proven_job(self):
        c=context()
        cards=c["nodes"]
        pairs={
            "first_sample": ("first_sample", [], {}),
            "dry_receipt": ("dry_receipt", ["first_sample"], {"assay_fan_propeller":("create:propeller",1),
                                                            "assay_water_bucket":("minecraft:bucket",1)}),
            "wheel_commission": ("mill_batch", ["first_sample"], {"assay_crushing_wheels":("create:crushing_wheel",2)}),
            "wash_receipt": ("wash_receipt", ["dry_receipt"], {}),
            "wheel_trial": ("wheel_trial", ["wheel_commission"], {}),
            "dispatch": ("sample_delivered", ["wash_receipt","wheel_trial"], {"assay_receiving_hopper":("minecraft:hopper",1)})
        }
        for key,(milestone, deps, goods) in pairs.items():
            with self.subTest(card=key):
                q=cards["assay."+key];fact="coppermine:assay/"+milestone
                self.assertEqual(q.get("optional",False),key=="dispatch")
                self.assertEqual(q.get("requires",[]),["assay."+d for d in deps])
                self.assertEqual([(t["type"],t["value"]) for t in q["tasks"]],[("advancement",fact)])
                self.assertIn(fact,q["facts"])
                self.assertTrue(q["journal"])
                self.assertEqual(set(q.get("rewards",[])),set(goods))
                for reward,(item,count) in goods.items():
                    spec=c["reward_catalog"][reward]
                    self.assertEqual((spec["item"],spec["count"],spec["requiresAdvancement"],spec["team"]),(item,count,fact,True))
        self.assertFalse(any(dep.startswith("assay.") for key,q in cards.items() if not key.startswith("assay.")
                             for dep in q.get("requires",[])))

    def test_shared_wheels_and_a_tuned_route_can_earn_quarry_postage(self):
        c=context()
        card=c["nodes"]["assay.quarry_postage"]
        self.assertTrue(card["optional"])
        self.assertEqual(card["requires"],["resonance.tuned"])
        fact="coppermine:assay/quarry_postage"
        self.assertEqual([(t["type"],t["value"]) for t in card["tasks"]],[("advancement",fact)])
        self.assertEqual(card["facts"],[fact])
        self.assertTrue(card["journal"])
        self.assertEqual(card["rewards"],["assay_receiving_comparator"])
        reward=c["reward_catalog"][card["rewards"][0]]
        self.assertEqual((reward["item"],reward["count"],reward["requiresAdvancement"],reward["team"]),
                         ("minecraft:comparator",1,fact,True))

    def test_bad_id_is_explicit(self):
        with self.assertRaises(ValueError):
            context("absent.chapter")


if __name__=="__main__":
    unittest.main()

