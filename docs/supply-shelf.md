# Ada’s supply shelf

Ada lists **102 parcels in eight sections**. Easy and Normal can unlock
all of them. Expert offers 48 and Extreme offers 34. See
[shop difficulty](shop-difficulty.md) for production requirements and
mode prices. This page gives the **Normal** price basis.
Open **Ada’s Supply Shelf** in the quest book or `/coppermine shop` in chat.
The book, chat commands, and JEI listings read the same
[catalog](../coppermine/src/main/resources/data/coppermine/copperline/shop.json).

See the [native and catalog validation](evidence/general-skills-and-supply-shelf/README.md)
for preserved identities, purchase checks, exact recipe accounting and rendered review evidence.

## Find supplies by purpose

| Section | Command | Offers | What belongs here |
|---|---|---:|---|
| Essentials & Recovery | `/coppermine shop supplies` | 4 | Bread, torches, a water bucket, and the Mess Tin |
| Growing & Forestry | `/coppermine shop growing` | 7 | Saplings, seeds, dirt, bone meal, and growing pots |
| Building & Bulk | `/coppermine shop building` | 5 | Cobblestone, andesite, deepslate, netherrack, and obsidian |
| Parts & Kinetics | `/coppermine shop parts` | 28 | Shafts, cogs, cases, alloys, gearboxes, gear trains, pipes, transfer fittings, and crucible cores |
| Equipment & Storage | `/coppermine shop tools` | 5 | Survey Cord, Fiber Mesh, Barrel Drawer, Work Belt, and Belt Terminal |
| Machines & Power | `/coppermine shop machines` | 26 | Water power, processing machines, thermal equipment, and freight |
| Golems & Automation | `/coppermine shop golems` | 5 | Assembly, Gardener, Mixer, Press, and Artisan Golems |
| Metals & Gems | `/coppermine shop materials` | 22 | The existing ten ingot/sheet families, diamond, and emerald |

The old `supplies`, `tools`, `machines`, and `materials` command names remain
valid. `/coppermine shop all` lists the entire catalog. Purchase routes still
use `/coppermine shop buy <offer-id>` independently of section placement.

Existing item IDs, parcel sizes, commands, stock facts and quest IDs survive
a profile change. The [81-offer snapshot](../scripts/fixtures/shop-baseline-11607c8.json)
and [original identity snapshot](../scripts/fixtures/shop-identities-11607c8.json)
protect those identities. The current server checks the buyer's own gates
and price for every transaction. A previously revealed card stays visible.

## Immediate recovery supplies

These parcels require no discovery, rank, or advancement:

| Supply | Parcel | Price | Section |
|---|---:|---:|---|
| Oak Sapling | 1 | 4 XP | Growing & Forestry |
| Wheat Seeds | 1 | 2 XP | Growing & Forestry |
| Dirt | 1 | 2 XP | Growing & Forestry |
| Water Bucket | 1 | 32 XP | Essentials & Recovery |

A player can replace a lost last sapling, seed, soil block, or water source
with spendable XP. Existing bread, torch, cobblestone, and andesite offers
also retain immediate access. Emerald remains immediate on Metals & Gems
except in Extreme. Lava buckets are not added. The Stone Crucible and all old
lava-production witnesses retain their existing progression.

Prices are ordinary Minecraft experience **points**, shared with enchanting
and General abilities. Permanent skill practice is not a shop currency.
`[Buy]` purchases one parcel, `[×4]` requests four parcels, and `[Stack]`
requests enough complete parcels to fill one item stack. A two-item parcel
therefore gives eight items through `[×4]`; its tooltip states that quantity.
The server checks permission, XP, and room before each complete parcel, and
bulk purchases stop at the first unaffordable or unstowable parcel. A water
bucket is unstackable, so its `[Stack]` action requests one bucket.

## New parts and replacement mills

The additions are all six Compound Gearbox ratios, the Omni Shaft Gearbox,
Mill Gear Stage, Five-Stage Gear Train, Six-Stage Gear Train, and the advanced
and industrial tiers of both compact and heavy water mills.

