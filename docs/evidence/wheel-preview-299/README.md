# Water wheels survive the real Wilds preview (#299)

`tools/mcbotty/scenarios/wheel_preview.py`, run twice on main at `40eedb2e`, each time in a fresh "Coppermine Hub (multiplayer)" world with seed 299. The client was McBotty's, in Creative, on software graphics.

The Wilds base held two rigs: the Hub's (four small wheels, a gear train and a stressometer), and four **large** wheels side by side over one flume. Then `/coppermine rtp home preview` found a clearing, copied the base there and moved the player to it.

| | Run 1 | Run 2 |
|---|---|---|
| Time from command to copy | 168 s | 105 s |
| Distance to the copy | 6,373 blocks | 8,260 blocks |
| Wheels in the copy | all 8, turning | all 8, turning |
| Loose items in the copied area | none | none |
| Networks | each copied rig has its own | each copied rig has its own |
| Original drained | original stops, copy keeps turning | the same |
| Copy frozen | wheels stop, none drop | the same |

- The copied stressometer reads 256 RPM and 1,024 SU, as in the [earlier paste check](../kinetic-paste-299/README.md). The large row has 2,048 SU.
- **Freezing** was forced: the copy's biome was set to snowy plains and random ticks sped up for a minute. All 11 water source blocks froze, 4 under the large wheels and 7 in the small rig. The wheels stopped for lack of water and stayed in place. The only items were sugar cane, which breaks when the water beside it freezes.

[preview.webp](preview.webp), from run 2: the original large wheels, the copy, the copy's stressometer through Engineer's Goggles, and the copy after freezing. Readings: [report.json](report.json) (run 2) and [report-first-run.json](report-first-run.json).

## Wheels that exist but aren't drawn

After run 1, a teleport between the two sites sometimes left large wheels undrawn, though `/data get` still found all four. [backends.webp](backends.webp) shows four teleports back and forth on each of two Flywheel backends. Flywheel is Create's renderer.

| Backend | Result |
|---|---|
| `flywheel:indirect` (top row; chosen by default here) | all four wheels, then none, then black with one missing, then one missing |
| `flywheel:instancing` (bottom row) | all four wheels every time |
| `flywheel:off` (not pictured) | all four wheels every time |

This was seen only on this machine's software graphics, so it may not happen on a real graphics card. It doesn't explain the dropped items in the original report. If wheels look missing but no items dropped, `/flywheel backend flywheel:instancing` tells the two apart. Run 2 used that backend.

## Not covered
- A village that generated in a snowy biome. The snowy biome here was set by command, after the copy.
- A real graphics card.
- `/coppermine rtp home move`. It uses the same capture and placement code as the preview, and has its own GameTests.
