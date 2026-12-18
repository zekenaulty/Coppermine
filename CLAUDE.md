# Copperline · Claude Code

Copperline is a NeoForge 1.21.1 modpack built around Create 6.0.10, on Java 21. The mod's code is in `demo/src/main/java/dev/mycraft/copperline` and its GameTests are in `demo/src/testmod`. Feature docs are in `docs/`. For orientation, read [README.md](README.md), then [the engineering runbook](docs/handoff/engineering.md).

## Project skills

Shared skills live in `.agents/skills/`, where Codex and Antigravity read them. `.claude/skills/` holds generated entry points that send you back to the shared file. To change a skill, edit the shared file, then run `py -3 scripts/agent_skills.py sync`. Run `py -3 scripts/agent_skills.py check` to validate. [docs/agents/README.md](docs/agents/README.md) explains the layout and where each skill came from.

| Skill | Use it for |
| --- | --- |
| `copperline-verify` | CI GameTest runs and their logs, local compiles, Python and quest checks, test evidence |
| `copperline-quests` | Quest cards, the journal, rewards and the Supply Shelf |
| `copperline-playtest` | Client checks, instances and saves, the Proving Ground, evidence and bug reports |
| `copperline-retexture` | Sprites, models, the painted collection and paid image requests |
| `copperline-villages` | Village buildings and pools, job houses, studio districts, WorldEdit templates, Proving Ground exports |
| `copperline-underworks` | Dungeon rooms and encounters, studio drafts, the room library, fight halls and survey vault ruins |

## Working rules

Shared cross-agent policy belongs in `AGENTS.md`. Astra is drafting it in issue #238, and it takes precedence over this section once merged. Until then:

- **Work in isolation.** Use your own git worktree and branch, such as `claude/issue-N-slug`. Treat other agents' worktrees as read-only. Don't switch branches in, or clean, the owner's original checkout (the one holding `Play Copperline.cmd`) without asking.
- **Coordinate through GitHub issues.**
  - Claim an issue with a comment.
  - Keep one pull request per issue boundary.
  - Post test evidence on the PR.
  - Leave automated tests to CI. GitHub Actions runs the GameTests on every pull request. Per the owner's policy on #262, don't run test suites locally as a matter of routine; a local run needs a stated reason or owner approval. See `copperline-verify`.
  - Leave a hand-off comment on the issue that states what remains.
  - Respect owner reservations named on issues.
- **Work continuously.** The owner prefers one continuous session that works through several issues, with CI running while you work; see the queue in #261. No issue needs its own conversation.
- **Ask the owner first** before any of these:
  - a paid image or model request;
  - launching a Minecraft client on their desktop;
  - touching a played world or the shared `D:\Copperline` instance.
- **Close issues only on acceptance.** Close an issue when its acceptance is met. Leave it open for checks only the owner can make, and say which.
