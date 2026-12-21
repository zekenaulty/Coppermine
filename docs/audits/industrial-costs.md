# What it costs to build a factory

An Advanced Refinery runs through nine manufacturing steps on its longest Normal path. Raising each step by 50% would multiply even a five-step chain by 7.59. The actual Extreme design uses **2.55× the input units and 2.54× the operations** of Normal. The bottleneck moves from assembly to firing. A second furnace almost doubles output without adding shaft load.

This comparison uses the shipped recipes. It replaces the hypothetical costs in [the original profile study](industrial-profiles-219.md). See [the parts line](../industrial-recipes.md) for each ingredient and [the quest and shop review](industrial-transitions-219.md#quest-and-shop-boundary) for one-time credits. The assay gift covers two of the four required wheels for a team’s first Works.

## Where the extra work goes

* **Refining.** The Advanced order pays for a Works, Exchanger, Kiln, Washing Chamber and Project Table. The Works consumes a Crusher and a Quarry. The Quarry itself consumes another Crusher. That means four crushing wheels in two batches. The wash and heat paths together need five fans. Expert adds pressing and compaction, then Extreme repeats the reusable frames, seals and regulators in banks.
* **Panels.** One Master Solar Panel consumes 4 × 4 × 4 ordinary panels. Pay for 22 batches of three and keep two spares. The Extreme design uses one frame bank and one regulator per batch of three. Using a whole regulator bank there would have cost 66 inputs and 71 operations per batch, compared with 37 and 39 now.
* **Hearths.** One Master Solar Hearth packs four Radiant Hearths, made from sixteen Concentrated Hearths and ultimately 64 ordinary Hearths. This consumes 64 receivers, 64 insulated cells and 384 ordinary panels in 128 batches. Count one glowstone core per base Hearth, two per Concentrated and two per Radiant. Those 104 cores and four glowstone blocks take 432 dust. The upgrades also consume 17 lapis blocks, eight quartz blocks, 32 redstone and four diamonds.
* **Receiver tuning.** The Extreme receiver also takes one frame bank and one regulator. With a regulator bank instead, a Master Solar Hearth would have cost 11,513 inputs and 11,142 operations. The change saves 1,856 inputs, 704 firings, 768 press or compaction jobs and 192 hand rinses. Total operations fall to 9,094, or 2.73× Normal. The steam engine remains a playtest priority at 37 operations against five on Normal.
* **Gearing.** Eight stages share one cut of a pressure frame into eight bushings on Expert, two cuts on Extreme. The industrial mill packs sixteen compact mills containing eighty stages. Its total operation count rises by only 9% from Normal to Extreme. Direct gearbox recipes have to pay the same materials and leave the same spares as assembled stages and trains.

## What the numbers include

Each order begins with stock ingredients, including **smelted** ingots, and no intermediates. A unit is one item or bucketful. A log and a gold ingot each count as one, so compare the material lists before judging scarcity. Count each recipe run once, pay for whole batches and reuse spares across branches of the same order. Tools, fixtures, power generation, gathering, skill bonuses, optional rolls, trades and quest gifts are outside this repeat cost. Refillable containers are on hand. Fuel is budgeted separately below.

The chosen paths use oak, stone from cobble, iron nuggets from ingots, chutes where interchangeable with hoppers, and the furnace and smooth stone options for the receiver. A fiber mesh rinses four sand in running water for two quartz chips **and** one clay dust. Both enter a single cold basin compaction for one seal. These are the guaranteed hand-rinse yields. Powered processing can have different feed costs.

Before you have a mixer, hand craft each alloy from two andesite and two nuggets. After the mixer is up, each alloy takes one of each. As an alternative supply, a fiber mesh rinses four cobble into an andesite and a nugget together. Sourcing the 68 Normal refinery alloys that way would replace 68 andesite and eight ingots with 272 cobble and 68 extra rinses, or 136 seconds of cooldown. The Extreme order uses 72 alloys.

Startup equipment and one-time operating lessons are separate from the repeat bill. A placed 5 × 5 crafter pattern without corners needs the 21 crafters shown below for the first wheels. A running refinery's own square grid needs all 25 slots. The check walks the press → mixer → saw → crafter bootstrap before using those processes. It assumes access to power, tools and heated brass mixing. Stockpiling parts does not teach operating lessons.

## Capacity assumptions

The rates are **steady-state estimates** for independent, buffered workstations at 20 TPS and 64 RPM. Each active lane gets one worker or furnace. Assume uninterrupted heat, a staffed mesh, learned plans, baseline skills, separate stock access and no travel, switching or delivery delays. Actual builds will lose time to gaps and may gain from perks and sharing spares between orders.

* A Mixer Golem handles crafting, integration, mixing and large grids. A Press Golem makes sheets and compacts seals. An equipped Artisan strips logs, applies casings and cuts bushings. Each batch takes one start tick plus the ceiling of work divided by RPM. Work is at least 2,048, rising to 32 times processing duration or 256 per filled mechanical grid cell. At 64 RPM that is 33 ticks for an ordinary craft, 85 per wheel pair and 101 per bushing batch. Setup includes manual polishing, so the crafter row has no automated rate.
* One furnace smelt takes 200 ticks. With continuous 1,600-tick coal burns, 13 Normal firings need 1.625 coal equivalents and 93 Extreme firings need 11.625. Budget two and twelve coal respectively from cold. Heated brass mixes are listed separately because their heat source varies. Hand rinses have a 40-tick cooldown.
* Shaft demand for the first rate is 64 times the active impacts in SU/RPM. The mixer costs 4, press 8 and Artisan 24. Large recipes add a turning Advanced Refinery at 58 plus 25 crafters at 2 each. Together that is 9,216 SU, within one [Industrial Compact Water Mill](../waterwheel-gearing.md) at 16,384 SU. Reserve extra for transport, other stations and duplicated workers. This mechanical route requires no FE.
* Divide 1,200 ticks per minute by the busiest lane's ticks per order. The second rate splits that lane's work evenly in two, leaving the other loads intact. The Extreme refinery needs 18,600 furnace ticks, 9,476 mixer ticks and 7,128 press ticks. Adding a furnace cuts the furnace load to 9,300 per unit, making the mixer the next constraint. Rates are **orders** per minute, so multiply the conduit rate by eight for individual conduits.

For an Extreme Master Solar Hearth, 2,664 firings use 333 coal equivalents at full utilization. The furnace needs 444 minutes of work against 220 on Normal. Four furnaces reduce that load to 111 minutes each. With five furnaces the press becomes the limit at 123,552 ticks, or about 103 minutes per Hearth. This is sustained production with work in progress across orders. A first build from empty stock takes additional time.

Timing references include [process golems](../../demo/src/main/java/dev/mycraft/copperline/ProcessGolemEntity.java), [work planning](../../demo/src/main/java/dev/mycraft/copperline/WorkshopPlanner.java), [mechanical grids](../../demo/src/main/java/dev/mycraft/copperline/GridCrafting.java) and [hand rinses](../../demo/src/main/java/dev/mycraft/copperline/HandSifting.java).

## Verify and retune

Run these commands from the repository root with Python 3.11 or later. The ordinary check is offline.

```sh
python3 scripts/profile_costs.py --check
python3 -m unittest discover -s scripts -p profile_costs_test.py -v
python3 scripts/profile_costs.py --json
python3 scripts/profile_costs.py --write
```

The [script](../../scripts/profile_costs.py) selects each profile's replacements over the base recipes. The [native quantity table](../../scripts/fixtures/industrial_sources.json) covers the chosen Minecraft and Create recipes. To update it run `python3 scripts/profile_costs.py --refresh <client.jar> <create.jar> --write`. Refresh checks the Minecraft version and locked Create digest, then scans the jars for other producers of the replaced native items. Review the prose and raw lists whenever the numbers change.

The audit rejects missing or cyclic inputs on the selected routes, changed yields, unequal gear paths, unexpected alternative producers and authored recycling paths back to protected parts. It uses explicit ingredient choices and known recipe formats. Review additional packs, dynamic recipes and other tag substitutions separately. Remote machinery outside the tables treats a precision mechanism as acquired stock because its assembly has chance outcomes.

A drop in either total between tiers prompts review. Extreme compared with Normal also prompts review above 2× for the industrial mill, 3× for the Advanced Refinery or Master Solar Hearth and 4× for the Master Solar Panel, for either material units or operation count. These limits catch compounding during development. They never change a recipe in game.

<!-- generated by scripts/profile_costs.py -->
## Full orders

Cells show **inputs / operations**. The last column divides Extreme by Normal for each measure.

| Order | Easy | Normal | Expert | Extreme | Ratio |
| --- | ---: | ---: | ---: | ---: | ---: |
| 21 × Mechanical Crafter | 92 / 67 | 92 / 67 | 98 / 77 | 140 / 133 | 1.52× / 1.99× |
| 8 × Mill Gear Stage | 11 / 37 | 13 / 40 | 16 / 45 | 19 / 50 | 1.46× / 1.25× |
| 1 × Compact Water Mill | 24 / 55 | 27 / 59 | 30 / 64 | 33 / 69 | 1.22× / 1.17× |
| 1 × Industrial Compact Water Mill | 450 / 1068 | 473 / 1101 | 503 / 1151 | 533 / 1201 | 1.13× / 1.09× |
| 1 × Mechanical Pump | 7 / 10 | 7 / 10 | 11 / 12 | 14 / 17 | 2.00× / 1.70× |
| 1 × Steam Engine | 12 / 5 | 12 / 5 | 19 / 11 | 41 / 37 | 3.42× / 7.40× |
| 1 × Integrated Kiln | 21 / 12 | 37 / 23 | 45 / 34 | 93 / 87 | 2.51× / 3.78× |
| 1 × Solar Heat Receiver | 13 / 5 | 16 / 10 | 24 / 19 | 43 / 40 | 2.69× / 4.00× |
| 3 × Solar Thermal Panel | 7 / 4 | 10 / 9 | 18 / 18 | 37 / 39 | 3.70× / 4.33× |
| 1 × Master Solar Panel | 495 / 146 | 544 / 239 | 720 / 437 | 1138 / 899 | 2.09× / 3.76× |
| 1 × Master Solar Hearth | 3997 / 2474 | 4473 / 3334 | 6009 / 5062 | 9657 / 9094 | 2.16× / 2.73× |
| 8 × Copperline Conduit | 11 / 12 | 13 / 14 | 18 / 18 | 40 / 44 | 3.08× / 3.14× |
| 1 × Paired Roll Crusher | 25 / 28 | 31 / 41 | 37 / 49 | 82 / 107 | 2.65× / 2.61× |
| 1 × Quarry Refinery | 35 / 46 | 40 / 58 | 52 / 74 | 142 / 190 | 3.55× / 3.28× |
| 1 × Refinery Works | 93 / 113 | 103 / 137 | 129 / 175 | 317 / 406 | 3.08× / 2.96× |
| 1 × Advanced Refinery | 183 / 219 | 213 / 258 | 254 / 311 | 543 / 656 | 2.55× / 2.54× |

## Material lists

Each row starts with empty intermediate storage.

| Order | Mode | From stock |
| --- | --- | --- |
| integrated kiln | Easy | 8 × cobblestone, 2 × copper ingot, 5 × iron ingot, 6 × oak log |
| integrated kiln | Normal | 8 × cobblestone, 2 × copper ingot, 15 × iron ingot, 12 × oak log |
| integrated kiln | Expert | 9 × cobblestone, 2 × copper ingot, 17 × iron ingot, 12 × oak log, 5 × sand |
| integrated kiln | Extreme | 14 × cobblestone, 10 × copper ingot, 27 × iron ingot, 12 × oak log, 30 × sand |
| solar thermal panel | Easy | 1 × zinc ingot, 2 × copper ingot, 1 × iron ingot, 3 × sand |
| solar thermal panel | Normal | 1 × zinc ingot, 2 × andesite, 2 × copper ingot, 2 × iron ingot, 3 × sand |
| solar thermal panel | Expert | 1 × zinc ingot, 2 × andesite, 1 × cobblestone, 2 × copper ingot, 4 × iron ingot, 8 × sand |
| solar thermal panel | Extreme | 1 × zinc ingot, 2 × andesite, 3 × cobblestone, 5 × copper ingot, 10 × iron ingot, 16 × sand |
| copperline conduit | Easy | 4 × andesite, 5 × copper ingot, 1 × iron ingot, 1 × redstone |
| copperline conduit | Normal | 4 × andesite, 7 × copper ingot, 1 × iron ingot, 1 × redstone |
| copperline conduit | Expert | 4 × andesite, 6 × copper ingot, 3 × iron ingot, 1 × redstone, 4 × sand |
| copperline conduit | Extreme | 4 × andesite, 3 × cobblestone, 10 × copper ingot, 9 × iron ingot, 1 × redstone, 13 × sand |
| mechanical crafter | Easy | 4 × zinc ingot, 4 × copper ingot, 7 × iron ingot, 14 × oak log, 7 × quartz, 56 × redstone |
| mechanical crafter | Normal | 4 × zinc ingot, 4 × copper ingot, 7 × iron ingot, 14 × oak log, 7 × quartz, 56 × redstone |
| mechanical crafter | Expert | 4 × zinc ingot, 6 × copper ingot, 11 × iron ingot, 14 × oak log, 7 × quartz, 56 × redstone |
| mechanical crafter | Extreme | 4 × zinc ingot, 20 × copper ingot, 39 × iron ingot, 14 × oak log, 7 × quartz, 56 × redstone |
| quarry refinery | Easy | 21 × andesite, 3 × cobblestone, 6 × iron ingot, 5 × oak log |
| quarry refinery | Normal | 23 × andesite, 3 × cobblestone, 6 × iron ingot, 8 × oak log |
| quarry refinery | Expert | 23 × andesite, 3 × cobblestone, 4 × copper ingot, 14 × iron ingot, 8 × oak log |
| quarry refinery | Extreme | 4 × zinc ingot, 27 × andesite, 11 × cobblestone, 20 × copper ingot, 38 × iron ingot, 10 × oak log, 32 × sand |
| advanced refinery | Easy | 63 × andesite, 8 × clay ball, 4 × cobbled deepslate, 12 × cobblestone, 12 × copper ingot, 47 × iron ingot, 2 × lava bucket, 33 × oak log, 2 × water bucket |
| advanced refinery | Normal | 68 × andesite, 8 × clay ball, 4 × cobbled deepslate, 12 × cobblestone, 14 × copper ingot, 58 × iron ingot, 2 × lava bucket, 44 × oak log, 1 × sand, 2 × water bucket |
| advanced refinery | Expert | 1 × zinc ingot, 68 × andesite, 8 × clay ball, 4 × cobbled deepslate, 14 × cobblestone, 22 × copper ingot, 74 × iron ingot, 2 × lava bucket, 45 × oak log, 14 × sand, 2 × water bucket |
| advanced refinery | Extreme | 7 × zinc ingot, 72 × andesite, 8 × clay ball, 4 × cobbled deepslate, 43 × cobblestone, 72 × copper ingot, 142 × iron ingot, 2 × lava bucket, 48 × oak log, 143 × sand, 2 × water bucket |
| master solar panel | Easy | 22 × zinc ingot, 44 × copper ingot, 4 × diamond, 16 × glowstone dust, 22 × iron ingot, 153 × lapis lazuli, 64 × quartz, 104 × redstone, 66 × sand |
| master solar panel | Normal | 22 × zinc ingot, 44 × andesite, 44 × copper ingot, 4 × diamond, 16 × glowstone dust, 27 × iron ingot, 153 × lapis lazuli, 64 × quartz, 104 × redstone, 66 × sand |
| master solar panel | Expert | 22 × zinc ingot, 44 × andesite, 22 × cobblestone, 44 × copper ingot, 4 × diamond, 16 × glowstone dust, 71 × iron ingot, 153 × lapis lazuli, 64 × quartz, 104 × redstone, 176 × sand |
| master solar panel | Extreme | 22 × zinc ingot, 44 × andesite, 66 × cobblestone, 110 × copper ingot, 4 × diamond, 16 × glowstone dust, 203 × iron ingot, 153 × lapis lazuli, 64 × quartz, 104 × redstone, 352 × sand |
| master solar hearth | Easy | 128 × zinc ingot, 64 × andesite, 896 × cobblestone, 1504 × copper ingot, 4 × diamond, 432 × glowstone dust, 200 × iron ingot, 153 × lapis lazuli, 32 × quartz, 32 × redstone, 552 × sand |
| master solar hearth | Normal | 128 × zinc ingot, 320 × andesite, 896 × cobblestone, 1632 × copper ingot, 4 × diamond, 432 × glowstone dust, 292 × iron ingot, 153 × lapis lazuli, 32 × quartz, 32 × redstone, 552 × sand |
| master solar hearth | Expert | 128 × zinc ingot, 320 × andesite, 1088 × cobblestone, 1632 × copper ingot, 4 × diamond, 432 × glowstone dust, 676 × iron ingot, 153 × lapis lazuli, 32 × quartz, 32 × redstone, 1512 × sand |
| master solar hearth | Extreme | 128 × zinc ingot, 320 × andesite, 1472 × cobblestone, 2208 × copper ingot, 4 × diamond, 432 × glowstone dust, 1828 × iron ingot, 153 × lapis lazuli, 32 × quartz, 32 × redstone, 3048 × sand |
| industrial compact water mill | Easy | 152 × andesite, 17 × iron ingot, 276 × oak log, 5 × water bucket |
| industrial compact water mill | Normal | 172 × andesite, 20 × iron ingot, 276 × oak log, 5 × water bucket |
| industrial compact water mill | Expert | 172 × andesite, 10 × copper ingot, 40 × iron ingot, 276 × oak log, 5 × water bucket |
| industrial compact water mill | Extreme | 172 × andesite, 20 × copper ingot, 60 × iron ingot, 276 × oak log, 5 × water bucket |

## Repeat production

Orders per minute with one of each lane, then two of the busiest lane. The pressure column counts sheet presses and basin compactions together. Fire counts furnace items. Heat counts heated brass mixes. Depth counts the longest chain of recipes from stock.

| Order | Mode | Depth | Pressure | Fire | Heat | Rinses | SU | Busiest | One | Two |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | --- | ---: | ---: |
| integrated kiln | Easy | 4 | 0 | 0 | 0 | 0 | 256 | Mixer | 3.030 | 6.061 |
| integrated kiln | Normal | 4 | 0 | 0 | 0 | 0 | 256 | Mixer | 1.581 | 3.162 |
| integrated kiln | Expert | 4 | 5 | 3 | 0 | 1 | 768 | Mixer | 1.455 | 2.000 |
| integrated kiln | Extreme | 5 | 28 | 18 | 0 | 6 | 768 | Furnace | 0.333 | 0.667 |
| solar thermal panel | Easy | 2 | 0 | 3 | 0 | 0 | 256 | Furnace | 2.000 | 4.000 |
| solar thermal panel | Normal | 3 | 2 | 3 | 0 | 0 | 768 | Furnace | 2.000 | 4.000 |
| solar thermal panel | Expert | 4 | 5 | 6 | 0 | 1 | 768 | Furnace | 1.000 | 2.000 |
| solar thermal panel | Extreme | 4 | 16 | 10 | 0 | 3 | 768 | Furnace | 0.600 | 1.200 |
| copperline conduit | Easy | 4 | 4 | 0 | 0 | 0 | 768 | Mixer | 4.545 | 9.091 |
| copperline conduit | Normal | 4 | 6 | 0 | 0 | 0 | 768 | Mixer | 4.545 | 6.061 |
| copperline conduit | Expert | 4 | 8 | 0 | 0 | 1 | 768 | Mixer | 4.040 | 4.545 |
| copperline conduit | Extreme | 4 | 20 | 7 | 0 | 3 | 768 | Furnace | 0.857 | 1.714 |
| quarry refinery | Easy | 6 | 2 | 3 | 0 | 0 | 9216 | Mixer | 0.994 | 1.988 |
| quarry refinery | Normal | 7 | 2 | 3 | 0 | 0 | 9216 | Mixer | 0.816 | 1.632 |
| quarry refinery | Expert | 7 | 14 | 3 | 0 | 0 | 9216 | Mixer | 0.749 | 1.497 |
| quarry refinery | Extreme | 7 | 66 | 19 | 4 | 8 | 9216 | Furnace | 0.316 | 0.411 |
| advanced refinery | Easy | 8 | 32 | 12 | 0 | 0 | 9216 | Mixer | 0.239 | 0.478 |
| advanced refinery | Normal | 9 | 34 | 13 | 0 | 0 | 9216 | Mixer | 0.200 | 0.399 |
| advanced refinery | Expert | 9 | 64 | 18 | 1 | 3 | 9216 | Mixer | 0.184 | 0.333 |
| advanced refinery | Extreme | 9 | 216 | 93 | 7 | 31 | 9216 | Furnace | 0.065 | 0.127 |
| master solar panel | Easy | 5 | 0 | 66 | 0 | 0 | 256 | Furnace | 0.091 | 0.182 |
| master solar panel | Normal | 6 | 44 | 66 | 0 | 0 | 768 | Furnace | 0.091 | 0.182 |
| master solar panel | Expert | 7 | 110 | 132 | 0 | 22 | 768 | Furnace | 0.045 | 0.091 |
| master solar panel | Extreme | 7 | 352 | 220 | 0 | 66 | 768 | Furnace | 0.027 | 0.055 |
| master solar hearth | Easy | 7 | 608 | 1192 | 0 | 0 | 768 | Furnace | 0.00503 | 0.01007 |
| master solar hearth | Normal | 7 | 1056 | 1320 | 0 | 0 | 768 | Furnace | 0.00455 | 0.00909 |
| master solar hearth | Expert | 8 | 1632 | 1896 | 0 | 192 | 768 | Furnace | 0.00316 | 0.00633 |
| master solar hearth | Extreme | 8 | 3744 | 2664 | 0 | 576 | 768 | Furnace | 0.00225 | 0.00450 |
| industrial compact water mill | Easy | 9 | 0 | 0 | 0 | 0 | 1792 | Mixer | 0.038 | 0.075 |
| industrial compact water mill | Normal | 9 | 0 | 0 | 0 | 0 | 1792 | Mixer | 0.036 | 0.073 |
| industrial compact water mill | Expert | 9 | 30 | 0 | 0 | 0 | 2304 | Mixer | 0.036 | 0.072 |
| industrial compact water mill | Extreme | 9 | 60 | 0 | 0 | 0 | 2304 | Mixer | 0.036 | 0.072 |
