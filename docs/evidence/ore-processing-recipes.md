# Aggregate processing and nugget yields

The pack gives ordinary cobblestone, sand and gravel a powered route to small amounts of metal. Nothing new is placed in the world. A Create Millstone runs the first three passes, Crushing Wheels open copper and zinc, and an Encased Fan blowing through water improves recovery. The unit of payment is a **nugget**. Nine nuggets make one ingot.

## What each machine does

| Machine and input | Certain output | Independent chance output |
|---|---|---|
| Millstone, 1 cobblestone | 1 sand | — |
| Millstone, 1 sand | 1 gravel | — |
| Millstone, 1 gravel | 1 iron sample and 1 flint | 12.5% for 1 coal dust |
| Crushing Wheels, 1 gravel | 1 sample each of iron, copper and zinc fines, plus 1 Clay Dust | 50% for 1 coal dust, 10% for 1 flint and 5% for 1 clay ball (independent rolls) |
| Mechanical Press over Basin, 2 stone + 1 gravel | 1 cobbled deepslate | — |
| Crushing Wheels, 1 cobbled deepslate | 1 redstone grit and 1 gravel | — |
| 2×2 crafting grid, 4 Clay Dust in separate squares | 1 vanilla clay ball | — |
| Crushing Wheels, 1 sand | 1 clay ball | 12.5% for 1 sample of gold fines |
| Fan washing, 1 sample of fines from any of the four metals | 2 washed grains of the same metal | — |
| Furnace or Integrated Kiln, 1 sample of dry fines or 1 washed grain | 1 nugget of the same metal | — |
| Crafting table or Project Table, 9 matching dry fines or 9 matching washed grains | 1 pile of the same material and grade | — |
| Single crafting square, 1 pile | 9 of its original loose pieces | — |
| Fan washing, 1 dry pile | 2 washed piles of that metal | — |
| Furnace, Integrated Kiln, blast furnace or Create lava fan, 1 dry or washed pile | 1 ingot of the same metal | — |

One sample of fines therefore produces **one nugget dry or two washed**. Washing adds a processing step and the furnace then has two pieces to smelt. A washed grain has no washing recipe. Iron and gold pay vanilla nuggets. Copper and zinc pay Create nuggets. The optional gold roll is independent for each sand input. Eight sand give one gold sample on average and can give none.

As a worked batch, nine cobblestone can pass through one mill three times to produce nine iron samples and nine flint. Pack all nine fines for one dry ingot. For two ingots, wash that pile and fire the two washed piles. The loose route pays the same quantity in nuggets. Starting with naturally mined gravel skips the first two mill passes.

The aggregate milling and crushing recipes in the table specify 250 base processing ticks. The pinned Millstone advances by `clamp(floor(abs(RPM)/16), 1, 512)` work units per running tick. At 8 or 16 RPM one item needs about 12.5 seconds, or about 1 minute 53 seconds for nine gravel. A single mill handling nine cobblestone through all three passes needs about 5 minutes 38 seconds of nominal work. Machine handoff, transport, lag and storage affect elapsed time. The furnace recipes use 200 ticks per piece.

## Recipe ownership and compatibility

