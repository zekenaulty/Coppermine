# Sawmill to Forestry Hall · #784 V1

Use the original saw when logs are scarce. **One oak log gives one stripped log, then six oak planks** on a second pass. Keep the stripped log for casings or piers if needed. A crafting grid or a plain Artisan gives four planks directly. The crew at the back saves the work of felling and replanting. The saw at the front still earns two extra planks per log.

## Starting on the island

Measured in isolated NeoForge GameTests on the V1 checkpoint `06d4e669b47980406db5ece9c927451f1406f88d` with this slice. The buildings, drives, test orders, water and commission records are staged. The server runs the machines and inventories. This is a materials and timing test, with no survival clear or client UI claim.

* In a generated Sky start, take the stone axe and one of six oak saplings. Plant the second grove. The test advances vanilla growth with a fixed seed, leaves the homestead oak standing and takes three log drops using the axe loot context. It skips the wait, player clicks and durability cost. It spends one log at each of I, II and III.
* The next automatic shop needs two barrels. Three logs through both cuts produced 18 boards. The server's crafting recipes converted three into six slabs, then spent twelve boards and four slabs on the two barrels. **Three boards and two slabs remained.** With four boards per log the same job takes four logs. Both routes need separate funnels.
* The crew test starts separately with a fresh stock barrel filled by the same `StartBuilder.stock` routine. It pays one dirt, one sapling and six of eight bone meal. A 1,000 mB fill represents one trip with the starter bucket. This second trial covers an actual unassisted growing cycle in a Tree Pot.

## What to build and what to keep

These are incremental parts for the sampled plan. The machine receipts check the running site. The test logs count placed blocks, excluding clearance and naturally flowing water. The IV delta comes from subtracting the cumulative III bill from IV. Use the labelled oak, masonry, iron bar and glowstone alternatives where the guide permits them.

| Step | Machine additions | Building additions in the sample |
| --- | --- | --- |
| I · Sawmill | 1 Mechanical Saw, 1 Hand Crank, 1 Depot | 16 stone bricks, 12 oak fences, 16 spruce slabs |
| II · water | Recover the crank. Add 1 Water Wheel, 2 shafts, 2 small cogs and a water source | 8 cobblestone |
| III · automatic | 2 Precision Funnels and 2 barrels | 18 dark oak and 2 spruce planks, 12 dark oak and 4 spruce stairs, 6 stripped spruce logs, 4 glass, 2 stone bricks, 2 waxed copper grates, 2 shroomlights |
| IV · Timber yard | 1 Project Table, 1 Gardener, 1 planted Tree Pot, 1 Advanced Compact Water Mill | 18 dark oak and 4 spruce planks, 12 stripped spruce logs, 2 glass |
| V · Forestry hall | 1 Artisan, 1 more Advanced Compact Water Mill | 5 dark oak and 2 spruce planks, 1 glass, 1 shroomlight |

### Paying for the parts

Recipe accounting below uses the normal route and excludes mastery bonuses. Allow separate fuel and wait time for smelting. Keep the earlier working line in place.

1. **Get iron sheets before the saw.** Use the Cobbleforge, field wheat, sticks and flowing water. A Fiber Mesh costs four wheat or string and four sticks. Each four cobble hand-rinsed supplies an andesite and iron nugget. Eight rinses supply four alloys. Use an axe on a log and apply alloy to the stripped log for a casing. A first Millstone and a hand crank let you mill gravel for iron fines. Use hand-rinsed nuggets or processed iron to fund a press (iron block, casing, shaft) and Depot before expecting sheets. The saw takes three iron sheets, an iron ingot and a casing. Its Depot takes an alloy and casing. Its crank takes three planks and an alloy. A player with very little iron can continue using four-plank crafts.
2. **Use the boards from I.** Eight planks around a shaft make the wheel. Each cog takes one shaft and one plank. Including the axle, that is ten planks and five shafts. Two alloys craft eight shafts. Two fully sawn logs cover the planks and leave two. Use the bucket and a spring for the flume.
3. **Budget the next pair of funnels separately.** One Precision Funnel takes a Brass Funnel, two Electron Tubes, one brass sheet and one comparator. A tube, a brass ingot and dried kelp make two Brass Funnels. So the ordinary pair costs five tubes, three brass including two sheets, one dried kelp and two comparators. That implies five iron sheets, seven quartz, 46 redstone, six sticks and six stone, plus polishing and fuel for drying kelp and smelting stone. Grow cane for paper, use sandpaper on rose quartz, sift sand for 28 quartz chips and use 184 grit for the redstone if starting from zero. Press sheets and mix copper and zinc over Kindled heat. This is arithmetic for the ordinary recipe. The depot reward can cover one shop. The repeat-pair experiment belongs to the Mixing House.
4. **Fire the pots first.** Inspect the furnace over a downward hopper and single chest and deliver the four-stone kiln lesson. The Gardener's Project Table plan consumes a Crop Pot, a Tree Pot, a casing, two shafts and a cog. Install a second Tree Pot for growing. Combined cost for the pots is 15 terracotta, five dirt and a flower pot, plus one dirt for soil. Expand dirt with gravel and a hoe. Mill dirt for Clay Dust, pack four dust per clay ball and fire clay blocks for terracotta. Save three more clay balls for flower-pot bricks. The homestead already has a table for fabrication. A new Project Table takes a copper ingot, two planks, crafting table and barrel.
5. **Keep the Gardener.** Making it teaches golemwork. The Artisan consumes a Mechanical Assembly Golem, Mixer Golem, Press Golem, Stone Crucible and Barrel Drawer. The three workers alone use six brass sheets, three tubes, six cogs and three shafts, plus an arm, deployer, brass casing, mixer, press, two Basins and a Depot. Supply spares. The crucible uses eight cobble around a furnace. The drawer uses a barrel, a copper ingot and two iron nuggets.
6. **Count the drives.** Each sealed Advanced Compact mill uses four Compact mills, four gearboxes and a water bucket. Each Compact mill packs four wheels and a five-stage gear train. The two crew drives therefore represent 32 wheels before the front wheel. Start at 64 RPM. Leave the saw on the original side wheel.

