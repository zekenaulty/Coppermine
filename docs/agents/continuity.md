# Recover a Coppermine workstream

Start with the [project rules](../../AGENTS.md). A new agent should be able to continue from a single issue number with no private chat history.

Use the [standard engineering authorization](../../AGENTS.md#standard-engineering-authorization) for assigned work. Carry forward explicit limits that still apply to this assignment. Check later decisions before reusing an earlier restriction. A pilot or workaround alone sets no rule for the player. See [recipe and machine balancing](../../AGENTS.md#balance-recipes-and-machines) for tuning decisions.

## Reusable handoff

1. Read the primary issue and comments. Identify the decision maker, permitted work, evidence needed for acceptance and neighboring work. Claim the work on the issue when authorized. Record changes to scope there. Start every post with your [identity line](identity.md).
2. Inspect status, worktrees, local and remote branches, open PRs and merged commits. Compare both commit history and changed content, since squash merges change commit IDs. Use an isolated worktree. Keep one reviewable PR per issue boundary.
3. At a useful milestone record a short checkpoint on the issue or linked PR. Put exact implementation in Git. Leave out secrets, personal data, chat dumps and speculation.
4. Before delivery ask what the change actually achieves, what could still fail, what remains untested and what a successor needs. Record review findings and evidence. Preserve outstanding obligations even after a partial merge.

Example checkpoint for an interrupted build:

> **Agent | Host: app, local or cloud | Harness: runtime | Model: provider model, effort** ([format](identity.md))
> #N · branch · full SHA · PR link
> Done and decided — scope, evidence and owner decisions
> Verified — command or CI link, revision, outcome and failures
> Remaining — missing acceptance checks and actual blockers
> Resume — next action, including any needed approval

### When the last checkpoint is missing

Read the issue first, then use these read-only inspections. Substitute the real issue, PR and head SHA. Fetch the current base and PR refs if needed.

```sh
git status --short --branch
git worktree list
gh issue view N --comments
gh pr list --state all --search "N in:title,body"
gh pr view PR --json baseRefName,headRefName,headRefOid,mergeable,state,closingIssuesReferences
git log --left-right --oneline origin/main...SHA
git diff --stat origin/main...SHA
gh run list --commit SHA
gh pr checks PR
```

Search related filenames and later merged PRs on main. A matching patch may already have shipped under another title. Compare acceptance item by item, preserve dirty work, and avoid replaying superseded commits. If a run tests a synthetic merge, retain its run link and PR head. Check again after every push. A failed base run needs separate diagnosis.

## Discovery audit

At [77588aa](https://github.com/zekenaulty/Coppermine/tree/77588aa) there was no tracked root or nested AGENTS.md. [Claude's instructions](https://github.com/zekenaulty/Coppermine/blob/77588aa/CLAUDE.md) already covered isolation, CI, spending, playtesting and acceptance. Those survive in the shared rules and linked skills. The [Antigravity handoff](../../ANTIGRAVITY-HANDOFF.md) and [support log](../handoff/support-log.md) are historical release context. Use current source and [the workflow](../../.github/workflows/copperline-gametest.yml) for build behavior. The [owner-reviewed proposal](https://docs.google.com/document/d/1ql81HuHmmTqZD1d-zn_zD6FoZrQqXYCtTZ-OBNDbdW8/edit) informed this policy. The owner’s #262 CI choice takes precedence over generic local test examples.

| Provider | Entry and precedence | Evidence and limits |
| --- | --- | --- |
| [Codex](https://developers.openai.com/codex/guides/agents-md/) | User scope, then repository root to working directory. A directory's AGENTS.override.md replaces its AGENTS.md. More specific guidance refines the parent. | In a disposable Git fixture, Codex CLI 0.172.0-alpha.2 debug prompt-input saw the root policy before the child override, omitted the alternate child AGENTS.md and listed six Copperline skills. No model request was needed. |
| [Claude Code](https://code.claude.com/docs/en/memory) | Root CLAUDE.md imports @AGENTS.md. Ancestor guidance loads at startup and nested guidance can load when files are read. Keep provider text complementary. | [Prior test](README.md#discovery-as-verified) verified skill entry points. No Claude binary here to test this import. Check loaded files with /memory and request a rule from each scope. |

The observed branches include Claude's issue branches and Lumina's numbered feature branches. Neither name proves ownership or readiness. [PR #25](https://github.com/zekenaulty/Coppermine/pull/25) predates the current workflow and illustrates why a stale branch needs reconciliation. Treat reservations as coordination, preserve owner decisions, and keep CI and play evidence separate.
