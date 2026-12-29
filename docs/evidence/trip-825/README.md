# When can I leave the workshop?

[Player guide](../../workshop-production.md#leaving-the-workshop) · [K3 decision](https://github.com/zekenaulty/Coppermine/issues/825#issuecomment-8200576739) · [Frame times and hashes](frames.tsv)

**Wait for OUTBOUND with cargo 4 to confirm pickup.** A queued send gives the courier a chance on the builder’s next funded turn. Four paid by the producer can be a different batch. Even after pickup, arrival depends on the route, access and the owner being present in that dimension at delivery.

## What the same finish can hide

[Examiner’s informed departure comparison](../examiner-825/README.md) started with Keep 68, a protected stack, four gaps, an empty receiving table, one send and eight stone together. The player froze the clock before returning. All three runs eventually had 64 home, four at the port and four new pavers.

| While away | First reliable return before more work | What to do |
| --- | --- | --- |
| Nearby for 668 ticks | Four at the port, path paved | Check the Keep target before adding stone. |
| Distant for 664 ticks, before pickup | Eight stone untouched, queue pending, four holes | Stay near the plan, let the crew run and recheck pickup. |
| Distant for 668 ticks, after pickup | Four in cargo, four more paid, empty port, four holes | Check the courier and allow the existing trip to settle. |

I checked the 21 included frame hashes, the sealed player notes, all 125 live and six disk inventory sums, and the two late screen regions in [the replay](../examiner-825/setup.md). All 55,322 count pixels and all 39,402 guidance pixels matched across the three late views. A later screen cannot date a delivery. The first power warning also appeared during controlled stepping without travel. Its cause is unknown.

[Machinist’s seven completed traces](../machinist-825/README.md) distinguish the range check from unloading. At 160 blocks above a ticking workshop the producer finished, but queued pickup waited for the owner. A courier already outbound delivered in that case. A genuinely unloaded workshop still had the outbound four when first loaded again. The two earlier stale-observer failures are retained. The isolated fixture is opt-in and stays outside normal test registration.

[Archivist’s restart ledger](../archivist-825/README.md) shows why a fresh offer cannot explain a missing delivery. I compared the 124 recorded observations using the supplied comparison function. An absent owner and a temporary lock at the approach produced the same first Trip view with eight free at home and no port stock. Even the separate charge readings at the dock matched. No continuous ticket history or precise duration can be recovered from these screens.

The three source revisions are [Examiner](https://github.com/zekenaulty/Coppermine/commit/e71b78516556c0fd66377f3809a08a0532c73a06), [Machinist](https://github.com/zekenaulty/Coppermine/commit/f114499fbc9adf73ec497a23d58b4d4c2efd3bd1) and [Archivist](https://github.com/zekenaulty/Coppermine/commit/3a64bc51dcef18362e25e095a215aeecc4123b72). Their base 5cbced9c has the same tree as [landed #823](https://github.com/zekenaulty/Coppermine/commit/d9e0bda71b25a916a5c83fd0f9c074e1d0e7adab). I checked the existing records and ran the client comparison below separately.

## Trip in the client

Dispatch, informed Survival on an isolated McBotty client, English, 1280 × 720, GUI scale 2. Build from 1d8f22b367297e4d32c43113e0b611786ba0c2b8, 0.41.0 jar SHA-256 `ea02d76231981bf3a88b0e756e573e850bcf45b1ecc598c5aa69ca36305fc36c`. Only [the screen](../../../coppermine/src/main/java/dev/zythis/coppermine/client/CoordinatorScreen.java#L368) changed at runtime. No history, tickets, network changes or new reads of the world.

1. Use [the K2 barrel and lamp](../trip-818/README.md#how-to-replay). The barrel replaces the second table for this check. Keep the owner nearby. Give one order at 64 protected and zero free. [Queued](queued.png) shows the range. [Hover over the footer](queued-help.png) for the cargo signal. [Locking the barrel](locked.png) hides the count and restores the changed-trip warning. Remove the lock before funding.
2. Feed eight stone at once. At four ticks per second [Paid 4](walk-0.png) appeared while Undo was still offered. Restore 20 TPS to settle. Read the drawer, the dock, each gap, barrel and lamp. [View both destinations with the HUD hidden](first-outcome.png). Loose lanterns are setup drops.
3. Reset the barrel and four gaps, print a fresh copy, reassign and repeat. Slow the server to two ticks per second when the dock first reports OUTBOUND with four plain stone bricks. [Paid 4 and cargo 4 together](moving-2.png) show the refill and the first load. Restore 20 TPS. [Reopen Trip](returned.png) and [hover over the stock hint](stock-tip.png). Short 4 is the Keep deficit. Inspect both jobs before supplying more.
4. [Lock the stocked barrel](denied.png). Neither its count nor the stock hint remains. [Restore access and switch to 90 minutes](restored.png). The same four are visible. [Check the barrel directly](barrel.png).

| Settled read | Home / protected | Open holes | Port | Spring DU |
| --- | --- | ---: | ---: | ---: |
| Start | 64 / 64 | 4 | 0 | 22,932 |
| First trip | 64 / 64 | 0 | 4 | 22,754 |
| Second trip after reset | 64 / 64 | 0 | 4 | 22,576 |
| After lock, unlock and horizon change | 64 / 64 | 0 | 4 | 22,576 |

The dock was empty with repeating delivery off at each settled reading. The gear, stock, power, positions, locks and clock were assisted. These client checks verify how the new wording reads in live states. They do not repeat the three departure intervals or measure uncoached play. Explicit input release and close succeeded, followed by a late bridge shutdown timeout. The client exited 0.

## Why these limits

[Construction](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java#L143) checks the owner’s block position against the plan anchor before [queued pickup](../../../coppermine/src/main/java/dev/zythis/coppermine/WorkshopCoordinator.java#L90). Minecraft 1.21.1’s `Vec3i.closerThan` compares squared three-dimensional distance strictly below the squared limit. Exactly 128 is outside. The [immediate offer](../../../coppermine/src/main/java/dev/zythis/coppermine/ExpeditionPreview.java#L218) also requires a nearby, accessible plan. The courier’s route range is separate.

[One-time insertion](../../../coppermine/src/main/java/dev/zythis/coppermine/GolemMobility.java#L490) needs the owner in the level and renewed endpoint and dock checks. The [receiver view](../../../coppermine/src/main/java/dev/zythis/coppermine/ExpeditionPreview.java#L272) can report the owner’s cargo before observing the receiver. A missing count leaves the contents unknown. No stale observation funds a job.
