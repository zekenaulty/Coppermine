# Gunpowder and alternate washing verification — Copperline 0.36.5

This change implements [issue #53](https://github.com/zekenaulty/Coppermine/issues/53).
The [player guide](../../powder-and-washing.md) gives the complete recipes,
yield choices, refinery controls and export behavior.

## Recipe and progression decisions

The early shaped craft consumes two charcoal and one flint for one vanilla
gunpowder. An unheated native Create mixer consumes the same ingredients for
two powder. The manual recipe fits a 2×2 grid and is shaped deliberately:
Create also admits shapeless crafting recipes to its mixer, where an otherwise
identical lower-yield recipe could compete with the dedicated mixing recipe.
Both recipes use charcoal directly and leave Coal Dust, carbon pellets,
diamonds, XP and existing heat prerequisites intact.

Loose zinc washing retains two washed grains and adds a 1/18 powder chance.
A nine-fines zinc pile retains two washed piles and adds a 50% powder chance.
The generator owns both forms. Their expected powder per original fine is
equal, and their powder per finished zinc matches the pinned native Create
crushed-zinc route. Individual random batches need not match those averages.

The native IDs `create:splashing/gravel` and `create:splashing/sand` are
overridden once. They preserve their original flint/iron-nugget and clay rolls
and add 25% tin fines and 10% gold fines respectively. Existing sand crushing
already produces guaranteed clay and a 15% gold-fines roll and remains
unchanged. Dedicated mesh yields remain higher. Gravel crushing still omits
the native sand return because the pack's sand-to-gravel milling route would
otherwise allow a repeating resource-producing loop.

## Refinery processing and export

The generated cobble line selects Gravel crush, Gravel wash, Sand crush or
Sand wash. Its plan uses the actual native recipes and their processing costs.
Gravel crush remains the default and the only route that adds fitted mesh
outputs. The deepslate lane is independent. Switching resets unpaid source
progress while retaining already-paid outputs. Packing and reloading preserve
the selected route and pending products.

The new Products face role is appended without reinterpreting existing
Storage, Input, Crafted Output or Disabled settings. It exposes finished
drawer goods, personal smelting and mechanical-crafting result trays, paid
table-crafting leftovers and each completed pending-output entry. It neither
starts a new pinned craft nor exposes working grids, kiln inputs or fittings.
While Refine is enabled, its consolidation, washing and kiln inputs remain
available for finishing. Physical extraction follows Storage's existing
semantics and ignores crafting reserves.

Each pending result has an address that remains stable while earlier entries
or lanes drain. Extraction updates exactly the returned count; previews and
simulations do not consume stock. Saved work contains the remaining physical
stacks rather than a recipe to roll again. An existing capability handle
checks the actual current block and face role on every call. Ordinary tables
reject Products through both menus and saved settings. Paid washes, including
valid jobs with no output, finish after Refine is switched off without paying
for another input.

## Verification

All **689 required native GameTests passed**. Ten added cases exercise:

- Actual Project Table crafting and an unheated native mixer, including exact
  ingredient spending and the higher-yield recipe selection.
- Native zinc probability definitions, guaranteed metal results, packed/loose
  normalization and rejection of repeated washing of finished goods.
- All four generated refinery routes and finishing tin and gold into ingots,
  with mesh bonuses confined to Gravel crush.
- Exact counts and item components across every completed output destination,
  partial extraction, save/load, packing, craft counters and stale handles.
- A real zinc wash behind a full drawer, packing during paid work, then a
  powder-filtered brass funnel reaching powder behind washed metal.
- Native hopper and conduit export under backpressure, with no grid access.
- Belt and companion refinery persistence, including zero-result paid timers.
- Real button packet encoding, synchronized route values, all six Products
  faces, ordinary-table rejection, old action IDs and authority boundaries.

All **22 Python authoring tests** passed. The generators are current; the quest
check covers 13 chapters, 87 journal entries and 115 generated files. All
1,292 main resource JSON files and 13 chapter JSON files parse.

Independent read-only review found no blocking defect in the introduced
production, export or menu changes. It checked pending-address stability,
timed-output exclusion, craft accounting, persistence, current-host checks,
ordinary-table rejection, old action IDs, and preservation of the recently
merged FE generator and hearth behavior.

[validation.txt](validation.txt) records commands, outcomes and log hashes.
The initial test-only compilation required explicit interface casts for three
ambiguous inventory-count helper calls. The full successful run followed that
correction. After the initial successful run, upstream PR #54 and then PR #55 landed. The task sources were retained, its shared language additions were merged, and the complete server suite and release build were repeated on the combined main. A final clean test compilation resolved a generated constructor debug-name difference; see [compiler-parity-note.txt](compiler-parity-note.txt).

The bounded [native client review](native/README.md) records actual menu clicks,
paired client/server state and compact-screen screenshots. Its supplied QA
fixture does not establish Survival acquisition rates or a long-duration
production benchmark.

## Release qualification

[release.json](release.json) records the version, jar size and SHA-256 digest.
ZIP integrity passed. All **881 production classes** match the tested
compilation byte for byte, none of the test source classes is present, and ten
checked recipe and language resources match source. The release was built on
main commit `fafd86e24f0cc779e448451a3ecd827e6a2e9cfd`, including the preceding
FE power, electric-light, generator-rotation, water-dynamo and climbing-wire changes. All forty
refinery/control class files checked in the earlier native review remain byte
identical in this final build.

[source-snapshot.sha256](source-snapshot.sha256) pins changed implementation,
authoring sources, generated data, tests and player guides. Evidence files are
excluded to avoid recursive hashes. This record qualifies a local release
build; installation into the owner's Minecraft instance is not established.
