"""Offline tests for scripts/agent_skills.py."""

import json
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

import agent_skills
import canvas_assets

GOOD = """---
name: demo-skill
description: Does one thing. Use when testing the checker.
---

# Demo

See [the guide](../../../docs/guide.md) and `docs/guide.md`.

```bash
py -3 scripts/tool.py check
```
"""


LESSON = {
    "schema_version": 1,
    "id": "demo-lesson",
    "scope": "demo",
    "kind": "practice",
    "status": "accepted",
    "title": "Check the guide first",
    "trigger": "guide demo checker",
    "guidance": "Read the guide before running the tool.",
    "evidence": [{"kind": "source_review", "reference": "docs/guide.md"}],
    "recheck": "The guide changes.",
    "tags": ["guide"],
    "recorded_on": "2026-12-23",
}


class AgentSkillsTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.root)
        (self.root / "docs").mkdir()
        (self.root / "docs" / "guide.md").write_text("# Guide\n", encoding="utf-8")
        (self.root / "scripts").mkdir()
        (self.root / "scripts" / "tool.py").write_text("", encoding="utf-8")
        self.skill = self.root / ".agents" / "skills" / "demo-skill" / "SKILL.md"
        self.skill.parent.mkdir(parents=True)
        self.skill.write_text(GOOD, encoding="utf-8")

    def test_synced_skill_passes(self):
        self.assertEqual(agent_skills.check(self.root), [".claude/skills/demo-skill/SKILL.md missing; run sync"])
        agent_skills.sync(self.root)
        self.assertEqual(agent_skills.check(self.root), [])
        entry = (self.root / ".claude/skills/demo-skill/SKILL.md").read_text(encoding="utf-8")
        self.assertIn("../../../.agents/skills/demo-skill/SKILL.md", entry)
        fields, _ = agent_skills.frontmatter(entry)
        self.assertEqual(fields["description"], "Does one thing. Use when testing the checker.")

    def test_reports_broken_links_paths_and_names(self):
        text = GOOD.replace("name: demo-skill", "name: Demo_Skill").replace(
            "docs/guide.md)", "docs/gone.md)").replace("scripts/tool.py", "scripts/gone.py")
        self.skill.write_text(text, encoding="utf-8")
        problems = "\n".join(agent_skills.check(self.root))
        self.assertIn("differs from its folder", problems)
        self.assertIn("lowercase-hyphenated", problems)
        self.assertIn("broken link ../../../docs/gone.md", problems)
        self.assertIn("missing path scripts/gone.py", problems)

    def test_plain_description_with_colon_needs_quoting(self):
        self.skill.write_text(GOOD.replace("Does one thing.", "Does one thing: well."), encoding="utf-8")
        self.assertTrue(any("needs quoting" in p for p in agent_skills.check(self.root)))

    def test_folded_description_is_read_whole(self):
        self.skill.write_text(GOOD.replace("description: Does one thing. Use when testing the checker.",
                                           "description: >-\n  Does one thing.\n  Use when testing."),
                              encoding="utf-8")
        fields, _ = agent_skills.frontmatter(self.skill.read_text(encoding="utf-8"))
        self.assertEqual(fields["description"], "Does one thing. Use when testing.")
        self.assertNotIn("_errors", fields)

    def test_edits_make_entry_points_stale_and_sync_removes_orphans(self):
        agent_skills.sync(self.root)
        self.skill.write_text(GOOD.replace("Does one thing.", "Does two things."), encoding="utf-8")
        self.assertIn(".claude/skills/demo-skill/SKILL.md is stale; run sync", agent_skills.check(self.root))
        hand_written = self.root / ".claude/skills/claude-only/SKILL.md"
        hand_written.parent.mkdir(parents=True)
        hand_written.write_text("---\nname: claude-only\ndescription: Mine.\n---\n", encoding="utf-8")
        shutil.rmtree(self.skill.parent)
        self.assertTrue(any("has no canonical skill" in p for p in agent_skills.check(self.root)))
        agent_skills.sync(self.root)
        self.assertFalse((self.root / ".claude/skills/demo-skill").exists())
        self.assertTrue(hand_written.exists(), "sync must leave hand-written Claude skills alone")
        self.assertEqual(agent_skills.check(self.root), [])

    def lane(self, **changes):
        """Write a learning lane holding one lesson, with the given fields changed (None removes)."""
        base = self.root / ".agents" / "learning"
        (base / "records").mkdir(parents=True, exist_ok=True)
        (base / "scope.json").write_text('{"schema_version": 1, "scope": "demo"}', encoding="utf-8")
        lesson = {**LESSON, **changes}
        lesson = {k: v for k, v in lesson.items() if v is not None}
        path = base / "records" / "demo-lesson.json"
        path.write_text(json.dumps(lesson), encoding="utf-8")
        agent_skills.sync(self.root)
        return path

    def test_valid_lesson_passes(self):
        self.lane()
        self.assertEqual(agent_skills.check(self.root), [])
        self.assertEqual(len(agent_skills.lessons(self.root)), 1)

    def test_lesson_rules(self):
        cases = {
            "unknown fields extra": {"extra": 1},
            "missing fields recheck": {"recheck": None},
            "differs from the file name": {"id": "other-lesson"},
            "differs from scope.json": {"scope": "elsewhere"},
            "status must be one of": {"status": "done"},
            "keeps a lesson a candidate": {"evidence": [{"kind": "report", "reference": "PR 1"}]},
            "needs a user_instruction": {"kind": "preference"},
            "evidence path docs/gone.md is missing": {"evidence": [{"kind": "source_review", "reference": "docs/gone.md"}]},
            "supersedes unknown lesson": {"supersedes": ["old-lesson"]},
            "recorded_on must be": {"recorded_on": "December 23"},
            "local user path": {"guidance": "See C:\\Users\\someone\\notes.txt"},
        }
        for expected, changes in cases.items():
            with self.subTest(expected):
                self.lane(**changes)
                problems = "\n".join(agent_skills.check(self.root))
                self.assertIn(expected, problems)

    def test_candidate_may_rest_on_a_report(self):
        self.lane(status="candidate", evidence=[{"kind": "report", "reference": "PR 1"}])
        self.assertEqual(agent_skills.check(self.root), [])

    def test_repository_skills_are_consistent(self):
        self.assertEqual(agent_skills.check(), [])


