"""Read-only checks for the progression audit's Project Table evidence."""

from collections import Counter
import io
import json
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest
import zipfile

import audit_progression as audit
import quests


GEAR_FACT = "coppermine:hydraulics/gear_train"
GEAR_RECEIPT = "coppermine:hydraulics/made_compound_gearbox"
GEAR_PLANS = {
    f"coppermine:integration/compound_gearbox{tier}{route}"
    for tier in ("", "_2", "_3", "_4", "_5", "_6")
    for route in ("", "_from_stage", "_from_train")
    if route != "_from_train" or tier in ("_5", "_6")
}


class ProgressionTest(unittest.TestCase):
    def test_committed_profiles_match_quest_compiler(self):
        ref = audit.git("rev-parse", "HEAD").strip()
        with TemporaryDirectory() as directory:
            root = Path(directory)
            cmd = [sys.executable, audit.__file__, "--ref", ref, "--out", directory, "--prefix", "test"]
            run = subprocess.run(cmd, text=True, capture_output=True)
            self.assertEqual(run.returncode, 0, run.stderr)
            report = json.loads((root / "test-inventory.json").read_text(encoding="utf-8"))
            self.assertEqual(report["baseline_commit"], ref)
            self.assertEqual(report["mastery_facts"]["gear_train"], GEAR_FACT)
            base = {p["id"]: p for p in report["integration_plans"]}
            self.assertEqual({k for k, p in base.items() if GEAR_FACT in p["facts"]}, GEAR_PLANS)
            for plan in base.values():
                self.assertEqual(plan["facts"], [report["mastery_facts"][key] for key in plan["requires"]])

            # Let quests.plans read this commit's pack, including overlays, even in a dirty checkout.
            data = "coppermine/src/main/resources/data"
            archive = subprocess.check_output([
                "git", "archive", "--format=zip", ref, "--", f"{data}/coppermine/recipe/integration",
                f"{data}/coppermine/industrial_profiles",
            ], cwd=audit.ROOT)
            with zipfile.ZipFile(io.BytesIO(archive)) as pack:
                pack.extractall(root)
            profiles = report["integration_profiles"]
            self.assertEqual(set(profiles), set(quests.PROFILES))
            for name, summary in profiles.items():
                with self.subTest(profile=name):
                    expected = {"coppermine:integration/" + stem: list(lessons)
                                for stem, (_, _, lessons) in quests.plans(root / data, name).items()}
                    self.assertEqual(summary["requirements"], expected)
                    self.assertEqual(summary["integration_plans"], len(expected))
                    counts = Counter(key for keys in expected.values() for key in set(keys))
                    self.assertEqual(summary["plans_per_lesson"], counts)
                    self.assertEqual({key for key, keys in expected.items() if "gear_train" in keys}, GEAR_PLANS)

    def test_profile_replacements_preserve_type_receipt_and_product(self):
        base = {"type": "coppermine:integration", "receipt": GEAR_RECEIPT,
                "assembly": {"result": {"id": "coppermine:gearbox"}}}
        valid = base | {"assembly": {"result": {"id": "coppermine:gearbox", "count": 1}}}
        audit.check_replacement(base, valid, "valid.json")
        audit.check_replacement(None, {"type": "create:milling"}, "addition.json")
        for change in ({"type": "minecraft:crafting_shaped"}, {"receipt": GEAR_FACT},
                       {"assembly": {"result": {"id": "coppermine:gearbox", "count": 2}}},
                       {"assembly": {"result": {"id": "coppermine:other"}}}):
            with self.subTest(change=change), self.assertRaisesRegex(ValueError, "bad.json"):
                audit.check_replacement(base, base | change, "bad.json")
        with self.assertRaisesRegex(ValueError, "no base"):
            audit.check_replacement(None, valid, "addition.json")

    def test_corrupt_enum_or_missing_advancement(self):
        entry = 'GEAR_TRAIN("gear_train", GearTrain.LESSON, 1 << 18)'
        constant = 'static final String LESSON = "hydraulics/gear_train";'

        def resolve(entries, field=constant):
            sources = {"IntegrationPlan.java": f"enum Mastery {{ {entries}; }}", "GearTrain.java": field}
            return audit.mastery_facts("", "coppermine", sources.__getitem__, {GEAR_FACT}.__contains__)

        self.assertEqual(resolve(entry), {"gear_train": GEAR_FACT})
        for entries in (entry[:-1], entry.replace("1 << 18", "bit()"), entry.replace("gear_train", "bad-key"),
                        entry.replace("gear_train", "unknown_lesson"), entry + ", " + entry):
            with self.subTest(entries=entries), self.assertRaisesRegex(ValueError, "Mastery"):
                resolve(entries)
        with self.assertRaisesRegex(ValueError, "GearTrain.LESSON"):
            resolve(entry, constant.replace("LESSON", "OTHER"))
        with self.assertRaisesRegex(ValueError, "Missing advancement.*gear_train"):
            resolve(entry, constant.replace("hydraulics", "missing"))

    def test_plan_rejects_missing_or_malformed_lessons_and_receipts(self):
        valid = {"requires": ["gear_train"], "receipt": GEAR_RECEIPT}

        def resolve(recipe):
            return audit.plan_facts(recipe, {"gear_train": GEAR_FACT}, lambda fact: fact == GEAR_RECEIPT, "plan.json")

        self.assertEqual(resolve(valid), [GEAR_FACT])
        for keys in (None, [], "gear_train", [None], [{}], ["unknown_lesson"]):
            with self.subTest(keys=keys), self.assertRaisesRegex(ValueError, "plan.json.*requirement"):
                resolve({**valid, "requires": keys})
        for recipe in ({"requires": valid["requires"]}, {**valid, "receipt": "coppermine:missing"}):
            with self.subTest(recipe=recipe), self.assertRaisesRegex(ValueError, "plan.json.*receipt"):
                resolve(recipe)


if __name__ == "__main__":
    unittest.main()
