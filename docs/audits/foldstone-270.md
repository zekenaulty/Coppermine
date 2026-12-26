# Early Foldstone and the cost of a portable workshop

[Owner decision for #270](https://github.com/zekenaulty/Coppermine/issues/270#issuecomment-8083164464) · [Source snapshot](https://github.com/zekenaulty/Coppermine/tree/a694008d5f88963d7bbf66024ed7c28b7277a33a)

**One four-cobble rinse pays for the full fitting.** The belt and the spare table still need copper. Keep the proposed copper wash and kelp offer out of this change. The wash could substantially shorten copper gathering by hand on harder profiles. Kelp is already renewable on every supplied homestead, though losing the last plant is a real recovery problem.

This is a recipe audit and an offline probability calculation with stock settings. The numbers below measure inputs and chances. They cannot establish travel time, crop growth, equipment handling or the outcome of a fresh client run.

## What the opening needs

1. Make a [Fiber Mesh](../../coppermine/src/main/resources/data/coppermine/recipe/fiber_mesh_from_straw.json) in a 3×3 grid with four sticks and four wheat or [four string](../../coppermine/src/main/resources/data/coppermine/recipe/fiber_mesh.json). Hold the mesh and put four cobblestone in the other hand. Rinse in horizontal flow below a water source. No belt, placed Project Table or large mechanical grid is required.
2. All [seven meshes](../../coppermine/src/main/resources/data/coppermine/recipe/sifting) give at least one andesite and one iron nugget from cobble. [Hand sifting](../../coppermine/src/main/java/dev/zythis/coppermine/HandSifting.java) delivers a grain on the first successful Survival rinse of any valid feed, including for players with the old first-sift fact. Sand or gravel first? Rinse cobble next for the binding materials. Crouching on a cobble rinse produces another grain. A full destination that cannot accept the grain leaves the handful unspent.
3. Combine [one grain, one andesite and one iron nugget](../../coppermine/src/main/resources/data/coppermine/recipe/foldstone_fitting.json) in a 2×2 grid. This leaves the mesh intact. Allow nine handfuls instead of eight to cover the fitting **and** the first four andesite alloy. That is 36 cobble and eight shared 40-tick intervals, or 16 seconds of cooldown at 20 TPS.
4. Make a [Work Belt](../../coppermine/src/main/resources/data/coppermine/recipe/work_belt.json) with three copper ingots, two leather and one string. [Spin two flax fibres](../../coppermine/src/main/resources/data/coppermine/recipe/spin_flax.json) for two string. [Eight more fibres and two dried kelp](../../coppermine/src/main/resources/data/coppermine/recipe/uncured_leather_from_flax.json) supply two uncured leathers. Drying the kelp and [curing the leather](../../coppermine/src/main/resources/data/coppermine/recipe/smelting/cured_leather.json) cost four furnace operations. [Mature flax](../../coppermine/src/main/resources/data/coppermine/loot_table/blocks/flax.json) returns a seed and one or two fibres. Allow five to ten ripe harvests.
5. Keep a placed station and make a spare [Project Table](../../coppermine/src/main/resources/data/coppermine/recipe/project_table.json). Each costs one copper ingot, two planks, a barrel and a Crafting Table. Starting from planks, 15 make one table or 27 make two, allowing for batches of six slabs. Keep a separate working grid until the host is placed. A [Barrel Drawer](../../coppermine/src/main/resources/data/coppermine/recipe/barrel_drawer.json) costs a barrel, an ingot of copper and two iron nuggets. It is optional.
6. [Seat the fitting once and add the spare table](../belt-workshop.md#fit-a-project-table). A direct refinery also needs Toolmaking. [The socket belongs to the belt](../../coppermine/src/main/java/dev/zythis/coppermine/BeltWorkshop.java), including legacy workshops. A gift does not certify a hand sift. [Four copper nuggets](../../coppermine/src/main/java/dev/zythis/coppermine/FoldstoneReward.java) come automatically on a player's first personal discovery. No XP shop purchase, team claim, combat, pearl, Eye or second world pays for the fitting.

## Routes by start and profile

The [world presets](../../coppermine/src/main/resources/data/coppermine/worldgen/world_preset), [spawn logic](../../coppermine/src/main/java/dev/zythis/coppermine/WorldStarts.java) and [Hub choices](../../coppermine/src/main/java/dev/zythis/coppermine/HubContent.java) give eight regular routes. The Last Siding is an optional prepared map. Industrial difficulty is separate from Minecraft Peaceful.

| Start | Ways in | Supplies for the first mesh and workshop | Copper ingots |
| --- | --- | --- | ---: |
| Sky Island | Direct or Hub | Oak and wheat, Cobbleforge, spring and bucket. Dig a shallow inland channel. | 4 |
| Stone Block | Direct or Hub | Lit farm, oak, spring and forge. Stone in the walls also supplies cobble. | 4 |
| Ocean World | Direct or Hub | Workshop, farm and spring. Aim downstream of the poured bucket. Still seawater fails. | 4 |
| Wilds | Hub | The workshop is inside the fort, the growing beds and forge outside. | 4 |
| Default, ordinary terrain | Direct | Gather wood and stone, grow wheat, divert surface water. Find kelp or use local leather. Craft both tables. | 5 |
| [The Last Siding](../../scripts/skyblock_trial.py) | Trial map | Four ripe wheat, oak, flowing trench, lava bucket and one kelp. Make cobble, propagate kelp and craft both tables. | 5 |

[StartBuilder](../../coppermine/src/main/java/dev/zythis/coppermine/StartBuilder.java) provides the same core workshops, eight wheat seeds, two flax seeds and two kelp at the four homesteads. Initial wheat ages vary. Neither the [first-home companion and Omni-Tool rules](../world-starts.md#sharing-the-first-workshop) nor the presence of a village affect the fitting. Use the chosen home after Hub selection. On Default or the trial map, [one leaf block and one wheat seed](../../coppermine/src/main/resources/data/coppermine/recipe/sort_flax_seeds.json) make a flax seed. Making shears costs two iron ingots, covered by 18 extra cobble rinses. Seed recovery costs 2 XP on [the Supply Shelf](../supply-shelf.md#immediate-recovery-supplies). Normal growth and access to the site are assumed.

The [three profile overlays](../../coppermine/src/main/resources/data/coppermine/industrial_profiles) have no substitutions for these belt, table, mesh, hand feed, fitting or flax recipes. All four modes have the same material path. Only Easy and Normal offer the [team's early Crushing Wheels](../../coppermine/content/chapters/04-assay.json). After a mill run and the nine-iron-fines lesson, [crushing one gravel](../../coppermine/src/main/resources/data/create/recipe/crushing/gravel.json) guarantees one unit of Copper Fines. [Nine fines](../../coppermine/src/main/resources/data/coppermine/recipe/packing/copper_fines_pile.json) [smelt to one ingot](../../coppermine/src/main/resources/data/coppermine/recipe/smelting/copper_fines_pile.json). This is an alternative for an eligible team. Expert and Extreme require building the wheels. Their [pre-wheel parts](prewheel-redstone-432.md) already use copper. A stocked machine line cannot prove a reliable first copper on a new island.

## Experiment 1 · An optional copper wash

**Question.** Would replacing a Fiber Mesh gravel rinse's quartz chip and 25% flint roll with one guaranteed copper nugget just protect unlucky starts?

**Baseline.** One cycle means four separate eligible stone-pick cuts for cobble and one paid cobble rinse on distinct ticks. Start at zero practice and keep every find. Count the four-nugget parcel once. Ignore purchases, other quest rewards, ore veins, workers, talent bonuses and extra forge gravel. Credit one ingot per raw copper after smelting. The result is expressed in planning units of nine nuggets per ingot. The [locked Create 6.0.10](../../coppermine/mods.lock.json) recipes checked were `crafting/materials/copper_ingot` and `crafting/kinetics/belt_connector`.

| Mode | Raw copper first possible at Mining rank | Cycles to 4 ingots, median / 95th | At least 4 by 32 cycles | Cycles to 5 ingots, median / 95th | At least 5 by 41 cycles |
| --- | ---: | ---: | ---: | ---: | ---: |
| Easy | 3 | 33 / 56 | 48.60% | 36 / 63 | 65.21% |
| Normal | 4 | 44 / 67 | 14.40% | 53 / 75 | 17.28% |
| Expert | 5 | 44 / 68 | 14.40% | 53 / 79 | 17.28% |
| Extreme | Disabled in pockets | 44 / 68 | 14.40% | 53 / 79 | 17.28% |

The first ingot takes 12 cycles at the median and 27 at the 95th percentile in every profile. Removing the four-nugget parcel raises the four-ingot median to 34 cycles on Easy and 48 on the others. The [copper shelf](../../coppermine/src/main/resources/data/coppermine/copperline/shop.json) needs a prior ingot. [Pricing rules](../../coppermine/src/main/java/dev/zythis/coppermine/MiningShop.java) give 5, 6 and 9 XP per replacement ingot on Easy, Normal and Expert. Extreme has no offer. With an earned first ingot, buying three more therefore costs 15, 18 or 27 XP.

**Minimum yield of the proposed wash.** After the discovery rinse, the missing 32 or 41 nuggets would require at most 128 or 164 gravel. Add four washes if the parcel has not arrived. A [Stone Hammer](../../coppermine/src/main/resources/data/coppermine/recipe/stone_hammer.json) takes five cobble and two sticks and [turns stone into gravel](../../coppermine/src/main/java/dev/zythis/coppermine/StartContent.java). At the 40-tick rinse delay, the first cobble rinse plus 32 or 41 washes requires at least 64 or 82 seconds between first and last action at 20 TPS. Normal [gravel sifting](../../coppermine/src/main/resources/data/coppermine/recipe/sifting/fiber_mesh.json) would instead return 32 or 41 chips and average 8 or 10.25 flint. Four gravel per nugget also uses four times the gravel of the crusher route.

A wash and a pick cycle differ in tool wear, practice and by-products. The table compares action counts only. Even ignoring all bonus copper, the wash takes fewer rinses to reach four ingots than the median unassisted route on Normal and above. It is a meaningful economic change. **Hold it for review.** Compare ordinary play against a player-selected wash with a slower yield before changing the early copper supply. The current guarantee covers Foldstone. No finite number of normal random pockets guarantees copper.

<details>
<summary>Reproduce the copper probabilities with Python 3</summary>

The calculation propagates probability mass over the shared [Mining](../../coppermine/src/main/java/dev/zythis/coppermine/MiningSkill.java) pocket timer and copper total. Each cycle advances six [marks](../../coppermine/src/main/java/dev/zythis/coppermine/TradeRanks.java). The first pocket is forced by stroke 12, later ones by 22 minus rank in this range. A pocket resets the timer. On a miss, only a rinse can pay a copper fleck. [Pocket choices](../../coppermine/src/main/java/dev/zythis/coppermine/MiningPockets.java) and [mode defaults](../../coppermine/src/main/java/dev/zythis/coppermine/ProgressionConfig.java) set the chance of nuggets and raw ore. Within 100 cycles the highest possible rank is four. The model never enters higher mineral tiers. Discard outcomes reaching 49 units, since their totals cannot fall. The 40 and 49 targets simulate withholding the four-nugget parcel. No random seed is needed.

```python
from bisect import bisect_right
from collections import defaultdict

def history(raw_rank):
    remaining = {(False, 0, 4): 1.0}
    for step in range(1, 501):
        rinse = step % 5 == 0
        rank = bisect_right([0, 32, 128, 384], step + step // 5)
        bonus = rank // 3
        raw = rank >= raw_rank
        slots = (4 + 2*raw) if rinse else (8 + 3*raw)
        nugget = (1 if rinse else 2) / slots
        ore = raw / slots
        fleck = (15 + 5*rank) / 400 if rinse and rank >= 2 else 0
        outcomes = [(nugget, 4 + 2*bonus), (ore, 9*(2 + bonus)), (1 - nugget - ore, 0)]
        after = defaultdict(float)
        for (found, dry, units), mass in remaining.items():
            limit = 22 - rank if found else 12
            hit = 1 if dry + 1 >= limit else 1 / [16, 14, 13, 11][rank-1]
            for chance, gain in outcomes:
                if chance and units + gain < 49:
                    after[True, 0, units+gain] += mass * hit * chance
            if hit < 1:
                after[found, dry+1, units] += mass * (1-hit) * (1-fleck)
                if fleck and units + 2 + bonus < 49:
                    after[found, dry+1, units+2+bonus] += mass * (1-hit) * fleck
        remaining = after
        if rinse:
            yield {goal: 1 - sum(p for (_, _, n), p in remaining.items() if n < goal)
                   for goal in [9, 36, 40, 45, 49]}

for profile, raw_rank in [('Easy', 3), ('Normal', 4), ('Expert', 5), ('Extreme', 999)]:
    rows = list(history(raw_rank))
    for target in rows[0]:
        print(profile, target,
              [next(i for i, row in enumerate(rows, 1) if row[target] >= q) for q in [0.5, 0.95]],
              round(100 * rows[31][target], 2), round(100 * rows[40][target], 2))
```

</details>

## Experiment 2 · A kelp recovery offer

Two kelp make the dried binders for a belt. On a homestead that uses the entire starter supply unless the player grows a patch first. The trial map supplies only one, and Default may require a trip to an ocean. There is no kelp offer in the current catalog. [Ordinary recovery items](../supply-shelf.md#immediate-recovery-supplies) keep fixed prices in every mode.

At a proposed 4 XP for one plant, a player could restart a kelp farm for the price of an oak sapling. An eligible mining pocket pays at least 7 XP. With no spending, the first forced pocket covers one plant within 12 eligible strokes. Two plants cost 8 XP and take at most two pockets, or 33 strokes. The [same kelp serves Create](prewheel-redstone-432.md). Buying all six dried-kelp inputs for a Mechanical Belt would cost 24 XP plus drying fuel. Four pockets cover it within 75 eligible strokes. These are conservative bounds using 12 then 21 strokes per pocket. They ignore additional XP and exclude elapsed travel and growing time.

**Hold the offer for a recovery trial.** Test a depleted starter barrel and an inland Default spawn. Record how many players replace one lost plant and how many buy the first full belt. A single live plant already permits propagation, so price alone cannot preserve the ocean trip.

## Verification boundary

The recipe and probability checks above leave 32 ordinary Peaceful start/profile combinations and four optional map combinations for gameplay verification. For each run record the seed, actual first feed, elapsed and active time, deaths, purchases, paid material counts and first portable craft. Keep normal starter supplies only. Check a returning player, a late teammate with a spent starter barrel and an existing fitted belt separately. Distinguish a supported local route from a witnessed playthrough.
