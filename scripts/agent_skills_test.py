"""Offline tests for scripts/agent_skills.py."""

import shutil
import tempfile
import unittest
from pathlib import Path

import agent_skills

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

    def test_repository_skills_are_consistent(self):
        self.assertEqual(agent_skills.check(), [])


if __name__ == "__main__":
    unittest.main()
