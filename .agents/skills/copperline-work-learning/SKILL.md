---
name: copperline-work-learning
description: Finds relevant Coppermine lessons at task start and after corrections. Use when choosing evidence, learning from a failure, reconciling earlier guidance, resuming work, or deciding whether a repeated check can be retired.
---

# Work learning

For a blind assignment, skip lesson contents, prior outcomes and implementation until the independent verdict is recorded. Use a fresh thread if exposed.

Start at the repository root. No model, network, service or global store is required. Use Python 3.11 or newer.

1. At a substantive start or finish run `python3 scripts/work_learning.py status`. When due, run `python3 scripts/work_learning.py reconcile`. Check the marker and file metadata between passes. No timers. Defaults are 24 hours after a changed pass and a weekly review reminder, configurable with positive `interval_hours` and `review_days` in [.agents/learning/scope.json](../../learning/scope.json).
2. Search for the decision in front of you, for example `python3 scripts/work_learning.py find mcbotty payment --limit 1`. Explicit lookup updates changed inputs even during cooldown. Follow the evidence and recheck condition before using the result. For blind work, skip implementation details and prior outcomes until the independent verdict is recorded. A pending result is a question. Never let it authorize an action.
3. Use [the v1 format](../../learning/MEMORY.md) to capture a worthwhile lesson. Review the file for privacy, then run `python3 scripts/work_learning.py capture FILE`. Commit the new record through normal review. A correction takes effect in your work immediately. Name prior IDs in `supersedes` and run `reconcile --force` after a correction. A candidate cannot retire accepted guidance.
4. Read `python3 scripts/work_learning.py summary` for the current index, gaps, conflicts, obligations and sizes. The helper merges exact matches and follows explicit supersessions. Resolve semantic overlaps against evidence. If two corrections compete, append a decision naming both. Recheck stale assumptions, including whether a tool has eliminated the original limitation. Retain useful exceptions. Keep unresolved issues on GitHub and add an evidence link if they change a lesson. Use `reconcile --reviewed CURSOR` with the exact summary cursor only after this review. A successful index refresh alone cannot verify a claim.
5. Record one decision that changed or a check you skipped and why. When evidence is surprising, consider who performed the action, how they got there, and which conditions matter. If a test seeds an option, it can establish downstream behavior. To claim a player can set it, use the actual controls. Skip that extra check when setup is outside acceptance. Stop when a new perspective would not change the outcome.

Use `python3 scripts/work_learning.py --repo PATH status` for another authorized v1 root. Keep each source's scope and ownership. Transfer a useful question by linking the original scope, ID and revision. Revisit the original for corrections. Never import a copy as independent evidence, combine private ledgers, or change another repository without authorization. See [storage and recovery](../../../docs/agents/work-learning.md).
