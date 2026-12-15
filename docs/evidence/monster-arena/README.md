# Personal monster arena verification

This record covers [issue #103](https://github.com/zekenaulty/Coppermine/issues/103)
and the [player guide](../../monster-arena.md). Verification used native Minecraft
1.21.1 / NeoForge 21.1.268 in the disposable **Flintlock Pistol Review** save.
The local session date was December 14, 2026; machine receipts use UTC.

## Final combined source

Main advanced during review with the Underworks/Proving Ground work in PR #102.
It was merged cleanly before final validation. All **24 distinct focused native
GameTests passed again** at local integrated commit
`90d38f4ef405985717715c1d677c63fcb7535af1`, based on main
`0134c3e069a2ff0027f12cec94072d9f9c77fbad`.

- [Integrated source hashes](arena-tested-source-integrated.json) cover the arena,
  its tests/resources, the End travel guard, and the overlapping upstream listeners.
- [18 arena tests](arena-tests-integrated.json) cover actual paid projectile combat,
  exact lethal return with earned progression, independent persistent plots, entry
  and return cancellation, wave scaling, confirmed deaths, interruption, logout,
  totems, blocked return addresses, and menu inventory conservation.
- [Six existing regressions](arena-tests-regression-integrated.json) cover End
  homes and respawn behavior, Proving Ground inventory/mode isolation, and paid
  pistol slaying with the owning player's Combat/Marksmanship progression.
- [Arena selection](arena-selected-tests.json) and [regression selection](arena-regression-tests.json)
  record the exact test methods. Receipts include individual native pass messages.

The earlier complete [18-test run](arena-tests-second-diagnostic.json) and
[six regressions](arena-tests-regression-second.json) used the
[initial qualifying source](arena-tested-source-second.json). The full visual
walkthrough and save/reopen review used that gameplay code, with only a subsequent
biome display-name translation added in the [final visual source](arena-tested-source-final.json).
The final combined run additionally includes the merged upstream listeners and translations.

During initial diagnostics, the earned-pistol fixture was corrected to exercise
real projectile collision instead of directly invoking damage with a pistol source.
A roster test also exposed a fresh-chunk timing gap: block generation can finish
before entity data is loaded. Production spawning now waits for both, and the
test verifies the active session and visible monster identities before asserting
death cancellation. Early diagnostic failures and post-crash timeouts are not
counted as passing evidence.

## Native client observations

The [consolidated client record](arena-native-review.json) distinguishes actual
native mouse/keyboard actions from supplied QA setup. This review used supplied
equipment, ammunition, prior Husk mastery and XP; Resistance V allowed bounded
screenshots. Four actual arena-spawned zombies were frozen/moved with admin
commands, and one was set to 1 HP for the paid-shot demonstration.

| Check | Observed result |
|---|---|
| Paid reload and shot | Native hold-to-reload followed by a separate right click consumed one cartridge from the worn belt: 62 → 61, with zero loose cartridges. |
| Earned weapon progression | A real projectile killed the arena zombie. The same pistol UUID gained Zombie slaying, practice 4 → 8, and wear 2 → 3; its previous Husk history remained. |
| Earned player progression | Marksmanship marks 4 → 8, Combat marks 12 → 24, and collected vanilla XP total 139 → 144. The wave HUD changed from four enemies to three. |
| Wave transition | Admin-killing the remaining three zombies cleared wave 1, showed the five-second rest, and began wave 2. Only the actual projectile kill is claimed as earned pistol slaying. |
| Lethal return | Native `/kill @s` exercised generic-kill damage and the death hook. The player returned alive to Overworld `(90.5, 201.0, -4.5)`, yaw 0 / pitch 4, without a death screen. |
| Exact retained state | Before/after full inventory and Curios hashes matched. XP remained level 9, fraction `0.36000028`, total 144; earned pistol/skill state and best completed wave 1 remained. |
| Active save and reopen | Saved and quit while another run was active, exited the client, then opened the same save in a new client. Automatic interrupted-run return retained the exact address, inventory/Curios hashes, XP and earned progress. |
| Permanent home and voluntary return | `/copperline home arena` revisited the same plot with a new run at wave 1 and best 1. `/copperline monster arena leave` returned to the same departure address with matching state. |

Eight `arena-observation-*.json` files retain the original native `/data` log lines,
decoded player NBT and canonical inventory/accessory digests. The consolidated
record links each observation to its action and records clean client shutdowns.

### Native screenshots

![Final permanent arena revisit with wave counter and correct biome name](arena-final-wave-biome.png)

Additional captures show the [paid loaded pistol](arena-paid-shot-loaded.png),
[earned Zombie slaying and three remaining enemies](arena-zombie-earned.png),
[wave-one completion](arena-wave-one-clear.png), and
[retained slaying ledger after defeat](arena-return-earned-ledger.png).

## Release verification

The [release receipt](release.json) records the ordinary release build, which
passed in 28 seconds. All **1,102 production classes** match the final native-test
compilation and the packaged JAR. ZIP integrity, the arena resources and language
resource passed; no testmod classes or resources are packaged. The receipt records
the artifact SHA-256 and the [source snapshot](source-snapshot.sha256). No gameplay
source changes were made after the integrated native run.

## Qualification limits

These are focused native tests and a bounded client review, not a full repository
test suite, an extended multiplayer campaign, or a long Survival balance run.
The supplied/admin setup is recorded above and in the machine receipt. The
packaged release is verified against the tested compilation; this record does
not claim a separate launch of that JAR or installation in the player's instance.
Wave counts and scaling are initial balance choices, not user-mandated values.
