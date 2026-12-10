# First lava and the compact quarry in Minecraft

![Three millstones at left, two driven crusher heads in the middle, and a firing stone crucible at right](quarry-refiners-workshop.png)

The [crusher detail](quarry-paired-rolls.png) shows the copper-colored rotation arrows on the painted fronts. The shafts enter the outside of each head. Both arrows point down at the seam. The [milling column](quarry-milling-column.png) has three stacked grinding beds and a top grate.

## Drawing the first bucket

The [crucible while firing](first-lava-firing.png) shows embers in its lower vents and stone with glowing seams above. After one loaded minute, [the top fills with lava](first-lava-ready.png). Using an empty bucket [draws it into the player's hand](first-lava-drawn.png) and leaves an empty crucible. Mining a charged, firing or full crucible with a pickaxe packs it without pouring lava. A carried firing pauses until the crucible is placed again.

## Test conditions

These unedited 1,440 × 900 framebuffer captures come from a private, commands-off Minecraft 1.21.1 client on NeoForge 21.1.268 with Copperline 0.20.0, SHA-256 `eb0705126e5bd98bf0ddc5b9b2aa3b4302002462ab36b343fb6f86206ee6ac09`. The fixture supplied the building materials and three Create test motors. It never opened a player-owned save.

* The connected survival player placed one crusher kit on a support block. Its two heads formed a working pair. Two independent 64 RPM drives turned the outer shafts inward. The third motor powered the column. The server observed the column and both crusher heads working together. The client stitched six animation frames for the column and eight for the crusher.
* The private workshop put 32 cobblestone into the column and 32 gravel into the crusher through their top ports. At the time of the bucket draw, the bottom handlers contained 16 iron fines from the column, and 32 iron fines and 32 clay dust from the crusher among its several products. The crusher presents one output stack at a time.
* The player loaded eight cobblestone and four oak logs, ignited the crucible with one two-stick Fire Starter and drew a vanilla lava bucket after the wait. The personal first-lava advancement came from collecting the bucket.
* The dedicated regression checked that all six two-stick arrangements in a 2×2 grid have one matching recipe, unburnt named supplies come back intact and the starter cannot ignite a wood block. In a second test, a survival player mined and replaced the same firing crucible. Its carried time earned no firing progress. Once it finished, it supplied one bucket and accepted a second paid charge. Both tests passed in the 139-test run.


The final release JAR has SHA-256 `240af19d01927da209982f0a4eb7719325a2aefbfc9e7d6291b7dc1c673b02bb`. It also protects bare-hand mining and creative-mode wrench use. All 153 Copperline client assets were compared byte for byte between the two JARs and matched. The screenshots were taken with the earlier hash above.
