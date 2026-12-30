# One ledger from a Tier III Pressing House

[Focused test](java/dev/zythis/coppermine/BarrelLedger810.java) · [observed transitions](run.txt) · [Tier III coordinates](../../workshop-tiers.md#start-at-the-door)

On #850 `a67f864b64d025d69ef5fa7513ce1c9c33f248a8` the existing barrel and the Artisan's diagonal reach suffice. From the street looking in, keep the entry at right 2 clear. On a level apron place the Project Table at (−1,1,−1) and Artisan at (0,1,−1). From the left crouch-place an Advanced Compact Water Mill above the table, shaft to the right. From the right crouch-place a Vertical Gearbox against it above the worker. Set 64 RPM. Aim low for the table. Access both barrels and the outlet from the right 2 aisle.

After the copper trial, empty the line. Replace Copper Sheet with Brass Sheet in the outlet's only populated ghost slot. Both Precision Funnels use First match, one per turn, Always, no stock cap. The inlet stays empty of samples. Give the drawer one each of Precision Mechanism, Book and Electron Tube, set a personal Craft 1 Order Ledger and put two Brass Ingots together in the rear supply barrel. Restore Copper Sheet for a later trial.

## Reproduce

Use this **evidence branch** in a new isolated checkout with JDK 21, the offline Gradle and pinned mod caches, and disposable QA authorization. Run `python3 -B docs/evidence/pressing-house-barrel-810/replay.py`. The [runner](replay.py) allocates a fresh directory. The [opt-in Gradle script](probe.gradle) adds just this fixture to the test build, skips quest compilation and filters to one GameTest. Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10. The excerpt includes the fresh server properties and offline key lookup diagnostics, one test and orderly shutdown. No tickets or commands move the goods.

- Staged the tier 3 automatic plan in a fresh north-facing works_lot with level approach, using [the existing port fixture](../../../coppermine/src/testmod/java/dev/zythis/coppermine/WorkshopPortsGameTests.java) as the construction model. Placed source water after the dams. The wheel supplied the press at 8 RPM. Ran the actual [copper trial checks](../../../coppermine/src/main/java/dev/zythis/coppermine/WorkshopTrial.java), including arm, intake, pressing, delivery, remaining and clear. The first synthetic viewer took the copper sheet away through the barrel menu. No claim about construction costs, book Finish, rewards or progression.
- A second synthetic viewer placed the four supplied parts with crouched block interactions. Aiming at the center from one block away failed a reach check in setup. A low target worked with the mill overhead. Checked two blocks of headroom and a floor from depth −2 to 4 along right 2, ray hits, server menus and the 64 RPM selection. Positions were staged, walking was not tested. The outlet menu received the [normal server ghost payload](../../../coppermine/src/main/java/dev/zythis/coppermine/PrecisionGhostPayload.java) with a synchronous test context. The [JEI path](../../../coppermine/src/main/java/dev/zythis/coppermine/compat/PrecisionJEI.java) was source-checked only.
- A strict preflight caught a nonempty installer inventory. On the recorded run the installer held three Andesite, origin unverified. No credit for it. A fresh empty ordering viewer, separate from both earlier inventories, fed the real barrel menu. Only the three other drawer ingredients, target and personal order were staged. No spare brass, sheets or ledger, conduit, second filter or machine-to-machine hand transfer. The [accepted pickup](../../../coppermine/src/main/java/dev/zythis/coppermine/AbstractMechanicalGolemEntity.java#L785-L792) must name the exact item, block and position for each increase in fetched count.

## Observed GameTest ticks

| Tick | What moved |
| --- | --- |
| 60–61, 204 | At 60 the wheel had not started. The bounded readiness check passed at 61. One copper trial delivered at 204. |
| 264, 268, 276 | One menu transfer of two Brass Ingots. First on Depot, second still in supply. Then supply empty, second held in the inlet. |
| 440, 444, 445 | First Brass Sheet on Depot, then in the front barrel. The inlet released the second ingot to the Depot. Pickup 1 from barrel (1,1,0) left one sheet and all three other inputs waiting. |
| 683, 684, 685 | Second Brass Sheet on Depot, in front barrel, then pickup 2 from that same barrel. Two sheets in drawer. |
| 686, 718, 838 | One debit into pending work. One ledger, still one 120 ticks later. Both barrels, buffers and all Depot slots empty. No spare inputs, pending units or drops. Copper Sheet restored, fresh trial readiness passed. |

The only storage or conveyor in reach was the collection barrel. Each sampled tick checks raw plus finished plus spent units, buffers, drawer, pending work, power and drops. The output buffer sampled zero throughout. A barrel can empty before the next visible frame. Tick values and running-with-raw samples include return strokes and depend on pulse alignment. This proves the stated route for one loaded job. No claim about throughput, unloaded work, competing storage, discovery or other orientations.
