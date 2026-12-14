# Village workshop validation — 2026-12-14

Implementation: [`57e8933a`](https://github.com/zekenaulty/Coppermine/commit/57e8933a95dd4af27c5106defff3762846a75627), based on `753edf52`. Pack version: **0.40.0**. The [source manifest](source-manifest.json) records the changed implementation files and their SHA-256 digests.

## Runtime qualification

The complete NeoForge GameTest server run passed **all 784 required tests**. See the [runtime receipt](gametest-receipt.txt) for the command, dependency versions, retained output and full local log digest.

The village-specific coverage includes:

- All five job houses in each of 96 tested settlement layouts: 480 job houses total, with the existing footprint and collision checks retained.
- The sand mill producing and retaining two sand; the crusher converting two gravel into retained iron, copper and zinc fines and clay dust; the Presswright stamping both copper and iron ingots into retained sheets.
- The existing washhouse and blast house performing their real fan conversions after the architecture changes.
- Native work-site ownership and valid stock at every merchant level for all five professions.
- Four repaired worker drives reaching their expected 64 RPM.
- A real dispatch of eight shafts, eight shafts left in the source, the worker's return and a commission reward only after inspection.
- Previously accepted v1 commissions retaining their original plans; whole original layouts remaining claimable once; mixed incomplete layouts and production from before acceptance being rejected.

The initial broad run caught undersized settlement layouts and a blocked delivery entrance. A later run exposed a fixture collision: the dispatch test had placed its charged dock inside the new building's lantern position. The corrected test keeps the external workshop outside the blueprint and explicitly verifies that placement preserves both supplying block entities. Cargo and reward assertions were not relaxed.

The client-only Ponder cutaway was added after the successful server run, then compiled and reviewed in the native client. The [release receipt](release-receipt.json) records the final ordinary build, artifact digest and exclusion of test/review helpers.

## Authoring checks

These passed against the committed resources:

```sh
python scripts/village_jobs.py --check
python scripts/village_schematics.py --check
python scripts/quests.py check
```

The job-house check compares structures, work-site assets, profession overlays and pools with their authoring sources. NBT comparisons ignore gzip headers; image comparisons use pixels. The legacy-building check covers all 17 native templates, their Ponder counterparts and the current dictionary. The frozen old dictionary remains byte-identical to its pre-redesign version. The quest check reports 14 chapters, 94 native journal entries and 115 generated files.

## Native visual catalog

These are unedited Minecraft render-target captures from the opt-in, disposable **Copperline Village Workshop Review** world. The structures and live machines are placed from the ordinary committed templates on supplied display platforms. This is an architecture and rendering review, rather than a survival playthrough or a claim that existing player chunks were rebuilt.

The [capture receipts](capture-receipts.json) preserve the exact fixture actions, camera positions and original screenshot names. Their `source` label identifies the worktree's base; the implementation commit and source digests are recorded above.

| Trade house | Native capture | Additional angle |
| --- | --- | --- |
| Miller — mason house | [Sand mill](sand-mill.png) | [Machinery side](sand-mill-back.png) |
| Crusher — armorer house | [Crushing house](crushing-house.png) | [Machinery side](crushing-house-back.png) |
| Presswright — toolsmith house | [Pressing house](pressing-house.png) | [Waterwheel side](pressing-house-back.png) |
| Washer — tannery | [Washhouse](washhouse.png) | |
| Smelter — weaponsmith | [Blast house](blast-house.png) | |

| Legacy building | Native capture |
| --- | --- |
| Ore mill | [Timber mill house](ore-mill.png) |
| Wash mill | [Copper-roof mill](wash-mill.png) |
| Ore crusher | [Crushing plant](ore-crusher.png) |
| Wash crusher | [Copper-roof crushing plant](wash-crusher.png) |
| Quarry station | [Quarry workshop](quarry-station.png) |
| Refinery crew | [Refinery workshop](refinery-crew.png) |
| Press shed | [Press workshop](press-shed.png) |
| Mixer shed | [Mixer workshop](mixer-shed.png) |
| Gardener yard | [Glazed garden house](gardener-yard.png) |
| Dispatch post | [Dispatch house](dispatch-post.png) |
| Freight yard | [Freight house](freight-yard.png) |
| Watch store | [Mason's civic house](watch-store.png) |
| Assay archive | [Archive house](assay-archive.png) |
| Underground supply room | [Vaulted supply room](dungeon-supply.png), [second angle](dungeon-supply-back.png) |
| Dungeon salvage room | [Reinforced salvage vault](dungeon-cache.png), [second angle](dungeon-cache-back.png) |
| Contraption bench | [Fitting workshop](contraption-bench.png) |
| Power gallery | [Transmission workshop](power-gallery.png) |

The [Ponder cutaway](ponder-cutaway.png) shows the working column after the architecture lifts away for its lesson. The normal scene restores the finished shell at the end.

## Existing-world boundary

New Copperline settlements and new commissions use the revised designs. Already placed chunks retain their buildings and player edits. Legacy commission compatibility preserves the old complete layouts; it does not automatically renovate those physical buildings or inject these houses into every vanilla Wilds village pool.
