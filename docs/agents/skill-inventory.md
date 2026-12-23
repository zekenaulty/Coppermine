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
| [copperline-verify](../../.agents/skills/copperline-verify/SKILL.md) | The owner's CI-first test policy (a comment on #262, December 18), `build.gradle` (`-PgameTests`), `GameTestServerMixin`, the CI workflow (#264), the [engineering runbook](../handoff/engineering.md), the focused-run filter (#220), and pinned-count failures fixed in #256 and #267 | Commands used throughout December. On December 18 the full local suite ran 1,193 tests with one pinned-count failure, which was fixed and then passed CI on PR #267. A filter word that matched no test names ran nothing, which is why the skill says to check the batch lines. |
| [copperline-quests](../../.agents/skills/copperline-quests/SKILL.md) | [Authoring guide](../authoring.md), `scripts/quests.py`, and the shotgun quest cards in #267 | On `main` at fd5ace9, `quests.py check` passed (14 chapters, 96 journal entries, 133 files). `build` then left 133 files flagged in `git status` while `git diff --stat` was empty. |
| [copperline-playtest](../../.agents/skills/copperline-playtest/SKILL.md) | [Engineering runbook](../handoff/engineering.md), [Proving Ground](../proving-ground.md), [survey sites](../exploration-sites.md), `scripts/play_client.py`, the shared instance README, and the owner-acceptance practice in #242 and #241 | No client was launched in the first slice. Since #447, agents script client checks with McBotty. The December 23 follow-up records Claude's standing launch authorization for McBotty's disposable folders and adds [references/mcbotty-pitfalls.md](../../.agents/skills/copperline-playtest/references/mcbotty-pitfalls.md). |
| [copperline-retexture](../../.agents/skills/copperline-retexture/SKILL.md) | [Texture library](../block-textures.md), [texture builds](../copperline-art.md), `scripts/art/`, `scripts/copperline_pack.py` | `copperline_pack.py --help` works under `python`, but `py -3` lacks Pillow. On `main`, `flintlock.py --check` lists painted textures as "outdated". No paid request was made. |
| [copperline-villages](../../.agents/skills/copperline-villages/SKILL.md) | [Village jobs](../village-jobs.md), [WorldEdit](../worldedit.md#building-for-villages), [Proving Ground](../proving-ground.md), [expedition settlements](../expedition-settlements.md), [village studio](../village-studio/README.md), [Astra editions](../village-studio/astra/README.md), and Claude's notes on the industrial-template constraint (#31, #66, #70) and Lootr loot (#61) | On `main` b4710b0, `expedition_templates.py` followed by `structure_loot.py` deleted 137 lines from the `homes` and `workshops` pools; the files were restored. `village_jobs.py --check` failed on a Windows checkout over CRLF alone; #271 fixes it. The village studio tests pass, 12/12. |
| [copperline-underworks](../../.agents/skills/copperline-underworks/SKILL.md) | [Underworks](../dungeon-world.md), [room studio](../dungeon-studio/README.md), [Proving Ground court review](../proving-ground.md#review-an-underworks-court), [expedition settlements](../expedition-settlements.md), [monster arena](../monster-arena.md), and the dungeon scripts | An offline build of the shipped Bellworks design reproduced digest `0c506725`. `dungeon_library.py check` verified 8 structures. `dungeon_studio_test` passed, 9/9. The studio tools need `jsonschema`, which `py -3` lacks. |

Claude Code discovered all six, and invoked `copperline-verify` and `copperline-underworks` end to end; see the [discovery table](README.md#discovery-as-verified).

## Follow-up: learning skills, December 23, 2026

At the owner's request, Claude Code compared these skills with the owner's beta learning skills, read-only:

- Codex's `work-learning` and `test-orchestration` skills in `~/.agents/skills`, and its shared lesson store in `~/.codex/work-learning`;
- the repository learning lanes in two of the owner's other projects, Agentica and Raistlin Bridge, each with a thin router skill;
- Lumina's continuous-learning skill, ledger and engineering projection in the owner's Google Drive.

What was found:

- **Lessons were split three ways.** Codex's store, Lumina's Drive and Claude's private memory each held useful lessons, and no other agent could read the others. Codex's store has no Coppermine scope, so a #337 texture lesson was filed under its global scope.
- **The tooling works; the benefit is unproven.** The Codex helper's own tests pass and its validator reads its records. Every source says the effect on agent behaviour is unproven. One small trial in Lumina's ledger found that a short "earlier decision" cue caught a scope limit a plain prompt missed.
- **The record format is worth reusing.** Each lesson has a trigger, guidance, dated evidence and a recheck condition.

What this follow-up added:

| Change | Source |
| --- | --- |
| [The learning lane](../../.agents/learning/MEMORY.md), with six lessons and validation in `scripts/agent_skills.py` | Codex's version 1 lesson record. The lane uses scope `coppermine`; Codex's helper must add that scope before it can read these records. |
| [copperline-issue-flow](../../.agents/skills/copperline-issue-flow/SKILL.md) | The claim, CI, review and merge procedure used throughout December, until now held only in Claude's private memory, and the owner's #414 acceptance rule |
| [McBotty pitfalls](../../.agents/skills/copperline-playtest/references/mcbotty-pitfalls.md) and Claude's McBotty launch authorization | Claude's notes from the #414 runs, and the owner's December 23 instruction ([recorded on #262](https://github.com/zekenaulty/Coppermine/issues/262#issuecomment-7992319820)) |
| The earlier-decision cue in [AGENTS.md](../../AGENTS.md) and [copperline-issue-flow](../../.agents/skills/copperline-issue-flow/SKILL.md) | Lumina's ledger trial; recorded as a candidate lesson |
| [Art review methods](../../.agents/skills/copperline-retexture/references/art-review.md), and the retexture steps moved to [references](../../.agents/skills/copperline-retexture/references/retexture-tasks.md) | Codex's Maze Tile Lab and Maze Battle lessons, adapted; the Coppermine texture lesson from #337 |

Not adopted: work capsules, the Google channel protocols and the ledger itself. Issues already hold Coppermine's objectives and decisions, and a lesson bank only helps while it stays small.

## Deferred or not adopted

- **Issue-centred orchestration skill.** Deferred to #238, Astra's reservation, to avoid two competing policies. `CLAUDE.md` holds interim rules only and yields to `AGENTS.md`.
- **Village and Underworks skills.** Added in slice 2. The terminology table in `copperline-underworks` follows the names the code and docs use.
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