class CanvasHandoffTest(unittest.TestCase):
    """Exercise the checkpoint guide against a tiny offline import. No uploader or packer."""

    def test_pending_checkpoint_outside_the_default_fetch(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            source, worker, art = root / "source", root / "worker", root / "art"

            def git(folder, *args):
                return subprocess.check_output(
                    ["git", "-C", str(folder), "-c", "user.name=Test", "-c", "user.email=test@example.invalid",
                     "-c", "commit.gpgsign=false", "-c", "core.autocrlf=false", *args], text=True).strip()

            base = "assets/copper-canvas"
            branch = base + "-import-0001"
            git(root, "init", "-q", "-b", base, str(source))
            for name in canvas_assets.ROOT_FILES:
                (source / name).write_bytes(b"")
            git(source, "add", ".")
            git(source, "commit", "-qm", "base")
            git(source, "switch", "-qc", branch)
            config = source / "states.json"
            config.write_bytes(b"{}")
            size, digest, _ = canvas_assets.hashes(config)
            rows = [{"path": config.name, "size": size, "sha256": digest}]
            manifest = source / "manifest/snapshot-0001.json"
            manifest.parent.mkdir()
            manifest.write_text(json.dumps({"snapshot": 1, "files": rows,
                                            "snapshot_id": canvas_assets.snapshot_id(rows),
                                            "pipeline_commit": "1" * 40}), encoding="utf-8")
            git(source, "add", ".")
            git(source, "commit", "-qm", "snapshot")
            pin = git(source, "rev-parse", "HEAD")

            git(root, "clone", "-q", "--single-branch", "--origin", "team", "--branch", base,
                str(source), str(worker))
            self.assertNotIn(branch, git(worker, "branch", "-a"))
            self.assertIn(pin + "\trefs/heads/" + branch,
                          git(worker, "ls-remote", "team", "refs/heads/assets/copper-canvas*").splitlines())
            git(root, "clone", "-q", "--single-branch", "--no-checkout", "--branch", branch,
                str(source), str(art))
            self.assertEqual(git(art, "rev-parse", "HEAD"), pin)
            self.assertEqual(git(art, "ls-tree", "-r", "--name-only", pin, "--", "manifest"),
                             "manifest/snapshot-0001.json")
            git(art, "checkout", "-q", "--detach", pin)
            self.assertEqual(git(art, "status", "--porcelain"), "")
            # Later work at the producer does not invalidate the verified checkpoint.
            (source / "later.json").write_bytes(b"{}")
            self.assertTrue(git(source, "status", "--porcelain"))
            self.assertFalse((art / "later.json").exists())
            self.assertEqual(canvas_assets.check_tree(art), [])
            self.assertEqual(git(art, "show", pin + ":states.json"), "{}")
            (art / "states.json").write_bytes(b"[]")
            self.assertIn("states.json: SHA-256 differs from the manifest", canvas_assets.check_tree(art))
            (art / "states.json").unlink()
            self.assertIn("states.json: listed but missing", canvas_assets.check_tree(art))
            self.assertTrue(git(art, "status", "--porcelain"))


if __name__ == "__main__":
    unittest.main()
