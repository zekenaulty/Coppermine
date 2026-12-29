"""Negative controls for the disposable Hub pilot. No launch, network or world edits."""
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import Mock, call

from scenarios import expert_hub as proof


class HubPilotTest(unittest.TestCase):
    def setUp(self):
        self.first = {"pos": [.5, 64, 31.5], "dimension": "minecraft:overworld", "home": {},
                      "charted": 0, "discoveries": 0,
                      "items": {0: ["minecraft:written_book", 1], 1: ["coppermine:workshop_manual", 1]}}

    def test_clock_retry_is_observation_only(self):
        run = proof.Run.__new__(proof.Run)
        run.report = {}
        run.session = Mock()
        run.isolated = Mock()
        run.session.act.side_effect = [SystemExit("not in a world: no game time to wait on"), None]
        run.settle("arrival", 50)
        run.isolated.assert_called_once_with(joined=True)
        self.assertEqual(run.session.act.call_args_list, [call("arrival", "settle", 50)] * 2)
        run.session.act.side_effect = SystemExit("frozen")
        with self.assertRaisesRegex(SystemExit, "frozen"):
            run.settle("arrival", 50)

    def test_unmatched_build_log(self):
        record = "main " + "a" * 12 + " " + "b" * 64
        proof.verify_build(record, "a" * 40, "b" * 64)
        for text in (record.replace("a", "c"), record.replace("b", "d"), record + "\n" + record):
            with self.assertRaisesRegex(RuntimeError, "build record"):
                proof.verify_build(text, "a" * 40, "b" * 64)

    def test_book_and_settings_must_survive_restart(self):
        book = {"data.snbt": "1", "chapters/a.snbt": "2"}
        profile = {"effective": {"config": "abc"}, "book": book, "packs": "vanilla"}
        generated = {**book, "chapter_groups.snbt": "e57d8311aec9f524911ed1313cabf138bb7fa5a2d3ba985a00a2a267ff35ef78"}
        proof.verify_profile(profile, {**profile, "book": generated})
        for changed in ({"packs": "other"}, {"book": {}}, {"effective": {"config": "def"}},
                        {"book": {**book, "chapters/a.snbt": "3"}},
                        {"book": {**book, "chapter_groups.snbt": "other"}}):
            with self.assertRaises(RuntimeError):
                proof.verify_profile(profile, {**profile, **changed})

    def test_same_device_mount_and_escaped_path(self):
        private = Path("/qa/example run")
        proof.check_mounts(private, "1 2 3:4 / /qa/example rw")
        with self.assertRaisesRegex(RuntimeError, "mount"):
            proof.check_mounts(private, r"1 2 3:4 / /qa/example\040run/save rw")

    def test_atlas_can_be_absent_until_travel_earns_credit(self):
        for ledger in ({}, {"TravelAtlas": {}}, {"TravelAtlas": {"Charted": 0}}):
            self.assertEqual(proof.exploration(ledger), {"charted": 0, "discoveries": 0})
        self.assertEqual(proof.exploration({"TravelAtlas": {"Charted": 2, "Discoveries": 1}}),
                         {"charted": 2, "discoveries": 1})

    def test_protected_login_rejects_exploration_credit(self):
        for key in ("Charted", "Discoveries"):
            with self.subTest(key=key), self.assertRaisesRegex(RuntimeError, "exploration credit"):
                proof.verify_start({**self.first, **proof.exploration({"TravelAtlas": {key: 1}})})

    def test_arrival_requires_destination_without_a_screen(self):
        status = {"in_world": True, "world": {"dimension": proof.OCEAN, "game_time": 100},
                  "screen": {"present": False}}
        self.assertTrue(proof.arrived(status, proof.OCEAN))
        self.assertFalse(proof.arrived(status, "minecraft:overworld"))
        for changed in ({"in_world": False}, {"screen": {"present": True}}, {"screen": {}}):
            self.assertFalse(proof.arrived({**status, **changed}, proof.OCEAN))

    def test_unexpected_start(self):
        proof.verify_start(self.first)
        for changed in ({"dimension": proof.OCEAN}, {"home": {"Homes": [{}]}},
                        {"home": {"StarterMembers": [proof.WORDS]}},
                        {"items": {**self.first["items"], 2: ["minecraft:bucket", 1]}}):
            with self.subTest(changed=changed), self.assertRaises(RuntimeError):
                proof.verify_start({**self.first, **changed})

    def test_background_reserve_only(self):
        reserve = {"Next": [0, 0, 0, 1]}
        proof.verify_start({**self.first, "home": reserve})
        self.assertEqual(proof.ownership(self.first), proof.ownership({"home": reserve}))
        with self.assertRaisesRegex(RuntimeError, "allocation"):
            proof.verify_start({**self.first, "home": {"Next": [0, 0, 1, 1]}})

    def test_gate_retry_requires_opt_in_and_restores_rate(self):
        run = proof.Run.__new__(proof.Run)
        run.report = {}
        run.args = SimpleNamespace(slow_retry=False)
        run.gate = Mock(return_value="village timeout")
        run.cmd = Mock()
        with self.assertRaisesRegex(RuntimeError, "village timeout"):
            run.visit("founded")
        run.cmd.assert_not_called()
        run.args.slow_retry = True
        run.reach = Mock()
        run.landing = Mock()
        for result in ("arrived", RuntimeError("failed")):
            run.cmd = Mock(side_effect=["4.0 per second", "20.0 per second"])
            run.gate = Mock(side_effect=["village timeout", result])
            if result == "arrived":
                run.visit("founded")
                self.assertEqual([a["tickrate"] for a in run.report["gate_attempts"]], [20, 4])
            else:
                with self.assertRaisesRegex(RuntimeError, "failed"):
                    run.visit("founded")
            self.assertEqual(run.cmd.call_args_list, [call("tick rate 4"), call("tick rate 20")])

    def test_retry_may_select_another_plot_but_cannot_move_it_again(self):
        trial = {"gate_attempts": [{"tickrate": 20, "result": "village timeout"},
                                   {"tickrate": 4, "result": "arrived"}], "login": self.first}
        home = {"Homes": [{"Owner": proof.WORDS}], "Next": [0, 0, 2, 1]}
        for step in ("founded", "taken", "rejoined", "revisit"):
            trial[step] = {"home": home, "pos": [8192.5, 64, .5]}
        self.assertEqual(proof.validate_route(trial), 8192)
        trial["rejoined"]["home"] = {**home, "Homes": []}
        with self.assertRaisesRegex(RuntimeError, "ownership"):
            proof.validate_route(trial)
        trial["rejoined"]["home"] = home
        trial["revisit"]["pos"] = [4096.5, 64, .5]
        with self.assertRaisesRegex(RuntimeError, "address"):
            proof.validate_route(trial)

    def test_moved_exactly_once(self):
        remaining = {24: ["coppermine:companion_golem", 1], 25: ["coppermine:omni_tool", 1]}
        moved = {**self.first["items"], 8: ["minecraft:bucket", 1]}
        proof.verify_stores(self.first, remaining, {"items": moved, "barrel": remaining})
        for items, barrel in [(self.first["items"], remaining), (moved, {}),
                              (moved, {**remaining, 19: moved[8]}),
                              ({**moved, 7: moved[8]}, remaining), ({**moved, 8: ["minecraft:bucket", 2]}, remaining)]:
            with self.subTest(items=items, barrel=barrel), self.assertRaises(RuntimeError):
                proof.verify_stores(self.first, remaining, {"items": items, "barrel": barrel})

    def test_lease_does_not_follow_links_or_replaced_marker(self):
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp).resolve() / "pilot"
            folder.mkdir()
            marker = folder / proof.qa.MARKER
            marker.touch()
            original = proof.identity(folder)
            proof.validate_tree(folder, original)
            link = folder / "foreign"
            link.symlink_to(folder.parent, target_is_directory=True)
            with self.assertRaises(RuntimeError):
                proof.validate_tree(folder, original)
            link.unlink()
            marker.rename(folder / "old")
            marker.touch()
            with self.assertRaises(RuntimeError):
                proof.validate_tree(folder, original)

    def test_bucket_readback_and_incomplete_reply(self):
        reply = 'Block has the following block data: [{count: 1, Slot: 19b, id: "minecraft:bucket"}]'
        self.assertEqual(proof.parse_barrel(reply), {19: proof.starter()[19]})
        for broken in (reply[:-3], reply + reply, "No block entity", reply.replace("count:", "missing:")):
            with self.assertRaises(RuntimeError):
                proof.parse_barrel(broken)

    def test_repeat_rejects_alias_or_failed_lease(self):
        with self.assertRaisesRegex(RuntimeError, "same attempt"):
            proof.compare({"name": "a"}, {"name": "a"})
        with self.assertRaisesRegex(RuntimeError, "cleanup"):
            proof.compare({"name": "a", "cleaned": False}, {"name": "b"})
