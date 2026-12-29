# K3 · Did the paid four arrive?

[Assignment and lead setup](https://github.com/zekenaulty/Coppermine/issues/825#issuecomment-8199982345) · [Prediction](https://github.com/zekenaulty/Coppermine/issues/825#issuecomment-8200101243) · [Replay](method.md) · [Tick trace and Trip snapshots](observed.txt)

**The paid order and the courier each held a different four.** The one-time choice gave the courier one pickup. At shutdown the courier owned four bricks and the producer had already spent the other four stone. Neither destination had received a brick. Rejoining before the first resumed world tick let both jobs finish. Leaving the workshop ticking without the owner let the refill finish and the cargo come home. All four pavers were still missing when the owner returned.

I expected a paid load to arrive and the next four to pave. The immediate rejoin met that prediction only **after** return. Looking only at the finished path would have missed the entire interruption.

## What moved

[Candidate 5cbced9c](https://github.com/zekenaulty/Coppermine/commit/5cbced9c33c7b1edd8f4f269467157dc17c08fb7) and [#823 landing d9e0bda7](https://github.com/zekenaulty/Coppermine/commit/d9e0bda71b25a916a5c83fd0f9c074e1d0e7adab) share tree `232cbec38a055e0ccfefeb81c943bb68f12cc880`. The dedicated QA export used the candidate, MC 1.21.1, NeoForge 21.1.268 and Create 6.0.10. Only the disposable build includes the driver.

In the [seed and immediate replay](observed.txt#L1-L40), at world tick 40 I chose **Send 4 once** at 64 protected and supplied eight stone together. The producer paid four at 41 and deposited four at 49. The first outbound observation at 50 coincided with the second craft debit. The owner left two blocks from home. The stopped save was identical for every restart. No owner or second observer was in the level during the away interval.

| Observation | Game tick | Stone | Home / free | Paid craft | Cargo | At port | Returned so far | Pavers |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| Supply | 40 | 8 | 64 / 0 | 0 | 0 | 0 | 0 | 0000 |
| Departure and first cold read | 50 | 0 | 64 / 0 | 4 | 4 | 0 | 0 | 0000 |
| Immediate rejoin, before level tick | 50 | 0 | 64 / 0 | 4 | 4 | 0 | 0 | 0000 |
| Refill deposited, owner back | 59 | 0 | 68 / 4 | 0 | 4 | 0 | 0 | 0000 |
| Paved, still outbound | 90 | 0 | 64 / 0 | 0 | 4 | 0 | 0 | 1111 |
| Delivered, returning empty | 132 | 0 | 64 / 0 | 0 | 0 | 4 | 0 | 1111 |
| Early redock and idle | 170 / 270 | 0 | 64 / 0 | 0 | 0 | 4 | 0 | 1111 |
| Delayed rejoin, just before and just after owner added | 290 | 0 | 72 / 8 | 0 | 0 | 0 | 4 | 0000 |
| Delayed settled and idle | 330 / 430 | 0 | 68 / 4 | 0 | 0 | 0 | 4 | 1111 |

Returned units are already in home. The floor stayed at 64. The four pavers landed at ticks 60, 70, 80 and 90 for the immediate return and at 300, 310, 320 and 330 for every delayed return. Both final distributions held for 100 further ticks. The refill never activated another preference or trip. The logged-in owner never selected the fresh offer. The original trip ID was the only one observed. The ledger showed no extra craft, repeat delivery or draw below the floor. There were no loose stone or stone bricks in the local scan and none in the owner’s inventory.

## Same reading, different trip

Each delayed branch spent 240 resumed game ticks without its owner. The world tick remained 50 across shutdown and boot. The first pre-tick reading found the paid trip at the dock. The entity section had yet to load at that instant, so the first restored body position comes from the post-tick reading. The original UUID and ownership matched when it appeared. Each delayed run finished the refill at 59 and had no path work before rejoin.

| Receiver during absence | Turn and cargo redock, world ticks | DU left | Cold read / first return, wall seconds from logout |
| --- | --- | ---: | ---: |
| Owner back immediately, unlocked | 132 delivered, 170 empty dock | 23,762 | 34.211 / 34.553 |
| Unlocked, owner absent | 132 still carrying, 170 returned | 23,762 | 80.906 / 93.016 |
| Locked before first level tick | 52 refused, 53 returned | 23,996 | 137.453 / 149.591 |
| Locked only on the final approach | 132 refused, 170 returned | 23,762 | 188.795 / 200.988 |

**The delayed readings matched.** [Unlocked](observed.txt#L41-L69) and [locked on approach](observed.txt#L94-L124) had the same 23,762 DU, return tick, physical counts, path and Trip payload at rejoin. At g132 the unlocked courier said “Returning to workstation” with all four. In the other copy the lock was applied at g131 before that step. At g132 the courier said “Port unavailable · returning with cargo safe”. Both owners were absent. This isolates an observed access failure even though absence alone was already sufficient to prevent delivery. The lock came off after redock. Neither trace implies a lasting access problem.

The [early lock](observed.txt#L70-L93) reversed the order of events. Cargo returned before the refill and used just 4 DU. Its Trip payload also matched both delayed cases at rejoin, settlement and idle after replacing each menu’s random Choice token with a presence flag. Charge distinguished this shorter trip. These are comparisons of observed fields, with no claim about every internal save field.

Wall times include earlier replays because the copies were launched serially. The first delayed rejoin came about 12 seconds into resumed ticks. Each delayed copy needed another 40 game ticks after rejoin to pave. Compare the last away observation and the return within the same Pre, before the next block or entity tick.

## Limits

The center chunk was resident and entity ticking under the vanilla start ticket at the cold and last-away boundaries, spawn radius 2. No explicit forced chunk, added observer or test ticket. Adding the returning owner produced normal player ticket effects. Timing here cannot establish what runs at an unloaded workshop or for a player online outside building range. The no-dump rehearsal and the instrumented replay agree on the three common outcomes. Neither isolates every effect of inspection.

This is an informed, clean server restart after a simulated logout. It covers an embedded owner’s level membership, original endpoint identity, native table lock and return access in this layout. It does not measure a remote client’s first frame, full login callbacks, third-party claim plugins, crash recovery, or setup discoverability. I skipped a fresh player setup because the independent trial owns that question. No sealed player account is needed for this result.

## What the owner can use

On choosing Send, the server gave a preview of four at the port and zero on the path, with a one-time preference. At departure it reported **Paid 4** and **Once · OUTBOUND · cargo 4** simultaneously. The receiver count was absent from that payload. The [screen tooltip and footer](../../../coppermine/src/main/java/dev/zythis/coppermine/client/CoordinatorScreen.java#L405-L440) already qualify pending work, present stock and unknown away output. [Trip](../../../coppermine/src/main/java/dev/zythis/coppermine/ExpeditionPreview.java#L281-L315) reports the in-flight load before it attempts a port count. A missing count cannot be read as zero.

The first rejoin readings support a practical decision.

- With four still outbound, let the courier settle and check the receiver. The player’s return can make delivery possible. Wait before asking for another load.
- With eight free, four gaps assigned, zero at the accessible port and no cargo, leave the builder running nearby. Choose **Send 4 once** again at that point only if the port still needs a load. In this run the offer was available before the next paver. With no new choice the path took four and left four free. After completion the four-gap comparison was gone. The path line then said “Anchor a personal Footpath lanterns plan” despite four verified blocks, so inspect the actual path as well.
- If the receiver is unavailable or access fails, leave its count unknown. Recheck access and contents before sending anything.

**For Examiner and Dispatch.** Keep the present-state reading. The smallest useful cue to try while a one-time load is visible is “Cargo can come back if you leave the world. Check the port before sending again.” A fresh offer proves only current eligibility. Avoid attributing stock to a return or asserting away completion, a timestamp or a failure reason from this screen. A durable history would need a separate decision.

The [outbound step](../../../coppermine/src/main/java/dev/zythis/coppermine/GolemMobility.java#L427-L435) can turn back because the port is unavailable or call visit and turn back with the same cargo. [One-time insertion](../../../coppermine/src/main/java/dev/zythis/coppermine/GolemMobility.java#L490-L505) requires the owner in the level and current permissions at both ends. The [builder](../../../coppermine/src/main/java/dev/zythis/coppermine/ArtisanGolemEntity.java#L628-L635) waits for its owner. Those checks explain the observed cases. A ticking producer can still finish its already paid batch.
