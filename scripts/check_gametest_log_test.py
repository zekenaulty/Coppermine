import json
import unittest

import production_benchmark as benchmark
from check_gametest_log import BATCHES, MIN_REQUIRED, check


def batch(name, n):
    return f"[minecraft/GameTestRunner]: Running test batch '{name}' ({n} tests)..."


def scenario(name):
    return "[de.zy.co.ProductionBenchmarkGameTests/]: " + benchmark.MARKER + json.dumps(
        {"scenario": name, "exact": {"strokes": 1}})


def run_lines(n=MIN_REQUIRED):
    prefix = "[01:24:01] [Server thread/INFO] [minecraft/GameTestServer]: "
    names = json.loads(benchmark.BASELINE.read_text(encoding="utf-8"))["scenarios"]
    return [
        prefix + f"{n} tests are now running at position 1, -59, 2!",
        *(batch(name, count) for name, count in BATCHES.items()),
        *(scenario(name) for name in names),
        batch("defaultBatch:0", 1),  # Real repeat, not an additional registered test.
        prefix + f"========= {n} GAME TESTS COMPLETE IN 4.252 min ======================",
        prefix + f"All {n} required tests passed :)",
    ]


class GameTestEvidence(unittest.TestCase):
    def test_complete_run_and_additions(self):
        self.assertEqual(sum(BATCHES.values()), MIN_REQUIRED)
        self.assertTrue(all(type(size) is int and size > 0 for size in BATCHES.values()))
        self.assertEqual(check(run_lines()), MIN_REQUIRED)
        more = run_lines(MIN_REQUIRED + 3)
        more[more.index(batch("conduit_world:0", 11))] = batch("conduit_world:0", 12)
        more.insert(1, batch("extra:0", 2))
        self.assertEqual(check(more), MIN_REQUIRED + 3)

    def test_bad_runs_are_rejected(self):
        full = run_lines()
        other = run_lines(MIN_REQUIRED + 1)
        for lines in ([], run_lines(0), run_lines(MIN_REQUIRED - 1), other, full[:-1], full[1:],
                      full[::-1], full + full, full[:-1] + other[-1:], other[:1] + full[1:],
                      full + ["[minecraft/GameTestServer]: 1 required tests failed :("],
                      full + ["[minecraft/GameTestServer]: Game test server crashed"],
                      full[:-1] + [f"[another/logger]: All {MIN_REQUIRED} required tests passed :)"]):
            with self.assertRaises(ValueError):
                check(lines)

    def test_unchanged_total_cannot_hide_a_missing_or_smaller_batch(self):
        for replacement in ([batch("other:0", 11)],
                            [batch("conduit_world:0", 10), batch("other:0", 1)],
                            [batch("conduit_world:0", 10), batch("conduit_world:0", 1)]):
            full = run_lines()
            full.remove(batch("conduit_world:0", 11))
            full[1:1] = replacement
            with self.assertRaisesRegex(ValueError, "conduit_world:0"):
                check(full)

    def test_progress_and_unrelated_output_cannot_supply_missing_evidence(self):
        for missing in (batch("block_connections:0", 3), scenario("forge_hand_stone_hammer_held")):
            full = run_lines()
            full.remove(missing)
            full.insert(1, "[another/logger]: " + missing)
            with self.assertRaisesRegex(ValueError, "Missing"):
                check([missing] + full + [missing])

    def test_duplicate_or_renamed_benchmark_does_not_replace_a_scenario(self):
        for name in ("quarry_full_line_128rpm", "other"):
            full = run_lines()
            full[full.index(scenario("forge_hand_stone_hammer_held"))] = scenario(name)
            with self.assertRaisesRegex(ValueError, "Repeated benchmark|Missing benchmark"):
                check(full)
