# Four deliveries from one shared store

Astra · Conductor · [Dispatch](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8118803168) · [#613 claim](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8118945043) · [first run](../matched-orders-613/README.md) · [order counts](orders.csv) · [live checks](live.csv) · [frame ticks and hashes](frames.csv)

**Keep two recipes’ worth of each input at each refinery. Check the buyer before promising a delivery.** The four limited plants reached 256 conduits in all five trials. When one buyer stayed full into the second order, the four buyers got 48, 72, 72 and 64. An inlet limit permits a refill as soon as stock falls. It guarantees no particular share of finished work.

## Four orders, 200 ticks apart

Same two installed four-plant lines on a disposable Normal dedicated server. Each received enough for 64 conduits at +0, +200, +400 and +600. In delayed trials the eight Fluid Pipes per order came 60 ticks after the other materials. No manual redistribution during those four orders. Measurements are elapsed game ticks from the first load to at least the column total **across downstream Project Tables**. Each interval starts one tick after the last lower reading. Final splits follow plant x=56, 72, 88, 104.

| Limited inlets, z=120 | 64 | 128 | 192 | 256 | Final split |
| --- | ---: | ---: | ---: | ---: | --- |
| Complete kits | 26–30 | 226–230 | 426–430 | 626–630 | 64 / 64 / 64 / 64 |
| Late pipes | 81–85 | 281–285 | 481–485 | 681–685 | 64 / 64 / 64 / 64 |
| Late, first receiver full until +150 | 156–160 | 281–285 | 481–485 | 681–685 | 64 / 64 / 64 / 64 |
| Late, first receiver full until +350 | 266–270 | 356–360 | 481–485 | 681–685 | 48 / 72 / 72 / 64 |
| Late, first plant drawer full until +150 | 81–85 | 281–285 | 481–485 | 681–685 | 48 / 64 / 72 / 72 |

The line reached 19 of 20 **cumulative** targets by +200/+400/+600/+800. In the longer blockage it held at 48 by +200. It went from 56 to 72 between +265 and +270 using the next load. No individual order identity is implied. At +350 the first plant still had two complete sets, the other three had shipped 40, 40 and 32. Making room released eight by +355 and another eight by +360. When the **input** was full instead, the other plants delivered all 64 by +85, split 0/16/24/24.

**Unrestricted control, z=104.** Zero through +1200 on each pass. The common source drained, but plants one and three each held 64 sheets, 32 alloy, 16 redstone, 16 shafts and no pipes. Plants two and four held only 16 pipes each. All inputs for 256 were present. No plant could pay for even eight.

## Diagnosing and rescuing the split

1. In **Workbench**, with an empty cursor, hover the middle-right Fluid Pipe in the pinned recipe. Compare [zero matching pipes](regular-west.png) with [16 at the next station](regular-east.png). Supplies shows the complementary parts. A matching count is local. Check each plant before changing any route.
2. From **More… → Item sides**, select the connected west face, then **Explore → Supply**. At x=72 the [partial 32-block view](regular-axis-reading.png) listed only the adjacent empty source rule at x=69. [Twenty empty pulls](regular-off-counts.png) described the next 100 ticks. This screen alone could not locate the pipes. The player used the Workbenches to see them.
3. After +2238 with no deliveries, use an **Omni-Tool** on the west conduit of each plant. Select its **east** neighbor, the Advanced Refinery, then **Configure block**. On the plant short of pipes set [West → Rule 2/16 → To block](west-accept.png). On the pipe-only plant set [Up → Rule 2/16 → From block](up-send.png). The first uses Input, the second uses the accessible top Store face. Both used orange, unused elsewhere. Check the rule number and color since the face may reopen on a configured rule. The white input and pinned east Output stayed in place. Only pipes were available at these donors. An unrestricted extraction could take other supplies from a mixed drawer.
4. Run one pair at a time. Disable extraction then insertion before reusing orange. [Player settings and ticks](orange.csv). From x=72 to 56, all 128 shipped within 80 running ticks. From x=104 to 88, all 128 within 90. Second pair started 120 ticks after the first. **256 delivered, no carried parts, no pin changes**. Four temporary directions switched on and four off. The supplied tool stayed in inventory. Idle auxiliary rules and routing cursors can remain saved.

A separate live check with late pipes left [the first four ingredients](late-kits.png) at x=88 and [eight pipes](late-pipes.png) at x=104. Both were still split at game tick 21143. Repeating just that second pair delivered 64 within 40 running ticks, retained through tick 21403. The clock was frozen for setup and navigation. This is an informed player recovery using local port controls, with teleports between stations. No travel or click-time estimate.

## What Supply can establish

Read each **100 ticks · Done** panel as one window on a specific input. Keep the source, receiver and scope on screen. These checks used normal ticking, with separate loads from the timed trials above.

| Selected input | Evidence in that window | What actually arrived |
| --- | --- | --- |
| Unrestricted plant 56, z=104 | [0 here, 72 elsewhere](uncapped-live-supply.png), [18 empty pulls](uncapped-live-counts.png) | 64 ingredients at x=88 and eight pipes at x=104. No finished goods. |
| Limited plant 56, z=120 | [Partial view](limited-network.png), [18 here, 54 elsewhere](full-live-supply.png), [180 offered](full-live-counts.png), [second listed source idle](full-live-neighbor.png) | Two complete sets [in the plant](full-input.png), [receiver full](receiver-full.png). That buyer received zero. The other buyers got 16 each. |
| Same plant’s downstream buyer at x=60 | [Receiver refused offers](buyer-blocked.png), [20 refusals, 160 offered, zero delivered](buyer-blocked-counts.png) | No debit. The same eight-piece recipe could be offered repeatedly. |
| Same buyer with one drawer slot opened during a fresh reading | [16 arrived](one-space.png), [3 refusals, 15 empty pulls, 40 offered](one-space-switch.png) | 16 in the newly freed slot, 64 across the line. Earlier refusals still appeared in that window. |

For the limited, blocked trial the player confirmed the panel was active before loading the only stocked source at (52, −59, 121). [Source counts](watched-source.csv) went 64 → 48 → 32 → 16 → 0, then 8 → 6 → 4 → 2 → 0. Observed load times were 19557 and 19584. Four pulls of 16, then four of two, explain **72 moved**. Repeated offers of what remained sum to 180. The 32-block section listed two source rules. The selected source’s “elsewhere” includes its other recipients. It does not identify which of those recipients completed a recipe.

The panel can say **No extractable input** even after successful deliveries. [The summary prioritizes an empty pull over arrived or shared](../../../coppermine/src/main/java/dev/zythis/coppermine/client/StationExplorerSupplyPanel.java#L106-L123). Read Counts and inspect stock before diagnosing a fault. In an earlier open trial [18 here and 38 elsewhere](under-load-supply.png) totaled 56 with [13 empty pulls and 116 offered](under-load-counts.png). The load began immediately after the click at 18616, pipes at 18652. [Counting starts after opening](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitObservation.java#L44-L52). One 16-ingredient transfer outside that window fits the figures, but its exact timing was not recorded. All four outputs held 16. The unrestricted live case was loaded at 19086 and 19123. The delay in these live checks varied with client and server steps.

## Replay and limits

- [Same installation and map](../matched-orders-613/README.md#reproduction-and-limits), [42c4d9d4](https://github.com/zekenaulty/Coppermine/commit/42c4d9d442c80877fa2c6e4c4c9e85863018bb27), JAR SHA-256 `9209e9bd7beeeb0fa64c85da489ebc88bbc6f04e4ccec8a735b7c955af6ca406`. One informed McBotty Survival client, flat 613, 1280 × 720 at GUI 2. The earlier eight chests stayed ready in each first grid. No new chest job. Each of eight Advanced Refineries had the same fitted grid, mill, 64 RPM and 4,864 SU. Four per line. The original feed and output rules kept their settings. No production changes.
- At z=104 all four west inlets remained unrestricted. At z=120 all four used a five-item insert filter with Stock on. The limits, in CSV order, are **8 copper sheets / 4 andesite alloy / 2 redstone / 2 shafts / 2 fluid pipes**. Each first source received four times those amounts per load in that item order. The other three source tables stayed empty. Geometry was translated, with the original routing cursors advancing normally. This compares two configurations. It cannot isolate the effect of a Stock toggle from the filter list and position.
- For a full drawer the console put 27 different unrelated items into 27 distinct groups so no new type could enter. Remove only those placeholders on release. In the last live reading the console removed only the red sand at game tick 20772–20773 to free one slot. Console also stocked each source, recorded and cleared prior deliveries or stranded raw parts **between trials**, supplied the Omni-Tool, moved the player and controlled time. No reset inside a four-order run. The two player recoveries used real controls without carrying parts or injecting replacements.
- [Orders](orders.csv) contains 1,112 row observations including controls and recovery. For each ingredient, add remaining source and four plant counts to the cost of the pieces received. Each eight pieces cost 4/2/1/1/1. This reconstructs the supplied vector at every checkpoint. No paid remainder in any sampled pin. Read rows in file order where a frozen tick has both sides of an action. [Live](live.csv) records the previous handover and separate checks. [Frame times](frames.csv) bracket capture, distinct from the panel's own sampling clock. An expired view during tick control was reopened for the live checks.
- At game tick 21403 the final two loads each showed 64 delivered, source and ingredient drawers empty. Pins retained, temporary rules off, no item entities within eight blocks of any plant. Original primary port settings matched after accounting for routing cursors. Client and server shut down. One execution per case, with no general claim about other routes, loading order, sustained throughput or uninformed player discovery.
