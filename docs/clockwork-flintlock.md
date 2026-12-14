# The Clockwork Flintlock

Copperline 0.39.1 adds a single-shot pistol that keeps its identity while it
learns, receives fittings and is repaired. Its early ammunition uses the
[gunpowder supply](powder-and-washing.md) already available from charcoal,
flint and zinc washing. The flintlock has a full progression of its own;
conversion to an energy weapon is future work.

## Make the first pistol

Craft a Clockwork Flintlock from two iron ingots, one copper ingot, one flint,
one Create cogwheel and one wooden plank. JEI and the recipe book show the
shaped arrangement. An ordinary crafting table or Project Table can make it.
No brass, steel, leather, brewing or Toolmaking Module is needed for the pistol.

One iron nugget and one gunpowder craft **four Flintlock Cartridges** in any
crafting grid. The cartridge represents the complete in-game charge; there is
no separate paper ingredient or loose-ball loading step. Cartridges stack to
64 and can be kept in a storage-equipped Work Belt.

For early powder, put two charcoal beside each other and one flint directly
below the left charcoal. This produces one gunpowder, enough for four
cartridges. An unheated Create mixer makes two gunpowder from those same
ingredients. Zinc washing gives another industrial powder source.

The Toolmaker's Bench chapter contains six optional cards for the pistol,
ammunition, barrel, action, sight and shared Marksmanship. The cards explain acquisition and fitting
requirements; possessing a fitting does not claim that it has been installed.
JEI also has information pages for the pistol and its parts.

## Load, choose a shot, fire

An empty pistol loads while you hold the use control, normally right-click.
Wait for the ready cue, then release to seat one cartridge. The next separate
click fires it. Holding the button longer does not fire automatically or buy
extra rounds. Releasing before the load is ready spends nothing.

The pistol searches the equipped Work Belt for a cartridge first, then carried
ammunition. The belt must actually be equipped and have storage; a loose belt
elsewhere in the inventory is not an ammunition source. A cartridge is paid
when a completed load is released. Loading progress is temporary, but a seated
round is saved on the pistol itself. Changing slots, storing, repairing or
upgrading a loaded pistol does not require another payment for that round.

The starting pistol deals **12 damage, or six hearts, before defenses** and
takes **50 game ticks, or 2.5 seconds at 20 ticks per second**, to load. Its
projectile travels through the world and can hit blocks. Armor, shields and
normal player damage permissions still matter; the number is not a promise of
health removed from every target. Fired ammunition is not recovered as a
pickup.

The wooden grip, flint and cock retain the flintlock silhouette. A large toothed
chamber cog turns while loading and briefly indexes after a shot. It rests
between actions. Fittings add visible barrel reinforcement, action hardware
and a sight without replacing the main shape.

## The pistol remembers its work

Each successful paid shot that damages a hostile creature adds **four practice
points to that pistol**. Shooting into the air, hitting a block or failing to
damage a target does not train it. Practice belongs to the item, separately
from player skill records and spendable Minecraft experience.

The pistol has ranks zero through ten. Rank `r` requires `16 × r²` total
practice. In ordinary successful-hit terms, rank two takes 16 hits, rank four
takes 64, rank six takes 144, and rank ten takes 400. These are cumulative
counts, not extra hits after each previous milestone.

Each rank adds 0.2 damage, twelve durability and one tick of reload improvement.
The pistol starts with one fitting slot and earns another every three ranks.
There is room for all three fitting families at rank six.

These ranks are earned through use. No operation automatically debits the
player's XP currency. Ordinary optional enchantments retain their normal
Minecraft behavior; deliberately applying Mending can use collected XP orbs.

## Marksmanship travels with the player

The player also develops **Marksmanship**, shared by bows, crossbow arrows and
the flintlock. The pistol's equipment rank stays on its item; Marksmanship
stays with the player when changing weapons. Use `/copperline marksmanship`
for its summary or `/copperline skills` to see it alongside the other skills.

Press **K** or use the inventory **Skills** button to invest available
Marksmanship experience in its [passive tree](skill-trees.md). Ballistics,
Longshot, Skirmisher, Opening Shot and repeatable mastery share the same
earned ledger as bows and crossbows. Spending this experience preserves
lifetime rank, the pistol's own practice and vanilla XP. The general Combat
tree also applies to qualifying hostile pistol attacks.

Each confirmed projectile hit that actually damages a hostile creature earns
four marks. Rank `r` requires `32 × r²` total marks. The ten-rank progression
begins at eight successful hits for rank one and reaches rank ten at 800.
Each rank adds one percent ranged damage against nonallied hostile creatures,
up to ten percent, before ordinary defenses. It does not shorten loading or
alter ammunition costs. Other targets retain their ordinary damage behavior.

