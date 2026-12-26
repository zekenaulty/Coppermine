# Repository work learning

For [#518](https://github.com/zekenaulty/Coppermine/issues/518) and the Codex follow-up on [#262](https://github.com/zekenaulty/Coppermine/issues/262). Shared requirements live in [Agentica #71](https://github.com/zekenaulty/Agentica/issues/71). Use the [skill](../../.agents/skills/copperline-work-learning/SKILL.md) for commands and the [lesson contract](../../.agents/learning/MEMORY.md) for capture.

## What a new session can see

In a fresh checkout, run the helper with Python 3.11+. No user installation is required. For another authorized checkout pass its path with `--repo` before the command. This uses its own scope marker even if it has no MEMORY.md. The working copy must contain a records directory. The helper reads no chat histories, provider output, other worktrees' records or private inboxes.

- **Repository**. Reviewed records and corrections travel through Git. Each agent sees the records at its checkout plus local edits. A pending claim, unpushed change or unmerged decision does not travel with a different clone.
- **Local**. One replaceable index under the Git common directory at `work-learning/<scope>/v1/current.json` lets worktrees share a writer lock. A non-Git fixture uses its local .local directory. On a different branch the metadata can change. Check status in the intended checkout and reconcile there before using its summary. A targeted lookup checks the selected records against their indexed revisions. Use the original record for evidence, dates, scope and exceptions. Keep private work stores separate.
- **Team service**. A central store could coordinate disconnected clones only when they reconnect. It would need access controls, conflict resolution, revocation and an offline cache. The local index and Git review already support this repository without another service.

The tool preserves the original record files. It stores titles, search triggers, tags, content revisions and resolution state in one compact index. It groups identical guidance with matching scope, kind, trigger, recheck, status and predecessor set. Additional IDs preserve provenance without extra votes. A retraction or accepted correction retires an identical alias too. Competing replacements of one record are withheld. Reviewers resolve meaning, verify applicability and write corrections. The tool cannot infer an unstated conflict. A review date describes a pass, not a verification date for every claim.

## Interrupted work and stale guidance

`status` reads the scope, index and file metadata. If unchanged, ordinary reconciliation never opens the lesson files. Changed files are validated and hashed. Writers serialize on an OS lock, released on process exit. The summary and cursor publish together by same-directory replacement. A failed read, cycle, detected change or publication failure leaves the previous success intact. Check status and retry after the source stabilizes. A change after the last metadata check appears on the next check. With all writers stopped, a damaged index can be moved aside and rebuilt. Its local review dates are lost. No service retries in the background.

Keep the published record when retirement is necessary. Append a correction referencing its ID. Never mark a weekly review complete solely because the metadata changed. Review open candidates and unresolved obligations on their original issues first. Keep progress on GitHub. Do not add a second history to the summary.

## Evidence on December 25, 2026

The cloud checkout had no user-level work-learning skill, global store or locator. The older workstation inventory on #262 describes a separate machine. The reported global supersession gap and scope correction there still require that installation. There was no change to that machine. The new helper is available to a Codex process in this checkout. To expose the same path elsewhere, run this copy of the helper with an explicit repository root, or review an installation in that repository. Keep that distinct from changing a previously installed helper.

`python3 scripts/codex_discovery.py` ran Codex CLI 0.172.0-alpha.2 with a clean temporary home and checked actual prompt assembly, seven skills on 035e63b and eight with the new skill. The child override displaced the child policy and followed the parent. No model request is needed for that probe. A separate fresh agent was asked for evidence for a configurable shortcut and a downstream-only regression. It independently used the accounting and key-binding records. It required a real Controls change and exact payment for the former and accepted seeded settings plus a real keypress for the latter. This was one planning trial. It does not establish broad effectiveness or Antigravity discovery.

We measured one initial pass over each pinned set of JSON records and its marker. Source and index are file bytes, excluding directory entries, Git history and the zero-byte lock. The full records remain available, so total storage increases. Subsequent passes replace the index. A single McBotty accounting lookup printed 738 bytes versus the full 1,359-byte source. Run `summary` for current sizes. Paths, filesystem metadata and future captures can change the totals.

| Source | Records | Source bytes | Index bytes | Total bytes | Unresolved |
| --- | ---: | ---: | ---: | ---: | --- |
| [Coppermine](https://github.com/zekenaulty/Coppermine/tree/035e63b/.agents/learning) | 11 | 16,269 | 7,276 | 23,545 | Four candidates |
| [Agentica](https://github.com/zekenaulty/Agentica/tree/a86a96d/.agents/learning) | 23 | 52,972 | 16,411 | 69,383 | One missing predecessor |
| [Raistlin Bridge](https://github.com/zekenaulty/Raistlin-Bridge/tree/e1a0b35/.agents/learning) | 11 | 24,778 | 8,490 | 33,268 | One missing date |

Only the scope and record files were staged for the two companion projects. Their legacy free-text evidence references require manual verification. The missing predecessor in Agentica and missing date in Bridge stayed pending. Capture remains strict. No companion records or raw inputs were added to this repo.

**A transfer check.** The [Bridge receipt compatibility lesson](https://github.com/zekenaulty/Raistlin-Bridge/blob/e1a0b35/.agents/learning/records/bridge-provider-stage-receipt-compatibility.json) came back first for `find provider receipt stages`. Apply the shortcut question to that migration. A fixture built from supported historical SQL can qualify an upgrade. To claim the installed app produces a new receipt, exercise the actual writer. The latter check is unnecessary for a schema-only claim. Keep Jade translation rules in Coppermine. Recheck the linked source ID before applying this distinction again. This transfers a review question without moving local configuration or installing anything in Bridge.
