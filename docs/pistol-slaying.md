# A pistol that remembers its opponents

Each Clockwork Flintlock keeps its own **slaying mastery for individual mob types**. Killing a creeper develops that pistol against creepers. Skeletons, zombies, spiders and other eligible mobs have separate records. The same pistol retains these records when repaired, invested in or fitted with upgrades.

This develops the living weapon requested in [issue #100](https://github.com/zekenaulty/Coppermine/issues/100). General pistol ranks and the player's existing skill trees continue alongside it.

## What grows

| Progression | Belongs to | Earned by | Result |
| --- | --- | --- | --- |
| Existing pistol rank | The individual pistol | Confirmed hostile hits | General damage, durability, reload speed and fitting capacity |
| New slaying mastery | The individual pistol, separately for each mob type | Confirmed direct pistol kills | More damage against that mob type |
| Existing Marksmanship | The player | Eligible bow, crossbow and pistol hits | Shared ranged practice, rank bonuses and spendable skill-tree practice |
| Existing Combat | The player | Eligible hostile damage and kills | Monster-fighting practice and its passive tree |

The new slaying record does not spend vanilla experience, skill-tree practice, ammunition or materials. Shooting and equipment service retain their existing costs. A hit that does not kill still trains the existing eligible hit-based skills, but adds no slaying kill.

## Slaying milestones

| Slaying rank | Total kills of that mob type | Damage bonus against that type |
| --- | ---: | ---: |
| 1 | 1 | +2% |
| 2 | 3 | +4% |
| 3 | 6 | +6% |
| 4 | 10 | +8% |
| 5 | 15 | +10% |
| 6 | 21 | +12% |
| 7 | 28 | +14% |
| 8 | 36 | +16% |
| 9 | 45 | +18% |
| 10 | 55 | +20% |

These are cumulative totals. After the third creeper kill, the next rank needs three more creepers, bringing the total to six. Each rank needs one more kill than the previous rank did. The bonus reaches its cap at rank ten; subsequent kills remain in the pistol's history.

The bonus multiplies the shot's damage alongside the existing skill bonuses, before normal defenses finish processing the hit. A shot that deals 12 damage with rank-two creeper slaying contributes 12.48 damage before other applicable bonuses and defenses. Creeper mastery gives no bonus against a skeleton.

The starting curve is a playtesting choice. Native tests establish the thresholds and cap; they do not establish how the curve feels over an entire Survival journey.

## See the pistol's progress

Hover the pistol to see its strongest three slaying records. Hold **Shift** to see up to six records with kill totals and the next threshold. The tooltip names the number of mob types recorded, so a large collection remains discoverable without an unbounded tooltip.

Hold the pistol in either hand and run:

```text
/coppermine pistol
```

The full ledger shows eight records per page, with clickable page navigation. `/coppermine pistol 2` opens page two directly. It also links to the player's Marksmanship tree and explains that hostile hits continue training both Marksmanship and Combat. If both hands hold pistols, the ledger inspects the main-hand pistol.

A new slaying rank produces one gold chat notice naming the pistol, mob type, rank and earned bonus. It does not announce every kill. An empty ledger explains the first-kill reward.

## Which kills count

Hostile, neutral and passive **mob entities** can develop their own species record. Wild animals do not fund the player's hostile-only Combat or Marksmanship progression. Players, allied mobs, owned pets, armor stands and Coppermine mobile workers are excluded from slaying mastery and its bonus.

The pistol shot must deal real health or absorption damage and directly cause a confirmed death. A blocked or canceled shot earns nothing. A nonlethal absorption hit earns no kill. An enemy saved by a totem, another resurrection mechanism or a canceled death earns no slaying reward. A shot followed by environmental damage or a different weapon's finishing blow does not count as a pistol kill.

The pistol that fired must still be in the shooter's inventory, including the offhand, when the death is confirmed at the end of that server tick. Switching to another carried weapon is supported. Moving the firing pistol into a container, belt storage, an Equipment input slot, or another player's possession before confirmation can forfeit that kill's equipment credit. Credit is never redirected to a different pistol.

## History, upgrades and concurrent development

Slaying data lives under its own `FlintlockMastery` custom-data key. It does not rewrite the existing pistol's `FlintlockProgress`, firing state, loaded cartridge, enchantments or other mods' data. Existing component-preserving repair, investment and fitting operations carry the new record forward with the pistol's UUID.

The integration recognizes pistol instances and firing UUIDs; it does not list copper or future metal item IDs. It uses independent NeoForge event subscribers for launch, damage and death, plus a separate client tooltip subscriber. The implementation leaves firearm material, ammunition, model, fitting and recipe files to their own changes.

New ammunition participates through the existing `FlintlockShot` contract: retain `trainingShot()`, `pistolIdentity()`, its actual owning player, and the shot as the direct damage source. A separate future projectile class or delayed damage effect would need an explicit integration rather than inheriting credit from a weapon merely held at the time of death. Unpublished metal and ammunition changes have not been tested by this branch.

A shot snapshots the pistol's per-species ranks at launch. Switching guns, leveling the original gun, or changing player skill allocations while a bullet is in flight cannot increase that bullet's slaying bonus. Saved shots retain their snapshot. A legacy saved shot without mastery provenance is not retroactively enrolled. Old pistols start at zero slaying kills because their earlier total hit XP cannot establish which creatures they killed.

Death confirmation waits until all death-event listeners finish, then checks successful damage, the final death/cancellation state, the shooter and the firing pistol's UUID. Persistent victim and projectile markers prevent duplicated death callbacks or restored corpses from awarding the same kill again.

For bounded item/network state, records retain at most 256 registered mob types and saturate each kill counter at 1,000,000. Combat bonuses always remain capped at rank ten. Registry identifiers distinguish modded species without requiring a hard-coded vanilla list.

## Targeting boundaries

This progression change preserves the existing projectile and native mob targeting rules. It adds no headshot system, random ranged criticals, Enderman teleport bypass or multipart-boss collision changes (#998 later let shots reach a dragon's parts). A mob must be hit and killed through the pistol's existing valid damage path before it can teach the pistol.

See the [verification receipt](evidence/pistol-slaying/README.md) for the exact tested source, native cases, client observations and remaining limits.
