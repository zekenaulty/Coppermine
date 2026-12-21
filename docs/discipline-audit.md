# Practice discipline audit for #376

The eight player disciplines have **62 choices**. Available skill XP equals lifetime practice minus recorded investment in that discipline. Resetting a discipline refunds that investment and keeps lifetime rank. General spends Minecraft XP separately. Golems and equipment keep independent practice.

## What an additional rank buys

In [SkillTrees](../coppermine/src/main/java/dev/zythis/coppermine/SkillTrees.java), `n` is the rank being purchased. The last column shows the total spent to buy rank 1 and its cheapest prerequisites. A lifetime gate also applies even when the price is lower.

| Purchase | Price of rank n | Gate | First investment including parents |
| --- | ---: | --- | ---: |
| Root, 5 ranks | 24n | None | 24 |
| Advanced, 3 ranks | 64n | 128 lifetime and matching root 2 | 136 |
| One-rank technique | 64 | Same gate as advanced | 136 |
| Cartridge Care, 5 ranks | 64n | 128 lifetime and Ballistics 2 | 136 |
| Primary mastery except Heart Strength | 128n² | 1,024 lifetime and both advanced talents 1 | 400 |
| Specialist mastery | 128n² | 1,024 lifetime and its own advanced talent 3 | 584 |
| Critical Instinct, 5 ranks | 64n | 1,024 lifetime and both advanced talents 1 | 336 |
| Discoveries, 4 ranks | 256n² | Both advanced talents 1 and trade ranks 5, 15, 25, 40 | 528 |
| Extra Hearts, 20 ranks | 64n | None | 64 |
| Heart Strength, up to 32 ranks | 128n² | All 20 Extra Hearts and room under the health limit | 13,568 |

- **128 earned falls eight short** of an advanced talent. Both roots at rank 2 cost 144. Adding both advanced talents at rank 1 costs another 128. At 1,024 earned, that route plus two primary mastery ranks costs **912**. Maxing all four foundations costs **1,488**.
- Each repeatable mastery grants the listed ceiling times `n/(n+20)`. The next gain from rank `n−1` is `20 / ((n+19)(n+20))` of the ceiling. Ranks 1, 5, 10 and 20 give 4.76%, 20%, 33.33% and 50% of it for cumulative spends of 128, 7,040, 49,280 and 367,360. Heart Strength uses its own linear HP gain.
- [TradeRanks](../coppermine/src/main/java/dev/zythis/coppermine/TradeRanks.java) sets ranks 1, 2, 3, 4, 5, 10, 15, 25 and 40 at 0, 32, 128, 384, 1,024, 24,576, 62,000, 212,000 and 624,500 lifetime XP. Mining, Harvesting, Building, Combat, Swordsmanship and Defense use these ranks. Exploration and Marksmanship have their own scales. The three trades' base find odds stop improving at 10. Their commission bonus reaches 30% at 40, rounded down per award.

## Inventory and breakpoints

Read each arrow as root → advanced. Branch values are **per rank**. Mastery values are **ceilings**. Examples assume maxed relevant foundations and rank 5 in the applicable masteries.

Percentage points (pp) add directly to probability. [PassiveSkillEffects](../coppermine/src/main/java/dev/zythis/coppermine/PassiveSkillEffects.java) combines material bonuses before one fractional rounding roll per stack, capped at +100%. Find percentages below precede dry-streak guarantees and assume an eligible action. Batches can earn practice for several blocks while sharing a single bonus roll per discipline per tick.

### Mining · 8 choices

