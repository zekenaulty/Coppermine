# Sawmill drives · engineering checks for #971

Directed tests in a disposable world. Keep this evidence away from the independent Survival trial.

## Reproduce

Use the repository's prepared JDK 21 and pack cache in a disposable checkout.

```sh
bash gradlew --offline -Pcoppermine -PcopperTests -PgameTests=workshop_drive_choices runGameTestServer
```

Look for the `DRIVE971` receipts. The three labeled staged isolate blade and outlet speed. The signed saw speed depends on the lot bearing. The times below use absolute RPM and server ticks.

## Equal inputs, independent lines

The controls stage the physical V shop, commission real ports, select Logs → Building boards and run the native cut, return, second cut and extraction. Each starts with ten oak logs in the street barrel and ten in the crew drawer. The Artisan has a separate planks order. Both rear mills stay at 64 RPM. Only the last control changes the collection rule to one item per second.

| Saw drive | Collection | Ticks to settled receipt in the focused suite | Repeat in the wider suite |
| --- | ---: | ---: | ---: |
| Water Wheel, 8 RPM | 64/s | 1,431 | 1,438 |
| Advanced Compact, 64 RPM | 64/s | 609 | 614 |
| Advanced Compact, 64 RPM | 1/s | 1,423 | 1,428 |

All three delivered 59 planks into building supply, held one in the rear barrel and crafted 40 in the crew drawer. Both lots of logs were consumed. The test requires an empty saw, Depot and return buffer and no loose items. The faster blade roughly doubled delivery here. At a slow outlet it gave no useful advantage. Transfer phase affects the ticks. These measurements use server ticks on a specific layout.

The orientation check stages four separate sealed shops and reads actual machine speeds and stress before and after a block-entity save and load. A Spring Cell adds 4 SU/RPM. The Artisan at 256 RPM therefore needs 7,168 SU against 8,192 supplied by Advanced Heavy. The standard Advanced Compact supplies 4,096. The tests check the three hubs separately, including orientation of the saw, exact material rows and credit, stronger replacements, stale previews, and invalid order codes. These staged controls do not prove Builder installation, automatic manufacture, a process restart or unaided discovery.

## Missing hubs and the returned part

The `netBillAndStaleHub` case saves the choices and reads them back before removing two drives. The first version put a Water Wheel and an Advanced Compact back on the bill and allowed a free gear change to become another paid installation. On the corrected bill, an original Keep, a recovered Keep and a free adjustment each point to a blocked socket with no new item owed. The separately ordered Artisan motor remains on the bill. An empty socket quoted for a new part still needs that part.

The same case reads the return stack from an installed Advanced Compact named Grove, set to 128 RPM and reversed. Reconstructing only the gear and direction lost the name. The test compares all carried components and requires exactly one item. This checks the proposed return before the exchange. The finished V case below covers veto and cancellation at the station.

## Power at the far end of an empty socket

In `previewsRecheckTheDoorAndEachLine`, remove the original wheel, wait for the saw to stop, then drive the upper cog from the side with a staged motor at 32 RPM. The previous socket check allowed a second drive while the saw was running. The new check inspects each section of the line. With the backup running, the preview gives a reason and withholds the purchase estimate. A preselected sealed drive also fails its installation check. Disconnecting the backup and stopping the saw restores both choices on a fresh preview. This exercises the quote and installation guard. The worker also checks before committing materials.

## Start, resume and drop one swap

A separate Survival client and dedicated server used an isolated, staged tier IV hall facing south. Its saw ran from a Water Wheel and its Gardener from an Advanced Compact at 64 RPM. The client used the Omni-Tool on the saw, then Upgrades → Plan and bill → Drives. The first wide preview client hit the host memory ceiling. Reconnecting with a 3 GiB client heap showed no order. These captures use 1280×720 with GUI scales 2 and 3.

