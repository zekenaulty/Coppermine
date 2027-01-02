import unittest

from gametest_memory import MIB, read_run, summarize


def sample(phase, batch="-", size=0, live=400, teams=10):
    return (f"GTMEM phase={phase} batch={batch} tests={size} uptimeMs=2000 limit={1000*MIB} "
            f"used={live*MIB} peak={900*MIB} postGc={live*MIB} gcEndMs=1600 gcMs=93 "
            f"advancements=0 stats=0 sweptAdvancements=1 sweptStats=1 teams={teams}")


def run(live=400, name="workshop:0", revision="candidate"):
    return read_run([
        "2 tests are now running at position 0, 0, 0",
        f"[minecraft/GameTestRunner]: Running test batch '{name}' (2 tests)...",
        sample("batch", name, 2, live),
        sample("suite", live=live),
        "===== 2 GAME TESTS COMPLETE IN 4.1 s =====",
        "[minecraft/GameTestServer]: All 2 required tests passed :)",
        "All dimensions are saved",
        sample("shutdown", live=live, teams=-1),
        "Game test server shutting down",
    ], revision)


class MemoryReportTest(unittest.TestCase):
    def test_clean_and_unloaded_teams(self):
        data = run()
        self.assertEqual({"teams": ["shutdown"]}, data["unavailable"])
        report, warnings = summarize(data)
        self.assertEqual([], warnings)
        self.assertIn("workshop:0", report)
        self.assertIn("Unavailable teams", report)

    def test_only_compare_matching_coverage_and_limit(self):
        old = run(revision="control")
        self.assertEqual([], summarize(run(), old)[1])
        report, warnings = summarize(run(520), old)
        self.assertIn("+120.0 MiB", report)
        self.assertEqual(1, len(warnings))
        self.assertEqual([], summarize(run(520, "another:0"), old)[1])
        old["limit"] *= 2
        self.assertEqual([], summarize(run(520), old)[1])

    def test_growth_warns_without_a_baseline(self):
        report, warnings = summarize(run(760))
        self.assertIn("75%", warnings[0])
        self.assertIn("workshop:0", warnings[0])
        self.assertIn("Warning", report)

    def test_late_peak_and_residual_registrations(self):
        data = run()
        data["samples"][-1].update(peak=950*MIB, stats=1)
        warnings = summarize(data)[1]
        self.assertEqual(2, len(warnings))
        self.assertIn("shutdown", warnings[0])

    def test_no_samples_and_incomplete_shutdown(self):
        self.assertTrue(summarize(read_run([], "missing"))[1])
        data = read_run(["Running test batch 'workshop:0' (2 tests)...",
                         "GTMEM phase=batch", sample("suite", live=-1),
                         "All 2 required tests passed :)",
                         "All dimensions are saved"], "broken")
        self.assertIn("missing workshop:0 (2)", data["gaps"])
        self.assertIn("no observed post-GC heap", data["gaps"])
        self.assertIn("incomplete suite or shutdown samples", data["gaps"])
        self.assertTrue(summarize(data)[1])
