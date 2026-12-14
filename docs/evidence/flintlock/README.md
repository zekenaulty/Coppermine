# Clockwork Flintlock verification

The original standalone qualification below records the preserved **0.37.0** artifact.
The [recovery and current release receipt](recovery/README.md) records publication on top
of the merged skill trees and subsequent main changes. Historical counts and hashes below
continue to describe their original source.

This change implements [issue #58](https://github.com/zekenaulty/Coppermine/issues/58),
including the owner's follow-up requirements for belt ammunition and a shared
Marksmanship skill. The [player guide](../../clockwork-flintlock.md) records the
recipes, controls, numbers, upgrade gates and future energy-weapon boundary.

## Equipment and ammunition

The early pistol needs iron, copper, flint, a Create cogwheel and a plank.
One iron nugget and one gunpowder craft four complete in-game cartridges.
The gunpowder sources from the preceding release remain available.

Native use holds to load, releases to seat one paid cartridge when ready, and
fires on the next separate click. The equipped storage Work Belt is searched
before offhand and carried inventory. An interrupted load pays nothing; the
current held item and available ammunition are checked again at completion.
A successful projectile spawn precedes chamber removal and shot wear.

The finite projectile uses native collision, armor, shields and player damage
permissions. It cannot be picked up or damage repeatedly. A worn pistol stays
intact, preserving its identity, practice, fittings and paid chamber. This is
nonbreaking wear, not a new death-recovery or soulbinding feature.

The pistol's practice and copper investments remain on its item. Three fitting
families add a reinforced barrel, a faster action and a precision sight.
The first fitting is available at the ordinary Project Table Equipment bench;
later fittings require Toolmaking. Repair and fitting copies preserve the
loaded round, UUID, custom name, enchantments and unrelated custom components.
Combining two independently developed pistols is rejected in native repair
crafting, anvils and grindstones.

## Shared Marksmanship

Player Marksmanship covers actual bow arrows, crossbow arrows and the pistol.
Eligible hostile damage earns four marks, independently of item practice and
currency XP. Its ten ranks add up to ten percent damage against nonallied
hostiles before ordinary defenses. A shot snapshots its eligible shooter and
rank at launch; changing weapons or gaining ranks in flight cannot alter it.

Positive health or absorption damage is required for credit. Canceled,
shielded, allied, creative, spectator, fake-player and noneligible projectile
paths do not train the skill. Saved projectiles retain a bounded set of
credited target UUIDs; old saved projectiles are not retrospectively enrolled.
The player's saved ledger survives the native player death-copy path.

## Verification

All **714 required native GameTests passed**. Fifteen added cases cover:

- Actual belt-first reload payment, interruption, missing stock, hand changes,
  native projectile launch, wear and persistence.
- Real armor mitigation, shield blocking, PvP settings and friendly fire,
  finite saved flight and the identity of the pistol that fired.
- Equipment preview/take behavior, rank and module gates, capacity, copper
  costs, component preservation and native repair/combination paths.
- Real bow and crossbow loading and release, shared damage benefits, precise
  player/item practice, unchanged currency XP and launch snapshots.
- Skill persistence, repeated-target credit prevention, native canceled and
  blocked damage, armor, teams and ineligible shooters.

All **22 Python authoring tests passed**. The current quest generator checks
14 chapters, 94 native journal entries and 116 generated files. Assay-pile,
metallurgy and pistol-art outputs are current. All 1,339 production JSON
resources parse after the concurrent power-texture merge.

[validation.txt](validation.txt) records commands, outcomes, full log hashes
and the corrections made before the successful run. Independent read-only
reviews found no concrete blocker; their scope and limits are recorded there.

The final successful server run used base
`7ac65fcd9fda82dcfd3c1e9eedc071be4a7758e8`, including the concurrent PR #60
power art and PR #61 Lootr-container changes. Both integrations had no file
overlap with this feature. The latter added three native cases, bringing the
complete final suite to 714. That run followed the native review's cosmetic
particle correction and used the frozen final production and test sources.

The [native client review](native/README.md) records the actual model, controls,
belt readbacks and the scope of the supplied QA scene. This fixture does not
establish Survival acquisition rates or long-term combat balance.

## Release qualification

[release.json](release.json) pins the final local release artifact, digest and
class/resource checks. ZIP integrity passed. All **907 production class files**
match the final tested compilation byte for byte, the complete production class
sets agree, and no test-source class is packaged. All **55 changed resources**
match source. The native review's **53 class files and 55 resources** also match
the final jar byte for byte after the upstream integration. [source-snapshot.sha256](source-snapshot.sha256) pins
the changed implementation, assets, authoring sources, tests and guide, omitting
the evidence directory to avoid recursive hashes. These records do not claim
installation into the owner's Minecraft instance.
