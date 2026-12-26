import io
from contextlib import redirect_stderr, redirect_stdout
from pathlib import Path
import tempfile
import unittest

import scenario_index


class ScenarioIndexTest(unittest.TestCase):
    def test_readme_references_resolve(self):
        with redirect_stdout(io.StringIO()):
            self.assertEqual(scenario_index.main([]), 0)

    def test_new_files_are_listed_without_import_and_renames_leave_a_visible_gap(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            scripts = root / "scenarios"
            scripts.mkdir()
            (root / "README.md").write_text("Run `scenarios/pilot.py --flag`.", encoding="utf-8")
            original = scripts / "pilot.py"
            original.write_text('"""Pilot."""\nraise RuntimeError("must not import")\n', encoding="utf-8")
            extra = scripts / "new.py"
            extra.write_text('"""New scenario."""', encoding="utf-8")
            with redirect_stdout(io.StringIO()) as out, redirect_stderr(io.StringIO()) as err:
                self.assertEqual(scenario_index.main([], root), 0)
                self.assertIn("scenarios/new.py  New scenario.", out.getvalue())
                self.assertIn("Add README entries for: scenarios/new.py", err.getvalue())
                self.assertEqual(scenario_index.main(["--strict"], root), 1)
                original.rename(scripts / "renamed.py")
                self.assertEqual(scenario_index.main([], root), 1)
                self.assertIn("missing scenarios: scenarios/pilot.py", err.getvalue())
