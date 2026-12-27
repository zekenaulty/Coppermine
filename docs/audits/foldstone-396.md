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

**Remaining storage proof.** Establish atomic replacement, file and directory flushes, and recovery after real process termination with the target save provider. Test delayed and out-of-order player, chunk and registry saves, torn backups, full storage and offline players. Archive the complete evidence before repair. The live adapter still needs durable issuance, a complete carrier index and a lifetime source that detects removal even between observations. A coherent rollback of all witnesses needs evidence outside that rollback. Benchmark whole-book validation and save latency before exposing the prototype limits of 1,024 permanent entries and 32 guests per room.

## Who pays for ticking?

[Approved loading rules](https://github.com/zekenaulty/Coppermine/issues/396#issuecomment-8098216409) require an independent source. [FoldRoomLoading](../../coppermine/src/main/java/dev/zythis/coppermine/FoldRoomLoading.java) computes a new plan from verified exterior origins or physical visits on each reconciliation. Supply deterministic order, current authorization, an independent containment index and ticking observations. Supply only eligible access points. A plan cannot authenticate its own inputs. A player already inside a nested room can sponsor that room independently. Verify its entire placement chain against the registry without waking or charging ancestors. Exterior doors still lead only to top-level rooms.

- The first qualifying source sponsors a whole room. Count all native reservations of its team, including unrelated exteriors, then charge unique inherited chunks against the same remaining limit across all roots. Bound physical visits separately and bound the total traversal. Test limits are fixtures. Benchmark before choosing real caps.
- Admit only placed rooms under their actual immediate parent. Reserve their chunks while waiting for ticking. Only a ticking admitted room can produce or forward. Reject duplicate production, conflicting chunks and links back to an ancestor. Discard the plan on any change. Residual ticking during unload never creates an origin.
- Suspend work immediately on loss of authority, transit, disconnect, policy or limit changes. Release tickets no longer requested, preserve stock and exits and never accrue catch-up production. Show the affected source, usage and suspension reason to the player. Network Explorer is a possible surface.

[Simulations](../../coppermine/src/testmod/java/dev/zythis/coppermine/RoomLoadingGameTests.java) cover one forced exterior plus 16 rooms with 16 children each. At allowance 1 the exterior consumes the entire limit. At 273 the positive control reaches 272 interior chunks. The nested pair includes duplicate doors and a malformed return link. Seven simulated ticks test a second independent source, withdrawal, offline policy, revocation, limit reduction and restoration. A starts with eight inputs and should end with four inputs and four outputs. B should have five and three. These are accounting assertions.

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

**Live acceptance still required.** On a separately approved server, instrument real ticket owners, ticking and per-machine work. Try native map and command loads, same-tick competing requests, team transfer, restart and offline expiry. With nobody inside the nested pair, withdraw its only root, wait through normal unload and prove both go dormant despite a circular link. Repeat with a legitimate second source, then remove it. Restore within quota. Compare every input, output, work counter and nearby unsponsored machine before and after. Verify emergency exits throughout.

## What fits behind the walls?

[Progression decision](https://github.com/zekenaulty/Coppermine/issues/396#issuecomment-8097941031) and [Conductor’s provisional Hall](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8086365992) inform this fit study. The [Foundry](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8098445495) is a separate installation. Its first-pour footprint cannot establish Hall clearance.

Keep the proposed **7 × 7 × 5** starter for small builds. Try **13 wide × 11 deep × 8 high** of editable space for an advanced workshop. A two-block-wide protected landing and exit sit outside it. Inside one aligned 16 × 16 column, width needs 13 plus two walls. Depth needs 11 plus two landing rows, a dividing wall and two exterior walls.

| Axis | Working allowance inside the advanced room |
|---|---|
| Width 13 | Five-wide refinery span. On each side allow one filtered conduit lane, one input or output buffer and a two-wide service aisle. |
| Depth 11 | Three rows of front workbench and installation access, three for the Hall, three for rear shaft and gearing, two for service behind the drive. |
| Height 8 | Two layers for heat and underfloor connections, three assumed for machinery, three for overhead clearance and routing. |

This assumes a compact drive source and no external wheel, storage bank or moving gantry. Recheck the [controller and bays](../industrial-forms.md#3-advanced-refinery-gallery), support spacing, port faces, quench, headroom and drive against the working unfolded machine before fixing dimensions or costs. Walk the entire installation and remove a blocked buffer without obstructing the exit. Reserve larger building space and daylight control for expensive habitation. Keep existing travel including Wilds until solo progression and independent recovery pass across supported starts.

## Can I pick it up yet?

Keep the entrance in the world while a move is pending. The latch has three distinct steps. [FoldRoomLatch](../../coppermine/src/main/java/dev/zythis/coppermine/FoldRoomLatch.java) rehearses them on one server thread. The [two-player trial](../evidence/foldstone-latch-396/) adds a visible prompt in a disposable server only.

1. **Wait for the workshop to stop.** Inspect the whole affected subtree. Prove isolation, no remaining work and actual unload. A visit, arriving player or separate sponsor prevents pickup regardless of which ticket wins. Keep paths out open. The deadline covers the entire attempt. Repeated use cannot extend it.
2. **Wait for the save.** Freeze the same membership, installation and activity generation. Issue one request. An independent provider must drain older writes, flush and reread that exact state before acknowledging it. A changed generation, renewed loading or a missing observation invalidates the attempt. Cancellation discards its callback. It cannot stop an older disk write racing a retry. An uncertain current save fences the latch until independent reconciliation.
3. **Ask the owner again.** A held use key can send several interactions across the save. Give the owner a distinct action created only after the matching receipt. Bind it to this attempt. Reinspect the actual installation, current owner, access revision, claim, scope, visitors, sponsors and shutdown conditions at the handoff. A successful preview consumes the prompt. A timeout or cancellation leaves the door in place.

Never treat the preview as permission to issue a portable item. The production adapter still needs trustworthy inspection across all affected rooms, a durable intent before removing anything, recovery of interrupted moves and a single provable owner of the installed or carried entrance. Restart retires all prompts. Drain and reconcile old writes before accepting new work.
