# Copperline station interface refinement

Date: 2026-12-12. Baseline reviewed: `4f52bac6aaa4cbddd823b8a57274d4a3a60bab33`.

## Implemented direction

The Project Table now has three distinct regions: a capability rail, the current workspace, and inventory actions. The rail answers **what this station can do**; the workspace answers **what I am doing here**; the supplies header contains **how I find and organize items**. This keeps the original Minecraft item grid, slot positions, and interaction behavior while giving new fitted capabilities somewhere predictable to live.

The change is implemented in the game client. The images below are **layout reconstructions, not captures from a running Minecraft client**. Their control coordinates and colors come from the Java source; the font, item rendering, hover behavior, and JEI overlay are not simulated.

![Project Table capability rail, supplies workspace, and item-side editor reconstructed from source bounds](station-ui-layout.png)

Sources: [ProjectTableScreen](../../demo/src/main/java/dev/mycraft/copperline/client/ProjectTableScreen.java), [StationUi](../../demo/src/main/java/dev/mycraft/copperline/client/StationUi.java), [StationNavigation](../../demo/src/main/java/dev/mycraft/copperline/client/StationNavigation.java). The editable reconstruction is [station-ui-layout.svg](station-ui-layout.svg).

## What was crowded, and what changed

| Area | Previous pressure | Implemented refinement |
| --- | --- | --- |
| Table header | Station title, Find, and Sides competed for the same short strip. | Normal title receives the full 160-pixel text region. Find lives beside Sort in the supplies header; Item sides is a capability. Find's text field appears only while searching. |
| Station capabilities | Small side tabs used inconsistent widths and abbreviations; every future module would add more competing controls. | A shared 66-pixel rail lists installed capabilities, with readable names, help, and a distinct selected marker. |
| Shared supplies | Page controls, storage title, and actions read as unrelated controls. | A single supplies strip contains title, page selection when needed, Find, and Sort. Native item positions are unchanged. |
| Item routing | Routing competed with normal storage actions. | Choosing Item sides replaces the supplies area with the existing side editor. Reset appears only there. Workbench or Escape returns to supplies. |
| Refinery | Narrow top tabs competed with title and machine reset; production switches used cramped `+` and `−` state text. | Shared rail separates Workbench, Refine, Kiln bay, Smelt, and fitted Craft grid. Lane switches have a persistent selected marker and explicit Enabled/Paused hover help. Unpack has its own secondary location and explains the existing empty/drained requirements. |
| Tooling | Entering the tooling bench had no matching direct route back to the station. | The same rail provides Workbench and selected Tooling. Returning closes the native bench normally and returns its actual inputs. |
| Mechanical crafting | Tiny tabs and a second Workbench button competed with the larger grid. | A single readable top capability row, one primary Craft button, bounded live status, and compact next-grid requirements. The larger 9×9 workspace keeps its native geometry. |
| Golem diagnostics | Long status messages could cover neighboring information, while applied learning was absent. | Bounded status regions with full hover text, a compact discipline/level plus RPM line, and detailed learning hover information. Assembly target labels and empty-state instructions are bounded to their cards. |

The Project Table body remains **176×240**. The physical craft grid starts at `(17,16)` with an 18-pixel pitch; the result remains `(141,34)`; supplies start at `(8,90)`; player inventory at `(8,158)`; hotbar at `(8,216)`. The menu still owns all slot IDs, including off-page storage and ghost slots. Those invariants matter to shift-click, number keys, carried-stack behavior, recipe transfer, and the table's existing paging/search integration. See [ProjectTableMenu](../../demo/src/main/java/dev/mycraft/copperline/ProjectTableMenu.java).

## Reusable components

### StationUi

`StationUi` is a small client rendering vocabulary, independent of server machines and recipes. It provides:

- A parchment body, dark green work panels, ink labels, copper accents, and named success/warning/error colors.
- A common beveled frame and panel treatment.
- Native-size item wells: a 16-pixel item within an 18-pixel slot pitch. Callers pass the actual menu slot's coordinates.
- A separate ghost-choice treatment with opposed brass corners. A ghost choice is visually different from physical inventory without depending only on color.
- A native `Button` subclass with common idle, hover, focus, disabled, primary, and selected rendering. It retains Minecraft button events, focus navigation, narration, and tooltip behavior.
- Selected controls with both a leading marker and underline. Selection means the current view or enabled state, while disabled actions use a different treatment.
- Finite, clamped progress rendering and fixed-width line/status rendering, so unexpected live values do not draw across controls.
- A shared compact golem learning line and a hover surface for the complete synced skill details.
- Fallback translation keys under `gui.mycraft.station.*`. New strings can be localized without changing each screen's rendering code.