- Quarry Rhythm +5% pick speed → Deep Work +10 pp underwater speed. Prospector +2 pp pocket chance → Rich Seams +10% pocket yield.
- Quarry Mastery +50% pocket and personal mesh yield. Deep Work opens Streamcraft +20% personal mesh yield. Rich Seams opens Prospecting +20 pp pocket chance. At trade 10, a 20% base pocket becomes **34%**. A regular pocket gains 40% materials, a hand-sift pocket 44%, and ordinary paid hand-sift output 14%.
- Stone or Cobbleforge pays 1 base mark, natural ore 3 and a paid four-feed sift 2. A usable Omni-Tool with an equipped drawer belt adds one mark per four qualifying Mining or Harvesting marks. Mineral Discoveries costs 256, 1,024, 2,304 and 4,096. The eligible pool adds quartz chips, luminous grit, lapis concentrate and tin fines after material introduction. [Focus](field-talents.md) gives a selected active type weight 2, 3 or 4 at 15, 25 or 40 within the same 25% specimen roll.
- [MiningPockets](../coppermine/src/main/java/dev/zythis/coppermine/MiningPockets.java) separates classic Easy rewards from tuned supplies. Default Normal opens raw metals, minerals, gold and diamonds at 4/6/7/11. Expert uses 5/7/9/15 plus [proof](mining-proof.md) for gold and diamonds. Extreme disables those random tiers. Tuned rare draws stay single. Hand panning has no diamond draw. Tuned workers use the lower of operator and worker rank and need proof for gold fines and coal dust in place of nuggets and diamonds. Actual ore samples and paid recipe outputs follow their own paths.

### Harvesting · 9 choices

- Woodland Rhythm +5% axe speed → Timbercraft +20% timber finds. Gleaner +2 pp find chance → Field Bounty +20% other finds. Woodland Mastery +40% yield stacks with the applicable branch. Timbercraft opens Forester and Field Bounty opens Fieldkeeper, each +20 pp on its category. At trade 10, a 25% base becomes **39%**, with 68% extra materials per regular find.
- Ripe crops, timber and successful rod catches pay 2 base marks. Gleaner 2 opens Second Sowing after **68 ripe crops** without bonuses. Opt in to spend one matching drop per successful replant. Harvest Discoveries shares Mining's prices and 25% roll, with bone meal, garden-gated flax, honeycomb and moss limited by activity. Shearing earns no discovery.

### Building & Crafting · 7 choices

- Workshop Insight +2 pp craft or upgrade dividend chance → Workshop Reserve +10% craft or upgrade yield. Builder's Eye +2 pp placement chance → Scaffolder +0.2 blocks of reach with a block in either hand. Architect's Mastery +30% dividend yield. Workshop Reserve opens Workshop Mastery +20 pp craft chance. Scaffolder opens Scaffold Mastery +1 block.
- Ordinary eligible crafts pay 1 mark, mechanisms 3. The Project Table adds 1 to ordinary crafts, or 2 when pinned. Integration pays 7 or 8 total. A successful crank earns 1 mark per second at most. At trade 10, crafting chances reach **39% ordinary / 64% table** in the example. Placement stays at 35% with Builder's Eye alone. [Matching reserve returns](building-balance.md) cap at 50/35/25/25 per 100 net placements from Easy through Extreme. Shaping a single architectural material and turning a crank grant practice only.

### Exploration · 8 choices

- Trail Stride +2% movement → River Crossing +5% swim speed. Sure Footing +0.4 safe fall blocks → Field Survey +20% new-site Minecraft XP. Wayfarer approaches +10% movement, +15% swim, +2 safe blocks and +60% site XP. River Crossing opens Trailcraft +10% movement and +15% swim. Field Survey opens Cartographer +60% site XP.
- New chunks pay 4 practice, new sites 16. Titles change at 32, 128, 384 and 1,024 chunks. Trail Stride 2 opens Survey Bearing at **34 chunks** or 30 plus a site. Revisits update the bearing without XP. The example adds 14% movement, 21% swimming, 2.4 safe blocks and 84% site XP. Site rewards average 14.72 Minecraft XP from base 8 or 18.4 with the lens, carrying fractions forward.

### Monster Fighting · 10 choices

