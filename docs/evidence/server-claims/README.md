# Automatic server claims: arena and hub verification

This record covers [issue #105](https://github.com/zekenaulty/Coppermine/issues/105)
and the [server-claims guide](../../server-claims.md). The integration uses the
pack's pinned FTB Teams 2101.1.12 and FTB Chunks 2101.1.24 in native Minecraft
1.21.1 / NeoForge 21.1.268.

One genuine FTB server team owns the public Hub and the personal monster-arena
sites. The public Hub's current footprint is 36 chunks; each arena's footprint
is 16. This ownership does not change personal arena identity, player team
membership, player claim allowances or force-loading settings. Existing native
Hub guards remain active. Public hub actions have narrow exceptions inside the
Hub's own marked server claims.

## Reviewed combined source

The flintlock metal-tier, ammunition, fitting and Solar Focus work landed while
this integration was being developed. Main at
`92e2d704d31849283e068ea4abfe94e1277fe92f` was merged before the native checks.
The integrated gameplay/test source is local commit
`4ee794005fd57065e5f2ac083de8bdb0342979e2`, tree
`760559e92c5d1faca820de17be032d989f77deb6`.

The [source pin](server-claims-native-source-pin.json) records SHA-256 hashes for
2,890 tracked source, resource and build files. The claim integration does not
modify the newly merged firearm, projectile, ammunition, fitting, metal or
recipe implementation. The combined source compiled before native execution.

Underworks stairs and caverns subsequently landed in
[PR #106](https://github.com/zekenaulty/Coppermine/pull/106), main commit
`11607c87f8ca39d47570225b0627b8f0192536da`. Those changes were merged and the
affected protected-Hub gate case was rerun. The [final source pin](server-claims-native-source-final.json)
records 2,893 files at local commit `29041a5b24e268a838a100ce3bae06ebe9805470`.
The [integration comparison](source-integration.json) confirms that only the
upstream dungeon sources/resources/tests and the melee test-fixture correction
changed after the first native run. Arena, claim protection, Hub access, pistol,
damage and return production code stayed identical.

## Native regression results

All **19 distinct selected native checks have a passing run**. The
[aggregate result](native-results.json) links the original receipts and records
21 executions: 20 passes and one resolved fixture failure. The two final
reruns are repetitions of existing selected cases, not additional coverage.

The initial Hub checks and manual observations used **Server Claims Hub
Review**. The initial arena-protection and lifecycle batches used the existing
disposable **Flintlock Pistol Review** save. The final two cases used the actual
Hub save; the melee case enters its separate arena dimension before combat.

| Selection | Cases | Result and source |
|---|---:|---|
| Actual Hub | 5 | All passed on the initial integrated source; protected gate travel passed again after the Underworks merge. |
| Arena protection | 8 | Seven passed initially; the native melee/loot case passed after correcting its simulated-player warmup. |
| Existing arena lifecycle | 6 | All passed, including lethal return with current loot, XP, skill and pistol progression. |
| Final affected reruns | 2 repeated | Both passed on the final combined source. |

The [arena selection](claims-arena-tests.json) and
[initial diagnostic receipt](claims-tests-arena-initial-diagnostic.json) cover
server ownership, visitor quota/team isolation, denied ordinary/fake edits,
block-aimed paid pistol and food use, hostile melee/projectiles, native loot and
XP pickup, foreign-claim refusal, late claim vetoes, throwing claim/unclaim
callbacks, legacy backfill/native serialization, and explosion terrain
protection that retains damage to living combatants.

The [six regression selections](claims-regression-tests.json) and
[passing receipt](claims-tests-arena-regressions.json) cover actual lethal
return with earned progression, repeated entry, canceled entry, canceled return,
confirmed wave deaths and interrupted/logout recovery. The
[final two-case selection](claims-final-integrated-tests.json) and
[passing final receipt](claims-tests-final-integrated.json) record the affected
Hub gate and corrected melee/loot checks.

The initial melee fixture called `ServerPlayer.tick()` for spawn immunity but
equipped its sword immediately before attacking. It omitted the native
`doTick()` path that applies equipment and advances attack strength. The narrow
test correction equips the sword before normal tick/doTick warmup and asserts
the applied attack attribute and charged attack before the real hit. The
original native loot and XP checks remain intact; no protection production
change was needed. The original failed receipt is retained above.

## Hub checks

All **five focused native Hub GameTests passed** in a fresh disposable
**Server Claims Hub Review** save created through the actual Copperline Hub
preset. These opt-in tests require that preset and are not registered during an
ordinary flat GameTest run.

- [Exact selection](claims-hub-tests.json).
- [Native pass receipt](claims-tests-hub-initial-diagnostic.json), including each
  test command and native completion messages.

The checks cover the copied read-only manual and assay information, copper and
Omni inspection of a working hydraulic demonstration, empty-hand Sky and
Underworks gates with personal destinations, denied editing/buckets/wrenches and
fake-player access, and continued isolation of unrelated private claims.

## Actual Survival input

The [consolidated native client record](claims-native-review.json) preserves
the input actions and direct log excerpts from the fresh Hub save. The reviewer
used supplied equipment/ammunition, temporary Resistance and stationary arena
enemies to bound observation; this is not evidence of Survival acquisition.

| Native input | Observed result |
|---|---|
| Hold a netherite pickaxe against arena masonry for three seconds | The waxed copper floor remained intact and the pickaxe retained zero wear. |
| Right-click the protected floor with oak planks | No block appeared above it; both planks remained. |
| Hold right-click while aiming the pistol at the protected floor | The ordinary item-use fallback loaded a round despite the refused block interaction. |
| Release, then press again to fire | The same pistol became empty and gained one wear; loose cartridges fell from two to one across reload/fire. |

Actual hostile projectile collision and earned combat/reward handling are
covered separately by the native GameTests above. The manual block-aimed shot
checks the real client/server input sequence that a direct server call alone
would not establish.

## Shared ownership and native save/reopen

The same fresh Hub save was used to enter a personal monster arena through the
normal command. Native FTB maps showed **Copperline Server** for both sites.
The [saved claim snapshot before reopen](claims-before-reopen.json) contains
exactly 36 Overworld claims and 16 arena claims under the same marked server-team
UUID, with private protection settings and no player ranks on that team.

After native Save and Quit, an integrated-server restart and a return to the
same arena, the [second snapshot](claims-after-reopen.json) has the exact same
52 claim coordinates and original claim timestamps. The entire server-team
SNBT file also has the same SHA-256. This checks persistence and idempotent
reconciliation across a real world reload, beyond the serialization cases.

![Protected Hub with the native FTB owner label](claims-hub-protected-overview.png)

The native [Hub claim map](claims-hub-map.png) and
[arena claim map after reopening](claims-arena-map-after-reopen.png) show the
two protected footprints. These are unedited native captures.

## Release verification

The ordinary release build passed in **23 seconds**. The
[release receipt](release.json) records the artifact SHA-256, final source pin
and packaging checks. All **1,111 production classes** and **2,096 processed
production resources** match the final native compilation/resources and the
packaged JAR byte for byte. ZIP integrity passed, and no testmod classes or
resources are packaged. The [build log](validation.txt) preserves the complete
release result, including existing deprecation warnings.

All 2,893 pinned source/resource/build files remained unchanged through the
final native run and release build. This establishes package equivalence to
the reviewed build; the packaged JAR was not separately launched or installed
in the player's instance.

## Qualification

These are focused native tests and bounded client observations in disposable QA
saves, using supplied/admin setup. They do not establish an extended multiplayer
campaign or long Survival balance, and do not install the release into the
player's instance. Claim policy remains subject to FTB's server-wide
administrative overrides and dimension restrictions.