1. Choose 64 RPM for the saw, keep the Gardener and choose [Heavy 256 for the Artisan](artisan-wide.png). The [site bill](on-site.png) had 184 existing parts, 11 additions and one swap. One Compact and one Heavy were due. Start selected and close the guide.
2. Stop both processes cleanly and reopen that world. Before opening a screen, the server read tier IV, target V, the same wheel facing west, a sealed Gardener at 64 RPM, no Artisan yet and the same three choices. The active guide identified the missed saw drive and offered Keep Saw.
3. Keep Saw removed only its replacement. The server retained two Keep entries and the Heavy order. Cancel removed the order. Reopening showed the [unchanged Gardener](gardener-compact.png) and wheel. Discard left zero orders.

This directed restart checks an unpaid guide. The test fixture staged the hall, materials and access. The operators did not start construction in this check. In the separate refit regression, Finish rejects a missed change and then accepts the working adjustment without repeating the tier or clearing the existing job or barrel.

## Check the learned sheet against the on-site order

* The Schematic Table's [compact learned bill](print-compact.png) shows two Advanced Compact mills and one Advanced Heavy. The test used a separate disposable copy with tier V learning staged. In Survival choose Blueprints → Sawmill V → Drives, set the saw to 64 RPM, Gardener to 256 and Artisan to Heavy 256. Review bill left three paper, three ink sacs and no issued copies. Print copy left two paper, two ink sacs and one issued copy. The server read the three selected presets at their own hubs.
* The [compact on-site order](upgrade-compact.png) shows the Gardener retained and one Compact due. The Island finish shown uses local materials. The test compares the illustrated finish in the full plan and the Style bill on the standing site.
* A comparison against the actual drawing initially found material categories in place of the named items on a learned sheet. The selected drawing now uses the existing placed-item counter. The standard wheel version has 177 parts with its water bucket. The sealed version has 176, including 20 cobblestone, 18 stone bricks and 16 spruce slabs. Each line is checked against the independent site survey. Markers such as the 184 Keep squares include clearance. They are not a count of paid blocks.
* The first damaged-ticket control dropped the saved front entry and got a stock wheel instead of a refusal. New orders explicitly record a new wheel separately from Keep. A missing line or duplicate socket now invalidates the selected order. Earlier unmodified drawings still read normally.

## A real assignment across two server processes

Before the manufacturing branch landed, the directed client check combined the drive adapter with Dispatch's `cffcd19f` in a disposable checkout. The fixture supplied an empty standing IV, a nearby Project Table, a powered stationary Artisan at 256 RPM, the plan materials except as below and a Survival character. McBotty operated the ordinary screens. The fixture moved the actor to the controls and read the server state. It supplied no placement or assignment for the V work.

1. Use the Omni-Tool on the saw to open Service. Paste the ten outstanding connections. Choose **Logs → Building boards**, read the changes and confirm. Select [64 RPM for the saw](saw-64.png), Keep for the Gardener and the standard 64 RPM for the new Artisan. Review the bill and start the selected upgrade.
2. Withhold one of two Advanced Compact mills and replace five Dark Oak Planks with two Dark Oak Logs. Use paper on the powered Artisan. It installed six parts, including the new Artisan's drive. The saw wheel was still running. The drawer held both logs. The station named the missing mill and the missing geared lesson. Save and stop both processes.
3. Reopen the world in fresh processes. The server read the same assignment UUID, two logs, no batches, the same six positions outstanding, the original saw wheel, a 64 RPM Gardener and a 64 RPM Artisan. Supply one **finished** Advanced Compact. The worker exchanged the wheel and crafted two batches of four planks, spent five and returned one wheel. Final drawer contents were three Dark Oak Planks and one Water Wheel. No second assignment, manual craft order, new paste or hand placement. This run checks an interruption and automatic planks. It leaves fabrication of the motor to a separate test.
4. [Finish the checked upgrade](ready-v.png). The same job and all ten settings survived. The fixture selected a continuous oak planks order for the separate crew Artisan and supplied ten logs to each input. At tick 24,175 both inputs held ten and all three outputs were empty. At 24,775 the building drawer held 53 boards, the rear barrel held one and the crew drawer held 40. At 24,874 the counts were 59, one and 40. Both inputs were empty. These readings bound the completion time.
5. Use **Start refit** on the same V to change only the Gardener to 256 RPM. Assign with paper, check and Finish. Both other motors stayed at 64. The V registration, ten settings, job, all 100 boards, both paid batches, three surplus planks and one wheel remained. No additional part or order.

