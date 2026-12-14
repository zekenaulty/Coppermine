# Passive skill trees

Copperline's earned skill experience now funds permanent passive choices. Open **Skill Trees** with **K**
(rebindable under Copperline Progression), the **Skills** button above the ordinary inventory, or
`/copperline skills`. Select a discipline, select a talent, then choose **Learn**. Selecting a node alone
never spends anything. The visible arrows show which purchased ranks unlock the next row.

There are eight trees with five talents apiece. Building and crafting remain one shared discipline,
as they were before this change. All 40 talents are passive; none adds an ability hotbar or a new machine.

## Experience you keep and experience you spend

Each discipline shows lifetime **earned** skill XP, **invested** skill XP, and **available** skill XP.
Available equals earned minus invested. Spending never lowers your existing skill rank, takes away
an earned drawing, or changes the vanilla XP used by Ada's shop and enchanting. Existing saves can
immediately invest all their previously earned, unallocated practice.

Mining, Harvesting, Building, Combat, Swordsmanship, Marksmanship, and Defense use their own persisted `Marks`
totals. Exploration derives its earned budget from **four skill XP per different charted chunk** plus
**sixteen per discovered site**. Visiting the same atlas location again does not mint another award.
Golem experience and the experience inside individual equipment remain separate. Spending Defense XP
never removes the experience, visual stage, or fitting slots of your armor.

**Reset tree** asks for a second click, refunds the recorded investment in that tree, and removes all
of its purchased talents together. It preserves other trees and all earned progression. Resetting or
repurchasing maximum-health talents never heals the player. Refunds are free during this initial
playtesting period; there is no consumable respec item.

## Paths and prices

Every tree has two independent roots, one advanced talent below each root, and a repeatable mastery.

```mermaid
flowchart TD
    A["Left root · 5 ranks"] -->|"Buy rank 2"| C["Left advanced · 3 ranks"]
    B["Right root · 5 ranks"] -->|"Buy rank 2"| D["Right advanced · 3 ranks"]
    C -->|"Buy rank 1"| E["Repeatable mastery"]
    D -->|"Buy rank 1"| E
```

| Talent | Additional requirement | Cost for the next rank |
| --- | --- | --- |
| Either root | Enough available XP in this discipline | `24 × next rank`: 24, 48, 72, 96, 120 |
| An advanced talent | 128 lifetime XP and rank 2 in its own parent | `64 × next rank`: 64, 128, 192 |
| Mastery | 1,024 lifetime XP and rank 1 in **both** advanced talents | `128 × next rank²`: 128, 512, 1,152, 2,048, … |

