# Clockwork Flintlock recovery and publication

The original pistol implementation reached completed local qualification but did not reach a feature commit, remote branch or PR. This recovery preserves that staged work, integrates it with current main, and completes [PR #68](https://github.com/zekenaulty/Coppermine/pull/68) for [issue #58](https://github.com/zekenaulty/Coppermine/issues/58).

## Preserved implementation and original evidence

The original checkout was based on `7ac65fcd9fda82dcfd3c1e9eedc071be4a7758e8`, with 113 staged paths and no unstaged differences. Its source checkout was not modified by recovery. [The snapshot pin](original-staged-pin.json) records the patch and index hashes. The ordinary binary patch and full-index binary patch have different hashes because of their Git index-line formatting; their represented file contents agree.

The [original verification](../README.md) continues to describe the original 0.37.0 source and artifact: 714 required GameTests, 22 authoring tests, actual client review and release qualification. Its native screenshots, input/state receipts and hashes remain intact. They are not relabeled as a newly executed client review.

## Integration with the passive skill trees

The initial recovered source is local commit `959a0b8280bb6eb158db136a2f998a65056cd4b5`, published as `e350748bbc199c203b7ced197ed48a6b66cc193a`, with identical tree `8824c1fc5ea508bb0d9e747a0f7d5372f31c1a86`.

The [source-equivalence proof](initial-source-equivalence.json) checks 2,464 tracked non-documentation files against the exact previously successful 747-test union. Every production/test Java file, test resource, dependency lockfile and build configuration matches. The only normalized differences are release version 0.38.1 and equivalent English JSON encoding. There are no duplicate language keys. This proof references an already executed test result; it is not a claim that the 747 tests were rerun during recovery.

Resolution preserved the current shared Marksmanship implementation, its single idempotent registration, all passive-tree registrations, and the current Omni harvest collection/reward behavior. It added one Flintlock registration and retained every pistol-specific language entry while removing the duplicate old Marksmanship wording. The native paid-pistol integration case is included: belt payment, firing, saved projectile impact, talent refunds, held-sword exclusion and precise skill/item credit.

The [initial release checkpoint](initial-release.json) qualifies the corresponding 0.38.1 production artifact. Its pistol implementation, control and presentation bytes retain their original native-reviewed qualification. The receipt explicitly documents the one unrelated anonymous-constructor debug-name difference from the compiled test union; executable instructions are identical.

## Village integration checkpoint

Village-jobs PR #66 advanced main to `a99b0306314e4624e2ce34d1ef415b8a53e97cd2` during publication. That change was merged into the recovery branch, preserving both registration additions and all language entries. The integrated source is local `1d57ecd8af16748f31228a3291eda0161b6c84b3`, published as `d3396d169056ca68cc367181788601f485c2eeec`, with identical tree `4e8b079db5810db46a02c5799312a29b0f46e071`.

The [fresh combined native run](pre-armor-tests.json) passed **all 752 required GameTests**, followed by **22 authoring tests**, current quest generation and the deterministic pistol-art check. The [pre-armor production artifact receipt](pre-armor-release.json) qualifies **0.38.1**, SHA-256 `e9176f35d71a8e297c2cc4034279017fd0632932faba1371cd725d7a4a3914a2`, with 932 production classes and 1,713 resources. ZIP integrity, enum descriptor/provider, exact compiled production contents and absence of test helpers passed. All 21 pistol classes and 52 pistol resources retain original native-reviewed bytes. Direct comparison with fresh GameTest class bytes was unavailable after the Gradle profile switch removed that output; the receipt instead records unchanged tested sources, the fresh successful run, retained test-resource parity and release/native-byte checks. Documentation-only publication commits do not alter that runtime source.

## Armor and Defense integration

Armor/Defense PR #67 advanced main to `0d82cbab003e54c7a359cf681627e8059a5f612d` at the first merge gate. The merge was withheld, and both features were combined as **0.39.1**. Equipment preserves armor Protection/Defense practice, armor fittings and maintenance rules alongside pistol repair, investment, fittings and identity protection. English localization contains 970 unique keys with both feature sets retained.

The first 774-test combined run found two failing checks. [The resource diagnosis](stale-resources-diagnosis.json) proves that the old generated output still contained the retired Field Bag recipe and shop advancement even though both were absent from source. Both generated resource directories were cleared. Final artifact qualification now also compares exact resource path sets with current source, so stale deleted files cannot pass merely by matching a processed output directory.

The shield test's original assertion combined target health and skill experience, so its message did not establish which condition failed. Its exposed zombie underwent six native shield-warmup ticks and could ignite in sunlight. The fixture now wears a carved pumpkin, which prevents sunburn without adding armor. It asserts full health, zero armor and native directional shield readiness before the real player attack, then separately asserts unchanged health and zero Combat/Swordsmanship experience. Production combat code was not changed to satisfy the test.

The final runtime/test source is local `eefc8ea589b26e474652c8020eb6aaf25a6bfb43`, published as `3e76ba40866f8ed34b62873389b8e707cd59c671`, with identical tree `603ba6ad5e90f73d87cd516ad47d11d22b17b02c`. The [final combined execution](final-tests.json) and [final 0.39.1 production qualification](final-release.json) are the acceptance records. **All 774 required GameTests and 22 authoring tests passed.** The clean release contains 947 production classes, all byte-identical to the preserved successful test compilation, and 1,865 production resources with exact source path sets and matching tested/processed/packaged bytes. Original native pistol qualification remains exact for 21 classes and 52 resources. The final JAR SHA-256 is `14576897ce9a1d486a21ebf6e5e4ff9ac646c198c3a7855deda4963404012af9`. Tested class/resource outputs were preserved before the production profile switch for direct artifact comparison. The first incremental production archive still contained an obsolete `ExpeditionContent$1` class from the prior Field Bag implementation. The [class diagnosis](stale-class-diagnosis.json) records its rejected digest. The generated release build directory was cleared and rebuilt; final qualification checks exact class and resource sets against current source and preserved successful test outputs. This packaging correction did not change runtime source or require another gameplay run.

## Publication integrity and scope

Every uploaded blob was checked against its local Git object hash. Each created GitHub tree was checked against the complete local tree before updating the branch. Public commit hashes differ from local commit hashes because the connected GitHub API supplies commit metadata; the file trees are identical. [Publication mapping](publication.json) records the correspondences.

This work completes the flintlock phase, including belt ammunition, persistent equipment progression, three fitting families and shared ranged skill integration. Energy-weapon conversion remains future work. Native test scenes use explicit supplied fixtures; these checks do not establish survival pacing or long-term balance. No installation into the player's Minecraft instance is claimed.
