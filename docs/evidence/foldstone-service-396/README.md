# Can you change a full barrel and still get out? · #396

**Yes, with the rear aisle and a clear route along the side.** Keep both when choosing the advanced floor. In the [13 × 11 × 8 trial workshop](../foldstone-hall-396/layout.txt) a Survival player removed a full collector, recovered the barrel, reseated it and walked through the two-wide opening with both orders. [Counts and stopped save](ledger.json) · [Foot positions](movement.jsonl) · [Scenario](../../../tools/mcbotty/scenarios/foldroom_service.py)

![The player looking back at the Hall from the lit landing with 64 conduits in slot one.](repeat.webp)

## Two orders, one full collector

The setup used the [earlier arrangement](../foldstone-hall-396/) with a 64 RPM mill and a Solar Hearth. The east line's north insertion filter allowed up to 32 Copperline Conduits in the collector. All four installed conduits belonged to the rig. The filter's sample is a setting, never physical stock.

We supplied the rig, enclosure, bedplate, iron axe, thirteen iron control ingots and ingredients on the console. The player seated the plate and formed the Hall. Each press of Draw 32 paid 14 copper sheets, eight andesite alloy, four redstone, four shafts and four fluid pipes. The operator fed the second exact bill only after the first 32 reached the barrel. Repeat stayed off.

| Server sample | Drawer | Collector | Player | Observation |
| --- | ---: | ---: | ---: | --- |
| 5667 and 5709 | 32 | 32 | 0 | The second order completed. The insertion limit prevented transfer. |
| 6104 and 6174 | 32 | 0 | 32 | Barrel in hand or pack. No loose stock remained. |
| 6334 | 0 | 32 | 32 | Replacing the same barrel let the line empty the drawer. |
| 6871 | 0 | 0 | 64 | Shift-click collected the second draw. |
| 9449 and 10514 | 0 | 0 | 64 | Back on the lit strip. |

The [panel](blocked.webp) read “Ready to draw conduits” and “No paid lot · Output goes to the drawer.” Both are consistent with a completed draw. A full **external** barrel is different from a paid lot waiting to enter a full **internal** drawer. Looking only at the collector would miss the second 32. Check the drawer before ordering more.

## The part a floor plan cannot show

From the [rear stance](lift.webp) at x41.5, z34.5 the player broke the barrel with an axe, walked into its old position to collect [the dropped items](removed.webp), then [stepped back](waiting.webp) to z33.3. The top of the copper deck remained reachable. A Use placed the recovered barrel against that face. [Both stacks](both.webp) became [one full stack](collected.webp). The route followed the rear wall east, then the east wall south and the divider to the doorway. No climb, machine removal or teleport after taking the rear stance.

The first movement check overshot its target. The player crossed at x41.30, z44.49 on client tick 7480 and reached the back wall. The controller kept walking west along that wall because it required precise alignment and arrival in one sample. It timed out and released forward. We separated arrival from centering, then walked back to the lit strip. On the second walk the player passed the doorway at ticks 10029 and 10295. The trace shows the player inside by 10039 and back on the landing by 10306. The movement file keeps the ends of stationary runs and omits repeated identical intermediate coordinates. Samples are from the client. They need not coincide with the server reads in the table.

Two reads, including one after process exit, matched the same save. Level time 10816, chunk time 10768. The player had full health at x40.83, y−59, z46.70, 64 conduits, the thirteen ingots and the axe with one damage. The two barrels, table grid and counted drawer were empty. One seated plate, four route blocks, the insertion limit, no paid lot and no item entities in this chunk.

## Reproduce

[Source c88c7580](https://github.com/zekenaulty/Coppermine/commit/c88c7580b291272edf69c604660b89a524542e95) · release SHA-256 `387436ae9220e0c41badf62b95766ea675f1e0ea4452a96234e24d3043a9f70e`. Use [McBotty](../../../tools/mcbotty/README.md) with a fresh disposable `hall396` loopback pair. Flat seed 673, Normal, vanilla Peaceful, player HallKeeper, English, isolated input, 1280 × 720 GUI scale 2. Server view and simulation distances 4 and 3, client render distance 3 and 12 FPS cap. Start from the title screen with the server running. The observed trial ran the methods in stages.

```sh
trial=tools/mcbotty/scenarios/foldroom_service.py
python3 "$trial" play --evidence .local/rig
# Wait for a successful server exit.
python3 "$trial" finished --evidence .local/rig
```

Close the disconnected client through McBotty. This glass enclosure in the Overworld measures working space only. It does not test live Foldstone admission, protected exits, transfer across dimensions, save failure or every drive arrangement.
