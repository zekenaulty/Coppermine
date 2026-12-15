# Station inventory and navigation consolidation

December 14, 2026. Implementation tracked in [PR97](https://github.com/zekenaulty/Coppermine/pull/97).

## Player-visible changes

Fresh furnaces and empty Project Tables can enter belt and workshop supplies. Minecraft can attach an
empty container component to a newly crafted block; the admission check now inspects whether that
component actually contains anything. Loaded cargo, pending loot, protected companion state, Work
Belts and native non-nestable items retain their restrictions. A fresh golem's cosmetic name or paint
alone does not exclude it from supplies.

Shift-click sends empty eligible blocks to supplies. Loaded or protected supported carriers still
auto-dock in Transfer. An empty supported table can be put into Transfer manually for export, and
partial bulk transfers leave the unpaid remainder in its original source.

One server-owned navigation model supplies the destinations, order and selected state for Workbench,
Equipment, Reserves, belt controls, refinery views, Craft grid and Production. Every view of a given
host uses its current capabilities. Bare belts have Supplies; fitted tables open directly into
Workbench. A portable refinery adds its machine destinations and actual belt power/fluid controls.
Placed stations retain routing and their fitted production controls. The rail avoids the live FTB
sidebar without moving the player's sidebar or changing its settings.

The shared lower section keeps player inventory and worn armor, offhand and Curios accessible. When
the upper supplies already belong to the worn belt, the lower section shows ordinary inventory and
**Belt above** instead of offering the same stock twice. Equipment, filters and machine views without
that upper stock retain the lower Belt tab. A distinct worn belt remains available beside a held or
placed workshop. Reserves and Production remain compact settings forms.

The passive Upgrades card and Omni selector's redundant Open Work Belt action are gone. Bare belts
explain that a Barrel Drawer is fitted through a Project Table's Equipment view. The portable Belt
destination contains usable collection and refinery controls. Smelt contains the Trays and Kiln bay
subviews. The full mechanical grid's normal-height layout now includes the entire hotbar.

## Integration with belt removal

[PR98](https://github.com/zekenaulty/Coppermine/pull/98) landed during this work. Its removed-belt cursor
handoff is included in the final source. Picking up a worn host belt opens ordinary inventory with
that real belt on the cursor; picking it up at an independent placed station keeps that menu open,
returns to ordinary inventory and rebuilds the controls. The combined visibility rule is **a worn
belt exists and its supplies are not already displayed above**.

The merge preserves native equipment validation, workshop flushing and retirement, deferred portable
close, the synchronized client handoff, and exact held-host protection. Independent source review
checked those combinations and the external-panel drag guard.

## Verification records

The first native phase used source `b01c695197e7331b8ebe5cf2ea7d3b125f9bc91c`, equivalent to published
commit `3e6ad1b8309dbf3dbf2bdd6d41d0952630504caa`. Its production checkpoint was
`096c9ddba0a23208d3027856ae53cd4cdd865fc4`. The two initial receipts retain the complete outcomes:

- [Initial native cases](station-tests-consolidation.json).
- [Remaining native cases](station-tests-consolidation-remaining.json).
- [Native client interactions and source boundaries](client-receipt.json).
- [First-phase flow assertions](observation-checks.json) and their individual [readbacks](readbacks).

Ten of the eleven selected first-phase cases passed. The other case had a stale test expectation:
right-click on the upper Project Table drawer withdraws half the visible stack, while the former lower
Belt cell withdraws one. The corrected assertion expects four planks on the cursor, four in the table
and the same four in the saved belt, then verifies repayment and paid crafting. Production withdrawal
behavior was not changed to satisfy the test.

The final native phase uses merged source `8d74f184ae5c171751337b19c1fe2af908a36e7c`, equivalent to
published commit `8ed04f1853e255684750adeb45b2cd1a9685a754`, tree
`a89d6b09221cb5e3fb0df9e23ec9f1c6989bc47e`. It includes the final bare-belt hint, FTB rail positioning,
hotbar layout, corrected test expectation and PR98 integration. All **nine merge-affected native
cases passed**: all six cursor-transition cases and the three changed storage/crafting/Grid cases.
The [final native receipt](station-tests-consolidation-final.json) includes the corrected case's
successful rerun. Across both phases, **17 distinct cases passed**; repeated and renamed cases are
not counted again. The first-phase failure remains in its original receipt.

The [test overview](native-tests.json) distinguishes those source-pinned phases. All eleven
[final client assertions](final-observation-checks.json) also passed. Actual mouse input lifted the
portable belt before the transition and released it on vanilla InventoryScreen eighteen ticks later.
At a placed table, removal and re-equipping rebuilt controls in the same container. The complete belt
serialization stayed identical, including 75,000 iron, 128 planks and 91 diamonds; there was one belt
and no nearby drops. The placed table retained its pinned recipe, 33 logs and 48 copper.

The final grid hotbar was exercised by picking up and returning the Omni-Tool through real clicks.
The ordinary Inventory and lower Belt views remained usable afterward. The normal refinery and grid
rails cleared the measured FTB sidebar; compact Reserves and the bare-belt fitting hint fit their
recorded viewports. The client receipt includes 59 readbacks across both phases and ten unscaled final
screenshots. Archived readbacks use compact JSON with identical parsed values and serialized item
strings. The disposable world was saved and the native client stopped successfully.

![Fitted belt Workbench with one supplies view and the shared navigation](native/final-portable-workbench.png)

![Refinery controls retaining the same navigation, lower Belt and worn gear](native/final-refinery-belt.png)

## Release qualification

The ordinary release-profile **clean build passed in 33 seconds**. The [release receipt](release-build.json)
records the JAR SHA-256, unchanged production source and absence of testmod classes or resources.
Of 1,070 packaged production classes, 1,069 match the native test build byte for byte. The remaining
anonymous GolemBlockItem class differs only in a constructor parameter's debug name (`arg0` versus
`block`); executable disassembly is identical. The [verbose comparison](release-native-debug-diff.txt)
preserves that distinction instead of claiming an entirely byte-identical archive.

## Boundaries

The fixtures use the real Minecraft integrated client, native input and menu packets with supplied QA
items in a disposable world. These checks do not claim a full repository suite, extended multiplayer
qualification, an earned Survival progression trial or installation into the player's client.

At a 320×240 logical viewport the full 9×9 mechanical grid, personal inventory and external worn card
still exceed the available space. Use a lower GUI scale or larger viewport for that view. The bounded
layout fix targets the observed 427×267 normal viewport; the compact Reserves form is checked separately.

The user withdrew the apparent JEI grid-size report after identifying the wrong placed station.
This pass does not change JEI crafting-grid detection or recipe transfer. Its only JEI change adds the
Reserves rail to the existing extra-area exclusion so the overlay leaves that control space clear.
