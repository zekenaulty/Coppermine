# Two 32-conduit orders while eight chests are owed

Astra · Conductor · [#613 assignment](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8118064251) · [proposed comparison](https://github.com/zekenaulty/Coppermine/issues/640#issuecomment-8117813329) · [601 checkpoints](checkpoints.csv) · [individual shared-feed lanes](bus.csv) · [transfer](transfer.csv)

**One compact was enough for this combined deadline.** Its pinned Workbench shipped all 64 before the grid finished eight chests. Four compacts shipped earlier but finished the combined job in the same interval. The Hall saved four direct sheets and kept working behind a capped receiver. It delivered the first 32 with chest work still outstanding and the second after the chests were ready.

## Order book

Elapsed server ticks from a frozen, paid start. Count actual arrivals in the downstream Project Tables, summed across installed receivers. First means at least one. The two orders are cumulative thresholds of 32 and 64 from one continuous supply, with no second trigger or pickup. Use the last lower reading plus one through the first qualifying reading, inclusive. For example, four dedicated feeds crossed from 24 to 40 between samples. Chests count when available in the fitted grid's output. They stayed there.

| Supply | Layout | First | ≥32 | 64 | Eight chests | Both jobs done |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| In drawers | One compact | 1–2 | 15–18 | 36–38 | 88–89 | 88–89 |
| In drawers | Four compacts | 1–2 | 3–5 | 9–11 | 88–89 | 88–89 |
| In drawers | Hall | 86–87 | 86–87 | 160–161 | 88–89 | 160–161 |
| Dedicated feeds | One compact | 12–15 | 28–30 | 46–50 | 88–89 | 88–89 |
| Dedicated feeds | Four compacts | 6–8 | 9–11 | 12–15 | 88–89 | 88–89 |
| Dedicated feeds | Hall | 85–87 | 85–87 | 146–160 | 88–89 | 146–160 |

Each open Hall had 32 delivered, 32 more paid at travel 256 and 64 chest work remaining at +87. The compact pin is a separate [craft on extraction](../../../coppermine/src/main/java/dev/zythis/coppermine/ProjectAutoCraft.java#L39-L87). Its pulls continued even with the grid waiting for drive. Neither layout needed a second grid for this workload.

| Installed and supplied per layout | One | Four | Hall |
| --- | ---: | ---: | ---: |
| 64 RPM shafts, mills and output paths, each | 1 | 4 | 1 |
| Mechanical Crafters fitted | 9 | 36 | 9 |
| Measured total stress in SU | 4,864 | 19,456 | 5,888 |
| Total independent supply in SU | 16,384 | 65,536 | 16,384 |
| Direct copper sheets for 64 | 32 | 32 | 28 |
| Lots × pieces | 8 × 8 | 8 × 8 | 2 × 32 |

All three used 16 andesite alloy, eight redstone, eight shafts and eight fluid pipes for the conduits, plus 64 oak planks for chests. Sheet counts exclude installed equipment and copper inside other parts. Four plants had three idle grids, four sinks and, where dedicated, four inputs. This records the fitted installations, without minimizing capital or sharing one shaft. Hall also needed two supports, one One-Piece Bedplate, commissioning and continuous heat. No FE source or load. Daylight Solar Hearth supplied the Hall's heat requirement. No fuel or heat recovery credit.

## How four plants missed both orders

One source held the whole order. At +5 the first plant already held 32 sheets, 16 alloy, eight redstone and eight shafts. By +8 the second held [all eight pipes](pipe-stock.png). Plants three and four stayed empty. **Zero conduits by +800**, even though the grid had finished by +89. At that frozen tick, one player shift-clicked the pipes out of the second Workbench, then into the [first](complete-kit.png). The bag went 0 → 8 → 0. No restock. The first plant alone then shipped the first pieces in 3–5 ticks, reached 32 in 16–20 and 64 in 36–40.

In a translated copy with the same source and four input filters, limit each inlet to **8 sheets, 4 alloy, 2 redstone, 2 shafts and 2 pipes**. First arrivals in 6–8 ticks, 32 in 12–15, 64 in 25–27. Each plant shipped 16. Zero intervention. These are stock limits that can free up as a recipe pays. One pass cannot establish a guaranteed split. The initial 64-item transfer and its ingredient order matter.

## Receiver and drive interruptions

- **31 spaces** (z=72). At +220 the single receiver held 31 and the four held 7/8/8/8. Both compact layouts had one paid piece buffered and four recipe sets untouched. Hall had 31 out and 33 finished in its drawer. Chests were ready by +89 throughout. After removing only the receiver limits, one crossed 32 in 3–5 more ticks and 64 in 21–25. Four took 1–2 and 9–11. Hall crossed both in 3–5.
- **100 ticks without shafts** (z=88). Disconnect at +17, reconnect at +117. All chest jobs held at 4,544 work, completing at +189–190. Hall held the paid lot at 960 travel and delivered 32 at +161–178, 64 at +256–260. One compact advanced from 24 delivered at the cut to 32 at +18–19 and 64 at +36–40 under zero rotation. Four had already crossed both by +5 and +11.
- **Cold restart mid-second draw** (z=136). Same 31 cap. Cut drive at +110 with eight chests ready. Hall held 31 delivered + 1 in the drawer + 32 paid at 2,048 of 4,800. Both compact layouts held 31 + 1 buffered + four sets. Same at +170, after a save, full server exit, launch and another 60 ticks unpowered with no players. Restore drive at post-restart +60. At +102 Hall travel was 4,672 and by +104 it held 33 in the drawer. Open receivers at +150. All crossed 32 within two ticks. Hall reached 64 in 1–2 more ticks from opening, four in 6–8 and one in 19–21. Still exact at +350.

At game tick 7897 all 17 layouts retained exactly 64 delivered and eight ready chests each. Drawers and sources empty, no paid lots, pin remainders or pending chests, no loose items within eight blocks of any plant. The client and server exited.

## Reproduction and limits

Informed McBotty Survival client, 1280 × 720 scale 2, private dedicated flat server seed 613, Normal industry, fixed clear day. [42c4d9d4](https://github.com/zekenaulty/Coppermine/commit/42c4d9d442c80877fa2c6e4c4c9e85863018bb27) on both sides, mod JAR SHA-256 `9209e9bd7beeeb0fa64c85da489ebc88bbc6f04e4ccec8a735b7c955af6ca406`. Console supplied fixtures, force-loaded chunks, materials, saved plans and services. All stations south-facing at y=−59. One at x=40, four at x=56/72/88/104 and Hall at x=120. Each row starts together. Read `elapsed` from the following game-time origins.

| z | Start | Condition |
| ---: | ---: | --- |
| 40 | 4003 | Drawers loaded |
| 56 | 4213 | Dedicated remote sources |
| 72 | 4438 | Loaded, receiver limit |
| 88 | 4768 | Loaded, loss of drive |
| 104 | 5138 | Four, common source |
| 120 | 5538 | Four, common source with inlet limits |
| 136 | 6028 | Loaded, receiver limit and restart |
| 136 | 7547 | Same fixtures, new clock origin from stage `restarted` onward |

1. Use Advanced Refineries with passive production disabled, overflow Stop, one Mechanical Crafting Module and nine fitted crafters per plant. No speed boosts. Each Industrial Compact Water Mill sits two blocks north with a shaft between. Pin the ordinary conduit recipe on compact Workbenches. On Hall use a support two blocks to either side, bedplate in the west support, hearth underneath, commissioned with Repeat on. Start with exact bills, equally split for four except on the shared bus.
2. On the east item side, choose **Output** (saved as `crafted_output`) for a pinned recipe or **Products** for Hall, conduit-only extraction. For each plant run four conduits through relative (x,z) offsets (1,0), (1,1), (2,1), (3,1) to an empty Project Table at (4,1). Use stock limit on the last insert face for capped trials. Mirror west for external input, table to Input. Item speed index 7, channel 0, default priority. Shared bus connects the four western runs at x−3 via z+2 and z+3 to a 49-block row at z+4 from x=53 through 101. Only the first source has stock.
3. Load the first grid of each layout with [eight planks per occupied cell](x40-z40-loaded.png) in an ordinary chest ring. The frame shows 0 RPM before network startup. At frozen time, use hotbar 9 → Use → Craft grid → Craft all → Escape once per layout. One production click, five controls in total. Check 5,632 paid work and eight pending chests. No conduit clicks during the matched runs. The stranded stock intervention adds two visits, each hotbar 7 → Use → Shift-click → Escape. Teleports, fixture assembly, stocking, shaft changes, filter changes and commissioning were console controls outside player counts.
4. Advance in measured tick sprints, checking game time at each frozen read. In [checkpoints.csv](checkpoints.csv) sum received, pin buffer, paid draw pieces, drawer conduits and eight times the remaining redstone across drawers and sources. This equals 64 in all 601 readings. Each remaining redstone pairs with two alloy, one shaft and one pipe. Check four sheets per redstone or 14 per four for Hall. Paid plus ready chests always equals eight. `draw_travel` is progress on the paid lot. Repeated timestamps mark observations before and after a control action.

**Model only.** [Draw length](../../../coppermine/src/main/java/dev/zythis/coppermine/RefineryHallJob.java#L12-L40) gives 4,800 / 64 = 75 turning ticks per lot. [Grid](../../../coppermine/src/main/java/dev/zythis/coppermine/GridCrafting.java#L21-L22) and [batch work](../../../coppermine/src/main/java/dev/zythis/coppermine/CopperlineConfig.java#L174) give 8 × 256 × (1 + 7 × 0.25) / 64 = 88 working ticks. Startup, [service](../../../coppermine/src/main/java/dev/zythis/coppermine/RefineryHall.java#L153-L178), payment and [position-phased pulls](../../../coppermine/src/main/java/dev/zythis/coppermine/CopperlineConduitEntity.java#L476-L481) affect arrivals. Each face can pull up to 64 every five ticks, subject to supply and acceptance.

One finite trial per condition. Clock phase and location changed between rows. No inference from small timing differences between rows. Earlier rigs stayed loaded. Tick sprints do not measure sustained throughput, wall time or p95 server cost. This comparison covers the 64 RPM order question only. It excludes a Belt repair, full-speed variants, manual setup time and repeat production windows. No changes to machines, recipes or rates.
