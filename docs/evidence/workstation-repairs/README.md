# Lower Belt drag and compact workstation controls

Deep Cloud QA/Repair · December 25, 2026 · [#484](https://github.com/zekenaulty/Coppermine/issues/484) · [#148](https://github.com/zekenaulty/Coppermine/issues/148) · [#232](https://github.com/zekenaulty/Coppermine/issues/232)

This follow-up uses the known implementation. [The independent playthrough](https://github.com/zekenaulty/Coppermine/pull/540) and [the unrepaired run](../belt-integration-484/README.md) stand separately. No #483 inventory action was in the build.

McBotty ran on a disposable NeoForge dedicated server with a flat world, seed 672941, Minecraft 1.21.1 and JDK 21. The two English clients used 960 × 720 windows with software rendering. QA_Astra used GUI 3 (320 × 240) and QA_Bravo GUI 2 (480 × 360).

| Staged game build | Use | Runtime SHA-256 |
| --- | --- | --- |
| [9312671](https://github.com/zekenaulty/Coppermine/commit/931267145dd45be48953bb05e4102379eaa56de8) | Dedicated server, both clients for drag and Explorer, first Channels pass | `0be6ad4ed22a70024752d57807a665816094a5cc48a3a49776efa902643baa63` |
| [8d77628](https://github.com/zekenaulty/Coppermine/commit/8d776280d2229219f3f1a11f723e5afe6c0330f3) | Final GUI 3 Channels client on the same server. The only additional game change adjusted the reactor header and face strip. | `ad6ad7f46d2f3d1ba83b48a9b46707b5e05fe4ddf0d9f9c4f32f731e1570720c` |

## Lower Belt at a placed Project Table

In Survival, reserve an empty Project Table at (0, −60, 3). Equip each player with a one-page empty Work Belt. Leave the ninth hotbar slot and at least one other hotbar slot free. Remove any other dirt and sand from both players and the area. Use separate evidence directories for repeated runs.

```bash
python3 tools/mcbotty/scenarios/belt_lower_drag.py \
  --alpha runs/qa-client-astra --bravo runs/qa-client-bravo \
  --server runs/qa-server-checks --evidence evidence/drag
```

Each player picked up the ninth stack on the same table's lower Belt tab. Move inside cell 1 before crossing cells 2 and 3. The earlier gesture had reached the first cell's edge before its first movement event. The compact screen omits Reserves, so this probe locates the lower rows from Inventory. The first attempt using Reserves stopped during setup.

| Gesture | Before | Immediately after release | After closing and reopening |
| --- | ---: | --- | --- |
| Astra, left | 10 dirt | 10 in one Belt group, empty cursor | [10 in Belt](left-reopen.png) |
| Bravo, right | 11 sand | [3 in one Belt group, 8 on cursor](right-release.png) | [3 in Belt, 8 in hotbar slot 1](right-reopen.png) |

The old right drag stored one and returned ten. This time all three distinct cells contributed on right drag. The left total alone could also result from one ordinary deposit. The mixed GameTest checks how the left gesture splits between stores. Both clients' holds [overlapped for at least 14.315 seconds](drag.json) over loopback. Each gesture sent three drag events. This measures concurrent input at software rendering speed. Server tick ordering and real network feel remain unmeasured.

The server accounted for all 21 markers, with none in the other player's inventory, the table or nearby drops. Count the saved Belt quantity once. Subtract the ordinary inventory total from the matching count-only clear result to measure the cursor. The bridge lists only the first 256 menu slots, so verify the lower groups using the server data and frames. Separate GameTests cover mixed drawer, grid and Belt deposits, duplicate release and cancellation when targets, tabs or cursor contents change.

## Compact Reactor Channels

On the [disabled reactor fixture](../compact-reactor-148/README.md) at (99, 100, 115), open Channels with a helmet equipped and a Work Belt worn. Compare [GUI 2](gear-2.png) and [GUI 3](gear-3.png). The gear panel now fits beside the page. On both scales, picking up the helmet removed server inventory slot 103. Putting it back restored the exact prior stack and components.

[The first compact capture](intermediate.png) exposed a second obstruction. The toolbar covered Front even after gear became reachable. On the final compact strip, click Back, Right, Left, Top, Bottom and Front in order at y=28. Check the selection highlight as well as the labels. [Right](face-right.png) and [Front](face-front.png) show the return path. [Helmet in hand](gear-held.png) shows the real slot interaction. All six selections responded. A subsequent geometry review extended the title clearance until the title itself clears both toolbar rows. This leaves both captured sizes unchanged. Intermediate heights were checked by geometry only. At 320 × 240 the bottom of the page background still extends below the window. The hotbar and gear slots remain reachable.

## Network Explorer

Use the [47-block branch](../network-explorer-232/README.md). Enter from Item sides with Right E selected and advance to the northern barrel. Select N, right-drag the scene, then select S. Leave through Esc at GUI 2 and Back at GUI 3. Both returned to Item sides with the east selection intact.

| GUI | North | Rotated | South |
| --- | --- | --- | --- |
| 2 | [N](explorer-N-2.png) | [Turn](rotate-2.png) | [S](explorer-S-2.png) |
| 3 | [N](explorer-N-3.png) | [Turn](rotate-3.png) | [S](explorer-S-3.png) |

Both gestures are readable, on two lines at GUI 3. The south tooltip sits to the left of the details. The target face, To off and From white remain visible. The 32-block display limit still applies. All 47 server block records matched before and after at each scale. At GUI 3 the first sample at (115, 100, 112) included an unrelated player reply ahead of the block. With other RCON readers idle a new full sample matched all 47 originals exactly. Serialize server reads even when client input overlaps.

For either layout check, open the indicated screen first, then run the following per client and screen. The script checks widget bounds and captures the frames. The face-strip clicks, helmet round trip, rotation, navigation and server comparisons above are additional checks.

```bash
python3 tools/mcbotty/scenarios/compact_layout.py \
  --game-dir runs/qa-client-astra --evidence evidence/channels-3
```

This checks the two stated sizes and standard English labels. Other languages, toolbar configurations and player judgment of readability remain outside this sample.

## JEI when the bag and grid are full

[Reproduction on #484](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8082885823) · [Owner decision and separate repair #596](https://github.com/zekenaulty/Coppermine/issues/596). This records the behavior **before** that repair.

Use the same GUI 3 client as the final Channels pass. In Survival open the unpinned placed Project Table at (0, −60, 3). Use a separate reset of this fixture for each case.

1. Put one gold ingot in each grid square. In the first case use ordinary clicks, then use the same saved grid for the other two. Leave the preview alone.
2. Give the player 64 each of oak planks, iron ingots, redstone and cobblestone, 30 full stacks of glass, a diamond pickaxe and a single piston in the ninth hotbar slot. All 36 ordinary slots are occupied. No gold in the bag or on the ground.
3. Hover the piston, press R and click the normal [JEI +](gold-transfer.png). Close and reopen. Count bag, grid, saved groups by Quantity and nearby entities. Exclude the output preview.

| Available space | Destination of all nine gold |
| --- | --- |
| One-page worn Belt containing 10 dirt, empty drawer | [Belt](gold-belt.png), with the dirt intact |
| No Belt, empty drawer | [Drawer](gold-drawer.png), one group of nine |
| No Belt, [27 distinct unrelated groups](gold-full.png), one unit each | [Ground by the station](gold-world-drop.png), one entity containing nine |

Each [completed grid](gold-reopened.png) held three planks, one iron, one redstone and four cobblestone. Bag counts were 61, 63, 63 and 60. The 1,920 glass, tool and piston marker were unchanged. All 27 unrelated groups remained in the third case. Server inventory and table records matched across closing. After reopening the third case, a ground read returned `{count: 9, id: "minecraft:gold_ingot"}` and count-only clear found zero gold in the bag. Freeing one filler slot and moving onto the drop restored all nine to player slot 34. No nearby item remained.

The pinned JEI handler accepts a nine-input recipe over nine occupied squares. Its server stow routine can drop leftovers when storage fails. This run recovered everything, but items on the ground can be collected by others or despawn. The owner chose to refuse only unsafe transfers, preserve the grid and explain how to make room. Verify that separately.
