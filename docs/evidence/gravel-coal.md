# Coal dust from gravel

## Dedicated server

**Copperline 0.14.0 passed all 84 required GameTests.** In a real run of four powered Create Millstones, 128 gravel produced **128 iron fines, 128 flint and 17 coal dust**. Seventeen is the observed yield for this batch. Each gravel has its own 12.5% chance to produce one dust.

| Check | What the server verified |
| --- | --- |
| Millstone and Crushing Wheels | The loaded gravel milling recipe still takes 250 work units and guarantees one iron fine and one flint. A fixed random stream exercised both dust outcomes. The separate 250-unit crushing recipe still pays iron, copper and zinc fines, plus its existing 10% flint and 5% clay chances. Crushing gravel earns no coal dust. |
| Making ordinary coal | Eight dust in eight separate crafting slots made one plain Minecraft coal with no remainders. All nine arrangements of the empty cell worked. Seven dust, nine occupied cells and eight dust stacked in one cell failed. Dust is outside the vanilla coals tag. One dust and a stick could not make torches. |
| Burning dust directly | A furnace and an Integrated Kiln each received two cobblestone and one dust. Both caught fire, made exactly one stone, ran out of heat and left the second cobblestone. The loaded furnace fuel values were 200 ticks per dust and 1,600 per standard coal. |

The [server log](../../.local/gravel-coal-release/gametests.log) records the crafting and fixed-roll check at line 145, the two appliances at line 170, the real Millstone batch at line 204 and the full suite verdict at line 311. The [dedicated tests](../../demo/src/testmod/java/dev/mycraft/copperline/GravelCoalGameTests.java) log the physical batch's actual dust count without imposing a minimum drop rate.