The common frame, slot and/or button primitives now serve Project Table, refinery, Tooling, mechanical crafting, Kiln, Precision, Compact Water Mill, Quarry Order, Milling Outlet, Process Golem, Artisan Golem, Assembly Golem, Gardener Golem, and Garden Pot interfaces. Machine-specific contents and useful identity colors remain owned by their screens. This is a reusable Minecraft UI vocabulary; it does not introduce a web layout engine or replace native container mechanics.

### Coverage inventory

The registration/source inventory contains **14 custom container screen classes**. All 14 now use the shared frame. Adoption is intentionally more substantial in the Table/refinery family than in small dedicated machine screens; the table below makes that distinction explicit. “Local” means that a screen retains its existing purpose-specific drawing or layout, not that the whole screen bypasses the shared style.

| Screen | Shared rendering/components now used | Navigation and remaining local presentation |
| --- | --- | --- |
| `ProjectTableScreen` | Frame, panels, physical slots, normal buttons, capability rail, bounded title | Workspace reorganized. Native Find field, custom arrow-only page buttons, depth-aware remembered-recipe overlay, and inventory counts remain local. |
| `AdvancedWorksClient.PlantScreen` | Frame, panel, slots, buttons, selected toggles, progress, bounded status, capability rail | Refinery, kiln-bay and smelting views share one rail. Mesh labels, tray arrows and fluid/status content remain local. |
| `ToolmakingClient.Bench` | Frame, slots, bounded status, capability rail and its buttons | New safe return navigation. Input/result card and operation description remain local. It does not use the dark-panel primitive. |
| `GridCraftingClient.GridScreen` | Frame, slots, buttons, selected state, progress | Reorganized horizontal capability row, bounded right-side state, primary Craft action. Grid outlines and 9×9 layout remain local. |
| `KilnScreen` | Frame, slots, buttons, selected bank/view, shared side editor | Existing horizontal bank layout, heat selector, warm process panel, flame bars and batch glow remain local. No capability rail was added. |
| `PrecisionScreen` | Frame, physical inventory slots, buttons | Existing extraction-policy controls and 20-pixel selected ghost-sample strip remain local. No larger workflow redesign was made. |
| `CompactWaterMillScreen` | Frame, buttons, selected RPM | No item slots. Existing speed/direction diagram, torque information and compact control layout remain local. |
| `QuarryOrderScreen` | Frame, buttons, selected order | No item slots. Existing production-order explanation and result-flow presentation remain local. |
| `MillingOutletScreen` | Frame, slots, buttons, selected order | Existing grade/order placement, outlet destination information and item display remain local. |
| `ProcessGolemScreen` | Frame, physical slots, buttons, progress, bounded status, learning line/hover | Existing target choice and recipe controls remain local. |
| `ArtisanGolemScreen` | Frame, physical slots, buttons, progress, bounded status, learning line/hover | Existing target and fluid layout remain local; committed-tool lock is now visible. |
| `AssemblyGolemScreen` | Frame, physical/ghost slots, buttons, progress, bounded text, learning hover | Existing target/requirements/inventory-reference organization remains local, with corrected text boundaries and header hierarchy. |
| `GardenerGolemScreen` | Frame, physical/ghost slots, bounded status/counters, learning line/hover | No native buttons to replace. Crop/tree reference interactions and green workspace panel remain local. |
| `GardenPotScreen` | Frame, physical/ghost slots, clamped progress | No native buttons to replace. Existing crop choice, watering and growth layout remain local. |

`MachineItemSidePanel` is a shared component rather than a separate screen. It now uses the shared button renderer and selected markers, and bounds its labels. Its face-role strips and orientation-specific labels remain specialized. There is no custom container screen in this inventory with only button adoption and an untouched outer frame; the limited-adoption cases are frame/slots/buttons around their existing workflows.

