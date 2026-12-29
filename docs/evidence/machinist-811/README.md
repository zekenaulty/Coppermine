# Who gets the next four stone bricks?

[Kingdoms in Motion · K1 #811](https://github.com/zekenaulty/Coppermine/issues/811) · [MasonryChoiceGameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/MasonryChoiceGameTests.java) · [server readings](observations.txt)

**Choose before the bricks leave the drawer.** Keep one consumer on hold. Release the builder to finish the path, or leave the builder paused and enable the courier for the second Project Table. The production target only controls replenishment. It gives neither recipient priority. Once the courier carries four, releasing the builder cannot redirect them. Deliver repeats and can take up to 16. Only four are available here.

## Rebuild the street

These are staged, isolated NeoForge GameTests on [main f3739694](https://github.com/zekenaulty/Coppermine/commit/f37396946ae6c901315744702e04b8a7d7e2d61f). Both start from the same fresh setup. Use the home Project Table as the origin. Face south when placing the footpath. East is +X and south is +Z. Put everything at the table's height on a flat solid floor unless specified. Keep the street loaded. Use ordinary Survival building rights, a player in reach, and limited crafting off.

| Object | Offset (X, Z) | Setting |
| --- | --- | --- |
| Home Project Table | (0, 0) | Workshop Coordinator. Empty grid. No other orders. |
| Producing Artisan | (+1, 0) | Facing west. 256 RPM from the east. No personal target. |
| Station builder | (−1, 0) | Facing east. 256 RPM from the west. No Spring Cell. |
| Lever | (−1, −1) | Floor lever on. Only the builder reads the signal. |
| Courier Artisan | (0, +1) | Facing south with the table behind it. Fully charged Spring Cell, 24,000 DU. No shaft or engine. |
| Receiving Project Table | (0, +9) | Empty drawer, default Storage on the north face. Keep the lane from (0, +2) to (0, +8) open. |
| Personal Footpath lanterns | (+11, +1) | Anchor at paving height facing south. Extend five wide to the west and three deep. |

1. Prepare eleven fixed stone-brick pavers (separate from the 64 in the drawer), four corner oak fence posts and four lanterns on top of the posts. Clear the marked passages. Leave **four empty paving cells** at Z +2, X +7 through +10. A matching floor counts as built, even if made of another accepted material. The four gaps need air above the supporting floor. Use an issued personal sheet at the corner. This is a [personal plan](../../construction-supply.md#give-it-a-blueprint) without an inspection payout.
2. [Link the courier](../../mobile-golems.md#register-places-with-the-omni-tool) with the Omni-Tool. Press **R** on the dock and then **R** on the north face of the receiving table. Register just this one destination. Fit the charged cell. In Power and routes select **Deliver**, use **Use held item** with the 64 plain stone bricks and leave the route off. Deposit that exact stack at home. The filter costs no extra brick.
3. Add four plain stone at home. Open **Reserves**, select Stone Bricks and set **one stack**. Verify 64 on hand, 64 protected and zero spendable. Use plain paper on the idle, paused builder with **one clay brick** in the offhand. Keep the paper. The assignment must say stone brick paving. Leave construction routes and travel equipment off this worker.
4. Under [Production](../../workshop-production.md#give-the-station-an-order), save one **Keep in stock** order for **68 Stone Bricks**, recipe `minecraft:stone_bricks`. It costs four stone and 2,048 work. The separate producer pays it once. Leave the target and reserve untouched.

## Play both choices from that start

* **Path first** — Turn the builder lever off. Leave Deliver off until all four cells are filled. Then enable Deliver. The empty receiving table should stay empty.
* **Receiver first** — Leave the lever on. Enable Deliver. Once the courier departs carrying four, turn the lever off. The receiving drawer should gain four while the path remains four short. Let the courier return.

Use a fresh setup for the other trial. Both decisions use the existing controls. The fixture saves the order and chooses on the same server tick. A person can leave both consumers paused until ready. Do not assume two enabled consumers will run in priority order.

## What reached each destination

Ticks below are relative to saving the order in the focused run. The fixture checks the material counts every tick and logs transitions. For this four-for-four recipe, stone remaining + bricks in the home drawer + paid output pending + cargo + bricks at the receiver + new pavers must always equal **68**. Spendable stock is part of the home count. The eleven existing pavers never enter the sum.

| At the home table | Stone | On hand | Protected | Spendable | Paid and pending |
| --- | ---: | ---: | ---: | ---: | ---: |
| Save at tick 0 | 4 | 64 | 64 | 0 | 0 |
| Producer pays at 2 | 0 | 64 | 64 | 0 | 4 |
| Producer finishes at 10 | 0 | 68 | 64 | 4 | 0 |
| After either use | 0 | 64 | 64 | 0 | 0 |

* **Path first.** Stone bricks appeared at the four gaps one by one at ticks 15, 25, 35 and 45. The home count fell through 67, 66, 65 and 64. The personal plan cleared. The courier stayed docked at 24,000 DU, with zero cargo and an empty receiving table through tick 130.
* **Receiver first.** At tick 21 four bricks were outbound and the destination still had zero. The builder was released then. At tick 102 the receiver held four, cargo was empty and the courier was returning. Its matching walker had made a path attempt and was within 1.5 blocks of the north approach. Its feet were in block (0, 0, +7), beside the approach at (0, 0, +8) relative to home. It redocked at tick 140. All four gaps remained and the builder kept the active personal order through tick 225.

In both trials the producer completed one batch. Neither consumer crafted a second batch. Both consumers were enabled for the last 85 ticks. The reserve stayed at one stack, paper and clay brick stayed with the player, and no paid work or cargo remained.

### What stops the next load

The standing order still wants 68. The producer reports **Supply 4 × Stone to workshop stock**. The builder with four gaps reports an existing order for Stone Bricks. The courier says **Waiting · no registered port has the requested supply or space** even with the receiving drawer empty. The local drawer has zero spendable bricks. Show that count before suggesting a port change.

To fund the waiting job, hold the other consumer and supply four more stone. Another four would be needed to refill to 68 after both jobs spend their batches. This is recipe arithmetic. The trials end before resupply.

The measured round trip used 238 DU (24,000 → 23,838 on receipt → 23,762 docked). The [departure check](../../../coppermine/src/main/java/dev/zythis/coppermine/GolemMobility.java) requires 512 + 160 × 8 = 1,792 DU for this dock-to-table distance. That threshold covers the return and is separate from the measured cost.

## Run the fixture

The tested Java revision is [fc36bb53](https://github.com/zekenaulty/Coppermine/commit/fc36bb53319be6392efb10a13246e912d22ab2d2). Run in a fresh disposable checkout with Java 21 and the [repository development prerequisites](../../handoff/engineering.md). These commands assume a warmed dependency cache. Each run needs a fresh disposable world.

```sh
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain compileJava prepareGameTestServerRun
bash gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain -PgameTests=masonry_choice runGameTestServer
```

Look for `masonry_choice:0`, `MASONRY_811` and the required test count. The new holder contributes **two required tests** on `works_lot`, `paveBeforeEnablingDelivery` and `dispatchBeforeReleasingBuilder`. The focused run passed **2/2**. In another fresh world, replacing the filter with `-PgameTests=masonry_choice,construction_golem` passed **10/10** including the eight existing construction tests. Pavers appeared at ticks 12, 22, 32 and 42 on that run. Both outcomes and the reserve were unchanged. The lead owns suite integration and floors.

The harness stages a logged-in server player with build rights, a personal print and ledger, the partly built path, inventory, a charged cell, two Creative Motors, installed module and loaded stations. It repositions the player for setup. It uses the Omni-Tool link action, server menu handlers, paper assignment and lever interactions. Once the order is saved, real station ticks, construction and a pathfinding mobile golem move the goods. No test fills the receiver or places a missing paver for a worker.

For integration, register the receiver afresh on the candidate so the Omni-Tool records its identity. Compare the preview against the observed pending, in-transit and received counts before accepting its advice.

This is staged server evidence on the baseline. It does not measure earned Survival progression, client usability, unloaded travel, interruptions, contested simultaneous starts or a forecast. No inspection, XP or Builder marks were earned.
