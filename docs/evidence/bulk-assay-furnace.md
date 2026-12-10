# Bulk assay packing and furnace checks

**Passed on Copperline 0.13.0.** The December 6, 2026 dedicated NeoForge run passed all 81 required GameTests. In the [local server log](../../.local/assay-pile-release/gametests.log), line 282 records the pinned table's nine iron piles and eight ingots from each of the three appliances. Line 285 records the four-metal, two-stage recipe check. Line 341 records the complete suite result.

The assay starts with one metal and one processing stage. Nine matching fines or nine matching washed grains fill a crafting grid and make one pile. The pile can be unpacked to its original nine pieces. For each metal, nine loose pieces pay nine nuggets in a furnace. A pile pays the same metal as one ingot for one cooking cycle. Washing a dry pile first yields two washed piles.

## What the dedicated tests check

| Server GameTest | Evidence |
| --- | --- |
| `ninePiecesKeepTheirMetalStageAndTotalExperience` | Queries the loaded recipe manager for iron, copper, zinc and gold at both stages. Assembles each packing and unpacking recipe, checks its remainders, and verifies that the matching ingot splits into nine nuggets. A short grid, nine pieces in one cell, mixed metals and mixed stages all fail to pack. Each dry pile washes into two corresponding washed piles. Washed piles have no second wash recipe. |
| `pinnedTableFeedsAFurnaceAndOneCoalSmeltsEightPiles` | A pinned Project Table starts with 81 loose iron fines across its grid and drawer. A real hopper pulls the nine newly crafted piles into a furnace. Alongside it, a stocked Integrated Kiln processes washed zinc piles and a blast furnace processes washed copper piles. Each appliance receives nine piles and one coal. |

The recipe check reads the actual cooking time and experience values. A regular furnace uses 200 ticks per pile, a blast furnace uses 100, and either earns 0.45 recipe XP, equal to nine loose smelts at 0.05 apiece. Minecraft awards furnace XP when a player collects eligible output and rounds fractional payouts. This check does not count spawned XP orbs.

The transport check samples the machines at tick 250 and again at tick 1,740. The early checkpoint expects one iron and one zinc ingot, and two copper ingots in the blast furnace. The final checkpoint expects eight matching ingots and one unpaid pile per appliance. It checks that the Project Table has no remaining physical fines or buffered crafted output and that the feeding hopper is empty.

The test class is [BulkAssayGameTests.java](../../demo/src/testmod/java/dev/mycraft/copperline/BulkAssayGameTests.java). Passing checkpoints write `BULK_ASSAY_MATRIX` and `BULK_ASSAY_COAL` to the server log. Powered water and lava fan coverage is tracked separately.
