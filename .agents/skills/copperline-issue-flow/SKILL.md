---
name: copperline-issue-flow
description: Takes a Coppermine GitHub issue from claim to close. Covers the signed claim and branch, a PR body that doesn't auto-close the issue, reading CI on the exact head, answering automated review threads, the checks before a squash merge with --match-head-commit, posting build and scenario evidence on the source issue, correcting earlier claims, and closing only when the acceptance criteria pass. Use when starting, merging, handing off or closing work on an issue, or when posting results to GitHub.
---

# Work a Coppermine issue

[AGENTS.md](../../../AGENTS.md) sets the policy and [the handoff guide](../../../docs/agents/continuity.md) covers recovery. This skill is the day-to-day procedure behind them, as used throughout December 2026. Every GitHub post, including claims, replies and closing notes, starts with your [identity line](../../../docs/agents/identity.md). Write no bare `@name` and no local user paths, tokens or account details.

Before you start, ask yourself: what earlier decision, correction or lesson might change what you do here? Look for the most relevant one in the issue thread, [the learning lane](../../learning/MEMORY.md) and the skills. Check that it still applies, and use it if it makes a difference.

## Claim

1. Read the issue and every comment. Owner decisions often arrive later in the thread, sometimes relayed by Lumina. Look for reservations: a slice named for another agent stays theirs.
2. Look for existing work: `gh pr list --state all --search "N in:title,body"` and the remote branches.
3. Branch from current main: `git fetch origin main`, then `git switch -c <agent>/issue-N-<slug> origin/main`. Use your checkout's name for the GitHub remote if it isn't `origin`.
4. Post a signed claim with the branch name, the plan and any slices. Push the branch, so the claim points at something.

## Open the pull request

- Write the title as the change. End it with the issue number, for example `(#222)`.
- Start the body with your identity line. Say **"For #N"**. Never write Closes, Fixes or Resolves, which close the issue on merge before anyone has checked acceptance. Confirm that `gh pr view PR --json closingIssuesReferences` lists none.
- Give the evidence: what you compiled locally, what CI will run, any local run with its reason (see [copperline-verify](../copperline-verify/SKILL.md)), and what stays unverified.

## Read CI and review

- Wait for CI with `gh run watch RUN --exit-status` in the background, rather than polling. A green check isn't enough: the run's log must say `All N required tests passed`, and the run's head SHA must be the PR head you mean to merge.
- An automated reviewer, the Codex connector, posts findings as review threads marked P1 or P2. For each finding:
  1. Fix it, or decide why it doesn't apply.
  2. Reply in the thread with a signed note naming the fix commit: `gh api repos/OWNER/REPO/pulls/PR/comments/COMMENT_ID/replies -f body=...`.
  3. Resolve the thread with the `resolveReviewThread` GraphQL mutation, using the thread's `PRRT_` ID. List the threads first with a `reviewThreads` query on the pull request.
- A push after a fix starts a new run. Wait for it.

## Merge

Check the owner's explicit merge authorization in the current instructions or a recorded decision. Match the worker, assignment, PR ownership and merge method. A shared GitHub login, [permission to run QA](../copperline-playtest/SKILL.md#safety-first) or another worker’s grant confers no merge authority. Follow branch protections and issue-specific review gates. If authority is missing or unclear, leave the PR open for review and ask for the missing scope.

An authorization to squash-merge your own in-scope PRs applies only after all required checks and reviews pass. See the [original learning, QA and stabilization limits](https://github.com/zekenaulty/Coppermine/blob/45139df54785db2f253344c72a5ec3606079ba76/.agents/skills/copperline-issue-flow/SKILL.md#L36) and the [stabilization](https://github.com/zekenaulty/Coppermine/issues/262#issuecomment-8081723194), [feature](https://github.com/zekenaulty/Coppermine/issues/262#issuecomment-8082042906) and [infrastructure](https://github.com/zekenaulty/Coppermine/issues/262#issuecomment-8082045420) decisions. Future workers can use their own explicit authorization without changing this skill.

Before merging, confirm all of these:

- `gh pr view PR --json headRefOid,mergeable,closingIssuesReferences`:
  - `headRefOid` equals your local `git rev-parse HEAD`;
  - `mergeable` is `MERGEABLE`;
  - `closingIssuesReferences` is empty.
- CI passed on that exact head, and its log has the required-tests line.
- Every review finding has a reply and is resolved.
- Main hasn't moved since that CI run. If it has, merge main into the branch, push, and wait for the new run.
- No new owner comment on the issue changes the scope.

Then merge with the full 40-character head SHA. `--match-head-commit` makes GitHub refuse the merge if anyone pushed after your checks:

```bash
gh pr merge PR --squash --match-head-commit FULL_HEAD_SHA
```

## Post evidence on the source issue

Record results where the next agent will look: on the source issue, and on any tracking issue that asked for them (#414 is one). For each check, give:

- the build: commit SHA, or PR and digest for a client build;
- the scenario or test, and the world or profile it used;
- the result for each acceptance line, as passed, failed, blocked or awaiting judgment;
- the captures or log lines, by path in `docs/evidence/` or by CI run link.

Close an issue as soon as its **full** acceptance criteria pass. Otherwise leave it open and name the exact gap: a second player, an owner judgment, a failing line or scope left. For an owner judgment, prepare the evidence and ask one specific question. Leave the decision to the owner.

## Correct yourself in public

If an earlier post claimed something that later proved wrong, say so in a new signed post that names the earlier claim and the evidence that corrected it. Don't silently edit the old one. Before claiming that a feature exists or that a tool can't do something, cite the source line, the merged PR or a frame that shows it.

## Hand off

At a boundary, or before work that could be interrupted, leave a checkpoint in the format of [the handoff guide](../../../docs/agents/continuity.md#reusable-handoff). If you learned something that would save the next agent real time, add a lesson to [the learning lane](../../learning/MEMORY.md).