Existing Create/vanilla screens, FTB Quests, JEI's own browser, Jade/goggle overlays, and in-world wrench/item interactions are not replaced by these client components. Blocks that expose controls through those existing game surfaces keep that interaction model. The remaining one-off drawing listed above is the concrete next consolidation work; this pass does not claim every machine has the Table's new navigation architecture or a complete workflow redesign.

### StationNavigation

Each `StationNavigation.Entry` contains only:

1. A visible label and explanatory help component.
2. An availability predicate, read from synchronized menu state.
3. A selected predicate.
4. An action that uses the menu's existing server action, or changes an already-supported local view.

`sync()` handles entry visibility, vertical packing, selection, and the common carried-item guard. A selected entry remains clearly visible and cannot dispatch duplicate navigation. The component owns no inventory slots, recipe state, unlock rules, or server permission decisions.

The rail is **66 pixels wide**, with a **4-pixel gap** from the body and a **20-pixel row pitch**. Refinery and Tooling bodies are shifted only when necessary to keep the rail within the minimum tested horizontal viewport. The Project Table already has enough margin at 320 pixels. These are screen positioning adjustments, not menu slot moves.

The rail exposes a `Rect2i` through each screen's `capabilityAreas()`. [ProjectTableJEI](../../demo/src/main/java/dev/mycraft/copperline/compat/ProjectTableJEI.java) registers that area for Table, refinery, and Tooling, allowing JEI to reserve it instead of putting bookmark entries over the controls. The existing recipe transfer slot lists and handlers are unchanged.

### Adding another capability

Use the following contract when extending a station:

1. Add or reuse the synchronized capability flag and the server menu action. The server remains responsible for installed-module checks, current menu identity, reach, item ownership, and any operation-specific conditions.
2. Add one rail entry using the synchronized availability flag. Keep its label short and put installation or operational detail in help. Avoid adding another permanent button to the table title strip.
3. Build the capability's working area using the shared frame, panel, button, status, and progress functions. Keep slot coordinates owned by the menu. A physical slot must remain a native slot; a choice/reference must clearly remain a ghost.
4. Put common navigation in the rail, local task controls in the workspace, and item finding/organization beside the inventory they affect. Expose advanced controls only in the view that needs them.
5. Reserve additional geometry with the JEI handler. For a wider workspace such as the 9×9 crafting screen, a compact horizontal row can reuse the same button vocabulary without making the native grid smaller.
6. Keep live text bounded, and provide full content on hover where truncation would hide a reason or counter. Preserve normal keyboard, item-click, and focus behavior.
7. If entering or leaving the capability moves temporary inputs, test the real menu lifecycle with a component-rich item. A visually correct tab is not sufficient evidence of inventory safety.

## Golem learning surfaces

Process, Artisan, Gardener, and Assembly interfaces now use the synced `learningSummary()` and `learningDetails()` API from [AbstractMechanicalGolemEntity](../../demo/src/main/java/dev/mycraft/copperline/AbstractMechanicalGolemEntity.java). The short line identifies the discipline actually being used and its level; hovering exposes the detailed per-discipline progression. RPM remains visible alongside it. This keeps the learning interface consistent between golem roles without duplicating XP calculations in the client.

Artisan Tooling also shows an **In use** tool heading while a committed batch locks that tool, with a tooltip explaining that it becomes available when the batch is delivered. The client reads the real lock state rather than predicting it. Gardener lifetime counters are width-bounded and retain complete counts on hover. Assembly's recipe variant count and yield suffix fit before its recipe controls instead of overlapping them.

Server-side XP semantics and persistence are documented separately in the golem learning work. This UI does not grant experience, add processing speed, or alter costs.

## Navigation safety and validation

The one new server navigation action is `ToolmakingMenu.BACK_TO_WORKBENCH`. It accepts only the known action, a server player, the player's current menu, a valid nearby fitted table, and an empty carried stack. It then calls the ordinary menu-opening path. The previous menu's `removed()` returns the two physical inputs; the preview is never paid out as an item. See [ToolmakingMenu](../../demo/src/main/java/dev/mycraft/copperline/ToolmakingMenu.java).

