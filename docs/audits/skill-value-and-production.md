# Skill value and production: findings for #896 and #897

Research by Claude for Zeke, 2026-12-31. Measured against `916379af26a72663e2d75df107cd1c05841b2e15` (main that day). No gameplay, balance or configuration was changed.

- [Issue #896](https://github.com/zekenaulty/Coppermine/issues/896): what skill purchases really do
- [Issue #897](https://github.com/zekenaulty/Coppermine/issues/897): how skills and companions drive metal production
- Model: [`scripts/skill_value_model.py`](../../scripts/skill_value_model.py). Every table: [`model.md`](../evidence/skill-value-896-897/model.md). Live results: [`live.json`](../evidence/skill-value-896-897/live.json)

**How to read the evidence.** *Measured* means observed in a disposable single-player client running this revision. *Calculated* means worked out from source by the model. *Assumed* is stated where used. File names below are in `coppermine/src/main/java/dev/zythis/coppermine/`.

## Summary

1. **Your reach purchase was real but too small to see.** The first Scaffolder rank reaches no new block from the centre of a block. The second does. A Scaffold Mastery rank costs 128 XP times the rank squared, and past rank 10 each adds about 0.02 block or less. The General tree has no reach perk at all; both reach purchases are in Building.
2. **Many small bonuses vanish in rounding.** With an iron pickaxe, Quarry Rhythm ranks 1, 2 and 4 change nothing (measured). The skill screen shows the percentage, never the rank at which something changes.
3. **Companion growth is as steep as you felt.** On Normal, one companion that always has room finds about 21 copper in an hour when new, 276 at an early workshop and 2,039 when advanced: about 100 times more. Faster cuts, more finds, bigger finds and the raw-metal unlock multiply each other.
4. **Cargo is the hidden brake.** A new companion with its nine cargo slots stopped after 90 to 159 cuts, about two to three and a half minutes (measured, seven runs). Linking a Project Table with room removes the brake. That one link matters more to unattended output than any early skill.
5. **Your neglected equipment is a real sink, but a one-time one.** Bringing all seven items to 99% of what copper and iron can give costs 713 copper and 730 iron today, or 945 and 922 if #899 lands. That is about 2.0 or 2.5 hours for one powered-workshop companion on Normal.
6. **The XP shop outproduces the forge.** On Normal a copper ingot costs 6 XP once you have held one. Active mining at rank 4 earns about 216 XP a minute, enough for 36 ingots, against about 5 copper found. Any plan that only lowers finds leaves this open.
7. **One combination needs a limit.** Efficiency V, Haste II and either Quarry Rhythm 5 on a netherite pickaxe or a strong Omni-Tool breaks the Cobbleforge every tick: 1,200 cuts a minute (measured) instead of 171.

**Recommendation:** leave the opening and the default production numbers alone for now. First fix what purchases show, the reach steps, the instant-break case and endless metal payments. If abundance still bothers you after investing in equipment, add one per-difficulty control, `companionGrowthPercent`, and trial it on Expert and Extreme only.

## 1. Where your observations hold, and where they don't

| You said | Finding |
|---|---|
| Getting copper for the first repair is hard | **Partly.** The starter tool lasts 179 cuts, about 2.6 minutes of steady work. A full repair at the Project Table takes 2 copper, and only 58% of runs have that by then. At the crafting grid it takes 4, a median of 4.7 minutes. But one copper ingot unlocks Ada's copper at 6 XP, and those 179 cuts earn about 275 XP. The difficulty relies on a player not noticing the shop. |
| Resources became extraordinarily abundant | **Yes, once cargo has somewhere to go.** |
| Unspent equipment upgrades may explain it | **For a few hours.** They're finite, and repairs afterwards are small. |
| Fractional reach may never be noticeable | **Yes for Scaffolder 1 standing centred and for most Scaffold Mastery ranks. No for Scaffolder 2 and 3,** which are good purchases. |
| A golem on the forge gave about two kiln loads of compressed raw metal | **Not verified.** An unlined Integrated Kiln has 32 slots per bay. Two loads could mean 64 raw blocks (576 raw) or 64 full stacks (36,864 raw). The first is one to two hours of a powered-workshop companion. The second is far beyond one companion in that period. I need the item, tier and count. |

## 2. Reach (#896's example)

`PassiveSkillEffects.refresh` adds both purchases to vanilla block reach (4.5) while either hand holds a placeable block. Nothing rounds or caps the value. The client picks the target from your eye, 1.62 blocks up, so the useful question is which block faces come inside that distance.

**Measured:** Normal, Survival, flat stone floor, standing at the centre of a block, cobblestone in hand, aiming at the near edge of the top of each floor block. Building XP was staged in the save; each rank was bought on the real skill screen.

| Purchase | Building XP on this node so far | Farthest floor point, calculated | Measured | 4th block ahead | 5th block ahead | 7th-block ceiling |
|---|---|---|---|---|---|---|
| None | 0 | 4.198 | 4.191, taken later with a pickaxe | placed, 1 used | no, 0 used | not tested |
| Scaffolder 1 | 64 | 4.412 | 4.402 | placed | **no** | not tested |
| Scaffolder 2 | 192 | 4.624 | 4.613 | placed | **placed, 1 used** | not tested |
| Scaffolder 3 | 384 | 4.836 | 4.824 | placed | placed | no |
| + Scaffold Mastery 1 | 512 | 4.886 | 4.883 | | | |
| + Scaffold Mastery 8 | 26,496 | 5.136 | 5.129 | | | **placed, 1 used** |

- No case showed a client target that the server refused. Every placed block used exactly one item.
- The bonus was unchanged after saving, quitting and rejoining (5.129).
- **Scaffolder 1 is not useless.** Averaged over where you stand, it gains a block in a straight line 21% of the time, rank 2 43% and rank 3 64%. It just has no reliable moment.
- **The next milestones are far away.** One more ceiling block needs Scaffold Mastery 8. A second extra floor block, standing centred, needs mastery 35, about 1.9 million Building XP.
- Scaffolder also requires Builder's Eye 2 (72 XP) and 128 earned Building XP.

**Separate from placement:** a pickaxe or wrench alone gets no bonus (4.191). A block in the off hand extends *every* block interaction, including mining, to the full bonus (5.129, measured). The tooltip does say "block interaction reach while holding a placeable block in either hand", which is accurate. The Builder's Wand uses its own mode size, so it gains nothing from extra reach on its own.

**To repeat it:** stand at the centre of a block on a flat floor and try to place on the fifth block ahead, aiming at its near edge. It fails with no rank and with Scaffolder 1, and works with Scaffolder 2.

## 3. Every purchase

Discipline trees spend practice XP earned in that discipline, and a reset refunds everything free. General spends Minecraft XP and is permanent. Finite costs: 24 × rank (first row of a tree) or 64 × rank. Open masteries cost 128 × rank² and approach a maximum they never reach: `maximum × rank / (rank + 20)`.

| Mastery rank | This rank | Paid so far | Share of maximum |
|---|---|---|---|
| 1 | 128 | 128 | 4.8% |
| 5 | 3,200 | 7,040 | 20% |
| 10 | 12,800 | 49,280 | 33% |
| 20 | 51,200 | 367,360 | 50% |
| 40 | 204,800 | 2,833,920 | 67% |

At one practice XP per cut, rank 10 is about six hours of forge work and rank 20 about 45. **The best general rule is that no open mastery is worth buying past about rank 5 to 10.**

Verdicts: **Good** (noticeable, fair price), **Stepped** (some ranks do nothing by themselves), **Faint** (works, but hard to notice), **Strong** (unusually powerful). I found no purchase of the 75 that is broken: every one reaches live code. I found none whose text is false either. What's missing is any sign of when a rank starts to matter. "First useful point" is calculated unless marked measured.

### Mining

| Purchase | Ranks, cost | Real effect | First useful point | Verdict |
|---|---|---|---|---|
| Quarry Rhythm | 5, 360 | +5% speed a rank; whole ticks decide | Iron pickaxe: rank 3 (measured). Efficiency V: never | **Stepped** |
| Prospector | 5, 360 | +2 points find chance | Rank 1: 15% more finds at Mining 3. Rank 5: 84% more | **Good**, the best early buy |
| Deep Work | 3, 384 | +10 points of underwater speed over a base of 20 | Rank 1: half again as fast | **Good** underwater |
| Rich Seams | 3, 384 | +10% pocket contents; averages exactly | Rank 1: an extra item about every second pocket | **Good** |
| Mineral Discoveries | 4, 7,680 | Adds selected specimens | Rank 1, at Mining 5. Rank 4 needs Mining 40 | **Good**, but rank 4 is very late |
| Quarry Mastery | open, max +50% | Contents of pockets and hand sifting | Rank 5: +10% | **Good** to rank 5 |
| Prospecting Mastery | open, max +20 points | Find chance | Rank 5: +4 points | **Good** to rank 5, then **Faint** |
| Streamcraft Mastery | open, max +20% | Hand sifting yield only | Rank 5: +4% | **Faint** |

### Harvesting

| Purchase | Ranks, cost | Real effect | First useful point | Verdict |
|---|---|---|---|---|
| Woodland Rhythm | 5, 360 | As Quarry Rhythm, on wood | Iron axe on logs: rank 3 | **Stepped** |
| Gleaner | 5, 360 | +2 points find chance | Rank 1 | **Good** |
| Timbercraft, Field Bounty | 3, 384 each | +20% wood or field gifts | Rank 1 | **Good** |
| Harvest Discoveries | 4, 7,680 | As Mineral Discoveries | Rank 1, at Harvesting 5 | **Good**, late rank 4 |
| Second Sowing | 1, 64 | Technique | On purchase | **Good** |
| Woodland Mastery | open, max +40% | Harvest gifts | Rank 5: +8% | **Good** to rank 5 |
| Forester's, Fieldkeeper's Mastery | open, max +20 points each | Find chance on wood or in the field | Rank 5: +4 points | **Good** to rank 5, then **Faint** |

### Building

| Purchase | Ranks, cost | Real effect | First useful point | Verdict |
|---|---|---|---|---|
| Workshop Insight, Builder's Eye | 5, 360 each | +2 points dividend chance | Rank 1 | **Good** |
| Workshop Reserve | 3, 384 | +10% dividends, not placement returns | Rank 1 | **Good** |
| Scaffolder | 3, 384 | +0.2 block with a block in either hand | Rank 2 (measured) | **Stepped** |
| Scaffold Mastery | open, max +1.0 block | The same reach | Rank 8 for one ceiling block (measured) | **Faint**, the clearest poor purchase |
| Architect's Mastery | open, max +30% | Dividend contents | Rank 5: +6% | **Good** to rank 5 |
| Workshop Mastery | open, max +20 points | Dividend chance when crafting, not placing | Rank 5: +4 points | **Good** to rank 5, then **Faint** |

### Exploration

| Purchase | Ranks, cost | Real effect | First useful point | Verdict |
|---|---|---|---|---|
| Trail Stride | 5, 360 | +2% walking speed | Rank 5: about 2 seconds saved per 100 blocks. Rank 1: half a second | **Faint** early, **Good** at 5 |
| Sure Footing | 5, 360 | +0.4 block safe fall; damage rounds up | Rank 3 saves half a heart on any whole-block fall, rank 5 another. Ranks 1, 2 and 4 save nothing | **Stepped** |
| River Crossing | 3, 384 | +5% water movement | Rank 3 | **Faint** |
| Field Survey | 3, 384 | +20% Minecraft XP from new sites; fractions carry over | Rank 1 | **Good** |
| Survey Bearing | 1, 64 | Technique | On purchase | **Good** |
| Wayfarer's Mastery | open, max +10% speed, 2 blocks fall, 15% swim, 60% survey | Four effects at different scales | Rank 5: +2% speed, +0.4 block fall, +12% survey | **Faint**, except survey XP |
| Cartographer's Mastery | open, max +60% | Minecraft XP from new sites | Rank 1: +2.9% | **Good** to rank 5 |
| Trailcraft Mastery | open, max +10% | Small movement gains | Rank 5: +2% | **Faint** |

### Combat, Sword, Marksman and Defense

Hits to kill are whole numbers, so damage ranks matter only when they save a hit. Figures are before armor and exclude other bonuses, which add together and move these points.

| Purchase | Ranks, cost | Real effect | First useful point | Verdict |
|---|---|---|---|---|
| Monster Slayer, Tempered Edge, Ballistics | 5, 360 each | +3% damage a rank | Iron sword against a zombie: rank 4 (4 hits to 3). Diamond sword or 12-damage shot against 20 health: never alone | **Stepped** |
| Battle Guard, Sword Guard | 5, 360 each | −3% damage taken; all reductions together stop at 50% | Rank 2 or 3 | **Good** |
| Steady Guard, Bracing | 5, 360 each | −2% or −4% damage taken | Rank 3 or 2 | **Good** |
| Skirmisher | 5, 360 | +2% walking speed with a bow or gun in hand | Rank 5 | **Faint** |
| Finishing Blow, Measured Strike | 3, 384 each | +5% | Only when it saves a hit | **Stepped** |
| Longshot, Opening Shot | 3, 384 each | +6% | Only when it saves a hit | **Stepped** |
| Critical Instinct | 5, 960 | +2 points critical chance | Rank 5: one extra critical in ten hits | **Good** |
| Cartridge Care | 5, 960 | +5 points to save a cartridge | Rank 1: one in twenty | Works, but four cartridges cost one iron nugget |
| Second Wind | 3, 384 | +0.5 health a rank, every 5 seconds at most | Rank 2: half a heart | **Faint** at rank 1 |
| Extra Hearts | 20, 13,440 | +1 heart a rank | Rank 1 | **Strong**: ten extra hearts for 3,520 XP |
| Heart Strength | 32, 1,464,320 | Hearts strengthen by tier | Rank 1, after all 20 hearts | Endgame goal |
| Watch Your Flanks, Riposte, Deflection | 1, 64 each | Techniques | On purchase | **Good** |
| Sword Tempo | 3, 384 | +4% attack speed; whole ticks decide | Vanilla sword at full charge: rank 3 | **Stepped** |
| Swordmaster's Reach | open, max +0.5 block | Entity reach with a blade | Rank 5: +0.1 block | **Faint** |
| Precision, Tempo, Finisher's Mastery | open, max +15, 12, 15% | As their trees | Rank 5: +3, 2.4, 3% | **Faint** |
| Marksman's Mastery, Battle Endurance | open, max +10% each | As their trees | Rank 5: +2% | **Faint** |
| Plated Poise | 3, 384 | +0.5 armor, only while wearing usable Clockwork armor | Rank 2: one visible armor point | **Stepped** |
| Careful Maintenance | 3, 384 | −5% wear; exact over time, 75% limit with lining | Rank 1 | **Good** |
| Bulwark Mastery | open, max +2 toughness | Same armor condition | Rank 5: +0.4 | **Faint** |

### General (Minecraft XP, permanent, 9,216 in total)

| Purchase | Cost by rank | Verdict |
|---|---|---|
| Long Breath | 64, 128, 192 | **Good**. All three are required for Water Breathing, which then replaces them |
| Water Breathing | 1,536 | **Good** |
| Clear Water | 128, 256 | **Good** |
| Conditioning | 96, 192, 288 | **Faint**: reduces movement hunger only |
| Gentle Steps | 128 | **Good** |
| Quick Meal | 96, 192, 288 | **Good**: eating takes 10% less time a rank |
| High Step, Trail Meal, Wayback | 1,024 each | **Good**, visible at once |
| Ladder Grip, Trail | 512 each | **Good** |
| Gather | 192, 384, 576 | **Good** |
| Familiar | 384 | **Good** |

General is the best-designed tree here: nearly every purchase changes something you can see. It can also be bought out quickly. Active mining at rank 8 earns all 9,216 XP in about ten minutes.

**Highest-cost poor purchases, worst first:** Scaffold Mastery past 8, Swordmaster's Reach, Trailcraft, Bulwark, Battle Endurance, Marksman's, Tempo, Precision, Finisher's and Streamcraft Mastery at any rank, then every other open mastery past about 5 to 10. Each asks 7,040 XP for its first fifth.

**Companions spend badly too.** After filling their useful talents, mining companions buy Prospecting Mastery for ever (`GolemTalentPolicy`). It costs the player nothing, but it is why a companion never levels off.

## 4. Production

### One hour, one worker, always enough cargo room (calculated)

Copper / iron, with raw metal, ingots and nine nuggets each counted as one. Player figures assume non-stop mining. Companion figures exclude its own repairs.

| Stage | Tool | Normal player | Normal companion | Extreme companion |
|---|---|---|---|---|
| Opening, Mining 1 | Copper Omni-Tool | 35 / 18 | 21 / 11 | 21 / 11 |
| Early workshop, 4 | Copper | 288 / 177 | 276 / 170 | 117 / 58 |
| Powered workshop, 6 | Iron core | 855 / 427 | 833 / 417 | 449 / 224 |
| Established, 8 | Iron core | 1,214 / 607 | 1,122 / 561 | 604 / 302 |
| Advanced, 10 | Iron core | 2,144 / 1,220 | 2,039 / 1,161 | 1,098 / 549 |
| Mature, 12 | Diamond core | 2,551 / 1,452 | 2,366 / 1,347 | 1,274 / 637 |

**Equal actions.** For the same number of cuts, an advanced companion on Normal finds 27 times the copper of an unskilled one. Speed supplies the rest of the hundredfold.

**Where the growth comes from (Normal copper):** faster cuts ×3.6, tool mastery ×1.2, Prospector and its mastery ×2.2, Rich Seams ×1.3, Mining 3 ×1.6, raw metals at Mining 4 ×2.5, Mining 10 ×2.0. No single purchase is at fault.

Normal and Expert differ only between Mining 4 and 7. From Mining 7 they are identical, so today's Expert does not slow late metal production. Extreme roughly halves it by never giving raw metal from pockets.

More companions scale in a straight line, because several can work one forge at once (`docs/companion.md`).

### Live check

| Case (Normal, new companion, copper Omni-Tool) | Cuts in one hour | Copper after its own repairs | Iron |
|---|---|---|---|
| Player Mining 3, calculated | 4,515 | 109 | 90 |
| Player Mining 3, **measured** | **4,524** | **107** | **100** |
| Player Mining 14, calculated for the cuts made | 4,094 | 368 | 239 |
| Player Mining 14, **measured** | **4,094** | **387** | **212** |

I ran the game with tick sprint and emptied cargo every 200 seconds with time frozen, leaving eight copper aboard for repairs. The forge had already been trained. These are one run each. In the second, cargo filled for short periods after 40 minutes, so it made fewer cuts than the 4,515 it could have. By simulation, nine hours in ten find 160 to 200 copper before repairs at player Mining 3, and 422 to 554 when the player's rank doesn't limit the companion.

### Brakes the first model missed

- **Cargo.** With nine slots and packing on, a new companion stopped at 90, 134, 90 and 134 cuts. With packing off: 135, 130 and 159. With all 27 slots it stopped at 1,187. The cause is variety: the forge gives a dozen kinds of item, and each packing tier takes another slot, so **early packing doesn't help**.
- **Repairs.** When I removed all its copper, the companion's tool wore out at 237 cuts and it stopped.
- **Your own rank.** On Normal and above, finds use the lower of your Mining rank and the companion's. If you stay at Mining 3, 100 hours gives 38,337 copper instead of 161,436.

A linked Project Table clears the first two. Deliveries need you in the same dimension; mining continues while you're online and the area is loaded.

## 5. Consumption

### Seven equipment destinations, copper / iron ingots (calculated)

Each metal gives less with every payment: 11 payments (41 ingots) reach 91% of its possible gain, 21 payments (131) reach 99%.

| Item | Craft | Craft + iron core | 90%, today | 90%, with #899 | 99%, today | 99%, with #899 |
|---|---|---|---|---|---|---|
| Helmet | 5 / 0 | 5 / 8 | 46 / 41 | 46 / 41 | 136 / 131 | 136 / 131 |
| Chestplate | 8 / 0 | 8 / 8 | 49 / 41 | 49 / 41 | 139 / 131 | 139 / 131 |
| Leggings | 7 / 0 | 7 / 8 | 48 / 41 | 48 / 41 | 138 / 131 | 138 / 131 |
| Boots | 4 / 0 | 4 / 8 | 45 / 41 | 45 / 41 | 135 / 131 | 135 / 131 |
| Omni-Tool | 2 / 0 | 2 / 8 | 43 / 41 | 43 / 41 | 133 / 131 | 133 / 131 |
| Flintlock Pistol | 1 / 2 | 1 / 10 | 16 / 37 | 42 / 43 | 16 / 37 | 132 / 133 |
| Clockwork Shotgun | 1 / 3 | 1 / 11 | 16 / 38 | 42 / 44 | 16 / 38 | 132 / 134 |
| **All** | **28 / 5** | **28 / 61** | **263 / 280** | **315 / 292** | **713 / 730** | **945 / 922** |

Bronze and steel at 90% on all seven would add about 215 copper and 287 iron. Material rank requirements still apply, so not all of this is open at once. Diamond, netherite, fittings, accessories and the choice of sidearm are optional and left out. Today both guns share 16 payments across all metals; the split shown favours damage. The #899 column is a projection from the issue text, not a test of that branch.

### Time for one companion to pay each bill (calculated, no cargo limit)

| Bill, Normal | Copper / iron | Early workshop | Powered workshop | Advanced |
|---|---|---|---|---|
| Workshop: kiln, 21 crafters, compact and industrial water mills, both refineries, 64 conduits | 76 / 116 | 41 min | 19 min | 6 min |
| Seven items at 90%, today | 263 / 280 | 1.6 h | 46 min | 15 min |
| Seven items at 90%, with #899 | 315 / 292 | 1.7 h | 48 min | 16 min |
| Seven items at 99%, today | 713 / 730 | 4.3 h | 2.0 h | 39 min |
| Seven items at 99%, with #899 | 945 / 922 | 5.4 h | 2.5 h | 50 min |
| Master Solar Panel and Hearth | 1,676 / 319 | 8.3 h | 2.0 h | 49 min |

On Extreme, the 99% bill takes 16.9, 4.2 and 1.5 hours. Workshop bills come from `scripts/profile_costs.py`.

- **Recurring use is small.** An iron-core tool at Mining 5 uses about 0.8 iron per 100 cuts, roughly 50 an hour against 417 found. Ammunition is close to free in metal.
- **Heavy water mills aren't held back by metal.** The industrial compact mill needs 20 iron, no copper and 276 logs. That fits what you saw: metal piled up with no pressure to upgrade power.
- **After equipment is finished, nothing recurring absorbs a powered companion's output.** Crews and settlements might. No recipe exists yet to count, so I haven't.

### The XP shop

| Normal | XP a minute, active mining | Copper ingots that buys a minute | Copper found a minute |
|---|---|---|---|
| Opening | 79 | 13 | 0.6 |
| Early workshop | 216 | 36 | 4.8 |
| Powered workshop | 571 | 95 | 11 |
| Advanced | 1,429 | 238 | 26 |

**Measured** on Normal: with one copper ingot held and 100 XP, `/coppermine shop buy copper_ingot 10` gave ten ingots for 60 XP. The XP rates are calculated. Easy charges 5 and Expert 9. Extreme doesn't sell ingots. The player must first have held the item. An earlier live run agrees on scale: 236 XP a minute at Mining 5.

## 6. Defects and recommendations, in order

| # | Problem | Suggested change | Keeps earned progress? |
|---|---|---|---|
| 1 | The Cobbleforge can break every tick (1,200 cuts a minute). At Mining 12 with a fast pickaxe that is about 319 copper, 181 iron and 12,500 XP a minute (calculated) | Give each Cobbleforge cut a minimum time, such as the 7 ticks an Efficiency V pickaxe already takes | Yes; ordinary mining unchanged |
| 2 | Purchases hide their real steps | On the skill screen, show the practical result now and after the next rank ("same mining time with this tool", "reach a 5th block"), and the rank and cost of the next step | Yes |
| 3 | Reach ranks miss their steps | Consider Scaffolder at **+0.3** a rank. Rank 1 then gains the 5th floor block (needs 0.283) and rank 3 the 7th-block ceiling (needs 0.880). Same prices | Yes; everyone gains |
| 4 | Scaffold Mastery and similar masteries sell almost nothing at high ranks | Stop at a useful final rank, or turn high ranks into a few named milestones, and refund the rest. Resets are already free, so refunds are simple | Yes, with refunds |
| 5 | The bench accepts metal long after it stops helping. Copper, iron, steel, diamond and netherite armor each take 157 payments (6,319 items); the last hundred or so add nothing visible | Stop, or warn, when a payment adds less than 0.5% of that metal's total | Yes |
| 6 | A block in the off hand also extends mining and every other block interaction | Decide whether that's intended. If not, apply the bonus to placement only | Yes |
| 7 | A new companion stalls in minutes, with one chat line | On its controls, suggest linking a Project Table or adding a rack | Yes |
| 8 | Expert matches Normal from Mining 7 | See section 7 | Yes |
| 9 | Metal bought with XP outpaces mining | Decide whether ingots belong on the shelf in the opening | Your decision |

Numbers in rows 1, 3 and 5 are proposals to test, not approved tuning.

## 7. Smallest useful configuration

**Default: leave alone.** Existing settings already control much of this:

- `rawMetalRank` moves the biggest early jump, but it moves the player too, and it only delays. At 7, output is 61% of today's after an hour and 98% after 100.
- `capByOperator` already ties companions to your progress on Normal and above.
- The global golem speed settings can't differ by difficulty.

If you want a control, add **one**, per difficulty: `companionGrowthPercent` (default 100). It scales only what a companion gains in find chance and find size above Mining 1. Speed, repairs, your own finds and the opening stay as they are. A second, `companionRankCeiling` (default 40), would cap late growth. I would add it only if the first proves insufficient.

Copper found by one Normal companion while you mine a little (calculated):

| Setting | 1 h | 3 h | 10 h | 100 h |
|---|---|---|---|---|
| Leave alone | 297 | 1,692 | 8,352 | 161,436 |
| Growth 75% | 217 | 1,211 | 5,660 | 101,051 |
| Growth 50% | 153 | 826 | 3,614 | 58,422 |
| Growth 25% | 102 | 530 | 2,116 | 29,165 |
| Rank ceiling 6 | 297 | 1,692 | 8,218 | 107,644 |
| Rank ceiling 3 | 174 | 713 | 3,009 | 38,331 |

**Don't go below 50%.** A starter companion owes copper for its own tool at first. At Mining 3 it pays that back in 9 minutes today, 24 at 50%, and 105 at 25%. At 0% it never does.

| Difficulty | Suggested trial | Why |
|---|---|---|
| Easy, Normal | 100 | Preserves your current game. Invest in equipment first, then judge |
| Expert | 75 | Makes Expert differ from Normal after Mining 7 |
| Extreme | 50 | Works with its existing lack of raw metal |

**What it costs:** companions feel less rewarding to train, and saved worlds would see slower output after an update. Nothing already earned is removed. It does nothing about the shop or multiple companions.

## 8. Decisions for you

1. Should the opening depend on finding copper, or is buying it from Ada after the first ingot intended?
2. Is every-tick forge mining a reward or a bug? I recommend a limit.
3. May Scaffolder's values change to land on real steps, or should only the text change?
4. Should open masteries end or become milestones, with refunds?
5. Should Expert's late production differ from Normal's? If so, is 75% a fair trial?
6. Is longer mining reach with a block in the off hand intended?
7. Should several companions at one forge keep adding up without limit?
8. Is a new companion meant to stop within minutes until it has a table?
9. What exactly was in your two kiln loads: item, packing tier and count, and over how long?

## 9. What wasn't tested

- **No multiplayer.** Reach was checked against the integrated server only.
- **Only reach, Quarry Rhythm, companion output, cargo and the instant break were played.** Other thresholds come from source, including falls, sword timing, combat and General perks.
- **Staged, not earned:** practice XP, the companion's link and its starting tool.
- **Expert, Easy and Extreme** production is calculated. The player's own hour is calculated too.
- **Not modelled:** the linked table's walking time and storage limits, server lag, copper from ore mining, sieves and quarry machines, and combat with several bonuses at once.
- **Wood, stone and other forge finds** aren't valued. Metal alone was in scope.
- An earlier set of companion hours was thrown away. My script lost cargo between reading and emptying it.

## 10. Handoff

- Branch `claude/kind-cori-chj5pp`. It holds this report, the model and the evidence. No PR, CI run or integration slot was used.
- Rerun: `python3 scripts/skill_value_model.py` (seconds; Python 3.11, NumPy). It checks key constants against the source and stops if they've moved. If #899 lands, recheck its firearm columns.
- Suggested order: forge limit (1), skill-screen information (2, 7), reach steps (3), bench stop (5), then masteries (4). Hold section 7 until you've played with invested equipment.
- Each can be its own issue. Rows 1, 3 and 4 need your answers first.
