# [#484](https://github.com/zekenaulty/Coppermine/issues/484) · Closing with a stack between two Work Belts

[Dispatch assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8142628525) · [Claim](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8142958874) · [Remaining matrix](../capacity/matrix.md) · [Offline check](check.py) · [Final save](stopped.json)

**Escape returned the remainder to the held belt. A server disconnect dropped it at the player's feet.** With room for two, the worn belt went from 254 to 256. The other 21 came back exactly once in both tests. After disconnect this required picking up a dropped stack. All seven cases and 68 live checkpoints balanced. The final player save agreed.

This is an informed follow-up. The [sealed play observations](../README.md) and the original matrix are unchanged.

## What the player saw

Use a table-equipped belt from the main hand while wearing a second belt. The upper Workbench supplies belong to the held belt. **+ Belt** follows the selected lower tab. Inventory targets the held belt. Belt targets the worn belt even though its matching stock is on page five.

[Pick up 23](lift.png) · [Two accepted, 21 left](partial.png) · [Full refusal, 23 left](refused.png) · [After Escape, 21 back above](restored.png) · [After disconnect and pickup, 21 in the hotbar](rejoined.png)

Both refusal frames show “No room left in your belt for this.” after the retry. The cursor quantity distinguishes full refusal from partial success. In the rejoin frame the vanilla chat warning covers the top right. The two supplies areas and hotbar remain visible.

| Record | Selected target | Worn before → after | Cursor after offer | How the menu ended | Final location of the original 23 |
| --- | --- | --- | ---: | --- | --- |
| [1](case-1.json) | Held | 254 → 254 | 0 | Escape | Held 23 |
| [2](case-2.json) | Worn | 220 → 243 | 0 | Escape | Worn 23 |
| [3](case-3.json) | Worn | 256 → 256 | 23 | Escape | Held 23 |
| [4](case-4.json) | Worn | 254 → 256 | 21 | Escape | Worn 2, held 21 |
| [5](case-5.json) | Worn | 220 → 243 | 0 | Disconnect | Worn 23 |
| [6](case-6.json) | Worn | 256 → 256 | 23 | Disconnect | Ground 23, then bag 23 |
| [7](case-7.json) | Worn | 254 → 256 | 21 | Disconnect | Worn 2, ground 21, then bag 21 |

The player tried to lift the occupied host slot before each transfer. It stayed locked. The four cases with a remainder retried **+ Belt** without moving another item. In the two Escape cases with a remainder the player also switched the lower tab back to Inventory and clicked the locked host with the stack still on the cursor. The menu stayed open and the count did not change. Escape then returned only the remainder to the original upper group.

In the disconnect cases the lower tab stayed on Belt. The dedicated server kicked the lone QA player with the Workbench still open. We counted the drops with zero players online, then again on first login. For cases 6 and 7 the test moved the player to the one observed drop so normal pickup could collect it. Each stack landed in inventory slot 1. The player reopened the held Workbench, inspected the worn belt on page five, closed and logged in again. No second copy appeared. The full-acceptance control produced no drop.

