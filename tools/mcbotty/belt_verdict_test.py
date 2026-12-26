"""Exercise both belt runners in child processes with no client or bridge."""
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import Mock


def run_fixture(name, mode, folder):
    # Stub only the setup and gameplay. Let main save the rows, print and exit on its own.
    sys.argv = [name, "--game-dir", folder, "--evidence", folder]

    def first(session, rows):
        rows["first"] = {"pass": mode == "all"}

    def last(session, rows):
        rows["last"] = {"pass": True}

    if name == "belt_drag":
        from scenarios import belt_drag as runner
        sys.argv.append("cancel")
        runner.control, runner.cancel = first, last
    else:
        from scenarios import belt_jei as runner
        runner.transfer = Mock()
        runner.refusals, runner.engines = first, last
    runner.ui.Session = Mock()
    runner.station, runner.fit, runner.wear = Mock(), Mock(), Mock()
    runner.main()


class BeltVerdict(unittest.TestCase):
    def test_status_summary_and_saved_evidence_agree(self):
        for name, evidence in (("belt_drag", "drag-cancel.json"), ("belt_jei", "jei.json")):
            for mode, result, code in (("mixed", "FAIL 1/2", 1), ("all", "PASS 2/2", 0)):
                with self.subTest(runner=name, mode=mode), tempfile.TemporaryDirectory() as folder:
                    child = subprocess.run([sys.executable, "-B", __file__, "--fixture", name, mode, folder],
                                           capture_output=True, text=True, timeout=15)
                    self.assertEqual(child.stderr, "")
                    self.assertEqual(child.stdout.splitlines()[-1], "RESULT " + result)
                    rows = json.loads(Path(folder, evidence).read_text(encoding="utf-8"))
                    self.assertEqual(rows, {"first": {"pass": mode == "all"}, "last": {"pass": True}})
                    self.assertEqual(child.returncode, code, child.stdout)


if __name__ == "__main__":
    if sys.argv[1:2] == ["--fixture"]:
        run_fixture(*sys.argv[2:])
    else:
        unittest.main()
