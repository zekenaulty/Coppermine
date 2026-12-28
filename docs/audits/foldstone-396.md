# Writable Foldstone rooms · safety before activation

[Daytime scope](https://github.com/zekenaulty/Coppermine/issues/396#issuecomment-8098340093) follows [the first binding tests](https://github.com/zekenaulty/Coppermine/issues/396#issuecomment-8087030383). Both protocols are dormant. They register no world, grant no player access and install no tickets. The read-only gallery remains separate.

## When is it safe to proceed?

[FoldRoomRegistry](../../coppermine/src/main/java/dev/zythis/coppermine/FoldRoomRegistry.java) uses one serialized writer and one open store per save. Have the adapter read a coherent, complete snapshot of the registry, payment book including offline owners, cells and entrances. Only a proven new book may have no registry. If any source is still loading, withhold the entire snapshot. An empty cell index can otherwise turn an interrupted bind into a second allocation.

| Request | Registry intent | External replacements in order | Terminal registry |
|---|---|---|---|
| Reserve | Choose permanent cell and serial | Consume blank together with debit receipt | Issued |
| Bind | Retire item key | Confirm native installation, allocate cell, then register entrance | Active |
| Refund | Retire item key | Credit together with refund receipt | Retired |
| Edit one guest | Record previous and proposed access | Replace cell revision | Active |

For **each** replacement, including the terminal registry, require durable acknowledgment and re-read all four images and both independent indexes. A dirty flag, queued save or successful read of the same cache cannot establish durability. Compare the expected registry and receipts before continuing. Any uncertainty during a write fences the shared store, including readers using another registry object. A failed request can still have committed. Never compensate or spend again based on that return value.

Before reopening, drain outstanding I/O, discard volatile images and verify stable storage. Quarantine contradictions for repair. Replay only a validated prefix. Recheck the current revision, independently observed site and installation instance against the presented key on every authorization. Keep even the owner out while an intent is pending. A live adapter must obtain placement evidence independently of copied block data.

[Binding tests](../../coppermine/src/testmod/java/dev/zythis/coppermine/RoomBindingGameTests.java) use [four simulated NBT images](../../coppermine/src/testmod/java/dev/zythis/coppermine/RoomBindingStore.java). Across 13 replacements, inject crashes before and after, lost acknowledgments on either side, dropped writes with false success and incomplete readback. Interrupt recovery too. Check for one spend, no duplicated placement or credit, revocation and zero writes on the second clean replay.

## Did the original installation survive?

[The same-site replacement](../evidence/foldstone-placement-396/) matched the original in every measured field except save times. Treat the item stamp and use counter as clues. Neither can identify a continuous installation.

1. Persist the binding intent with a fresh instance ID before the native action. This retires the portable key. Cancellation or uncertainty leaves the request pending with no automatic reissue, refund or allocation.
2. Require an independent receipt for the successful native action naming owner, consumed serial, site and instance. Verify that the matching stamp occupies exactly one installed carrier and zero portable carriers, including offline inventory. Require a separate observation that the installation at this site still has that lifetime. Copyable block data cannot supply it.
3. Recheck this [evidence](../../coppermine/src/main/java/dev/zythis/coppermine/FoldRoomPlacement.java) on recovery, after each replacement and before access. Withhold access and writes on a mismatch. The [placement tests](../../coppermine/src/testmod/java/dev/zythis/coppermine/RoomPlacementGameTests.java) interrupt all three writes after the native event. The older binding matrix assumes a successful installation at its intent boundary.
4. Reconcile the independent issuance roster against unspent blanks and all debit receipts, including retired credits. The in-memory comparison alone forgot a missing offline owner's blank across a restart. Only the original serial and owner repair that omission.

A disposable, standalone Java 21 probe wrote separate NBT files, forced the temporary file, renamed it atomically and forced the directory. The probe exited before acknowledging the cell, then the entrance, then the final registry in three successive JVMs. Each fresh process also withheld the simulated event, restored a stale player copy, substituted a different installation lifetime and omitted an offline blank in separate reads. All four contradictions stopped recovery and access without a write. A fourth JVM recovered with zero writes, one debit, no credit, one cell, one entrance, the offline blank intact and owner-only access. This measured process restart on the probe filesystem with synthetic receipts. The Minecraft processes stopped normally.

### What can a checkpoint carry across shutdown?

In a [standalone one-site model](../evidence/foldstone-checkpoint-396/), an independent writer locked a stable file and retired the previous seal before opening the site. The clean owner returned through two fresh JVMs. All 25 disputed cases withheld admission and tick authority twice. A separate pending exit survived until a safe fallback was available in the model. No stock changed.

A full rollback of all witnesses allowed an old seal to pass again. A failed attempt to record a hold also left no surviving warning after the original records returned. Either incident needs an external stop and reconciliation against a trusted history outside the failed storage set. Keep the live installer disabled. Never spend the generation 2 session binding as the generation 1 portable serial.

**Remaining storage proof.** Establish atomic replacement, file and directory flushes, and recovery after real process termination with the target save provider. Test delayed and out-of-order player, chunk and registry saves, torn backups, full storage and offline players. Archive the complete evidence before repair. The live adapter still needs durable issuance, a complete carrier index and a lifetime source that detects removal even between observations. A coherent rollback of all witnesses needs evidence outside that rollback. Benchmark whole-book validation and save latency before exposing the prototype limits of 1,024 permanent entries and 32 guests per room.

### When can a native placement become evidence?

The [disposable witness](../evidence/foldstone-witness-396/) saw the full starting stack, a stamped block, a place event and a destroy-item event for **both** the veto and the successful Use. At the end of the tick the veto had the original stack and air. The successful action had an empty hand and its original block entity. After a veto the client saw an empty hand twice while the server retained the barrel. Refresh that hand from server state before offering another attempt. After a success the saved player file already showed zero barrels while the stats file still showed zero uses. Check settled server state and separate durable records before acknowledging the installation.

| Observation | Limit |
| --- | --- |
| Same object and saved block entity data | A temporary edit to the components disappeared between observations without changing the lifetime or capability invalidation count. |
| Same lifetime | Reloading the original advanced its lifetime to 1. A different object restored from its data also had lifetime 1. |
| Same data after restart | The new process had no native event history. Equality cannot establish a continuous installation. |

Keep the player’s stock and exit independent of a disputed entrance. Freeze admission, ticking and compensation on incomplete history. A later match cannot fill an earlier gap in observation. The [fixture](../../tools/mcbotty/fixtures/foldwitness/) grants no access.

## Who pays for ticking?

[Approved loading rules](https://github.com/zekenaulty/Coppermine/issues/396#issuecomment-8098216409) require an independent source. [FoldRoomLoading](../../coppermine/src/main/java/dev/zythis/coppermine/FoldRoomLoading.java) computes a new plan from verified exterior origins or physical visits on each reconciliation. Supply deterministic order, current authorization, an independent containment index and ticking observations. Supply only eligible access points. A plan cannot authenticate its own inputs. A player already inside a nested room can sponsor that room independently. Verify its entire placement chain against the registry without waking or charging ancestors. Exterior doors still lead only to top-level rooms.

- The first qualifying source sponsors a whole room. Count all native reservations of its team, including unrelated exteriors, then charge unique inherited chunks against the same remaining limit across all roots. Bound physical visits separately and bound the total traversal. Test limits are fixtures. Benchmark before choosing real caps.
- Admit only placed rooms under their actual immediate parent. Reserve their chunks while waiting for ticking. Only a ticking admitted room can produce or forward. Reject duplicate production, conflicting chunks and links back to an ancestor. Discard the plan on any change. Residual ticking during unload never creates an origin.
- Recompute on changes of authority, disconnect, policy and limit. Release unneeded tickets. Preserve independent sources, stock and exits. Never accrue catch-up production. Explain the affected source and suspension reason. Normal unload can take time after the last sponsor leaves. No production is allowed while an entrance is in transit.

[Simulations](../../coppermine/src/testmod/java/dev/zythis/coppermine/RoomLoadingGameTests.java) cover one forced exterior plus 16 rooms with 16 children each. At allowance 1 the exterior consumes the entire limit. At 273 the positive control reaches 272 interior chunks. The nested pair includes duplicate doors and a malformed return link. Seven simulated ticks test a second independent source, withdrawal, offline policy, revocation, limit reduction and restoration. A starts with eight inputs and should end with four inputs and four outputs. B should have five and three. These are accounting assertions.

### Can a retained writer still deliver?

[Creating and leaving a party](../evidence/foldstone-transfer-396/) exposed different effective and claim teams in the same callback. The earlier claim could still tick. In all three trials the controlled transfer waited for a new offer after permission and loading were rechecked.

[FoldRoomInput](../../coppermine/src/main/java/dev/zythis/coppermine/FoldRoomInput.java) rehearses one controlled server-side item route. A preview spends nothing. Its offer is good for one attempt with the exact stack, including count and components. A refusal returns everything. A successful attempt can still return a partial stack if space changed. Keep the remainder at the sender. Never repeat the original debit on retry.

At the moment of insertion, re-read the effective team, membership, claim owner, claim permissions, active placement, room edit revision, approved face and slot, current receiver and current source of the room’s production. The writer needs explicit route consent as well as permission to edit. A visitor who keeps a room working confers no right to send items through an unrelated exterior. The planner now identifies the team paying for each forced source. Check for duplicate origins and conflicting native reservations before allocating any of their budget. If the census exceeds the work bound, defer activation.

Revoke outstanding offers before a team or policy change, interrupted observation, unload, new installation or pickup of any ancestor. Explicit invalidation covers changes reversed between two observations. A failed route inspection also retires outstanding offers. Returning a remainder because the receiver filled up does not revoke other offers. Resume only from fresh observations. Preserve safe exits and legitimate ordinary claims.

[Eight checks](../../coppermine/src/testmod/java/dev/zythis/coppermine/RoomTransferGameTests.java) exercise this with a simulated store and real item stacks. This interface requires a single server thread, a complete observation for the relevant path and a trusted receiver with synchronous insertion. Keep the operation private to a known writer. A public item handler cannot authenticate its caller. A live adapter still has to enforce isolation across every route, including vanilla pushes, other mods, fluids, energy and direct world interaction. No guarantee of atomic recovery across interrupted writes.

### Installed API audit

Inspected bytecode for [locked](../../coppermine/mods.lock.json) FTB Chunks 2101.1.24, Teams 2101.1.12, Library 2101.1.40, Architectury 13.0.12 and NeoForge 21.1.268. Recheck these paths on upgrade. No hooks installed.

| Path | Finding and consequence for a future adapter |
|---|---|
| Map and command | `RequestChunkChangePacket` and `FTBChunksCommands` for `/ftbchunks load` reach `ChunkTeamDataImpl.forceLoad`. Reject folded targets in `ClaimedChunkEvent.BEFORE_LOAD` with a non-null failure such as `CompoundEventResult.interruptFalse(ClaimResult.customProblem(key))`. Check the claim owner even for admin overrides. This event can run for simulation with no flag, so keep it side-effect free. Keep unloading available. |
| Claims | `ChunkTeamDataImpl.claim` checks dimension and claim allowance separately. Permit ordinary writable claims. Check effective `getMaxClaimChunks()`, explain refusal before payment and separately enforce room roles and immutable boundaries. |
| Quota | `ChunkTeamData.getForceLoadedChunks()` counts flagged claims. Use `getMaxForceLoadChunks()` after team policy and rank limits. No public atomic reservation for inherited chunks was found. Use one server-thread ledger per originating team for both directions of admission. Include pending inherited spend in native load checks. Serialize changes and revalidate before production. |
| Effective source | `ClaimedChunkImpl.isActuallyForceLoaded()` requires offline eligibility and can miss an online-only team. Check `Team.getOnlineMembers()`, `canDoOfflineForceLoading()`, expiry, actual ticket provenance and ticking independently. Keep charging flagged native claims until cleared. |
| Restoration | Login, logout, `transferClaims` and startup ticket restoration can bypass the load event. Reconcile ownership, expiry, folded flags, tickets and changed limits at these boundaries. Fail closed on unknown sources. |
| Ticking | FTB uses NeoForge ticking region tickets under the claim team UUID. Verify `ServerChunkCache.isPositionTicking(long)` without requesting a load. `getChunkNow` establishes at most residency. Radius-two tickets can affect neighbors. Vanilla forced-chunk lists alone miss controller tickets. |

[Two native map and command trials](../evidence/foldstone-map-396/) reached the same force-load guard and left ordinary claims usable. On each restart, two personal team reservations survived without tickets. Logging back in restored both tickets and moved real stock without either load callback. The online-only team still reported `isActuallyForceLoaded() == false`. Reconcile retained flags, ownership, eligibility and the full budget **before allowing restored work**. Check native tickets, ticking and actual production separately.

### When can I carry the entrance?

[Two real ticket sites and two neighboring hoppers](../evidence/foldstone-loading-396/README.md) measured a release tail after a visitor left. Counting tickets alone would let a player move a workshop that could still work. Radius zero also kept real chunks resident while their hoppers stood still. Keep authorization, sponsorship, residency and observed production distinct. A house with a ticking ticket can still have an idle machine waiting for its operator.

[A paid Hall order](../evidence/foldstone-stop-396/) reached the collector two ticks after the sole visitor left and the planner withdrew sponsorship. Pickup stayed pending. Locking a hopper still let a neighbor push into it. Pausing the Hall and locking the feeder kept that order and inlet still through unload and a cold return, while a separate hopper worked. Check every incoming writer. Neither a quiet controller nor a fixed delay proves that the whole workshop has stopped.

**Prefer a short wait with the door still in place.** A machine-by-machine stop would miss vanilla hoppers and other mods’ callbacks. For a future move, close new arrivals and automation into the affected subtree while keeping the return path usable. Refuse while someone is inside, an arrival is pending or another source needs the room. Leave their legitimate tickets alone. Otherwise withdraw this door’s sponsorship, wait for the entire subtree to unload and verify the save. Tell the player “Waiting for the workshop to stop” or identify a remaining visitor. On timeout or interruption keep the door in place, reopen safe access and re-evaluate current sources. Never issue a second item on retry.

Revalidate the placement, occupancy, source set, access, storage receipts and isolation under one serialized transition immediately before issuing the bound item. Preserve the move intent across a restart. Keep the old entrance invalid and prevent *all* routes to ticking until a verified replacement is durable. An unload event precedes the save. Even a clean stop cannot rule out later native reloads from a nearby player, another room or administration. **Keep pickup unavailable** until those routes, saves and return paths are proven safe.

**Remaining live acceptance.** The disposable probe observes a simulated room graph in the Overworld. Exercise map clicks in a real folded dimension, same-tick competing requests, team transfers, quota changes, expiry, persistent consent, offline revalidation and unauthorized reloads against a real adapter. Verify player exits, delayed saves, interrupts and inventory conservation through an actual move and restart. Include a neighboring workshop and modded production. Benchmark real player fan-out and explain exhausted budgets before selecting limits.

## What fits behind the walls?

[Zeke’s sizing question](https://github.com/zekenaulty/Coppermine/issues/396#issuecomment-8097941031) has two working references. The [first-pour Foundry](../evidence/foldstone-placement-396/fit/) fit the proposed **7 × 7 × 5** starter. For the [unfolded Refinery Hall](../evidence/foldstone-hall-396/), keep **13 wide × 11 deep × 8 high** editable as the advanced trial. That enclosure accommodated a working order, collection, a walk around the machinery, lifting the plate and a second dry turn.

| Axis | Measured arrangement |
|---|---|
| Width 13 | Five-wide Hall centered with four blocks on either side. Seat checks extend four blocks past each end. The player reached both supports. Two adjacent shell walls bring the total to 15. |
| Depth 11 | Supports on the middle row. Rear shaft, drive, ports and two barrels behind it. The player used a rear stance four blocks behind the center and a front view four blocks ahead. Those positions fall outside a centered seven-deep pad. |
| Height 8 | Two editable layers below foot level including the hearth. Six above the deck including the operating layer. Keep both end bearings and the full rear draw rail clear. |

Reserve a separate protected landing two blocks deep beyond a divider with a two-wide exit. The 11 editable rows, divider, two landing rows and two exterior walls use **16 rows exactly**. Keep that division within a chunk as in the [coordinate plan](../evidence/foldstone-hall-396/layout.txt). Protect the exit from building and automation. Reserve adequate isolation between cells even if all frame reads fit in one chunk.

The glass enclosure tested physical space and a compact drive. A large wheel, extra storage, a moving gantry or a change in the machine geometry would need new clearance checks. These are provisional usable dimensions. A smaller layout could fit a different service route. Leave habitation space and daylight controls for the larger upgrade.

[Blocked output trial](../evidence/foldstone-service-396/) · The rear aisle let a player lift a full barrel, collect its 32 conduits and replace it from the back wall. The second 32 waited in the drawer until the barrel returned. The player collected both orders and reached the lit landing twice without climbing or moving the mill. The filter, plate and four line segments survived. Preserve the rear working space as well as the passage down either side.

Before fixing dimensions or costs, recheck the [controller and bays](../industrial-forms.md#3-advanced-refinery-gallery) with any added quench or drive equipment. Keep existing travel including Wilds until solo progression and independent recovery pass across supported starts.

## Can I pick it up yet?

Keep the entrance in the world while a move is pending. The latch has three distinct steps. [FoldRoomLatch](../../coppermine/src/main/java/dev/zythis/coppermine/FoldRoomLatch.java) rehearses them on one server thread. The [two-player trial](../evidence/foldstone-latch-396/) adds a visible prompt in a disposable server only.

1. **Wait for the workshop to stop.** Inspect the whole affected subtree. Prove isolation, no remaining work and actual unload. A visit, arriving player or separate sponsor prevents pickup regardless of which ticket wins. Keep paths out open. The deadline covers the entire attempt. Repeated use cannot extend it.
2. **Wait for the save.** Freeze the same membership, installation and activity generation. Issue one request. An independent provider must drain older writes, flush and reread that exact state before acknowledging it. A changed generation, renewed loading or a missing observation invalidates the attempt. Cancellation discards its callback. It cannot stop an older disk write racing a retry. An uncertain current save fences the latch until independent reconciliation.
3. **Ask the owner again.** A held use key can send several interactions across the save. Give the owner a distinct action created only after the matching receipt. Bind it to this attempt. Reinspect the actual installation, current owner, access revision, claim, scope, visitors, sponsors and shutdown conditions at the handoff. A successful preview consumes the prompt. A timeout or cancellation leaves the door in place.

Never treat the preview as permission to issue a portable item. The production adapter still needs trustworthy inspection across all affected rooms, a durable intent before removing anything, recovery of interrupted moves and a single provable owner of the installed or carried entrance. Restart retires all prompts. Drain and reconcile old writes before accepting new work.
