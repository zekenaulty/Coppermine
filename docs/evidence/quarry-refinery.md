# Quarry Refinery and Milling Column outlets

## What came off the shaft

A standard compact water mill over a working flume drove one Quarry Refinery at 32 RPM. The network read 768 of 1,024 SU. At 64 RPM, 1,536 SU exceeded the same generator's capacity and work stopped. Returning to 32 RPM resumed the line. A redstone signal also paused the machine without losing the charge.

At 64 RPM with enough power, a single cobblestone reached its crushed payout after 141 ticks. The reference fixture used two real Create Millstones and two real Crushing Wheels, with immediate transfers at the process boundaries. It also took 141 ticks. This is a one-item processing comparison. Belts, hoppers and full buffers change throughput in a workshop.

Four cobblestone passed through real hoppers into a bottom barrel. It received four iron fines, four copper fines, four zinc fines and four Clay Dust, plus the outcomes of the native chance rolls. An obstructed nine-slot output held 576 items. A test packed and reloaded the machine with a paid roll awaiting discharge, then cleared the obstruction and reconciled all five batches.

## What the filter controls

The column can stop at sand or gravel, or keep its numbered pass orders. A sample splits real stock between the bottom and rear. The server checks the held inventory entry, distance to the column and edit permission. The sample remains in the player's pack. A blocked flint output left 64 iron fines available for collection. Packing and replacing the column preserved the order, sample and remaining products.

A mounted brass funnel respected the column's split and its own filter. It transferred flint onto a Create Depot while iron fines were reserved for the bottom. Clearing the sample closed the rear to that same installed funnel. Reversing the split reopened the rear, and the funnel recovered the original iron fines once.

## At the workshop

The [private workshop run](quarry-refinery-client.md) used 24 cobblestone from the existing drill line, an empty barrel and a standard water mill at 32 RPM. The barrel collected 24 each of the three fines and Clay Dust, plus 15 Coal Dust and 5 flint in this run. The player left the gravel sample in the hotbar while configuring the separate Milling Column.

[See the connected refinery](quarry-refinery/workshop.png) or [open the in-game column controls](quarry-refinery/milling-outlets.png).

## Release compatibility

The previous 55 quest records retained their IDs, dependencies, task IDs and reward IDs. All 203 previous Copperline recipe and advancement files and Create recipe overrides were byte-identical between 0.22 and 0.23. The eleven external pins were unchanged. A disposable copy of the 0.22 workshop produced fresh copper, zinc and iron nuggets after upgrade. The 0.23 exported pack started with seven chapters and 56 quests.

A real Project Table fabricated the column, empty crusher and combined refinery. An attempted craft using a crusher carrying 47 gravel returned no result and left the kit intact. The quest paid the crew its two hoppers exactly once. All **161 required GameTests** passed in a fresh dedicated test world and all **17 quest-authoring tests** passed. The test world used [one early mod-loading thread](ftb-gametest-bootstrap.md) after a parallel test boot lost an FTB packet registration. The exported pack booted with normal settings and shut down cleanly. ZIP SHA-256 was `45cfd7039a11ee79fb40cadef383874a781668c88f49650e89874c4f303f90bf`.

For setup and outputs see [Take the quarry to a second site](../quarry-compaction.md). Reproducible server fixtures cover [processing and packing](../../demo/src/testmod/java/dev/mycraft/copperline/QuarryRefineryGameTests.java), [the column controls](../../demo/src/testmod/java/dev/mycraft/copperline/MillingOutletGameTests.java), and [an actual extracting funnel](../../demo/src/testmod/java/dev/mycraft/copperline/MillingFunnelRoutingGameTests.java).
