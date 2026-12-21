# The Last Siding

A tree, four heads of wheat and a stone trench sit on a piece of the old railway. Across 104 blocks of open sky, a lamp marks the second siding. Ada left the sites. You have to build the line.

The initial save appears in **Singleplayer** as **Copperline - The Last Siding**. A played copy keeps the name you chose. This separate survival world uses normal difficulty with cheats off. If you have the separate trial archive, extract `dist/Copperline-The-Last-Siding-Void-Trial.zip` inside the new profile's saves folder. The folder named *Copperline - The Last Siding* should contain level.dat directly. Keep existing worlds separate.

Ada's compass can now find natural islands, inhabited villages and vaults in fresh chunks beyond the old railway. Its bearing skips old chunks that were generated without a site. See [Survey sites and new terrain](exploration-sites.md).

![The unplayed starting island in Minecraft](evidence/skyblock-trial/island.png)

## From seeds to a shaft

1. Open the barrel beside spawn. It holds a lava bucket, two spare oak saplings, four wheat seeds, one kelp, four bread and Ada’s book. There are no starting ingots, nuggets, alloys, andesite deposits or machines.
2. Harvest the oak and make a wooden pick. Four mature wheat are planted beside the spring. Replant the seeds. At a crafting table put sticks in the four corners and wheat between them, leaving the middle empty. This makes the Fiber Mesh.
3. The spring already runs down the west side of the stone trench. Place lava in the empty east end. Mine the cobble beside it. Leave the spring’s drop open. The lava bucket becomes your first empty bucket. The pool beside the farm supplies fresh water. If lava is lost, use the island’s ordinary stone, oak, a furnace and a Stone Crucible for recovery.
4. Hold the Fiber Mesh in your main hand with four cobble in your offhand or equipped Work Belt. The offhand is used first, and the belt covers any shortfall. Work it in moving water. The hand assay gives andesite and an iron nugget. Eight assays pay for four hand-crafted andesite alloy. Two alloy make eight shafts, one makes an andesite casing on a stripped log, and one makes a hand crank. A cogwheel, a casing and a stone make the Millstone. An extra hand assay supplies an andesite block that qualifies as that stone, saving the first furnace firing. Put one spare shaft into a water wheel when you have enough planks.
5. Leave room under the Millstone for a crank. Place the crank against the mill’s underside. Drop one cobble onto the open top and turn the crank. Empty-hand use collects the sand. Drop that sand back in for gravel, then the gravel for iron fines. The one-time crew wheel reward in **The Assay Office** bridges to copper and zinc. File the open rolls’ drawing before using them as parts. Renewable wheat supplies woven screens. Sugar cane supplies paper. Grow the starter kelp in a deeper water column for Create belts. Two dirt plus two gravel make four coarse dirt, which a hoe turns back into dirt.

The first pick, mesh, farm and workbench all advance persistent trades. Mining stone, ore and hand-sifting cobble build mining skill (with early copper and zinc nuggets in pockets and stream pans); chopping trees, clearing grass and harvesting ripe crops build harvest skill; crafting, Project Table work, building bridges or workshops, and unlocking machine drawings build your builder’s ledger. Check all three with `/coppermine skills` (or `/coppermine mining`, `/coppermine harvest` and `/coppermine build`). Open `/coppermine shop` to spend vanilla XP points on supplies, alloy, drawers, a Mechanical Drill or a Mechanical Saw without losing rank. [The trade ledgers](mining.md) list every rank, bonus and shop price.

## Follow the survey

The second siding is 104 blocks east of the first. Bridge there and give the dock a barrel and lightning rod so a real shipment can reach it. The lost survey beside its lamp gives the X and Z of a third landing. That landing holds twelve empty End Portal frames. Make the Eyes of Ender through gameplay.

Outside the islands the Overworld generates empty plains chunks. The Nether and the End use their ordinary generators. The Overworld alone has its structures disabled. Nether fortresses can supply blazes, and the return portal and dragon remain ordinary End progression. A normal Nether does not guarantee that every crop, mob or decorative block in the full pack is renewable.

## Test boundaries

The archive contains the untouched spring and an unopened starter barrel. A disposable 0.24.0 server extracted the same map, checked its untouched void, dry lava position, catch landing, dormant ring and farm, and collected five drops from successive native cobblestone generations. Both source fluids remained intact. Native wheat and oak loot and a Nether fortress were checked separately. Server-side evidence used vanilla block checks and loot harvesting in the copy. It did not alter the distributed save.

A native Survival client then opened a separate copy. Starting with the actual crops, tree and barrel, it placed the lava from the bucket, harvested four wheat, crafted its table, wooden pick and Fiber Mesh, and mined 48 renewed cobblestone. Nine hand assays used 36 cobble for nine andesite and nine iron nuggets. Eight of each paid for the four alloy. The ninth andesite supplied the Millstone base. The player grew a reserve sapling into a second oak, made a stone axe, stripped an oak log and applied an alloy for its casing. A hand crank beneath the newly crafted Millstone drove it at 32 RPM. One new cobble went through three native milling passes and the player collected iron fines and flint. The run used scripted movement, pickups and placements, accelerated normal game ticks and controlled the dropped stack’s position over the mill. No starting metal, manufactured parts or first iron fines were given to the test player.

![The first hand-powered mill on the played copy](evidence/skyblock-trial/mill.png)

As a separate gate check the test supplied twelve Eyes of Ender on the played copy. Ordinary Survival interactions filled every frame, consumed all twelve eyes and opened the nine portal blocks. The generated End island contained natural End Stone. The check did not play through blaze farming, craft the twelve eyes or fight the dragon. The [activated gate screenshot](evidence/skyblock-trial/portal.png) shows this disposable test. All twelve frames in the installed starting world are empty.

World SHA-256 is **341f27b1294a9597b7f2b3f7c11911c2e0a2178089866ceded91601269189791**. The [map build and rehearsal utility](../scripts/skyblock_trial.py) always creates a fresh disposable instance. The trial has not been played end to end through every quest, the dragon, replacement wheels and every resource.
