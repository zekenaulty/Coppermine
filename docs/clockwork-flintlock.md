# The Clockwork Flintlock

The Clockwork Flintlock keeps its identity, practice, name, enchantments and
loaded rounds through repairs and upgrades. It starts with one chamber and a
copper core. The Clockwork Magazine expands the chamber to three rounds. Solar
Focus adds a heat-powered option. Early cartridges use the
[gunpowder supply](powder-and-washing.md) from charcoal, flint and zinc washing.
The [Clockwork Shotgun](clockwork-shotgun.md) is built on the same weapon for
close work, and fires the same cartridges as pellets, short blasts and slugs.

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

Open **The Toolmaker's Bench → Clockwork Flintlock field notes** for costs,
rank requirements and slot limits at any time. The optional checkmark carries
no reward. Hold Shift on a fitting to see its recipe. JEI shows the layout.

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

The starting pistol deals **12 damage** and its round adds to that: 15, or seven
and a half hearts, with an iron round and before defenses. It takes **35 game ticks, or 1.75 seconds at 20 ticks per second**, to load. Its
projectile travels up to 96 blocks through the world and can hit blocks. Armor, shields and
normal player damage permissions still matter; the number is not a promise of
health removed from every target. Fired ammunition is not recovered as a
pickup.

The wooden grip, flint and cock retain the flintlock silhouette. A large toothed
chamber cog turns while loading and briefly indexes after a shot. It rests
between actions. Fittings add visible barrel reinforcement, action hardware
and a sight without replacing the main shape.

## Save cartridges with Marksmanship

With Ballistics II, learn **Cartridge Care**. The five ranks give a
5%, 10%, 15%, 20% or 25% chance to save each paid physical cartridge you fire.
All 13 kinds share the same rate on the Clockwork Flintlock and Clockwork
Shotgun. The shooter's skill applies even if someone else loaded the weapon.

A saved round keeps its name and other components. Look in your inventory
first. If full, an equipped Work Belt can accept it through its pickup filter
when no other container is open. If neither has room, the round waits with
you even through a disconnect, death or weapon handoff. Make room for it.
You still have to load it again. Wear, loading time and combat practice work
as before.

A miss, six pellets and a slug passing through three targets each use one
roll. Two fired barrels use two rolls even when two Blast charges make a
single burst. A refused shot stays loaded. Free loads, Creative shots, old
loads without payment records, solar beams, bows and crossbows are excluded.

At rank V, firing 100 paid rounds saves 25 on average. Reusing all the saved
rounds gives **about 133 shots per 100 new cartridges** because the average
is 100 ÷ (1 − 0.25). Four iron cartridges average 5.33 shots and eight
diamond cartridges average 10.67. With two paid barrels the chance to save
zero, one or two rounds is 56.25%, 37.5% or 6.25% respectively.

At 20 ticks per second, ignoring input delays, manual single-shot use on a
fresh pistol allows at most 1,200 ÷ (50 + 8) = 20.69 rounds per minute.
The shotgun allows 1,200 ÷ (70 + 8) = 15.38. The eight ticks are the
post-shot cooldown. At rank V those rates consume an average of 15.52 and
11.54 new cartridges per minute. Fitted Auto-Loaders can work during the
cooldown.

## The pistol remembers its work

Each successful paid shot that damages a hostile creature adds **four practice
points to that pistol**. Shooting into the air, hitting a block or failing to
damage a target does not train it. Practice belongs to the item, separately
from player skill records and spendable Minecraft experience.

The pistol has ranks zero through ten. Rank `r` requires `16 × r²` total
practice. In ordinary successful-hit terms, rank two takes 16 hits, rank four
takes 64, rank six takes 144, and rank ten takes 400. These are cumulative
counts, not extra hits after each previous milestone.

Each rank adds 0.2 damage, twelve durability and a slightly faster load. Loading
time, before Haste, falls evenly from a fresh gun to one with everything:

| Build | Pistol | Shotgun |
| --- | ---: | ---: |
| Fresh | 35 ticks | 50 ticks |
| Rank 5, tier 1 core | 30 | 42 |
| Rank 10, tier 2 core | 24 | 34 |
| Rank 10, tier 3 core and Clockwork Action | 17 | 24 |
| The same with five levels of Haste | 10 | 14 |

An Auto-Loader takes the same time per round as loading by hand.
The pistol starts with one fitting slot and earns another every three ranks.
Each new core tier adds another slot. Rank 9 with a netherite core has room
for all seven fittings.

These ranks are earned through use. No operation automatically debits the
player's XP currency. Ordinary optional enchantments retain their normal
Minecraft behavior; deliberately applying Mending can use collected XP orbs.

## Marksmanship travels with the player

