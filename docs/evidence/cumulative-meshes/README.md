# Cumulative meshes: implementation and verification

December 14, 2026. Work for [issue #90](https://github.com/zekenaulty/Coppermine/issues/90), based on `b7513f6c4851ab5bbed56a773dbcb54d81f4a973`. The implementation is on local branch `lumina/cumulative-meshes-20261214`. Publication and installation are separate delivery steps; neither is established by this receipt.

## Player-facing result

All six meshes hand-sift ordinary cobblestone, sand, and gravel. One rinse consumes four matching blocks, using the selected offhand feed before the equipped Work Belt, and applies a shared 40-tick cooldown. The Fiber → Iron → Copper → Brass → Gold → Diamond ladder preserves every earlier result and independent chance for the selected feed. Gold guarantees the existing gold-fines find, and Diamond guarantees the existing amethyst find. The Diamond upgrade requires four earned diamonds and produces none.

The basic quarry uses the cumulative gravel recipe after its existing milling stages. The Advanced Refinery chooses the highest fitted tier with a matching recipe, including its Work Belt and Companion Golem hosts. Existing saved bay identities remain stable; Gold and Diamond are appended. The six items and mounted screens share an open lattice and frame with material accents. See [feeds, recipes, machine behavior, and authoring](../../refinery-meshes.md).

![Existing icons and the new common mesh family](mesh-art.png)

## Source and compiled-build qualification

The first native phase used implementation checkpoint `f0ffd54b743535235bea5919ebe55f54546839b1`. Its 2,788 source/resource hashes match that commit; the source and compiled class/resource manifests are retained below.

The final compilation uses local source checkpoint `1b5d8342c011f2510387e90cdab6f5d6a41fa595`. Relative to the first phase, it adds a supported-mesh filter to JEI, attaches the required synthetic network channel in the new machine-test fixtures, and adds a native upgrade-cost test. The production hand-sifting and machine implementations are unchanged between phases. These limited changes explain which cases need a final rerun; earlier results are not relabeled as a new full-suite run.

The original compiled JEI probe searched for a nested MeshItem name. That probe alone is insufficient: the actual final guard calls `RefineryMesh.of` and compares against `NONE`. The initial source identity proves that the old run lacked the guard, and the retained final bytecode shows the implemented filter.

| Evidence | Purpose |
| --- | --- |
| [Initial source](runtime-initial-source.json), [commit comparison](runtime-initial-commit-check.json), [compiled build](runtime-initial-build.json) | Identify the exact first native build. |
| [Final source](runtime-final-source.json), [commit comparison](runtime-final-commit-check.json), [compiled build](runtime-final-build.json) | Identify the final native build. |
| [Final JEI bytecode](jei-final-bytecode.txt) | Confirm the supported-mesh filter in compiled code. |

## Native gameplay checks

The named GameTests run through Minecraft's native test commands in a disposable integrated Minecraft 1.21.1 / NeoForge 21.1.268 client. Parts and machines are supplied; these are transaction, recipe, persistence, routing, and UI checks rather than a continuous survival playthrough.

The initial phase passed 13 hand/tier/belt cases and 16 subsequent machine/regression cases, for 29 distinct passes. The hand matrix includes all eighteen mesh/feed combinations. Its saved-bay case initially failed because the synthetic player had no channel when the real refinery interaction opened a menu. The fixture was corrected using the existing no-client menu-test connection pattern, preserving the real interaction and every inventory-preservation assertion. That original failure remains in its receipt.

The final native phase passed all six selected cases: all five new machine cases after the fixture correction, plus the upgrade-cost test. Across both phases, **31 distinct native cases passed**. Four machine cases were repeated, giving 35 successful executions; those repeats do not inflate the distinct total. The original saved-bay failure is resolved by its successful final rerun. The [deduplicated summary](native-summary.json) names every case and its latest observed result.

| Receipt | Coverage |
| --- | --- |
| [Initial selection](selection-initial.json) and [initial results](native-tests-initial.json) | Cumulative tiers/chances; all hand feeds; matching and atomic belt payment; cooldown sharing; offhand placement guard; original fixture failure. |
| [Remaining initial results](native-tests-remaining.json) | Gold/Diamond machine fitting, sixteen-result buffering behind nine output slots, strongest matching tier, portable hosts, legacy mesh routes, metal finishing, completed-product export, hoppers/conduits, and quarry grades. |
| [Final selection](selection-final.json) and [final results](native-tests-final.json) | All five new machine cases after the fixture correction, plus the native craft-cost case. Four machine cases intentionally repeat; repetitions do not increase the distinct count. |

## Native visual review

The final native visual pass completed at 1280×800 with GUI scale 2. The [UI receipt and image hashes](native-ui-review.json) record the actual native inputs, observed state, and unchanged source/build hashes.

| View | Observed result |
| --- | --- |
| [Six refinery mesh bays](native-six-mesh-bays.png) | All six common-shape icons and saved-order labels fit; the installed Diamond tier is highlighted active. |
| [Diamond Hand Sifting JEI](native-diamond-hand-jei.png) | Four feed blocks per rinse, a reusable Diamond Mesh, and all eleven current output entries and percentages fit without overlap or clipping. |
| [Diamond Refinery Sifting JEI](native-diamond-powered-jei.png) | The powered cobble-to-internal-gravel route and keep-fitted mesh are clear; all eleven outputs and percentages fit. |
| [Diamond installed on a Quarry](native-diamond-quarry-installed.png), [clean view](native-diamond-quarry-clean.png) | A real right-click installs the held mesh and updates the HUD; both top and front display the cyan-accent common lattice. |

These are unmodified native captures of supplied fixtures. The visual check covers this viewport and the named views; the gameplay tests separately cover Gold/Diamond behavior. The owner’s client and save were not used.

## Authoring and release archive

The feature's bounded authoring checks passed: `scripts/refinery_meshes.py --check`, `scripts/metallurgy_tooling.py --check`, quest build/check, modified Python compilation, and whitespace validation. The eighteen profile definitions retain exact earlier-tier result prefixes, contain no diamond output, and remain within the sixteen-result serializer limit. The art generator reproduced all twenty-five assets byte for byte; the thirty-two quarry multipart variants resolve to valid models. Quest IDs, rewards, dependencies, and journal entries remain stable while the relevant guidance changes.

The clean command `-Pdemo -PcopperRelease --offline clean build` succeeded; see the [release build log](release-build.log) and [final test-profile compile log](test-compile-final.log). The [release archive receipt](release.json) records:

- `build/copper-release/libs/mycraft-copperline-0.40.0.jar`, SHA-256 `17f16eb1b0aa5a8976fc70c93ecc8416d34f8ab6c359ac8a3b27b791cb9df0d5`.
- All 1,952 demo resources byte-identical to current source, including all eighteen sifting recipes and six item models/textures.
- Test classes and the test-room structure excluded.
- All 1,033 packaged production classes byte-identical to the final separately compiled test-profile classes.

The version string remains the baseline `0.40.0`; this is a local feature build, not a newly published release. The archive comparison establishes packaged contents and production-code equivalence to the final test build. It does not claim that this exact JAR was launched or installed in the owner's client.

## Remaining delivery and playtesting

At initial verification, the automatic approval review paused publication pending explicit owner authorization. On December 14, the owner explicitly authorized pushing, approving, and merging these changes through a pull request. The PR records the subsequent publication and merge outcome; this receipt records the tested local implementation. Balance over a longer survival session, full-suite coverage, and behavior in the owner's installed client remain outside these bounded checks.
