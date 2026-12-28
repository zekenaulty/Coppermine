# Work Belt bulk storage with a delayed connection (#482)

The delayed client briefly showed **13 oak logs** while the server already stored **26**. The count caught up without another click. Both runs ended with the same items in the same slots, including after closing the workbench and reconnecting.

| Direct after both clicks | Delayed, first update | Delayed, settled |
| --- | --- | --- |
| [![26 oak and 20 stone](ordinary-double.png)](ordinary-double.png) | [![13 oak, with 7 and 6 still visible](delayed-double-early.png)](delayed-double-early.png) | [![26 oak after the display catches up](delayed-double.png)](delayed-double.png) |

The floating stack is 20 stone on the cursor. The separate stack of four oak logs is named *Keepsake*. It stayed in its inventory slot through both runs. [Final workbench after reopening](delayed-reopened.png) · [Server counts, timing and saved inventory](readings.json)

## What was measured

One Survival client, one disposable flat dedicated server, seed 482, Peaceful. Both ran the unchanged release build from [93dbd3df](https://github.com/zekenaulty/Coppermine/commit/93dbd3df52da904ec117941215fc1353ebfea7da), JAR SHA-256 `4993122e46e77a6f6712aca9b4f22b74bbd910f2575a6b3d105452aa3c5ff341`. The client used the existing inventory trace flag. The player had operator rights for fixture setup. All gestures used ordinary mouse and key input.

The first connection was direct. The second went through a loopback FIFO relay that scheduled each stream read for forwarding 145 ms later in its direction. It preserved byte order and allowed consecutive reads to be in flight together. No host network settings changed. The independent server console and client controls remained direct.

| Relay direction | Stream reads | Median added delay | 95th percentile |
| --- | ---: | ---: | ---: |
| Client to server | 286 | 145.78 ms | 148.35 ms |
| Server to client | 707 | 145.74 ms | 147.79 ms |

These are queue times to write submission. They exclude rendering and server processing. The relay recorded a connection interruption during intentional logout. The server logged a normal disconnect. A direct rejoin verified the same belt and contents.

## Reproduce the comparison

1. Set Belt storage to Left Alt, as in [the binding trial](../belt-store-binding-482/README.md). Prepare a disposable dedicated server with `--level-type minecraft:flat --seed 482` for the [server comparison](../belt-store-views-482/README.md). Place a Project Table at (0, −60, 3). Clear the disposable player's starter gear. For each run fit a fresh held belt with a Stabilized Foldstone Fitting, Project Table and Barrel Drawer, and leave out Storage Matrices. Use the stock layout in `tools/mcbotty/scenarios/belt_store_all.py`. Add four renamed oak logs at inventory.13.
2. Open the belt workbench. Hold Alt and Shift and click the 10 oak at inventory.0 once. Pick up the 20 stone from hotbar.4. Hold Alt and Shift and double-click the 3 oak at inventory.4, menu slot 41. The first click empties the slot. The second must also store 7 at inventory.8 and 6 at hotbar.2. Keep the cursor occupied until closing.
3. Close and reopen. Check that all 20 stone came back. With the menu closed, restock inventory.0 through .3 with 64 plain oak each and hotbar.2 with five. Double-click inventory.0 with the same modifiers. Click the remaining 26 at inventory.3 four more times with the modifiers. Close and reopen.
4. Put five stacks of 20 glass in inventory.14 through .18. Reopen, hold Alt and Shift, click inventory.14 six times rapidly, release and close. Compare the same belt after reopening, after reconnecting and, for the delayed run, in the stopped player save.

| Check | Actual server stock in both runs | Outside the belt |
| --- | --- | --- |
| Single, then double | 10 → 13 → 26 plain oak | 4 named oak and 16 birch unchanged. All 20 stone returned on close. |
| 230 spaces left | 26 → 90 → 256 plain oak | 26 in inventory.3 and 5 in hotbar.2 |
| Four clicks at capacity | 256 plain oak | Same 31 plain oak |
| Six quick clicks | 0 → 20 → 100 glass alongside 256 oak | No glass left in the player's inventory |

After closing the workbench, a separate server check with `execute unless entity @e[type=minecraft:item]` returned `Test passed` in the direct and delayed runs and after the final rejoin. No dropped item entities were present at those checks.

The independent server reads sampled the held item's `Stock` entries, including `Quantity`, `Type` and components, and all source slots. The bridge's slot preview caps counts at 64. The workbench itself shows the full amounts. The screenshots show cursor custody, checked again by the return on close. The belt identifier matched within each run.

Elapsed times start at the first mouse command. For the double-click, the client reported actions 169 and 553. Direct reads first saw 13 at 110.1 ms and 26 at 248.5 ms. Delayed reads first saw 13 at 243.8 ms and 26 at 445.7 ms. The early delayed capture started at 455.5 ms and still showed 13. The read times include polling. They do not timestamp individual packets or exact server ticks.

The last save at tick 8,910 matched the delayed belt, item components and source inventory after verified shutdown. This comparison covers a held workbench with a fixed local delay. Packet loss, fluctuating delay, external connections and the owner's own check remain outside this result.