Lifetime thresholds use earned experience, not your current wallet. A player can develop one path first;
mastery asks them to branch out. The minimum prerequisite investment for mastery is 272 XP, and its first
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
| **Mining** | **Quarry Rhythm:** +5% pick mining speed per rank → **Deep Work:** +10 percentage points to underwater mining speed per rank | **Prospector:** +2 percentage points to mineral-pocket chance per rank → **Rich Seams:** +10% pocket materials per rank | **Quarry Mastery:** approaches another +20% pick mining speed |
| **Harvesting** | **Woodland Rhythm:** +5% axe breaking speed per rank → **Timbercraft:** +20% materials from timber finds per rank | **Gleaner:** +2 percentage points to harvest-find chance per rank → **Field Bounty:** +20% materials from crop, forage and shearing finds per rank | **Woodland Mastery:** approaches another +20% axe breaking speed |
| **Building & Crafting** | **Workshop Insight:** +2 percentage points to crafting/upgrade dividend chance per rank → **Workshop Reserve:** +10% crafting/upgrade dividend materials per rank | **Builder's Eye:** +2 percentage points to placement dividend chance per rank → **Scaffolder:** +0.2 blocks of block reach per rank while holding a placeable block in either hand | **Architect's Mastery:** approaches +30% materials from all building/crafting dividends |
| **Exploration** | **Trail Stride:** +2% movement speed per rank → **River Crossing:** +5% swimming speed per rank | **Sure Footing:** +0.4 blocks of safe fall distance per rank → **Field Survey:** +20% vanilla XP for a newly surveyed site per rank | **Wayfarer's Mastery:** approaches another +10% movement speed |
| **Combat** | **Monster Slayer:** +3% damage against hostile monsters per rank → **Finishing Blow:** +5% damage per rank against monsters at or below 35% health | **Battle Guard:** 3% less damage from hostile monsters per rank → **Second Wind:** restore 0.5 health per rank after a personal monster kill, at most once per five seconds | **Veteran's Mastery:** approaches +4 maximum health; buying it never restores health |
| **Swordsmanship** | **Tempered Edge:** +3% sword melee damage against monsters per rank → **Measured Strike:** +5% damage per rank on a charged sword strike | **Sword Guard:** 3% less hostile damage per rank while holding a sword in the main hand → **Sword Tempo:** +4% attack speed per rank while holding a sword in the main hand | **Swordmaster's Reach:** approaches +0.5 blocks of entity reach while holding a sword in the main hand |
| **Marksmanship** | **Ballistics:** +3% damage per rank against monsters from bow/crossbow arrows and flintlock shots → **Longshot:** +6% damage per rank when the target is at least 12 blocks from the launch position | **Skirmisher:** +2% movement speed per rank while holding a bow, crossbow or flintlock in either hand → **Opening Shot:** +6% damage per rank against monsters at or above 90% health | **Marksman's Mastery:** approaches another +10% damage against monsters from bow/crossbow arrows and flintlock shots |
| **Defense** | **Steady Guard:** 2% less hostile damage per rank → **Plated Poise:** +0.5 armor per rank while wearing usable Clockwork armor | **Bracing:** +4 percentage points of knockback resistance per rank → **Careful Maintenance:** 5% less wear on Clockwork armor and accessories per rank | **Bulwark Mastery:** approaches +2 toughness while wearing usable Clockwork armor |

Roots have five ranks and advanced talents three. Sword training and sword-specific benefits require a
weapon in the normal sword item tag held in the main hand. The Omni-Tool chooses mining and woodcutting from the actual block;
it does not receive both gathering bonuses at once and is not treated as a sword. Combat applies to its
qualifying monster attacks. Deep Work preserves Aqua Affinity and other native underwater effects.

Measured Strike uses at least 90% attack charge, captured before vanilla consumes the swing. Longshot
measures three-dimensional distance from the recorded projectile launch position to the target. All
applicable **new** outgoing damage talents add into one bonus before application; they do not multiply
one another. Existing weapon progression and the original Marksmanship rank bonus retain their own rules.
Marksmanship practice and damage talents apply to bow/crossbow arrows and flintlock shots. Crossbow
fireworks follow the general Combat rules; they grant no Marksmanship practice or Marksmanship damage bonus.
Native shields, armor, invulnerability, cancellations, and other defenses continue through the normal
Minecraft damage pipeline.

Steady Guard, Battle Guard, and Sword Guard add into the same reduction, capped at 50% before native
armor and enchantment processing. Their current finite ranks total 40% when all three are active.
Plated Poise and Bulwark Mastery require at least one equipped, unworn Clockwork armor piece; each is
one player bonus rather than one bonus per piece. Careful Maintenance adds to Service Lining's wear
savings. Fractional savings stay on the exact item through save/load, so small hits benefit too.

## Repeatable progression with diminishing returns

For mastery rank `r`, the total benefit is:

`benefit = ceiling × r / (r + 20)`

Each successive rank adds less power while costing more XP. There is no ordinary gameplay rank cap on
mastery. Saved experience and ranks still have finite numeric storage limits; an unrepresentable price
is rejected rather than wrapping into a free or negative purchase.

For the +20% gathering-speed mastery:

| Purchased mastery rank | Total extra speed | Price of that rank |
| --- | --- | --- |
| 1 | +0.95238% | 128 XP |
| 5 | +4% | 3,200 XP |
| 10 | +6.66667% | 12,800 XP |
| 20 | +10% | 51,200 XP |
| 50 | +14.28571% | 320,000 XP |
| 100 | +16.66667% | 1,280,000 XP |

