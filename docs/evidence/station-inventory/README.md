# Personal inventory and worn equipment throughout the workshop

December 14, 2026. Implements [issue #88](https://github.com/zekenaulty/Coppermine/issues/88), following the inventory-return navigation work in [PR #84](https://github.com/zekenaulty/Coppermine/pull/84).

## Player experience

The lower inventory heading is now a pair of **Inventory / Belt** tabs. Switching tabs retains the same open menu, the item on the cursor, the station's work area, and the hotbar. Belt storage has its own paging, wheel navigation, exact stored counts, and sorting. Ordinary inventory sorting is available in the same header.

A **Worn gear** card beside the station exposes the player's actual helmet, chestplate, leggings, boots, offhand, and Copperline's Curios Back, Belt, Anklet, and Charm slots. These are the native inventory and accessory handlers, so putting on equipment immediately affects the player. Armor placement, Binding Curse, and Curios validation still apply.

The section is shared by:

| Surface | Coverage |
| --- | --- |
| Work Belt | Bare belt, storage drawers, expanded storage, magnets, Supplies and Filters |
| Project Table | Physical tables, refinery workbenches, belt-fitted tables, and portable workbenches |
| Refinery | Refine, Engines, Kiln bay, and Smelt |
| Mechanical Craft grid | Larger crafting grid, with deliberate ingredient placement |
| Equipment workbench | Placed-item and equipped-item repair, fitting, and toolmaking operations |

The generic player Inventory and worn-belt exits are removed from these station rails. A portable workshop still retains its own Work Belt route to collection filters and refinery settings; that is a station-control destination, distinct from the lower storage tab. Station-specific controls and refinery capabilities remain available. Screens outside this shared section retain the existing inventory-return behavior.

The integration includes main's [PR #89](https://github.com/zekenaulty/Coppermine/pull/89). Its Placed item / Equipped item controls remain above the shared personal section, so repairing or fitting equipped gear and moving inventory use the same open bench.

## Transfers and ownership

At a physical Project Table, shift-click exchanges station supplies with the selected lower storage. If the destination is full, the remainder stays at its source. Refinery transfers use the inputs shown in its current view. Mechanical crafting keeps manual ingredient placement: selecting a cell determines the recipe, so shift-click does not choose arbitrary grid cells.

A belt-owned workbench and its lower Belt tab show one live supply store. Shift-clicking between those identical stores does nothing; selecting Inventory restores transfers to the player's ordinary inventory. Crafting and production see the same paid items. Wearing a different belt at an independent station retires the old lower view before a delayed click can act on replacement contents.

While a belt owns the open workstation, its equipment slot is secured. Close that workstation before removing its host belt. Other equipment remains editable. The same protection covers direct pickup, shift-click, throws, and number-key/offhand swaps.

## Implementation boundaries

`StationPlayerInventory` appends the new slot and data addresses after each menu's existing addresses. Every counted belt group has its own stable address; hiding a tab or page does not repurpose a slot. Count previews cannot become physical items. Transfers debit the source before a machine callback, and any refund reads the latest belt state.

`StationInventoryScreen` and `StationPlayerInventoryUi` share the layout and interactions across the five screen classes. Equipment-card margins and disabled controls consume the complete pointer gesture, preventing vanilla outside-container handling from dropping an item held on the cursor. JEI reserves the new card's bounds.

Personal-section button actions occupy a negative range, separate from the equipment bench's positive quoted Apply actions. The equipment preview keeps its existing slot address; personal slots follow it. The equipped bench and personal section share one pointer-gesture owner, including read-only previews and disabled buttons.

The shared header replaces InvTweaks' automatically positioned buttons. Its normal inventory sort still uses the mod's native 36-slot player sorting. External sorting and quick-stack exclude these station menus so native Curios slots, counted storage, and work inputs cannot be treated as generic chest storage.

The embedded Curios section covers the pack's four single functional slots. Curios' separate cosmetics, rendering controls, and slots contributed by other mods remain in its full interface. With Curios absent, optional accessory slots are inactive and ordinary armor/offhand remain available.

## Verification

Native test and client-review receipts are recorded beside this document. Test stock and equipment are supplied fixtures in a disposable review world; they are not evidence of Survival acquisition or the player's installed build.

- Initial source `8f04ef0`: **24/24 selected native GameTests passed**, comprising the original 12 new tests and 12 existing crafting, navigation, return, and toolmaking regressions.
- Integrated source `59e09b3`, including main `b7513f6`: **17/17 focused native GameTests passed**. This run includes all 13 new tests, two existing placed-toolmaking tests, and two upstream equipped-toolmaking tests. These selected runs overlap; their counts are not a count of unique tests.
- Actual absent-Curios profile `2f48ba9`: **4/4 native GameTests passed**, covering ordinary gear/inventory, portable storage and chest-host locking, tab/hidden-slot safety, and held/worn belt transfers with stale-host rejection. The loader reports no Curios mod. Production/UI sources remain identical to `59e09b3`; subsequent source commits only correct optional API references in QA method signatures so that NeoForge can register the test fixtures with Curios absent.
- Actual mouse input verified live armor/offhand changes, Curios belt removal, exact counted storage and paging, inventory sorting that preserves worn gear, and complete cross-panel drag gestures followed by an ordinary inventory drag.
- On the integrated Equipment bench, the native repair preview showed a worn helmet with 40 damage. Apply consumed exactly one copper ingot, repaired the real worn helmet to zero damage, synchronized both client and server gear views, and kept the same menu open.
- Ordinary release build `-Pdemo -PcopperRelease build`: **passed** on source `2f48ba9`. The packaged `mycraft-copperline-0.40.0.jar` contains the shared production classes, passes ZIP integrity, and contains none of the classes from the 226 QA source files.

Detailed results: [selected native tests](native-tests.json), [native client interactions](client-receipt.json), [actual Curios-absent runtime](no-curios-runtime.json), and [release build and artifact hash](release-build.json). The optional QA loading failure and its compatibility correction are retained in [the diagnostic excerpt](qa-optional-linkage.txt).

## Native screen captures

These final captures use the integrated production source. Matching client/server state JSON is stored beside the images; the `final-` prefix distinguishes them from the earlier review run.

| Surface | Captures |
| --- | --- |
| Project Table | [Inventory](native/final-table-inventory.png), [Belt](native/final-table-belt.png), [compact viewport](native/final-table-compact.png) |
| Work Belt stages | [Bare](native/final-bare-belt.png), [one drawer](native/final-base-belt.png), [expanded storage](native/final-expanded-belt.png), [magnet filters](native/final-magnet-filters.png) |
| Belt-fitted stations | [Project Table](native/final-fitted-table.png), [refinery workbench](native/final-refinery-workbench.png) |
| Refinery modes | [Refine](native/final-refinery-refine.png), [Engines](native/final-refinery-engines.png), [Kiln bay](native/final-refinery-kiln.png), [Smelt](native/final-refinery-smelt.png) |
| Physical refinery | [Refinery](native/final-physical-refinery.png), [Craft grid](native/final-physical-craft-grid.png) |
| Equipped work | [Repair preview](native/final-toolmaking-repair-preview.png), [paid repair applied](native/final-toolmaking-repaired.png) |
| Mechanical Craft grid | [Inventory](native/final-craft-grid.png), [Belt](native/final-craft-grid-belt.png) |
| Curios absent | [Chest-worn belt](native/no-curios-belt.png), [no worn belt](native/no-curios-no-belt.png) |

At a 320×240 GUI viewport the existing FTB sidebar can overlap the top-left station rail. The shared personal header and gear card fit inside that viewport. The mechanical grid retains its existing 282-pixel height and is reviewed at a taller viewport.
