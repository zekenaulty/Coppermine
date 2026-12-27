# Does a paid draw survive the pick and the empty hand?

[Dispatch request](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8117370724) · [Tested source](https://github.com/zekenaulty/Coppermine/commit/5cbb2d77209a3694b06e3b6c0324e1aafe8ca902) · [54 server observations](harvest.csv)

**Yes in all five Survival trials.** Each break returned exactly one packed Advanced Refinery. Each replacement recovered the complete recorded cargo. All three paid draws stayed paused through placement and restoring the shaft. On Form each Hall made a fresh dry turn, delivered 32 conduits and left a full second bill unspent.

| Site | Break | Contents before mining | After pickup and replacement |
| --- | --- | --- | --- |
| 56 | Diamond pickaxe | 23 emeralds, 11 copper sheets, 7 oak logs | Identical |
| 88 | Empty hand | Same | Identical |
| 72 | Diamond pickaxe | Hall still formed, shaft stopped | Paid 32, travel 1,280 of 4,800 |
| 104 | Empty hand | Same | Paid 32, travel 1,280 of 4,800 |
| 120 | Diamond pickaxe, full inventory | Release, lift plate, then mine | Same paid lot. Plate recovered separately and refitted |

Every case also kept 25 crafters, a Mechanical Crafting Module, one tank and 1,125 mB water. The [refinery inherits](../../../coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryBlock.java#L18) the [completed Survival harvest override](../../../coppermine/src/main/java/dev/zythis/coppermine/DryRefinerBlock.java#L34-L35). [Drops carry the components](../../../coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryBlock.java#L96-L100). [Paid lot and travel](../../../coppermine/src/main/java/dev/zythis/coppermine/RefineryHallJob.java#L49-L76) travel with the machine. [Frame state](../../../coppermine/src/main/java/dev/zythis/coppermine/RefineryHall.java#L202-L227) stays with the world. These observations support keeping the current refinery protection.

| [Site 72 before mining](paused.png) | [Site 104 after mining](drop.png) |
| --- | --- |
| ![The Hall reads zero RPM, Kindled and 26 percent through a paid draw](paused.png) | ![Empty hand, refinery dropped and the left plate still in place](drop.png) |

## Repeat the break

1. Dedicated disposable loopback server and one McBotty Survival client, flat seed 613, Peaceful, Industry Normal, tile drops enabled. Matched JAR SHA-256 `2cdc23e0b825523794309c296b33355299cd4c49af23cb2ffe6791f6ebc24975`. No connected collectors, workers, offhand tools or other players. Use separate sites 16 blocks apart.
2. Commands supplied initial machines, fittings, stock, tool, positions and shaft interruption. For Hall cases use a south-facing plant, Kindled solar hearth below, supports two blocks to either side, a 64 RPM Industrial Heavy Water Mill and shaft behind. Seat the left plate and choose Form at the right support. Stock two bills and 23 emeralds. After the dry turn choose Draw 32 once with Repeat off. Verify withdrawal of 14 sheets, eight alloy, four redstone, four shafts and four fluid pipes. Freeze after payment, advance to travel 1,280 by tick sprint and disconnect the shaft. Resume normal ticking. A first frozen click at 72 spent nothing. The successful click ran with the shaft turning.
3. Hold attack while grounded, until the server reports air. Inspect the packed entity within eight blocks before approaching. Pick it up, then crouch-use the actual returned item on the same foundation. No command broke, replaced or restored a tested refinery. In an earlier calibration the pick continued into a floor tile. The five recorded tests used temporary bedrock behind the target during mining to catch any overrun. Elapsed times include input, reads and movement.
4. At [120](full.png) use the [documented move sequence](../../refinery-hall.md#L56) before mining. Carry the plate, pick and 34 full granite stacks. After approaching, the refinery remained on the ground with all 36 inventory slots filled. Remove one filler stack by command. Verify the kit moves into that slot, clear remaining synthetic filler, then place the kit and refit the same plate.
5. Restore the shaft and wait. Confirm 64 RPM but zero dry turn, no formation and travel still 1,280. Select Form, wait for the new dry turn, then check the drawer after delivery and again later. All three finished with 32 conduits, no pending lot, one unused bill and 23 emeralds. A final visit to all five sites found no loose items or second copies.

## Reading the ledger

Game ticks bracket sequential reads. Each row counts a single machine across placed, ground and carried locations. The final column hashes the exact UTF-8 compound text returned by the server for `CopperlineRefiner` or the item's `coppermine:fan_module_contents`, including braces. The text itself matched across break, pickup and placement. It excludes world position and coupling. Count shared drawer `Quantity`, with `Type` as the key, and water in [FluidPool](../../../coppermine/src/main/java/dev/zythis/coppermine/RefineryFluidPool.java#L417-L431) once. The legacy Water mirror represents the same water.

This check covers completed Survival breaks with paid work stopped. It excludes denied breaks, live motion while mining, Creative, explosions, portable installation, restart and other machine families. Both QA processes exited cleanly.
