"""Negative controls for the disposable Hub pilot. No launch, network or world edits."""
import tempfile
import unittest
from pathlib import Path

from scenarios import expert_hub as proof


class HubPilotTest(unittest.TestCase):
    def setUp(self):
        self.first = {"pos": [.5, 64, 31.5], "dimension": "minecraft:overworld", "home": {},
                      "items": {0: ["minecraft:written_book", 1], 1: ["coppermine:workshop_manual", 1]}}

    def test_unexpected_start(self):
        proof.verify_start(self.first)
        for changed in ({"dimension": proof.OCEAN}, {"home": {"Homes": [{}]}},
                        {"home": {"StarterMembers": [proof.WORDS]}},
                        {"items": {**self.first["items"], 2: ["minecraft:bucket", 1]}}):
            with self.subTest(changed=changed), self.assertRaises(RuntimeError):
                proof.verify_start({**self.first, **changed})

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
