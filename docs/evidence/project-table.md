# Project Table playtest

## Crafting and storage

The [server tests](../../demo/src/testmod/java/dev/mycraft/copperline/ProjectTableGameTests.java) exercise Minecraft's menu clicks in Survival, the crafting recipe manager, a ticking hopper and ordinary block destruction. They run alongside the [table's own crafting and discovery test](../../demo/src/testmod/java/dev/mycraft/copperline/ProjectTableRecipeGameTest.java) and the earlier Copperline progression tests.

| Test | Observed result |
| --- | --- |
| Ordinary crafting | An oak log made four planks. With the grid empty and unpinned, the same logs in the drawer made nothing. |
| Pinned crafting | A real matching log in the grid was used before drawer stock. Named drawer logs had to match the sample's components. A different custom name remained untouched. Clicking the remembered sample did not yield an item. Only a completed pinned craft earned the workshop advancement. |
| Inventory limits | A result of four would not enter a cursor or inventory slot with room for three. With room for nine planks, shift-click crafted eight, left a single space, spent two logs and stopped. |
| Shaped recipe and remainders | A pinned cake with two of its three required wheat spent nothing. Adding the last wheat produced one cake and exactly three empty buckets, returned to their original drawer slots. |
| Stacked containers | Making sugar from a stack of honey bottles returned one glass bottle per craft. It went to the drawer first, then the player's bag when the drawer was full. With both full, exactly one empty bottle dropped in the world. |
| Two viewers | Two menus previewed the last batch. After one player took it, the second player could not take a duplicate. The same table then made Create's andesite alloy with the registered mod recipe. |
| Storage and breaking | The grid, drawer and exact named pattern survived block-entity serialization. Each of six automation faces exposed 27 drawer slots. A real hopper extracted drawer items and left the crafting sample alone. Breaking the table dropped one table and the exact remaining physical stock, including the named log. No pattern or result preview dropped. |

## Release client

The test ran in its own disposable world and Windows desktop. Its temporary helper sent in-game controls to that process. The owner's game and saves were untouched. [This in-game view](project-table-block.png) shows the table's top and drawer front near a vanilla crafting table.

The client used the placed block, then called JEI's registered transfer handler for a vanilla piston. Its unpinned preview and transfer succeeded. The server received all nine real ingredients from the drawer and backpack. The drawer supplied planks, iron and cobblestone. The player supplied redstone. Clicking the pin button recorded the recipe. JEI then refused replacement of the pinned grid with a user-facing error. Clicking the live output produced one piston. The saved player advancement recorded the witnessed craft at 6:04:47 p.m. Central. The saved FTB team record marked both its advancement task and optional quest complete.

The first client saved and quit. A second Minecraft process reopened the same world with the final 0.5.0 JAR, SHA-256 `af4c8577dba5b91dc0ee4b535ade0d01369f3629681b3fb2f0345ea896346d91`. The player's crafted piston, the two real stacks of planks on the grid, the drawer contents and the pinned pattern all survived. The result preview offered another piston using the available supplies.

[The restored screen](project-table-screen.png) shows the two physical grid stacks, the remembered ingredients and the available result. [Hovering the empty center cell](project-table-pattern.png) showed an iron-ingot guide and counted eleven matching ingots in the drawer. The screenshot was captured at 1440 × 900 with JEI visible.

The connected client clicked **Sort**, pressed **R** over the drawer and middle-clicked a drawer slot. Each action merged split copper stacks. Server checks confirmed the same item counts and components, physical crafting positions and remembered pattern after each sort. Clicking **Unpin** allowed another JEI fill through the final screen. Clicking **Pin** protected the recipe again.

All **17 combined GameTests passed** on December 6, 2026 at 6:08 p.m. Central. The connected-client checks used the normal profile with a separate test-only helper and a stocked workshop. They did not measure the time needed to obtain its ingredients in Survival. The [reusable suite](../../demo/src/testmod/java/dev/mycraft/copperline/) can be run with `gradlew.bat --project-cache-dir .gradle/copper-tests -Pdemo -PcopperTests runGameTestServer`.