See [starting supplies](../../world-starts.md), [hand sifting](../../refinery-meshes.md), [pre-wheel materials](../../audits/prewheel-redstone-432.md), [pots](../../garden.md) and [mill gearing](../../waterwheel-gearing.md). Check harder industrial profiles separately.

## Where the work goes

Times are server game ticks measured from insertion or enabling an order to visible inventory, with a running drive. Opening a UI, travelling, preparing the lot and pickup time are excluded. One second is 20 ticks at normal speed.

| Run | Input → usable stock | Labor and interruption |
| --- | --- | --- |
| I · crank, 32 RPM | Oak → stripped in 50 ticks, stripped → 6 boards in another 50 | Hold the crank for both cuts. Lift the intermediate from the Depot and feed it back. Saw draw 128 SU. |
| II · water, 8 RPM | Same two results in 66 ticks each | Removes both crank holds. Still two feeds and two collections. Saw draw 32 SU. Original saw and Depot survive both upgrades. |
| III · same wheel | Oak → 1 stripped in 79 ticks. Separate stripped → boards run met a full barrel at tick 80 | Each pass takes one supply load and one pickup. Feed the stripped log back and change the exit filter between orders. No automatic return path. |
| IV → V · crew at 64 RPM | 6 logs delivered one tick after the six meals. 5 more from the same planted sapling with zero additional meal. 44 boards in 1,863 ticks from the first harvest | Held Artisan under redstone for 40 ticks with the first logs untouched. Resume delivered both batches. Water remained at 1,000 mB. The Gardener and pot remained in place. |

**Full barrel.** All 27 slots held 64 stone each. The exit reserved one plank and the Depot held five. Saving and reading the exit block entity in place and waiting another 32 ticks preserved both counts. Removing one stack of stone let six boards reach the vacant slot in 48 ticks. The other 26 stacks stayed intact. After 32 more ticks the saw, Depot, supply barrel and both funnels were empty, with no loose items or extra boards. This exercises serialization and recovery under load. It does not boot a saved world.

**Renewal.** Select the Artisan's Crafting recipe `minecraft:oak_planks` and Continuous. The default request for one stops after the first craft. The Gardener harvests and leaves the sapling in place. One watered pot needs 1,800 growth ticks, with 4–6 logs per harvest plus variable leaf drops. Neither crop added a sapling, stick or apple in this run. Keep space for them on later harvests. With the direct recipe that means 16–24 boards per crop before pickup. The original saw could yield 24–36 by collecting and cutting those logs twice instead. The latter range is calculated. Neither route makes a second tree or a fresh planting necessary.

### When the specialist wins

The Advanced Refinery lacks a native oak lane. Attach an identical fresh Artisan to its drawer. Both workers run Continuous with the same named recipe, no tool or XP advantage and 16 plain oak logs each at the same instant. No shared inventory. The unchanged refinery has a 32× drive (core credits 1, 2, 4, 8, 8, 8), a Solar Hearth, 1,000 mB each of water and lava and 256 RPM. Disable rock generation. The control uses test motors. The hall keeps its water wheel and a Gardener at 64 RPM. The pot has no plant in these races. Both sides pay for 16 crafts in one batch and leave zero logs. No fuel or fluid is spent on the planks.

