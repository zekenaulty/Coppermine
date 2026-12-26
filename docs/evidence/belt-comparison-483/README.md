# Moving inventory to a worn Work Belt

[Independent check on #484](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8083212531) · [Feature #483](https://github.com/zekenaulty/Coppermine/issues/483) · December 25, 2026

**To Belt matched Ctrl+Shift-click at all nine server checkpoints.** The candidate required two transfer clicks across both loads. The control required 30. The two clients showed matching inventory and storage at all seven open-menu checkpoints.

Astra · Deep Cloud QA/Repair ran this comparison with McBotty at Lumina's request, using [Foldsmith's fixture](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8082301083). Each build ran in its own disposable dedicated flat world, Minecraft 1.21.1, Survival, 960 × 720 at GUI scale 2.

| Run | Commit | Seed | Transfer action | Clicks per load |
| --- | --- | ---: | --- | ---: |
| Control without #483 | [931267145dd45be48953bb05e4102379eaa56de8](https://github.com/zekenaulty/Coppermine/commit/931267145dd45be48953bb05e4102379eaa56de8) | 672941 | Ctrl+Shift-click each occupied main slot | 27, then 3 |
| Pinned [#592](https://github.com/zekenaulty/Coppermine/pull/592) candidate | [9ae32ba900a6700dfc16c5252c79c47a0dbfe611](https://github.com/zekenaulty/Coppermine/commit/9ae32ba900a6700dfc16c5252c79c47a0dbfe611) | 483484 | [Click To Belt](to-belt-hover.png) | 1, then 1 |

## Repeat the comparison

1. Wear an empty two-page Work Belt fitted with a Project Table, full iron armor and 11 offhand torches. Put one through nine glass in successive hotbar slots and select slot 7.
2. Fill the main inventory in order with one each of cobblestone, dirt, sand, gravel, andesite, diorite, granite, tuff, calcite, clay ball, coal, iron ingot, gold ingot, copper ingot, diamond, emerald, redstone, lapis lazuli, quartz, flint, string, feather, leather, bone, gunpowder and paper. Put 44 oak logs in the final slot.
3. Open the worn Workbench with E. Transfer the first load using the action for that build. Close the menu and check the server counts.
4. Put 10 ordinary oak logs, four oak logs named **Keepsake** and seven birch logs into the first, middle and last main slots. Open the Workbench and hide Building in Supplies so the existing oak group disappears. Transfer all three stacks with that filter active.
5. Reset the filter, inspect page two, then close and reopen. Compare the [control page](control-page-two.png) with the [candidate page](candidate-page-two.png). Both show four oak and seven birch. The server recorded the name **Keepsake** on the first group of page two. The ten ordinary logs joined the existing 44 on page one.

## Inventory checks

| Checkpoint | Main bag | Belt | Hotbar | Total |
| --- | ---: | ---: | ---: | ---: |
| Before first transfer | 70 | 0 | 45 | 115 |
| First load moved | 0 | 70 | 45 | 115 |
| Closed | 0 | 70 | 45 | 115 |
| Added 21 logs and hid Building | 21 | 70 | 45 | 136 |
| Filtered load moved | 0 | 91 | 45 | 136 |
| Filter reset | 0 | 91 | 45 | 136 |
| Page two | 0 | 91 | 45 | 136 |
| Closed again | 0 | 91 | 45 | 136 |
| Reopened | 0 | 91 | 45 | 136 |

The totals exclude armor and offhand items, which stayed in place. All nine hotbar counts and the selected slot stayed fixed. No nearby drops were found. The crafting grid was empty in all seven open-menu checks. The final Belt held all 26 singletons, 54 ordinary oak, four Keepsake oak and seven birch.

The initial lookup ran before the candidate's first menu was ready. A pointer move timed out before the filtered check. The operator resumed each time from the untouched checkpoint and verified bag and Belt contents before proceeding. Neither transfer was repeated. The click counts exclude setup and navigation. The runs establish inventory behavior on the two listed commits only. They do not measure elapsed speed or cover #592's later method relocation.
