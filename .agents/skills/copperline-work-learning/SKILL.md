---
name: copperline-work-learning
description: Finds relevant Coppermine lessons at task start and after corrections. Use when choosing evidence, learning from a failure, reconciling earlier guidance, resuming work, or deciding whether a repeated check can be retired.
---

# Work learning

For a blind assignment, skip lesson contents, prior outcomes and implementation until the independent verdict is recorded. Use a fresh thread if exposed.

Start at the repository root. No model, network, service or global store is required. Use Python 3.11 or newer.

1. At a substantive start or finish run `python3 scripts/work_learning.py status`. When due, run `python3 scripts/work_learning.py reconcile`. Check the marker and file metadata between passes. No timers. Defaults are 24 hours after a changed pass and a weekly review reminder, configurable with positive `interval_hours` and `review_days` in [.agents/learning/scope.json](../../learning/scope.json).
2. For a non-blind task, search by the decision in front of you, for example `python3 scripts/work_learning.py start mcbotty payment --limit 1`. Use public topic words, never a transcript or secret. This looks up accepted repository guidance even during cooldown. Check the separate [optional receipt](../../../docs/agents/work-learning.md#task-start) and continue locally if unavailable. Follow the evidence and recheck condition before using a result. Use `find` for a local search that also includes pending questions. A pending result cannot authorize an action.
3. Use [the v1 format](../../learning/MEMORY.md) to capture a worthwhile lesson. Review the file for privacy, then run `python3 scripts/work_learning.py capture FILE`. Commit the new record through normal review. A correction takes effect in your work immediately. Name prior IDs in `supersedes` and run `reconcile --force` after a correction. A candidate cannot retire accepted guidance.
4. Read `python3 scripts/work_learning.py summary` for the current index, gaps, conflicts, obligations and sizes. The helper merges exact matches and follows explicit supersessions. Resolve semantic overlaps against evidence. If two corrections compete, append a decision naming both. Recheck stale assumptions, including whether a tool has eliminated the original limitation. Retain useful exceptions. Keep unresolved issues on GitHub and add an evidence link if they change a lesson. Use `reconcile --reviewed CURSOR` with the exact summary cursor only after this review. A successful index refresh alone cannot verify a claim.
5. Record one decision that changed or a check you skipped and why. When evidence is surprising, consider who performed the action, how they got there, and which conditions matter. If a test seeds an option, it can establish downstream behavior. To claim a player can set it, use the actual controls. Skip that extra check when setup is outside acceptance. Stop when a new perspective would not change the outcome.

## Reconcile individual decisions

For each part of an issue, follow the proposal, owner decision, implementation and verification separately. Link a source for each supported step in the existing issue, audit or record. Name the build and cases a test covered. Leave unknowns explicit, keep deferrals in scope and link any decision that supersedes an earlier one. An approved direction may still leave individual defaults undecided.

Name what remains for each part. Distinguish an open design choice, engineering work, a missing test and a player's judgment. Ask again about a settled choice only if something material changes.

For example, [#239](https://github.com/zekenaulty/Coppermine/issues/239) proposed world transfer. The [owner approved opt-in fittings with safeguards](https://github.com/zekenaulty/Coppermine/issues/239#issuecomment-7974585558). The [native port checks](https://github.com/zekenaulty/Coppermine/issues/239#issuecomment-8081455722) covered only the existing endpoints. At the [#591 reconciliation](https://github.com/zekenaulty/Coppermine/issues/239#issuecomment-8082408739), the fittings still needed implementation and their own tests. The [engineering claim](https://github.com/zekenaulty/Coppermine/issues/239#issuecomment-8082634954) identified the next handoff. Recheck the thread for later evidence.

## Other repositories

Use `python3 scripts/work_learning.py --repo PATH status` for another authorized v1 root. Keep each source's scope and ownership. Transfer a useful question by linking the original scope, ID and revision. Revisit the original for corrections. Never import a copy as independent evidence, combine private ledgers, or change another repository without authorization. See [storage and recovery](../../../docs/agents/work-learning.md).