The player also develops **Marksmanship**, shared by bows, crossbow arrows and
the flintlock. The pistol's equipment rank stays on its item; Marksmanship
stays with the player when changing weapons. Use `/coppermine marksmanship`
for its summary or `/coppermine skills` to see it alongside the other skills.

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
alter ammunition costs. Each rank also lets you move faster while loading a
pistol or shotgun by hand: 20% of walking speed at rank zero, 40% at rank five
and 60% at rank ten. Other targets retain their ordinary damage behavior.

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
barrel-fitted copper pistol with no other upgrades has sixteen intrinsic damage, or 19 with an
iron round. A player with rank-ten Marksmanship applies a ten-percent bonus for
**20.9 damage before defenses**.
An experienced bow user brings that same percentage bonus against hostiles to
a newly crafted pistol while the new pistol begins its own equipment practice.

## Develop it at the Project Table

Open **Equipment** at a Project Table. Place the item on the left or choose
**Equipped item**. Add a material on the right. Hover the result or **Apply**
to compare the server preview with your item. Hold Shift to see the full
batch and Shift-click to buy it. Blocks pay their loose-item value and return
change. Hold Ctrl over the gun in Equipment to inspect paid units and bonuses.
If the history spans several pages, keep Ctrl held and scroll over the gun.

### Metal investments

Each material has its own price history. The first four units cost **1, 2, 2
and 3 items**, for eight in total. Each repeat adds 80% of the previous
unit's bonus. For example, the first bronze unit adds 60 durability and 0.20
damage. The second adds 48 durability and 0.16 damage. Other materials can
also improve enchantability. Shift on a material shows the first unit's stats.