The [loan return](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/StationPlayerInventory.java#L513-L534) runs on [normal menu removal](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/StationInventoryMenu.java#L53-L65) for a connected living owner. [WorkshopCursor](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/WorkshopCursor.java#L40-L70) excludes a departing player from the recovery snapshot. The drop is consistent with that path. **Recovery depends on the drop still being available.** The test does not establish safety if another player takes it or the item despawns. We found no new component or custody defect. A kick does not simulate a crash or an orderly server shutdown.

## Why this row

The [guide](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/docs/belt-workshop.md#L9-L21) distinguishes two owners of stock in the same screen. A partial transfer can leave three quantities to reconcile between the two belts and the cursor. Losing the exact source on close, returning all 23 after accepting two, or combining the wrong component would each give a distinct error.

| Existing evidence | What it establishes | Boundary for this follow-up |
| --- | --- | --- |
| [#484 capacity and occupied gear](../capacity/README.md), [#744 group notice](https://github.com/zekenaulty/Coppermine/issues/744#issuecomment-8140482749) | Full, partial, retry, stocked belt changes and refusal feedback | Reuse the capacity condition, add simultaneous held and worn owners |
| [#542 returns](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/docs/evidence/belt-return-542/README.md), [routing GameTest](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/testmod/java/dev/zythis/coppermine/StationInventoryIntegrationGameTests.java#L52-L74), [host guard](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/testmod/java/dev/zythis/coppermine/StationInventoryIntegrationGameTests.java#L163-L188) | Worn loans, two separate targets and replacement protection | Test the combined live interruption with exact components. No replacement race or extra number-key testing |
| [#250 exits](https://github.com/zekenaulty/Coppermine/issues/250#issuecomment-8142585999), [#484 timed production](../timed/README.md) | Normal Shift into both input orders, refusal, delayed close and competing outputs | The two partial closing callbacks were distinct from draws. Shift exited empty-handed. These cases leave actual items on the cursor |
| [#414 craft controls](https://github.com/zekenaulty/Coppermine/issues/414#issuecomment-8141425265), [#484 shared refinery](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8082014367), [factory restore](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8089267353) | Worn and placed craft counts, another player modifying a grid, and interrupted production with saved cursors | No repeat of crafting, two-player load or crash fixtures |
| [#482 delayed held belt](https://github.com/zekenaulty/Coppermine/issues/482#issuecomment-8140364255), [#484 plain belt binding](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8091041151) | Held-host storage under delay, component separation, capacity, restart and binding controls | Use only the existing **+ Belt** button and ordinary left-click here. No matching gesture or bulk transfer changes |

Keep #484 open. This covers the held-host row for these actions. The other matrix rows retain their existing limits, including simultaneous changes by a second viewer, full engine and tank operations, rotating Item sides, filtered recipe state and competing orders. [Item sides](https://github.com/zekenaulty/Coppermine/pull/741#issuecomment-8139373503) and [Components](https://github.com/zekenaulty/Coppermine/pull/743#issuecomment-8139208280) have separate PR evidence. No page policy change or new player preference claim.

## How to verify

Run `python3 -B check.py` here. The standard-library checker recomputes each phase and checks exact item components, slot assignments, belt IDs, cursor, drops, reconnects and the final save. The five entries in `split` are Alpha amounts in the held belt, worn belt, actual cursor, ordinary inventory and ground. The 10 Beta items always stay split 3 held and 7 worn. Each stock entry has a one-item type key. Its physical amount is `Quantity`.

* Alpha and Beta are both sand, with their custom names and distinct `minecraft:custom_data` values `Case:1` and `Case:2`. Live inventory slot 94 mirrors Curios. Every checkpoint checks it against the worn stack and counts the latter once. The final saved inventory has no mirror.
* `execute if items entity QA_Conductor player.cursor *` gives the physical carried count. The two component predicates give `componentCounts`. The recovery attachment must describe the same item, components and count while open. Never add the recovery copy to the total. Commands are sequential with surrounding ticks, with input stopped during counts. The client bridge's active slots cover the upper drawer and hotbar. Lower group counts come from server stock and screenshots.
* [Replay](replay.py) used the same stopped disposable `f250s` pair as the [exit evidence](https://github.com/zekenaulty/Coppermine/issues/250#issuecomment-8142585999), relaunched directly with the diagnostic mod removed. The same product jar on both sides has SHA-256 `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf`. The build corresponds to [33b1115b](https://github.com/zekenaulty/Coppermine/commit/33b1115b1133ea83b548fbf44c7ee75191407894), identical product sources at [35b107b0](https://github.com/zekenaulty/Coppermine/commit/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0). No observer or delay relay in this comparison. Dedicated loopback, flat seed 484, Survival, English, 1280 × 800, GUI scale 3, 40 FPS cap and isolated input. No played instances or saves.
* On that dedicated QA fixture, set `C` and `S` to the marked client and server runs, `OUT` to a new folder and `PYTHONPATH` to McBotty and its scenarios. Start the sole QA_Conductor client in-world with no menu open. Use `python3 -B replay.py` on its private display. Fixture setup replaces QA gear and inventory between cases. The initial test was staged up to the first open for item and slot validation. Replays perform that same setup in one pass.
* After disconnect, zero players, verified shutdown with `recovery_stop.stop_and_verify` and server launcher exit zero, run `python3 -B stopped.py > "$OUT/stopped.json"`. Then run `python3 -B check.py "$OUT"`. Only the last case persists in the stopped player record. The earlier disconnect cases have two live post-login checks each.
