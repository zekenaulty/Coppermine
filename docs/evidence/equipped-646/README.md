# Equipped copper repair after a change in inventory space

[Issue #646](https://github.com/zekenaulty/Coppermine/issues/646) · [Before at 5282911e](https://github.com/zekenaulty/Coppermine/blob/7de19178ea4e6acceb7dadac60444c75eb9a4729/docs/evidence/equipped-display-414/README.md) · [After at 9f90d97b](https://github.com/zekenaulty/Coppermine/commit/9f90d97bb40a5e41cba1f9b4f7c50c80f7de44a2) · [48 observations, timing samples and two stopped-save summaries](readbacks.json)

**Both GUI scales withdrew the offer before the player pressed Repair.** In the earlier build the full bag still showed a valid quote across 993 and 827 server ticks. The new build clears Preview, disables Apply and shows “Make room for change”. Combining two half stacks restores the quote in the same menu. The repair then costs one copper ingot and returns eight nuggets.

| Check | GUI 2 | GUI 3 |
|---|---|---|
| Bag and action, six states in reading order | [Before](https://github.com/zekenaulty/Coppermine/blob/7de19178ea4e6acceb7dadac60444c75eb9a4729/docs/evidence/equipped-display-414/gui2-bench.webp) · [After](gui2-bench.webp) | [Before](https://github.com/zekenaulty/Coppermine/blob/7de19178ea4e6acceb7dadac60444c75eb9a4729/docs/evidence/equipped-display-414/gui3-bench.webp) · [After](gui3-bench.webp) |
| Status hover, full window width | [Before](https://github.com/zekenaulty/Coppermine/blob/7de19178ea4e6acceb7dadac60444c75eb9a4729/docs/evidence/equipped-display-414/gui2-status.webp) · [After](gui2-status.webp) | [Before](https://github.com/zekenaulty/Coppermine/blob/7de19178ea4e6acceb7dadac60444c75eb9a4729/docs/evidence/equipped-display-414/gui3-status.webp) · [After](gui3-status.webp) |
| Preview on left and button on right | [Before](https://github.com/zekenaulty/Coppermine/blob/7de19178ea4e6acceb7dadac60444c75eb9a4729/docs/evidence/equipped-display-414/gui2-hover.webp) · [After](gui2-hover.webp) | [Before](https://github.com/zekenaulty/Coppermine/blob/7de19178ea4e6acceb7dadac60444c75eb9a4729/docs/evidence/equipped-display-414/gui3-hover.webp) · [After](gui3-hover.webp) |
| Reopened, same tool at 180/180 | [After](gui2-result.webp) | [After](gui3-result.webp) |

The after sheets show the following six states. The status strips show steps 1, 3 and 4. The paired hover panels show 3 and 4. The status tooltip now wraps the full repair instructions. The inline warning measures 112 of 168 logical pixels using the [default bitmap advances](../../../scripts/preview/check_station_labels.py#L24-L53). The status, empty preview and disabled Apply tooltips all say “Make room for 1 stack of change”.

## Repeat the checks

December 26, 2026. [McBotty](../../../tools/mcbotty/README.md), Minecraft 1.21.1, NeoForge 21.1.268, Coppermine 0.41.0. The private dedicated server and both clients used play JAR SHA-256 `beebf83e933d3548991152e72ece7399a54e2448bce18815519de7c899f1166d`. Flat world, seed 379, Normal industry, Peaceful, English, JEI and 1280 × 720 at scales 2 and 3. Each client had a fresh non-op Survival player, only one connected at once. Use a physical Project Table with Toolmaking. Equip a fresh copper Omni-Tool with one damage in the offhand. Fill the ordinary inventory with two ingots in a single stack, 33 stacks of 64 stone and two of 32 stone. Open Equipment → Equipped item.

1. Move one ingot to Material. All 36 slots remain occupied. Check the warning, empty preview and disabled Apply.
2. Press the disabled control. The tool stays at 179/180 and the ingot remains on the bench.
3. Combine the two half stacks by mouse. At 35/36 the offer returns automatically. Check the green repair preview, cost, eight-nugget return and action help.
4. Split the same stack back to 32 + 32. Leave the cursor empty. Without touching the bench inputs or Apply, check that the warning returns and the preview and button withdraw. Five samples span 626 server ticks at GUI 2 and 726 at GUI 3 with the offer blocked.
5. Press the disabled control again. Read back the same tool, outstanding damage, ingot and zero nuggets. Check the three hover targets.
6. Combine stone again. Check that the offer returns. Apply once, close, reopen and inspect the actual offhand tool.

Both stopped player saves retained the original tool ID in slot −106 with no damage, 2,176 stone, one loose ingot, eight nuggets and zero XP. No item entities appeared within 16 blocks at the sampled checks. The equipped mirror and preview were excluded from player counts.

## Timing and stale requests

For a separate timing control between steps 5 and 6, free a slot and pick up half the combined stack. Briefly set the isolated server to two ticks per second. Read server game time immediately before clicking the last space, then read the client preview, button and server clock repeatedly until the offer withdraws. Restore 20 ticks per second before continuing. The table bounds the observed transition in server ticks, including the click and sampling delay.

| Scale | Before click | First full bag | Preview empty and Apply disabled | Elapsed at most |
|---|---:|---:|---:|---:|
| 2 | 6,605 | 6,607 | 6,615 | 10 ticks |
| 3 | 19,902 | 19,904 | 19,907 | 5 ticks |

The screen and widget calls are separate. One GUI 3 sample caught the cleared preview with the prior button label. The next read in the same server tick showed disabled Apply. A click on a disabled control cannot prove what the server does with an in-flight packet.

[The main-hand GameTest](../../../coppermine/src/testmod/java/dev/zythis/coppermine/EquippedToolmakingGameTests.java#L470-L524) exercises that race with a real container button packet. It checks the warning at the ten-tick boundary, sends a stale action before the next refresh and again after room returns, then sends the new action twice. Only one repair may succeed. A full bag can still take change in a matching stack of 56 nuggets. The expected final count is 64.

Live coverage stops at the offhand case, menu reopen and the two saved inventories. Other payment forms, mixed Shift investments, other fonts or languages, portable workshops, relog and restart were outside this trial.
