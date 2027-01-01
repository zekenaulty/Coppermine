# Builder manufacturing at the station

Directed server checks for [#781](https://github.com/zekenaulty/Coppermine/issues/781) and [#971](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8288816779). Keep this setup separate from first-time players.

## What these fixtures establish

Start with main `c64c7fed` and this branch. [ConstructionProductionGameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConstructionProductionGameTests.java) creates disposable powered stations in isolated test profiles. The tests supply the outstanding cell choices and a revocable check directly. They call the station again after delivery to represent another pass over the drawing. Worker selection, protected drawer stock, debits, work, output and delivery run on the game server.

| Check | Staged | Observed |
| --- | --- | --- |
| Manual control | Advanced Refinery, Coordinator, Artisan and one #165 request through the server handler | The finite order cleared on delivery. Two batches spent two Andesite Alloy and one oak plank. One cogwheel and seven shafts remained. |
| Same bill at each station | Project Table without a Coordinator, then an Advanced Refinery with one. Each had an Artisan, the same inputs and one outstanding cogwheel | The first debit produced eight shafts. The second used one shaft and the plank. Each drawer ended with seven shafts and one cogwheel. No manual queue entry. |
| Fresh Sawmill V at both stations | Exact 177-position bill without its two shafts and two cogwheels. Add two Andesite Alloy and two oak planks. The drawings faced north and east respectively. | Each Artisan paid three batches and returned six shafts and two cogwheels. The two cogs used two of the eight shafts. Two of the six remaining shafts belong to the bill, leaving four spare. Every other required count matched, including the saw and the structural planks. No queue entry. |
| IV to V at both stations | Eleven additions without five dark oak planks. Add two dark oak logs. Replace the glass with one sand on the Refinery. Drawings faced south and west respectively. | Each Artisan made eight planks in two batches, three more than the bill. The Refinery also fired the sand into the one glass. All other counts matched. No queue entry. |
| Saw selection | The only Mechanical Saw belongs to the building. One Andesite Alloy, then add a spare saw and then move the spare into the tool slot | The first quote asked for a separate saw. Both spare and fitted saw quotes allowed cutting. This check stops before charging for the cut. |
| Upgrade boards | Five dark oak planks required, five oak planks on hand. Supply one dark oak log, then a second after the shortage | The shortage dropped to one after the first batch. Eight dark oak planks were in the drawer before placement. All five oak planks remained. |
| Upgrade glass | Working Refinery and 12 sand. Continuous saved on the Artisan | Withdrawing consent before the charge kept all 12 sand. The renewed drawing paid for one glass and left 11 sand. The unbounded control had consumed all 12. |
| Kiln conditions | Powered Builder, two sand and a request for one glass. Start with no Refinery drive, two 999 mB reservoirs and no hearth. Restore the drive, add 1 mB of water, add 1 mB of lava, then replace the hearth | The request named the shaft, water, lava and heat in turn. Neither sand block was spent while firing was blocked. After recovery the drawer held one glass and one sand. |
| Reload before and after charging | One Refinery, an Artisan and a Press Golem. Two sand, two iron ingots and a request for one glass and one iron sheet. Save and read all three block entities before and after each debit | Unpaid requests spent nothing after reload. Renewing each request billed once. The kiln retained its charged sand across the reload. The paid sheet counted once across the station and Press Golem. Final drawer held one sand, one iron ingot, one glass and one sheet. No manual production order. |
| Press partner | Three iron ingots and one sheet needed. Revoke before payment, supply a sheet by hand on retry, then remove it and request again | The first two cases spent nothing. The Press Golem paid once. Revoking the request after payment still left one sheet and two ingots. |
| Existing order | A single finite sheet order and five iron ingots. Pause, check the drawing, then resume | The paused row stayed paused. One Press Golem completed the same row. One sheet and four ingots remained. |
| Two lots | The first owner needed the last oak plank. Another had a cogwheel to make. Test on a Project Table and on a Refinery where the first lot also requested glass | The second Artisan waited. After the test withdrew the first request’s authorization, the second owner lost build access and spent nothing. Restoring access allowed one cogwheel for one plank and one shaft. The uncharged firing left the sand in the drawer. |
| Linked Sawmill | A local saw, two Precision Funnels, one conduit into a powered Project Table and an Artisan. Pause the feed with one stripped dark oak log in the input barrel. Leave two dark oak logs in the table. Present five missing dark oak planks | The status read “To drawer · Need 5 Dark Oak Planks · Feed funnel paused”. On resuming, the saw supplied six planks. Both local logs remained and the Artisan ran zero batches. A separate slab quote correctly waited for three planks with the feed still paused. |
| Delayed alternative | One Artisan paid for dark oak planks. A second could use spruce or dark oak. Save and read the first worker, fill the drawer, then free a slot | The pending four counted while absent. The full drawer delayed delivery. Four arrived once. The spruce log remained. A separate exact spruce quote still needed spruce. |
| Partner ingredient selection | A named iron ingot in front of a plain one | The planner refused the debit that would take the named ingot. Removing it made the same recipe eligible. |
| Five intermediate sheets | Ordinary Project Table with an Artisan, Press Golem, five iron ingots and two Andesite Alloy. The test presented one outstanding Whisk every ten ticks | The Press Golem ran five batches, then the Artisan ran one. One Whisk remained, with no spare sheets, ingots or alloy and no manual production order. |
| Conversion cycle | Two ingots required, one already available | The first ingot stayed intact. Adding nine nuggets allowed one batch and left two ingots. |

Before the correction, **both fresh kits stalled**. The planner selected `create:cutting/andesite_alloy` because the Artisan could see the Mechanical Saw in the live drawer, even after it was set aside in the ingredient view. The updated quote protects the saw owed to the building and uses the available crafting recipe. These checks price and pay the whole drawing's shortages before any placements. A live Builder may install parts in a different order.

The reload fixture disconnects the three creative motors and restores them three ticks after each read. Reloading just the block entities in place initially left all three at zero RPM with a valid assignment. The test also waits for actual heat because the hearth can still be cold when the shafts start turning. It checks saved state and renewed requests. A full world restart remains open.

The two-lot Refinery check first failed because taking a kiln request discarded the rest of that drawing. The second Builder used its plank. The corrected request leaves the drawing available to the other Builder for the same bounded interval, subject to revalidation. The linked Sawmill check first showed both five missing and “Need 1”. The supplier now sees the remaining quantity for the part, or the missing ingredients of the contemplated recipe step.

The rotated Sawmill V drawings have 177 non-clearance, non-flowing positions. The IV to V difference by position is 11 additions, consisting of five dark oak planks, two spruce planks, one glass, one shroomlight, one Artisan Golem and one advanced compact water mill. A drawing comparison cannot determine actual replacements in a modified lot.

## Reproduce

Use an isolated development checkout with the pinned dependencies and JDK 21. The focused run was local so a station failure could be isolated ahead of the physical placement handoff.

```sh
bash gradlew --offline --no-daemon --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests runGameTestServer \
  -PgameTests=construction_manufacturing,construction_golem,construction_supply781,threelivegolemsmakediamond,brassdemandkeepswashing,brickdemandreservesrawclay,cancelledandunpoweredorders,anorderfireswholestacks,stockorderfiresonly,differentsmeltsforoneorder,ingredientmatchinghandles,stationordersplitssheet,stationandpersonalpress,personalandstationpress,largequeuesurvivesreload,aningotordercannotfund,apersonalorderborrows,anautomaticalloytarget,plank_supply,press_supply,artisan_supply
```

The Normal run passed 79 required tests. It included 24 manufacturing, 12 construction, seven construction supply, eight ingredient smelting, seven order or supply regressions, nine Artisan supply, five plank supply and seven press supply. Count the three-worker test once. It requests multiple successful attempts.

I repeated the 24 manufacturing checks alone with Easy, Expert and Extreme. All 24 passed on each. For those passes I started the stopped disposable GameTest world with a test-only `world/coppermine-industrial.json` containing `{"schema":1,"active":"easy","history":[]}`, substituting the selected profile ID each time. I checked the server's loaded profile in QuestBundles for each run, then restored the disposable Normal default. These runs compare the same cases under different recipe packs. They do not exhaust the different tier bills.

## Placement handoff

Use the validated workshop shortage after the mobile worker has returned. Match choices against both spendable items and incoming plain items. Keep an explicit finish, selected equipment, cover, drive and undecided Depot or Basin choice authoritative. Recheck the same assignment, installation, loaded cells and owner access at the point a partner or kiln can spend. A request may expire without payment. Once paid, the worker or kiln owns the product until delivery.

For each station and movement mode, keep the complete-kit control and run these shortages separately.

* For a fresh Sawmill V, remove the two cogwheels and two installed shafts from the starting kit. Supply the inputs for one shaft batch and two cogwheels in addition to every part still due. Account for eight shafts made, two installed and two used in cogwheels, leaving four. Track the returned bucket separately.
* For a working IV, withhold all five dark oak planks and supply two logs. Check the original fixtures in place and account for the three spare planks after installation. On the powered Refinery also try replacing the glass with sand.

Use one assignment and no calls from the test to the manufacturing method. Log orders, manual and automatic placements, commissioning steps, paid stock, work time and outputs independently. Verify the first log's receiver before checking a second log after restart. These are planned checks.

## Still to verify

An actual anchored job must identify the shortage and resume after each delivery on its own. These counts do not measure a player assigning through the controls, elapsed construction time, hand placements, mobile travel, commissioning actions, finished fittings or a log reaching the correct receiver. Full builds on each profile and coverage of other families, upgrades and refits remain separate obligations.
