# Storage transfer dock verification — Copperline 0.36.3

This change implements [issue #44](https://github.com/zekenaulty/Coppermine/issues/44):
one shared temporary storage-item slot with Import as the initial direction
and an explicit Export option. The player opens a host, inserts one supported
carrier, selects a direction, and clicks Transfer. Insertion alone never
moves supplies. See the [player guide](../../storage-transfer.md).

## Scope and transaction rules

The six host menus are Project Table, Advanced Refinery, Quarry Refinery,
Work Belt, Companion, and Artisan. The same carrier families are accepted.
Portable Workbench/refinery views use their existing attached storage.
Belts need at least one installed storage page; no new paid module is added.

The core plans on detached item representatives and exact integer counts.
It computes room before changing either inventory, prepares both stores,
publishes their inventory changes, then notifies menus and portable caches.
Total moved quantities use a long value and travel to the client as four
16-bit parts. A billion-item group does not require a billion-item stack
or a loop of ordinary stack withdrawals.

Project Tables and Advanced Refineries expose their counted supply drawer.
Companions expose installed cargo and fitted table supplies. Artisans expose
their own general stock. Quarry Refineries expose only the first uncommitted
intake and finished output; imports retain native cobblestone eligibility
and intake limits. Jobs, intermediate queues, rolled products, crafting
grids, samples, fittings, tools, and fluids are not transfer stock.

Supported carriers and other inventory-bearing items stay in their source.
Empty ordinary storage blocks without inventory data may move as materials.
Packed inventory updates preserve other component and NBT fields, update
both native representations when legacy block-entity data and CARGO coexist,
and migrate old drawer entries without leaving another active copy. The
canonical Work Belt Stock inventory remains shared with its portable workshop.

Server actions check the exact player and active menu, host validity and
edit access, carrier eligibility, native locks, companion ownership/recovery,
and self identities. Preview checks are quiet and do not initialize recovery
state. The slot is appended to preserve existing slot IDs. Shift-click output
ranges end after the exact 36 player slots. Native menu cleanup returns the
carrier on close and navigation, using normal player-drop overflow if needed.

## Server regression coverage

Nine new GameTests exercise:

- A 1,000,000,017-item import/export round trip with exact named and ordinary
  groups and preservation of packed grid, pin, modules, depth, and name.
- Partial room, blocked types, and nested carriers, retaining every unmoved
  unit in its source.
- Advanced Refinery, Work Belt, and Companion round trips, including non-stock
  state, owner identity, and recovery tickets.
- Locks, foreign and obsolete carriers; stale menus, a different player,
  self-belt use, unsupported items, and multi-item carrier stacks.
- Default Import, no implicit movement, and explicit Import/Export through
  all six native menu types.
- Repeated close with and without backpack room, preserving carrier contents.
- Player-to-dock routing, occupied-dock refusal, unchanged ordinary supply
  routing, full-backpack refusal, exact player-slot return, and mirror denial.
- Quarry intake/output versus paid or intermediate work, and Artisan stock
  versus its fitted tool and committed output.

The first run passed all nine new cases but exposed an older test's assumption
that the table buffer mirror was the last menu slot. That test now addresses
its stable BUFFER_MIRROR ID and retains every prior non-extraction assertion.
The corrected full suite passed all 647 required tests.

Concurrent PR #45 was integrated from the original base
`70602bc5e5378fb1ede786a2b597c5655a1b6633` to
`1c4f647eafbd80706c8b11945a36d26c8465b0b5`, preserving all 33 task files.
The combined source passed all 647 required tests again.

PR #46 then advanced main to `66af6138605fb4688e9432d8e039ce47c679ef17`.
Its seven paths did not overlap this change, and all 33 source/configuration/
test/guide files retained their snapshot bytes. The final combined suite,
including its new runtime storage mods, passed **all 649 required tests**.
See [integration.json](integration.json) and [validation.txt](validation.txt).

Independent review found no blocker in menu authority, close/navigation
cleanup, exact player ranges, or the read-only buffer mirror. A final guide
review found no material mismatch with the implementation. The PR #46 review
inspected the pinned container jars and InvTweaks refill handler: the new
inventory-bearing containers encounter the existing nested-storage checks,
their item IDs are outside the carrier whitelist, and auto-refill uses the
player entity inventory rather than the private transfer container.

Authoring checks passed: 18 Python tests, treatment-data generation, and the
quest check covering 13 chapters, 87 journal entries, and 73 generated files.

## Native client review

The [native review](native-client.md) contains the full method, screenshots,
input receipts, quantities, and boundaries. Actual mouse input imported 273
items, then exported 289 including the host's 16 iron ingots, preserving the
named carrier. Seven cursor-held sticks survived blank-card and disabled-
control clicks on both table and belt without drops. All six screens were
inspected; table and both refineries also fit at an actual 320×240 logical
GUI size. The narrow Advanced card heading elides while both controls remain
fully readable. Both client runs saved and exited with code 0.

Native review is pinned to base `1c4f647` plus the transfer working tree.
The [48-class manifest](native-client-classes.sha256) pins the production
classes used by those runs. The later PR #46 runtime additions were tested
in the final server suite; they were not part of these native client runs.
The transfer implementation did not change between those bases.

Review helpers exist only in the test source set and require an explicit
review property and the owning integrated player in the exact disposable
Omni Tool Review world. Fixtures/menu opening do not perform dock insertion,
direction changes, or transfers. These checks do not establish Survival
acquisition or a manual matrix of every host/carrier combination.

## Release and source records

[release.json](release.json) records the final jar digest, metadata, ZIP
integrity, production-class equality against the tested build, and exclusion
of every test-source class. [source-snapshot.sha256](source-snapshot.sha256)
pins all 33 changed source, configuration, test, and guide files; evidence
files are excluded to avoid recursive hashes.

This evidence qualifies the local build. It does not claim installation
into the owner's running Minecraft instance.
