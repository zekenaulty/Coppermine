# Redstone before the first Crushing Wheels

Measurements and a dependency trace for [#432](https://github.com/zekenaulty/Coppermine/issues/432), section 2. **Measurement only.** Nothing here changes balance. The Millstone recipe under test exists only in test data, and its 25% grit chance is the owner's test value, not a decision.

## What is measured

The owner chose benchmark option 1: a Millstone turns one Cobbled Deepslate into one gravel and a 25% chance of one Redstone Grit. [`PreWheelRedstoneGameTests`](../../coppermine/src/testmod/java/dev/zythis/coppermine/PreWheelRedstoneGameTests.java) runs it on first-wheel power with real machines:
- a small Create water wheel in a flume, read by a stressometer;
- gearboxes driving one or two Millstones;
- the Cobble Crucible with a Deepslate Core;
- presses over unheated basins.

The test recipe is [`recipe/test/millstone_deepslate_redstone_experiment.json`](../../coppermine/src/testmod/resources/data/coppermine/recipe/test/millstone_deepslate_redstone_experiment.json). It takes 250 ticks, as Create's own cobblestone milling does.

How the tests run:
1. The network forms over ordinary ticks.
2. Once every machine turns at 8 RPM without overstress, the tests tick only those machines in a loop inside one test tick. Moving items between machines stands in for hoppers and chutes.
3. Each run reseeds the level's random source. The Millstone is the only machine that rolls, so the same seed gives the same grit in every scenario.
4. Each test logs one `COPPERMINE-MEASURE` line. Two CI runs gave identical lines.

Targets:
- **56 dust** (224 grit) buys the seven Electron Tubes for 21 Mechanical Crafters in every profile.
- **50 dust** (200 grit) is what is left after the 6 dust the quest cards pay first.

Game time below assumes 20 ticks a second.

## Results

All scenarios ran on one small water wheel at 8 RPM, which supplies 256 SU (32 SU per RPM).

| Scenario | Stress used | Rate | To 50 dust (min / mean / max) | To 56 dust (min / mean / max) |
|---|---|---|---|---|
| One Millstone, kept stocked | 32 of 256 SU | 251 ticks per deepslate | 151 / 169 / 191 min | 170 / 188 / 209 min |
| Two Millstones, kept stocked | 64 of 256 SU | 251 ticks per deepslate each | 75 / 85 / 95 min | 85 / 94 / 105 min |
| Deepslate Core crucible alone | 32 of 256 SU | 384 ticks per deepslate | n/a | n/a |
| Crucible feeding two Millstones, nothing else put in | 96 of 256 SU | crucible-limited; Millstones idle 67% of ticks | 235 / 265 / 292 min | 261 / 295 / 320 min |
| Press over an unheated basin, metered | 64 of 256 SU per press | 242 ticks per deepslate, one hand load (2 stone, 1 gravel) each | n/a | n/a |

Run counts and spread:
- The two stocked Millstone scenarios ran 8 seeds each. The crucible line ran 4.
- Deepslate needed for 56 dust ranged from 815 to 1,001 over the 8 seeds, with a mean of 900. The usual estimate of 896 (224 ÷ 0.25) is an expectation, not a guaranteed count. The coefficient of variation was about 9%.
- For 50 dust: 720 to 912 deepslate, mean 808.

How each machine responds to speed and stress:
- **Millstone.** Speed is RPM ÷ 16, never below 1, so it runs as fast at 8 RPM as at 16. At 8 RPM each one draws 32 SU. One small wheel could turn eight. Two Millstones halved the time exactly, with no stalls.
- **Crucible.** Progress per tick equals RPM, so at 8 RPM one crucible makes a deepslate every 384 ticks. That keeps about 0.65 of one Millstone busy. A Millstone needs about 1.5 crucibles to stay full.
- **Derived, not measured:** on one 256 SU wheel, a balanced line of five crucibles and three Millstones would make 900 deepslate in roughly an hour. Every extra crucible costs another core and crucible.

## Bulk loading a press basin makes stone bricks

Measured on the same shaft: a basin loaded with 8 stone and 4 gravel made **8 stone bricks and no deepslate**. All 4 gravel was left over.

Create's press picks the basin recipe with the most ingredient entries it can complete ([#399](https://github.com/zekenaulty/Coppermine/issues/399)). Four stone pack into stone bricks (four entries), which beats two stone and a gravel (three entries). So a basin fed by a hopper or a dumped stack turns stone into bricks.

Compacting deepslate needs three or fewer stone in the basin at a time. Every way to meter a basin automatically needs redstone first:
- Brass Funnels and Smart Chutes need Electron Tubes.
- Deployers need Electron Tubes.
- Mechanical Arms need a Precision Mechanism.

Andesite Funnels can't limit counts. A metered press is quicker per deepslate than a crucible (242 against 384 ticks), but 56 dust would take about 900 hand loads and 1,800 smelted stone. Before the wheels, the press therefore works as a **seeding tool**: hand-load 8 stone and 4 gravel in loads of two and one for the four deepslate of a Deepslate Core, or buy 8 deepslate for 16 XP at Mining 3. The powered crucible is the continuous source.

## Setup and running costs

| Piece | Setup, from the recipes | Running |
|---|---|---|
| Small water wheel | 8 planks, 1 shaft (2 alloy make 8) | water flowing past it |
| Millstone | cogwheel, andesite casing, 1 stone | 32 SU; returns one gravel per deepslate |
| Press and basin | shaft, casing, **iron block** (81 iron nuggets from cobble sifting); basin is 5 alloy | 64 SU, 2 stone per deepslate, a hand load per deepslate |
| Cobble Crucible | Mechanical Drill (3 alloy, iron ingot, casing), water bucket, lava bucket (Stone Crucible), hopper or chute, barrel | 32 SU and nothing else |
| Deepslate Core | 4 Cobbled Deepslate, 2 copper sheets, 2 alloy, 1 iron ingot | none |

Each deepslate the Millstone mills returns one gravel. On the press route that gravel goes back in as the next load's gravel, so after the first gravel the press only needs stone. On the crucible route the gravel piles up as surplus for sifting quartz chips.

## Dependency trace from a fresh start

This traces Sky, Ocean and Stone starts on every profile. It assumes no redstone already in hand and no wheel reward, looted tube, trading or Wilds import. Every start provides:
- a Cobbleforge, spring, farms and the workshop barrel;
- the barrel's Stone Hammer, four sand, sugar cane, kelp and a bucket.

The Nether generates normally on every start ([world starts](../world-starts.md)).

| Need | Source without redstone | Profiles | Guidance |
|---|---|---|---|
| Rotation | Small water wheel (8 planks, shaft); hand crank (3 planks, alloy) | all | Create JEI |
| Andesite and iron nuggets | Fiber Mesh hand-sifting: 4 cobble → andesite + iron nugget | all | JEI sifting page, quests |
| Gravel and sand | Stone Hammer: stone or cobble → gravel → sand. Coppermine's Millstone makes **sand** from cobble, not gravel. | all | Homestead quest; no JEI page for the hammer |
| Stone | Smelt cobble | all | vanilla |
| Lava bucket | Stone Crucible (8 cobble, furnace) with logs | all | JEI Field Works |
| Press, basin, Millstone, drill, gearbox | Create recipes; none uses redstone | all | Create JEI |
| Iron and copper sheets | Press over a depot | all | Create JEI |
| Copper | Hand-sift pockets and stream flecks (copper nuggets) | all | quests |
| Zinc | Hand-sift pockets (one of the four base pan slots pays 4+ zinc nuggets; it stays on Extreme) and stream flecks from Mining rank 2. The shop sells ingots for 6 XP once you have one. | all; not gated by profile | quests |
| Quartz | Fiber Mesh on sand → 2 quartz chips + clay dust; 4 chips → quartz. Seven quartz take 14 sand. Mineral pockets aren't needed. | all | JEI sifting page |
| Sandpaper and polishing | Paper (sugar cane) + sand; polish Rose Quartz by hand | all | Create JEI |
| Rose Quartz | Quartz + 8 redstone. Quarry redstone (4 grit) works: tested in `quarryRedstoneMakesRoseQuartz`. | all | Create JEI |
| Electron Tube | Polished Rose Quartz + iron sheet | all | Create JEI |
| Mixer | Cogwheel, casing, whisk (2 alloy, 5 iron sheets) | all | Create JEI |
| Kindled heat for brass | (a) Solar Heat Receiver with 9 adjacent Solar Thermal Panels under clear sky; conduits not needed. (b) Blaze Burner (4 iron sheets, netherrack) with a Nether blaze. | all; see below | receiver hint; Create JEI shows only the Blaze Burner |
| Solar parts | Receiver: iron, glass, copper sheets, furnace, smooth stone. Expert adds a Pressure Frame and Thermal Regulator; Extreme a Frame Bank and Thermal Regulator. Panels: glass, copper sheets (Extreme: Frame Bank and Thermal Regulator), zinc, alloy, iron. Ceramic Seals for regulators and banks: 2 quartz chips + clay dust pressed in an unheated basin. | all | JEI |
| Brass | Copper + zinc in a mixer over Kindled heat | all | Create JEI |
| Brass Casing | Brass + stripped log | all | Create JEI |
| Mill Bushings | Mechanical Saw (3 iron sheets, iron ingot, casing) cuts a Pressure Frame into 8, or an equipped Artisan | Expert, Extreme | JEI cutting page |
| Pressure Frames | 2 iron sheets + copper sheet | Extreme (14 for crafters) | JEI |
| Transport | Chute (iron sheets, iron); belt (6 dried kelp); hopper (iron, chest); andesite funnel (alloy, dried kelp) | all | Create JEI |

## Findings

1. **No circular dependency on the crucible route.** Rotation, the crucible, its core, the Millstone, quartz, sandpaper, sheets, heat, brass and every profile's crafter parts can all be made without redstone, wheels or rewards.
2. **The press route is circular if it must run unattended.** Bulk loads make stone bricks, and every metering part needs redstone. It works as a hand-fed seeding step.
3. **Redstone itself is the gap.** This repeats the issue's premise. The profile defaults in `ProgressionConfig` are:
   - Extreme disables mineral pockets, and raw-metal pockets too, so it has no repeatable pre-wheel redstone.
   - Expert opens mineral pockets, which include redstone, at Mining rank 7.
   - Easy and Normal open them at rank 6.
4. **Gravel needs the Stone Hammer before the wheels.** Coppermine's Millstone makes sand from cobble. The Homestead chapter teaches the hammer; JEI does not.
5. **Brass heat has a pre-Nether route that JEI doesn't show.** Create's heated pages show the Blaze Burner. The Solar Heat Receiver's hint and its Kindled message cover it in game.
6. **The press's iron block is the heaviest early sifting bill:** 81 iron nuggets, 324 cobble through the Fiber Mesh, unless pockets pay raw iron.
7. **The 21-crafter grid needs two small water wheels at 8 RPM.** It draws 336 SU, and one small wheel gives 256 (see [Seven tubes to a working pair](#seven-tubes-to-a-working-pair)).

## Recovering a lost pair

The 21 crafters survive the loss of the wheels. Remaking a pair takes only 16 alloy, 4 planks and a stone in the same grid. Once a team has finished the roll trial and has obtained a wheel, the shop also sells a pair for 160 XP. A team that also loses its crafters needs another 56 dust from the same route measured above.

## Post-wheel comparison

`measureHopperFedCrushingWheelsAtFirstWheelSpeed` feeds 208 Cobbled Deepslate from one hopper into a native pair turning at 8 RPM. It runs on ordinary ticks, because the pair drops its products as items. Creative motors supply the 8 RPM. The pair draws 128 SU, half of one small water wheel.

| Line | Stress | Rate | To 50 dust | To 56 dust |
|---|---|---|---|---|
| Crushing pair, hopper-fed (two runs) | 128 SU | 13.0 ticks per deepslate | 2,185–2,211 ticks (1.8 min), 168–170 deepslate | 2,432–2,484 ticks (2.0–2.1 min), 187–191 deepslate |
| One Millstone, for comparison | 32 SU | 251 ticks per deepslate | 151–191 min, 720–912 deepslate | 170–209 min, 815–1,001 deepslate |

The shipped crushing recipe pays one grit plus a 20% chance of another: 1.2 grit per deepslate against the Millstone's 0.25. The two CI runs gave 250 and 244 grit from 208 deepslate. This run uses ordinary ticks, so its rolls aren't seeded; the rate was the same both times. Per machine at first-wheel speed:
- the pair crushes a deepslate about 19 times as fast as a Millstone mills one;
- it makes grit about 90 times as fast;
- per SU drawn, that is about 23 times as much grit.

After the wheels, deepslate supply limits redstone, not processing. One Deepslate Core crucible at 8 RPM makes a deepslate every 384 ticks, so one pair could keep up with about 30 crucibles.

## Seven tubes to a working pair

`expertSevenTubesMakeTwentyOneCraftersAndAWorkingPair` and `extremeSevenTubesMakeTwentyOneCraftersAndAWorkingPair` run the whole path through the live recipes:
1. 224 grit make 56 quarry redstone.
2. 14 sand through a Fiber Mesh make 28 quartz chips, and those make 7 quartz.
3. The redstone and quartz make 7 Rose Quartz.
4. One sheet of sandpaper polishes all seven.
5. Pressed iron sheets finish 7 Electron Tubes.
6. The profile's own crafter recipe turns the tubes into 21 Mechanical Crafters:
   - Expert spends 7 tubes, 7 Brass Casings, 7 crafting tables and 14 Mill Bushings.
   - Extreme also spends 14 Pressure Frames.
   - The test supplies these parts; [the cost report](industrial-costs.md) prices them.
7. The crafters stand as the 5 × 5 wheel grid without corners. A cog in an empty corner drives them from small water wheels.

| Profile | Grid stress at 8 RPM | One small wheel (256 SU) | Two small wheels (512 SU) | Pair crafted in | Pair then crushes |
|---|---|---|---|---|---|
| Expert | 336 SU (21 × 2 SU/RPM) | overstressed | runs | 887 ticks (44 s) | yes |
| Extreme | 336 SU | overstressed | runs | 887 ticks (44 s) | yes |

**A first water wheel can't turn the wheel grid alone.** At 8 RPM the 21 crafters draw 336 SU, and one small water wheel supplies 256 SU. A second small wheel is enough. Quest and JEI guidance should say so where it teaches powering the crafters.