| Artisan drive | Tick 20 | Tick 39 | Tick 77 |
| --- | ---: | ---: | ---: |
| Commissioned hall, Industrial Compact at 256 RPM | 64 | 64 | — |
| Control, Artisan at 256 RPM on maxed plant | 0 | 64 | 64 |
| Commissioned hall, Advanced Compact at 64 RPM | — | 0 | 64 |

Each race ends when both drawers contain 64. Dashes indicate unsampled points. **Use the speed advantage for a queue of construction orders.** At equal RPM the hall saved 19 ticks on one stack. At the guide's 64 RPM it finished 38 ticks behind. A single tree spends much longer growing than either crew spends crafting. Its benefit is unattended renewal. Driving the Artisan faster does nothing to shorten tree growth. The control can also attach a Gardener. This measures delivered crafting work, without claiming exclusive access to automation.

The 256 RPM run with just the usual Advanced Compact stalled. At 24 SU/RPM the Artisan needs 6,144 SU against 4,096 available. The measured fast run uses the permitted 16,384 SU Industrial Compact in that socket, costing four Advanced Compacts, four gearboxes and a bucket of water. The 64 RPM Artisan draws 1,536 SU. The Gardener draws another 256 SU plus the independent 32 SU saw. The max-drive control reports 1,856 SU/RPM for the plant plus 24 SU/RPM for the Artisan. That is installed capacity demand, most of it idle for this order. The 32× core multiplier applies to the plant's own processes. No new output or speed bonus is proposed.

## Replay and integration

Use a disposable NeoForge GameTest instance on Java 21. The local exception here measures physical timing and interrupted transfers before the combined PR. No edits to the common floor, guide, trial, benchmark or refinery are part of this branch.

```sh
sh gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests \
  --console=plain -q compileJava runGameTestServer \
  -PgameTests=sawmill_stock,sawdeliversthecut,automaticsawcollects,gardenersuppliesthenewartisan
```

**All eight required tests passed** on the branch. [Selected server output](measurements.txt) includes the separate wiring trial. The five new tests in [SawmillStockGameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SawmillStockGameTests.java) run in `sawmill_stock:0`. The other three cover existing rotations, automatic stripping and the crew upgrade. Search for `SAWMILL` in the server log. Funnel timing depends on world position and the eight-tick pulse phase. Harvest rolls vary. Assertions use material balances and delivery order.

### Dispatch's integration seam

The slice supplies [SawmillCut](../../../coppermine/src/main/java/dev/zythis/coppermine/SawmillCut.java). [Dispatch confirmed the wiring](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8179452202). The pinned base alone only credits stripping. To reproduce the separate wiring check, compile with the following substitutions for this family and add the sixth test below.

1. In `WorkshopTrial.check` at III allow a single output when `SawmillCut.forFilter(selected) != null`. Keep the existing `exitFilter` handling of mixed or absent selections. In `arm` snapshot `alternate = exitFilter(level, lot, plan.family()) == Items.OAK_PLANKS` for the Tier III saw. Keep the existing per-proof `ProcessBatch` serialization. False or missing continues to mean stripping.
2. Use `SawmillCut.forOrder(alternate).output()` for the saw in `product` and `item == SawmillCut.forOrder(alternate).input()` in `acceptedInput`. Keep the fresh intake → processing → shipment checks and the current exit filter check.
3. In `WorksProduction.sawn` pass `SawmillCut.observed(before, saw.inventory.getStackInSlot(1))` as the receipt item. Preserve the count and input-change guard. A missing or unrelated pair yields no receipt item.
4. Suggested guide text for III is “To saw boards, filter only Oak Planks. Feed one Stripped Oak Log. Leave space for six boards.” For unattended V, specify Continuous. For 256 RPM, specify at least 6,144 SU on the Artisan shaft.
5. Register the reciprocal invocation in a GameTest holder in the same package with `@PrefixGameTestTemplate(false)`.

```java
@GameTest(template = "works_lot", batch = "sawmill_stock", timeoutTicks = 600)
public static void switchingTheExitCannotRewriteBoards(GameTestHelper h) {
    SawmillStockGameTests.switched(h, SawmillCut.BOARDS);
}
```

All six family tests passed in a private compilation using copies of the two shared classes with only those substitutions. The extra invocation requires the wiring. Add five to the required total for this branch or six including that invocation. Keep the combined PR's full CI and review.

In each direction the test rejects a mixed filter, arms one order, changes the filter, ships the other product and reads the exit's saved data back. None of the intake, saw or delivery receipts is satisfied. Restoring the requested filter and feeding the correct material finishes the original order. A mismatched input and rolled output, or an empty stack, also fails recognition.
