# Workshop progression · island supplies and specialist output

## What reaches storage

One charge of **eight iron fines piles** yielded 24 ingots in the workshop barrel by tick 2. The Advanced Refinery had 16 in its drawer by tick 3. With a full stack, the refinery reached 128 one tick earlier. The Assay Works finished with 64 more ingots. Choose the tower to stretch scarce ore. Allow for fuel, storage and time spent getting stock into and out of it.

| Supplied piles per side | Workshop | Workshop at refinery finish | Time to equal the refinery’s count | Final workshop delivery | Refinery drawer | Workshop heat spent |
| --- | --- | --- | --- | --- | --- | --- |
| 8, cold kiln | Both foundries, Assay Works and Smeltery, each tested separately | 24 | 2 ticks | 24 at tick 2 | 16 at tick 3 | 600 |
| 8, immediate repeat | Same four | 24 | 2 ticks | 24 at tick 2 | 16 at tick 3 | 601 |
| 64, cold kiln | Assay Works | 64 | 6 ticks | 192 at tick 7 | 128 at tick 5 | 4,800 |

[All nine observations](recovery.txt) from the isolated NeoForge server on [eff03f5e](https://github.com/zekenaulty/Coppermine/commit/eff03f5ecb1f44292f5354c9b4516637262e3908). The focused run passed all 41 required tests. It measured timing for balance and integration before bringing in individual family changes. The small control on [06d4e669](https://github.com/zekenaulty/Coppermine/commit/06d4e669b47980406db5ece9c927451f1406f88d) had taken 643 ticks to reach the barrel with a single-item kiln feed.

### Reproduce the comparison

1. Use the `workshop_tiers` batch. In `WorkshopBenchmarkGameTests`, install a registered Tier V shop and the solar-heated refinery with all six cog cores, 32× drive and refining enabled. Select 256 RPM. Wait for loaded power, a wet washer, unlocked hoppers and fuel in the kiln. The furnace starts cold. The refinery is already Kindled.
2. Disable refinery rock generation. In the mills, hold separately generated fines above the washer. Put the same paid piles directly into the washer's top port and the refinery drawer on the same game tick. Observe normal server ticks. Count finished ingots in the two destinations and also track work still in flight.
3. Leave finished goods in place for the immediate repeat. Subtract first-run totals. Count fuel across the side barrel, hopper and kiln, using the difference in remaining heat. The first charcoal gave 1,600 burn ticks, 1,000 left on delivery and 999 at the second start. The repeat ended with 398 left. The full stack used three charcoal.
4. Inspect `WORKSHOP_RECOVERY` in the log. Measured mechanical loads were 2,064 SU for Assay Works and Smeltery, 6,176 for Ore Foundry, 10,272 for Roll Foundry and 475,136 for the refinery. These totals cover the installed test networks. Construction, external feeders, mining, packing, export and staffing time are outside the clock. The trial establishes recovery and pickup latency on a matched feed. It cannot establish sustained whole-line speed or rank the four specializations on their own jobs.

`WorkshopHeatGameTests` checks locks on both drop hoppers, a full barrel and hopper, mixed partial space, depleted fuel and a dying flame. `WorkshopSpecialistGameTests` checks the hood and shared drive. The staffed bay trial disconnects one worker on a common mill and checks that the second can continue at ordinary speed. The [guide](../../workshop-tiers.md) describes recovery.

## Disposable client · press to Clockmaker

The staged street used the #800 QA save, operator placement of the water-drive pieces and a supplied copper ingot. These captures show Survival interaction in the 1280 × 720 McBotty client. They do not measure progress from a fresh island. Jar SHA-256 was `a0b4cf3bfd99701a1e2c7a91b95ec935cbe6934ca810e39bb771e85c947ded6c` on 5a3898a2 with the in-progress book changes. The upkeep heading and status were shortened after inspection.

1. Start a Tier II guide on the commissioned press. Leave an item on the Depot and check that Test is disabled. Clear it, start the test, drop one copper ingot and reopen the book. [Proven water press](p2trial.png).
2. Finish. Reopen the same press. Compare [Island](island.png) and [Style](style.png) without changing the 56 additions or the building ID.
3. Open [Clockmaker](bench.png), read How to and return via Workshop. No second lot or replacement building is needed. Automated trials separately exercise the Deployer in all four directions.

## Keeping the first line operating

[ac927261](https://github.com/zekenaulty/Coppermine/commit/ac9272613507ee162dec201c1992bd69ee524924) added the fitting. The focused server passed 46 cases. A second run with two activation callback tests passed 48. The activation tests remove the hood synchronously on the washer or furnace block update and check for a lost charge, premature product or retained speed bonus.

* In `WorkshopStreetGameTests`, the first two ports come from the real depot reward stack. Structure placement, the initial Tier II record and crafting components are staged. The actual guide, test action and first delivery earn the sawmill its Tier III status. An earlier request fails. A paused port also blocks payment. The same confirmation cannot pay twice.
* The fitting uses two Brass Funnels, two Brass Sheets and two Comparators. The first shop keeps both installed block entities, its outlet policy and its collected log. The staged press nine blocks away uses the resulting two ports. Both shops then deliver to separate barrels. The final counts are two stripped logs and one copper sheet.
* `WorkshopFittingGameTests` covers the inventory and worn Work Belt. It checks insufficient plain stock, a named part, offhand items, split stacks, a full inventory and exact output capacity.
* In a disposable McBotty session with jar SHA-256 `ddb04ba98407b2df9806da86ea3f94a060d0e23fd1f66c308fad692250776b57`, the builder opened the [Tier V Smeltery](upkeepguide.png) and declined the [fitting bill](confirm.png), then reopened it and accepted. The game reported two Precision Funnels and none of the three supplied component types remaining. The player held a plain book throughout. No survival gathering time is included.

## Family handoffs in one build

[9c63525a](https://github.com/zekenaulty/Coppermine/commit/9c63525a8fa787be3d12a6b45ed74facb8a9b73a) combines the family changes, the two-line fitting trial, assisted construction and the corrected charge transfer. The [selected server log](integrated.txt) retains the batch counts and measured workshop receipts. We ran the unmerged branches together in a new disposable world to measure output, replay the interrupt and check both port bills. Replay with Java 21 and the normal locked dependencies.

```sh
bash gradlew --offline --no-daemon --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests runGameTestServer \
  -PgameTests=workshop_tiers,blast_firing,sawmill_stock,wash_house,construction_workshops,construction_golem,construction_blueprints,construction_supply781,mill_upgrade,starter_workshops,mixing_house,everyHandMeshPaysFour,meshNeedsCorrectHands
```

All 130 required cases passed. The [independent island observations](../784-v1-island/README.md) use earlier revisions. They end at first iron. The runs below use staged stock and machinery.

* [Smeltery](../784-blast/README.md) processed 1,260 loose washed grains in four charges. At tick 20 it delivered 140 ingots for 3,500 burn ticks. The refinery had 19 and reached 140 at tick 142. A broken guard, redstone pause or stopped fan holds the rear kiln.
* [Assay Works](../wash-house-784/README.md) delivered 9 iron and 12 copper from 3 and 4 packed piles at tick 3 through the original hopper with two upright sorting barrels. The ordinary hopper took 59. The refinery delivered 6 and 8 at tick 5. The incomplete rack initially kept drawing a stack if a bin turned during the barrel debit. The new test failed on that build. After the fix all eight piles waited in the hopper, then one moved on a normal hopper turn.
* [Forestry Hall](../sawmill-784/README.md) delivered 64 boards at tick 20 against 39 at the refinery. The Artisan used an Industrial Compact drive. At the guide’s 64 RPM the same hall finished at tick 77. Tree growth is separate.
* [Whisk Works](../mixing-house-784/README.md) delivered four Whisks at tick 105. The control had two and finished at 189. On a separate supply run the paired rolls reached 56 grit at 551 ticks for fitting and 184 at 1,853 for crafting. The extra grit rolls vary.
* [Construction](../784-construction/README.md) covers the cold mixer floor, installed heat, manual surfaces and neighboring lots. The test for stale sheet copies uses a bell inside one settlement. A board equally close to two settlements still needs separate investigation.

## Disposable client · Tier III and mesh

The same 9c63525a sources built the local QA jar with SHA-256 `6d4ada0dc0c866d9aabc66d6f2f3ee25e4b6ec094649c2dc3cb6322d3eb0239b`. McBotty used the existing isolated street in Survival with operator positioning, staged building parts, fitting supplies, water channel, mesh and cobblestone. These checks test the controls and receipts. They exclude village reputation, gathering and crafting time.

1. Reopen the Tier II press. Choose Guide all and fit the automatic front with two ports and two barrels. Use the island roof materials, including Deepslate Bricks, Iron Bars and Glowstone. Arm Test and put one copper ingot in the supply barrel. Wait ten seconds. The [proven trial](earned3.png) had 142 kept cells and no additions, swaps or obstructions. Choose Finish and check Tier III completion on the same lot.
2. Open How to and [confirm the fitting](earnedchoice.png). The outlet barrel held two sheets by this point, including earlier work. With both ports still fitted, put another copper ingot in the supply barrel. Check that the input is empty and the outlet count rises from two to three. Repeat the fitting with two new Brass Funnels, two Brass Sheets and two Comparators. Zero-count inventory queries showed the Precision Funnel count rise from two to four and no loose components left.
3. Stand on the bank of a flowing stream. With a Fiber Mesh in the main hand and 32 cobblestone in the other, aim at the water and use the mesh. Aiming at the bank consumed nothing. The [first paid rinse](meshcheck.png) left 28 cobblestone. Seven more uses at least three seconds apart consumed the remainder. The equipped Work Belt’s andesite and iron nugget slots each went from one to eight. Ordinary inventory queries missed both products. Inspect the belt before concluding a payout is missing.