[StationNavigationGameTests](../../demo/src/testmod/java/dev/mycraft/copperline/StationNavigationGameTests.java) exercises that real lifecycle with a named, enchanted, upgraded, experienced, damaged Omni-Tool and seven copper repair ingots. It first verifies that a distinct unpaid repair preview exists, rejects inactive/unknown/carried/remote actions without altering inputs, returns to the Workbench, rejects a repeated stale action, and checks exact input quantities and component identity across the player's inventory and any native drop fallback. Shared table stock must remain unchanged. Its embedded Netty channel replaces only the absent test socket; it does not replace `openMenu` or `removed`.

The first native run exposed the fixture's missing connection channel during NeoForge menu opening. That test transport was corrected to match the repository's other real-menu GameTests. **Final validation on 2026-12-12: all 373 required native GameTests passed, including the complete Tooling navigation regression and unpaid-preview assertion.** The GameTest server completed in 37.54 seconds; Gradle reported `BUILD SUCCESSFUL` in 1 minute 15 seconds. The [main refinement report](copperline-refinement-2026-12-12.md) records the integrated build/test receipt; the run output is `native-tests-final.log` in the session workspace.

The source-based geometry check passes:

```sh
python scripts/station_layout.py
python scripts/station_layout.py --render
```

It checks **12 table state combinations**, control-to-control and control-to-active-slot collisions, preserved native slot coordinate expressions, and capability rail placement at **320, 427, 640, and 854** GUI pixels of viewport width. `--render` also regenerates the SVG reconstruction. The example's maximum page count is read from `ProjectTableEntity.MAX_EXTRA`, currently nine pages. The PNG is a raster copy of that SVG.

`git diff --check` is also clean. The final native run compiled the Java client sources and JEI integration with the last label-bounding refinements.

A separate [font-metric receipt](station-ui-font-metrics-2026-12-12.json) verifies **28 of 28 compact English labels** against the actual Minecraft 1.21.1 default bitmap resources. It reads the bundled glyph alpha bounds and space advances using the pinned `BitmapProvider` advance rule, rather than estimating a monospace width. For example, Workbench is 53 pixels inside the rail's 58-pixel text region, Supplies is 41 pixels inside its 43-pixel region, and the wide crafting screen's Craft grid label is 51 pixels inside its 52-pixel region. No tested label overflowed. The receipt includes resource hashes; [check_station_labels.py](../../scripts/preview/check_station_labels.py) reproduces it with Pillow and the locally generated resources jar:

```sh
python scripts/preview/check_station_labels.py --output docs/audits/station-ui-font-metrics-2026-12-12.json
```

Live display setup was attempted using the installed Xorg dummy driver and Mesa software graphics. The workspace rejected UNIX socket creation with `Operation not permitted`, so Xorg could not establish a display and Minecraft's graphical client was not launched. No alternative transport was used to bypass that restriction. The main report records this limitation. Geometry checks, bitmap text measurements and dedicated-server tests do not prove focus/narration, native item tooltips, interactive JEI placement, resource-pack fonts, or translated label widths; the images remain explicitly labelled reconstructions.

## Remaining live playtest checks

The following checks provide information that a source reconstruction and dedicated server cannot:

- Open a fresh Table, a multi-page Table, and a fitted refinery at several GUI scales. Confirm title, selected view, supplies controls, tooltips, and JEI bookmarks remain readable with the actual Minecraft font.
- Pin/unpin a recipe, transfer from JEI, shift-click results, use number keys, and move a carried stack near the rail. Recheck Find by mouse and Ctrl+F, Enter/Shift+Enter, Escape, wheel paging, and live hopper/teammate stock changes.
- Enter Item sides and return using both Workbench and Escape. Verify the contextual Reset, face selection, role selection, and result-buffer Take control.
- Move among Workbench, Refine, Kiln bay, Smelt, Craft grid, and Tooling; observe state selection after a server update, and verify no alternate view obscures a native slot.
- With a working golem, confirm the discipline/level line updates, detailed XP hover is readable, and an active Artisan batch exposes and releases its tool lock correctly.
- Exercise a long item name, missing ingredient message, large Gardener counters, and multiple Assembly recipe variants. Ensure full information remains available on hover where the compact line is shortened.

The mechanical crafting screen's pre-existing **248×282** body still needs at least that much vertical GUI space. Its large recipe grid was preserved in this pass; fully responsive small-height layout would require coordinated menu/slot geometry and JEI work. The current primitives also retain existing mixed localization across older screens; the new fallback-key namespace gives future translation work a stable entry point. These are concrete next refinements, not capabilities claimed by the current implementation.
