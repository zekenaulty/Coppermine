# The Clockwork Shotgun

The Clockwork Shotgun is a break-action long gun built on the [Clockwork Flintlock](clockwork-flintlock.md). It loads like the pistol and uses the same cartridges. It also has the same ranks, cores, treatments, fittings, repair, slaying mastery and shared Marksmanship. The difference is how each round leaves the barrel. It's built for close work, and the pistol stays the better gun at range.

## Make one

Three iron ingots, a copper ingot, flint, a cogwheel and two wooden planks make the shotgun. JEI shows the arrangement. The recipe unlocks once you carry a Clockwork Flintlock. A new shotgun has the pistol's 12 damage and 512 durability. It loads in **50 ticks (2.5 seconds)**, about 40% slower than the pistol. Everything that shortens the pistol's loading also shortens the shotgun's, and the shotgun stays about 40% slower. [The full table](clockwork-flintlock.md) covers both guns.

Hold use to load and release when ready, then click to fire, as with the pistol. An equipped Work Belt supplies rounds first. Shift and the mouse wheel choose the next round. The shotgun is held in both hands: braced while you load it, shouldered while it's loaded.

[Cartridge Care](clockwork-flintlock.md#save-cartridges-with-marksmanship)
gives one chance per paid barrel fired. A six-pellet shot gets one chance.
Firing both barrels together gets two, even when their blasts merge.

[Metal investments](clockwork-flintlock.md#metal-investments) work as they do on the pistol, and each material develops on its own. Nothing caps what one pull can deal, so every investment counts at close range.

## What each round does

| Round | In the shotgun |
| --- | --- |
| Copper, iron, bronze, steel, diamond, netherite | **Six pellets** in a fixed cone |
| Incendiary, Frost, Venom, Tracer | Six pellets; every creature the pellets hit gets the round's effect once |
| **Blast** | Bursts on the first block or creature within **4 blocks** of the muzzle, or at 4 blocks if nothing is nearer |
| **Solar Beam**, with a Solar Focus | [Six solar rays](#solar-rays) in the same cone, for one stored charge |
| Piercing, Shock | A **single slug** with the shotgun's 24-block reach. Piercing passes up to three targets and Shock arcs once, as in the pistol. |

**Pellets.** One pellet flies on the aim line. The other five form a ring 5° off it, or 3° with a Precision Sight. Each pellet reaches up to 24 blocks and stops at the first block or creature it meets. Each pellet carries **30% of the gun's damage**. A creature's pellets count as **one hit**, so armor and invulnerability ticks apply once and Marksmanship and slaying credit come once per creature. Up close all six land, for 1.8 times a pistol shot. At around 20 blocks the ring has opened past a zombie, and only the centre pellet lands. An Ender Dragon takes each pellet on [the part it reaches](clockwork-flintlock.md#bosses-with-several-parts): full damage to the head, about a quarter elsewhere. Both barrels still add up and credit the dragon once.

<a id="solar-rays"></a>
**Solar rays.** A [Solar Focus](clockwork-flintlock.md#fittings) fits at rank 6 with a diamond or netherite core. Hold Shift and turn the mouse wheel to choose Solar Beam. Seating it spends one 20 kJ charge per barrel and no cartridge. Each barrel fires six visible rays, so both barrels fire twelve. Rays count exactly like pellets: 30% of the gun's damage plus the beam's 5 each, one hit per creature, 24-block reach. You can seat a cartridge in one barrel and a beam in the other. The pistol keeps its single long beam. A [Solar Coupler](clockwork-flintlock.md#charge-a-solar-focus-from-your-belt) on your belt refills the Focus faster.

**Blast.** The burst follows the existing blast rules: the same power, no terrain damage and the world's normal explosion protection. A blast hurts and pushes only creatures its shooter may harm. It never touches the shooter, the shooter's allies, tamed pets or Coppermine golems, players when PvP is off, or anything that isn't a creature, such as dropped loot, item frames and paintings. The first hostile it hurts trains the gun. These blast rules now apply to the pistol's Blast round too. Before this change, a point-blank pistol blast could hurt the shooter and destroy drops.

## Fittings

The shotgun uses the pistol's fittings, ranks and slots, with these differences:

| Fitting | Shotgun |
| --- | --- |
| Reinforced Barrel, Field Repair Kit, Clockwork Action, Auto-Loader | Same as the pistol |
| Precision Sight | A choke: narrows the pellet cone by 40% and steadies slugs |
| **Double Barrel** | Shotgun only. Rank 4, needs the Toolmaking Module. Seats two rounds |
| Solar Focus | Fires six rays from each barrel instead of one beam |
| Clockwork Magazine | Pistol only; the bench refuses it |

Four iron ingots, two bronze ingots and a cogwheel make the **Double Barrel**. With it fitted:
- A plain click fires one barrel and keeps the other loaded.
- Crouch and hold use to top up the second barrel.
- Crouch-click with both loaded to fire them together. That costs two rounds and two wear. Every pellet from both barrels that finds a creature lands as one heavier hit, and each barrel's round effect applies. This works in flight too: crouch doesn't change a Rotor Harness's height, and [holding it in a Chopper](clockwork-chopper.md#controls) keeps you aboard.
- Two Blast rounds fired together burst once, 1.5 times as strong.

## Source records

- [Shotgun firing](../coppermine/src/main/java/dev/zythis/coppermine/ClockworkShotgun.java)
- [Pellets, bursts and the blast shield](../coppermine/src/main/java/dev/zythis/coppermine/FlintlockShot.java)
- [Fittings, chamber and reload](../coppermine/src/main/java/dev/zythis/coppermine/PistolProgression.java)
- [Art and model parts](../scripts/art/shotgun.py)
- [GameTests](../coppermine/src/testmod/java/dev/zythis/coppermine/ClockworkShotgunGameTests.java)
- [Issue #241](https://github.com/zekenaulty/Coppermine/issues/241)