## Learn from that V, then build facing north

Use a disposable copy of the completed south-facing hall above. This run used drive code `7d2b2c8`, the same local Builder adapter and manufacturing `f266275f`. The original operator's Schematic Table showed all five saw stages. There was no edit to learning in this copy.

1. In Survival choose Blueprints → Sawmill V → Drives. Change the saw to 64, keep both new rear defaults and review the [176-part print](learned-v.png). Three paper and three ink sacs became two of each on Print copy. Anchor facing north. The server read three distinct 64 RPM orders.
2. The fixture staged a clear separate lot 24 blocks east, removed the temporary dirt anchor and supplied a powered station. Give it the illustrated list including all three motors, replacing five of 41 Dark Oak Planks with two Dark Oak Logs. Use paper on the Artisan. The first assignment completed all placements and the two automatic batches. At completion the only leftovers were three Dark Oak Planks. While aiming for the plan, a second paper click after completion briefly reassigned the idle worker. It reported commissioning due, charged nothing and finished again. Counts and batches stayed unchanged.
3. Use the plan in air and paste ten connections. The shop registered at V. From Service choose and confirm **Logs → Building boards**. The same two ten-log loads at tick 31,355 reached 59 + 1 + 40 by 31,994. Both inputs emptied. The original south hall generated 64, 256 and 64 RPM at its three hubs. The new north hall generated −64, 64 and 64. Only the saw needed reversal.
4. Check [Set 1 with zero parts](set-only.png) for a Gardener adjustment. Request both Saw and Gardener at 256. The guide showed two changes. Choose Keep Saw without leaving the project. The live [guide dropped to one](one-left.png) and showed the Gardener, 256 RPM, z axis and normal direction. Cancel cleared the project. All six hub readings, both batches, the surplus and the board counts stayed unchanged.

The live fixtures controlled position, site preparation, starting equipment, access and test loads. No unaided discovery or end-to-end Survival progression is claimed. Both V jobs used supplied motors in these client runs. The regressions below check automatic fabrication separately.

## Missing selected motor

The first check combined the drive changes at `7d2b2c8` with a local Builder adapter on Dispatch’s `f266275f`. Both the existing IV and the learned V stopped at **Check fabrication** with one cell left. The powered station had the geared lesson and all ingredients for the last Advanced Compact. The same local adapter with Dispatch’s `7aeb7b63` passed 15/15.

| Case | Station supply and action | Builder placements | Ticks to delivery after loading |
| --- | --- | ---: | ---: |
| IV → V | One of two Compacts missing | 12 including the swap | 601 |
| Learned V facing north | One of three Compacts missing | 176 | 639 |
| Finished V | One stocked Compact, veto, cancel and resume | 1 | 612 |
| Mobile IV → V | Finished motors and two logs for five planks | 12 including the swap | 624 |

Both motor shortages paid four ordinary Compact mills, four gearboxes and one water bucket for one automatic batch. The regression checks one pending Advanced Compact on the integration recipe with the ingredients gone and the empty bucket already returned. It then checks the installed preset, the same one bucket and an empty manufacturing queue. Each wheel swap returned one wheel. A separate setting change kept the same physical Gardener motor. The test changes its dial after assignment, verifies the worker stops without spending and restores the quoted setting before resuming.

Each row checks the paid loads described above. In the same run, the three staged controls took 1,439 ticks on the wheel, 620 on the sealed saw and 1,435 on the sealed saw with a slow exit. The signed hub speed and the blade speed differ because the gears reverse rotation. The tests stage the lesson, equipment, site access and station supplies. They exercise the real station, recipes and physical machine lines.

## Same-hall refit with one real motor fabrication

Use a separate copy of the standing IV, the adapter over `7aeb7b63` and the ordinary client. Commission the IV, select **Logs → Building boards**, leave the wheel and Gardener on Keep, and build V with the new Artisan at 64. One assignment used the 11 additions, making five missing planks from two logs in two paid batches. Finish. Run a ten-log load on each line. After delivery select [the single saw swap](refit-v.png) from the finished V. Check the drawer before assigning.

