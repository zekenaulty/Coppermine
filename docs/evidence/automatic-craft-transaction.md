# Crafting through the Project Table output

An extractor can request up to **one recipe batch** per call. With a pinned log-to-four-planks recipe, a request for one plank pays for one whole log and leaves three planks inside the table. The next extractor sees those three paid items. Unpinning, replacing the recipe in a data pack or changing the limited-crafting rule cannot take them away.

## What the table pays

The [craft planner](../../demo/src/main/java/dev/mycraft/copperline/ProjectCrafting.java) resolves every pinned cell to a real item, including its exact components. It reserves the matching grid position first, then other matching grid stock, then the installed drawer pages. The [automatic transaction](../../demo/src/main/java/dev/mycraft/copperline/ProjectAutoCraft.java) plans the input deductions and all recipe-defined remainders together. A bottle or bucket first tries its actual source slot, then the drawer. If even one remainder cannot fit, the output face offers nothing and leaves all stock untouched.

The table commits the deductions, remainders and any finished items left from the batch in a single inventory update. A manual craft and an automated craft share a per-table guard. Reading the output or simulating a pull returns a separate stack, pays no ingredients, and fires no crafting callbacks. Each actual pull rechecks the current recipe, stock and available space. Real machine crafts use the standard system crafting hook without a player or advancement award.

## Recipes requiring a player

| Situation | Output-port behavior |
|---|---|
| Project Table integration plan | Personal mastery remains with the player who uses the interface. Pinning the arrangement does not grant it to a pipe. |
| `doLimitedCrafting` enabled | Recipes that require the player’s recipe book stay manual. Vanilla recipes marked special retain their ordinary exemption if their output can be predicted safely. |
| Map scaling or locking | These need a new world map identifier. The port declines them before previewing or spending anything, so polling cannot allocate map IDs. |
| An added mod overrides the item’s post-crafting hook | The port declines this item when it cannot certify the hook's effect. A new integration can provide support once its final components can be simulated faithfully. |

For physical hopper, funnel and connected-screen observations see [the transport report](table-extraction.md). The [transaction GameTests](../../demo/src/testmod/java/dev/mycraft/copperline/ProjectAutoCraftGameTests.java) also cover exact named variants, full storage for bottle returns, nested access, map IDs, limited crafting, and a data-pack recipe with the same identifier and different output components.

## What counts as an extraction

The [NeoForge item handler](https://github.com/neoforged/NeoForge/blob/1.21.1/src/main/java/net/neoforged/neoforge/items/IItemHandler.java) lets transport inspect a slot, simulate a quantity or withdraw it. Its [hopper implementation](https://github.com/neoforged/NeoForge/blob/1.21.1/src/main/java/net/neoforged/neoforge/items/VanillaInventoryCodeHooks.java) checks whether one item fits before it requests a withdrawal. A [Create funnel](https://github.com/Creators-of-Create/Create/blob/mc1.21.1/dev/src/main/java/com/simibubi/create/content/logistics/funnel/FunnelBlockEntity.java) can also test its filter and the receiving belt or depot. At the Project Table, only the withdrawal pays for a recipe. A transport that requests a real withdrawal takes ownership of those items. The table cannot see what the transport does with them afterwards.
