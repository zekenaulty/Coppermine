# Passive skill trees

Coppermine's earned skill experience funds passive choices in eight practice disciplines, and ordinary
Minecraft XP funds thirteen permanent everyday perks in **General**. Open **Skill Trees** with **K**
(rebindable under Coppermine Progression), the **Skills** button above the ordinary inventory, or
`/coppermine skills`. Select a discipline, select a talent, then choose **Learn**. Selecting a node alone
never spends anything. The visible arrows show which purchased ranks unlock the next row.

The 75 choices include **62 practice choices across eight disciplines** and **13 General perks**.
Open **Technique** for optional specializations, including [Second Sowing and Survey Bearing](field-talents.md),
[Cartridge Care](clockwork-flintlock.md#save-cartridges-with-marksmanship) and [combat tactics](combat-tactics.md).
Harvest Discoveries shares its tab with Second Sowing. Mining's Discoveries tab unlocks
[specimen preferences](field-talents.md#mining). These choices leave masteries independent.
Check [practice prices and breakpoints](discipline-audit.md) and the [four-mode economy trial](skill-economy.md).

## Experience you keep and experience you spend

Each practice discipline shows lifetime **earned** skill XP, **invested** skill XP, and **available** skill XP.
Available equals earned minus invested. Spending never lowers your existing skill rank, takes away
an earned drawing, or changes the vanilla XP used by Ada's shop and enchanting. Existing saves can
immediately invest all their previously earned, unallocated practice.

Mining, Harvesting, Building, Combat, Swordsmanship, Marksmanship, and Defense use their own persisted `Marks`
totals. Exploration derives its earned budget from **four skill XP per different charted chunk** plus
**sixteen per discovered site**. Revisits pay nothing. The Hub’s claimed teaching area is excluded at every
height. Travel beyond it and at the same coordinates in a home world still counts. Existing balances stay intact.
Golem experience and the experience inside individual equipment remain separate; golems spend their own
practice on their own copy of the trees (see [Golems and the skill trees](#golems-and-the-skill-trees)). Spending Defense XP
never removes the experience, visual stage, or fitting slots of your armor.

For a practice discipline, **Reset skill** asks for a second click, refunds the recorded investment in that tree, and removes all
of its purchased talents, masteries and optional side investments together. It preserves other trees and all earned progression. Resetting or
repurchasing maximum-health talents never heals the player. Refunds are free during this initial
playtesting period; there is no consumable respec item.

## General: everyday perks bought with Minecraft XP

Choose **General** in the same screen, or use `/coppermine skills general`. The wallet is labeled
**Minecraft XP**: it is the spendable experience in the player's current level and progress bar, shared
with Ada's shop and enchanting. Prices are **points, not levels**. General does not earn practice or
consume any of the eight discipline budgets. Selecting a card only previews it; **Learn** makes the purchase.

| Perk | Ranks and effect | Price of each rank | Requirement |
| --- | --- | --- | --- |
| **Long Breath** | 3 ranks: 25%, 50%, then 75% longer underwater air supply | 64, 128, 192 XP | None |
| **Water Breathing** | Breathe underwater indefinitely while enabled | 1,536 XP | Long Breath rank 3 |
| **Clear Water** | 2 ranks: 35%, then 70% farther underwater fog distance | 128, 256 XP | None |
| **Conditioning** | 3 ranks: 5%, 10%, then 15% less hunger exhaustion from sprinting, swimming and sprint-jumping | 96, 192, 288 XP | None |
| **Gentle Steps** | Your jumps and landings no longer trample farmland | 128 XP | None |
| **Quick Meal** | 3 ranks: 10%, 20%, then 30% shorter food use time, rounded up to whole game ticks | 96, 192, 288 XP | None |
| **High Step** | Step up one block while standing. Sneak to pause. | 1,024 XP | None |
| **Ladder Grip** | Hold Jump for 25% faster climbing | 512 XP | None |
| **Trail Meal** | Keep 50% of normal movement input while eating | 1,024 XP | Quick Meal rank 1 |
| **Gather** | Call recent personal harvest drops from 2, 3 or 4 blocks | 192, 384, 576 XP | None |
| **Familiar** | Restrict Gather to matching items in your inventory or belt | 384 XP | Gather rank 1 |
| **Trail** | Get a bearing to your last toss within five minutes | 512 XP | None |
| **Wayback** | Mark a personal point and get a bearing back to it | 1,024 XP | None |

Use the arrows or **Page Up** and **Page Down** to move between Aquatics (2,304 XP), Footwork (1,664), Endurance (2,176),
Field utility (1,536) and Awareness (1,536). See [personal commands and safeguards](general-utility.md).
Buying all thirteen perks costs **9,216 Minecraft XP** in every mode, including prerequisites once.
The six original perks still cost 3,584. The screen shows the next price, the total for that perk
and the wallet remaining after that purchase. An unavailable prerequisite or insufficient balance blocks
the purchase without taking XP.

General purchases and their individual **Enable/Disable** choices survive saving and death. Switching
an owned perk is free and preserves its ranks. General has no ordinary refund/reset: spent Minecraft XP
cannot be stored in a perk and withdrawn after death. Disabling Long Breath does not prevent an owned
Water Breathing from working; the prerequisite concerns purchasing the capstone.

Long Breath reduces native air consumption, including Respiration's remaining consumption; it does not
add extra air bubbles or change underwater mining. Water Breathing follows the native air-refill path.
Clear Water extends underwater visibility without adding night vision or changing fog in air or lava.
Conditioning leaves hunger from mining, attacks, damage, natural regeneration and ordinary jumps alone.
Gentle Steps protects farmland from the player who bought it, without changing mob behavior. Quick Meal
keeps food nutrition and saturation intact and applies only to food use, not weapon charging or potion drinking.

For precision building, hold **Sneak** to suspend the one-block step and faster ladder ascent.
Stepping respects headroom and keeps the greater height of an equipped Spring Anklet. Hold **Jump**
on a ladder to climb 25% faster. A 12-block climb at ordinary gravity takes about 4.1 seconds
instead of 5.1 seconds once moving. The perk leaves vines, scaffolds, jumps and descents alone.

With the mobile eating perk, walking input during a bite rises from 20% to 50% of normal.
Crouching still slows you down. Only eating counts. Drinking, blocking and drawing a bow keep their
usual slowdown. Quick Meal controls how long a bite takes independently.

Existing swimming and travel speed remain in Exploration. Mining retains Deep Work; Defense, equipment
and the belt retain their respective health, protection, movement and collection roles. General supplies
personal utility without relocating the practice purchases already in existing saves.

The [native General validation](evidence/general-skills-and-supply-shelf/README.md)
records actual purchases, toggles, persistence, gameplay controls and compact-screen captures.

## Paths and prices

Every practice tree starts with two independent roots, one advanced talent below each root, and its original
repeatable mastery. The Talents view shows these foundation paths. The Masteries view shows the
original mastery and any new independent investments. Discoveries and Technique are separate optional
views: no mastery requires purchasing a side skill.

```mermaid
flowchart TD
    A["Left root · 5 ranks"] -->|"Buy rank 2"| C["Left advanced · 3 ranks"]
    B["Right root · 5 ranks"] -->|"Buy rank 2"| D["Right advanced · 3 ranks"]
    C -->|"Buy rank 1"| E["Original mastery"]
    D -->|"Buy rank 1"| E
```

| Talent | Additional requirement | Cost for the next rank |
| --- | --- | --- |
| Either root | Enough available XP in this discipline | `24 × next rank`: 24, 48, 72, 96, 120 |
| An advanced talent | 128 lifetime XP and rank 2 in its own parent | `64 × next rank`: 64, 128, 192 |
| Original mastery | 1,024 lifetime XP and rank 1 in **both** advanced talents | `128 × next rank²`: 128, 512, 1,152, 2,048, … |

Lifetime thresholds use earned experience, not your current wallet. A player can develop one path first;
the original mastery asks them to branch out. The minimum prerequisite investment for the original mastery is 272 XP, and its first
rank costs another 128. Finishing both roots and both advanced talents costs 1,488 XP in total.

The general monster-damage root stops at **+15%**. It is useful early and cannot be the best purchase
forever because it stops accepting ranks. Later combat purchases offer conditional damage, mitigation,
recovery, and health. Other disciplines likewise retain distinct early choices.

## The initial talents

“Percentage points” below means an absolute change in a probability or fraction. A 10% chance with
two extra percentage points becomes 12%, rather than 10.2%. Yield bonuses describe the average gain
across finds; fractional extra items are rounded stochastically. They enhance the existing guarded
skill rewards, not every ordinary block drop.

| Tree | Left path | Right path | Repeatable mastery ceiling |
| --- | --- | --- | --- |
| **Mining** | **Quarry Rhythm:** +5% pick mining speed per rank → **Deep Work:** +10 percentage points to underwater mining speed per rank | **Prospector:** +2 percentage points to mineral-pocket chance per rank → **Rich Seams:** +10% pocket materials per rank | **Quarry Mastery:** approaches +50% materials from mineral pockets and mesh hand-sifting, including stream flecks |
| **Harvesting** | **Woodland Rhythm:** +5% axe breaking speed per rank → **Timbercraft:** +20% materials from timber finds per rank | **Gleaner:** +2 percentage points to harvest-find chance per rank → **Field Bounty:** +20% materials from crop, forage, shearing and fishing finds per rank | **Woodland Mastery:** approaches +40% materials from timber, crop, forage, shearing and fishing finds |
| **Building & Crafting** | **Workshop Insight:** +2 percentage points to crafting/upgrade dividend chance per rank → **Workshop Reserve:** +10% crafting/upgrade dividend materials per rank | **Builder's Eye:** +2 percentage points to placement dividend chance per rank → **Scaffolder:** +0.2 blocks of block reach per rank while holding a placeable block in either hand | **Architect's Mastery:** approaches +30% materials from all building/crafting dividends |
| **Exploration** | **Trail Stride:** +2% movement speed per rank → **River Crossing:** +5% swimming speed per rank | **Sure Footing:** +0.4 blocks of safe fall distance per rank → **Field Survey:** +20% vanilla XP for a newly surveyed site per rank | **Wayfarer's Mastery:** approaches +10% movement speed, +2 blocks safe falling distance, +15% swimming speed and +60% new-site vanilla XP together |
| **Combat** | **Monster Slayer:** +3% damage against hostile monsters per rank → **Finishing Blow:** +5% damage per rank against monsters at or below 35% health | **Battle Guard:** 3% less damage from hostile monsters per rank → **Second Wind:** restore 0.5 health per rank after a personal monster kill, at most once per five seconds | **Heart Strength** adds 1 HP per heart per tier after 20 ranks of **Extra Hearts** |
| **Swordsmanship** | **Tempered Edge:** +3% sword melee damage against monsters per rank → **Measured Strike:** +5% damage per rank on a charged sword strike | **Sword Guard:** 3% less hostile damage per rank while holding a sword in the main hand → **Sword Tempo:** +4% attack speed per rank while holding a sword in the main hand | **Swordmaster's Reach:** approaches +0.5 blocks of entity reach while holding a sword in the main hand |
| **Marksmanship** | **Ballistics:** +3% damage per rank against monsters from bow/crossbow arrows and flintlock shots → **Longshot:** +6% damage per rank when the target is at least 12 blocks from the launch position | **Skirmisher:** +2% movement speed per rank while holding a bow, crossbow or flintlock in either hand → **Opening Shot:** +6% damage per rank against monsters at or above 90% health | **Marksman's Mastery:** approaches another +10% damage against monsters from bow/crossbow arrows and flintlock shots |
| **Defense** | **Steady Guard:** 2% less hostile damage per rank → **Plated Poise:** +0.5 armor per rank while wearing usable Clockwork armor | **Bracing:** +4 percentage points of knockback resistance per rank → **Careful Maintenance:** 5% less wear on Clockwork armor and accessories per rank | **Bulwark Mastery:** approaches +2 toughness while wearing usable Clockwork armor |

Roots have five ranks and advanced talents three. Sword training and sword-specific benefits require a
main-hand sword or a usable Omni-Tool fitted with **Clockwork Blade**. Craft the fitting with an iron sword
above a Create cogwheel flanked by two brass sheets. Install it once in Project Table → Equipment with the Toolmaking Module for one
treatment slot. Every mode qualifies. A broken tool needs repair to regain sword benefits. The fitting
preserves block-based mining and woodcutting and does not change the vanilla sword tag. An unfitted
Omni-Tool still earns Combat XP on qualifying monster attacks. Deep Work preserves Aqua Affinity and other native underwater effects.

Quarry Mastery adds to Rich Seams for mineral pockets, with the combined bonus applied once. The
guaranteed and chance-based materials from every mesh's hand-sifting recipe, and its optional stream flecks, receive Quarry
and Streamcraft mastery together; Rich Seams still applies only to pockets. Each material stack rolls its fractional extra items independently: at mastery rank 5, the
10% bonus gives a single-item payout a 10% chance of a second item. Ordinary block drops and powered
refinery recipes retain their existing yields; skill marks, vanilla XP, pocket odds, four-block matching input,
and the mesh's two-second cooldown are unchanged by yield investments. Prospecting separately raises pocket frequency. Existing purchased mastery ranks now improve these
material rewards automatically, with the same prices, prerequisites, and refund rules.

Woodland Mastery improves every guarded harvest find, adding to Timbercraft for timber or Field Bounty
for crops, forage, shearing and fishing. The combined bonus is rolled once per material stack. Its +40% ceiling
and the advanced talent's +60% maximum approach a combined +100%; later ranks retain their benefit
without exceeding the shared yield limit. Woodland Rhythm supplies axe speed. Ordinary harvest drops,
find odds, practice and vanilla XP retain their existing rules.

Wayfarer's Mastery advances all four exploration benefits at once. Each component adds to its matching
finite talent, and the screen shows all four current and next values separately. Its new-site XP bonus
adds to Field Survey before one fractional-remainder calculation; repeated sites pay nothing. The
mastery keeps its existing movement ceiling and matches the other talents' finite ceilings. It does
not increase charting or discovery skill XP or the ordinary every-sixteen-chunks travel award.

Measured Strike uses at least 90% attack charge, captured before vanilla consumes the swing. Longshot
measures three-dimensional distance from the recorded projectile launch position to the target. All
applicable **new** outgoing damage talents add into one bonus before application; they do not multiply
one another. Existing weapon progression and the original Marksmanship rank bonus retain their own rules.
Marksmanship practice and damage talents apply to bow/crossbow arrows and flintlock shots. Crossbow
fireworks follow the general Combat rules; they grant no Marksmanship practice or Marksmanship damage bonus.
Native shields, armor, invulnerability, cancellations, and other defenses continue through the normal
Minecraft damage pipeline.

Steady Guard, Battle Guard, Sword Guard and Battle Endurance add into the same reduction, capped at 50% before native
armor and enchantment processing. Their current finite ranks total 40% when all three are active.
Plated Poise and Bulwark Mastery require at least one equipped, unworn Clockwork armor piece; each is
one player bonus rather than one bonus per piece. Careful Maintenance adds to Service Lining's wear
savings. Fractional savings stay on the exact item through save/load, so small hits benefit too.

## Independent mastery choices

The twelve added masteries use the same repeatable price and diminishing-return curve as the original
masteries. Each needs 1,024 lifetime skill XP and all three ranks of its own advanced parent. They do
not require buying the original mastery or another new mastery. Original masteries outside Combat still unlock
with one rank in each advanced branch.

**Mining** adds Prospecting Mastery after Rich Seams, approaching twenty additional percentage points
of mineral-pocket chance. It applies to eligible mining and personal hand-sifting. Streamcraft Mastery,
after Deep Work, approaches twenty percent more materials from paid mesh hand-sifting, including
guaranteed outputs, pockets and stream flecks. Quarry Mastery remains the general reward-quantity path.
The powered refinery does not inherit these player bonuses. All seven reusable mesh tiers can hand-sift
cobblestone, sand, and gravel; each four-block rinse uses that feed and tier's loaded recipe.

**Harvesting** adds Forester's Mastery after Timbercraft, approaching twenty additional percentage
points of timber-find chance. Fieldkeeper's Mastery, after Field Bounty, approaches twenty additional
percentage points for crop, forage, shearing and fishing finds. Woodland Mastery continues to increase
find quantities. These frequency bonuses add to Gleaner and the base chance; they preserve existing
place-break protections, dry-streak protection and one reward roll per tick.

**Building** adds Workshop Mastery after Workshop Reserve, approaching twenty additional percentage
points of crafting and workshop-upgrade dividend chance. Placement dividends keep their existing
frequency. Scaffold Mastery after Scaffolder approaches one additional block of block-interaction reach
while holding a placeable block. Architect's Mastery keeps improving dividend quantities.

**Exploration** adds Cartographer's Mastery after Field Survey, approaching sixty percent more vanilla
XP from previously undiscovered sites. Trailcraft Mastery after River Crossing approaches ten percent
movement speed and fifteen percent swimming speed together. Wayfarer's Mastery continues to improve
all four original exploration benefits together. None increases the skill practice paid by charting or
surveying, and repeated sites pay no new reward.

**Combat** adds Finisher's Mastery after Finishing Blow, approaching fifteen percent additional damage
against hostile monsters at or below thirty-five percent health. Battle Endurance after Second Wind
approaches ten percent hostile-damage reduction inside the existing shared fifty-percent cap.
The third mastery is **Heart Strength**.

### Extra Hearts and Heart Strength

Spend Combat XP on **Extra Hearts** for one whole heart per rank. Each purchase
costs 64 times the new rank. Start with 10 red hearts at 2 HP each. Rank 10
completes the second row at 40 HP. Rank 20 completes the third at 60 HP and
unlocks **Heart Strength**. Neither purchase restores lost health.

Each strength tier costs `128 × tier²` Combat XP and adds 1 HP to each of
the 30 hearts. T1 is cyan at 90 HP and T2 is violet at 120 HP. The HUD shows
the tier number as the colors cycle. The next tier must fit under the game's
health limit, including other modifiers. With default health the last purchase
is T32 at 1,020 HP. Resetting Combat keeps absorption and clamps current HP
to the new maximum.

Existing Veteran's Mastery ranks become up to 20 Extra Hearts ranks. Strength
starts at zero. The unneeded portion of the previous purchase cost returns to
available Combat XP once. Other allocations remain in place.

**Swordsmanship** adds Precision Mastery after Measured Strike, approaching fifteen percent additional
charged sword damage against hostile monsters. Tempo Mastery after Sword Tempo approaches twelve
percent attack speed while holding a sword. Swordmaster's Reach remains the entity-reach investment.
Charged damage requires at least ninety-percent attack charge. These purchases do not turn an Omni-Tool
into a sword or change its training classification.

## Optional reward discoveries through level forty

Mineral Discoveries and Harvest Discoveries each have four finite purchases. Their first rank becomes
available with the original mastery tier: 1,024 lifetime skill XP and one purchased rank in each advanced
branch. Buying a mastery is not required. The four purchases require actual trade levels **5, 15, 25
and 40**, costing **256, 1,024, 2,304 and 4,096 skill XP** respectively. The screen lists every reward,
its level requirement and its remaining introduction/activity condition before purchase.

A successful eligible pocket or harvest find makes one separate twenty-five-percent roll for an extra
reward. That roll chooses equally among the unlocked, introduced types valid for the activity. It adds
to the original reward instead of replacing or diluting it. Existing yield bonuses can increase the
specimen quantity. It awards no additional skill practice.

Mining unlocks a base quantity of two Quartz Chips, then two Luminous Grit, two Lapis Concentrate and
two Tin Fines. Each also requires its existing acquisition fact: first obtaining the corresponding
material, with the final type introduced by a Tin Ingot. The extra specimen accompanies ordinary
mineral pockets and hand-sifting pockets; it does not attach to every block drop or every stream fleck.

Harvesting unlocks two Bone Meal for fieldwork or fishing; one Flax Seed for fieldwork after completing
the village growing beds; one Honeycomb from Overworld timber; and one Moss Block from Overworld timber,
fieldwork or fishing. Nether stems and mushroom caps do not supply the Overworld timber discoveries.
Shearing keeps its ordinary find rewards but does not produce the optional cultivation supplies.

Mining and Harvesting retain all forty trade levels. Their old manual reward tables still plateau at
level ten, while the new discovery gates read the full lifetime progression. Practice earned after level
forty still funds purchases. Spending or refunding skill XP never lowers a trade level. Resetting the
skill removes the purchased discovery eligibility and refunds its recorded costs; material introductions
and village completion remain earned facts.

## Fishing and critical technique

A successful eligible player fishing catch now earns **two Harvesting skill XP**. Canceled, empty,
duplicate, creative, spectator and fake-player catches grant none. The event is checked after all
listeners finish so a later cancellation cannot leave practice behind. Native fish, treasure, rod wear
and fishing XP retain their own normal payout.

Fishing can additionally trigger a guarded Harvest find. Its separate small reward is a basic fish or
shore supply such as kelp or clay. It never copies an enchanted treasure's components. Gleaner and
Fieldkeeper improve its find chance; Field Bounty and Woodland Mastery improve its quantity. Optional
Bone Meal and Moss discoveries can accompany an eligible fishing find. Merely casting or reeling an
empty line is not Harvesting practice, and automated output does not train the owner's skill.

Combat's **Critical Instinct** is a separate optional Technique with five finite ranks, adding two
percentage points of critical-hit chance per rank to a maximum of ten percent. It opens with the
original mastery prerequisites and costs 64, 128, 192, 256 and 320 Combat skill XP. A qualifying hostile
melee strike needs at least ninety-percent attack charge. A proc uses Minecraft's ordinary 1.5-times
critical damage and visual path; an existing native or other-mod critical is not multiplied again.
It grants no separate practice award and does not change arrows, flintlock shots or other ranged hits.

## Repeatable progression with diminishing returns

For masteries other than Heart Strength, the total benefit at rank `r` is

`benefit = ceiling × r / (r + 20)`

Each successive rank adds less power while costing more XP. There is no ordinary gameplay rank cap on
mastery. Saved experience and ranks still have finite numeric storage limits; an unrepresentable price
is rejected rather than wrapping into a free or negative purchase.

Gathering masteries improve the material reward from the work:

| Purchased mastery rank | Quarry extra materials | Woodland extra materials | Price of that rank |
| --- | --- | --- | --- |
| 1 | +2.38095% | +1.90476% | 128 XP |
| 5 | +10% | +8% | 3,200 XP |
| 10 | +16.66667% | +13.33333% | 12,800 XP |
| 20 | +25% | +20% | 51,200 XP |
| 50 | +35.71429% | +28.57143% | 320,000 XP |
| 100 | +41.66667% | +33.33333% | 1,280,000 XP |

Wayfarer's Mastery applies the same rank curve to each travel benefit:

| Purchased mastery rank | Movement | Safe fall distance | Swimming | New-site vanilla XP |
| --- | --- | --- | --- | --- |
| 1 | +0.47619% | +0.09524 blocks | +0.71429% | +2.85714% |
| 5 | +2% | +0.4 blocks | +3% | +12% |
| 20 | +5% | +1 block | +7.5% | +30% |

The screen shows current and next benefits, the next price, and why a locked node cannot be bought.
Small repeatable increments are also shown separately, so rounding the total does not conceal the gain.

## Combat practice and parallel marksmanship work

Each HP actually lost can earn **2 Defense practice** (4 per heart), up to 16 practice on one hit per
world tick. Health lost to hostile monsters trains you in every mode. On Normal, Expert and Extreme
other sources share an allowance of 24 practice, recovering one point every 100 server ticks by default.
Easy keeps the original rate. See [combat tactics](combat-tactics.md) for the three situational choices,
the shield timing window and a comparison of repeated injuries across modes.

Each usable Clockwork armor piece worn for the hit receives the same whole points as its wearer. Even
a hit that exhausts an armor piece counts. The player keeps fractional practice through a save.
Absorption, prevented damage, lethal overkill and excess above the limits grant no practice.
Creative, spectator and fake players earn none. The 128 and 1,024 lifetime milestones correspond to
32 and 256 hearts of qualifying health loss across encounters. Check `/coppermine defense` for the
active rules and `/coppermine skills defense` for the tree.

A confirmed eligible player hit on a hostile monster earns **4 Combat skill XP**. A qualifying sword or Clockwork Blade hit
also earns **4 Swordsmanship skill XP**. A personal qualifying monster kill adds **8 Combat skill XP**.
Combat and Swordsmanship share a limit of eight credited hits per player per monster, preventing repeated
healing of one captive target from becoming an endless practice source for those two skills. A kill is credited once.

Players, allied/owned creatures, non-hostile animals, creative/spectator actions, and fake players grant
no new combat practice. Canceled or completely blocked damage does not train these skills. A projectile
records its real shooter and applicable talents at launch; switching weapons, buying a talent, or
resetting a tree cannot rewrite an in-flight shot. Loaded projectiles keep their saved launch state.

The Marksmanship tree uses the existing `MarksmanshipSkill` implementation and persisted
`Marksmanship.Marks` ledger for bows, crossbows and the integrated flintlock. Each confirmed projectile
and victim pair earns four skill XP once, with no lifetime per-monster cap. Launch provenance follows
the real shooter and supported projectile. The new mastery choices and melee critical technique leave
Marksmanship talents, pistol progression, fittings, reload payment and belt ammunition behavior unchanged.
The [equipped bench and mastery receipt](evidence/equipped-bench-masteries/README.md) records the source
and selected regressions exercised for this extension.

## Golems and the skill trees

Every golem also has its own copy of the trees. The practice it earns in its own disciplines funds the matching
tree for that golem only. It never funds your trees, and your purchases never change a golem.

| Golem discipline | Funds this tree |
| --- | --- |
| Mining | Mining |
| Woodcutting, Gardening | Harvesting |
| Crafting, Mixing, Pressing, Cutting, Assembly, Smelting, Toolmaking | Building |
| Guarding | Combat |
| Scouting | Exploration |
| Salvage | none |

A golem doesn't choose. As soon as it can afford a rank, it buys the first node in a fixed order. It pays your prices
and follows your caps, lifetime-XP gates and prerequisites. Leftover XP stays available for the next rank, and nothing
is refunded or reset. Golems buy only nodes their work has a real use for:

| Tree | Bought in this order | What it does for a golem |
| --- | --- | --- |
| Mining | Quarry Rhythm, Prospector, Rich Seams, Prospecting Mastery | Quarry Rhythm speeds the companion's [Cobbleforge mining](companion.md#work-assignments). The other three raise the chance and size of its [mineral pockets](companion.md#mineral-pockets), as they do yours. |
| Harvesting | Woodland Rhythm, Gleaner, Field Bounty, Timbercraft, Harvest Discoveries, Woodland Mastery, Fieldkeeper's Mastery, Forester's Mastery | Woodland Rhythm speeds the Artisan Golem's log stripping. It is axe work only, so it doesn't speed gardening. The rest change a Gardener Golem's [harvest finds](garden.md#gardener-golem) as they change yours. An Artisan buys them too, but has no harvests for them to act on. |
| Building | Workshop Insight, Workshop Reserve, Workshop Mastery | A golem's crafts roll the bench dividend yours roll at a Project Table; these raise its chance and size. See [golem bench dividends](#golem-bench-dividends). |
| Combat | Battle Guard, Monster Slayer, Finishing Blow | The companion takes less damage from hostile monsters, and its strikes hit them harder, more so at 35% health or less |
| Exploration | Trail Stride | Faster companion movement |

Every other node stays player-only, because golem work has no use for it: Builder's Eye and Scaffolder (placement and
reach), Deep Work (underwater mining) and the rest. A golem never buys Deep Work, so it never unlocks Quarry Mastery or
Mineral Discoveries, which need it. It never buys Scaffolder, so it never unlocks Architect's Mastery either. For a station golem, the goggle tooltip (while crouching) and the worker details on
its station screen list each tree with its earned, spent and available XP, the ranks bought, and what it will buy next.
For the companion, hover over the skills line in its controls to see its node ranks. A golem keeps its bought ranks when saved or packed. Golems from saves made before the trees
buy ranks with their earlier practice when they load. When workers combine their practice, the trees are bought again
from the combined XP, so two donors' ranks are never simply added together.
[GolemTalentGameTests](../coppermine/src/testmod/java/dev/zythis/coppermine/GolemTalentGameTests.java) covers the order,
gates and leftovers, persistence, migration and inheritance, and the effect on real companion work. It also checks
the pocket and harvest-find nodes' order, values and summary lines, the seeded find rates against the player's formulas,
Rich Seams' and Field Bounty's yields, and Harvest Discoveries' share of field finds.

### Golem bench dividends

A golem's craft rolls the bench dividend your own craft at a Project Table rolls (#259):

- **The same crafts.** Crafting-table recipes, mechanical crafting at a refinery's grid, and integration plans count, both for a finished batch and for an intermediate the golem prepares. As for you, single-item unpacking (a log into planks) and reversible packing (nine ingots into a block) don't count. Processing, smelting, stripping and assembly don't pay you dividends, so they don't pay golems either.
- **The same odds.** The golem's Building practice sets its rank, from 1 in 11 at first to 1 in 2 at the top, with a first dividend guaranteed within 10 crafts. A whole batch rolls once, as your shift-click batch does.
- **The same table.** Shafts, cogwheels, torches, andesite and alloy at first; sheets, casings, pipes, belts, gearboxes and Barrel Drawers as its rank rises.
- **Its own talents.** It buys Workshop Insight, Workshop Reserve and Workshop Mastery with its own Building practice.
- **Where the gift goes.** It lands in the workstation's drawer, or storage in reach when the drawer is full. A gift with no room is held as yours is: its next craft's roll is a sure find.

A golem earns no Minecraft XP from dividends. Its Building practice comes from all its Building disciplines, including mixing and pressing, so its rank can rise faster than yours would from the same crafts. The server setting `golems.craftDividends`, in the world's `serverconfig/coppermine-server.toml`, turns golem dividends off. The owner [accepted these reward rules](https://github.com/zekenaulty/Coppermine/issues/259#issuecomment-7858024956).

### Player rewards golems don't earn

A golem earns a material reward only for work it actually does that would earn you the same reward (#259). Here is
every player reward, and whether golems earn it:

| Player reward | Golems | Why |
| --- | --- | --- |
| Mineral pockets from pickaxe strokes | Companion Cobbleforge strokes | See [mineral pockets](companion.md#mineral-pockets) |
| Ore samples from mining ore | None | No golem mines ore; the Cobbleforge makes stone |
| Mineral discoveries (specimens) | None | They need Deep Work, an underwater-mining node a golem never buys |
| Hand-sifting: its materials, stream flecks, pockets and Streamcraft Mastery | None | No golem hand-sifts. Refinery and quarry sifting is machine work, which pays only its recipe, to you as well |
| Crop, forage and timber finds from garden pots | Gardener Golem pot harvests with an Omni-Tool, tree pots included | See [harvest finds](garden.md#gardener-golem) |
| Flax seeds as a harvest discovery | None | They need their owner's garden introduction |
| Timber finds from felling trees in the world | None | No golem fells trees. The Artisan's woodcutting strips logs, which earns you no find either |
| Shearing and fishing finds | None | No golem shears or fishes |
| Crafting dividends | Golem crafts | See [golem bench dividends](#golem-bench-dividends) |
| Placement dividends (Builder's Eye) | None | Golems don't place blocks |
| Workshop upgrade dividends (fitting a Project Table, Cobble Crucible, Integrated Kiln or refinery module) | None | Golems don't fit upgrades |
| Hand-crank practice | None | [Companions can turn Hand Cranks](companion.md#hand-crank-work). Only your own turns train Building. Neither earns dividends. |
| Milestone dividends | None | Golems earn no advancements |
| Village commissions and job rewards | None | A village pays the player who did the job |
| Minecraft XP from pockets, finds and dividends | None | A golem's practice is its own skill XP; it never earns Minecraft XP |

Work that pays you nothing pays a golem nothing too: Toolmaking repairs and upgrades, mixing, pressing, cutting,
smelting, assembly, a companion's guarding, scouting and item pickup, and a Gardener's planting, watering, bone meal and compost.
That work still earns the golem practice, and all of it except item pickup funds one of its trees. Combat and Exploration have no material rewards, for you or a
golem.

## Design research

These are design influences, not a claim that Coppermine duplicates another game's balance:

- Blizzard's [Diablo II basic skill guide](https://classic.battle.net/diablo2exp/skills/basics.shtml)
  documents explicit prerequisite arrows, level gates, and finite direct investment. Coppermine adopts
  readable paths and purchased-rank prerequisites, with its own prices and passive effects.
- Blizzard's [Dragonflight talent preview](https://news.blizzard.com/en-us/article/23797209/world-of-warcraft-dragonflight-talent-preview)
  explains how visible dependency trees communicate meaningful choices and deeper specialization.
  Its [talent interface guide](https://news.blizzard.com/en-us/article/23865972/let-your-new-talents-shine-in-dragonflight)
  informed explicit rank/cost feedback and coherent refunds.
- Blizzard's [Diablo III Paragon 2.0 notes](https://news.blizzard.com/en-us/article/12671560/patch-2-0-1-now-live)
  provide an example of a continuing progression layer. Coppermine uses repeatable terminal talents
  within the same small tree, with bounded power, rather than adding a Paragon board.
- [Pufferfish's Skills creator documentation](https://puffish.net/skillsmod/docs/creators/tutorials/creating-skill-trees)
  separates node definitions, connections, XP sources, and rewards. [Project MMO's perk documentation](https://github.com/Caltinor/Project-MMO-2.0/blob/main/wiki/docs/core/perks.mdx)
  shows event- and condition-based passive effects. Coppermine follows that separation inside its existing
  mod; neither mod becomes a new dependency.

The initial numbers are design choices for playtesting. Automated fixtures and native UI checks establish
the tested behavior; they do not establish long-term survival pacing or a universally optimal build.
See the [validation receipt](evidence/skill-trees/README.md) for the actual source, commands and limits.

See the [five-branch client check](evidence/376-skills/README.md) for compact layouts, purchases and a save/reopen check.
