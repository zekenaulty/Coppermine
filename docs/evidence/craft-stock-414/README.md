# Crafting with a nearly full inventory

[Trial assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8140757078) · [#414](https://github.com/zekenaulty/Coppermine/issues/414) · [#250](https://github.com/zekenaulty/Coppermine/issues/250) · Astra · Deep Cloud QA/Repair

The worn workshop and placed Project Table each delivered two complete recipes on the first Shift-click. A second Shift-click spent nothing. After reopening and freeing one slot, the remaining two recipes went through. **All 32 trials balanced.** Both screens showed higher response times under added delay. Adding 200 ms round trip moved the median time to a changed cursor from 67.5 to 265 ms on the worn workshop and 73.5 to 252.5 ms on the placed table.

An unchanged result preview can be misleading. The same four planks remain craftable after both a successful limited Shift-click and a refusal. Check the ingredient and inventory counts together.

## Try it

1. In Survival, open the worn workshop with E or use the placed table. Select Workbench and the lower Inventory pane. Leave the grid unpinned, supplies empty and automation disconnected.
2. Fill the last hotbar slot with 51 oak planks, the first main inventory slot with nine oak logs and each other slot with one paper. Right-click the logs and put the five on the cursor in the center square. [Four logs remain in the bag](g2-1-worn-200-51-ready.png).
3. Click Result once. [Four planks land on the cursor](g2-1-worn-200-51-one.png). Four logs remain in the grid. Put the planks in the hotbar stack, now 55.
4. Shift-click Result once. [The stack reaches 63 and the grid falls to two](g2-1-worn-200-51-move.png). One free unit cannot fit another recipe. [Shift-click again](g2-1-worn-200-51-stop.png), then [close and reopen](g2-1-worn-200-51-reopen.png). The result still shows four planks. Neither stock count moves.
5. Merge the second and third main inventory paper stacks, freeing a slot. Shift-click Result. [One plank tops off the hotbar and seven enter the freed slot](g2-1-worn-200-51-retry.png). The grid and preview clear.
6. Repeat from 52 planks. After the ordinary craft there are 56. Two more crafts [fill the stack exactly](g2-0-placed-200-52-move.png). [Reopening retains 64](g2-0-placed-200-52-reopen.png). On recovery, all eight go to the freed slot.

Compact layout after recovery · [worn, 64 + 7](g3-1-worn-200-51-retry.png) · [placed, 64 + 8](g3-0-placed-200-52-retry.png). [Frame metadata](frames.json) records McBotty action IDs and ticks. These stills show settled states. Some other compact captures with the pointer moved away from Result opened a JEI tooltip over the hotbar. Those captures are excluded. During timing the pointer stayed over Result.

## Timing

Medians in milliseconds across eight trials per row. Each range encloses the median time to the first sampled stock change, accounting for uncertainty in click dispatch and display sampling. The cursor column uses the client's own input clock.

| Host | Added RTT | Single, cursor | Single, grid | Limited Shift, grid and hotbar | Retry, grid |
|---|---:|---:|---:|---:|---:|
| Worn | 0 | 67.5 | 83.9–156.2 | 82.0–137.0 | 93.5–157.5 |
| Worn | 200 | 265 | 285.2–344.5 | 284.6–346.3 | 258.8–314.6 |
| Placed | 0 | 73.5 | 91.2–154.9 | 79.6–135.4 | 92.2–148.4 |
| Placed | 200 | 252.5 | 269.1–326.9 | 263.1–320.4 | 269.5–325.0 |

- [Client log excerpts](trace.txt) come from the opt-in [station trace](../../../coppermine/src/main/java/dev/zythis/coppermine/client/StationClickTrace.java). All 32 limited Shift actions moved stock and advanced the menu state. All 32 refusals left it unchanged. Both produced “no observed change” at about two seconds because the clicked result and cursor stayed the same. The timeout measures neither delivery time nor refusal latency.
- [Stock checks](stock.csv) cover 12 stages per trial. Reconcile menu indices 0, 5, 37–72 and supplies with server player Inventory, the worn BeltTable and the placed block. The center is physical slot 4. At each check the other station and Belt stock were empty. Count-only clear totals less ordinary player planks give the cursor. Exclude the result preview. Require 34 paper, zero dropped items within 32 blocks and `4 × (grid logs + bag logs) + hotbar planks + other planks + cursor planks` equal to 87 or 88. Trials reset player stock only after the prior trial closed and reconciled. [Final stopped save](stopped.json) matches the last trial, including the worn belt ID and both empty grids. Station practice includes five worn crafts from calibration, excluded from the timing table.
- [Timing rows](timing.csv) identify GUI scale, repetition, host, added RTT and initial planks in each trial name. Steps are one, move, stop and retry. A monotonic clock brackets McBotty's single mouse POST. For each successful action subtract HTTP reply time from the start of the last old sample for the lower bound. Subtract request time from the end of the first new sample for the upper bound. Take the median of each bound. On retry, time the grid clearing. The extra inventory stack was checked at settlement. The refusal had no transition over at least 2.23 seconds after the reply.
- [Display transitions](display.csv) retain the first sample and every changed pair. One X11 read of the private game window covered both counts. From each slot center, the 12 × 8 logical pixels starting three left and one down give a row-major mask of bright text (each RGB component above 245), sampled once per GUI pixel. Masks matched the corresponding settled counts across scales. The two quantities changed in the same sampled image on every limited Shift. No intermediate count or rollback appeared in 23,294 samples. The median gap including read time was 9.9 ms, maximum 97.2 ms. Shorter transients can escape observation.

## Run conditions

[35b107b0](https://github.com/zekenaulty/Coppermine/commit/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0) on both sides. Play JAR SHA-256 `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf`. One non-op player, fresh flat seed 414, Normal industry, Peaceful, dedicated loopback server. A two-page work belt with a Project Table stayed equipped throughout. The placed table was at (40, −59, 40). Fixture commands supplied the starting items. Actual menu clicks crafted, made room and retried.

Use [McBotty](../../../tools/mcbotty/README.md) at 960 × 720, GUI 2 and 3, with `-Dcopperline.traceInventory=true` on the client. The [#250 relay](../../../tools/mcbotty/scenarios/click_latency.py) added either zero or 100 ms each way. Two repetitions per scale, host, delay and starting quantity. Host order alternated. The placed table used zero then 200 ms. The worn workshop used 200 then zero. Each delayed interval lay above its paired baseline for all 48 successful comparisons. Order within a host was fixed. The same player disconnected and rejoined between scales. Software rendering, 40 FPS cap. Single separated inputs. This measures the observed response to delay. It does not establish native rendering speed, server throughput, rapid-click behavior, concurrency or the owner's preferred feel.
