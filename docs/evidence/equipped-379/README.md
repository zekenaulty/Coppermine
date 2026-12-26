# Equipped copper repair with a full bag

[Assigned #414 check](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8091219948) · [#379](https://github.com/zekenaulty/Coppermine/issues/379) · [22 observations and stopped save](counts.json)

**The server protected both equipped tools and their payments.** A player who filled the last free slot after receiving a quote could still press **Repair · 1**. That first click refused the repair and refreshed the warning. After making room, one new click repaired the same tool in place, consumed one copper ingot and returned eight copper nuggets.

| Stage in one menu visit | Occupied slots | Payment on bench | Actual durability | Preview | Player nuggets |
|---|---:|---:|---:|---|---:|
| Already full when quoting, offhand control | 36 | 1 | 179/180 | Empty, Apply disabled | 0 |
| Room available | 35 | 1 | 179/180 | 180/180, Repair enabled | 0 |
| Last space filled after quote | 36 | 1 | 179/180 | 180/180, Repair still enabled | 0 |
| After pressing Repair while full | 36 | 1 | 179/180 | Empty, Apply disabled | 0 |
| Two stacks combined | 35 | 1 | 179/180 | 180/180, Repair enabled | 0 |
| One retry, then close and reopen | 36 | 0 | 180/180 | Empty, Apply disabled | 8 |

[Offhand](off.webp) and [main hand](main.webp) each show the equipped item, first valid quote, full bag with earlier quote, refusal, recovered quote and payment result. Read left to right, top to bottom. [Controls](controls.webp) shows the initial offhand refusal before and after pressing the disabled control, then both reopened benches. The make-room tooltip reads “Make room for 1 stacks of change”. At GUI 2 the inline version cuts off the last word. These are display observations.

## Reproduction

December 26, 2026. [Main 5282911e](https://github.com/zekenaulty/Coppermine/commit/5282911e0330726dfea11caf859ad9096f08ba34), release SHA-256 `7136155b97fed3ba8692af43e65468e5288f45f1d669a4056346d253f75e616e`. Coppermine 0.41.0, Minecraft 1.21.1, NeoForge 21.1.268. Private flat dedicated world, seed 379, Normal industry, Peaceful, one Survival client. [McBotty](../../../tools/mcbotty/README.md), 1280 × 720, GUI 2. Console setup and readbacks, client menu clicks.

1. Clear starter items and Curios. Place a Project Table with Toolmaking. Equip a fresh Copper Omni-Tool with one damage in the offhand. Wait for its ID. Choose More → Equipment → Equipped item. Confirm Off hand and 179/180.
2. Fill all 36 ordinary inventory slots with two copper ingots in one stack, 33 full stacks of stone and two stacks of 32 stone. Move **one** ingot to Material. The other stays in the bag. Check the warning and disabled Apply. Combine the half-stacks by ordinary clicks and wait for the preview.
3. Read cost and return on the preview. Split a full stone stack to occupy the free slot and finish with an empty cursor. Click the still-enabled Repair. Check the warning, payment, tool and nearby drops. Combine stone again. Wait for the quote to return, then click Repair once. Check the actual equipped item before closing. Reopen Equipment and verify the same target and inventory.
4. Deposit the eight nuggets and 64 stone in a separate chest. Leave the repaired offhand tool in place. Equip a different one-damage Copper Omni-Tool in hotbar index 6 and select it. Split stone to start with a full bag. Move the last ingot to Material. This frees one slot. Repeat step 3 for **Main hand**, checking the actual hotbar item as well as the mirror.
5. Disconnect, save, stop and read player NBT and the chest at (3, −60, 3) in chunk (0, 0). Both original tool IDs matched, in slots −106 and 6, with no damage component or new investments. Player and chest had 8 + 8 nuggets, 2,112 + 64 stone and no ingots. Two ingots supplied 18 nugget equivalents. Two repairs used one each and returned 16. Player XP stayed zero. No item entities were present within 16 blocks at the recorded checks.

## What the counts mean

Each row compares the server equipment slot and inventory with the open client menu where applicable. Menu 1 holds payment, 2 previews the result and 39 mirrors the tool. Main-hand menu 36 is the real hotbar slot. The mirrors are excluded from inventory counts. Loose ingots exclude the payment on the bench. The short tool digests compare the four integers of each disposable tool ID. The offhand series ends with a final identity check after the second trial.

This combines the [placed-item change tests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/BlockRepairChangeGameTests.java#L138-L218) with [equipped slot synchronization](../../../coppermine/src/testmod/java/dev/zythis/coppermine/EquippedToolmakingGameTests.java#L471-L503). [The server checks the quote again on Apply](../../../coppermine/src/main/java/dev/zythis/coppermine/ToolmakingMenu.java#L659-L711). Scope ends at these two hands, a physical bench, a one-point copper repair, menu reopen and the stopped save. Other profiles, portable benches, batch work, relog and live restart were outside the trial.
