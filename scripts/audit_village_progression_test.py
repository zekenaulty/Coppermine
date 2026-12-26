"""Static replay and source drift checks for audit_village_progression.py."""

from bisect import bisect_right
import csv
import hashlib
import json
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest

import audit_village_progression as audit


JAVA = "coppermine/src/main/java/dev/zythis/coppermine/"
TRADES = ("MiningSkill", "HarvestSkill", "BuilderSkill")


def committed(path):
    return subprocess.check_output(["git", "show", f"HEAD:{path}"], cwd=audit.ROOT, env=audit.GIT_ENV)


class VillageProgressionTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.java = {name: audit.compact_java(committed(JAVA + name + ".java").decode())
                    for name in (*TRADES, "TradeRanks", "SkillTrees", "PassiveSkillEffects")}

    def test_committed_report_tracks_sources_ranks_and_base_odds(self):
        with TemporaryDirectory() as directory:
            root = Path(directory)
            cmd = [sys.executable, audit.__file__, "--ref", "HEAD", "--out", directory]
            subprocess.run(cmd, check=True, capture_output=True)
            inventory = (root / "source-inventory.json").read_bytes()
            report = json.loads(inventory)
            self.assertEqual(report["revision"], subprocess.check_output(
                ["git", "rev-parse", "HEAD"], cwd=audit.ROOT, text=True).strip())
            for name in self.java:
                path = JAVA + name + ".java"
                self.assertEqual(report["source_sha256"][path], hashlib.sha256(committed(path)).hexdigest())
            with (root / "quests.csv").open(encoding="utf-8", newline="") as f:
                self.assertEqual([row["quest"] for row in csv.DictReader(f)],
                                 [row["quest"] for row in report["quests"]])
            repeat = subprocess.run(cmd, capture_output=True, text=True)
            self.assertNotEqual(repeat.returncode, 0)
            self.assertIn("already exists", repeat.stderr)
            self.assertEqual((root / "source-inventory.json").read_bytes(), inventory)

        literal = committed(JAVA + "TradeRanks.java").decode().split("START", 1)[1].split("{", 1)[1].split("}", 1)[0]
        expected = [int(v) for v in literal.split(",") if v.strip()]
        for name in TRADES:
            trade = report["skills"][name]
            with self.subTest(name=name):
                thresholds = trade["rank_thresholds"]
                self.assertEqual(thresholds, expected)
                self.assertEqual((len(thresholds), thresholds[-1]), (40, 624500))
                self.assertEqual([bisect_right(thresholds, n) for n in (0, 29900, 30000, 624500)], [1, 10, 11, 40])
                odds = ([16, 14, 13, 11, 10, 9, 8, 7, 6, 5] if name == "MiningSkill"
                        else [14, 13, 12, 10, 9, 8, 7, 6, 5, 4])
                self.assertEqual(trade["manual_rank_cap"], 10)
                self.assertEqual(trade["find_odds_denominators"], odds)
                self.assertEqual(trade["find_odds_denominators_by_rank"], odds + [odds[-1]] * 30)
        self.assertEqual(report["skills"]["BuilderSkill"]["project_table_odds_denominators_by_rank"],
                         [11, 10, 9, 7, 6, 5, 4, 3] + [2] * 32)

    def test_literal_curve_without_shared_sources_preserves_old_fields(self):
        legacy = audit.compact_java("""
            // static final int[] START = TradeRanks.START;
            static final int[] START = {0, 32, 128};
            private static final int[] ODDS = {14, 13, 12};
            static int rank(long n) { int r=1; while(r<START.length && n>=START[r]) r++; return r; }
            boolean find = dry >= maxDry || rand.nextInt(ODDS[r-1]) == 0;
        """)
        self.assertEqual(audit.trade_skill("HarvestSkill", {"HarvestSkill": legacy}.__getitem__),
                         {"rank_thresholds": [0, 32, 128], "find_odds_denominators": [14, 13, 12]})

    def test_unknown_references_caps_thresholds_and_rolls_fail(self):
        for name, before, after, error in (
            ("MiningSkill", "TradeRanks.START", "Other.START", "START"),
            ("TradeRanks", "30000,", "24576,", "increase"),
            ("TradeRanks", "MANUAL_MASTERY=10", "MANUAL_MASTERY=11", "ODDS"),
            ("TradeRanks", "Math.min", "Math.max", "manual"),
            ("SkillTrees", "earned>=TradeRanks.START", "earned>TradeRanks.START", "tradeRank"),
            ("MiningSkill", "rand,ODDS[TradeRanks.manual(r)-1]", "rand,ODDS[r-1]", "player find"),
            ("HarvestSkill", "TradeRanks.manual(rank(marks))-1", "rank(marks)-1", "findOdds"),
            ("HarvestSkill", "ODDS={14,", "ODDS={0,", "positive"),
            ("BuilderSkill", "projectTable?Math.max(2,", "projectTable?Math.max(3,", "Project Table"),
            ("PassiveSkillEffects", "1.0/odds", "2.0/odds", "PassiveSkillEffects"),
        ):
            with self.subTest(name=name, before=before):
                self.assertIn(before, self.java[name])
                java = {**self.java, name: self.java[name].replace(before, after, 1)}
                with self.assertRaisesRegex(ValueError, error):
                    audit.trade_skill(name if name in TRADES else "MiningSkill", java.__getitem__)

    def test_milestone_xp_follows_java_threshold_and_excludes_existing_rewards(self):
        builder = self.java["BuilderSkill"]
        marks, event_xp = audit.building_milestones(builder, "coppermine")
        self.assertEqual(marks["field/project_table"], 12)
        self.assertEqual([event_xp(n, 0) for n in (0, 17, 18)], [0, 10, 16])
        self.assertEqual(event_xp(18, 1), 0)
        _, changed = audit.building_milestones(builder.replace(">=18?16:10", ">=20?15:8"), "coppermine")
        self.assertEqual([changed(n, 0) for n in (19, 20)], [8, 15])
        for token in ('Map.entry("field/project_table",12)', "experience()==0", "bonusMarks>=18"):
            with self.subTest(token=token), self.assertRaisesRegex(ValueError, "BuilderSkill"):
                audit.building_milestones(builder.replace(token, "unknown()"), "coppermine")


if __name__ == "__main__":
    unittest.main()
