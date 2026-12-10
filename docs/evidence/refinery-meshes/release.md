# The clean gravel outlet and the island release

## Reproducing the reported contamination

On the published 0.23 jar, a fresh standalone column delivered only gravel for Pass 2 or Gravel with clean cobble. With two previous mixed batches and one already in progress, both settings delivered two gravel, three iron fines and three flint into an initially empty barrel. The unwanted stock came out of the column after the switch. A stored sample was separate from the processing order.

In 0.24 either selection locks the bottom port to gravel immediately, including on item handlers cached before the change. The same dirty trials delivered exactly two gravel. Old fines and flint were still recoverable from the rear. Tests also checked Pass 1 and Sand, packing and relocation, blocked storage, the mixed order and unchanged default stock. The combined refinery's grade orders bypass the rolls and any fitted mesh. [Native grade tests](../../../demo/src/testmod/java/dev/mycraft/copperline/MillingGradeGameTests.java) · [Combined machine](../../../demo/src/testmod/java/dev/mycraft/copperline/QuarryGradeGameTests.java)

## What was exercised

- The [packaged client](README.md) processed measured cobble batches through fiber, copper and brass on one water-driven shaft. The server-synced JEI pages showed all three recipes. A mesh swap returned the original item, including its components. A half-worked recipe retained its order. A full outlet retained the paid result through a move.
- The real hand tool in a horizontal current spent four cobble and paid one andesite and one iron nugget. A repeated click before its cooldown, a reversed hand, another mesh, insufficient cobble, source water, a straight fall and denied permission all left stock unchanged. The [island run](../../skyblock-trial.md) crafted its own tools and produced its first fines in a working Millstone.
- The real Basin press made eight pellets from 64 Coal Dust and eight flint. A furnace fired the eight. In a cold Basin the second press spent nothing. After an ordinary coal heated the Blaze Burner, its next successful stroke spent eight fired pellets and one quartz to deliver exactly one diamond.
- A clean 0.23 workshop copy kept its existing 24 each of iron, copper and zinc fines and Clay Dust. The upgraded existing bare refinery retained Full line mode. Three additional cobble brought each count to 27. The user's playing world was never modified for these tests.
- All 174 required dedicated GameTests and 17 quest-authoring tests passed. The export loaded seven chapters and 61 quests and shut down cleanly. The 56 earlier quests kept their IDs, dependencies, task IDs and reward IDs. The 174 previous recipe and advancement JSON files checked across Copperline and the Create overrides and all 11 external pins were unchanged. The 0.24 pack ZIP SHA-256 is `855f53003444cc86e8c45b20565c2aec307a951e3531317ee580c15d4a33ef77`.

For the play route, see [From a handful of stone to a diamond](../../refinery-meshes.md). The start and later machinery were exercised separately. A full uninterrupted survival campaign and exhaustive obtaining of every block remain untested.
