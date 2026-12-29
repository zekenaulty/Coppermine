# One interrupted Mill Gear Stage return

For [#638](https://github.com/zekenaulty/Coppermine/issues/638), with [#641](https://github.com/zekenaulty/Coppermine/issues/641) as context. **Only confirm a historical return when both saves and the independent observations agree.** A hold freezes the finding for investigation. Neither verdict authorizes a grant, deduction, retry or refund.

## What can be observed today

Checked at [925ce05f08](https://github.com/zekenaulty/Coppermine/commit/925ce05f08179ceca9c523019a44812f87b9643d) against the [last comparison](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8143753858).

* The [menu token](https://github.com/zekenaulty/Coppermine/blob/925ce05f08179ceca9c523019a44812f87b9643d/coppermine/src/main/java/dev/zythis/coppermine/ConduitStageSession.java#L9-L27) and [used preview](https://github.com/zekenaulty/Coppermine/blob/925ce05f08179ceca9c523019a44812f87b9643d/coppermine/src/main/java/dev/zythis/coppermine/ConduitHardwareEdit.java#L240-L257) guard one live exchange. A quote, rejection or permission check cannot witness a saved return.
* The [local exchange](https://github.com/zekenaulty/Coppermine/blob/925ce05f08179ceca9c523019a44812f87b9643d/coppermine/src/main/java/dev/zythis/coppermine/ConduitHardwareEdit.java#L301-L323) picks a slot and writes the player's inventory before [changing the host](https://github.com/zekenaulty/Coppermine/blob/925ce05f08179ceca9c523019a44812f87b9643d/coppermine/src/main/java/dev/zythis/coppermine/CopperlineConduitEntity.java#L412-L420). The server can inspect the actual slot delta and fitted count in this call. It returns a verdict without independently persisting either delta or an acknowledgment.
* [Saved hardware](https://github.com/zekenaulty/Coppermine/blob/925ce05f08179ceca9c523019a44812f87b9643d/coppermine/src/main/java/dev/zythis/coppermine/ConduitHardware.java#L95-L122) records counts by arm and channel, without a distinct installation or recipient. The [injected player save](../conduit-player-save-638/) showed two in the player file and one still fitted in the chunk worker's view. Clean stops showed one plus one, then two plus zero. The worker can include pending writes. This establishes neither disk order nor playable duplication.
* [Break and pickup](../conduit-pickup-638/) are separate paths. Cancellation can accompany redirection and a partial pickup can lack a Post event. Neither identifies custody. The direct return exercised here has no loose item leg.

## Repeat the pilot

From this directory, use Python 3.10+ with the standard library. No server, profile or save path. The sibling verifier reads the earlier evidence only.

```sh
python3 -B ../conduit-player-save-638/verify.py
python3 -I -B pilot.py
python3 -B test_pilot.py -v
```

The [gift decision](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8136857848) permits use by the recipient. Inject four plain stages split equally between two actors. Buddy has installed one on the [same physical key](../conduit-recovery-638/GearTrial.java#L25-L26) and holds one. The maker keeps two. Debit means removing that one fitted stage. No price, purchase, crafting progression or binding is modeled.

Each cut starts a new process with its own temporary directory and unique world/operation ID. A single writer saves host and bag checkpoints separately. Outside the simulated world rollback set it records intent, the observed host transition, the receiving bag delta **before mixing**, and finally acknowledgment with both closing generations and zero outstanding. The first two effects can be observed in either order. The operation ID, installation A, generations, observer and acknowledgment are injected. The game provides no such independent journal.

The writer flushes each file and exits abruptly at the chosen boundary. The reader compares exact bytes against this one allowed history. It can append a hold outside the world and cannot update either stock file. A new interpreter reopens the files. Recovery accepts identical receipts as duplicates and never fills gaps from late messages. A contradictory receipt, missing observation, unavailable host or mixed restore persists a hold even if the matching files later reappear.

| Interruption | Fitted | Maker | Buddy | Debit | Returned | Unmatched | Ack | Result |
|---|---:|---:|---:|---:|---:|---:|---:|---|
| Before debit or credit | 1 | 2 | 1 | 0 | 0 | 0 | 0 | HOLD |
| After debit, source first | 0 | 2 | 1 | 1 | 0 | 1 | 0 | HOLD |
| Player saved before observer | 1 | 2 | 2 | 0 | 0 | 0 | 0 | HOLD |
| Player credit witnessed before host | 1 | 2 | 2 | 0 | 1 | 0 | 0 | HOLD |
| Both witnessed before acknowledgment | 0 | 2 | 2 | 1 | 1 | 0 | 0 | HOLD |
| Redirect to maker, then ordinary gift | 0 | 2 | 2 | 1 | 0 | 1 | 0 | HOLD |
| Complete | 0 | 2 | 2 | 1 | 1 | 0 | 1 | CONFIRMED |

Only the first three numeric columns are stock. Returned counts a witnessed credit to Buddy. Unmatched counts a witnessed debit still lacking that credit. These columns describe evidence, never extra inventory or an entitlement. The synthetic source-first cuts explore the opposite persistence order. In the redirect case the maker briefly held three. The last three rows have identical final counts. Only the last has a witnessed return to Buddy and closure. Its four stages include exactly one return.

[Tests](test_pilot.py) also detach and reattach the source file to model unload, restore one side under an old acknowledgment, change the arm, generation, count type or recipient, mix epochs and remove or truncate each record. They compare checkpoint bytes around recovery and reopen the hold in a second reader. Each run discards only its private fixture.

## Still required before production

1. Demonstrate a trusted observation at the real server mutation before commingling, tied to installation, operation, actual recipient and both save generations. Prove exclusivity across concurrent edits, removal, redirects, unload and remote access without changing gifts, permissions, signals or rates.
2. Establish independent retention across world, player and journal rollback. Test real process and storage failures, partial writes, power loss and stale generations against actual save writers. This trial assumes a trusted single writer and surviving witness directory. It exercises process exit on one filesystem, without a power-loss guarantee or authentication.
3. Prove quiescent reconciliation and operator recovery with backups, repeat interruptions and checks for unrelated players and stock. Until then keep disputed effects held and purchases disabled. This pilot has no game integration, migration, settlement or repair path.
