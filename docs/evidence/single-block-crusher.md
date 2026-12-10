# The one-block Paired Roll Crusher

Open **Singleplayer → The Quarry Works - Compact Crusher** to visit the converted line in Copperline 0.22.0. The unconverted workshop and your survival world remain separate. For another installation, extract [the converted workshop ZIP](../../dist/Copperline-Quarry-Works-0.22.0-world.zip) into that profile's `saves` directory.

The gearbox in the 0.22.0 crusher drawing drives two rolls inside one housing. Place one kit, connect a shaft to either side collar, feed from the top and collect below. Both directions of rotation draw material inward. Both collars belong to the same axle, so use just one branch when connecting it to an existing drive.

![The open twin rolls of the working one-block crusher](one-block-crusher/rolls.png)

The feed hopper was lifted for this in-game photograph. The two rolls are working on gravel from the quarry's own meter. [Watch both roll surfaces move](one-block-crusher/running.webp) or [see the housing with the hopper installed](one-block-crusher/in-line.png).

The recipe still uses **two Create Crushing Wheels, one gearbox, one chute and one andesite casing**. At 64 RPM the two wheels together need **1,024 SU** with the pack's defaults. The space saving comes from housing both rolls and their reversing gears in one block. You can reuse your compact water mill, feed hopper and collection barrel.

## Moving an existing crusher

You can leave the original pair running on its two counter-rotating shafts. To convert, load both heads, stop the drive, and mine either head. Place the recovered kit over the output hopper, put the feed above that same block, and connect one of the side collars. Remove the redundant reversing connection before restarting. The kit carries intake, partial batches and products already rolled. An empty new kit stacks. A kit carrying stock occupies a slot of its own.

## What was tested

* A stock copy of the released 0.21.0 Quarry Works save loaded on the exported 0.22.0 pack. Its original paired heads at **28, 74, 22** and **29, 74, 22** stayed in place. The output barrel advanced from 14 iron, 14 copper and 12 zinc nuggets to 16, 16 and 14 with the original drive.
* A separate test loaded the block states and pair identifier from the published map. It ran eight gravel through the old pair, then mined a head after the products had been rolled but before ejection. The kit was placed as one block and its block entity was saved and reloaded. A reversed shaft released the same items and counts exactly once. The adjacent crusher stayed intact.
* The 83 pack recipe JSONs in the previous and new release jars matched byte for byte. The quest keeps its original advancement and gearbox reward.
* With actual Create wheels beside the one-block crusher, a stack of 64 cobbled deepslate took **541 game ticks at 32 RPM, 271 at 64 and 136 at 128** in each machine. The crusher consumed 1,024 SU at 64 RPM and 2,048 at 128. The full dedicated suite passed all 155 tests.

The [recorded test results](one-block-crusher/verification.txt) include the timing comparisons. The [quarry operating guide](../quarry-compaction.md) covers the two-pass gravel order and the separate stress budget for the Milling Column.