The test fixture supplied the geared lesson, four Compact Water Mills, four gearboxes, a water bucket and no finished motor. The operator started the refit and used one paper assignment. No manufacturing order, hand placement or new paste. The station named the Advanced Compact, fabricated one and installed it. The drawer now held three surplus planks as before, one empty bucket, one returned wheel and one flint. The Artisan’s saved crafting count was three with its building dividend ledger marked Found, consistent with a bench dividend. The flint is outside the drive bill. [GolemDividendFixture](../../../coppermine/src/testmod/java/dev/zythis/coppermine/GolemDividendFixture.java) disables these rolls on the GameTest server. In a disposable trace of both selected orders the production recipe qualified, but the runtime reward setting was off. Keep actual Survival extras separate from the deterministic test counts. Finish kept Building boards and ten configured connections.

| Same outlet and rear motors | Start tick | Last incomplete | First delivered | Elapsed server ticks |
| --- | ---: | ---: | ---: | ---: |
| Wheel at 8 RPM | 19,190 | 20,604 | 20,613 | 1,415–1,423 |
| Sealed at 64 RPM | 21,076 | 21,690 | 21,699 | 615–623 |

The fixture read the same two receivers and barrel periodically. The first load went from zero to 59 building + one retained + 40 crafted. The second started with those boards still in place and finished at 119 + one + 80. For each run the last incomplete sample had seven in the rear barrel. The final outlet movement took six of those. These intervals bound the actual final receipt and include extraction. The slower outlet comparison uses the independent staged regression above.

The first refit check also showed a transient stall message on the tick the new drive was placed. The adapter now allows Create to attach the source before the normal completion check, then directs the player to Active guide and only outstanding pastes. Finish still checks the actual machine.

## Keep one drive and install the other

These two Survival sessions used a disposable south-facing V hall, the drive adapter over `d1a5fe93`, a stationary Builder and a staged front wheel. The Gardener ran at 256 RPM and the Artisan at 64. The site already held 59 building boards, one retained and 40 crafted. Start a finished refit for the Compact saw at 64 and Heavy Artisan at 256. Leave the Gardener alone.

1. At scale 2 the [gold saw hub](swap-wide.png) showed the quoted change. The test fixture temporarily replaced that wheel with stone. The [red hub](blocked-wide.png) identified the change since the order. Restore the wheel and choose **Keep Saw** from the active bill. The [same guide](keep-wide.png) lost the front marker immediately and still had one change left.
2. Stop both processes. Reopen the world with GUI scale 3. The first server read retained both Keep entries and the Heavy request. The [cold bill](kept-bill.png) listed one Heavy, one swap and no blocked parts. This capture also showed the last words of the long header missing. The shorter header now gives the hub, RPM and coupling first. The full instructions remain in How to.
3. Compare the [gold Artisan hub](swap-compact.png) with the [stone obstruction](blocked-compact.png). Stage one Advanced Heavy in the drawer. Assign with paper while obstructed. The Builder stopped at the Artisan hub and left the Heavy untouched. Pause with paper and restore the quoted Compact at 64 RPM, normal, on X. Assign again. The Heavy installed at 256 RPM and exactly one Compact returned with its 64 RPM component. The existing wheel and three surplus planks in the drawer stayed there. The fabrication count stayed at two.
4. Open Active guide and Finish. The original saw wheel still faced west. The Gardener still ran at 256 and all 100 boards remained. Building boards stayed selected with all ten connections ready. No paste was needed.

The fixture changed the hub and restored it for the conflict control. It did not supply the Keep decision or the exchange. A separate cancellation control withdrew the order during the wheel break event. The first run replaced the wheel anyway. The Builder now checks the live assignment and the requested change again at the exchange. The regression requires the original wheel and the unspent motor.

## A returned motor with its setting intact

Reopen that hall in fresh server and client processes with Dispatch’s `bb2d7981` sources and the same drive adapter. The registered V still had both rear motors at 256, the front wheel, all 100 boards and the Building boards job ready. The Project Table held the 64 RPM Compact, one wheel and three surplus planks.