The audit used the [locked Create artifact](https://cdn.modrinth.com/data/LNytGWDc/versions/UjX6dr61/create-1.21.1-6.0.10.jar), Create 6.0.10 for Minecraft 1.21.1, SHA-256 `ef87fe5709f1ba1f5b8bb20a2925b5afb4669e178fd6d8bf10c167759eefe37a`. The [pack lock](../../demo/mods.lock.json) fixes all eleven external JARs. The [NeoForge dependency declaration](../../demo/src/main/resources/META-INF/neoforge.mods.toml) loads Copperline after Create.

| Recipe ID | Reason for its location |
|---|---|
| `create:milling/cobblestone` | Replaces Create's cobblestone-to-gravel result by the same ID. Reaching gravel now takes two mill passes. |
| `mycraft:milling/sand` | New second mill pass. No unconditional sand milling recipe in the locked JARs. |
| `create:milling/gravel` | Keeps the guaranteed flint and iron sample. Copperline 0.14.0 adds one independent 12.5% coal dust roll to the same recipe ID. |
| `create:crushing/gravel` | Replaces the original guaranteed sand with metal fines and Clay Dust, retaining its 10% flint and 5% clay rolls. The independent 50% Coal Dust roll was added in 0.18.0. Returning sand here would allow a sand–gravel circuit that creates byproducts without more aggregate. |
| `mycraft:crushing/sand` | Adds clay and a gold chance. Create has a sand-crushing compatibility recipe for Ex Nihilo Sequentia, disabled because that mod is absent. Reconcile these recipes before adding it. |
| `mycraft:compacting/cobbled_deepslate` | An unheated basin takes two plain stone and one gravel. The gravel is recoverable on the next wheel pass. |
| `mycraft:crushing/cobbled_deepslate` | Matches only the cobbled block. The 250-tick wheel recipe guarantees one grit and one gravel. Create’s deepslate ore recipes remain in service. |
| `mycraft:quarry_redstone` | Four grit in separate crafting squares make one vanilla redstone with the quarry mark. Its first Field-to-Home freight payment can sign Ada’s commission. [Quarry gameplay evidence](quarry-wheels.md). |
| `mycraft:splashing/{metal}_fines` | Only pack-owned fines match. The single guaranteed result has count two. |
| `mycraft:smelting/{metal}_fines` and `mycraft:smelting/washed_{metal}_grain` | Each smelts one pack-owned item into one nugget. No vanilla ore, raw metal, metal ingot or Create crushed ore is an input. |

The installed wheel controller looks for `create:crushing` first and tries `create:milling` only if there is no crushing match. Thus gravel and sand take their wheel recipes, while wheels working directly on cobblestone can use the new milling result. Fan washing consults the separate `create:splashing` type. Original washing of plain gravel still has independent 25% flint and 12.5% iron-nugget rolls, and plain sand still has a 25% clay-ball roll. Create's crushed-raw-metal washing recipes are also unchanged. The new assay items are absent from common ore, dust and raw-material ingredient tags.

The recipes consume the aggregate being sifted. Collecting more from a cobblestone generator is an intended renewable source, but no assay output returns the cobblestone, gravel or sand that furnished it. Nothing in this addition turns a mined raw metal into extra ingots.

Each of the four metals has four stackable assay items. A dry pile unpacks only into fines, a washed pile unpacks only into grains, and neither a grain nor a washed pile can be washed again. Furnace and kiln recipes take 200 ticks per loose piece or per whole pile. The blast furnace takes 100 ticks per pile. Furnace XP is 0.05 per loose piece or 0.45 per pile. Packing saves firing time and fuel while conserving metal and recipe XP across nine pieces.

The machines are the existing ones. The assay items add no block entity, periodic player scan, resource generator or chunk-loading ticket. For a long-running line, provide storage for the flint and clay as well as the metal products. [Bulk furnace and kiln checks](bulk-assay-furnace.md) and [bulk fan checks](bulk-assay-fans.md) cover the packed route.

## How to check it

All seven [machine regression tests](../../demo/src/testmod/java/dev/mycraft/copperline/OreAssayMachineGameTests.java) passed on the dedicated GameTest server at 21:24 on December 6, 2026. The local run log is `.local/ore-assay/machine-test-4.log`. A powered Millstone and opposing Crushing Wheels selected the pack's recipes. Water-fan washing and furnace smelting paid exactly two nuggets for each of the four metals, compared with one from direct smelting. The tests also inspect the loaded recipe manager for competing matches, exact guaranteed and random outputs, and negative controls for finished grains, nuggets and raw metal. The gold wheel roll is checked from the loaded recipe, so the test never depends on a lucky drop.

All eight original [item textures](../../demo/src/main/resources/assets/mycraft/textures/item) can be regenerated with `python scripts/art/assay.py`. Fines are dark fragments with colored inclusions. Washed material uses cleaner, brighter plates, flecks or rods to distinguish the two routes on belts and in inventory.