Every material develops on its own, as on [clockwork armor](clockwork-equipment.md#investing-in-armor).
No total limit is shared between materials. You can finish copper, then start iron
and keep both. The bench refuses a payment only when it would add no stat and no
core progress, and it charges nothing. Shift buys at most 256 steps at once. With
the standard 80% repeats, one material can add at most five times its first
unit's bonus. Copper stops near +0.5 damage and netherite near +2.5.

With the Toolmaking Module installed, these payments also count toward cores.
A fully paid upgrade takes effect as soon as the pistol reaches its rank, even
if the payment came first. You can keep investing in that metal while it waits.

Pistols and shotguns from before this change keep every stat they had, including
those that reached the old limit of 16. The next payment for a metal uses the
next price and repeat for what you've already paid. Payments that bought
only core progress stay that way.

| Core | Tier | Pistol rank | Paid units | Total items | Repair per item |
| --- | ---: | ---: | ---: | ---: | ---: |
| Copper | 0 | 0 | 0 | 0 | 128 |
| Iron | 1 | 2 | 4 | 8 | 256 |
| Bronze | 1 | 3 | 4 | 8 | 256 |
| Steel | 1 | 4 | 4 | 8 | 256 |
| Diamond | 2 | 5 | 3 | 5 | 384 |
| Netherite | 3 | 7 | 1 | 1 | 512 |

Iron → bronze → steel improves the core within tier 1. Only changes of tier
add slots. A core never steps down.

### Fittings

Install each fitting once for one slot. The first two work at a basic Project
Table. All later fittings require the Toolmaking Module.

| Fitting | Pistol rank | Effect |
| --- | ---: | --- |
| Reinforced Barrel | 2 | +2 damage and +180 durability |
| Field Repair Kit | 2 | Repairs wear from carried core materials |
| Clockwork Action | 4 | Loads about 4 ticks faster, or 6 on a shotgun, before Haste |
| Auto-Loader | 5 | Loads while held or carried |
| Precision Sight | 6 | Reduces spread by 40% |
| Solar Focus | 6 | Requires a diamond or netherite core. Unlocks Solar Beams |
| Clockwork Magazine | 7 | Holds up to three rounds in loading order |

The Clockwork Magazine is pistol-only; the shotgun takes a Double Barrel
instead, and fires a Solar Focus as [six rays a barrel](clockwork-shotgun.md#solar-rays). With a **Clockwork Magazine**, sneak and hold use to top up. An Auto-Loader
can fill it automatically. **Solar Focus** stores 400 kJ. The glowstone core
provides 1 kW and open daylight adds 4 kW. Sneak and use a thermal cell or
Solar Hearth to transfer stored heat. Shift and the mouse wheel select a
Solar Beam for 20 kJ, or switch back to cartridges. A beam reaches 144 blocks.

### Charge a Solar Focus from your belt

A **Solar Coupler** fills the Solar Focus in any pistol or shotgun you carry from
the Solar Hearth in a worn Advanced Refinery. It works anywhere, including the
End. Craft it from a Glowstone Core, two brass sheets, an Electron Tube and an
Insulated Thermal Cell. Fit it to a belt that already has its refinery, in
Equipment at a table with the Toolmaking Module. There is nothing to switch on.

It takes only the heat the Hearth makes beyond its kiln's needs, never stored
heat. While a Focus is filling, that spare heat doesn't reach the Hearth's own
store. All your guns share the allowance, held gun first.

| Source, from empty | Rate | One pistol shot or shotgun barrel | Both barrels |
| --- | ---: | ---: | ---: |
| Glowstone core alone | 1 kW | 20 s | 40 s |
| With a Coupler and a plain Solar Hearth, uncapped | 1 kW | 20 s | 40 s |
| With a Coupler and a Concentrated Solar Hearth | 17 kW | 1.25 s | 2.5 s |
| With a Coupler and a Radiant or Master Solar Hearth | 21 kW | 1 s | 2 s |

These times cover charging only; loading takes its usual time on top. A plain
Hearth needs all its heat unless you cap it at Kindled, when it spares 1 kW.

The Coupler works whether the refinery is running or stopped, because the Hearth
makes heat either way. It stops when the Hearth comes out or you take the belt
off. A second belt in your offhand adds nothing, and never charges guns by
itself. Every other way to charge still works.

### Rounds

Every round adds its own damage to the gun's.

| Round | Damage added | Core tier |
| --- | ---: | ---: |
| Copper | +2 | 0 |
| Iron, and every special round | +3 | 0 |
| Bronze | +4 | 1 |
| Steel, Solar Beam | +5 | 1 for steel, 2 for the beam |
| Diamond | +7 | 2 |
| Netherite | +9 | 3 |

A Blast round adds its damage to both a direct hit and the burst. There is no
limit on what one hit can deal. Armor, a boss's own rules and invulnerability
still apply.

### Bosses with several parts

A shot hits the part of an Ender Dragon it reaches. The head takes full damage
and any other part takes a quarter, plus up to one point. The dragon's head sits
inside the larger box of its neck, so a shot whose line crosses the head there
counts as a head hit. A Piercing round counts the whole dragon as one target.

Shots also break End Crystals, which explode as they do for an arrow. Stand
clear. Killing the dragon counts toward the gun's slaying record and Combat.

### Treatments

The pistol starts with two treatment slots and gains two per core tier, up
to eight. Each level takes one slot. Each of these three treatments caps at
level five. Use the Equipment bench without a module.

| Treatment | Cost per level | Effect per level |
| --- | --- | --- |
| Haste | 16 redstone dust or 2 redstone blocks | 8% shorter reload, minimum 10 ticks |
| Reinforced | 4 powdered obsidian | 10% chance to prevent wear |
| Honed | 2 polished rose quartz | +0.5 damage |

## Repair and lasting durability

The pistol starts with **512 durability**, and firing normally wears it by one.
At its wear limit it becomes worn and refuses to load or fire. It stays in the
inventory rather than breaking, retaining its history and any seated round.

Repair with the **current core material** at the table or in a crafting grid.
The table spends only what is needed. The grid uses one item per occupied
repair slot. When the same material can repair or improve the pistol, choose
**Repair** or **Invest** before taking the result.

The pistol supports ordinary durability enchantments. Two pistols cannot be
combined through vanilla repair crafting, an anvil or a grindstone: choosing
one identity and silently discarding the other's history and paid round would
lose equipment. Use the active core material to repair it. Normal
renaming and compatible enchantment work remain available.

Nonbreaking wear is not death recovery. Ordinary death drops, despawning,
destruction and loss still apply; this release does not add a pistol soulbond.

## Saved investment data

`FlintlockProgress` in the item's custom data holds the progress of both guns.
`Metals` counts every payment by item ID and sets the next price. `ArmorCredits`
is the ledger armor uses, with the same name and format: runs of zero-based,
half-open payment positions that earned stats. `CopperInvestments`,
`MetalBonuses` and `MetalOffsets` hold investments from before #899. They still
count with their original formulas and 16-step clamp, but nothing writes to
them. Reading an old gun changes nothing. The `firearm_investment` GameTests
load ten guns saved by the previous build.

## Source records

- [Pistol use and ammunition](../coppermine/src/main/java/dev/zythis/coppermine/FlintlockPistol.java)
- [Authoritative projectile](../coppermine/src/main/java/dev/zythis/coppermine/FlintlockShot.java)
- [Progression and workshop costs](../coppermine/src/main/java/dev/zythis/coppermine/PistolProgression.java)
- [Shared Marksmanship](../coppermine/src/main/java/dev/zythis/coppermine/MarksmanshipSkill.java)
- [Equipment bench](../coppermine/src/main/java/dev/zythis/coppermine/ToolmakingMenu.java)
- [Recipes](../coppermine/src/main/resources/data/coppermine/recipe/)
- [Authored quest cards](../coppermine/content/chapters/08-toolmaking.json)
- [Issue #58](https://github.com/zekenaulty/Coppermine/issues/58)
