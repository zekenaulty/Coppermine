# Repository work learning

For [#518](https://github.com/zekenaulty/Coppermine/issues/518) and the Codex follow-up on [#262](https://github.com/zekenaulty/Coppermine/issues/262). Shared requirements live in [Agentica #71](https://github.com/zekenaulty/Agentica/issues/71). Use the [skill](../../.agents/skills/copperline-work-learning/SKILL.md) for commands and the [lesson contract](../../.agents/learning/MEMORY.md) for capture.

## What a new session can see

In a fresh checkout, run the helper with Python 3.11+. No user installation is required. For another authorized checkout pass its path with `--repo` before the command. This uses its own scope marker even if it has no MEMORY.md. The working copy must contain a records directory. The helper reads no chat histories, provider output, other worktrees' records or private inboxes.

- **Repository**. Reviewed records and corrections travel through Git. Each agent sees the records at its checkout plus local edits. A pending claim, unpushed change or unmerged decision does not travel with a different clone.
- **Local**. One replaceable index under the Git common directory at `work-learning/<scope>/v1/current.json` lets worktrees share a writer lock. A non-Git fixture uses its local .local directory. On a different branch the metadata can change. Check status in the intended checkout and reconcile there before using its summary. A targeted lookup checks the selected records against their indexed revisions. Use the original record for evidence, dates, scope and exceptions. Keep private work stores separate.
- **Team service**. A central store could coordinate disconnected clones only when they reconnect. It would need access controls, conflict resolution, revocation and an offline cache. The local index and Git review already support this repository without another service.

The tool preserves the original record files. It stores titles, search triggers, tags, content revisions and resolution state in one compact index. It groups identical guidance with matching scope, kind, trigger, recheck, status and predecessor set. Additional IDs preserve provenance without extra votes. A retraction or accepted correction retires an identical alias too. Competing replacements of one record are withheld. Reviewers resolve meaning, verify applicability and write corrections. The tool cannot infer an unstated conflict. A review date describes a pass, not a verification date for every claim.

## Task start

For non-blind work, run `python3 scripts/work_learning.py status`, then `python3 scripts/work_learning.py start mcbotty payment --limit 1` with public words for the decision. The first command reads metadata only. The second checks changed records and ranks accepted local lessons before applying the limit. Read their evidence and recheck conditions. Use `find` when reviewing pending questions. Its existing list format is unchanged. For blind assignments, withhold all lookups until the independent verdict is sealed.

The `optional` field is separate from repository freshness. An ordinary checkout has no grant. Both commands work without an installation or network. No project file, environment variable or CLI flag can grant access. No private guidance goes into the local index, record files or CLI output.

| Optional status | What to do |
| --- | --- |
| `no-grant` or `wrong-scope` | Use local lessons. Check the approved host and intended checkout before trying again. |
| `unavailable`, `rollback` or `stale` | Continue locally. Do not reuse earlier matches. Report the missing check without private details. |
| `current` | Check the effective scope, version and UTC validity interval. A lookup reports how many approved matches reached the private host context. Only a successful lookup with zero matches establishes an empty result. |

### Host boundary for #660

The public Python entry point `work_learning.main(host=...)` lets an approved caller run the same CLI in a dedicated process. The standalone command has no binding to a private consumer. This interface has synthetic controls. Compatibility with the actual approved consumer and receipt of guidance on either host require separate evidence.

- The caller supplies a [host](../../scripts/scoped_guidance.py) bound to a resolved checkout and an explicit Coppermine grant. It owns verification, the persistent minimum version, withdrawal checks and bounded offline access. A scope marker alone conveys no permission. Never supply access details in the project or command line.
- The host receives an empty tuple for metadata and public search terms for a lookup. Return the effective granted scope, a positive monotonic version, timezone-aware publication and expiry, and ordered eligibility decisions. Keep original lineage, owner approval, contributor attribution and evidence distinct in the private host. A contributor or evidence link cannot confer approval.
- The grant and snapshot audience must both be `coppermine`. Each match keeps its source scope. The host may set `allow_global=True` only with a separate explicit entitlement to applicable `global` guidance. It defaults to false and never admits another project. The receipt counts delivered global matches within the total. No match is relabeled.
- Only accepted, owner-approved matches for this audience may pass. The host must revalidate grant, version and withdrawals when delivering the selected positions from that exact lookup to private context. Return true only on success. Keep private data and diagnostics out of logs. No snapshot or previous answer is cached by the repository helper.

For acceptance, start a fresh task on each authorized host with an ordinary engineering decision and no lookup hint. Record whether the agent independently discovered the path, the sanitized receipt and which decision changed. Separately test a directed topic query, absent grant, other scope, withdrawal, older version and offline failure. Keep fixture results, prompt assembly, directed retrieval and spontaneous use distinct. Never publish private terms, records, locations or source details.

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
