# [#484](https://github.com/zekenaulty/Coppermine/issues/484) · 9 and F over stock, a pattern guide and a filter sample

[Dispatch](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8145980624) · [Claim](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8146289263) · [Records](records) · [Offline check](verify.py)

**Both occupied swaps survived reopening and reversed on the next press.** The placed Project Table and the worn Work Belt's Project Table agreed. A player can put real items into the empty square under a pattern guide. On the separate held belt's collection filter, the sample remained an icon. None of the three samples became real stock.

## What moved

A Survival player opened a placed table with Use and a fitted one-page belt with inventory (E). Both Workbenches had Inventory selected, with a pinned recipe and zero matching ingredients. Five oak logs in hotbar slot 9 and seven in the offhand had the same item ID and display name **Lot** as the first group. Only their `minecraft:custom_data.Case` values differed (9, 40, 1 for placed, 2 for worn). The Case values track item identity across slots.

| Steps | Input and target | Placed · p | Worn · w |
| --- | --- | --- | --- |
| 01–04 | 9 over group one, close, reopen, 9 again | [11 for 5](records/p02.json), [persisted](records/p03.json), reversed | [13 for 5](records/w02.json), [persisted](records/w03.json), reversed |
| 05–07 | F over that group, close, reopen, F again | [11 for 7](records/placed-hand.png), [persisted](records/p06.json), reversed | [13 for 7](records/worn-hand.png), [persisted](records/w06.json), reversed |
| 08–09 | 9 then F over group two | [65 stayed](records/p09.json) | [66 stayed](records/w09.json) |
| 10–13 | Open funnel, 9 then F at the same point as group one, Escape | [Building covered the group](records/placed-cover.png), no movement | [Same cover](records/worn-cover.png), no movement |
| 14–17 | Hover the empty top-left square. Press 9 twice, then F twice | [Guide](records/placed-guide.png) under five then [seven real logs](records/placed-filled.png). Both returned | [Guide](records/worn-guide.png) under five then [seven real logs](records/worn-filled.png). Both returned |
| 18–23 | Carry three quartz. Press 9 and F over group one, then both over the square. Replace quartz | [Three on cursor](records/p22.json), no swaps | [Three on cursor](records/w22.json), no swaps |
| 24–26 | Use an exact component match over group one. Press the same key three times | 7 deposited 3 onto 11, [withdrew 14](records/p25.json), returned 14 | 8 deposited 4 onto 13, [withdrew 17](records/w25.json), returned 17 |
| 27–28 | Close, reopen, close | [14 and 65](records/p27.json), empty grid | [17 and 66](records/w27.json), empty grid |

