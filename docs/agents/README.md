# Agent guidance for Coppermine

Coppermine is maintained by several coding agents: Claude Code, Codex (Astra) and Antigravity. This folder explains where their shared, repository-level guidance lives and how each provider finds it.

See [work learning](work-learning.md) for per-repository lesson discovery, reconciliation and recovery.

## Layout

| Path | Scope | Read by |
| --- | --- | --- |
| `.agents/skills/<name>/SKILL.md` and its `references/` | **Shared, canonical.** Project procedures any agent can follow. | Codex and Antigravity discover these natively. Claude Code reaches them through its entry points. |
| `.agents/learning/` | **Shared lessons.** Dated, evidence-backed lessons in [its own format](../../.agents/learning/MEMORY.md), each with a condition that would make it stale. | Every agent, by searching the records |
| `.claude/skills/<name>/SKILL.md` | **Generated entry point for Claude Code.** It carries the same frontmatter and a link to the shared file. | Claude Code |
| [`CLAUDE.md`](../../CLAUDE.md) | **Claude Code entry point.** Orientation, the skill index and the shared instructions import. | Claude Code |
| `AGENTS.md` | [Shared policy](../../AGENTS.md) and [recovery procedure](continuity.md) | See the discovery audit below |
| [`docs/agents/identity.md`](identity.md) | The identity line that starts every GitHub post | Everyone |
| `docs/`, `scripts/`, `coppermine/` | Project knowledge. Skills link here and don't copy it. | Everyone |

A skill holds the procedure: what to run, in what order, what to check and what to avoid. The feature docs hold the facts. A skill links to a doc instead of restating it, so the two can't drift apart.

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
| Codex | `.agents/skills/*/SKILL.md` with `name` and `description` frontmatter; optional `agents/openai.yaml` | **Verified in a disposable Codex prompt fixture.** See [discovery evidence](continuity.md#discovery-audit).
| Antigravity | Workspace `.agents/skills/*/SKILL.md`, `.agents/rules/*.md`, and `AGENTS.md` or `GEMINI.md` | **Not run.** Antigravity is out of usage. The layout follows its installed built-in guide (`agy-customizations`, docs `skills.md` and `rules.md`). |

Recheck unverified provider behavior when available. Ask each to list its `copperline-*` skills from a checkout of `main`.

## Provenance

[skill-inventory.md](skill-inventory.md) records what was inspected, what was adapted or left out, and why.
