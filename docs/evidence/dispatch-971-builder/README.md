# Builder manufacturing at the station

Directed server checks for [#781](https://github.com/zekenaulty/Coppermine/issues/781) and [#971](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8288816779). Keep this setup separate from first-time players.

## What these fixtures establish

The initial station tests began on `c64c7fed`. The placement proof below uses released `9f12edaf` and this branch. [ConstructionProductionGameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConstructionProductionGameTests.java) creates disposable powered stations in isolated test profiles. The tests supply the outstanding cell choices and a revocable check directly. They call the station again after delivery to represent another pass over the drawing. Worker selection, protected drawer stock, debits, work, output and delivery run on the game server.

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
| Partner ingredient selection | Named iron ingot before and after a plain one. In the first case, withdraw the plain ingot between the quote and the Press claim, then resupply | No payment on stale stock. Both orders produced one sheet in one Press batch. The plain ingot was spent and the original named one remained. |
| Fabrication | Named chest before three plain ones, three hoppers, two copper ingots and one furnace. Start without the kiln lesson | No debit. Once the owner had learned the plan, one Artisan batch made one Integrated Kiln. Only the named chest remained. |
| Five intermediate sheets | Ordinary Project Table with an Artisan, Press Golem, five iron ingots and two Andesite Alloy. The test presented one outstanding Whisk every ten ticks | The Press Golem ran five batches, then the Artisan ran one. One Whisk remained, with no spare sheets, ingots or alloy and no manual production order. |
| Conversion cycle | Two ingots required, one already available | The first ingot stayed intact. Adding nine nuggets allowed one batch and left two ingots. |

Before the correction, **both fresh kits stalled**. The planner selected `create:cutting/andesite_alloy` because the Artisan could see the Mechanical Saw in the live drawer, even after it was set aside in the ingredient view. The updated quote protects the saw owed to the building and uses the available crafting recipe. These checks price and pay the whole drawing's shortages before any placements. A live Builder may install parts in a different order.

The reload fixture disconnects the three creative motors and restores them three ticks after each read. Reloading just the block entities in place initially left all three at zero RPM with a valid assignment. The test also waits for actual heat because the hearth can still be cold when the shafts start turning. It checks saved state and renewed requests. The fixed Builder restart is covered separately below.

The two-lot Refinery check first failed because taking a kiln request discarded the rest of that drawing. The second Builder used its plank. The corrected request leaves the drawing available to the other Builder for the same bounded interval, subject to revalidation. The linked Sawmill check first showed both five missing and “Need 1”. The supplier now sees the remaining quantity for the part, or the missing ingredients of the contemplated recipe step.

The rotated Sawmill V drawings have 177 non-clearance, non-flowing positions. The IV to V difference by position is 11 additions, consisting of five dark oak planks, two spruce planks, one glass, one shroomlight, one Artisan Golem and one advanced compact water mill. A drawing comparison cannot determine actual replacements in a modified lot.

## Reproduce

Use an isolated development checkout with the pinned dependencies and JDK 21. The focused run was local so a station failure could be isolated ahead of the physical placement handoff.

```sh
bash gradlew --offline --no-daemon --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests runGameTestServer \
  -PgameTests=construction_manufacturing,construction_golem,construction_supply781,threelivegolemsmakediamond,brassdemandkeepswashing,brickdemandreservesrawclay,cancelledandunpoweredorders,anorderfireswholestacks,stockorderfiresonly,differentsmeltsforoneorder,ingredientmatchinghandles,stationordersplitssheet,stationandpersonalpress,personalandstationpress,largequeuesurvivesreload,aningotordercannotfund,apersonalorderborrows,anautomaticalloytarget,plank_supply,press_supply,artisan_supply
```

The earlier station-only Normal run passed 79 required tests. It included 24 manufacturing, 12 construction, seven construction supply, eight ingredient smelting, seven order or supply regressions, nine Artisan supply, five plank supply and seven press supply. Count the three-worker test once. It requests multiple successful attempts.

I repeated the 24 manufacturing checks alone with Easy, Expert and Extreme. All 24 passed on each. For those passes I started the stopped disposable GameTest world with a test-only `world/coppermine-industrial.json` containing `{"schema":1,"active":"easy","history":[]}`, substituting the selected profile ID each time. I checked the server's loaded profile in QuestBundles for each run, then restored the disposable Normal default. These runs compare the same cases under different recipe packs. They do not exhaust the different tier bills.

## From the assigned print to the receiver

[BuilderManufacturingGameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/BuilderManufacturingGameTests.java) starts with an earned Sawmill print or a staged Tier IV shell. The level lot, owner learning, motors, station, supplies, mobile battery and rotor are fixtures. The IV control commissions its initial routes, confirms Logs → Planks at the plaque and sends one oak log through both cuts. Its six planks stay in the rear barrel throughout the upgrade.

Each case uses paper once through the block interaction in reach, with no hand placements or manual production orders. The server operates the Artisan, charges, installs every missing fitting and issues the plan. The test sets the required drive speeds and checks each outstanding paste via the commissioning handlers. The new mill needs the job preview and confirmation through a reachable plaque. The upgrade retains its job and routes. The last input is one oak log. The first column of ticks ends after construction, the second when all the new boards have arrived. Times below are one Normal run at [cffcd19f](https://github.com/zekenaulty/Coppermine/commit/cffcd19fb78cceaac64b52552611399956c490a8), in server ticks from paper use. Mobile travel varies.

| Start | Worker | Station | Built | Delivered | Dials | Pastes | Rear planks |
| --- | --- | --- | ---: | ---: | ---: | ---: | --- |
| V | Fixed | Table | 1,798 | 1,956 | 2 | 10 | 0 → 6 |
| V | Fixed | Refinery | 1,798 | 1,952 | 2 | 10 | 0 → 6 |
| V | Mobile | Table | 11,796 | 11,960 | 2 | 10 | 0 → 6 |
| V | Mobile | Refinery | 11,960 | 12,114 | 2 | 10 | 0 → 6 |
| IV → V | Fixed | Table | 128 | 300 | 1 | 0 | 6 → 12 |
| IV → V | Fixed | Refinery | 164 | 320 | 1 | 0 | 6 → 12 |
| IV → V | Mobile | Table | 1,730 | 1,880 | 1 | 0 | 6 → 12 |
| IV → V | Mobile | Refinery | 1,744 | 1,900 | 1 | 0 | 6 → 12 |

* **Fresh.** The print lists 177 units. Withhold two shafts and two cogwheels. Supply two Andesite Alloy and two extra oak planks. One shaft batch yields eight. Two cogwheel batches use two of those shafts and both planks. Two shafts go into the building. Four shafts and the empty water bucket remain. In separate runs with the cogwheels supplied, one alloy and a spare or fitted Mechanical Saw let the same Builder cut the shafts in one batch. It retains its tool and installs the saw on the drawing.
* **Upgrade.** 166 positions already matched. Eleven additions, zero hand placements. Withhold five dark oak planks. Two logs make eight in two batches. Three planks remain. At the Refinery, withhold the glass too. Firing one of twelve sand leaves eleven.
* **Receiver.** Each case checks both the exact rear count and the total including the two drawers. The input barrel ends empty. This exercises local collection, separate from the optional building surplus job.

## Disposable Survival check

[Client pin a1d5bfd8](https://github.com/zekenaulty/Coppermine/commit/a1d5bfd85234af0b232f8db258df5f2fb986c3d1) before the additional cutting cases. A temporary test harness staged the earned print, anchor, supplies and powered Project Table on a clear south-facing lot. The Artisan was fixed at 64 RPM. Movement between viewpoints, external footing, the motor interruption and the one log were directed setup. The client used the ordinary controls for assignment, commissioning and choosing the job. No fixture installed any part on the target lot.

[Paper assignment](assigned.png) → [restart](reopened.png) → [ten pastes filed](filed2.png) → [plaque job](next.png) → [confirmation](confirm.png). [Server readings](readings.txt) include the assignment ID, payment, completed batches and receiver contents.

The test removed drive power at the first paid shaft. Save and Quit, close the process, then reopen the same disposable world. The same assignment and debit survived. Restoring the motor finished three batches. Set both rear drives to 64 RPM. After confirming Logs → Planks, the street barrel at 3,80,4 received one oak log. The first check still showed an empty exit. The next found six planks at 3,80,9 and neither drawer held boards. A later camera move off the supported floor killed the disposable player after the readings. No collection or independent discovery claim.

## Limits

The lower shell and earned designs are staged. These checks do not measure the cost or time to unlock them. The full restart covers the fixed Table and a paid shaft. The other persistence cases use saved block entities. Separate checks remain for the rest of the stage and refit matrix, combined drive selection and independent player discovery.
