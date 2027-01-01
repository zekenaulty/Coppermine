# One gifted Mill Gear Stage on one ordinary item arm

[Deep’s #638 assignment](https://github.com/zekenaulty/Coppermine/issues/638#issuecomment-8286113866) · [#641](https://github.com/zekenaulty/Coppermine/issues/641) · [why counts can agree for a wrong recipient](../conduit-return-638/README.md)

**Status at handoff — source inspection only.** The cloud shell was unavailable. The overlay has not been compiled or run. The table below lists checks to perform. No live recipient, saved count, screen, speed or crash-safety result is claimed. Keep purchases and activation off.

## Reproduce privately

Use this evidence branch with the pinned main commit `60ed23fbe1c68c3d033170e9acf91a3843db18a1` available in Git, Java 21, Python 3.10+, Bash, tar and the populated offline Coppermine Gradle cache. Use an already accepted disposable QA EULA and a new sibling directory with space for a source archive, a build and four small worlds. From the branch root run

```sh
python3 -I -B docs/evidence/conduit-witness-638/replay.py \
  --eula-file "$QA_EULA" --output ../private-gift638
```

The runner exports the exact game revision, copies the subscriber into that archive’s test source set and instruments one pair of writes there. It uses McBotty’s disposable preparation, a loopback flat server, RCON off, a fresh seed-controlled map and the naturally loaded spawn chunk. No client installation, played save, custom chunk ticket, public order packet or rate override. The four runs use the dedicated `-Pcoppermine -PcopperTests runServer` profile. The server stops after each observation. It must fail closed on a missing writer, unloaded site, unexpected roster, changed source or incomplete trace. Treat any failed run as unresolved. Preserve it privately and use a new output directory for a new trial.

### Expected checks, pending execution

Two embedded Survival server actors have distinct personal teams. They use [the gift test’s recipe and pickup path](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConduitGiftGameTests.java) with supplied ingredients. The trial stages a Project Table west of a conduit and an empty barrel to its north. The only selected key is north × item × color index 3 in the Overworld. The arm requires no external power. The fixture tests hardware custody, not delivered throughput. Loaded positions stand in for client tracking.

| Boot | Directed server actions and required decisions | Maker / recipient / fitted at stop |
| --- | --- | --- |
| Install | Craft four in one stack, drop two, collect both. Apply direct power after the local install preview. Require UNAVAILABLE then STALE. Remove power and deliberately install one from the recipient’s placed station. | 2 / 1 / 1 |
| Return | Reopen a copy of the stopped world. Stage the spare in the offhand and fill every main slot after the preview. Require NO_SPACE with the fitted unit intact. Make room and require STALE. Start a maker station order and give the recipient’s fresh local confirmation the first write. Require one CHANGED, a STALE duplicate and a STALE station step with zero completed. | 2 / 2 / 0 |
| Clean | Reopen the return snapshot independently and inspect. No exchange. | 2 / 2 / 0 |
| Rollback | On another return copy only, replace the recipient’s file with the install snapshot. Require that only that file generation changed before startup. Inspect without acting. **HOLD** the discrepancy. | 2 / 1 / 0 |

A signal refusal calls for checking power and asking again. A space refusal calls for room in the hotbar or main inventory and a fresh preview. A stale station request requires a fresh survey. After a disputed restart, stop and retain both sides. No inference of entitlement, repair, replay or refund follows from the totals. These are server decisions and proposed advice. The [station gate](../../../coppermine/src/main/java/dev/zythis/coppermine/StationUpgradeOrder.java) is false and [local setup](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitStageSession.java) is invoked in process. No public upgrade screen or player-visible refusal text is proved.

## What to check in the private output

1. Inspect `compile.log`, each boot log and the four JSON receipts. A complete run also emits `witness.json`. Keep the worlds, logs, EULA and actor records private. Publish only reviewed, sanitized findings.
2. The [common exchange](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitHardwareEdit.java#L314-L323) first replaces the actual inventory entry, then changes the host. The archive observer samples before, immediately after the list write and immediately after the host write. Each row contains phase edge, action, actual inventory owner UUID, slot, stack count, displaced count if present, dimension, position, arm, domain, color, fitted count, live revision and stage type checks. The reader requires the same recipient and slot at all three points. It rejects an in-memory copy of the observed return attributed to the maker while leaving the saved totals intact. That is a reader control only.
3. The test drives Minecraft’s player storage writer for the level actors and lets normal server shutdown save the chunk. Cold actors load only the inventory from the matching native file. There is no socket login. The stopped reader checks both player UUIDs, all inventory entries including 11 iron and 17 gold nuggets in distinct guard slots, the host identity and the entire extraction ledger. Live assertions check both cursors and nearby loose items. Each checkpoint includes SHA-256 of each player file and the addressed chunk record. The return links its opening and closing checkpoints and the one staged installation.
4. Run IDs, operation and installation labels, boot IDs and file fingerprints are **test-only**. This assumes one controlled writer, retained external traces, no unobserved replacements and intact closed snapshots. A live port revision and chunk LastUpdate do not identify durable generations. The trace buffers observations in memory until the end of the trial. It cannot survive arbitrary interruption. The rollback is deliberate and the hold is the reader’s finding, with no in-game freeze.

**Missing production fact.** The [saved ledger](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitHardware.java) stores counts per key. Neither a used preview nor a saved stack identifies the operation that returned a unit. The smallest next investigation is a server-side receipt binding the physical installation and operation to the observed destination delta and host transition, closed against both committed save generations with independent retention. Keep ambiguous operations on hold. Do not bind ordinary gifts to the maker. Production custody, concurrent and bulk cases, independent rollback resistance, operator recovery, public UI, fluid and uncolored FE remain open.
