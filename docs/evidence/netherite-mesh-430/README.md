# The Netherite Mesh in game (#430)

`tools/mcbotty/scenarios/netherite_mesh.py`, run on a disposable Superflat server on Normal with a survival player who wasn't an operator. The first four checks ran on `dddc9702`, whose mesh code and cards match main. The refinery check ran on this change's build, `a32c941f`.

| Check | Result |
|---|---|
| Quest cards | All seven Quarry Works cards open in order, from Fiber to Netherite, each after the one before it is complete ([cards.webp](cards.webp)). The Netherite card shows the first-netherite cost, the full route to an ingot and the rates |
| JEI | The mesh is a Diamond Mesh with two netherite sheets, as its card says. Ancient Debris shows the nine-fleck craft, the fleck's uses lead there, and Netherite Scrap shows debris being smelted ([jei.webp](jei.webp)) |
| Hand sifting | 16 rinses used exactly 64 gravel and gave the lower tiers' finds. No fleck turned up, which is the usual result for 16 rolls at 1% |
| Quarry Refinery | Using the mesh on the front fitted it, and the block shows the netherite weave |
| Advanced Refinery | Using the mesh put it in the seventh bay, "Nth", and made it active. 19 flecks from a hopper became 2 Netherite Scrap with 1 fleck left |

[in-game.webp](in-game.webp) shows the quarry (empty on the left, fitted on the right), sifting, the Plant screen and the finished scrap. [report.json](report.json) has the readings.

## Fixed here
Captions over inactive mesh bays on the Plant screen were brown on dark green, a contrast of 1.02:1, so only the active one could be read. They now use the light paper color, 5.93:1 ([captions.webp](captions.webp), before and after).

## Not covered
- Finding a fleck by hand in a client. The GameTest `gravelFindsAFleckInAboutOneRollInAHundredAndMasteryCanDoubleIt` covers the odds.
- The cards and JEI on Easy, Expert and Extreme in a client. GameTests check that no profile replaces these recipes.
- The Work Belt's and companions' seventh bay.
