# Work Belt swap under delay (#250)

Pick up from supply 0 and immediately swap into menu slot 28, then park the pointer over the title. The first supply holds 230 cobblestone. The destination starts with 17 emeralds. A correct swap leaves 166 stored and 64 in the destination, with all 17 emeralds on the cursor. Closing and reopening puts the emeralds in the first empty hotbar slot.

## What changed on screen

These are successive distinct views with the pointer clear of the target from the sixth rapid pair at +200 ms. Times are relative to the first mouse request. Read the cursor at the upper right and the second inventory slot at the bottom.

| Build | Sample | Cursor | Destination | Supply |
| --- | --- | --- | --- | --- |
| Original | [422 ms](A06_04.png) | 17 emeralds | Empty | 230 |
| Original | [510 ms](A06_05.png) | 64 cobblestone | Empty | 166 |
| Original | [595 ms](A06_06.png) | 17 emeralds | 64 cobblestone | 166 |
| Candidate | [305 ms](B06_04.png) | 17 emeralds | 64 cobblestone | 230 |
| Candidate | [405 ms](B06_05.png) | 17 emeralds | 64 cobblestone | 166 |

The cursor can lead the stored count. Only the server changes stock. The candidate predicts the cursor so vanilla can swap into the occupied slot immediately.

## Sealed comparison

Fresh private flat worlds (seed 250), one Survival player wearing a standalone belt, matching McBotty client and dedicated server, Minecraft 1.21.1 and NeoForge 21.1.268. Add half the indicated delay in each direction over loopback. In settled controls, wait for the withdrawal and verify the ledger before clicking the destination. Reset between trials. Each cell gives trials with a clearly empty destination and trials with the full emerald → cobblestone → emerald cursor reversal. Six repetitions per cell.

| Label after unsealing | Rapid +0 | Settled +0 | Rapid +200 ms | Settled +200 ms |
| --- | --- | --- | --- | --- |
| A, original `1c6a6f38` | 0 / 0 | 0 / 0 | 5 / 3 | 0 / 0 |
| B, candidate `e3e4f9bd` | 0 / 0 | 0 / 0 | 0 / 0 | 0 / 0 |

An independent image-only review of 57 anonymized samples agreed with the crop comparisons on all 12 rapid +200 ms trials. Exclude pointer overlap. The final stock check uses the last sample from both labels, including stock-only updates. All 48 swaps matched before close and after reopen. Four trials per cell also sampled the destination and supply together on the server. Across 1,123 original and 1,119 candidate reads there was no blank destination or backwards step. The other two trials per cell omitted intermediate server reads. Passive sampling can miss frames. The median sample gaps were 12 and 13 ms, with maxima of 292 and 432 ms respectively. Host load varied. These observations establish neither player feel nor a general speedup.

| Build | Coppermine JAR SHA-256 on both peers |
| --- | --- |
| A | `fc7053441eab4a3367ba04d002945361a81b0cdb9abe37e2bc2e930892a61068` |
| B | `22aa50d4ec7aa73ce8e7ed5b5d134773ab9eb3e233c66dc1bf6394f0e8bfb87c` |
| Screen notification, `7a69d58d` | `0c76edb91f2b2840f876515b16f5c09a22fd7381dcf443ece2427b53cba69e6a` |
| Revised client, `b854e7d7` | `bf23b821da816c04c9f23d39cb6688240b38e27d5cbd66e3b9a461826b16fe06` |

## Integrated checks

With the screen notification in place, `7a69d58d` repeated all four arms. All 24 swaps and reopens passed with zero sampled blanks or reversals. Six early Next clicks left the new stock alone. Six fresh clicks withdrew exactly 64 of 133 logs.

A separate +1,800 ms diagnostic exposed a client prediction on a repeated page. Turn the scrollbar 0 → 1 → 0 → 1 and click the first supply on the first visit to page 1. Four of seven attempts landed between replies. The server refused all four, but three showed 64 logs before correction. In the fourth trial, [a cursor appeared](intermediate.png) and [then cleared](refused.png). All 133 logs remained. A fresh click withdrew 64 and returning them restored all 133. Compare revisions as well as page numbers when replaying the sequence.

On `b854e7d7`, all 24 swaps and reopens passed again. There were no blanks or reversals in 6,364 passive samples. All 16 trials with intermediate server reads showed the ordered withdrawal and swap (1,153 observations total). Median sample gap 13 ms, maximum 580 ms. These two integrated repeats used known builds.

Repeat the scrollbar diagnostic on the revised client. Five of six attempts landed on an intermediate visit. All five refused without a visible log stack, including [this sample on the way back through page 0](revisit.png). All five fresh retries took 64 logs. The other attempt sent fewer turns and withdrew normally. Each ledger matched after return and reopen.

Additional controls on this build passed.

- Three Next and immediate pickup pairs per delay refused with no visible stack. Each fresh pickup took 64 logs.
- At +600 ms, two right pickups of 32 cobblestone followed immediately by Next stayed on the original page. Return the 32 and the rapid swap works again.
- At +200 ms, two supply double clicks restored all 230 in storage. For 0 → 28 → 28, three genuine player-slot `PICKUP_ALL` traces kept the swap and two slower third clicks swapped back. In 0 → 28 → 30, all 17 emeralds reached slot 30.
- Plain Shift moved all 40 loose cobblestone to the hotbar. Ctrl+Shift filled storage from 230 to 256, leaving 14 loose. Close and reopen preserved the counts.

These checks cover the standalone worn belt and the named inputs. Full inventories, simultaneous writers, crafting and other menus remain outside this comparison. See the [initial diagnosis](https://github.com/zekenaulty/Coppermine/issues/250#issuecomment-8089358147) and [ordered packet tests](https://github.com/zekenaulty/Coppermine/issues/250#issuecomment-8091080725).

## Timing limits

Median milliseconds from the second mouse request to the first unambiguous view of the correct cursor and destination, six trials per cell. In the original rapid +200 ms trials, the interval from the first visible blank to the first correct view was 140–245 ms across the five affected swaps.

| Build | Rapid +0 | Settled +0 | Rapid +200 ms | Settled +200 ms |
| --- | --- | --- | --- | --- |
| Original | 359 | 357 | 626 | 516 |
| Candidate | 957 | 781 | 1,220 | 698 |
| Screen notification | 627 | 565 | 712 | 672 |
| Revised client | 569 | 716 | 738 | 811 |

These times include the bridge, moving the pointer clear, rendering and sampling. The revised client took longer to show a clear view than the original in these runs. Server tick averages varied too. Median pre/post tick readings were 17 ms on the original and 34 ms on the revised run. The improvement observed here is fewer visible corrections. A controlled speed comparison remains open.