- Monster Slayer +3% hostile damage → Finishing Blow +5% at ≤35% target HP. Battle Guard −3% hostile damage → Second Wind +0.5 HP on a personal hostile kill, once per five seconds. Finishing Blow opens Finisher +15% under the same condition. Second Wind opens Battle Endurance −10% hostile damage.
- Confirmed hits pay 4 marks, up to eight per monster per attacker, plus 8 per confirmed kill. Battle Guard 2 opens Watch Your Flanks. Taking hostile damage warns you of three or more visible attackers targeting you within eight blocks, with a five-second cooldown. Critical Instinct adds 2 pp per rank for a normal 1.5× critical at ≥90% melee charge. Existing criticals cannot double.
- [Extra Hearts and Heart Strength](../coppermine/src/main/java/dev/zythis/coppermine/HeartProgress.java) raise base capacity from 20 to 60 HP for 13,440 marks. The next **128** adds 30 HP. Buying never heals. The theoretical ceiling is 1,020 HP for 1,477,760 marks before other modifiers.

### Swordsmanship · 8 choices

- Tempered Edge +3% hostile melee damage → Measured Strike +5% at ≥90% charge. Sword Guard −3% hostile damage → Sword Tempo +4% attack speed. Swordmaster's Reach +0.5 blocks of entity reach. Measured Strike opens Precision +15% charged damage. Sword Tempo opens Tempo Mastery +12% speed.
- A qualifying main-hand sword or Clockwork Blade Omni-Tool earns 4 per confirmed hit alongside Combat. Sword Guard 2 opens Riposte at **34 hits**. Fully block hostile melee, then land a charged strike against that attacker within 30 ticks for extra knockback. With both damage branches and rank 5 Precision and Finisher, a charged strike gains 48% above the finishing threshold or 66% at or below it. [CombatSkills](../coppermine/src/main/java/dev/zythis/coppermine/CombatSkills.java) caps additive offensive talents at +100%.

### Marksmanship · 6 choices

- Ballistics +3% hostile projectile damage → Longshot +6% from ≥12 blocks. Skirmisher +2% movement with a ranged weapon in either hand → Opening Shot +6% against ≥90% HP. Marksman's Mastery +10% projectile damage. Skirmisher adds to Exploration movement. Offensive bonuses are captured at launch.
- Confirmed hostile bow, crossbow or flintlock hits earn 4 per distinct projectile/target pair. Lifetime rank `r` requires `32r²` marks and multiplies damage by `1+0.01r`, up to rank 10 at **800 hits**. A long opening hit with Monster Slayer 5 and the example build deals `1.10 × 1.68 = 1.848×` before mitigation. Ballistics 2 opens Cartridge Care. Each rank adds 5 pp to recover a paid cartridge on firing. Max costs 1,032 including the parent and saves 25 per 100 on average, once per round regardless of pellets. Arrows and solar charge are excluded.

### Defense · 6 choices

- Steady Guard −2% hostile damage → Plated Poise +0.5 armor. Bracing +4 pp knockback resistance → Careful Maintenance −5% Clockwork wear. Bulwark Mastery +2 toughness. Armor and toughness need usable Clockwork armor. Three Service Linings plus full maintenance save 45% wear on that item, within a 75% cap.
- Actual health loss earns 2 per HP, carrying fractions, up to 16 once per tick. Where enabled, non-hostile injuries share a replenishing allowance of 24 practice. Bracing 2 opens Deflection at **68 credited HP lost**. A [hostile hit blocked on shield-use ticks 5–14](../coppermine/src/main/java/dev/zythis/coppermine/CombatTactics.java) saves shield wear. Steady Guard, Battle Guard, Sword Guard and Battle Endurance add to **42%** reduction in the example while holding a sword, capped at 50% before native mitigation.

## Questions for playtesting

1. Compare time to 136 and 1,024 practice across fresh islands. Record commissions, Omni-Tool use, hazard allowance and combat hits separately. They change the apparent speed of each tree.
2. Check the 60→90 HP jump against fights just before and after the first Heart Strength tier. The first tier costs only 1/10 of the final Extra Heart.
3. Track actual use of late discoveries and resets. At the instant trade rank 40 opens, 624,500 earned can fund at most rank 23 in one mastery, about 53.5% of its ceiling. Compare this investment with spreading points across several early ranks before adjusting prices.
