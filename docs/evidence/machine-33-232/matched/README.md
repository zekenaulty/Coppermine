# Machine 33 with the same copper budget

[Question](https://github.com/zekenaulty/Coppermine/issues/232#issuecomment-8100348575) · [Test demand declared before the run](https://github.com/zekenaulty/Coppermine/issues/232#issuecomment-8143640647) · [Ledger and controls](ledger.json) · [Stopped world](world.json)

**One channel correction restored delivery. The fastest ordinary pull then delivered 20 of the requested 24 stacks in 100 game ticks.** The target of 1,536 copper is a test requirement. The chest accepts stock without consuming it. This measures transfer capacity for that order and this one physical arm.

| Selected buyer, 100 ticks each | Pulls | No route | Offered | Tried here | Here | Elsewhere | Full pulls |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| [Light blue](mismatch.png) · [counts](mismatch-counts.png) | 20 | 20 | 1,280 | 0 | 0 | 0 | 0/20 |
| [Yellow](limit.png) · [counts](limit-counts.png) | 20 | 0 | 1,280 | 1,280 | 1,280 | 0 | 20/20 |

Both readings had one listed source. No refusals, exclusions, signal blocks, unavailable or empty readings, or deferrals. In the first reading, the same stock could be offered repeatedly. The north arm offered yellow while the chosen rule accepted light blue. **Channel mismatch** fits both settings and counts. After one Apply, **Extraction budget spent** fits 20 full pulls with no diversion. The remaining shortfall was 256. Its cause here is the [ordinary allowance](../../../conduits.md#sharing-an-extraction-arm) of 64 per five ticks, with backlog, matching demand and receiver room independently checked.

## Inventory cross-check

| Server tick | North stock | South stock | Event |
| ---: | ---: | ---: | --- |
| 1849–1850 | 3,200 | 0 | Before opening the station |
| 2168 | 3,200 | 0 | After mismatch reading |
| 2288 and 2528–2529 | 3,200 | 0 | Preview and final pre-Apply check |
| 2549 | 3,008 | 192 | Three stacks moved before the second reading |
| 2698 | 1,088 | 2,112 | After the second reading, 1,344 places still free |
| 3023 and cold save | 0 | 3,200 | All 50 stacks at the selected buyer |

[Supply](../../conduit-observation-638/README.md) observes the next 100 complete ticks. The first reading opened between 2013 and 2034 and the second between 2549 and 2568. These are bounds from the click and visible source list. Both windows fit within the inventory samples. At this conduit, [game time plus packed position](https://github.com/zekenaulty/Coppermine/blob/56e08900f3fded630d75123a1a8d1ae7bbd13421/coppermine/src/main/java/dev/zythis/coppermine/CopperlineConduitEntity.java#L476-L492) modulo five is zero for ticks ending in 2 or 7. Each four-chest read stayed between pulls. From 2549 to 2698 there were 30 opportunities. The source lost exactly 1,920 and the receiver gained exactly 1,920. This is 30 times the [maximum batch](https://github.com/zekenaulty/Coppermine/blob/56e08900f3fded630d75123a1a8d1ae7bbd13421/coppermine/src/main/java/dev/zythis/coppermine/ConduitPort.java#L136-L143). The 100-tick panel describes 20 of these pulls. Do not add the two totals.

The two halves of the stopped receiver held 1,472 and 1,728. Both source halves were empty. The station, player inventory and nearby loose items were checked for stray copper before and after the observations and at drain. The insert filter's sample is configuration. Only the buyer's insertion channel changed, from 3 to 4. The two primary ports, priority 7, target up, extraction channel 11, speeds, exit rule and copper filter stayed fixed.

## How to read the other cases

[Finding order](https://github.com/zekenaulty/Coppermine/blob/56e08900f3fded630d75123a1a8d1ae7bbd13421/coppermine/src/main/java/dev/zythis/coppermine/StationExplorerSupply.java#L61-L81) picks a single headline. Read Counts and check the intended product at both ends. The following cases reuse prior builds and controls.

| Evidence | What it supports |
| --- | --- |
| [Receiver refused](../../explorer-clipboard-232/unload/README.md#read-delivery-at-the-buyer) | Five copper refusals and five iron exclusions coexisted. Freeing one slot let 12 copper settle once. A filter headline can remain after a successful delivery. |
| [Excluded, signal blocked or empty](../supply.md#additional-in-world-controls) | A filter can prevent an attempt. A signal can prevent the pull itself. A source with no extractable stock on that face can still contain inaccessible stock. |
| [Deferred](../supply.md#paired-check-after-the-scheduler-repair) | Five skipped checks on a duplicate pull gave zero allowance and zero offers. A skipped turn says nothing about room, route or stock. |
| [Competing demand](../supply/compCounts-3.png) | An earlier higher-priority receiver took all 20 in the window, with 101 places free at the selected barrel. The longer interval moved 104 west. This demonstrates diversion. Multiple conditions differed from this chest trial. |
| [Unknown coverage](../supply.md#replacing-a-source-outside-the-visible-page) | The panel marks continued pages partial. Losing a source invalidated both reports. A missing, expired, untracked or unsampled source cannot justify a shortage diagnosis. |

[#638 sharing](../../conduit-schedule-638/README.md) limits an arm across colors. In the [separate refinery experiment](../../conduit-refinery-638/README.md), raising a simulated allowance eightfold with one pass left one preloaded plant at 256 per 20 ticks. [#641 station trials](../../station-upgrades-641/README.md) checked custody with empty barrels. [Installation qualification](https://github.com/zekenaulty/Coppermine/issues/641#issuecomment-8142779082) also distinguishes an unknown signal before polling. These records do not establish a benefit from installing hardware. No purchase or upgrade was attempted.

## Repeat

Use [main at 56e08900](https://github.com/zekenaulty/Coppermine/commit/56e08900f3fded630d75123a1a8d1ae7bbd13421), McBotty play JAR SHA-256 `1454b33b4744bf91b37f684148bf78da30ec2c60f0d3582cdf15d7353d4e6743`. Use one English non-operator Survival client at GUI 3, 960 × 720, fresh flat dedicated world, seed 232, Peaceful, normal industry, spawn radius 0, simulation and view distance 3. Use an empty hand. The earlier [two-client walkthrough](../supply.md) covers GUI 2, revocation, reload and competing viewers.

1. Build the [machine 33 U](../README.md#reproduce) with two changes before seeding. For each barrel at z=35 and z=37 place a north-facing double chest instead, left at x=39 and right at x=40, y=−59. Keep the conduit contacts at x=40. Set `Speed:7b` on the north extraction port alongside `RoundRobin:0b`. Leave the south rules intact.
2. Skip the original item commands. Put 64 copper ingots in slots 0 through 24 of **each** source half, 3,200 total. Leave both receiver halves empty. Never restock during the comparison.
3. From (40.5, −59, 43.5), facing north, pitch 22°, choose More… → Item sides → Right E → Explore. On the [32-block view](first.png) choose Follow, wrap left to the chest at (40, −59, 37) and advance to [Rule 4](receiver.png), second of three entries. Choose Supply. Wait for **100 ticks · Done** and capture Summary and Counts.
4. Return to Settings. Choose Edit and the right-side + for [To yellow](proposal.png). Verify no stock moved. Apply once. Sample both chests promptly, start a fresh Supply reading and sample again as soon as it completes. Check [the saved selection](yellow.png) and both halves at drain. Compare server ticks independently from client frame timing.
