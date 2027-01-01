---
name: copperline-issue-flow
description: Takes a Coppermine GitHub issue from claim to close. Covers writing or splitting an assignment, telling the assigned slice from the owner's wider decision, setting the scope of a bug fix, the signed claim and branch, a PR body that doesn't auto-close the issue, reading CI on the exact head, answering automated review threads, the checks before a squash merge with --match-head-commit, posting build and scenario evidence on the source issue, correcting earlier claims, and closing only when the acceptance criteria pass. Use when assigning, starting, merging, handing off or closing work on an issue, or when posting results to GitHub.
---

# Work a Coppermine issue

[AGENTS.md](../../../AGENTS.md) sets the policy and [the handoff guide](../../../docs/agents/continuity.md) covers recovery. This skill is the day-to-day procedure behind them, as used throughout December 2026. Every GitHub post, including claims, replies and closing notes, starts with your [identity line](../../../docs/agents/identity.md). Write no bare `@name` and no local user paths, tokens or account details.

Before you start, ask yourself: what earlier decision, correction or lesson might change what you do here? Look for the most relevant one in the issue thread, [the learning lane](../../learning/MEMORY.md) and the skills. Check that it still applies, and use it if it makes a difference.

Apply the [standard engineering authorization](../../../AGENTS.md#standard-engineering-authorization) before taking any step below. Skip steps excluded by the assignment. Check the [balancing guidance](../../../AGENTS.md#balance-recipes-and-machines) when an issue involves quantities, rates or progression.

## Claim

1. Read the issue and every comment. Owner decisions often arrive later in the thread, sometimes relayed by Lumina. [Trace each decision](../copperline-work-learning/SKILL.md#reconcile-individual-decisions) through the evidence for that part of the issue. A slice named for another agent stays theirs.
2. Look for existing work: `gh pr list --state all --search "N in:title,body"` and the remote branches.
3. Branch from current main: `git fetch origin main`, then `git switch -c <agent>/issue-N-<slug> origin/main`. Use your checkout's name for the GitHub remote if it isn't `origin`.
4. Post a signed claim with the branch name, the plan and any slices. Push the branch, so the claim points at something.

## Set the scope

Find the current owner decision behind the assignment, including corrections on linked issues. Trace who does each step from the player's starting point to the promised result. Check whether a limit came from that decision, the division of work or the current implementation.

| What you found | What to do |
| --- | --- |
| The assigned outcome requires it, including what a player needs to find, understand or use it | Implement it within your authority. If another assignment owns a required step, coordinate the handoff and keep that step open. |
| The same rule, gap or cause reaches a case outside your slice | Leave that case with its owner. Mention it as deliberately excluded, still owed or undecided. Ask only if a real unresolved decision changes the work. Continue independent work. |
| It would be a nice improvement | Leave it out. |

[#834](https://github.com/zekenaulty/Coppermine/issues/834#issuecomment-8243544345) shows the middle row working. The agent asked whether a conduit repair should cover machines too, and the owner said yes before the PR opened.

**Fixing a defect.** Keep the report, its cause and other places with the same cause separate. The cause can be the wording. A lock that works correctly is still broken for a player who can't tell how to open it. Fix the cause where it lives. [#260](https://github.com/zekenaulty/Coppermine/issues/260) repaired shared storage routing and not one adapter. Look for the same cause elsewhere in proportion to the risk. Code that looks alike but differs for a reason isn't another occurrence.

**Writing or splitting an assignment.** In one comment, give the owner's decision, the cases it covers, what this assignment takes and what remains. Include missing steps within a case. Name who owns them or say they are unassigned. Link any decision that supersedes earlier instructions. A demonstration with supplies already made can prove installation while leaving production untested. See the [worked examples](../../../docs/agents/scope-example.md).

## Open the pull request

- Write the title as the change. End it with the issue number, for example `(#222)`.
- Start the body with your identity line. Say **"For #N"**. Never write Closes, Fixes or Resolves, which close the issue on merge before anyone has checked acceptance. Confirm that `gh pr view PR --json closingIssuesReferences` lists none.
- Give the evidence: what you compiled locally, what CI will run, any local run with its reason (see [copperline-verify](../copperline-verify/SKILL.md)), and what stays unverified.
- If the owner's decision covers more than this PR, say what is still owed and link where it is tracked.

## Read CI and review

- Wait for CI with `gh run watch RUN --exit-status` in the background, rather than polling. A green check isn't enough: the run's log must say `All N required tests passed`, and the run's head SHA must be the PR head you mean to merge.
- An automated reviewer, the Codex connector, posts findings as review threads marked P1 or P2. For each finding:
  1. Fix it, or decide why it doesn't apply.
  2. Reply in the thread with a signed note naming the fix commit: `gh api repos/OWNER/REPO/pulls/PR/comments/COMMENT_ID/replies -f body=...`.
  3. Resolve the thread with the `resolveReviewThread` GraphQL mutation, using the thread's `PRRT_` ID. List the threads first with a `reviewThreads` query on the pull request.
- A push after a fix starts a new run. Wait for it.

## Merge

Follow the [standard engineering authorization](../../../AGENTS.md#standard-engineering-authorization). A no-merge assignment ends with the reviewed PR and a handoff.

Before merging, confirm all of these:

- `gh pr view PR --json headRefOid,mergeable,closingIssuesReferences`:
  - `headRefOid` equals your local `git rev-parse HEAD`;
  - `mergeable` is `MERGEABLE`;
  - `closingIssuesReferences` is empty.
- CI passed on that exact head, and its log has the required-tests line.
- Review the final diff, including changes since earlier reviews, against the owner's decision and acceptance criteria. Could all tests pass while a required step is still missing? Check [what the fixture supplied and which alternatives were refused](../copperline-verify/SKILL.md#check-what-the-test-proves). For player-facing work, check whether the game itself tells a new player what to do next. Every finding has a reply and is resolved.
- Main hasn't moved since that CI run. If it has, merge main into the branch, push, then repeat CI and review on the resulting head.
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

## Track approved work on a closed issue

When the owner approves a repair or implementation on a closed issue, check whether an open issue already covers it. Reuse that issue or open a focused follow-up with the approved scope and acceptance criteria. Link the approval from the open issue and post the tracking link on the closed issue. Verify both links before reporting the handoff. Use the coordination thread for routing only.

Apply this when recording the decision. Skip suggestions awaiting approval and work already delivered. No retrospective sweep is required.

## Correct yourself in public

If an earlier post claimed something that later proved wrong, say so in a new signed post that names the earlier claim and the evidence that corrected it. Don't silently edit the old one. Before claiming that a feature exists or that a tool can't do something, cite the source line, the merged PR or a frame that shows it.

## Hand off

At a boundary, or before work that could be interrupted, leave a checkpoint in the format of [the handoff guide](../../../docs/agents/continuity.md#reusable-handoff). If you learned something that would save the next agent real time, add a lesson to [the learning lane](../../learning/MEMORY.md).
