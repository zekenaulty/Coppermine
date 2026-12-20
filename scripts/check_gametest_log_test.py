import unittest

from check_gametest_log import MIN_REQUIRED, check


def run_lines(n):
    prefix = "[01:24:01] [Server thread/INFO] [minecraft/GameTestServer]: "
    return [prefix + message for message in (
        f"{n} tests are now running at position 1, -59, 2!",
        f"========= {n} GAME TESTS COMPLETE IN 4.252 min ======================",
        f"All {n} required tests passed :)",
    )]


class GameTestEvidence(unittest.TestCase):
    def test_complete_run(self):
        for n in (MIN_REQUIRED, MIN_REQUIRED + 1):
            self.assertEqual(check(run_lines(n)), n)

    def test_bad_runs_are_rejected(self):
        full = run_lines(MIN_REQUIRED)
        other = run_lines(MIN_REQUIRED + 1)
        for lines in ([], run_lines(0), run_lines(MIN_REQUIRED - 1), full[:-1], full[1:],
                      full[::-1], full + full, full[:2] + other[2:], other[:1] + full[1:],
                      full + ["[minecraft/GameTestServer]: 1 required tests failed :("],
                      full + ["[minecraft/GameTestServer]: Game test server crashed"],
                      full[:2] + ["[another/logger]: All 1254 required tests passed :)"]):
            with self.subTest(lines=lines), self.assertRaises(ValueError):
                check(lines)