The second groups were **Reserve** with distinct components 11 and 12. Both menu stack previews were 64. The real quantities exceeded one legal stack, so [a distinct occupied destination could not take them](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/ProjectTableMenu.java#L759-L788). The stored group quantity is authoritative. Each `Type.count` is one exemplar.

The pattern [draws a guide](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/ProjectTableScreen.java#L571-L583) over an ordinary empty input. The [real square and hidden pattern mirror](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/ProjectTableMenu.java#L182-L188) here are menu 1 and 73. The guide's own log is named **Guide** with Case 91 or 92. Each persisted in `PinnedPlan.Items` and never appeared in physical inventory. The different real Cases 9 and 40 temporarily occupied `Items` at slot 0. The [category panel](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/ProjectTableScreen.java#L159-L187) deactivates the covered drawer. Its Building button is a display filter.

## An actual collection filter

After both Workbenches I added a second one-page belt in the empty first hotbar slot. Magnet tier 1, pickup off, Allow list, empty sample list. Use in air → Belt on the task rail opened Collection filters. The worn belt and placed table stayed in the ledger.

1. [Pick up all five](records/f02.json) named logs from hotbar 9. [Left-click sample zero](records/f03.json). All five remained on the cursor with Case 9. The held belt stored only `{"0":"minecraft:oak_log"}` under Filter. Put the five back. The [tooltip](records/held-filter.png) identifies an Oak Log filter sample.
2. Press 9 then F over the icon, first empty-handed and then with three quartz on the cursor. [Occupied destinations](records/f06.json) and [carried quartz](records/f09.json) stayed unchanged. Replace the quartz.
3. Close and reopen with Use → Belt. The [sample persisted](records/f11.json). Repeat 9 then F. [After closing](records/f14.json) five Case 9 logs were still in hotbar 9 and seven Case 40 in the offhand. This matches the [ID-only display and pickup-only edit path](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/BeltMenu.java#L363-L414). No placed equivalent was assumed.

## Coverage and inputs

[Earlier gestures](../../belt-audit-484/README.md#L39-L53) withdrew a full stack with each key. [Filter navigation](../../belt-panels-484/README.md#L7-L17) tested category selection. Server checks cover [grouped storage and reserve refusal](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/testmod/java/dev/zythis/coppermine/CountedDrawerMenuGameTests.java#L170-L193) and [the hidden pattern slot](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/testmod/java/dev/zythis/coppermine/ProjectTableGameTests.java#L92-L112). This comparison used McBotty keyboard events and pointer input in the graphical client, including a different occupied stack at each destination. It did not call menu actions directly.

The [input trace and stopped save](records/stopped.json) contain 30 SWAP records in order. Each Workbench has four exchanges, two reserve attempts, four real-square moves and three matching-stack actions. The held filter has four empty-cursor attempts. No SWAP appeared while carrying quartz or pointing at a covered drawer. This distinguishes keys that reached the menu and left stock unchanged from keys with no recorded swap. Trace endings such as “overlapping input” describe the observer waiting for a change. The inventory checks establish the result.

## Recheck

Run `python3 -B verify.py` in this directory. It checks all 70 snapshots across ten menu IDs, live cursor count, saved cursor data, inventory, committed host quantities and components, nearby drops, client cells, the 30 SWAP events and stopped player and chunk data. All 174 logs balance by Case (14, 17, 5, 7, 65, 66) plus three quartz. The client slot list is truncated at 256. The Workbench checker uses only indices 0–73 and the separate player inventory and offhand readout. Server slot 94 matched the Curios belt during play and was excluded as a mirror.

* [Disposable launch](../fluids/README.md#recheck) on direct loopback, seed 484. One active Survival QA_Conductor, Minecraft 1.21.1, NeoForge 21.1.268, GUI scale 3 at 1280 × 800, English, capped at 40 FPS. Both sides ran Coppermine 0.41.0 SHA-256 `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf` from [33b1115b](https://github.com/zekenaulty/Coppermine/commit/33b1115b1133ea83b548fbf44c7ee75191407894). The linked product sources match at 35b107b0. The client enabled `-Dcopperline.traceInventory=true`. No relay or additional observer mod.
* Use only the marked f250s pair, empty cursor, no nearby drops, no open screen, air at (10, −60, −4) and [these keys](records/setup.json). Set C, S, fresh OUT and PYTHONPATH including this folder, `../find`, McBotty and its scenarios. [moves.py](moves.py) imports the guarded [disposable session](../held/replay.py) via [screen helpers](../find/search.py). Run `python3 -B moves.py` then `python3 -B collection.py` on the same connection. The first replaces QA inventory and gear once and stages the table and worn host. The second adds only the empty held belt. The consolidated replay uses commands for setup, aim and inspection.
* During the collection test, the reader initially rejected the bare numeric filter key in SNBT. I checked the live cursor and inventory, adjusted the reader and captured the same state before another input. On re-entry the same formatting affected the aim check. I verified the selected belt and empty cursor before opening. Neither interruption repeated a transfer.
* Close empty-handed, disconnect, confirm zero online and use `recovery_stop.stop_and_verify`. After clean launcher exit run `python3 -B stopped.py > "$OUT/stopped.json"` then `python3 -B verify.py "$OUT"`. The stopped reader locates the player by the held belt ID because the reused disposable world also has an earlier player's save. Both processes here exited zero and released the world lock, display and ports.

Informed follow-up only. This covers close and reopen plus a stopped save. It does not measure a second login, network delay, competing changes, magnet collection, remapping or input preference. [#482](https://github.com/zekenaulty/Coppermine/issues/482) and [#483](https://github.com/zekenaulty/Coppermine/issues/483) remain separate.
