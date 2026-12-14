# Inventory return through accessories and belt stations

December 14, 2026. Fixes [issue #83](https://github.com/zekenaulty/Coppermine/issues/83), following the original return feature in [PR #81](https://github.com/zekenaulty/Coppermine/pull/81).

## Behavior

A Project Table return belongs to the current inventory navigation visit. Accessories, JEI recipe views, and the belt's Supplies, Workbench and Refine screens preserve the exact original table. Accessories offers Back directly; ordinary Inventory retains Back, Belt and Skills. Backspace returns unless a text input consumes it. Curios' cosmetics control remains unobstructed.

Closing to the world ends the visit. Opening an unrelated server menu, disconnecting, or changing dimension retires its authority. Return validates the ticket, source entity, dimension, distance, access and both relevant cursor stacks before closing the current menu. Replacing the worn source belt does not revive its cached workshop.

Belt shortcuts validate the existing inventory or station menu and the fitted destination before replacing either. Missing or locked destinations leave the source intact. Linked station menu providers retain native server cleanup while suppressing the redundant client-close packet that would otherwise briefly return the UI to the world.

## Cause and implementation

The original client ticket was attached to one exact InventoryScreen object, while every server menu-open event discarded the target. Curios creates a replacement inventory screen when toggled, so both sides independently lost the visit. The client now recognizes the supported inventory views, and the server retains only named personal menus and the original or belt-owned station context.

The final native exit check also exposed an event-contract detail: Minecraft.setScreen(null) does not fire ScreenEvent.Opening. A client tick retires the visit on a real world screen, and a new opening from the world clears it even before that tick. The explicit synchronous station-to-inventory hop is scoped; there is no timed grace period or globally sticky last-table address.

## Verification

[native-tests.json](native-tests.json) records twelve selected native GameTests: ten return-navigation tests and the two existing belt inventory-key tests. Coverage includes repeated real Curios menu round trips, direct accessory return and crafting inputs, both cursor guards, exact original-table provenance through belt/refinery/Skills menus, actual client-close packet behavior, unrelated menu invalidation, wrong/consumed tickets, distance and replacement checks, a replaced portable source, and unavailable or locked belt destinations.

[client-receipt.json](client-receipt.json) records native mouse/keyboard interaction and corresponding client/server readback in the disposable Skill Tree Review world. The review exercises the reported accessories detour, the fitted belt/workbench/refinery loop, JEI viewing, Backspace and direct Back, cursor conservation, text editing and a later fresh inventory visit. These are focused navigation checks, not a full repository-suite run or a Survival progression test. Supplies and progress are QA fixtures.

The client review caught and corrected the Curios cosmetics-button overlap and the true-world-exit lifetime edge before publication. An initially hand-authored QA belt lacked its required storage page; the fixture was corrected before the completed belt navigation checks. That setup error was not treated as evidence of the user's navigation bug.

Release build and source hashes are recorded in the client receipt. Test fixtures are excluded from the release JAR. The proposed multiple masteries and Omni blade were not implemented in this fix.
