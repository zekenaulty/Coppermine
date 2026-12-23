# Redstone before the first Crushing Wheels

Measurements and a dependency trace for [#432](https://github.com/zekenaulty/Coppermine/issues/432), section 2. The sections below were measured before the decision, with a test copy of the Millstone recipe.

**Decision, 23 December.** The owner adopted the measured route for Expert and Extreme:
- **The recipe.** Their profile packs ship `coppermine:milling/cobbled_deepslate`: one Cobbled Deepslate gives one gravel and a 25% chance of one Redstone Grit, in 250 ticks. This is the recipe measured here.
- **No free pair.** The Shed with Two Wheels pays no Crushing Wheels on those profiles. Its text explains building the first pair, and Postage from the Quarry points to the Millstone route.
- **Easy and Normal.** They keep the pair, once per team, and get no Millstone recipe.
- **Unchanged.** The gauge reward and the other rewards stay as they were.

`WheelCommissionProfileGameTests` checks each profile's bundle and recipe, and keeps the test copy equal to what Expert and Extreme ship.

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
8. **Gearing doesn't close the gap to the wheels.** Two Millstones at 256 RPM on an industrial mill reach 56 dust in 6.5 minutes. A hopper-fed pair at 8 RPM takes about 2 minutes on a fifth of the deepslate (see [Geared production](#geared-production-speed-supply-and-stress)).
9. **An Industrial Heavy Water Mill can be built before the wheels on Expert and Extreme.** No prerequisite is missing. Gathering about 400 logs and 336 andesite is the main cost (see [An Industrial Heavy Water Mill before the wheels](#an-industrial-heavy-water-mill-before-the-wheels)).

## Geared production: speed, supply and stress

The owner's request of 22 December. CI runs 51191496063, 51192785585 and 51193875463 measured it; the later two added the stack-fed pairs. The Millstone scenarios use the same 25% test-only grit recipe as above. **Measurement only.** Balance and rewards are unchanged.

How these runs differ from [Results](#results):
- Every Millstone scenario has two Millstones and uses the first four seeds from Results, so rows compare directly. The Millstone lines were identical in every CI run.
- **Kept stocked:** the test puts deepslate in whenever a Millstone is empty.
- **Crucibles:** Deepslate Core crucibles on the same shaft share their output between both Millstones. Nothing else goes in.
- **Power:**
  - 8 RPM rows run on one small water wheel in a flume (256 SU).
  - 16–256 RPM rows run on an Industrial Heavy Water Mill set to that speed (32,768 SU). The test places that mill; it does not fabricate it.
- Every machine's speed was checked on the gauge network before measuring. No run overstressed.
- **Stress:**
  - "Used" counts only the machines a configuration uses.
  - "Network" is the gauge reading. Unused crucibles stay on the shaft and still draw stress, so a build without them needs only the "used" figure.
- **Idle** is the share of ticks a Millstone waited for deepslate. It is the stall measure; no machine stopped for lack of stress.
- Times are minutes of game time.

| RPM | Feed | Stress used / network / available | Deepslate milled per min | Millstones idle | To 50 dust (min / mean / max) | To 56 dust (min / mean / max) |
|---:|---|---|---:|---:|---|---|
| 8 | 2 crucibles at 8 RPM | 128 / 192 / 256 SU | 6.25 | 34.7% | 117.4 / 132.6 / 145.9 | 130.6 / 147.6 / 160.3 |
| 8 | 3 crucibles at 8 RPM | 160 / 192 / 256 SU | 9.35 | 2.1% | 78.4 / 88.5 / 97.4 | 87.1 / 98.5 / 107.0 |
| 8 | 4 crucibles at 8 RPM | 192 / 192 / 256 SU | 9.55 | 0.1% | 76.9 / 86.7 / 95.4 | 85.5 / 96.5 / 104.8 |
| 8 | 1 crucible geared to 32 RPM | 192 / 192 / 256 SU | 9.55 | 0.1% | 76.8 / 86.7 / 95.4 | 85.3 / 96.5 / 104.9 |
| 16 | kept stocked | 128 / 256 / 32,768 SU | 9.56 | 0.0% | 76.8 / 86.6 / 95.4 | 85.3 / 96.4 / 104.8 |
| 16 | 1 crucible | 192 / 256 / 32,768 SU | 6.24 | 34.7% | 117.4 / 132.6 / 145.9 | 130.6 / 147.6 / 160.3 |
| 16 | 2 crucibles | 256 / 256 / 32,768 SU | 9.55 | 0.1% | 76.8 / 86.7 / 95.5 | 85.3 / 96.5 / 104.9 |
| 32 | kept stocked | 256 / 512 / 32,768 SU | 19.05 | 0.0% | 38.5 / 43.5 / 47.9 | 42.8 / 48.4 / 52.6 |
| 32 | 1 crucible | 384 / 512 / 32,768 SU | 12.49 | 34.4% | 58.7 / 66.3 / 73.0 | 65.3 / 73.8 / 80.2 |
| 32 | 2 crucibles | 512 / 512 / 32,768 SU | 19.02 | 0.1% | 38.6 / 43.5 / 47.9 | 42.9 / 48.4 / 52.6 |
| 64 | kept stocked | 512 / 1,024 / 32,768 SU | 37.50 | 0.0% | 19.6 / 22.1 / 24.3 | 21.8 / 24.6 / 26.7 |
| 64 | 1 crucible | 768 / 1,024 / 32,768 SU | 24.97 | 33.4% | 29.4 / 33.1 / 36.5 | 32.6 / 36.9 / 40.1 |
| 64 | 2 crucibles | 1,024 / 1,024 / 32,768 SU | 37.44 | 0.1% | 19.6 / 22.1 / 24.3 | 21.8 / 24.6 / 26.7 |
| 128 | kept stocked | 1,024 / 2,048 / 32,768 SU | 72.73 | 0.0% | 10.1 / 11.4 / 12.5 | 11.2 / 12.7 / 13.8 |
| 128 | 1 crucible | 1,536 / 2,048 / 32,768 SU | 49.94 | 31.3% | 14.7 / 16.6 / 18.2 | 16.3 / 18.5 / 20.0 |
| 128 | 2 crucibles | 2,048 / 2,048 / 32,768 SU | 72.63 | 0.1% | 10.1 / 11.4 / 12.5 | 11.2 / 12.7 / 13.8 |
| 256 | kept stocked | 2,048 / 4,096 / 32,768 SU | 141.18 | 0.0% | 5.2 / 5.9 / 6.5 | 5.8 / 6.5 / 7.1 |
| 256 | 1 crucible | 3,072 / 4,096 / 32,768 SU | 99.88 | 29.2% | 7.3 / 8.3 / 9.1 | 8.2 / 9.2 / 10.0 |
| 256 | 2 crucibles | 4,096 / 4,096 / 32,768 SU | 140.98 | 0.1% | 5.2 / 5.9 / 6.5 | 5.8 / 6.5 / 7.1 |

What it shows:
1. **Millstones speed up only above 16 RPM.** Two Millstones milled 9.56 deepslate a minute at 16 RPM, the same as at 8. Each doubling from there roughly doubles the rate: 19.05, 37.50, 72.73 and 141.18 a minute.
2. **One crucible always leaves two Millstones waiting.** Turning at the Millstones' speed, it leaves them idle 29–35% of the time. Two crucibles keep them full at every speed from 16 to 256 RPM.
3. **At 8 RPM it takes four crucibles.** The Millstones work as fast as at 16 RPM, but the crucibles don't:
   - two crucibles leave the Millstones idle 35% of the time;
   - three leave them idle 2%;
   - four keep them full, using 192 of the small wheel's 256 SU.
4. **One crucible geared ×4 to 32 RPM matches four crucibles at 8 RPM.** It gave 9.55 deepslate a minute, 0.1% idle and 192 SU, the predicted figure. It replaces three crucibles and three cores with two large and two small cogwheels.
5. **With two crucibles on the industrial mill, 56 dust takes a mean of:**
   - 96.5 minutes at 16 RPM;
   - 48.4 at 32;
   - 24.6 at 64;
   - 12.7 at 128;
   - 6.5 at 256, using 4,096 of 32,768 SU.
6. **Speed does not change the deepslate bill.** Every Millstone line needed 815–1,001 deepslate for 56 dust, a mean of 922 on these four seeds.

### Crushing Wheels at matched speeds

The pair turns on creative motors and is fed three ways:
- **Hopper:** a hopper above the pair.
- **One at a time:** the test puts one deepslate into the pair whenever it is empty.
- **16 at a time:** the test offers 16 whenever the pair is empty. The pair took all 16 each time.

Each run uses 208 deepslate. The 8 RPM stack run uses 64, because a stack crushes too slowly there for more to finish in time. The pair runs on ordinary ticks, which share the random source with the rest of the game, so its rolls aren't seeded. Dust times vary between runs; ticks per deepslate didn't vary in any of the three runs.

| RPM | Pair stress | Hopper (ticks per deepslate) | One at a time | 16 at a time |
|---:|---:|---:|---:|---:|
| 8 | 128 SU | 13.0 | 13.0 | 57.6 |
| 16 | 256 SU | 13.0 | 13.0 | not run |
| 32 | 512 SU | 13.0 | 13.0 | not run |
| 64 | 1,024 SU | 13.0 | 13.0 | 11.3 |
| 128 | 2,048 SU | 13.0 | 13.0 | not run |
| 256 | 4,096 SU | 13.0 | 13.0 | 2.9 |

Fed by hopper or one at a time, a pair reached 56 dust in 2,301–2,548 ticks (1.9–2.1 minutes), on 177–196 deepslate, at every speed and in every run. With 16 at a time:
- at 64 RPM it took 2,172–2,353 ticks;
- at 256 RPM it took 552 ticks (28 seconds) in both runs.

What it shows:
7. **A lone item crushes at full speed at any RPM.** Create divides a pair's crushing speed by log₂ of the stack size. For one item that is zero, so the speed reaches Create's cap of 20 a tick, and the 250-tick recipe takes 12.5 ticks. A hopper delivers one item at a time, so it gets the same 13.0 ticks.
8. **Speed helps only a stack.** At 8 RPM a stack takes about four and a half times as long per deepslate as single items. Around 64 RPM the two are about even. At 256 RPM a stack is four and a half times faster.
9. **Against the best Millstone line:**
   - An 8 RPM pair fed by a hopper reaches 56 dust in about 2 minutes, on about 187 deepslate and 128 SU.
   - Two crucibles and two Millstones at 256 RPM take 6.5 minutes, 922 deepslate and 4,096 SU.
   - On first-wheel power, the best Millstone line takes 96.5 minutes.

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

## An Industrial Heavy Water Mill before the wheels

The owner's second request of 22 December. In each fresh profile, can a player build an Industrial Heavy Water Mill before any Crushing Wheels, and what does it cost? [`HeavyMillBeforeWheelsGameTests`](../../coppermine/src/testmod/java/dev/zythis/coppermine/HeavyMillBeforeWheelsGameTests.java) runs the build on Expert and on Extreme. CI run 51201372399 (the build lines match run 51199531191 exactly) measured it. **Measurement only.** Balance and rewards are unchanged.

How each run builds the mill:
1. **A fresh player.** None of the hydraulic lessons and no Crushing Wheel knowledge. Every input starts as gathered oak logs, andesite, iron ingots or copper ingots. Buckets are crafted, filled with water, and refilled when the table hands them back.
2. **Recipes.**
   - Each part uses the profile's own recipe if the profile ships one. Both profiles have one in this chain: the gear stage, with one Mill Bushing on Expert and two on Extreme.
   - Every other part uses one of 24 live recipes. For each, the test checks that a crafting grid laid out for it makes that recipe and no other.
3. **The workshop comes first:** a Project Table, a Mechanical Press, a Mechanical Saw and a small water wheel to turn them. The test fails if anything is pressed before the press exists, or cut before the saw exists.
4. **The Project Table refuses the heavy plan before the lesson.** The click returns nothing and the table reports the heavy-line knowledge as missing.
5. **The gauge lesson on the player's own rig.** Four large water wheels in a flume drive six doubling stages, all taken from the stock.
   - Copper on a wheel hub signs the first reading, whose reward is the gauges.
   - Copper on the gauge at 256 RPM signs `geared_line` and `heavy_line`.
   - The rig's 4 wheels and 12 cogs then go back into the stock and into the mills.
6. **Fabrication at the table:** 16 Heavy, then 4 Advanced, then 1 Industrial Heavy Water Mill. The table returned all 15 empty buckets.
7. **Under load.** The fabricated item is placed as the mill and geared to 256 RPM. It then drives two Deepslate Core crucibles and two Millstones for one 56-dust run on the first seed.

Fixtures are not in the bill:
- the flume's stone and water;
- the two gauges, which the test places itself because quest claims don't run in GameTests;
- the copper ingot held for the inspections, which goes back into the stock;
- the load: two Millstones, two crucibles and their gearboxes.

| | Expert | Extreme |
|---|---|---|
| Project Table before the lesson | refused (heavy line missing) | refused (heavy line missing) |
| Lesson reading | 256 RPM, 2,048 SU, 4 large wheels, 6 stages | same |
| Earned | `first_turn`, `geared_line`, `heavy_line` | same |
| Gear stages | 96, one bushing each | 96, two bushings each |
| Mill Bushings (Pressure Frames cut) | 96 (12) | 192 (24) |
| Fabricated | 16 Heavy, 4 Advanced, 1 Industrial | same |
| Under load | 256 RPM, 4,096 of 32,768 SU, no overstress | same |
| 56 dust on the first seed | 7,491 ticks (6.2 minutes), 880 deepslate, Millstones idle 0.1% | same |

### Setup bill

The workshop is built once and kept. The mill column includes the lesson rig, because the rig's wheels and cogs end up in the mills.

| | Workshop (both profiles) | Mill on Expert | Mill on Extreme |
|---|---:|---:|---:|
| Oak logs | 8 | 396 | 396 |
| Andesite | 8 | 328 | 328 |
| Iron ingots | 14 | 70 | 94 |
| Copper ingots | 1 | 12 | 24 |
| Crafting-grid crafts | 20 | 1,209 | 1,221 |
| Logs stripped with an axe | 8 | 396 | 396 |
| Casings applied by hand | 2 | 42 | 42 |
| Items pressed | 3 | 36 | 72 |
| Frames cut | 0 | 12 | 24 |
| Buckets filled | 0 | 15 | 15 |

In total, Expert gathers 404 oak logs, 336 andesite, 84 iron ingots and 13 copper ingots. Extreme gathers 404, 336, 108 and 25.

The chain also crafts 64 large water wheels, 96 large cogwheels, 200 cogwheels, 26 gearboxes and 44 Andesite Casings. Each run leaves a few spares: 6 shafts, 3 buckets, 6 iron nuggets, a plank and 4 slabs.

### Machine time

Measured on creative motors at each speed:

| Job | 8 RPM | 256 RPM |
|---|---:|---:|
| One ingot put on a depot under a press | 129 ticks | 13 ticks |
| A stack on a depot, per sheet | 228.8 ticks (8 ingots) | 11.0 ticks (64 ingots) |
| One Pressure Frame put into an upward saw | 196 ticks | 19 ticks |
| Frames fed as the saw empties, per frame | 214.3 ticks (12 frames) | 20.9 ticks (24 frames) |
| Stress drawn | press 64 SU, saw 32 SU | press 2,048 SU, saw 1,024 SU |

A depot stack is pressed one item per stroke, and at 8 RPM each item takes longer than a fresh single load. The saw accepted one frame at a time.

On the workshop's small water wheel at 8 RPM, the press and saw draw 96 of its 256 SU. Pressing single loads and cutting one frame after another, in series:

| | Expert | Extreme |
|---|---:|---:|
| Pressing | 39 × 129 = 5,031 ticks (4.2 minutes) | 75 × 129 = 9,675 ticks (8.1 minutes) |
| Cutting | 2,572 ticks for 12 frames (2.1 minutes, measured) | about 5,140 ticks for 24 frames (4.3 minutes) |
| Machine time | about 6.3 minutes | about 12.4 minutes |

At 256 RPM the same work takes under 40 seconds on Expert and about 70 seconds on Extreme. A press and a saw at 256 RPM need 3,072 SU, though, which is more than the lesson rig's 2,048 SU.

**Running time.** The fabricated mill's line reached 56 dust in 7,491 ticks (6.2 minutes) on the first seed, inside the 5.8–7.1 minute range the placed mill gave in [Geared production](#geared-production-speed-supply-and-stress).

### What it shows

1. **No prerequisite blocks the build on Expert or Extreme.** The Geared Large Water Wheel fallback was not needed. The chain uses pressing, cutting, applying casings by hand and stripping logs. No Crushing Wheel, crushing recipe or redstone input appears anywhere in it.
2. **The gauges come from the first reading's reward.** Crafting a gauge instead takes a compass, which needs one redstone dust. On Extreme that is the one place this chain touches redstone, and only if the player skips the reward.
3. **Gathering is the real cost, not machine time:**
   - 404 oak logs, 336 andesite and 84 (Expert) or 108 (Extreme) iron ingots;
   - 1,229 (Expert) or 1,241 (Extreme) crafting-grid crafts;
   - 404 logs stripped by hand and 44 casings applied by hand.

   Extreme's extra bushings add 24 iron, 12 copper, 36 presses and 12 cuts.
4. **The lesson rig itself gives 2,048 SU at 256 RPM.** The finished Industrial Heavy Water Mill gives 32,768 SU at the same speed.
