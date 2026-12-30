"""Standalone checks for the informed-only preview. No game test registration."""
import subprocess
import sys
import unittest

from preview import HERE, Sheet, checked, inputs, scenarios


class MillPreview(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        row, cls.player, cls.builder = inputs()
        cls.cases = scenarios(row)
        cls.spruce = "minecraft:spruce_slab[type=bottom,waterlogged=false]"
        cls.brick = "minecraft:brick_slab[type=bottom,waterlogged=false]"

    def test_roof_choices(self):
        self.assertEqual(self.player, ("planks", "slabs", "stairs"))
        self.assertEqual(self.builder, ("planks", "slabs"))
        self.assertNotIn("stairs", self.builder)

    def test_future_and_issued(self):
        original = tuple(Sheet(v, self.spruce) for v in (None, 1, 2))
        expected = {
            "unchanged": ("UNCHANGED", self.spruce),
            "example": ("SIMULATED", self.brick),
            "require-brick": ("DECLINED", self.spruce),
            "missing": ("DECLINED", self.spruce),
            "revert": ("SIMULATED", self.spruce),
        }
        self.assertEqual(self.cases.keys(), expected.keys())
        for key, (_, before, sample, intent) in self.cases.items():
            with self.subTest(key=key):
                after, status, _ = before.propose(sample, intent)
                self.assertEqual((status, after.future), (expected[key][0], Sheet(2, expected[key][1])))
                self.assertEqual(after.issued, original + ((Sheet(2, self.brick),) if key == "revert" else ()))
                self.assertEqual(after.issue().issued[-1], after.future)
                if status in ("UNCHANGED", "DECLINED"):
                    self.assertIs(after, before)

    def test_same_picture_cannot_authorize_payment(self):
        _, base, edit, _ = self.cases["example"]
        shown, _, _ = base.propose(edit, "example")
        self.assertEqual(shown.future.sample, self.brick)
        again, status, _ = shown.propose(edit, "require-brick")
        self.assertIs(again, shown)
        self.assertEqual(status, "DECLINED")

    def test_unreviewed_input_stops(self):
        with self.assertRaisesRegex(ValueError, "differs"):
            checked(HERE / "roof.tsv", "unreviewed")

    def test_commands(self):
        for args, code, text in (
            (["unchanged"], 0, "UNCHANGED"),
            (["edited", "--intent", "example"], 0, "brick slab shown"),
            (["edited", "--intent", "require-brick"], 2, "cannot require brick"),
            (["edited"], 2, "Intent missing"),
            (["revert"], 0, "brick slab still shown"),
            (["demo"], 0, "Revert example"),
        ):
            with self.subTest(args=args):
                p = subprocess.run([sys.executable, "-B", HERE / "preview.py", *args],
                                   text=True, capture_output=True)
                self.assertEqual(p.returncode, code, p.stderr)
                self.assertIn(text, p.stdout)
                if code == 2:
                    self.assertIn("DECLINED", p.stdout)
                    self.assertIn("spruce slab shown", p.stdout)


if __name__ == "__main__":
    unittest.main(verbosity=2)