The damage bonus is tied to the eligible shooter and weapon at launch.
Switching weapons or gaining a rank while a projectile is in flight does not
retroactively change that shot's bonus. A projectile cannot repeatedly train
the same target, including after saving and loading. Native piercing arrows
can still damage and train on distinct hostile targets.

Shooting into the air, blocked shots, canceled damage, PvP and hits on pets do
not train Marksmanship. Creative, spectator and fake-player shots do not earn
it. Crossbow fireworks and tridents are outside this skill's current weapon
set. The skill neither grants nor spends currency XP.

The two kinds of progress therefore complement one another. A rank-ten,
barrel-fitted pistol has sixteen intrinsic damage. A player with rank-ten
Marksmanship applies a ten-percent bonus for **17.6 damage before defenses**.
An experienced bow user brings that same percentage bonus against hostiles to
a newly crafted pistol while the new pistol begins its own equipment practice.

## Develop it at the Project Table

Open **Equipment** at a Project Table. Put the pistol in the left slot and
the repair material or fitting beside it. Inspect the result and its stated
cost, then take the result to perform the work. A preview does not spend the
inputs.

**Reinforced Barrel** needs pistol rank two. Craft it from four bronze ingots
and one iron ingot, then install it at any Equipment bench. It adds two damage
and 180 durability. This first fitting does not require the Toolmaking Module.

**Clockwork Action** needs pistol rank four and a Toolmaking-equipped bench.
Craft it from one brass sheet, two cogwheels, one shaft and one iron ingot.
It removes eight ticks from loading, or four tenths of a second at normal
server speed.

**Precision Sight** needs pistol rank six and a Toolmaking-equipped bench.
Craft it from two steel sheets, one glass pane and one copper ingot. It reduces
shot spread by forty percent. It improves the shot's accuracy without adding
another chamber or turning the weapon into an automatic gun.

Each fitting occupies one slot and can be installed once. A new fitting copies
the existing pistol's components; it does not replace the weapon with a fresh
item. Its identity, practice, name, enchantments, loaded cartridge and unrelated
custom data travel through the operation.

At rank ten with its barrel and action installed, the flintlock reaches
**16 damage before defenses** and a **32-tick, 1.6-second reload**. This remains
the deliberate load-and-fire weapon introduced at the beginning.

## Repair and lasting durability

The pistol starts with **512 durability**, and firing normally wears it by one.
At its wear limit it becomes worn and refuses to load or fire. It stays in the
inventory rather than breaking, retaining its history and any seated round.

Copper remains its repair material throughout the flintlock phase. One copper
ingot restores **128 durability** at the Equipment bench or in an ordinary
crafting grid. The bench can spend the number of ingots needed from the
material stack. The grid uses one copper from each occupied ingredient slot
and refuses unnecessary extra repair ingredients.

For a permanent improvement, choose **Invest** when copper could otherwise
repair the pistol. Each investment adds 24 maximum durability, up to sixteen
investments. The first four investments cost one ingot each, the next four
cost two each, then three and four. This investment does not replace ordinary
repair. At rank ten with the barrel and all sixteen investments, maximum
durability is 1,196.

The pistol supports ordinary durability enchantments. Two pistols cannot be
combined through vanilla repair crafting, an anvil or a grindstone: choosing
one identity and silently discarding the other's history and paid round would
lose equipment. Use copper to repair the one you intend to keep. Normal
renaming and compatible enchantment work remain available.

Nonbreaking wear is not death recovery. Ordinary death drops, despawning,
destruction and loss still apply; this release does not add a pistol soulbond.

## Design boundary and source records

This is the long-lived flintlock stage. It provides mechanical improvements and
earned skill without adding laser ammunition, FE consumption or an energy
conversion recipe. A later conversion can preserve the weapon's established
identity and history rather than asking the player to abandon it.

- [Pistol use and ammunition](../demo/src/main/java/dev/mycraft/copperline/FlintlockPistol.java)
- [Authoritative projectile](../demo/src/main/java/dev/mycraft/copperline/FlintlockShot.java)
- [Progression and workshop costs](../demo/src/main/java/dev/mycraft/copperline/PistolProgression.java)
- [Shared Marksmanship](../demo/src/main/java/dev/mycraft/copperline/MarksmanshipSkill.java)
- [Equipment bench](../demo/src/main/java/dev/mycraft/copperline/ToolmakingMenu.java)
- [Recipes](../demo/src/main/resources/data/mycraft/recipe/)
- [Authored quest cards](../demo/content/chapters/08-toolmaking.json)
- [Issue #58](https://github.com/zekenaulty/Coppermine/issues/58)