Choose [one saw refit](saw-bill.png) at 64. This shows the shorter header at GUI scale 3. Assign with paper without supplying a plain motor or the geared lesson. The station asked for the missing Advanced Compact and the lesson. The returned mill stayed in the drawer with its 64 RPM component. Choosing Keep Saw while the worker waited withdrew the last change, ended the assignment and left every count unchanged.

The station protects customized parts even when the saved RPM matches. On the changed client, both the [refit picker](refit-picker.png) and the [learned sheet](print-picker.png) showed the plain stock rule and the coupling direction at scale 3. Discard left three paper, three ink sacs and no order. The upgrade regression also leaves a preset Compact in the drawer alongside the paid recipe. The test checks both its exact component count and the total left after the plain motor has been made and installed.

The remote control uses a board overlooking a loaded shop outside machine reach. Its preview shows site credit without an editable quote. A second player cannot start the owner’s quote. Returning to an old quote after opening the board cannot start it either.

## Manufacturing checks before integration

On the shared `9f12edaf` base, the local checks combined the drive changes with Dispatch’s `db96ab5b` and the drive adapter on the returned Builder file. The focused `workshop_drive_choices,builder_manufacturing` run passed 46/46. One Advanced Compact had to be made from the four small mills, gearboxes and water bucket in each stationary upgrade and learned print. On each the single automatic batch installed the selected drive, returned the empty bucket and left no manufacturing order. After reloading, the learned site needed ten pastes and the three existing sites needed zero. Building boards stayed selected on the existing sites. All four delivered 59 + one + 40 after the paid load.

The wider run with the shorter drive header passed 207/207 through shutdown on Normal. The IV upgrade, learned print, finished refit and mobile upgrade settled in 608, 630, 612 and 624 ticks respectively. The staged wheel, sealed and restricted outlet took 1,432, 613 and 1,427. Use the command at the top with this filter.

```text
workshop_drive_choices,workshop_delivery,workshop_private,workshop_upgrades,mill_upgrade,workshop_directory,workshop_builder,sawmill_,building_plaques,direct_workshops,construction_workshops,builder_manufacturing,construction_manufacturing
```

With Dispatch’s `bb2d7981`, the 16 drive cases at `1720ed92` also passed on Easy, Expert and Extreme. Each used its own stopped disposable GameTest world, setting `world/coppermine-industrial.json` to `{"schema":1,"active":"easy","history":[]}` or the corresponding profile ID and checking the active profile on startup. The subsequent board and protected stock assertions ran on Normal, including all 16 drive and 30 Builder cases. This is limited to the selected Sawmill paths.

## Paid refit across process restart on landed manufacturing