These parts and replacement mills now require acquisition of each exact
item. Gear stages and trains also require **Building 2**, matching their shaft and
cogwheel inputs. Compound Gearboxes require **Building 3**, matching access
to the Andesite Casing, and the two-stage gear train lesson that opens their
Project Table plans (#268). The Omni Shaft Gearbox uses the existing **geared
waterwheel line** witness required for its two ordinary Gearbox inputs.

Each new advanced or industrial water mill requires **first acquisition of
that exact mill item**. Skill ranks, shared quest progress, a weaker mill,
or inherited fabrication receipts cannot replace that acquisition. Its
personal discovery remains after consumption and across saved reloads.
The existing discovery service also recognizes real inventory/cursor stock
and held or equipped Work Belt stock when reconciling an older save.

The Omni Gearshift Gearbox remains craftable through its existing recipe.
It is not added to the shop in this change because its Create Gearshift
requires redstone, which has no established shop XP value. No reagent price
or wood value is invented to fill more catalog rows.

## Exact Normal prices for gears and mills

The new machine and component prices obey:

```text
net recipe cost = sum(ingredient quantity × ingredient unit XP)
                  − sum(returned container quantity × container unit XP)
unit XP = net recipe cost / recipe output count
```

The [pricing manifest](../coppermine/src/main/resources/data/coppermine/copperline/shop_pricing.json)
names the actual recipes and explicit catalog anchors. The
[auditor](../scripts/shop_pricing.py) reads their live JSON ingredient
multiplicities and output counts, follows each new component recursively,
and uses exact rational arithmetic. Every alternative compound-gearbox
recipe must agree, including conversions from gear stages and completed
five-/six-stage trains. Adding a competing recipe requires an explicit
pricing review.

Recursion ends at these existing catalog units:

| Existing ingredient | Established shop parcel | XP per item |
|---|---|---:|
| Shaft | 8 for 12 XP | 1.5 |
| Cogwheel | 4 for 12 XP | 3 |
| Large Cogwheel | 4 for 16 XP | 4 |
| Andesite Casing | 2 for 18 XP | 9 |
| Gearbox | 1 for 24 XP | 24 |
| Compact Water Mill | 1 for 144 XP | 144 |
| Heavy Water Mill | 1 for 200 XP | 200 |
| Iron Ingot | 1 for 8 XP | 8 |

The new Water Bucket recovery parcel supplies the remaining explicit anchor
at **32 XP**. Historical anchors are not repriced through their own recipes:
the established Gearbox, for example, still costs 24 XP. Recipe parity is
measured per actual ingredient unit; purchasing full old bulk parcels can
leave unused ingredients for later work.

Half-point values stay exact through the **smallest whole-XP parcel**. A
4× Compound Gearbox costs 27.5 XP per item, so the shop sells **two for
55 XP**. Its price is not rounded to 27 or 28. The same rule gives two
16× boxes for 89 XP, two 64× boxes for 123 XP, two gear stages for 17 XP,
and two five-stage trains for 85 XP.

### Returned water buckets

Minecraft 1.21.1’s actual bucket recipe is **three iron ingots → one bucket**,
so an empty returned bucket retains `3 × 8 = 24 XP` of ingredient value.
The [pinned recipe evidence](../scripts/fixtures/minecraft-bucket-1.21.1.json)
is taken from the native Minecraft resource jar and is checked against that
jar whenever it is available. Native tests also read the loaded recipe and
check its actual output and remainder behavior.

Each water-bucket input therefore contributes `32 − 24 = 8 XP` of net
consumed value to a mill. The Project Table actually returns one empty
bucket for compact upgrades and three for heavy upgrades; these credits
are included in the following sums. They do not create a bucket shop offer
or a sell-back payment.

| Mill | Gross ingredient XP | Returned buckets | Credit | Exact net price |
|---|---:|---:|---:|---:|
| Advanced Compact Water Mill | `4 × 144 + 4 × 24 + 32 = 704` | 1 | 24 XP | **680 XP** |
| Advanced Heavy Water Mill | `4 × 200 + 2 × 24 + 3 × 32 = 944` | 3 | 72 XP | **872 XP** |
| Industrial Compact Water Mill | `4 × 680 + 4 × 24 + 32 = 2848` | 1 | 24 XP | **2824 XP** |
| Industrial Heavy Water Mill | `4 × 872 + 2 × 24 + 3 × 32 = 3632` | 3 | 72 XP | **3560 XP** |

### Complete recipe audit

The following table includes every actual recipe alternative for all 14
gear and mill offers. Numbers in parentheses are ingredient unit XP. Gross
input XP minus the returned bucket credit, divided by recipe output,
always equals the listed shop parcel’s unit price.

| Offer / actual recipe | Ingredient XP sum | Returned bucket credit | Recipe output | Shop parcel | Gate |
|---|---|---:|---:|---|---|
| Mill Gear Stage · [mill_gear_stage](../coppermine/src/main/resources/data/coppermine/recipe/mill_gear_stage.json) | 1 × Cogwheel (3) + 1 × Large Cogwheel (4) + 1 × Shaft (1.5) = **8.5** | 0 | 1 | **2 for 17 XP** | Reach Building 2 and obtain this item |
| Five-Stage Gear Train · [five_stage_gear_train](../coppermine/src/main/resources/data/coppermine/recipe/five_stage_gear_train.json) | 5 × Mill Gear Stage (8.5) = **42.5** | 0 | 1 | **2 for 85 XP** | Reach Building 2 and obtain this item |
| Six-Stage Gear Train · [six_stage_gear_train](../coppermine/src/main/resources/data/coppermine/recipe/six_stage_gear_train.json) | 1 × Five-Stage Gear Train (42.5) + 1 × Mill Gear Stage (8.5) = **51** | 0 | 1 | **1 for 51 XP** | Reach Building 2 and obtain this item |
| Compound Gearbox (2×) · [integration/compound_gearbox](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox.json) | 2 × Shaft (1.5) + 1 × Large Cogwheel (4) + 1 × Andesite Casing (9) + 1 × Cogwheel (3) = **19** | 0 | 1 | **1 for 19 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Compound Gearbox (2×) · [integration/compound_gearbox_from_stage](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_from_stage.json) | 1 × Shaft (1.5) + 1 × Andesite Casing (9) + 1 × Mill Gear Stage (8.5) = **19** | 0 | 1 | **1 for 19 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Compound Gearbox (4×) · [integration/compound_gearbox_2](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_2.json) | 1 × Shaft (1.5) + 1 × Large Cogwheel (4) + 1 × Compound Gearbox (2×) (19) + 1 × Cogwheel (3) = **27.5** | 0 | 1 | **2 for 55 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Compound Gearbox (4×) · [integration/compound_gearbox_2_from_stage](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_2_from_stage.json) | 1 × Compound Gearbox (2×) (19) + 1 × Mill Gear Stage (8.5) = **27.5** | 0 | 1 | **2 for 55 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Compound Gearbox (8×) · [integration/compound_gearbox_3](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_3.json) | 1 × Shaft (1.5) + 1 × Large Cogwheel (4) + 1 × Compound Gearbox (4×) (27.5) + 1 × Cogwheel (3) = **36** | 0 | 1 | **1 for 36 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Compound Gearbox (8×) · [integration/compound_gearbox_3_from_stage](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_3_from_stage.json) | 1 × Compound Gearbox (4×) (27.5) + 1 × Mill Gear Stage (8.5) = **36** | 0 | 1 | **1 for 36 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Compound Gearbox (16×) · [integration/compound_gearbox_4](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_4.json) | 1 × Shaft (1.5) + 1 × Large Cogwheel (4) + 1 × Compound Gearbox (8×) (36) + 1 × Cogwheel (3) = **44.5** | 0 | 1 | **2 for 89 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Compound Gearbox (16×) · [integration/compound_gearbox_4_from_stage](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_4_from_stage.json) | 1 × Compound Gearbox (8×) (36) + 1 × Mill Gear Stage (8.5) = **44.5** | 0 | 1 | **2 for 89 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Compound Gearbox (32×) · [integration/compound_gearbox_5](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_5.json) | 1 × Shaft (1.5) + 1 × Large Cogwheel (4) + 1 × Compound Gearbox (16×) (44.5) + 1 × Cogwheel (3) = **53** | 0 | 1 | **1 for 53 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Compound Gearbox (32×) · [integration/compound_gearbox_5_from_stage](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_5_from_stage.json) | 1 × Compound Gearbox (16×) (44.5) + 1 × Mill Gear Stage (8.5) = **53** | 0 | 1 | **1 for 53 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Compound Gearbox (32×) · [integration/compound_gearbox_5_from_train](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_5_from_train.json) | 1 × Five-Stage Gear Train (42.5) + 1 × Andesite Casing (9) + 1 × Shaft (1.5) = **53** | 0 | 1 | **1 for 53 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Compound Gearbox (64×) · [integration/compound_gearbox_6](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_6.json) | 1 × Shaft (1.5) + 1 × Large Cogwheel (4) + 1 × Compound Gearbox (32×) (53) + 1 × Cogwheel (3) = **61.5** | 0 | 1 | **2 for 123 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Compound Gearbox (64×) · [integration/compound_gearbox_6_from_stage](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_6_from_stage.json) | 1 × Compound Gearbox (32×) (53) + 1 × Mill Gear Stage (8.5) = **61.5** | 0 | 1 | **2 for 123 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Compound Gearbox (64×) · [integration/compound_gearbox_6_from_train](../coppermine/src/main/resources/data/coppermine/recipe/integration/compound_gearbox_6_from_train.json) | 1 × Six-Stage Gear Train (51) + 1 × Andesite Casing (9) + 1 × Shaft (1.5) = **61.5** | 0 | 1 | **2 for 123 XP** | Show Ada a two-stage gear train, reach Building 3 and obtain this item |
| Omni Shaft Gearbox · [omni_gearbox](../coppermine/src/main/resources/data/coppermine/recipe/omni_gearbox.json) | 2 × Gearbox (24) = **48** | 0 | 1 | **1 for 48 XP** | Measure a geared waterwheel line and obtain this item |
| Advanced Compact Water Mill · [integration/advanced_compact_water_mill](../coppermine/src/main/resources/data/coppermine/recipe/integration/advanced_compact_water_mill.json) | 4 × Compact Water Mill (144) + 4 × Gearbox (24) + 1 × Water Bucket (32) = **704** | 24 | 1 | **1 for 680 XP** | Obtain your first Advanced Compact Water Mill |
| Advanced Heavy Water Mill · [integration/advanced_heavy_water_mill](../coppermine/src/main/resources/data/coppermine/recipe/integration/advanced_heavy_water_mill.json) | 4 × Heavy Water Mill (200) + 3 × Water Bucket (32) + 2 × Gearbox (24) = **944** | 72 | 1 | **1 for 872 XP** | Obtain your first Advanced Heavy Water Mill |
| Industrial Compact Water Mill · [integration/industrial_compact_water_mill](../coppermine/src/main/resources/data/coppermine/recipe/integration/industrial_compact_water_mill.json) | 4 × Advanced Compact Water Mill (680) + 4 × Gearbox (24) + 1 × Water Bucket (32) = **2848** | 24 | 1 | **1 for 2824 XP** | Obtain your first Industrial Compact Water Mill |
| Industrial Heavy Water Mill · [integration/industrial_heavy_water_mill](../coppermine/src/main/resources/data/coppermine/recipe/integration/industrial_heavy_water_mill.json) | 4 × Advanced Heavy Water Mill (872) + 3 × Water Bucket (32) + 2 × Gearbox (24) = **3632** | 72 | 1 | **1 for 3560 XP** | Obtain your first Industrial Heavy Water Mill |

## Validation and maintenance

The standard quest generator now checks price parity before building,
checking, previewing, or exporting its managed resources:

```sh
python scripts/quests.py build
python scripts/quests.py check
python scripts/shop_pricing.py
python -m unittest discover -s scripts -p '*shop*test.py'
python -m unittest discover -s scripts -p 'quests_test.py'
```

`python scripts/shop_pricing.py table` regenerates the complete audit table.
The regression suite compares all 81 old offers against the fixed baseline,
all 81 original quest/task identities and four old section identities,
and all 98 original shop advancements. It also checks every purchase route,
shared section labels, immediate recovery availability, exact acquisition
for replacement mills, and the minimal rational parcels. Mutating ingredient
counts, output counts, bucket value, an unknown reagent, or an unreviewed
recipe alternative makes the pricing audit fail.

[MiningShopGameTests](../coppermine/src/testmod/java/dev/zythis/coppermine/MiningShopGameTests.java)
adds native coverage for recovery purchases, exact XP debits, full-inventory
refusal, partial bulk purchases, complete two-item parcels, unstackable water
buckets, component access, exact mill discovery, and persistence. It checks
all 22 new live recipe alternatives plus the native bucket recipe, and
performs all four mill fabrications through a real Project Table to verify
that their credited buckets are actually returned.

The shared wallet continues to read the spendable level/bar, not historical
`totalExperience`. Native XP grants can accumulate tiny float errors while
crossing levels; the near-integer normalization is bounded at **0.001 XP**
regardless of level. Native regression cases cover whole-point grants and
debits alongside genuine post-enchantment half-point and high-level
quarter-point remainders.
