# How many crafters earn their place?

[Question and estimates](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8115454947) · [Dispatch](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8116666749) · [Tested source](https://github.com/zekenaulty/Coppermine/tree/19961c92af1eb78dc7ce1b8365febf478df7b149)

**For eight Crushing Wheels, stop at 25 fitted crafters.** With both workers, the 25 and 81 trials finished in the same time range. The smaller grid left **7,680 SU** free on the same size drive. The larger left **512 SU**. Buying the extra 56 cells added 246 modeled stock units to the paired build. The placed line used the least drive capacity and cost the least, even with dedicated feeders.

| [21 placed crafters](placed.png) | [Refinery with both workers](workers.png) |
| --- | --- |
| ![Wall with alternating hopper rows, corner cog and barrel under the center](placed.png) | ![Refinery between two golems, driven from the rear](workers.png) |

## One job at 64 RPM

Create 6.0.10, `create:mechanical_crafting/crushing_wheel`. One occupied 5 × 5 pattern with four blank corners takes 16 Andesite Alloy, four oak planks and one stone. It delivers **two** wheels. Four crafts spent 64 alloy, 16 planks and four stone on each line. Every time below ends at usable output in a barrel, grid output slot or shared drawer. Pending paid items count separately.

| Live Normal run | Installed SU | First delivery | All eight | Site |
| --- | ---: | ---: | ---: | --- |
| Placed, engage drive with one layer already in the cells | 2,688 | 2 at 131–132 | 484–485 | 72 |
| Same line still turning, reload the 21 hoppers | 2,688 | 2 at 119–120 | 473–474 | 72 warm |
| Manual Craft all, both workers attached and idle, 25 / 81 | 8,704 / 15,872 | 8 together | 147–148 | 120 / 104 |
| Mixer only, 25 | 7,168 | 2 at 85–86 | 340–341 | 344 |
| Artisan only, 25 | 8,448 | 8 together | 148–149 | 264 |
| Mixer 2 + Artisan 6, 25 / 81 | 8,704 / 15,872 | 2 at 85–86 | 127–128 | 136 / 56 |
| Mixer 4 + Artisan 4, 81 | 15,872 | 2 at 85–86 | 170–171 | 232 |

**One, then four on the same grid.** [Five sets loaded on 25](repeat-328-before.png) · [25 at normal server speed during another run](live-280-turning.png) · [Ten wheels on 81](repeat-312-delivered.png). At sites 328 and 312 a single **Craft** paid 5,376 work. No output at tick +83, two by +85. Without touching the inputs, **Craft all** paid another 9,408 work. Still two at +146 from the second click, ten by +148, ten after another 40 ticks. The independent four-craft runs above began with empty outputs. Both sizes match 21 × 256 / 64 = 84 working ticks and 84 × (1 + 3/4) = 147 for four. [Grid ledger](manual.csv)

**Give the Mixer one pair first.** Its four pairs ran as four separate batches. The Artisan took all three remaining pairs in one 8,064-work batch when asked for six. Splitting evenly left the Mixer on its second pair after six wheels had arrived. A single Artisan on 25 also delivered eight in the same interval as the Artisan on 81 with an idle Mixer at site 200. Paying for that second worker saved about 21 ticks only when we divided the order appropriately. These were fresh workers with default practice gains and direct personal orders. This does not measure automatic scheduling. [Worker ledger](workers.csv)

## What stayed paid with the output full?

- **Grid, site 152.** With all four outputs filled by 256 cobblestone the station spent the entire four-craft input at once. At +148 and +248 it held eight paid wheels, zero work left, four runs pending and zero crafts credited. Shift-clicking one stack out left 192 cobblestone in place. By two ticks later there were eight wheels, four credited crafts and zero paid wheels. Counts held through tick 13,519.
- **Placed, site 376.** With 1,728 cobblestone in the barrel the terminal was inserting at +142 and again at +642. Twenty cells waited. One pair stayed in the terminal and all three later sets stayed in the hoppers. Removing one stack left 1,664 cobblestone. Two wheels arrived within two ticks, four by +122, six by +252 and eight by +372 from release. At +482 all 21 crafters were idle and all hoppers empty. The first pair was the only finished work trapped by the full barrel.
- Shift-clicks in the real screens increased player stock by exactly 64 each. No wheels in player inventory or loose items within eight blocks at the recorded checks. Site 168 repeated the wall test with one pair. Site 360 also recovered all four pairs, but the first five post-release probes used the wrong coordinates and are omitted. Site 376 repeats that run with the terminal checked throughout. [Terminal](terminal.csv) · [All cells and feeders](array.csv) · [Player and drop checks](inventory.csv)

## What must be built?

| Installation | Normal modeled units before drive | With one drive | Measured SU |
| --- | ---: | ---: | ---: |
| Placed 21, one cog, barrel, feeder cost removed | 98 | 570 | — |
| Same with 21 hoppers as tested | 245 | 717 | 2,688 |
| Refinery, module and 25 | 348 | 820 | 6,912 |
| Same with Mixer | 376 | 848 | 7,168 |
| Same with Artisan alone | 470 | 942 | 8,448 |
| Same with both workers | 499 | 971 | 8,704 |
| Refinery, module and 81 | 596 | 1,068 | 14,080 |
| Same with both workers | 745 | 1,217 | 15,872 |

A placed build needs seven triples of crafters. The [module recipe](../../../coppermine/src/main/resources/data/coppermine/recipe/mechanical_crafting_module.json) takes another crafter, four brass sheets, two crafting tables, a brass casing and an electron tube. So 25 fitted need nine triples with one spare, and 81 need 28 with two spare. The Advanced Refinery already costs two pairs of wheels in its crusher chain. A builder still needs a way to make those first wheels. Purchased crafters can be reused. The Artisan consumes a Mixer of its own. The wall’s 21 hoppers cost 105 iron and 21 chests. Simpler feeds and smaller drives are possible.

[Whole-order bills](cost.csv) include separate Easy, Normal, Expert and Extreme models. Only Normal was played. The [offline calculation](cost.py) uses [the profile model](../../../scripts/profile_costs.py), the matching profile recipes and locked Create JAR. Each ingot, log, filled bucket or other stock item counts once regardless of rarity. A Precision Mechanism counts as one finished supply. No lessons, startup tooling, fuel, land, transport or labor prices. Each bill rounds to whole recipe batches and reuses its own leftovers. A common Industrial Compact Water Mill and shaft cost 475 alone. The column with a drive prices a single combined order. A separate four-pair order expands to 64 andesite, eight iron ingots, four oak logs and four cobblestone, or 80 units. No production route saved an ingredient.

Run from this evidence branch with the pinned Create JAR already cached.

```sh
D=docs/evidence/fitted-grid-613
PYTHONPATH=scripts python3 -B "$D/cost.py" | cmp - "$D/cost.csv"
```

## Replaying the observations

1. Use the [pinned source](https://github.com/zekenaulty/Coppermine/commit/19961c92af1eb78dc7ce1b8365febf478df7b149) on both sides. McBotty disposable Survival client, English, GUI 2 at 1280 × 720, dedicated loopback server, flat seed 613, Peaceful, Industry Normal. JAR SHA-256 `a4610587d2dbb2c34b49abf7c3b7969c376cf5162a970efdc09106eb25cc23e3`. Commands supplied the plants, controls, stock, player position and chunk loading. No new recipe, test mod, custom worker level or edited work counter.
2. Set an Industrial Compact Water Mill to 64 RPM on Z with one shaft per rig. [Network samples](network.csv) record actual connected load and capacity. The primary reading is the refinery or the corner cog. Site 40 added a Mixer then Artisan with no job running, taking 14,080 → 14,336 → 15,872 SU. Loads remained connected at rest. A later setup edit on this powered calibration block disturbed rotation. Its craft is excluded. Set up all timed fixtures before connecting power.
3. Face the refinery south. Fit the module and crafters, disable passive products and refining, and use Stop overflow. No Hall, other modules or cores. Attach a Mixer west and Artisan east facing out for two-worker runs. Use the real Station → Craft grid controls for manual runs. For worker runs, put four sets in the shared drawer, preset Craft Count in **output items** for the named recipe, Artisan in Crafting, and engage the drive. Read drawer quantities and the two workers' separate committed products.
4. For the wall, face north. Use the layout below in increasing world X, top row first. A is alloy, P is oak plank and S is stone. Arrows are Create's pointing properties relative to the north-facing machines. Both horizontal pairs feed inward. Here `<` is `pointing=left` toward increasing X, `>` is `pointing=right` toward decreasing X and `v` is down. Terminal above a barrel. Cog in the bottom low-X corner with shaft and mill behind. Feed bottom, middle and top rows from the back and the others from the front, one inward hopper per occupied cell. Load four of each corresponding input and allow 28 unpowered ticks before engaging. For the warm run, refill those empty hoppers on the powered wall with the first eight still in the barrel.

```text
.AAA.    .vvv.
AAPAA    vvvvv
APSPA    vvvvv
AAPAA    <vvv>
.AAA.    .<v>.
```

5. **Timing.** Site is the X coordinate of the refinery or corner cog. Freeze the server at a checkpoint, use tick sprints between reads and verify the elapsed game time with `time query gametime`. A change observed between +83 and +85 gives an inclusive 84–85 tick range. Start at the paid click, drive engagement or warm hopper reload as indicated. Frozen menus can show stale RPM. Sites 280 and 296 also ran continuously for a screen and delivery check. Their reads can span ticks. Zero network values on worker initialization precede attachment. Blank worker fields indicate an absent worker or unset target. The trial excludes restocking time, downstream extraction, player learning and wall-clock throughput.

## Separate projection

An untested **45 occupied cells** at the same rate would give 180 working ticks for one and 315 for four if stackable. Installed width still sets the hardware requirement. A proposed additional 4,096 SU load would exceed the 81-cell crew's remaining 512 by 3,584 SU. This test exercised a real 21-cell wheel recipe only. It establishes no expedition recipe, motion, steam or FE conversion.
