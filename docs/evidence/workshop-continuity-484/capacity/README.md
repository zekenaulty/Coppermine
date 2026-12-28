# Work Belt transfers and gear changes on a dedicated server

[Assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8138940494) · [Player’s original experience](../notes.md) · [Coverage and remaining work](matrix.md)

**The transfers balanced. The reason for refusal was missing.** On every route the first Shift-click moved exactly two sand. The next two attempts moved zero. Making room allowed the same click to move 64 without changing tasks. Neither the hidden inventory nor the ground received a fallback transfer.

| Source → selected destination | Before | After partial and each refusal | After making room | After retry and reopening |
| --- | ---: | ---: | ---: | ---: |
| [Carried Workbench → bag](rows/portable.jsonl) | 112 → 62 | 110 → 64 | 110 → 64 | 46 → 128 |
| [Placed table → bag](rows/placed.jsonl) | 112 → 62 | 110 → 64 | 110 → 64 | 46 → 128 |
| [Placed table → worn Belt](rows/out.jsonl) | 112 → 254 | 110 → 256 | 110 → 192 | 46 → 256 |
| [Worn Belt → placed table](rows/in.jsonl) | 112 → 254 | 110 → 256 | 110 → 192 | 46 → 256 |

Numbers show source and destination sand at each step. In the bag trials all 36 slots began occupied. Combining 16 stone with 16 stone freed a hotbar slot. The placed bag trial also kept a separate 112 sand in the belt. Totals stayed at 174 and 286 respectively. In the grouped trials a single matching sand group topped out at 256 with no depth upgrades. A normal pickup moved 64 onto the cursor, then into the hotbar. The total remained 366. A free slot elsewhere did not bypass the matching group's cap.

The same menu remained open through each retry. Compare the [carried refusal](frames/portable-refused.png) with the [successful retry](frames/portable-retry.png) on page five. Also see [placed bag](frames/placed-refused.png), [Belt as destination](frames/out-refused.png) and [station as destination](frames/in-refused.png). Reopening independently reselected the test page before the count check.

## One capacity limit, two different responses

On a separate table, [Shift-click into the capped Belt group](frames/notice-shift.png) left 110 in the table and 256 in the belt. No reason appeared in the sampled frame. Taking 64 from the same source and pressing [**+ Belt**](frames/notice-add.png) showed “No room left in your belt for this.” All 64 stayed on the cursor. Returning them restored 110, with 256 still in the belt. See the five control rows at the end of [out.jsonl](rows/out.jsonl). The test leaves over three seconds between refusal attempts to let any earlier notice expire.

The drawer Shift path checks room before drawing. The reverse path refunds what the station rejects. Neither produced the explanation seen on **+ Belt**. See [ProjectTableMenu](https://github.com/zekenaulty/Coppermine/blob/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3/coppermine/src/main/java/dev/zythis/coppermine/ProjectTableMenu.java#L812-L820) and [StationPlayerInventory](https://github.com/zekenaulty/Coppermine/blob/3bfac62f2a940fc0c6dfabff18a351d97ab9fac3/coppermine/src/main/java/dev/zythis/coppermine/StationPlayerInventory.java#L591-L612).

## What changed when the equipment changed

Each large belt had five pages, a refinery and 112 sand at slot 134. Each spare had one page and 17 clay balls at slot 2. A left pickup from the hotbar, left click on Worn gear and left click back into the vacated hotbar slot traded the belts. Repeating the sequence restored them. Each step checked both identities and stock markers on the server, including the occupied cursor.

| Start on page five | After clicking the worn belt | After restoring it |
| --- | --- | --- |
| [Placed Project Table](rows/table.jsonl) and [placed Advanced Refinery](rows/plant.jsonl) | Same menu ID, lower pane returned to Inventory. Belt then showed [the spare’s clay](frames/table-short.png) | Inventory, then [page 1/5](frames/table-restored.png) when Belt was selected |
| [Carried refinery Workbench](rows/mobile.jsonl) and [carried Engines](rows/engines.jsonl) | [Minecraft inventory, original belt on cursor](frames/mobile-worn2.png). Parking it and pressing E after closing reached the spare's Supplies | Swapping back also opened Minecraft inventory. E after parking and closing reached a [fresh Workbench on page one](frames/mobile-restored.png) |

With the belt unchanged, an iron helmet replaced an equipped diamond helmet and then the player reversed the swap. Both [placed table](rows/placed-armor.jsonl) and [carried Engines](rows/engines-armor.jsonl) kept the same menu and [page five](frames/engines-parked.png). The arrows disable while the cursor is occupied. The return to page one followed a belt identity change or a replacement screen. This matches the boundaries in #96 and #544. No claim about persistent page preference.

## Fresh repeat

A [second matched pair](repeat/) ran the consolidated script from a clean start. All 91 records in each run passed the checks. Comparing the JSON records after omitting only the game tick gave 91 exact matches. The [Shift frame](repeat/notice-shift.png) and [button frame](repeat/notice-add.png) again showed different feedback at the same group limit. Both disposable pairs shut down normally. All four launcher processes returned 0.

## Evidence and reproduction

Known-code replay after the [sealed first pass](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8138400204). Release `3bfac62f2a940fc0c6dfabff18a351d97ab9fac3`, jar SHA-256 `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf`. One Survival player `QA_Conductor`, English, stock controls, GUI scale 2, 1280 × 800. A fresh dedicated flat Overworld with seed 484 on loopback. No magnet or automation. The five-page test belt uses shallow storage to exercise limits.

Use [McBotty](../../../../tools/mcbotty/README.md) from the current checkout. Build and launch the pinned release on both sides. Join with no menu open. The replay clears the disposable player's inventory and Curios and stages new tables at the start of cases. Use a new marked disposable pair and output directory. From the repository root, set C to the client game directory, S to the dedicated server game directory and OUT to a fresh output path. Export all three.

```sh
export PYTHONPATH="$PWD/tools/mcbotty:$PWD/tools/mcbotty/scenarios"
proof=docs/evidence/workshop-continuity-484/capacity
python3 "$proof/replay.py"
python3 "$proof/check_rows.py" "$OUT"
python3 "$proof/check_rows.py"
python3 "$proof/check_rows.py" "$proof/repeat"
```

[Recorded rows](rows/) come from the directed first run. [The replay](replay.py) consolidates that route. [The checker](check_rows.py) compares the expected transitions and counts. Frames require visual review. `upperFirst` is the active upper menu index (10 on page one, 163 on page five). `lowerLast` tests whether only the previous arrow is active. It is false when both arrows are locked by the cursor. Page labels and stock positions supply independent checks.

Use the actual Curios slot for the worn belt, ignoring its inventory mirror. The script checks ordinary inventory slots 0–35, counted groups, the native player cursor, exact belt data predicates and nearby drops. The workshop cursor attachment is a recovery representation of the same cursor. The read-only count command uses a limit of zero. No test relies on the client's one-stack preview as a group quantity. The inputs were deliberate. Concurrent extraction, abrupt shutdown and loss rates remain outside this check.
