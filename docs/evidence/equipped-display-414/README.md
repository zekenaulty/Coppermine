# Equipped copper repair display at GUI 2 and 3

[Dispatch assignment](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8091892898) · [First two-hand trial](https://github.com/zekenaulty/Coppermine/issues/414#issuecomment-8091637830) · [48 observations and both stopped-save summaries](readbacks.json)

**Filling the last slot leaves an offer the server refuses.** The display depends on how the bag became full. At both scales a full inventory at the first quote blocked the action. Returning to the same full inventory after a valid quote kept the preview and button active. The server protected the item and payment. Two text problems also reproduce without a stale quote.

| Native pixels from the client | GUI 2 · 640 × 360 logical | GUI 3 · 427 × 240 logical |
|---|---|---|
| Equipment and bag, in reading order | [Six states](gui2-bench.webp) | [Six states](gui3-bench.webp) |
| Preview on left, action on right | [Four pairs](gui2-hover.webp) | [Four pairs](gui3-hover.webp) |
| Status hover, full width | [Four strips](gui2-status.webp) | [Four strips](gui3-status.webp) |
| After payment, then reopened | [Full frames](gui2-result.webp) | [Full frames](gui3-result.webp) |

The bench panels follow steps 1–6. The hover pairs and status strips follow 1, 3, 4, 5 from top to bottom. All sheets are lossless. The strips include the entire width of the window.

## Matched trial

December 26, 2026. [5282911e](https://github.com/zekenaulty/Coppermine/commit/5282911e0330726dfea11caf859ad9096f08ba34) on both ends, Coppermine 0.41.0, Minecraft 1.21.1, NeoForge 21.1.268. Play JAR SHA-256 `7136155b97fed3ba8692af43e65468e5288f45f1d669a4056346d253f75e616e`. [McBotty](../../../tools/mcbotty/README.md), 1280 × 720, English, JEI, Normal industry, Peaceful. Two fresh non-op Survival players in separate clients on one private flat dedicated world, seed 379. Only one connected at a time. Console fixtures and readbacks. All changes to capacity, payment and repair used normal mouse clicks.

At a physical Project Table with Toolmaking, open Equipment → Equipped item with a fresh copper Omni-Tool in the offhand at 179/180. Fill all ordinary inventory slots with one stack of two ingots, two 32-stone stacks and 33 full stone stacks. Put one ingot in Material, leaving one loose. Inspect the status line, preview and action with an empty cursor and no modifiers.

| Step | Occupied | Visible state | Actual durability | Bench ingots | Player nuggets |
|---|---|---|---|---|---|
| 1. First quote while full | 36 | Make room, no preview, Apply disabled | 179/180 | 1 | 0 |
| 2. Press disabled Apply | 36 | Unchanged | 179/180 | 1 | 0 |
| 3. Merge the two half stacks | 35 | Green repair, 180/180 preview, Repair · 1 enabled | 179/180 | 1 | 0 |
| 4. Split the same stack again | 36 | Same green quote and enabled action | 179/180 | 1 | 0 |
| 5. Press Repair while full | 36 | Make room, preview cleared, Apply disabled | 179/180 | 1 | 0 |
| 6. Merge again in place | 35 | Green repair and enabled action return | 179/180 | 1 | 0 |
| 7. Press Repair once | 36 | Material consumed, preview cleared | 180/180 | 0 | 8 |
| 8–9. Close, then reopen | 36 | Same repaired tool, empty Material | 180/180 | 0 | 8 |

The five full-bag samples in step 4 span **993 server ticks at GUI 2** (6,725–7,718) and **827 server ticks at GUI 3** (18,464–19,291). These are intervals between server samples. The action was still enabled at the last sample. The equipped mirror in menu slot 39 agreed with server slot −106. The preview in slot 2 was never an inventory item. Material counts come from menu slot 1. At each check the server inventory agreed with the client for stone, loose ingots and change. Neither trial recorded any item entities within 16 blocks or any XP. Both saved players retained their original tool ID with damage cleared, 2,176 stone, one loose ingot and eight nuggets.

## Separating the problems

- **Eligibility.** [The server refreshes a blocked quote every ten ticks](../../../coppermine/src/main/java/dev/zythis/coppermine/ToolmakingMenu.java#L538-L562). Once valid, the same unchanged tool and material can outlive a loss of change capacity. [Equipped Apply recomputes before payment](../../../coppermine/src/main/java/dev/zythis/coppermine/ToolmakingMenu.java#L658-L664). [The button follows the synchronized preview](../../../coppermine/src/main/java/dev/zythis/coppermine/client/ToolmakingClient.java#L149-L157). This explains why the stale offer survives until the attempted action here.
- **Warning.** Even the correct refusal in step 1 ends at “Make room for 1 stacks of cha…”. [The English string](../../../coppermine/src/main/resources/assets/coppermine/lang/en_us.json#L1549) measures 174 logical pixels using [the bundled bitmap advances](../../../scripts/preview/check_station_labels.py#L24-L53). [The bench allows 168](../../../coppermine/src/main/java/dev/zythis/coppermine/client/ToolmakingClient.java#L220-L222). [The text renderer adds the ellipsis](../../../coppermine/src/main/java/dev/zythis/coppermine/client/StationUi.java#L199-L204). Empty Preview and disabled Apply show the full wording on hover at both scales.
- **Status hover.** Even the valid offer in step 3 shows boxed line feeds and runs off the right edge. GUI 2 loses the end of the instructions. GUI 3 cuts into the name of the returned currency. Blocked status shows the whole warning with a trailing line-feed glyph. [The status region renders newline-joined help as one component](../../../coppermine/src/main/java/dev/zythis/coppermine/client/ToolmakingClient.java#L308-L352). Preview and Repair hovers show the cost and eight-nugget return on separate lines.

## Narrow follow-up

1. Check whether a previously valid change-bearing quote has lost room at the existing bounded interval. Reuse [the inventory fit check](../../../coppermine/src/main/java/dev/zythis/coppermine/ToolmakingMenu.java#L584-L617) for distinct single and batch offers. Replan on loss. Keep the final server check and stale-action rejection. Extend [the existing loss-of-room test](../../../coppermine/src/testmod/java/dev/zythis/coppermine/BlockRepairChangeGameTests.java#L176-L214) to assert the warning and empty preview **before clicking**, plus disabled equipped Apply, no loss and exactly one successful retry. Include a full inventory that can still merge the change.
2. Keep a short localized inline warning such as “Make room for change” (112 logical pixels). Put the correctly inflected return stack count on hover. The count describes the change stacks. They may merge into existing stacks. Give the status region separate tooltip lines that wrap within the screen. Recheck these same three hover targets at both scales. Leave the shared text renderer, layout and price alone.

This trial covers offhand, one-point copper repair only. [Placed gear, batch and other hosts using Equipment](../../../coppermine/src/main/java/dev/zythis/coppermine/StationNavigationState.java#L85-L104) share relevant code and merit regression checks. No live claim here for those paths, another language or font, other profiles, relog or restart. No product changes.
