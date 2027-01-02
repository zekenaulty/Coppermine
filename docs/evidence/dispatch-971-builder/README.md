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
| Fabrication | A named chest ahead of the full plain Integrated Kiln bill for the active profile. Start without the kiln lesson | No debit. Once the owner had learned the plan, one Artisan batch made one Integrated Kiln. Only the named chest remained. |
| Five intermediate sheets | Ordinary Project Table with an Artisan, Press Golem, one named and four plain ingots and two Andesite Alloy. Request a Whisk, then add one plain ingot after sheet four | The worker named the plain ingot and Iron Sheet without revealing the custom name. Five Press batches and one Artisan batch left one Whisk and the original named ingot, with no spare sheets or alloy and no manual order. |
| Builder Press on and between refill ticks | Empty Press, adjacent Create tank with 500 mB lava, one Netherrack needed, four cobblestone and one redstone. Revoke authorization before the first claim. On retry withdraw the fluid before the claim. Restore it, then revoke after payment | Both unpaid cases kept the items and basin unchanged. The original off-boundary run stalled on claims at ticks 113, 123 and 133 while the aligned control passed. With claim-time refill, one batch at phase 0 and one at phase 3 each used 250 mB lava and all five items. Both delivered four Netherrack after withdrawal of authorization. The source retained 250 mB and the basin was empty. |
| Conversion cycle | Two ingots required, one already available | The first ingot stayed intact. Adding nine nuggets allowed one batch and left two ingots. |

Before the correction, **both fresh kits stalled**. The planner selected `create:cutting/andesite_alloy` because the Artisan could see the Mechanical Saw in the live drawer, even after it was set aside in the ingredient view. The updated quote protects the saw owed to the building and uses the available crafting recipe. These checks price and pay the whole drawing's shortages before any placements. A live Builder may install parts in a different order.

The reload fixture disconnects the three creative motors and restores them three ticks after each read. Reloading just the block entities in place initially left all three at zero RPM with a valid assignment. The test also waits for actual heat because the hearth can still be cold when the shafts start turning. It checks saved state and renewed requests. The fixed Builder restart is covered separately below.

The two-lot Refinery check first failed because taking a kiln request discarded the rest of that drawing. The second Builder used its plank. The corrected request leaves the drawing available to the other Builder for the same bounded interval, subject to revalidation. The linked Sawmill check first showed both five missing and “Need 1”. The supplier now sees the remaining quantity for the part, or the missing ingredients of the contemplated recipe step.

The rotated Sawmill V drawings have 177 non-clearance, non-flowing positions. The IV to V difference by position is 11 additions, consisting of five dark oak planks, two spruce planks, one glass, one shroomlight, one Artisan Golem and one advanced compact water mill. A drawing comparison cannot determine actual replacements in a modified lot.

## Material selection and recovery

* **Personalized ingredients.** The player can leave a named ingot before or after a plain one. The worker binds the actual spendable ingredient and checks it again at payment. Only plain ingredients count. A press that lost the plain ingot after the quote waited and made one sheet on resupply. The named ingot stayed untouched.
* **Kiln.** The first Easy check incorrectly expected the Normal payment. The new assertion checks two plain chests and one hopper on Easy, three of each otherwise, and one furnace on every profile. The remaining two inputs are copper ingots on Easy and Normal, a pressure frame and thermal regulator on Expert, and a frame bank and regulator bank on Extreme. The lesson check precedes payment. The named chest stays.
* **Water mill.** For a Sawmill IV to V, replace one Advanced Compact Water Mill in the drawer with four Compact Water Mills, four Gearboxes and one water bucket. With Geared knowledge staged, the sole Artisan paid once. One empty bucket remained while the mill was pending and after placement. The old fixtures survived. This check uses the standard upgrade. Deep owns selected swaps.
* **Trim.** An unselected stone finish could cause the Builder to keep ordering bricks. The Wash V upgrade now uses four shards for the last prismarine. The mobile Mixing IV worker previously placed three of four pieces, then could not fly home. It now supplies the short course before departure.
* **Waxed Cut Copper.** Both modes charged four waxed blocks, fitted one cut piece and left three. With three blocks plus cut copper and honeycomb, only the latter two paid. With three alone the Artisan named the missing block, spent nothing, then resumed on the fourth. Both direct and resupplied builds registered IV after commissioning. This ranks on-hand ingredients for the Builder. All ordinary order preferences and the search limits stay in force.

