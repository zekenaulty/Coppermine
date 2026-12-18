# Skill inventory and consolidation, December 2026

This is the report for #262. Claude Code inspected the guidance available on the owner's workstation on December 17–18, 2026, read-only. Machine-local paths are written relative to the user's home (`~`). Nothing in this repository copies credentials, transcripts or private memory text. Where a skill relies on a lesson from such a source, it restates the procedure and cites the public artifact (doc, script or PR) that backs it.

## What existed

| Source | Contents | Outcome |
| --- | --- | --- |
| **This repository before #262** | No `AGENTS.md`, `CLAUDE.md`, `.agents/` or `.claude/`. Guidance lived in [ANTIGRAVITY-HANDOFF.md](../../ANTIGRAVITY-HANDOFF.md), [docs/handoff/](../handoff/engineering.md) and the feature docs. | **Linked, not copied.** The skills route to these docs. |
| `~/.agents/skills/` (Codex and Antigravity user scope) | `work-learning`: a lesson store and work capsules, with helpers under `~/.codex/work-learning`. `test-orchestration`: evidence and qualification rules. `google-work-continuity`: a Google Drive sidecar channel. Also two contract-work skills for other projects, and Microsoft's `microsoft-foundry`. | **Methods adapted, nothing copied.** These distinctions appear in `copperline-verify` and `copperline-playtest`: zero tests run is not a pass; a flake and its rerun are reported separately; implemented, tested, merged and installed are separate states. The helpers and stores are Codex-specific and have no Copperline scope. |
| `~/.codex/skills/` | System skills (`skill-creator`, `imagegen`, `openai-docs`, `review-agent`, `skill-installer`, `create-statusline`) and one unrelated game skill. | **Format reference only.** `skill-creator` gave the frontmatter and progressive-disclosure conventions. |
| `~/.codex/AGENTS.md` | Personal routing to the two skills above. | **Not adopted.** Personal scope. |
| `~/.codex/work-learning/records` | Global and per-project lessons for Agentica, Raistlin, Maze Tile Lab and Maze Battle. No Copperline scope. | **Two global lessons adapted.** "A test's shape isn't a permanent invariant" became the pinned-count guidance. "Proportionate verification" became the smallest-check table. Adding a `copperline` scope to that store is Astra's decision. |
| `~/.codex/memories` | One Copperline task group: the PR #23 Wilds homesteads and companion recovery work. | **Confirmed, not copied.** It agrees with the quest commands and review loop already documented. Its refinery item-catch lesson is feature-specific and belongs with the code and tests, not in a skill. |
| `~/.codex/worktrees/copperline-*` (11 checkouts) | Each carries only `ANTIGRAVITY-HANDOFF.md`. | Nothing further. |
| `~/.gemini/antigravity/builtin/skills/agy-customizations` | Antigravity's own guide to skills, rules, plugins and hooks. | **Used for discovery conventions** (see [README](README.md#discovery-as-verified)). Antigravity's conversation, brain and knowledge stores were deliberately not opened. |
| `~/.claude/skills/synced` | Anthropic-provided general skills (documents, PDFs, `skill-creator` and others). | Nothing Copperline-specific. |
| Claude Code's project memory for this workspace | Notes from December 13–17 on GameTest runs, the Proving Ground hand-off and the issue queue. | **Main source for the GameTest pitfalls and instance facts.** Only procedures were carried over. |
| `D:\Copperline\README.txt` | The owner's shared test instance: a loopback server and client built from an independent clone, plus update and reset helpers. | **Adapted** into the instance table in `copperline-playtest`. |

## Where each skill comes from

| Skill | Sources | Walkthrough evidence |
| --- | --- | --- |
| [copperline-verify](../../.agents/skills/copperline-verify/SKILL.md) | `build.gradle` (`-PgameTests`), `GameTestServerMixin`, the CI workflow (#264), the [engineering runbook](../handoff/engineering.md), the focused-run filter (#220), and pinned-count failures fixed in #256 and #267 | Commands used throughout December. On December 18 the full local suite ran 1,193 tests with one pinned-count failure, which was fixed and then passed CI on PR #267. A filter word that matched no test names ran nothing, which is why the skill says to check the batch lines. |
| [copperline-quests](../../.agents/skills/copperline-quests/SKILL.md) | [Authoring guide](../authoring.md), `scripts/quests.py`, and the shotgun quest cards in #267 | On `main` at fd5ace9, `quests.py check` passed (14 chapters, 96 journal entries, 133 files). `build` then left 133 files flagged in `git status` while `git diff --stat` was empty. |
| [copperline-playtest](../../.agents/skills/copperline-playtest/SKILL.md) | [Engineering runbook](../handoff/engineering.md), [Proving Ground](../proving-ground.md), [survey sites](../exploration-sites.md), `scripts/play_client.py`, the shared instance README, and the owner-acceptance practice in #242 and #241 | No client was launched. The skill tells agents to ask before launching one. |
| [copperline-retexture](../../.agents/skills/copperline-retexture/SKILL.md) | [Texture library](../block-textures.md), [texture builds](../copperline-art.md), `scripts/art/`, `scripts/copperline_pack.py` | `copperline_pack.py --help` works under `python`, but `py -3` lacks Pillow. On `main`, `flintlock.py --check` lists painted textures as "outdated". No paid request was made. |

Claude Code discovered all four and invoked `copperline-verify` end to end; see the [discovery table](README.md#discovery-as-verified).

## Deferred or not adopted

- **Issue-centred orchestration skill.** Deferred to #238, Astra's reservation, to avoid two competing policies. `CLAUDE.md` holds interim rules only and yields to `AGENTS.md`.
- **Village authoring and Underworks skills.** Planned for the next slice. Terminology checked so far:
  - **The Underworks** is the dungeon dimension ([dungeon-world.md](../dungeon-world.md)), with Dungeon Holds and vault courts behind Survey Vault seals.
  - **The room studio** ([dungeon-studio](../dungeon-studio/README.md)) authors one room and its encounter.
  - **The Proving Ground** has a dungeon wing of six courts.
  - **Villages** use the [village studio](../village-studio/README.md), the Astra village scripts, the job houses and the Schematic Table export and inbox loop.
- **Claude's personal skill library.** Nothing installed. The general Codex methods overlap with Claude Code's built-in memory and task tools. Revisit only if a concrete gap appears.
- **`agents/openai.yaml` for Codex.** Optional UI metadata, not needed for discovery. Not added.

## Conflicts and stale guidance found

- **Git state.** `ANTIGRAVITY-HANDOFF.md` and [docs/handoff/engineering.md](../handoff/engineering.md) still say Git had no commits or remote. That was true at the December 7 hand-off. The project now lives on GitHub with PR CI. Their 0.25.0 figures, including a 182-test baseline, are historical; the suite now runs about 1,190 tests. Both files should be marked historical or reconciled, which fits #238.
- **The Python suite on Windows.** The runbook's `py -3 -m unittest ...` fails to import `nbtlib` here, because only `python` has the studio packages. Two `materials_shop_test` checks hash the working copy's bytes, so they fail on a CRLF checkout even though the committed LF files match. A separate follow-up PR fixes that.
- **Two Python interpreters.** `python` and `py -3` select different installs on this workstation, and only `python` has Pillow. The art skill says so. The quest tools need no packages, so `py -3` is fine there.

## Not accessible or deliberately excluded

No path was blocked. These were deliberately left unread:

- credential files, such as Codex `auth.json` and Claude `.credentials.json`;
- sandbox secrets;
- Codex session rollouts;
- Antigravity conversations.
