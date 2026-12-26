import io
import json
import pathlib
import tempfile
import unittest
from contextlib import redirect_stderr

import production_benchmark as bench


def line(scenario, exact, seeded):
    report = {"scenario": scenario, "setup": {"profile_rules": "expert", "seed": "395"},
              "exact": exact, "seeded": seeded, "converted": {}}
    return "[10:00:00] [Server thread/INFO] [de.zy.co.ProductionBenchmarkGameTests/]: " + bench.MARKER + json.dumps(report)


class ProductionBenchmarkTest(unittest.TestCase):
    def test_reads_report_lines_and_keeps_the_last_per_scenario(self):
        log = "\n".join(["noise", line("a", {"strokes": 1}, {}), line("b", {}, {"pockets": 5}), line("a", {"strokes": 2}, {})])
        found = bench.reports(log)
        self.assertEqual(sorted(found), ["a", "b"])
        self.assertEqual(found["a"]["exact"]["strokes"], 2)

    def test_tolerances_are_four_poisson_deviations_or_one_step(self):
        self.assertEqual(bench.tolerance("pockets", 0), 4)
        self.assertEqual(bench.tolerance("pockets", 800), 114)
        self.assertEqual(bench.tolerance("talent.mining_rhythm", 3), 1)
        self.assertEqual(bench.tolerance("tool.mining_level", 12), 1)

    def test_exact_values_must_match_and_seeded_values_stay_in_their_band(self):
        found = bench.reports(line("a", {"strokes": 100}, {"pockets": 100}))
        baseline = bench.baseline_from(found)
        self.assertTrue(all(row[-1] for row in bench.compare(found["a"], baseline)))
        moved = bench.reports(line("a", {"strokes": 101}, {"pockets": 140}))["a"]
        rows = {row[1]: row for row in bench.compare(moved, baseline)}
        self.assertFalse(rows["strokes"][-1])
        self.assertTrue(rows["pockets"][-1])
        real_change = bench.reports(line("a", {"strokes": 100}, {"pockets": 150}))["a"]
        self.assertFalse({row[1]: row for row in bench.compare(real_change, baseline)}["pockets"][-1])

    def test_near_values_move_by_one_percent(self):
        self.assertEqual(bench.near_band(0), 1)
        self.assertEqual(bench.near_band(7), 1)
        self.assertEqual(bench.near_band(4715), 48)
        report = json.loads(line("a", {}, {})[line("a", {}, {}).index(bench.MARKER) + len(bench.MARKER):])
        report["near"] = {"strokes": 4715}
        baseline = bench.baseline_from({"a": report})
        self.assertEqual(baseline["scenarios"]["a"]["near"]["strokes"], {"value": 4715, "tolerance": 48})
        moved = dict(report, near={"strokes": 4760})
        self.assertTrue(all(row[-1] for row in bench.compare(moved, baseline)))
        regressed = dict(report, near={"strokes": 4600})
        self.assertFalse(all(row[-1] for row in bench.compare(regressed, baseline)))

    def test_new_values_and_scenarios_need_a_deliberate_rebaseline(self):
        baseline = bench.baseline_from(bench.reports(line("a", {"strokes": 1}, {})))
        extra = bench.reports(line("a", {"strokes": 1}, {"pockets": 3}))["a"]
        self.assertFalse(all(row[-1] for row in bench.compare(extra, baseline)))
        unknown = bench.reports(line("b", {"strokes": 1}, {}))["b"]
        self.assertFalse(all(row[-1] for row in bench.compare(unknown, baseline)))

    def test_incomplete_log_cannot_pass_or_replace_reviewed_baseline(self):
        with tempfile.TemporaryDirectory() as folder:
            log = pathlib.Path(folder, "run.log")
            target = pathlib.Path(folder, "baseline.json")
            a, b, c = (line(name, {"strokes": 1}, {}) for name in "abc")
            original = json.dumps(bench.baseline_from(bench.reports(a + "\n" + b)))
            target.write_text(original, encoding="utf-8")
            args = [str(log), "--baseline", str(target)]
            for command in ("report", "rebaseline"):
                for text, reason in ((a, "Missing benchmark scenarios: b"),
                                     (a + "\n[another/logger]: " + b, "Missing benchmark scenarios: b"),
                                     (a + "\n" + c, "Missing benchmark scenarios: b"),
                                     (a + "\n" + a, "Repeated benchmark scenario: a"),
                                     (a + "\n" + line("b", {}, {}), "No measured values"),
                                     (a + "\n" + line("b", {"strokes": True}, {}), "Malformed measurements")):
                    log.write_text(text, encoding="utf-8")
                    with self.subTest(command=command, reason=reason), redirect_stderr(io.StringIO()) as err:
                        self.assertNotEqual(bench.main([command, *args]), 0)
                        self.assertIn(reason, err.getvalue())
                        self.assertEqual(target.read_text(encoding="utf-8"), original)
            log.write_text("\n".join([a, b, c]), encoding="utf-8")
            with redirect_stderr(io.StringIO()):
                self.assertNotEqual(bench.main(["report", *args]), 0)
            self.assertEqual(bench.main(["rebaseline", *args]), 0)
            self.assertEqual(bench.main(["report", *args]), 0)

    def test_rebaseline_writes_the_file_the_gametests_read(self):
        with tempfile.TemporaryDirectory() as folder:
            log = pathlib.Path(folder, "run.log")
            log.write_text(line("a", {"strokes": 7}, {"pockets": 9}), encoding="utf-8")
            target = pathlib.Path(folder, "baseline.json")
            self.assertEqual(bench.main(["rebaseline", str(log), "--baseline", str(target)]), 0)
            written = json.loads(target.read_text(encoding="utf-8"))
            self.assertEqual(written["scenarios"]["a"]["exact"], {"strokes": 7})
            self.assertEqual(written["scenarios"]["a"]["seeded"]["pockets"], {"value": 9, "tolerance": 12})
            self.assertIn("rerun_after_changes_to", written)
            out = io.StringIO()
            self.assertEqual(bench.render(bench.reports(log.read_text(encoding="utf-8")), written, out), 0)


if __name__ == "__main__":
    unittest.main()