Base [#999](https://github.com/zekenaulty/Coppermine/pull/999) at `d0d3183f2c3f`. The Builder file changed from `20e372e6e349` to `c86fe3862599` on the drive branch. The following run used these sources directly, with no manufacturing overlay.

1. Continue the completed south-facing hall from the saved-motor check, with the wheel, 256 RPM Gardener and 256 RPM Heavy Artisan. Confirm Building boards, ten ready connections and 59 + one + 40 boards. Use **Upgrades → 5 → Plan and bill → Drives**. Set the saw to 64, leave both rear drives on Keep, review and start the refit.
2. Stage the geared lesson, four Compact mills, four gearboxes and one water bucket. The nearby Project Table already holds one spare wheel, three surplus planks and the protected 64 RPM motor. Use paper on its powered stationary Artisan once. The player supplies no finished plain motor.
3. In a disposable test listener, stop cleanly at the first server tick end with `worker.pendingUnits(new ItemStack(WaterMillContent.ADVANCED_COMPACT.get())) == 1` and the paid integration recipe present. Read the job, drawer, completed batches and wheel before stopping. Read the job, drawer and batch count again on the first server tick with the station loaded in a fresh process. Use `getChunkNow` to skip unavailable chunks. Keep the stop condition disarmed on restart. Reconnect with a fresh client without clicking the station.
4. Once the worker returns the wheel, open [Active guide and Finish](cold-finish.png) at the saw. Check the registered job and receivers before adding another ten logs to the street barrel and ten to the crew drawer. Reuse the ordinary continuous planks order.

| Observation | Paid motor pending | Completed batches | Plain / preset motors in drawer | Empty buckets | Spare wheels |
| --- | ---: | ---: | ---: | ---: | ---: |
| Before paper | 0 | 2 | 0 / 1 | 0 | 1 |
| Paid, tick 41,040 | 1 | 2 | 0 / 1 | 1 | 1 |
| First cold read, tick 41,040 | 1 | 2 | 0 / 1 | 1 | 1 |
| After installation | 0 | 3 | 0 / 1 | 1 | 2 |

The assignment UUID matched on both reads. At payment the four small mills, gearboxes and water bucket had left the drawer and the original wheel was still fitted. The protected Compact retained its 64 RPM component. The three planks stayed in the drawer. The installed saw drive was X, normal, 64. Both rear settings stayed at 256. No manual crafting order, reassign, hand placement or additional paste. Finish cleared the refit at tier V.

The repeat load began at tick 42,999. At 43,610 there were 113 building boards, seven retained and 80 crafted. At 43,619 there were 119, one and 80. That bounds the last receiver change at 612–620 ticks. This run tests paid recovery with faster rear drives. Compare front speeds using the equal rear controls above. This was a clean process stop with directed client actions, staged inputs and a test observer. It does not test a torn save or fresh player discovery.

The combined local run passed 314 required checks through shutdown. Reuse the opening command with the filter below.

```text
workshop_drive_choices,workshop_delivery,workshop_private,workshop_upgrades,mill_upgrade,workshop_directory,workshop_builder,sawmill_,building_plaques,direct_workshops,construction_workshops,builder_manufacturing,construction_manufacturing,workshop_drives,workshop_shafts,workshop_tiers,workshop_faces
```

## One missing drive at both Builder stations

These checks use [90742b2e](https://github.com/zekenaulty/Coppermine/commit/90742b2e6e0eb166b984dee0a9901cdadcdc5f4a) on #999. All three orders selected a 64 RPM saw. Withhold one plain Advanced Compact, stage the geared lesson and pay four small mills, four gearboxes and a water bucket. Give the eligible Builder one paper assignment. Keep the other parts, prior learning, power, site and crew inputs ready.

| Order | What the player owes | Plain motors supplied | Wheels back |
| --- | --- | ---: | ---: |
| Learned V with three sealed drives | 176 parts including three motors | 2 | 0 |
| IV → V with the Gardener kept | 11 additions and one swap including two motors | 1 | 1 |
| Finished V, both rear drives kept | One swap | 0 | 1 |

[Deep’s fixed Project Table checks](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8299407089) cover those three orders, including the cold refit above. [Dispatch’s nine checks and replay instructions](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8299593834) cover the mobile Project Table and both fixed and mobile Advanced Refinery. Dispatch used separate test sources and logs held locally. Only the fixed Table refit here stopped the process with the motor paid and pending.

All twelve made and fitted the missing motor, returned one empty bucket and delivered the paid load without a manual manufacturing order or hand placement. After setup each hall had ten ready connections. The same load yielded 59 building boards, one retained and 40 crew boards. The rest of the kit was supplied. This leaves full fabrication from raw materials, other drives and independent player discovery open.

### Recheck after Wash V

[The Wash V change](https://github.com/zekenaulty/Coppermine/pull/1003) added a Wash-only note to the printed bill. Comparing the sources with the twelve checks above showed no change to drive selection, Sawmill quantities, Builder payment and placement or the board outlet. On `27f1f197c1bf` over `e6079872130e`, append `,wash_,solar_focus` to the 314-case filter above. All 394 passed through shutdown and the production build compiled.

The upgraded hall, learned print, stocked refit and mobile upgrade delivered 59 + one + 40 in 618, 640, 602 and 624 ticks respectively. The first two manufactured the missing motor. With both rear drives held at 64 RPM, the wheel took 1,426 ticks and the 64 RPM saw took 611. Restricting extraction to one per second brought the latter to 1,422. The other station combinations and the paid process restart are the earlier observations linked above.
