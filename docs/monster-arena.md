# Personal monster arenas

`/coppermine monster arena` takes you to your own permanent arena in the Monster Arena world. Ten seconds after arrival, the first wave begins. Clear it, take a five-second breather, and fight the next wave. There is no final wave.

When a hit would kill you there, the encounter ends and you return automatically to the dimension, position and facing from which you entered. You keep your **current** inventory, vanilla XP, skills and equipment progression. The arena preserves the actual player and equipment, including experience earned during the fight.

## Commands

| Command | Behavior |
|---|---|
| `/coppermine monster arena` | Enter your arena and begin a new attempt. While already inside, show status without resetting the encounter. |
| `/coppermine home arena` | Visit the same personal arena through the home command. |
| `/coppermine monster arena leave` | End the attempt and return early. |
| `/coppermine monster arena status` | Show the current wave, living monsters, personal best and any pending item recovery. |
| `/coppermine monster arena recover` | Move safely held menu overflow into free inventory space. Recovery also runs automatically outside the arena. |

These commands are available to ordinary players. Enter in Survival or Adventure, with Easy, Normal or Hard difficulty. Peaceful removes Minecraft monsters, so entry explains that requirement without changing the world's difficulty. Leave the creative Proving Ground before entering so the arena uses your normal equipment. Dismount, leave any bed, and close an open menu or cursor transaction first.

## Your arena home

Each player receives an independent plot, including players who share an FTB team. Plots are 4,096 blocks apart in `coppermine:monster_arena`; the allocation persists in the Overworld's saved data. This follows the existing home-world pattern of separated locations in one dimension.

The arena is an enclosed octagonal hall with a tuff fighting floor, deepslate foundations, recessed barred archways, copper trim, hanging lights, and a glass-and-copper roof. Twelve copper floor marks identify the monster approaches. The south entrance faces across the floor. Monsters never appear within four blocks of the player.

The hall is built once. Later visits keep its blocks and use the same personal plot. The server automatically protects the arena's chunks through its **Coppermine Server** FTB team. You do not claim them, join another team, or spend your team's claim allowance. Existing arenas receive protection on their next visit. Ordinary visitors cannot build, dismantle or alter the protected hall; combat, food, loot and XP remain available. This home does not replace your normal bed, respawn anchor, active team home, or the selected home in another world.

The same server team protects the public hub. Its existing safeguards remain in place, while gates, manual reading, assay information and read-only exhibit inspections stay available. [Server protection](server-claims.md) explains the shared ownership, permissions and maintenance behavior.

If an administrator has altered an arena and obstructed its entrance, arrival searches nearby safe ground within that arena. The original blocks are preserved. Keep the copper approach marks clear for spawning.

## Wave progression

Wave 1 starts with four adult zombies. The pool expands as you progress:

| First wave | New enemy | Total enemies in that wave |
|---:|---|---:|
| 1 | Zombie | 4 |
| 2 | Spider | 4 |
| 3 | Skeleton | 5 |
| 5 | Husk | 6 |
| 7 | Stray | 7 |
| 9 | Cave spider | 8 |
| 12 | Vindicator | 9 |
| 16 | Wither skeleton | 11 |
| 20 | Witch | 13 |

Each later pool retains the earlier types. Enemy count is `min(24, 4 + floor((wave - 1) / 2))`. New waves increase health by 15% of the species' base health and direct damage by 6% of its base damage. Movement speed also grows by 1% of base speed per wave, up to a 35% increase. Health respects Minecraft's 1,024 maximum attribute value. Direct damage scaling applies to owned monster projectiles as well as melee hits.

The live encounter is bounded to 24 wave monsters. There is no final-wave reward or special currency. Ordinary mob loot, XP and the existing Coppermine combat, defense, marksmanship and pistol progression rules apply. Equipment supplied to monsters is not a source of free dropped weapons.

Creepers are excluded, as are other terrain-changing or untracked summoning enemies. Arena zombies cannot break doors, pick up items, create reinforcements or convert into another mob type. Raiders cannot join raids. The arena biome has no ambient spawns.

A boss bar shows the next-wave countdown or the current wave and remaining enemy count. A completed wave updates your personal best. Clearing the roster requires confirmed uncanceled deaths; unloading or discarding a monster cannot award a wave clear. An interrupted roster ends the attempt safely.

## Defeat and inventory preservation

Arena defeat intercepts Minecraft's lethal death event before inventory drops, Curios drops, XP loss, respawn cloning or death statistics run. It immediately restores positive health, clears harmful effects and fire, restores hunger, and queues the return after damage processing finishes. Remaining encounter monsters and their projectiles are removed.

A husk's finishing blow cannot give you Hunger on the way home. A nonlethal hit can still give you Hunger. Leaving voluntarily or disconnecting does not cure it, and a delayed return keeps effects you gain after the hit.

You keep the same items and player data.

- Main inventory, armor, offhand, worn Curios, cosmetic accessory slots and the Work Belt's nested storage.
- The exact vanilla XP level, fractional progress and historical total counter.
- Player skill marks and equipment-owned experience, UUIDs, slaying records, fittings and other item components.

Ammunition used, durability spent and resources consumed during combat stay spent. Items and experience earned during the fight stay earned. There is no entry-inventory rollback.

If an open menu has a cursor stack or real temporary inputs when you are defeated, normal menu cleanup returns what fits. The arena captures any actual overflow before it can land on the floor and keeps those stacks in a small persistent recovery record. Synthetic crafting previews are not copied. Free space outside the arena receives recovery automatically, and the recovery command is always available. A new attempt waits until pending recovery is collected.

If the departure point has become obstructed or its dimension is unavailable, return uses nearby safe ground or the Overworld spawn and explains the fallback. A canceled travel event keeps the return receipt; the arena protects you while return retries. It does not discard your return address simply because a teleport was attempted.

## Disconnects, restarts and other travel

Leaving, disconnecting or stopping the server ends the current encounter. A reconnect or restart returns you to the saved departure point with your live saved inventory and progress. The next visit starts at wave 1. Your arena location and best completed wave persist.

Only loaded encounter entities are removed immediately. Stale tagged entities are rejected when their chunks load later, so the feature does not force-load every historical arena plot. Normal travel to another dimension also retires that encounter. Temporary travel from the End into the arena does not award the ordinary returned-from-the-End milestone.

## Integration and verification

The encounter is implemented in three independent production classes: `MonsterArena`, `MonsterArenaSite`, and `MonsterArenaInventory`, with a dedicated dimension, dimension type and biome. `ServerClaims` provides shared FTB server ownership for the arena and hub. Existing weapon, ammunition, armor, recipe and skill implementation files are untouched. Shared changes include arena translations/home-help text and one End travel milestone guard.

Native test and client evidence is recorded in [the arena verification record](evidence/monster-arena/README.md). Numerical progression is an initial balance choice; long Survival runs remain useful for tuning the curve.