The screen shows current and next benefits, the next price, and why a locked node cannot be bought.
Small repeatable increments are also shown separately, so rounding the total does not conceal the gain.

## Combat practice and parallel marksmanship work

A hostile hit that actually removes player health awards `ceil(health damage)` Defense XP, capped at
eight per tick. The player receives one award; each usable Clockwork armor piece worn for that hit
receives the same amount in its own protection ledger. A hit that wears out the armor still trains
that piece, but gaining a rank does not repair worn equipment. Blocked, canceled, fully absorbed,
environmental, allied, creative, spectator, and fake-player damage grants no Defense XP. Use
`/copperline defense` for the practice summary or `/copperline skills defense` for its tree.

A confirmed eligible player hit on a hostile monster earns **4 Combat skill XP**. A genuine sword hit
also earns **4 Swordsmanship skill XP**. A personal qualifying monster kill adds **8 Combat skill XP**.
Combat and Swordsmanship share a limit of eight credited hits per player per monster, preventing repeated
healing of one captive target from becoming an endless practice source for those two skills. A kill is credited once.

Players, allied/owned creatures, non-hostile animals, creative/spectator actions, and fake players grant
no new combat practice. Canceled or completely blocked damage does not train these skills. A projectile
records its real shooter and applicable talents at launch; switching weapons, buying a talent, or
resetting a tree cannot rewrite an in-flight shot. Loaded projectiles keep their saved launch state.

The Marksmanship tree reuses the **same `MarksmanshipSkill` implementation and `Marksmanship.Marks` ledger**
from the parallel bow/crossbow/flintlock work. Marksmanship keeps its existing practice rules: each confirmed
projectile-victim pair earns 4 skill XP once, with no lifetime per-monster cap. The shared player-skill portion lands here so bows and
crossbows can earn and spend skill XP immediately. This change does not introduce a second ranged practice system. Its compatibility boundary recognizes
the flintlock's exact registered projectile type and persisted training-shot provenance, so the skill-tree
module can compile before the pistol branch lands. The release evidence records which combined source was
actually exercised. Weapon-specific pistol ranks, fittings, reload payment, and belt ammunition are owned
by that workstream.

## Design research

These are design influences, not a claim that Copperline duplicates another game's balance:

- Blizzard's [Diablo II basic skill guide](https://classic.battle.net/diablo2exp/skills/basics.shtml)
  documents explicit prerequisite arrows, level gates, and finite direct investment. Copperline adopts
  readable paths and purchased-rank prerequisites, with its own prices and passive effects.
- Blizzard's [Dragonflight talent preview](https://news.blizzard.com/en-us/article/23797209/world-of-warcraft-dragonflight-talent-preview)
  explains how visible dependency trees communicate meaningful choices and deeper specialization.
  Its [talent interface guide](https://news.blizzard.com/en-us/article/23865972/let-your-new-talents-shine-in-dragonflight)
  informed explicit rank/cost feedback and coherent refunds.
- Blizzard's [Diablo III Paragon 2.0 notes](https://news.blizzard.com/en-us/article/12671560/patch-2-0-1-now-live)
  provide an example of a continuing progression layer. Copperline uses repeatable terminal talents
  within the same small tree, with bounded power, rather than adding a Paragon board.
- [Pufferfish's Skills creator documentation](https://puffish.net/skillsmod/docs/creators/tutorials/creating-skill-trees)
  separates node definitions, connections, XP sources, and rewards. [Project MMO's perk documentation](https://github.com/Caltinor/Project-MMO-2.0/blob/main/wiki/docs/core/perks.mdx)
  shows event- and condition-based passive effects. Copperline follows that separation inside its existing
  mod; neither mod becomes a new dependency.

The initial numbers are design choices for playtesting. Automated fixtures and native UI checks establish
the tested behavior; they do not establish long-term survival pacing or a universally optimal build.
See the [validation receipt](evidence/skill-trees/README.md) for the actual source, commands and limits.
