# Quarry grit, redstone and postage

## Powered wheels and circuit

The dedicated NeoForge server ran 88 GameTests on the 0.15.0 release sources. All passed. The [two quarry wheel tests](../../demo/src/testmod/java/dev/mycraft/copperline/QuarryWheelGameTests.java) cover the loaded recipes and the following physical chain.

* Two opposed Create Crushing Wheels driven at 128 RPM accepted four cobbled deepslate from a hopper. A second hopper below the wheels collected exactly four gravel and four Redstone Grit in a barrel.
* Four of those actual grits filled a 2×2 crafting grid. Its single matching recipe produced one vanilla redstone with the Boolean `mycraft:quarry_redstone` stamp. Ordinary vanilla redstone had no stamp.
* A survival player placed that dust between a redstone block and a lamp. Placement consumed the dust, and the resulting wire reached strength 15 and lit the lamp. Removing the power source brought the wire to zero and extinguished the lamp.

The recipe manager found exactly one wheel recipe for cobbled deepslate at 250 base processing ticks, and no matching Millstone recipe. Regular deepslate had no crushing recipe. Iron ore, redstone ore and their deepslate variants continued to match their Create recipes and gave no grit or stamped dust. Gravel milling retained its one-in-eight coal dust chance, and gravel crushing retained its iron, copper and zinc products.

## A self-paid shipment in survival

A disposable commands-off survival client ran the 0.15.0 release JAR with SHA-256 `98818958ad520d8b7018acd8044ca44b928a156dcf5198ca0791979b09e23185`. We staged a previously signed and tuned 100-block route, the earlier quest milestones, a loaded Home station and a powered pair of wheels with four cobbled deepslate in their input hopper. The output hopper led directly into the Field station. The fixture did not supply grit, stamped dust, gravel or the comparator.

1. The wheels delivered four grit and four gravel. The player took the grit from the Field station and crafted the postage in the inventory's 2×2 grid.
2. Crouch-using that Quarry Redstone at Field consumed one dust and moved the four gravel Home. The personal manifest read **“Post Office received 4 × Gravel from Deep Quarry.”**
3. The [completed FTB card](quarry-postage.png) offered one comparator. Clicking its reward button delivered one vanilla comparator and marked the team claim complete.
4. The fixture moved the player to Home to inspect the delivery. The player placed the claimed comparator facing away from the station. Its signal strength was one with the four gravel inside, then dropped to zero when the player collected them.

JEI showed [one Crushing recipe for Redstone Grit](quarry-crushing.png), with cobbled deepslate as the input and grit and gravel as its two products. [Connected client observations](quarry-client-receipt.txt).

In the second capture run, the player requested the folio before sending the shipment. After shutdown, its saved written-book pages 12 and 13 contained the station names, quantity and cargo. The receipt crosses a page turn at this book length. An initial check looked for it on a single page and missed it. [Exact pages from the player's inventory](quarry-folio-receipt.txt).
