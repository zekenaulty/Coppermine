# Assign a construction golem

Use a **placed Artisan Golem** as the construction worker. Attach it to a Project Table or Advanced Refinery, give its shaft power and leave its production target empty. The Artisan can both craft and build. It does not pick a commission for you.

1. Accept **Footpath lanterns** at a village noticeboard or print a personal blueprint. Face into the site and use your own sheet on the ground corner in Survival. The clicked block is the paving height. You can supply one correct floor block as the corner.
2. Anchor within 64 blocks of the Artisan. Put plain blocks in the station drawer. For the footpath, budget 15 paving cells, four posts and four lanterns, less what is already built. Leave the marked passages open. Use **plain paper in your main hand** on the idle Artisan. The paper stays in your hand.
3. Hold a **clay brick in your offhand** when assigning to ask for stone brick paving. Otherwise cobblestone and planks are usable floor stock. Already matching floors always count, even under the brick instruction.
4. Read the action bar for the remaining count, missing input or blocked coordinate. Keep the site loaded and stay within 128 blocks. Move out of the path. Clear unwanted terrain yourself, including below the datum. For unsupported fittings or a specific block state, match the projection by hand.
5. Use plain paper on the same Artisan again to stop. Use it on another idle Artisan to reassign. To pick up an unfinished plan, crouch-use an empty hand within two blocks of the corner. Paid materials stay at the workshop. Placed blocks stay in the world.
6. Return to the requester or board to **Inspect**. The existing commission owns plan consumption, payment and the unlock. A personal plan ends when the structure matches and earns no commission.

## Producing masonry

| What the station can use | What happens |
| --- | --- |
| Spendable finished blocks | The worker places one matching block per half second while powered. Reserved stacks and stacks with custom components stay in storage. |
| Four stone | The assigned Artisan pays for one crafting-table recipe and delivers four stone bricks. Current work is 2,048 units. Limited crafting blocks this route. |
| Cobblestone and coal | Place a fuel-only Integrated Kiln directly under the station. Its fuel lane smelts one cobble into one stone in 200 ticks. One coal burns for 1,600 ticks. Time spent crafting, building or waiting uses up residual heat. |
| A worker already supplying the item | Paid stock is counted before a new batch. The builder waits for an existing active order. Give that order another capable worker or pause it so the assigned Artisan can do its own craft. |

The kiln in this arrangement is shared equipment. Use a dedicated kiln and keep the output and drawer clear. A charged intake finishes in the kiln, even if the site is canceled. If firing stops with inputs inside, add fuel to the kiln itself. Otherwise put supplies in the drawer. The Refinery's built-in fan process uses a different route. This first construction job does not control it.

## How payment and cancellation work

[ConstructionJob](../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java) reads the same oriented cells and completion predicate as the blueprint guide. The current paper Copy and a random assignment ID authorize this worker at this station. A lot's BuildingId can outlive both. Replacing the paper or recovering and anchoring the **same sheet** invalidates the old job. Packing a golem does not pack its authority.

[ConstructionMaterials](../coppermine/src/main/java/dev/zythis/coppermine/ConstructionMaterials.java) reprices the next unmet masonry cell after searching for usable finished stock. It checks paid worker leases and station orders before quoting one payable recipe. Workers take turns on the server thread. A successful withdrawal, real kiln contents or the Artisan's paid output are visible to the next worker immediately. After a restart the worker rechecks the world and paid output. When somebody helps, any excess stays in the drawer or the kiln. The station does not reserve the whole plan.

The builder places simple vanilla blocks, fences, walls, bottom slabs and lanterns when their normal placement state fits. The player handles excavation, machinery, crops, water, special block states and the separate workshop retrofit and trial process. Assignment never opens the board or bypasses inspection. See [the replay and limits](evidence/781-construction/README.md).

## Quoting a larger batch

For a **forecast** across assignments sharing a drawer, call [ConstructionSupply.quote](../coppermine/src/main/java/dev/zythis/coppermine/ConstructionSupply.java) with the entire pool in stable priority order. The [planner tests](../coppermine/src/testmod/java/dev/zythis/coppermine/ConstructionSupplyGameTests.java) also exercise a private adapter for bulk forecasting.

1. Bind the assigning player, site UUID, dimension, ground and facing to this station. Use the anchored workshop lot’s `BuildingId` (stable through a reprint), falling back to the active paper’s `Copy` for other plans. Validate the current paper separately before acting. Two copies of the same design can evolve independently. The fixture reads `ConstructionPlan.oriented`, signed offsets, `Cell.clearance` and `Cell.matches` on loaded cells. Only unmatched single-item cells contribute demand. An exact brick requires a brick. For an F floor the fixture permits bricks or oak planks, a subset of the manual choices. An empty choice list blocks. The milling house test counts all 16 floor cells while leaving unmapped machinery blocked. Clearance, access and completion stay with the blueprint.
2. Snapshot plain, unmodified spendable drawer groups after [reserves](workshop-production.md), other users' commitments and paid inputs. Reconsider this planner's own **unpaid** holds each time. Include only guaranteed undelivered output returning to this pool in `pending`, once per site and item, in units including whole-batch surplus. Never include an item both there and on the shelf. Outstanding output cannot be placed or fed into a machine yet.
3. Supply one selected, authorized route per output and issuer. The [workshop](workshop-planning.md) keeps recipe selection, knowledge, eligibility, equipment and power checks. Give a refusal reason for a blocked route. The quote prices fixed plain inputs and certain outputs only. Omit unsupported tools, fluids, remainders and chance results. A fuel snapshot is one lane, one plain fuel and its current uncommitted burn time.
4. Read `ready` for finished allocations, `waiting` for cells covered by future output and `blocked` for uncovered cells and the first failed step. Exact needs precede flexible ones, then assignment and choice order break ties. Before production, an earlier flexible choice can move to another available item to free a scarce block. Whole-batch excess can serve another site. Failed trials release their entire provisional debit. This is a bounded, greedy forecast. It can defer a group until all its inputs are affordable.

## Bulk quote test fixture

| Step | Existing capability | Receipt |
| --- | --- | --- |
| Fire cobblestone | Integrated Kiln, fuel only | The installed smelting recipe takes 200 ticks per stone. A plain coal supplies 1,600 continuous burn ticks. Four cobble and one coal give four stone with burn time left. |
| Transfer | Private test moves the kiln output to the Project Table drawer | Requote after delivery. The fixture simulates the transfer. The live Artisan collects stone from the kiln below the station. |
| Craft | Powered Artisan on a Project Table | The installed crafting recipe charges four stone for four bricks at 2,048 work per recipe. Three cells leave one spare. No personal mastery bit is needed. Limited crafting, no worker or only a Mechanical Assembly Golem blocks this craft before firing. |

Use the Artisan as an existing production partner. The [Coordinator](../coppermine/src/main/java/dev/zythis/coppermine/WorkshopCoordinator.java) also ranks a Mixer for ordinary crafting. Mechanical Assembly handles sequenced assembly. No new golem prerequisite is needed. [Companion cranking](https://github.com/zekenaulty/Coppermine/issues/398#issuecomment-8089118903) still needs a reachable crank and a valid Create network. Keep its native speed, direction and stress.

A Coordinator can dispatch station orders on a Project Table or Advanced Refinery. The existing finite [Request](workshop-production.md) control requires an equipped refinery and crew. Its [refinery kiln](advanced-refinery.md) uses powered fan batches, operating water and lava (1,000 mB each) and kindled heat. It does not use this example's coal price. A future adapter must use that route's own timing and eligibility.
