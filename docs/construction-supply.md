# Construction supply example · #781

This is a planning boundary for a player-assigned station golem. Nothing calls it from a live tick. The [seven GameTests](../coppermine/src/testmod/java/dev/zythis/coppermine/ConstructionSupplyGameTests.java) supply a private adapter. They never place a build, accept a job, consume a plan or grant credit.

## One station snapshot

Call [ConstructionSupply.quote](../coppermine/src/main/java/dev/zythis/coppermine/ConstructionSupply.java) once for **all** active assignments sharing a spendable pool. Use a stable priority order. Keep separate owners' private or incompatible stock pools separate.

1. Bind the assigning player, site UUID, dimension, ground and facing to this station. Use the anchored workshop lot’s `BuildingId` (stable through a reprint), falling back to the active paper’s `Copy` for other plans. Validate the current paper separately before acting. Two copies of the same design can evolve independently. The fixture reads `ConstructionPlan.oriented`, signed offsets, `Cell.clearance` and `Cell.matches` on loaded cells. Only unmatched single-item cells contribute demand. An exact brick requires a brick. For an F floor the fixture permits bricks or oak planks, a subset of the manual choices. An empty choice list blocks. The milling house test counts all 16 floor cells while leaving unmapped machinery blocked. Clearance, access and completion stay with the blueprint.
2. Snapshot plain, unmodified spendable drawer groups after [reserves](workshop-production.md), other users' commitments and paid inputs. Reconsider this planner's own **unpaid** holds each time. Include only guaranteed undelivered output returning to this pool in `pending`, once per site and item, in units including whole-batch surplus. Never include an item both there and on the shelf. Outstanding output cannot be placed or fed into a machine yet.
3. Supply one selected, authorized route per output and issuer. The [workshop](workshop-planning.md) keeps recipe selection, knowledge, eligibility, equipment and power checks. Give a refusal reason for a blocked route. The quote prices fixed plain inputs and certain outputs only. Omit unsupported tools, fluids, remainders and chance results. A fuel snapshot is one lane, one plain fuel and its current uncommitted burn time.
4. Read `ready` for finished allocations, `waiting` for cells covered by future output and `blocked` for uncovered cells and the first failed step. Exact needs precede flexible ones, then assignment and choice order break ties. Before production, an earlier flexible choice can move to another available item to free a scarce block. Whole-batch excess can serve another site. Failed trials release their entire provisional debit. This is a bounded, greedy forecast. It can defer a group until all its inputs are affordable.

## The stone-brick example

| Step | Existing capability | Receipt |
| --- | --- | --- |
| Fire cobblestone | Integrated Kiln, fuel only | The installed smelting recipe takes 200 ticks per stone. A plain coal supplies 1,600 continuous burn ticks. Four cobble and one coal give four stone with burn time left. |
| Transfer | Private test moves the kiln output to the Project Table drawer | Requote after delivery. There is no automatic link between those inventories here. |
| Craft | Powered Artisan on a Project Table | The installed crafting recipe charges four stone for four bricks at 2,048 work per recipe. Three cells leave one spare. No personal mastery bit is needed. Limited crafting, no worker or only a Mechanical Assembly Golem blocks this craft before firing. |

Use the Artisan as an existing production partner. The [Coordinator](../coppermine/src/main/java/dev/zythis/coppermine/WorkshopCoordinator.java) also ranks a Mixer for ordinary crafting. Mechanical Assembly handles sequenced assembly. No new golem prerequisite is needed. [Companion cranking](https://github.com/zekenaulty/Coppermine/issues/398#issuecomment-8089118903) still needs a reachable crank and a valid Create network. Keep its native speed, direction and stress.

A Coordinator can dispatch station orders on a Project Table or Advanced Refinery. The existing finite [Request](workshop-production.md) control requires an equipped refinery and crew. Its [refinery kiln](advanced-refinery.md) uses powered fan batches, operating water and lava (1,000 mB each) and kindled heat. It does not use this example's coal price. A future adapter must use that route's own timing and eligibility.

## Admission and recovery for the playable step

- **Site reader.** Resolve the active paper and player assignment again, including station and worker identity. Return a bounded, loaded slice of remaining cells and allowed costs. Pause on unload. Revalidate access, obstruction and state at action time. Check clearance and permissions independently of supply.
- **Workshop snapshot.** Read drawer availability, paid jobs, uncommitted fuel, crew readiness and selected routes under one station revision. Reprice on player help, delivery, reload, lost heat or changed equipment. A burn estimate assumes uninterrupted firing. Never bank the quote's unused heat.
- **Station transaction.** Replace this assignment set's provisional holds. Only `next` is a candidate for admission. Never enqueue the whole `forecast`. Compare the revision, recheck the site, inputs, destination space, worker and unlock, then journal the station job ID, site, product and exact units with payment atomically. Reject duplicate or stale admission. Rebuild pending output from that journal before retrying after a restart. On cancellation, lost access or recovery remove unpaid holds and let paid work return to storage once. Retire pending output atomically with delivery. No live journal or transaction is installed by this example.

Run the focused checks with Java 21 and `./gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests runGameTestServer -PgameTests=construction_supply781`.
