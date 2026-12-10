# Copperline inventory sorting test

The December 6, 2026 client test used Copperline 0.3.1, Minecraft 1.21.1, NeoForge 21.1.268, JEI 19.76.1.484 and Inventory Tweaks ReFoxed 1.4.0. The sorter JAR matched the [demo lock](../../demo/mods.lock.json). The nine Copperline production class files and sixteen non-manifest resources in the test client matched the release JAR byte for byte.

## How the test ran

A disposable integrated-server world ran inside a separate Windows desktop that was never switched onto the user's screen. The client had its own project, Gradle home, build, configuration and save. A temporary test class called Minecraft's keyboard and mouse handlers inside that process. It selected the actual rendered controls, let normal mod handlers and networking run, and then checked the server's containers. No OS input was sent. The test class is absent from the release.

Each case began with split stacks of 8 and 5 andesite, four string, and a custom-named diamond in each inventory. Each of the nine hotbar slots held a different number of torches. A successful sort had to combine the andesite into a stack of 13, preserve every item's count and components, and leave both the hotbar and the other inventory in their original order. The JEI cases required unchanged contents and slot order on both sides.

The first fixture replaced stocked containers between inputs and nearby players could pick up the dropped items. Its series was discarded. The corrected fixture emptied the old container before replacement and removed loose fixture items before measuring.

[The running chest screen](inventory-sort-buttons.png) shows the external inventory sort button beside the top grid and the player sort button beside the lower grid. The upper button is highlighted. JEI occupies the space to their right. The standalone player inventory showed one sort button. Quick stack, mass drop, quick view and automatic refill were all disabled in the effective client configuration.

## Results

**21 of 21 cases passed.** The corrected run finished at 4:13 p.m. Central and the test client shut down cleanly.

| Input and location | Cases | Observed result |
| --- | ---: | --- |
| Sort buttons | 4 | The standalone inventory button sorted the bag. In a chest, the upper and lower buttons sorted their respective grids. The upper barrel button sorted the barrel. |
| Stock keyboard shortcuts | 4 | Backslash sorted the bag from its own screen and from a chest. Grave accent sorted the external storage in both a chest and a barrel. |
| Middle mouse | 5 | The hovered grid sorted in the player inventory and on both sides of the chest and barrel screens. |
| Copperline R | 4 | The hovered player bag, chest or barrel sorted. Inside the chest screen, moving between its upper and lower grids changed the target. |
| Focused JEI search | 1 | The external and player shortcuts did not rearrange either inventory. The search field accepted the typed R. |
| R over a JEI ingredient | 1 | JEI opened its recipe screen. Both inventories retained their original order. |
| R in an empty screen margin | 1 | Both inventories stayed unchanged. |
| Rebind the Copperline shortcut to F6 | 1 | The registered mapping sorted the bag with F6. The test restored the original binding afterward. |

This test covers Survival inventory and ordinary single chests and barrels in an integrated server. Modded machine menus, double chests, creative inventory, multiplayer latency and previous user keybindings were outside the sample.
