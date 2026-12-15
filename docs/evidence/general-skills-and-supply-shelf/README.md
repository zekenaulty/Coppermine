# General skills and Ada's supply shelf — validation

This change adds six finite General abilities bought with ordinary Minecraft XP,
and reorganizes Ada's catalog while preserving all 81 existing offers. The new
catalog has 99 offers in eight sections. Player-facing details and tuning are in
the [skill guide](../../skill-trees.md#general-everyday-perks-bought-with-minecraft-xp)
and [supply-shelf guide](../../supply-shelf.md).

## Source and runtime

The native client used Minecraft 1.21.1, NeoForge 21.1.268 and Create 6.0.10 with
the repository's pinned guidance mods. The implementation was integrated with
main `cddb0d2` (including the separately delivered server-owned arena/Hub claims)
before the final run. [Native source hashes](native-source.json) identify the
exact Java, resource, quest and audit files used.

The separately merged Underworks authoring change then advanced main to
`7e10853`. It was integrated before release; [the integration record](source-integration.json)
confirms that all 49 tested feature files remained byte-identical. A fresh native
client on that combined source passed the [two focused payment/loaded-recipe
integration checks](native-combined-main.json). The [actual world reopen](general-reopened.json)
preserved all ranks, the current wallet and both disabled choices. The subsequent
[save receipt](reopened-save.json) again matched both the player file and integrated
owner record to live data.

Tests ran through ordinary Minecraft GameTest commands in a disposable integrated
**Skill Tree Review** save. An authenticated task-local X display carried native
key and mouse input. The review bridge checks the exact world, owner and dimension;
it supplies fixture earnings and captures state, but does not dispatch purchases
or perk toggles. The user's actual game and saves were not involved.

The release profile is built separately, without `-PcopperTests`.
[Release qualification](release.json) records the artifact hash, required entries,
resource hashes, production bytecode comparison and exclusion of test classes and
fixtures. A development-client test pass alone is not treated as release packaging.
One unrelated anonymous Golem constructor has a different local-variable debug name
(`arg0` versus `block`) between incremental and release compilation. Its full
instruction disassembly is identical; [the verbose difference](release-debug-metadata-diff.txt)
and both hashes are recorded explicitly. All other production classes match byte-for-byte.

## Native gameplay and integration checks

**23 selected GameTests passed:** [12 skill/core checks](native-core.json) and
[11 shop checks](native-shop.json). A compact [method-by-method index](native-results.json)
links the scope to the recorded native completion messages.

The eight new General tests cover real spendable-XP payment and atomic refusal;
prerequisites and finite caps; persisted/death-cloned ranks and independent effect
choices; native air use with Respiration, Aqua Affinity and breathing potions;
repeated-toggle air accounting; actual sprint/swim/sprint-jump exhaustion with
unrelated cost controls; native farmland landing; real food countdown and nutrition;
and server ownership, button transport and long-wallet menu synchronization.

Four existing discipline tests retain their original coverage of earned practice,
unlock preservation, separate budgets, exploration evidence, existing node IDs,
mastery refunds and large ranks/balances through native menu data fields.

Shop tests cover the original purchases and progression witnesses, partial bulk
orders, immediate recovery supplies, complete two-item parcels, unstackable bucket
capacity, exact-item mill discoveries across persistence, actual loaded recipes,
and fabrication at a real Project Table returning the credited empty buckets.

### Findings resolved before the final run

The [initial diagnostic run](native-core-initial-diagnostic.json) passed 10 of 12
checks and exposed two distinct issues:

- A native grant of 4,096 XP left float progress slightly below an integer point.
  The existing wallet's 0.0001-point normalization undercounted it as 4,095. The
  shared shop/General wallet now uses a fixed 0.001-point bound. A native regression
  verifies grants of 1,024, 3,584, 4,096, 5,000 and 12,000, exact subsequent debits,
  genuine enchanting half-point progress and high-level quarter-point progress.
  Historical `totalExperience` never becomes the wallet authority.
- A new damage-control fixture drove `ServerPlayer.doTick()` without expiring
  the separately decremented spawn-protection timer. It now advances 61 native
  `tick()` calls before testing damage, matching the existing Defense fixtures.
  No production breathing behavior was changed to satisfy that control.

## Purchases through the rendered screen

[Native UI receipts](general-ui-purchases.json) retain input events, widget-sized
screens, client/server ranks, wallets, enabled flags and persisted-save comparisons.
The supplied 4,096 XP was spent through actual **Learn** clicks:

- Water Breathing showed its Long Breath rank-3 prerequisite and refused purchase.
- Buying Long Breath rank 1 changed both client and server from 4,096 to 4,032 XP.
- Disabling and re-enabling it preserved rank 1 and the 4,032-XP balance.
- Clear Water synchronized 0.35, then 0 when disabled, then 0.35 when re-enabled,
  and 0.7 after purchasing rank 2; toggling did not spend XP.
- Buying all 13 ranks across the six abilities left exactly **512 XP**, a total
  cost of **3,584 XP**. Existing Mining practice remained 2,000 with no investment.
- Quick Meal was disabled with all three owned ranks retained. The native player
  file and integrated owner record matched the live purchased/disabled state and
  native XP fields after the save was flushed.

Screenshots are unmodified captures from the native client:

| View | Capture |
| --- | --- |
| Before purchase; Minecraft XP wallet | [General before purchase](general-before.png) |
| Locked capstone and explicit price | [Water Breathing prerequisite](water-breathing-locked.png) |
| Every rank bought, 512 XP left | [General at normal size](general-owned.png) |
| Six readable cards at a 320 × 240 GUI | [General at compact size](general-compact.png) |
| Existing practice and mastery views | [Mining remains separate](practice-unchanged.png) |

An additional [actual native respawn](native-player-respawn.json) occurred during
underwater-fixture setup after an initial fill reached unloaded chunks. Ordinary
XP was lost, while all General ranks and the disabled Quick Meal choice remained.
That observation is separate from the passing controlled death/persistence test.

Clear Water was also compared with the actual camera submerged at the same position
and view angle in an illuminated water corridor. The [native readbacks](clear-water-native.json)
confirm `WATER` camera fluid and synchronized clarity of 0.7 versus 0. The
[enabled](clear-water-on.png) and [disabled](clear-water-off.png) screenshots show
the change in visibility of distant pillars. They preserve the existing water/fog
color; this is a rendered comparison, not a calibrated distance measurement.

## Catalog, identity and arithmetic checks

[Python receipts](python-checks.json) record **25 passing tests**: nine catalog and
identity checks, six exact-pricing checks, and ten existing quest tests. The quest
generator's check also passed for 14 chapters, 96 journal entries and 133 generated
files.

The frozen baseline compares all 81 old offers field-for-field except shelf
placement, as well as 81 offer cards, four original section cards and 98 original
shop advancements. IDs, quantities, XP prices, unlock alternatives, requirement
text and persistent quest identities are preserved.

All 14 new priced parts/mills agree with 22 live recipe alternatives and the
ordinary bucket recipe. Exact rational arithmetic verifies output counts,
ingredient multiplicities, alternate recipes, recursive priced components and
returned containers. Five fractional unit prices use two-item parcels; no cost is
rounded down. Empty buckets returned by the mill recipes receive their actual
three-iron-ingot value of 24 XP.

The generated chapter, chat navigation and JEI share the catalog's eight sections.
The four recovery parcels have no discovery or skill gate; higher water mills
require acquisition of their own exact item. Existing item gates and prices were
not changed to make the new arithmetic fit.

## Quest-book purchase and navigation

The [native shop UI receipt](shop-ui-native.json) records the separate disposable
Omni Tool Review save, supplied 256-XP balance, eight chat navigation links and
generated quest cards. The old save initially remained in Spectator mode, and
denied clicks preserved the balance. After the explicit native Survival-mode
command, clicking the quest-book **Buy 1 × Oak Sapling · 4 XP** link delivered
exactly one sapling and left **252 XP**. Server inventory and wallet readback verify
one purchase; system/action-bar chat receipt duplication did not cause a second debit.

| View | Capture |
| --- | --- |
| Eight categories and immediate water-bucket offer | [Ada's chat navigation](ada-eight-shelves.png) |
| Existing quest-book purchase pattern with a new recovery item | [Sapling parcel and price](ada-sapling-parcel.png) |
| Native purchase receipt | [Sapling purchased](ada-sapling-bought.png) |