## Reproduce

Use a disposable development checkout with the pinned dependencies and JDK 21. These focused local checks isolate assignment, payment and placement while other changes wait for the shared integration window.

```sh
bash gradlew --offline --no-daemon --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests runGameTestServer \
  -PgameTests=construction_manufacturing,builder_manufacturing,workshop_builder,construction_golem,construction_supply781,threelivegolemsmakediamond,brassdemandkeepswashing,brickdemandreservesrawclay,cancelledandunpoweredorders,anorderfireswholestacks,stockorderfiresonly,differentsmeltsforoneorder,ingredientmatchinghandles,stationordersplitssheet,stationandpersonalpress,personalandstationpress,largequeuesurvivesreload,aningotordercannotfund,apersonalorderborrows,anautomaticalloytarget,plank_supply,press_supply,artisan_supply
```

The first Normal run passed 129 required tests, including 26 station and 30 Builder checks. The [refill review](https://github.com/zekenaulty/Coppermine/pull/999#discussion_r5120242107) added the two Press cases above, bringing the same selection to 131. All 131 passed with the correction. The other 73 cover workshop installation, ordinary construction, paving, ingredient smelting and station supplies. Count the three-worker test once even when it requires multiple attempts.

The manufacturing batches passed 58/58 each on Easy, Expert and Extreme with the two refill regressions. On Normal, the first corrected claims arrived at ticks 1,220 and 1,233 in the combined run. The corresponding pairs were 80 and 93 on Easy, 80 and 103 on Expert, 80 and 83 on Extreme. For those runs the stopped disposable GameTest world used `world/coppermine-industrial.json` with `{"schema":1,"active":"easy","history":[]}`, substituting the profile ID each time. The QuestBundles startup line confirmed each loaded profile. Restore the disposable Normal default after the process stops.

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

## One missing material across the workshop catalog

This is directed local coverage. The [fixture delta](one-short.patch) derives a disposable copy of the existing catalog. It adds the Sawmill to the same loop and replaces one billed unit with its recipe inputs. The fixture checks one paid batch, no standing order, all raw inputs spent, the expected surplus and every required cell. It collects any measured surplus before the original empty-drawer assertions. A commissioned lower tier, unlocked print or source design can be staged. The fixture calls the assignment handler. The eight Sawmill cases above exercise paper in hand.

| Starting point | Easy cases |
| --- | ---: |
| Six families from I through V plus the second mill fork at IV and V, both modes | 64 |
| Ordinary one-tier upgrades, both modes | 52 |
| Older raised Milling House upgrades, including the other fork | 12 |
| Standalone Crushing House, both modes | 2 |
| Rotated private prints at I and V and a private crusher fork | 13 |
| Tier III production with supplied operating stock, before and after block entity reload | 5 |

[The Easy ledger](easy-catalog.tsv) records 129 passes from 148 at [d1a5fe93](https://github.com/zekenaulty/Coppermine/commit/d1a5fe937da357f7151dbd955e03184a168948d9). The 19 mobile failures waited for paving. A short course needed an extra brick, but the one-unit quote counted a brick already owed to the course. After excluding the allocated bricks from that quote, all 19 passed at [db96ab5b](https://github.com/zekenaulty/Coppermine/commit/db96ab5ba9deb2442d72e552d514a7d9f0484e31). The ledger separates these pins. It measures one missing unit per build. A stocked kit, recipe availability for every possible deficit and a fresh Survival run are separate questions.

Use a disposable checkout with JDK 21. Set the profile as above while the test server is stopped. Only the test run includes this temporary Java source.

```sh
export EXTRA_CATALOG="$(mktemp -d)"
sed '/^    \/\*\* Double slabs/,$d' coppermine/src/testmod/java/dev/zythis/coppermine/WorkshopCatalogGameTests.java > "$EXTRA_CATALOG/source.txt"
patch -s -o "$EXTRA_CATALOG/DispatchManufactureCatalog.java" "$EXTRA_CATALOG/source.txt" \
  < docs/evidence/dispatch-971-builder/one-short.patch
printf '%s\n' 'gradle.projectsEvaluated { gradle.rootProject.sourceSets.main.java.srcDir(new File(System.getenv("EXTRA_CATALOG"))) }' > "$EXTRA_CATALOG/init.gradle"
bash gradlew -I "$EXTRA_CATALOG/init.gradle" --offline --no-daemon --project-cache-dir .gradle/copper-tests \
  -Pcoppermine -PcopperTests runGameTestServer -PgameTests=paidcatalog_catalog,paidcatalog_private,paidcatalog_delivery
```

The command above uses a Project Table. The private-print subset samples one orientation and one mode per print. Only the delivery subset and Crushing actually process stock after installation. The delivery subset stages feed, outlet filters where needed and the requested job. It doesn't measure discovery. [Claude retains the physical path](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8295987451) for the optional Clockmaker bench. It is a read-only survey in `MillUpgrade` and currently has no assignable ticket. The Builder cannot infer permission to build it from that survey.

The [Refinery replay](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8296430206) on Extreme and a Project Table replay on Expert at `bb2d7981` matched all 148 ledger entries by case, positions due and withheld item. A Normal Refinery run after the resupply message change also matched all 148. The latter ran with 26 station, 30 manufacturing, 18 placement and four keepsake cases, 226 required passes in total. For Waxed Cut Copper, replace the temporary fixture's Cut Copper and honeycomb pair with four Waxed Blocks of Copper, set the yield to four and check for three spare cut pieces.

For the Refinery variant, use the extended `Site` constructor in the temporary catalog with the same facing, mobile flag and floor version. Set the ground to `(11, 1, facing == SOUTH ? 8 : 16)`, the station to `(18, 2, 10)` and the plant flag to true. For mobile Milling House IV and V, move the station to `(20, 2, 10)`. The first Extreme run passed 135 cases. Thirteen mill cases correctly rejected the test motor in the passage at `(17, 2, 10)`. All thirteen passed on the relocated fixture.

## Making the first Whisk and choosing a spare

In [the four-profile follow-up](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8296430206) at `bb2d7981`, both stations and both Builder modes completed 16 directed Mixing House V runs. Stage an earned print, a prepared lot, a powered Artisan and an idle Press Golem. Omit the Mechanical Mixer from the kit. Give the station a Cogwheel, an Andesite Casing, five iron ingots and two Andesite Alloy. One assignment initiated five Press batches and two Artisan batches. The Whisk went into the Mechanical Mixer. All 168 positions were filled, the order list stayed empty and none of these ingredients remained.

After commissioning, choose **Whisk** and **Maintain stock 1** on the installed rear Mixer Golem. Leave its Press partner unassigned. Supply the rear table with another five iron ingots and two Andesite Alloy. One spare Whisk arrived there after five more Press batches, leaving no ingots, sheets or alloy. This second order is a deliberate player choice. The fixture used server controls.

The keepsake variant adds one named ingot before the plain stack at the Project Table and after it at the Refinery. Fixed Builders start with five plain ingots. Mobile Builders start with four. Forty ticks after sheet four, the mobile workers still had the original job and named ingot. On Expert at `bb2d7981` the status only offered the finished Whisk. After the guidance change the same stop read “Add plain Iron Ingot for Iron Sheet” before the Mechanical Mixer and Whisk information. One more plain ingot resumed both builds. The named ingot survived installation and the separate rear order. These are server status readings. The [station regression](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConstructionProductionGameTests.java) checks the supply message, resumption and exact final stock. The four profiles, two stations and two modes yielded 16 passes with a keepsake. At the default font metrics the supply hint fits the Artisan's two 164-pixel lines at 94 and 177 positions left. This last check measures wrapping against the client font resources.

## Guarding the collection check

[The first hosted run](https://github.com/zekenaulty/Coppermine/actions/runs/53236842737/job/164862717883) confirmed the expected catch barrel and four washed grains, then failed the cobblestone collection assertion. It did not log the player's initial stock. [Local isolation](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8297399131) reproduced this on released #996. Player placement of the tap can pay a Building dividend of four cobblestone before the fixture adds its one marker.

The check records player stock before seeding, verifies one marker in slot zero and unchanged player stock just before the click, then requires exactly one more cobblestone and every side product left in the barrel. It still checks the washed output separately. A temporary diagnostic copy passed 64/64 on the PR, including one four-cobble payout in 32 ordinary attempts and two more in 32 attempts with the Building dry counter staged at nine. The marker click took the player from four to five in those three cases and from zero to one in the other 61. In a separate copy with four prior cobblestone, the control passed. Each of six deliberate faults failed as intended. They were a skipped click, duplicate receipt, lost side products, a change to the prior inventory, a second marker and missing washed output.

After [clearance](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8297985621), add `crushing_starter,graveltoironacrossthreelots,stationnamespowerandfluidshortages` to the 131-test selection above. All 138 passed together. The tap holder went from zero to one cobblestone, kept two each of copper fines, zinc fines, clay dust and coal dust in the catch barrel and collected four washed grains separately. The two Builder Press claims paid on ticks 1,220 and 1,223.

A second temporary run copied the final check into 64 isolated lines and logged cobblestone on both sides of tap placement. All 32 ordinary lines and 26 of the 32 staged dry-counter lines collected from zero to one. The other six staged lines earned four at placement and collected from four to five. All 64 emptied the marker slot, preserved the measured rolls and collected four grains. These copies do not add hosted tests.

## A Builder with no Press partner

[The independent Artisan case](https://github.com/zekenaulty/Coppermine/pull/999#discussion_r5120522889) reproduced twice on `c633b6e0`. Stage a powered Project Table with one Artisan, four cobblestone, one redstone and an adjacent Create tank holding 500 mB of lava. An authorized drawing needs one Netherrack. With an empty basin the old quote gave no step and displayed “Supply 1 × 1× Compressed Netherrack”.

The three station tests use the real manufacturing entry point and a revocable one-cell request. They do not stage a second worker. Each quotes off the normal refill tick, cancels access before payment, drains the source for a separate refusal, then restores a supply. Neither failure spends the stock. Each successful batch spends four cobblestone, one redstone and 250 mB of lava and delivers four Netherrack after authorization is withdrawn. No manual order. Three pieces are surplus to this request.

| Restored supply | Measured after delivery |
| --- | --- |
| 500 mB tank only | 250 mB in the source, empty basin |
| 50 mB first tank, 500 mB second tank and a full bucket | First draw kept 50 mB in the basin with all items untouched. A fresh request took 200 mB from the second tank. Empty first tank and basin, 300 mB still in the second, full bucket intact |
| One full lava bucket only | Empty bucket in the drawer and 750 mB left in the basin |

On Normal, the expanded selection from the collection check passed 141 required tests, including 31 station and 30 assigned build checks. The partner claims paid on ticks 1,210 and 1,213. Easy, Expert and Extreme each passed the 61 manufacturing checks. These are directed disposable server results.

## Limits

The lower shell and earned designs are staged. These checks do not measure the cost or time to unlock them. The full restart covers the fixed Table and a paid shaft. The other persistence cases use saved block entities. Separate checks remain for the rest of the stage and refit matrix, combined drive selection and independent player discovery.
