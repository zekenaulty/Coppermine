# Copperline · Claude Code

@AGENTS.md

Create: Coppermine is a NeoForge 1.21.1 modpack built around Create 6.0.10, on Java 21. The mod's code is in `coppermine/src/main/java/dev/zythis/coppermine` and its GameTests are in `coppermine/src/testmod`. Feature docs are in `docs/`. For orientation, read [README.md](README.md), then [the engineering runbook](docs/handoff/engineering.md).

## Project skills

Shared skills live in `.agents/skills/`, where Codex discovers them. `.claude/skills/` holds generated entry points that send you back to the shared file. To change a skill, edit the shared file, then run `py -3 scripts/agent_skills.py sync`. Run `py -3 scripts/agent_skills.py check` to validate. [docs/agents/README.md](docs/agents/README.md) explains the layout and where each skill came from.

| Skill | Use it for |
| --- | --- |
| `copperline-issue-flow` | Assigning or claiming an issue, setting its scope, PR bodies, CI on the exact head, review threads, merging, evidence and closing |
| `copperline-work-learning` | Checking prior decisions, superseded limits and evidence at task start or resumption |
| `copperline-author` | Preparing, submitting and replaying structured content proposals |
| `copperline-verify` | CI GameTest runs and their logs, local compiles, Python and quest checks, test evidence |
| `copperline-quests` | Quest cards, the journal, rewards and the Supply Shelf |
| `copperline-playtest` | Client checks, McBotty runs, instances and saves, the Proving Ground, evidence and bug reports |
| `copperline-retexture` | Sprites, models, the painted collection and paid image requests |
| `copperline-villages` | Village buildings and pools, job houses, studio districts, WorldEdit templates, Proving Ground exports |
| `copperline-underworks` | Dungeon rooms and encounters, studio drafts, the room library, fight halls and survey vault ruins |

Lessons that would save the next agent time go in the shared [learning lane](.agents/learning/MEMORY.md), not only in your own memory. Codex cannot read your private memory.
