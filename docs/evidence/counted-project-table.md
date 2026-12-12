# Counted supplies in the Project Table

The supply drawer gives each exact item variant one address. A group stores a one-item sample plus an integer quantity. Its capacity is the table's stacks per slot (four, plus every fed Storage Matrix) times the item's stack size, up to the int range. Earlier versions capped it at 32,767; a group loaded above its capacity keeps every item, is withdraw-only until it drops under capacity, and is never rejected on load. Menus send counts as two 16-bit halves, because vanilla menu data is 16-bit. Cursor stacks, items passed to automation and the nine real crafting squares keep normal stack sizes.

## Upgrading a real workshop

In a disposable survival client running the released 0.20.0 JAR, two equivalent tables were stocked with **1,745 ordinary dirt** split across 28 slots, seven named dirt, iron, oak logs, an installed drawer and a pinned oak-log recipe. One table stayed in the world. The player mined and collected the second.

Loading the same save in 0.21.0 and placing the packed item gave each table its original 54-slot capacity and pinned recipe. Each had one 1,745-item slot for ordinary dirt. The named sample stayed separate. From the native screen, a left click moved 64 to the cursor and reduced the displayed total to 1,681. Clicking a vacant slot with the same 64 restored the original group to 1,745 and left the vacant slot empty. Sorting showed four groups, with the seven named dirt next to their ordinary counterparts.

[Drawer overview](project-table-counted-overview.png) · [Exact quantity on hover](project-table-counted-supplies.png)

A physical mouse drag then split 64 dirt evenly between the crafting grid and a vacant drawer cell. The grid held 32, the original dirt group held 1,713 and the cursor was empty. The client ran the shipped JAR with SHA-256 `6b600b5e21f6c9ebe5ad598c01b212097d4d9e4eeffb92f50ee78c7aa1237bde`.

The old packed item is preserved as a [362-byte binary test fixture](../../demo/src/testmod/resources/fixtures/mycraft/project_table_0_20_0.nbt). It contains the picked-up item alone. No player save or profile was packaged.

## Recipe and inventory checks

* [Legacy upgrades and hoppers](../../demo/src/testmod/java/dev/mycraft/copperline/GroupedDrawerUpgradeGameTests.java) placed the old item in a new test world, moved a nine-page table containing 24,057 custom-stack dirt, and recovered all of it in legal withdrawals. A real hopper could still add dirt with all 27 item types occupied.
* [Menu interactions](../../demo/src/testmod/java/dev/mycraft/copperline/CountedDrawerMenuGameTests.java) used two viewers, drag, hotbar swaps, drops, exact-component variants and JEI transfers, including cancellation after removing a partial recipe.
* [Craft payments](../../demo/src/testmod/java/dev/mycraft/copperline/ProjectCountedCraftGameTests.java) alternated forty cakes between the player and the automated output. They consumed exactly 120 matching milk buckets, returned 120 empty buckets, and preserved the five differently named milk buckets.
* [Container behavior](../../demo/src/testmod/java/dev/mycraft/copperline/TableCountedWindowGameTests.java) covered raw vanilla stack references, blocked transfers, cap enforcement and edits to item components.

Earlier releases cannot read counted drawer data. Restore a pre-upgrade backup if returning to an earlier release.
