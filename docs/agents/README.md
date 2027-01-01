# Agent guidance for Coppermine

Claude Code and Codex use the same repository guidance. See the [December 25 handoff audit](antigravity-retirement.md) for prior assignments and recovery notes.

Use the [standard engineering authorization](../../AGENTS.md#standard-engineering-authorization) for assigned work. Carry forward explicit limits that still apply to this assignment. Check later decisions before reusing an earlier restriction. A pilot or workaround alone sets no rule for the player. See [recipe and machine balancing](../../AGENTS.md#balance-recipes-and-machines) for tuning decisions.

See the [scope example](scope-example.md) for turning an owner decision into an assignment without losing the rest of it.

See [work learning](work-learning.md) for per-repository lesson discovery, reconciliation and recovery.

Use the [capability map](../capabilities/README.md) to find a generator, follow its outputs into gameplay, choose a test or rehearse an upgrade. Start with [village stairs](../capabilities/villages.md) for a worked example.

For structured content start with [copperline-author](../../.agents/skills/copperline-author/SKILL.md) and the [offline replay and authoring guide](../content-authoring.md). For QA, [find a McBotty scenario](../../tools/mcbotty/README.md#find-a-scenario) after clearing any blind-review restrictions.

## Layout

| Path | Scope | Read by |
| --- | --- | --- |
| `.agents/skills/<name>/SKILL.md` and its `references/` | **Shared, canonical.** Project procedures any agent can follow. | Codex discovers these natively. Claude Code reaches them through its entry points. |
| `.agents/learning/` | **Shared lessons.** Dated, evidence-backed lessons in [its own format](../../.agents/learning/MEMORY.md), each with a condition that would make it stale. | Every agent, by searching the records |
| `.claude/skills/<name>/SKILL.md` | **Generated entry point for Claude Code.** It carries the same frontmatter and a link to the shared file. | Claude Code |
| [`CLAUDE.md`](../../CLAUDE.md) | **Claude Code entry point.** Orientation, the skill index and the shared instructions import. | Claude Code |
| `AGENTS.md` | [Shared policy](../../AGENTS.md) and [recovery procedure](continuity.md) | See the discovery audit below |
| [`docs/agents/identity.md`](identity.md) | The identity line that starts every GitHub post | Everyone |
| `docs/`, `scripts/`, `coppermine/` | Project knowledge. Skills link here and don't copy it. | Everyone |

Skills describe procedures. Feature docs describe behavior at a particular revision. Check the current decision on the issue before treating that behavior as a requirement. Link to the relevant document from the skill to avoid maintaining two copies.

## Change a skill

1. Edit `.agents/skills/<name>/SKILL.md`, or one of its `references/`. Keep `SKILL.md` short. Put detail in `references/` and link it from the step where it's needed.
2. Run `py -3 scripts/agent_skills.py sync` to refresh the Claude entry points.
3. Run `py -3 scripts/agent_skills.py check`. It validates:
   - the frontmatter: `name` matches the folder, and `description` is valid YAML of at most 1,024 characters;
   - every relative link, and every repository path written in backticks or code blocks;
   - that every entry point is current;
   - every lesson in `.agents/learning/records/` against the record rules in [its README](../../.agents/learning/MEMORY.md).
4. Run `py -3 -m unittest discover -s scripts -p 'agent_skills_test.py'`, which also runs `check` on the real repository. The PR workflow runs the skill and learning tests. Use [copperline-verify](../../.agents/skills/copperline-verify/SKILL.md) for local exceptions.

A new skill needs:

- **A distinct trigger.** Its description says what it does and when to use it, in the third person.
- **At least one verified procedure.** Prefer commands you have run over ones you have only read about.

Provider-specific skills, such as a hand-written skill in `.claude/skills/` without the generated marker, are allowed. `sync` leaves them alone.

## Discovery, as verified

| Provider | Convention | Evidence |
| --- | --- | --- |
| Claude Code | Project skills in `.claude/skills/*/SKILL.md`; `CLAUDE.md` at the root | **Verified December 18, 2026** with Claude Code 2.1.351 in headless mode, from a worktree of this branch. It listed all four `copperline-*` skills with their descriptions. Asked to invoke `copperline-verify`, it followed the entry point to `.agents/skills/copperline-verify/SKILL.md` and quoted the focused-run property `-PgameTests=word,word`. After slice 2 it listed all six, and invoking `copperline-underworks` reached the canonical file and named the script that regenerates the fight halls. |
| Codex | `.agents/skills/*/SKILL.md` with `name` and `description` frontmatter; optional `agents/openai.yaml` | **Verified in a disposable Codex prompt fixture.** See [discovery evidence](continuity.md#discovery-audit). |

When discovery changes, verify the active clients against a clean checkout. [Codex discovery](work-learning.md) covered eight skills in #585.

## Provenance

[skill-inventory.md](skill-inventory.md) records what was inspected, what was adapted or left out, and why.
