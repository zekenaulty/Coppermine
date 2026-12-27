# JEI pages, Jade and tooltips

Coppermine adds the following to JEI, Jade and item tooltips.

## JEI

### Machines on recipe pages

A Coppermine machine is listed as a catalyst on a recipe page only if it accepts every recipe on that page. Press **U** on a machine to see its recipes. The Quarry Refinery, Milling Column and Advanced Refinery run Create's crushing, milling, washing and compacting recipes only for their own stone and fines lines, so they are not listed on those pages.

| Machine | Pages |
| --- | --- |
| Quarry Refinery | Refinery Sifting |
| Paired Roll Crusher | Crushing, Milling |
| Advanced Refinery | Refinery Sifting, Crafting, Mechanical Crafting, Smelting, Blasting, Refinery Hall |
| Foundry Support, One-Piece Bedplate | Refinery Hall |
| Hydraulic Washing Chamber | Bulk Washing |
| Integrated Kiln | Smelting, Blasting |
| Mixer Golem | Mixing, Crafting, Mechanical Crafting |
| Press Golem | Pressing, Compacting |
| Artisan Golem | Mixing, Pressing, Compacting, Cutting, Item Application, Deploying, Sequenced Assembly, Crafting |
| Mechanical Assembly Golem | Sequenced Assembly |
| Mechanical Crafting Module | Mechanical Crafting |

Press **R** on a Coppermine Conduit and open **Refinery Hall** to see a draw of 32. The top row and its continuation show what comes out of the supply drawer for your profile. The lower row shows the refinery, both supports and the bedplate that stay installed. Use an empty hand on the right support to [commission and run the Hall](refinery-hall.md).

Create's JEI page ids are named after the machine, not the recipe type:

| Recipe type | Create JEI page |
| --- | --- |
| Compacting | `create:packing` |
| Cutting | `create:sawing` |
| Splashing | `create:fan_washing` |

JEI silently ignores a catalyst registered for a page that does not exist. Before this fix, the Press Golem and Artisan Golem were missing from the compacting and cutting pages for that reason. [CopperlineJEI](../coppermine/src/main/java/dev/zythis/coppermine/compat/CopperlineJEI.java) now registers every Create catalyst. When JEI starts, it checks each page id and logs a warning for any that JEI does not know.

### Pages for things that are not recipes

| Page | Shows |
| --- | --- |
| Field Works | Lava from a Stone Crucible and from a Lava Well (with its rates), and hand sifting with a Fiber Mesh in running water |
| Ada's Supply Shelf | Every `/coppermine shop` offer, with its price in experience points and what unlocks it |
| Garden Pot | Every plant a pot grows, with its soils, whether it needs water, and its growth time dry, watered and with bone meal |
| Omni-Tool Workshop | What each material gives a tool per unit invested, its trait and its core stats, and what each treatment does and costs. The page reads the `omni_material` and `omni_treatment` data maps, so datapack changes appear here |

The Crafting page also shows Omni-Tool repair, with one example for each core material. The repair is a special recipe, which JEI cannot draw by itself. The Advanced Refinery has an information page that explains how to convert a Project Table in place.

## Jade

| Block | Panel |
| --- | --- |
| Garden pots | The plant, its status, how long until it is ripe, the time for a full growth at the current rate (watered, bone meal), and the water level |
| Coppermine machines | The same readout as Create's goggles, shown only when the player is not wearing goggles. With goggles on, Create shows its own panel |

Jade lists each block's inventory itself, through the block's item handler.

Both panels can be switched off in Jade's settings, under Coppermine.

## Item tooltips

| Item | Tooltip |
| --- | --- |
| Omni-Tool materials | The material's name. Hold Shift for what each unit adds, its trait and its core |
| Treatment items | The treatment and how many items one level takes. Hold Shift for what it does |
| Packed machines | What the machine holds, largest first. Hold Shift for the full list. Samples and settings, such as a pot's lock or a golem's target, are not listed |
| Crop and Tree Pots | The growth time dry, watered, and watered with bone meal |
